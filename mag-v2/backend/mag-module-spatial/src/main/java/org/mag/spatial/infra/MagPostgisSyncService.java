package org.mag.spatial.infra;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.mag.spatial.entity.MagSpatialObject;
import org.mag.framework.mybatis.mapper.MagPageMapper;
import org.mag.spatial.mapper.MagSpatialObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntSupplier;

/**
 * MySQL 业务库 → PostGIS 单向同步（移植 ruoyi-mag MagPostgisSyncService，
 * 与 scripts/gs_sync_postgis.py 同源逻辑，供 /mag/infra/geoserver/sync API 触发）。
 *
 * <p>三条铁律：MySQL 唯一事实源、单向同步、不跨库 join。三表：
 * mag_spatial_feature / mag_coverage / mag_track。</p>
 *
 * <p><b>可靠性（R2b'）</b>：每个单元（spatial/coverage/track）为「TRUNCATE + 全量重载」，
 * 天然<b>幂等</b>，因此重试与断点续跑均安全。本类为每个单元增加<b>有限次退避重试</b>，
 * 并记录<b>失败单元</b>与<b>逐单元尝试次数</b>；{@link #resume()} 可从上个失败单元继续，
 * 不重复执行已成功单元。任一单元重试耗尽仍失败时，{@link #syncAll()} 汇总抛出，
 * 且 {@link #getLastSyncStatus()} 保留 {@code failedUnit} 供运维续跑。</p>
 *
 * @author mag-v2
 */
@Slf4j
@Service
@ConditionalOnProperty(prefix = "mag.stream", name = "postgis-enabled", havingValue = "true")
@RequiredArgsConstructor
public class MagPostgisSyncService {

    /** 同步单元（执行顺序即依赖顺序；全量重载，重试/续跑安全）。 */
    private static final List<String> UNITS = List.of("spatial", "coverage", "track");

    private static volatile Map<String, Object> lastSyncStatus = Collections.emptyMap();

    private final JdbcTemplate magPostgisJdbc;
    private final MagSpatialObjectMapper spatialObjectMapper;
    private final MagPageMapper pageMapper;
    private final PostgisTrackSource trackSource;
    private final ObjectMapper objectMapper;

    /** 单单元最大尝试次数（含首次）；<=1 表示不重试。 */
    @Value("${mag.stream.postgis-sync.max-attempts:3}")
    private int maxAttempts;

    /** 重试退避基数（毫秒）：第 n 次失败后等待 n * backoff。 */
    @Value("${mag.stream.postgis-sync.retry-backoff-ms:500}")
    private long retryBackoffMs;

    /** 最近一次同步结果（供运维 /mag/infra/postgis/sync-status 展示）。 */
    public Map<String, Object> getLastSyncStatus() {
        return lastSyncStatus.isEmpty()
            ? Map.of("status", "never", "message", "尚未执行同步")
            : lastSyncStatus;
    }

    /**
     * 全量同步：按单元顺序执行；任一单元重试耗尽仍失败则抛出运行时异常（保持旧契约：HTTP 500），
     * 并已记录可续跑状态（failedUnit）。
     *
     * @return counts（spatial/coverage/track）
     */
    public Map<String, Object> syncAll() {
        return runFrom(0, "full", true);
    }

    /**
     * 断点续跑：上次失败单元起继续（已成功单元不重复）。不抛异常，返回状态供运维判读。
     *
     * @return 本次执行的 counts
     */
    public Map<String, Object> resume() {
        return runFrom(resumeStartIndex(), "resume", false);
    }

    public int syncSpatialObjects() {
        magPostgisJdbc.execute("TRUNCATE mag_spatial_feature RESTART IDENTITY");
        List<MagSpatialObject> rows = spatialObjectMapper.selectList(
            new LambdaQueryWrapper<MagSpatialObject>()
                .ne(MagSpatialObject::getStatus, "deleted")
                .isNotNull(MagSpatialObject::getGeometry)
                .last("LIMIT 5000"));
        int n = 0;
        for (MagSpatialObject row : rows) {
            if (row.getGeometry() == null || row.getGeometry().isBlank()) {
                continue;
            }
            Map<String, Object> props = new LinkedHashMap<>();
            props.put("obj_type", row.getObjType());
            props.put("mysql_id", row.getId());
            props.put("name", row.getName());
            String propsJson;
            try {
                propsJson = objectMapper.writeValueAsString(props);
            } catch (Exception e) {
                propsJson = "{}";
            }
            magPostgisJdbc.update(
                "INSERT INTO mag_spatial_feature (object_code, geom, props) VALUES (?, ST_SetSRID(ST_GeomFromGeoJSON(?), 4326), ?::jsonb)",
                row.getCode() != null ? row.getCode() : ("obj-" + row.getId()),
                row.getGeometry(),
                propsJson);
            n++;
        }
        return n;
    }

    public int syncCoverageCells() {
        magPostgisJdbc.execute("TRUNCATE mag_coverage RESTART IDENTITY");
        List<Map<String, Object>> rows = pageMapper.selectCoverageCellsForPostgis();
        for (Map<String, Object> row : rows) {
            String wkt = String.valueOf(row.get("wkt"));
            magPostgisJdbc.update(
                "INSERT INTO mag_coverage (cell_x, cell_y, covered, sigma_nT, mag_map_id, geom) "
                    + "VALUES (?, ?, ?, ?, ?, ST_GeomFromText(?, 4326))",
                row.get("cell_x"), row.get("cell_y"), row.get("covered"), row.get("sigma_nT"),
                row.get("mag_map_id"), wkt);
        }
        return rows.size();
    }

    public int syncTrackPoints() {
        magPostgisJdbc.execute("TRUNCATE mag_track RESTART IDENTITY");
        List<Map<String, Object>> rows = trackSource.loadTrackPoints();
        for (Map<String, Object> row : rows) {
            String wkt = String.valueOf(row.get("wkt"));
            magPostgisJdbc.update(
                "INSERT INTO mag_track (device_id, ts, heading, geom) VALUES (?, ?, ?, ST_GeomFromText(?, 4326))",
                row.get("device_id"), row.get("ts"), row.get("heading"), wkt);
        }
        return rows.size();
    }

    /**
     * 从指定单元开始同步。
     *
     * @param startIndex 起始单元下标
     * @param mode       运行模式标记（full/resume），写入状态便于审计
     * @param failFast   失败单元重试耗尽后是否抛出
     * @return 本次已成功单元的计数
     */
    private Map<String, Object> runFrom(int startIndex, String mode, boolean failFast) {
        int attemptsLimit = Math.max(1, maxAttempts);
        Map<String, Object> counts = new LinkedHashMap<>();
        Map<String, Object> attempts = new LinkedHashMap<>();
        String failedUnit = null;
        String errorMessage = null;
        for (int i = Math.max(0, startIndex); i < UNITS.size(); i++) {
            String unit = UNITS.get(i);
            int attempt = 0;
            boolean ok = false;
            while (!ok && attempt < attemptsLimit) {
                attempt++;
                try {
                    counts.put(unit, unitAction(unit).getAsInt());
                    ok = true;
                } catch (RuntimeException e) {
                    errorMessage = e.getMessage();
                    log.warn("PostGIS 同步单元[{}] 第 {}/{} 次失败: {}", unit, attempt, attemptsLimit, e.getMessage());
                    if (attempt < attemptsLimit) {
                        sleepQuietly(retryBackoffMs * attempt);
                    }
                }
            }
            attempts.put(unit, attempt);
            if (!ok) {
                failedUnit = unit;
                break;
            }
        }

        Map<String, Object> status = new LinkedHashMap<>();
        status.put("at", Instant.now().toString());
        status.put("mode", mode);
        status.put("counts", counts);
        status.put("attempts", attempts);
        if (failedUnit == null) {
            status.put("status", "ok");
        } else {
            status.put("status", "error");
            status.put("failedUnit", failedUnit);
            status.put("message", errorMessage);
            status.put("resumable", true);
        }
        lastSyncStatus = status;

        if (failedUnit != null && failFast) {
            throw new IllegalStateException("PostGIS 同步失败于单元[" + failedUnit + "]: " + errorMessage);
        }
        return counts;
    }

    /** 上次失败单元下标；无失败或不可识别时返回 0（等价全量）。 */
    private int resumeStartIndex() {
        Object failed = lastSyncStatus.get("failedUnit");
        if (failed instanceof String unit) {
            int idx = UNITS.indexOf(unit);
            if (idx >= 0) {
                return idx;
            }
        }
        return 0;
    }

    private IntSupplier unitAction(String unit) {
        return switch (unit) {
            case "spatial" -> this::syncSpatialObjects;
            case "coverage" -> this::syncCoverageCells;
            case "track" -> this::syncTrackPoints;
            default -> throw new IllegalArgumentException("未知同步单元: " + unit);
        };
    }

    private static void sleepQuietly(long millis) {
        if (millis <= 0) {
            return;
        }
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
