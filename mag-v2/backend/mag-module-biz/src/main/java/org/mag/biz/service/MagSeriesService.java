package org.mag.biz.service;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import org.mag.biz.support.Jsons;
import org.mag.common.core.StringUtils;
import org.mag.remote.DomainReadClient;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 时序曲线 / 回放。
 *
 * <p>任务、设备和航迹向领域进程查询。曲线和回放事件向遥测进程查询。</p>
 */
@Service
@RequiredArgsConstructor
public class MagSeriesService {

    private final DomainReadClient reads;

    public Map<String, Object> curveSeries(Long missionId, Long taskId, String missionCode, Long deviceId,
                                           String deviceSn, String type, LocalDateTime from, LocalDateTime to, int downsample) {
        Long mid = resolveMissionId(taskId != null ? taskId : missionId, missionCode);
        Long did = resolveDeviceId(deviceId, deviceSn);
        int fetchLimit = Math.min(Math.max(downsample, 50), 2000) * 4;
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("missionId", mid);
        vo.put("taskId", mid);
        vo.put("deviceId", did);
        String seriesType = StringUtils.isBlank(type) ? "all" : type;
        Map<String, Object> seriesArgs = Jsons.args(
            "missionId", mid, "deviceId", did,
            "from", from == null ? null : from.toString(),
            "to", to == null ? null : to.toString(),
            "limit", fetchLimit);
        if ("all".equals(seriesType) || "mag".equals(seriesType)) {
            List<Map<String, Object>> magRows = downsampleRows(rows(reads.list("stream", "listMagSeries", seriesArgs)), downsample);
            vo.put("mag", magRows);
            Map<String, Object> telemetry = buildTelemetrySeries(magRows, "mag");
            vo.put("timestamps", telemetry.get("timestamps"));
            vo.put("series", telemetry.get("series"));
        }
        if ("all".equals(seriesType) || "imu".equals(seriesType)) {
            vo.put("imu", downsampleRows(rows(reads.list("stream", "listImuSeries", seriesArgs)), downsample));
        }
        if ("all".equals(seriesType) || "gnss".equals(seriesType)) {
            vo.put("gnss", downsampleRows(rows(reads.list("stream", "listGnssSeries", seriesArgs)), downsample));
        }
        return vo;
    }

    public Map<String, Object> replayMeta(Long missionId, String missionCode) {
        Long mid = resolveMissionId(missionId, missionCode);
        JsonNode mission = reads.one("mission", "findScopedById", Jsons.args("id", mid));
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("missionId", mid);
        if (mission != null && mission.isObject()) {
            vo.put("missionCode", Jsons.text(mission, "code"));
            vo.put("missionName", Jsons.text(mission, "name"));
            vo.put("status", Jsons.text(mission, "status"));
        }
        vo.put("events", rows(reads.list("stream", "listReplayEventsByMission", Jsons.args("missionId", mid))));
        vo.put("navPointCount", reads.longValue("spatial", "countNavByTaskId", Jsons.args("taskId", mid)));
        return vo;
    }

    public Map<String, Object> replayNav(Long missionId, String missionCode,
                                         LocalDateTime from, LocalDateTime to, int limit) {
        Long mid = resolveMissionId(missionId, missionCode);
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("missionId", mid);
        vo.put("navResults", reads.list("spatial", "listNavByTask", Jsons.args(
            "taskId", mid,
            "from", from == null ? null : from.toString(),
            "to", to == null ? null : to.toString(),
            "limit", Math.min(Math.max(limit, 1), 2000))));
        return vo;
    }

    private Long resolveMissionId(Long missionId, String missionCode) {
        if (missionId != null) {
            return missionId;
        }
        JsonNode mission = reads.one("mission", "resolveScopedByCode", Jsons.args("missionCode", missionCode));
        Long id = Jsons.lng(mission, "id");
        return id == null ? 1002L : id;
    }

    private static List<Map<String, Object>> rows(List<JsonNode> nodes) {
        List<Map<String, Object>> out = new ArrayList<>();
        if (nodes == null) {
            return out;
        }
        for (JsonNode node : nodes) {
            Map<String, Object> row = new LinkedHashMap<>();
            node.fields().forEachRemaining(entry -> {
                JsonNode value = entry.getValue();
                if (value == null || value.isNull()) {
                    row.put(entry.getKey(), null);
                } else if (value.isNumber()) {
                    row.put(entry.getKey(), value.numberValue());
                } else if (value.isBoolean()) {
                    row.put(entry.getKey(), value.booleanValue());
                } else {
                    row.put(entry.getKey(), value.asText());
                }
            });
            out.add(row);
        }
        return out;
    }

    private Long resolveDeviceId(Long deviceId, String deviceSn) {
        if (deviceId != null) {
            return deviceId;
        }
        JsonNode device = reads.one("device", "findScopedBySn", Jsons.args("sn", deviceSn));
        return Jsons.lng(device, "id");
    }

    private List<Map<String, Object>> downsampleRows(List<Map<String, Object>> rows, int maxPoints) {
        if (rows == null || rows.isEmpty() || rows.size() <= maxPoints) {
            return rows;
        }
        int step = Math.max(1, rows.size() / maxPoints);
        List<Map<String, Object>> out = new ArrayList<>();
        for (int i = 0; i < rows.size(); i += step) {
            out.add(rows.get(i));
        }
        return out;
    }

    private Map<String, Object> buildTelemetrySeries(List<Map<String, Object>> rows, String kind) {
        Map<String, Object> series = new LinkedHashMap<>();
        List<Object> timestamps = new ArrayList<>();
        List<Object> magX = new ArrayList<>();
        List<Object> magY = new ArrayList<>();
        List<Object> magZ = new ArrayList<>();
        if (rows != null) {
            for (Map<String, Object> row : rows) {
                timestamps.add(row.get("ts") != null ? row.get("ts") : row.get("time"));
                if ("mag".equals(kind)) {
                    magX.add(row.get("mag_x") != null ? row.get("mag_x") : row.get("magX"));
                    magY.add(row.get("mag_y") != null ? row.get("mag_y") : row.get("magY"));
                    magZ.add(row.get("mag_z") != null ? row.get("mag_z") : row.get("magZ"));
                }
            }
        }
        series.put("mag_x", magX);
        series.put("mag_y", magY);
        series.put("mag_z", magZ);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("timestamps", timestamps);
        out.put("series", series);
        return out;
    }
}
