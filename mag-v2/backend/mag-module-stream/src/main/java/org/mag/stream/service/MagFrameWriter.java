package org.mag.stream.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.mag.device.api.DeviceLookup;
import org.mag.device.api.DeviceRef;
import org.mag.remote.DomainReadClient;
import org.mag.stream.domain.entity.SysDeviceTelemetry;
import org.mag.stream.domain.mapper.MagFrameMapper;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 遥测测点 → 结构化磁测表（{@code mag_raw} / {@code imu_gnss}）。
 *
 * <p>报文约定见 {@code docs/磁测报文约定_v1.md}：magnetic 帧的 {@code mag-bx/by/bz}、
 * gnss 帧的 {@code gnss-lat/lon/alt/hdg/fix}，以及可选的 {@code mission-id}，
 * 按 {@code (deviceId, dataType, ts)} 归并为一帧后落库。
 * 与 {@code sys_device_telemetry} 的通用点值写入并行执行，失败不影响通用遥测落库。</p>
 */
@Slf4j
@Component
@ConditionalOnProperty(prefix = "mag.stream", name = "api-enabled", havingValue = "true", matchIfMissing = true)
public class MagFrameWriter {

    static final String KIND_MAGNETIC = "magnetic";
    static final String KIND_GNSS = "gnss";
    static final String POINT_MISSION = "mission-id";
    private static final long DEFAULT_TENANT_ID = 1L;

    private final MagFrameMapper frameMapper;
    private final DeviceLookup deviceQuery;
    private final DomainReadClient reads;
    private final ObjectMapper objectMapper;

    private final AtomicLong framesWritten = new AtomicLong();
    private final AtomicLong framesUnresolved = new AtomicLong();
    private final AtomicLong framesMissionUnknown = new AtomicLong();
    private final AtomicLong framesFailed = new AtomicLong();

    public MagFrameWriter(MagFrameMapper frameMapper, DeviceLookup deviceQuery, DomainReadClient reads,
                          ObjectMapper objectMapper) {
        this.frameMapper = frameMapper;
        this.deviceQuery = deviceQuery;
        this.reads = reads;
        this.objectMapper = objectMapper;
    }

    /** 将一批已落库的遥测行归并为磁测帧并写入结构化表；不抛出异常。 */
    public void write(List<SysDeviceTelemetry> rows) {
        if (rows == null || rows.isEmpty()) {
            return;
        }
        try {
            Map<String, Frame> frames = group(rows);
            Map<String, Optional<DeviceRef>> devices = new HashMap<>();
            Map<Long, Boolean> missions = new HashMap<>();
            for (Frame frame : frames.values()) {
                persist(frame, devices, missions);
            }
        } catch (org.mag.common.core.exception.ServiceException e) {
            throw e;
        } catch (Exception e) {
            framesFailed.incrementAndGet();
            log.warn("magnetic frame write failed (rows={}): {}", rows.size(), e.getMessage());
        }
    }

    Map<String, Frame> group(List<SysDeviceTelemetry> rows) {
        Map<String, Frame> frames = new LinkedHashMap<>();
        for (SysDeviceTelemetry row : rows) {
            String kind = row.getDataType();
            if (!KIND_MAGNETIC.equals(kind) && !KIND_GNSS.equals(kind)) {
                continue;
            }
            if (row.getTs() == null || row.getDeviceId() == null) {
                continue;
            }
            JsonNode node = parse(row.getDataJson());
            if (node == null) {
                continue;
            }
            String pointCode = node.path("pointCode").asText("");
            JsonNode value = node.get("value");
            if (pointCode.isEmpty() || value == null) {
                continue;
            }
            String key = row.getDeviceId() + "|" + kind + "|" + row.getTs();
            Frame frame = frames.computeIfAbsent(key, k -> new Frame(row.getDeviceId(), kind, row.getTs()));
            if (POINT_MISSION.equals(pointCode)) {
                frame.applyMission(value);
                continue;
            }
            if (!value.isNumber()) {
                continue;
            }
            frame.apply(pointCode, value.asDouble(), node.path("quality").asText(""));
        }
        return frames;
    }

    private void persist(Frame frame, Map<String, Optional<DeviceRef>> devices, Map<Long, Boolean> missions) {
        if (!frame.hasData()) {
            return;
        }
        Optional<DeviceRef> device = devices.computeIfAbsent(frame.deviceSn, sn -> deviceQuery.findBySn(sn));
        if (device.isEmpty()) {
            framesUnresolved.incrementAndGet();
            return;
        }
        DeviceRef ref = device.get();
        Long tenantId = ref.tenantId() != null ? ref.tenantId() : DEFAULT_TENANT_ID;
        Long taskId = resolveMission(frame.missionId, missions);
        try {
            if (KIND_MAGNETIC.equals(frame.kind)) {
                Long id = frameMapper.findMagRawId(ref.id(), frame.ts);
                if (id == null) {
                    frameMapper.insertMagRaw(tenantId, ref.id(), taskId, frame.ts,
                        frame.x, frame.y, frame.z, frame.quality);
                } else {
                    frameMapper.updateMagRaw(id, taskId, frame.x, frame.y, frame.z, frame.quality);
                }
            } else {
                Long id = frameMapper.findImuGnssId(ref.id(), frame.ts);
                if (id == null) {
                    frameMapper.insertImuGnss(tenantId, ref.id(), taskId, frame.ts,
                        frame.lat, frame.lon, frame.alt, frame.fix, frame.heading);
                } else {
                    frameMapper.updateImuGnss(id, taskId, frame.lat, frame.lon, frame.alt, frame.fix, frame.heading);
                }
            }
            framesWritten.incrementAndGet();
        } catch (Exception e) {
            framesFailed.incrementAndGet();
            log.warn("magnetic frame persist failed device={} kind={} ts={}: {}",
                frame.deviceSn, frame.kind, frame.ts, e.getMessage());
        }
    }

    /** 任务号必须在 mission 表中存在，否则置空，避免外键失败。 */
    private Long resolveMission(Long missionId, Map<Long, Boolean> cache) {
        if (missionId == null) {
            return null;
        }
        boolean exists = cache.computeIfAbsent(missionId, id ->
            reads.one("mission", "findScopedById", java.util.Map.of("id", id)) != null);
        if (!exists) {
            framesMissionUnknown.incrementAndGet();
            return null;
        }
        return missionId;
    }

    private JsonNode parse(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readTree(json);
        } catch (Exception e) {
            return null;
        }
    }

    /** 质量码：GOOD=0，SUSPECT=1，BAD=2，其它值按可疑处理。 */
    static Integer qualityFlag(String quality) {
        if (quality == null || quality.isBlank()) {
            return null;
        }
        return switch (quality.trim().toUpperCase()) {
            case "GOOD" -> 0;
            case "BAD" -> 2;
            default -> 1;
        };
    }

    /** 同一帧内的测点归并；质量取最差值。 */
    static final class Frame {
        final String deviceSn;
        final String kind;
        final LocalDateTime ts;
        Long missionId;
        Double x;
        Double y;
        Double z;
        Integer quality;
        Double lat;
        Double lon;
        Double alt;
        Double heading;
        Integer fix;

        Frame(String deviceSn, String kind, LocalDateTime ts) {
            this.deviceSn = deviceSn;
            this.kind = kind;
            this.ts = ts;
        }

        boolean hasData() {
            if (KIND_MAGNETIC.equals(kind)) {
                return x != null || y != null || z != null;
            }
            return lat != null || lon != null || alt != null || heading != null || fix != null;
        }

        void applyMission(JsonNode value) {
            if (value.isNumber()) {
                missionId = value.asLong();
            } else if (value.isTextual()) {
                try {
                    missionId = Long.parseLong(value.asText().trim());
                } catch (NumberFormatException e) {
                    missionId = null;
                }
            }
        }

        void apply(String pointCode, double value, String qualityText) {
            if (KIND_MAGNETIC.equals(kind)) {
                switch (pointCode) {
                    case "mag-bx" -> x = value;
                    case "mag-by" -> y = value;
                    case "mag-bz" -> z = value;
                    default -> {
                        return;
                    }
                }
                Integer flag = qualityFlag(qualityText);
                if (flag != null) {
                    quality = quality == null ? flag : Math.max(quality, flag);
                }
            } else {
                switch (pointCode) {
                    case "gnss-lat" -> lat = value;
                    case "gnss-lon" -> lon = value;
                    case "gnss-alt" -> alt = value;
                    case "gnss-hdg" -> heading = value;
                    case "gnss-fix" -> fix = (int) value;
                    default -> {
                    }
                }
            }
        }
    }
}
