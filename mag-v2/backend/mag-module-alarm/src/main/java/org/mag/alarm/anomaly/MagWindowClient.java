package org.mag.alarm.anomaly;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.mag.remote.DomainReadClient;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 从流服务读取磁测窗口与最新定位（跨服务只读，走 /internal/stream/query）。
 *
 * <p>告警服务不持有 {@code mag_tele} 的数据，判定所需的帧必须通过内部只读接口取；
 * 判定结果仍落在告警库自己的 {@code alarm} 表，服务边界不破。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MagWindowClient {

    private final DomainReadClient reads;

    /** 拉取 [from, to] 内的磁测帧（按设备、时间排序由调用方处理）。 */
    public List<MagFrame> fetchFrames(LocalDateTime from, LocalDateTime to, int limit) {
        Map<String, Object> args = new LinkedHashMap<>();
        args.put("from", from.toString());
        args.put("to", to.toString());
        args.put("limit", Math.max(1, limit));
        List<JsonNode> rows = reads.list("stream", "listMagWindow", args);
        List<MagFrame> out = new ArrayList<>(rows.size());
        int dropped = 0;
        String sample = null;
        for (JsonNode row : rows) {
            Long deviceId = lng(row, "deviceId");
            LocalDateTime ts = time(row.get("ts"));
            if (deviceId == null || ts == null) {
                dropped++;
                if (sample == null) {
                    sample = row.toString();
                }
                continue;
            }
            out.add(new MagFrame(deviceId, ts,
                dbl(row, "x"), dbl(row, "y"), dbl(row, "z"), intVal(row, "quality"),
                dbl(row, "lat"), dbl(row, "lon"), lng(row, "taskId")));
        }
        if (dropped > 0) {
            log.warn("磁测窗口有 {} 行因设备号/时间无法解析被跳过，样例: {}", dropped, sample);
        }
        return out;
    }

    /** 各设备最近一次有效定位：deviceId → [lat, lon]。无定位的设备不在结果里。 */
    public Map<Long, double[]> fetchLatestPositions() {
        Map<Long, double[]> out = new HashMap<>();
        try {
            for (JsonNode row : reads.list("stream", "listLatestGnss", Map.of("limit", 5000))) {
                Long deviceId = lng(row, "deviceId");
                Double lat = dbl(row, "lat");
                Double lon = dbl(row, "lon");
                if (deviceId != null && lat != null && lon != null
                    && Math.abs(lat) <= 90 && Math.abs(lon) <= 180) {
                    out.put(deviceId, new double[]{lat, lon});
                }
            }
        } catch (Exception e) {
            log.debug("读取设备最新定位失败（不影响幅值/变化率判定）: {}", e.getMessage());
        }
        return out;
    }

    private static Long lng(JsonNode node, String field) {
        JsonNode v = node == null ? null : node.get(field);
        if (v == null || v.isNull()) {
            return null;
        }
        if (v.isNumber()) {
            return v.asLong();
        }
        try {
            return Long.parseLong(v.asText().trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Double dbl(JsonNode node, String field) {
        JsonNode v = node == null ? null : node.get(field);
        if (v == null || v.isNull()) {
            return null;
        }
        if (v.isNumber()) {
            return v.asDouble();
        }
        try {
            return Double.parseDouble(v.asText().trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Integer intVal(JsonNode node, String field) {
        Double v = dbl(node, field);
        return v == null ? null : (int) Math.round(v);
    }

    /** 兼容 ISO 字符串（含时区偏移）、[y,M,d,h,m,s(,ns)] 数组、epoch 毫秒三种序列化。 */
    static LocalDateTime time(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        try {
            if (node.isTextual()) {
                return parseText(node.asText().trim());
            }
            if (node.isArray() && node.size() >= 5) {
                int year = node.get(0).asInt();
                int month = node.get(1).asInt();
                int day = node.get(2).asInt();
                int hour = node.get(3).asInt();
                int minute = node.get(4).asInt();
                int second = node.size() > 5 ? node.get(5).asInt() : 0;
                int nano = node.size() > 6 ? node.get(6).asInt() : 0;
                return LocalDateTime.of(year, month, day, hour, minute, second, nano);
            }
            if (node.isNumber()) {
                return LocalDateTime.ofInstant(Instant.ofEpochMilli(node.asLong()), ZoneId.systemDefault());
            }
        } catch (Exception e) {
            return null;
        }
        return null;
    }

    /**
     * 时间字符串解析：mybatis 把 DATETIME 映射成 {@link java.sql.Timestamp}，
     * Jackson 可能序列化成 {@code 2026-10-28T05:00:00.000+08:00}（带偏移）而不是纯 LocalDateTime，
     * 只按 LocalDateTime 解析会把整批帧静默丢掉——这里逐级兼容。
     */
    static LocalDateTime parseText(String text) {
        if (text == null || text.isEmpty()) {
            return null;
        }
        try {
            return LocalDateTime.parse(text);
        } catch (Exception ignored) {
            // 继续尝试带偏移/带时区的格式
        }
        try {
            return java.time.OffsetDateTime.parse(text).toLocalDateTime();
        } catch (Exception ignored) {
            // 继续
        }
        try {
            return java.time.Instant.parse(text).atZone(ZoneId.systemDefault()).toLocalDateTime();
        } catch (Exception ignored) {
            // 继续
        }
        try {
            return LocalDateTime.parse(text.replace(' ', 'T'));
        } catch (Exception ignored) {
            return null;
        }
    }
}
