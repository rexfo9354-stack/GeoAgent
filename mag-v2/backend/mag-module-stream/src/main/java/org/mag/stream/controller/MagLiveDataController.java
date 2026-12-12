package org.mag.stream.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.mag.common.core.R;
import org.mag.remote.DomainReadClient;
import org.mag.stream.domain.entity.MagTransferJob;
import org.mag.stream.domain.entity.SysDeviceTelemetry;
import org.mag.stream.domain.mapper.MagFrameMapper;
import org.mag.stream.domain.mapper.MagTransferJobMapper;
import org.mag.stream.domain.mapper.SysDeviceTelemetryMapper;
import org.mag.stream.model.IngestMessage;
import org.mag.stream.model.IngestRequest;
import org.mag.stream.service.MagGatewayMetricsProxyService;
import org.mag.stream.service.MagStreamIngestService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 监控/网关/工作台实时数据（移植自旧栈 MagLiveDataController +
 * MagStreamMonitorController /trace/send，路径与响应键逐一对齐）。
 *
 * <p>数据面差异（v2 语义、结构不变）：旧栈读内存环形缓冲/流水线计数，
 * v2 读实际落库表 sys_device_telemetry（设备 → broker → 网关 →
 * /mag/stream/ingest 的非空链路）+ 旧既有的 gw_connection/transfer_job/ops_metric
 * 共享表 + 设备网关 :8000 指标代理。</p>
 *
 * @author mag-v2
 */
@RestController
@RequestMapping("/mag")
@ConditionalOnProperty(prefix = "mag.stream", name = "api-enabled", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
public class MagLiveDataController {

    /** 旧栈 MagTelemetryRecentBuffer.MAX（查询上限沿用同一容量口径）。 */
    private static final int RECENT_BUFFER_MAX = 800;

    private final MagStreamIngestService ingestService;
    private final MagGatewayMetricsProxyService gatewayMetricsProxy;
    private final SysDeviceTelemetryMapper telemetryMapper;
    private final MagFrameMapper frameMapper;
    /** 阶段0：网关连接状态为设备域数据，跨域读经设备查询接口 */
    private final DomainReadClient domainReads;
    private final MagTransferJobMapper transferJobMapper;
    private final ObjectMapper objectMapper;
    private static final HttpClient SPACE_WEATHER_HTTP = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(3))
        .build();
    private volatile Map<String, Object> spaceWeatherCache;
    private volatile long spaceWeatherCachedAt;

    @GetMapping("/monitor/telemetry/recent")
    public R<Map<String, Object>> monitorTelemetryRecent(
        @RequestParam(required = false) String deviceSn,
        @RequestParam(required = false) String deviceId,
        @RequestParam(required = false) Long since,
        @RequestParam(defaultValue = "40") int limit) {
        String dev = deviceSn != null ? deviceSn : deviceId;
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("items", recent(dev, since, limit));
        vo.put("pipelineReceived", ingestService.receivedCount());
        return R.ok(vo);
    }

    @GetMapping("/monitor/positions")
    public R<Map<String, Object>> monitorPositions() {
        Map<Long, Map<String, Object>> gnssByDevice = new LinkedHashMap<>();
        for (Map<String, Object> row : frameMapper.selectLatestGnssPositions()) {
            Object id = row.get("deviceId");
            if (id instanceof Number number) {
                gnssByDevice.put(number.longValue(), row);
            }
        }
        Map<Long, Map<String, Object>> magByDevice = new LinkedHashMap<>();
        for (Map<String, Object> row : frameMapper.selectLatestMagVectors()) {
            Object id = row.get("deviceId");
            if (id instanceof Number number) {
                magByDevice.put(number.longValue(), row);
            }
        }
        List<JsonNode> devices = domainReads.list("device", "listActiveScoped", java.util.Map.of("limit", 200));
        List<Map<String, Object>> out = new ArrayList<>();
        for (JsonNode device : devices) {
            if (device == null || !device.hasNonNull("id")) {
                continue;
            }
            long id = device.get("id").asLong();
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("deviceId", id);
            row.put("deviceSn", device.path("sn").isMissingNode() || device.path("sn").isNull() ? null : device.path("sn").asText());
            row.put("model", textOrNull(device, "model"));
            row.put("battery", device.get("battery") != null && device.get("battery").isNumber() ? device.get("battery").numberValue() : null);
            row.put("signalQuality", device.get("signalQuality") != null && device.get("signalQuality").isNumber()
                ? device.get("signalQuality").intValue() : null);
            row.put("onlineStatus", textOrNull(device, "onlineStatus"));
            row.put("capabilities", textOrNull(device, "capabilities"));
            Map<String, Object> gnss = gnssByDevice.get(id);
            row.put("lat", gnss == null ? null : gnss.get("lat"));
            row.put("lon", gnss == null ? null : gnss.get("lon"));
            row.put("alt", gnss == null ? null : gnss.get("alt"));
            row.put("gnssFix", gnss == null ? null : gnss.get("gnssFix"));
            row.put("heading", gnss == null ? null : gnss.get("heading"));
            row.put("ts", gnss == null ? null : gnss.get("ts"));
            Map<String, Object> mag = magByDevice.get(id);
            row.put("magX", mag == null ? null : mag.get("magX"));
            row.put("magY", mag == null ? null : mag.get("magY"));
            row.put("magZ", mag == null ? null : mag.get("magZ"));
            row.put("magTs", mag == null ? null : mag.get("magTs"));
            out.add(row);
        }
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("devices", out);
        return R.ok(vo);
    }

    /** NOAA 行星 K 指数。给三维场景标磁暴窗口，不是测点总场。 */
    @GetMapping("/monitor/space-weather")
    public R<Map<String, Object>> spaceWeather() {
        long now = System.currentTimeMillis();
        Map<String, Object> cached = spaceWeatherCache;
        if (cached != null && now - spaceWeatherCachedAt < 10 * 60_000L) {
            return R.ok(cached);
        }
        Map<String, Object> fresh = loadSpaceWeather();
        if (fresh.get("error") == null) {
            spaceWeatherCache = fresh;
            spaceWeatherCachedAt = now;
        }
        return R.ok(fresh);
    }

    private Map<String, Object> loadSpaceWeather() {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("source", "noaa-swpc");
        out.put("note", "Kp 是全球地磁活动指数，不是测点总场，也不能解释地壳磁异常");
        try {
            HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("https://services.swpc.noaa.gov/products/noaa-planetary-k-index.json"))
                .timeout(Duration.ofSeconds(6))
                .header("Accept", "application/json")
                .header("User-Agent", "MAG-GeoAgent/1.0")
                .GET()
                .build();
            HttpResponse<String> response = SPACE_WEATHER_HTTP.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                out.put("error", "空间天气暂不可用");
                return out;
            }
            JsonNode root = objectMapper.readTree(response.body());
            List<Double> samples = new ArrayList<>();
            List<String> times = new ArrayList<>();
            if (!readKpSamples(root, samples, times)) {
                out.put("error", "空间天气暂不可用");
                return out;
            }
            Double latest = null;
            Double max = null;
            String observedAt = null;
            int from = Math.max(0, samples.size() - 8);
            for (int i = from; i < samples.size(); i++) {
                double value = samples.get(i);
                latest = value;
                if (max == null || value > max) {
                    max = value;
                }
                observedAt = times.get(i);
            }
            if (latest == null) {
                out.put("error", "空间天气暂不可用");
                return out;
            }
            out.put("latestKp", latest);
            out.put("maxKpRecent", max);
            out.put("stormWindow", latest >= 5.0);
            out.put("observedAt", observedAt);
            return out;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            out.put("error", "空间天气暂不可用");
            return out;
        } catch (Exception e) {
            out.put("error", "空间天气暂不可用");
            return out;
        }
    }

    /**
     * NOAA 现行文件是对象数组 {@code {time_tag,Kp}}；旧文件是首行表头的二维数组。
     * 按文件顺序收集，调用方只取最近 8 个（约 24 小时）。
     */
    static boolean readKpSamples(JsonNode root, List<Double> samples, List<String> times) {
        if (root == null || !root.isArray() || root.isEmpty()) {
            return false;
        }
        JsonNode first = root.get(0);
        if (first.isObject()) {
            for (JsonNode row : root) {
                Double value = kpValue(row.get("Kp"));
                if (value == null) {
                    continue;
                }
                samples.add(value);
                times.add(textOrNull(row.get("time_tag")));
            }
            return !samples.isEmpty();
        }
        if (!first.isArray()) {
            return false;
        }
        int kpCol = -1;
        int timeCol = -1;
        for (int c = 0; c < first.size(); c++) {
            String name = first.get(c).asText("");
            if ("Kp".equalsIgnoreCase(name)) {
                kpCol = c;
            }
            if ("time_tag".equalsIgnoreCase(name)) {
                timeCol = c;
            }
        }
        if (kpCol < 0) {
            return false;
        }
        for (int i = 1; i < root.size(); i++) {
            JsonNode row = root.get(i);
            if (!row.isArray() || row.size() <= kpCol) {
                continue;
            }
            Double value = kpValue(row.get(kpCol));
            if (value == null) {
                continue;
            }
            samples.add(value);
            times.add(timeCol >= 0 && row.size() > timeCol ? textOrNull(row.get(timeCol)) : null);
        }
        return !samples.isEmpty();
    }

    private static Double kpValue(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        if (node.isNumber()) {
            return node.asDouble();
        }
        try {
            String text = node.asText("").trim();
            if (text.isEmpty()) {
                return null;
            }
            return Double.parseDouble(text);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String textOrNull(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        String text = node.asText("");
        text = text.trim();
        return text.isEmpty() ? null : text;
    }

    @GetMapping("/monitor/snapshot-all")
    public R<Map<String, Object>> monitorSnapshotAll() {
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("cacheSize", distinctDeviceCount());
        vo.put("recentCount", recent(null, null, 1).size());
        return R.ok(vo);
    }

    @GetMapping("/gateway/live/metrics")
    public R<Map<String, Object>> gatewayLiveMetrics() {
        return R.ok(gatewayMetricsProxy.fetchGatewayMetrics());
    }

    private int distinctDeviceCount() {
        java.util.Set<String> devices = new java.util.HashSet<>();
        for (SysDeviceTelemetry row : telemetryMapper.selectRecentDesc(RECENT_BUFFER_MAX)) {
            if (row.getDeviceId() != null) {
                devices.add(row.getDeviceId());
            }
        }
        return devices.size();
    }

    @GetMapping("/gateway/live/summary")
    public R<Map<String, Object>> gatewayLiveSummary() {
        List<JsonNode> conns = domainReads.list("device", "listRecentConnections", java.util.Map.of("limit", 500));
        long online = conns.stream().filter(c -> {
            String status = c.path("status").asText("");
            return "ONLINE".equalsIgnoreCase(status) || "CONNECTED".equalsIgnoreCase(status);
        }).count();
        List<MagTransferJob> transfers = transferJobMapper.selectList(
            new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<MagTransferJob>()
                .orderByDesc(MagTransferJob::getCreatedAt).last("LIMIT 200"));
        long transferring = transfers.stream().filter(t -> t.getStatus() != null
            && (t.getStatus().contains("传输") || "TRANSFERRING".equalsIgnoreCase(t.getStatus()))).count();

        Map<String, Object> metrics = gatewayMetricsProxy.fetchGatewayMetrics();
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("onlineConnections", online);
        vo.put("totalConnections", conns.size());
        vo.put("transferringJobs", transferring);
        vo.put("totalTransferJobs", transfers.size());
        vo.put("gatewayMetrics", metrics);
        vo.put("recentMessages", recent(null, null, 40));
        return R.ok(vo);
    }

    @PostMapping("/monitor/trace/send")
    public R<Map<String, Object>> traceSend(@RequestBody TraceSendRequest req) {
        long at = System.currentTimeMillis();
        String deviceId = req.getDeviceId() != null ? req.getDeviceId() : "trace-dev";
        String pointCode = req.getPointCode() != null ? req.getPointCode() : "mag-bx";
        Object value = req.getValue() != null ? req.getValue() : 45000;

        IngestMessage msg = new IngestMessage();
        msg.setDeviceId(deviceId);
        msg.setPointCode(pointCode);
        msg.setValue(value);
        msg.setTimestamp(at);
        msg.setQuality("GOOD");
        msg.setType("TELEMETRY");

        long persistedBefore = ingestService.persistedCount();
        IngestRequest ing = new IngestRequest();
        ing.setMessages(List.of(msg));
        // R3：ingest 已改为异步批量落库，同步自检需等待落库完成（有界 2s）后再读 delta
        ingestService.ingestAndAwait(ing, 2000L);
        long persistedDelta = ingestService.persistedCount() - persistedBefore;

        List<Map<String, Object>> layers = new ArrayList<>();
        layers.add(layer("access", true, "HTTP trace → ingest"));
        layers.add(layer("message", persistedDelta > 0, "persisted " + persistedDelta));
        layers.add(layer("pipeline", true, "ingest received=" + ingestService.receivedCount()
            + " persisted=" + ingestService.persistedCount()));
        Map<String, Object> latest = latestByDevice(deviceId);
        Object cacheValue = latest == null ? null : latest.get("value");
        layers.add(layer("cache", cacheValue != null,
            cacheValue == null ? "miss" : "db hit " + cacheValue));

        Map<String, Object> echoed = new LinkedHashMap<>();
        echoed.put("deviceId", deviceId);
        echoed.put("pointCode", pointCode);
        echoed.put("pointName", null);
        echoed.put("value", value);
        echoed.put("timestamp", at);
        echoed.put("quality", "GOOD");
        echoed.put("type", "TELEMETRY");

        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("at", at);
        vo.put("message", echoed);
        vo.put("layers", layers);
        return R.ok(vo);
    }

    // ---------- 内部：旧 MagTelemetryRecentBuffer.recent 逐语义 ----------

    private List<Map<String, Object>> recent(String dev, Long sinceMs, int limit) {
        int cap = Math.min(Math.max(limit, 1), 120);
        List<SysDeviceTelemetry> rows = telemetryMapper.selectRecentDesc(RECENT_BUFFER_MAX);
        List<Map<String, Object>> out = new ArrayList<>(cap);
        for (SysDeviceTelemetry row : rows) {
            if (out.size() >= cap) {
                break;
            }
            String rowDevice = row.getDeviceId();
            if (dev != null && !dev.isBlank() && rowDevice != null && !dev.equals(rowDevice)) {
                continue;
            }
            Map<String, Object> parsed = parseJson(row.getDataJson());
            Long ts = toEpochMs(parsed, row.getTs());
            if (sinceMs != null && ts != null && ts <= sinceMs) {
                continue;
            }
            out.add(toRow(rowDevice, parsed, row.getDataType(), ts));
        }
        Collections.reverse(out);
        return out;
    }

    private Map<String, Object> latestByDevice(String deviceId) {
        for (SysDeviceTelemetry row : telemetryMapper.selectRecentDesc(RECENT_BUFFER_MAX)) {
            if (deviceId.equals(row.getDeviceId())) {
                Map<String, Object> parsed = parseJson(row.getDataJson());
                return toRow(row.getDeviceId(), parsed, row.getDataType(), toEpochMs(parsed, row.getTs()));
            }
        }
        return null;
    }

    private Map<String, Object> toRow(String deviceId, Map<String, Object> parsed, String dataType, Long ts) {
        String pointCode = parsed == null ? null : asString(parsed.get("pointCode"));
        Object type = parsed == null ? null : parsed.get("type");
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("deviceId", deviceId);
        row.put("pointCode", pointCode);
        row.put("pointName", parsed == null ? null : parsed.get("pointName"));
        row.put("value", parsed == null ? null : parsed.get("value"));
        row.put("timestamp", ts);
        row.put("type", type != null ? type
            : (dataType != null ? dataType.toUpperCase() : "TELEMETRY"));
        row.put("category", categorize(pointCode));
        return row;
    }

    private Map<String, Object> parseJson(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(json, Map.class);
        } catch (Exception e) {
            return null;
        }
    }

    private static Long toEpochMs(Map<String, Object> parsed, LocalDateTime ts) {
        if (parsed != null) {
            Object v = parsed.get("timestamp");
            if (v instanceof Number num) {
                return num.longValue();
            }
            if (v instanceof String s) {
                try {
                    return Long.parseLong(s);
                } catch (NumberFormatException ignore) {
                    // 落到行时间
                }
            }
        }
        return ts == null ? null : ts.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
    }

    private static String asString(Object v) {
        return v == null ? null : String.valueOf(v);
    }

    /** 旧 MagTelemetryRecentBuffer.categorize 逐字移植。 */
    static String categorize(String pointCode) {
        if (pointCode == null) {
            return "telemetry";
        }
        String p = pointCode.toLowerCase();
        if (p.contains("battery") || p.contains("heartbeat") || p.contains("status")) {
            return "heartbeat";
        }
        if (p.contains("gnss") || p.contains("lat") || p.contains("lon") || p.contains("fix")) {
            return "gnss";
        }
        if (p.contains("imu") || p.contains("accel") || p.contains("gyro")) {
            return "imu";
        }
        if (p.contains("nav") || p.contains("pl") || p.contains("protection")) {
            return "nav";
        }
        if (p.contains("mag") || p.contains("bx") || p.contains("by") || p.contains("bz")) {
            return "magnetic";
        }
        return "telemetry";
    }

    private static String textOrNull(JsonNode node, String field) {
        JsonNode value = node == null ? null : node.get(field);
        return value == null || value.isNull() ? null : value.asText();
    }

    private static Map<String, Object> layer(String name, boolean ok, String detail) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("layer", name);
        m.put("ok", ok);
        m.put("detail", detail);
        return m;
    }

    /** 旧 MagStreamMonitorController.TraceSendRequest 逐字段对齐（含默认值）。 */
    @Data
    public static class TraceSendRequest {
        private String deviceId = "trace-dev";
        private String pointCode = "mag-bx";
        private Object value = 45000;
    }
}
