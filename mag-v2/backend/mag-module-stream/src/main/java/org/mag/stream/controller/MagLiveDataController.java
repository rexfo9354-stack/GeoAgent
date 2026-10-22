package org.mag.stream.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.mag.common.core.R;
import org.mag.domain.entity.MagGwConnection;
import org.mag.domain.entity.MagTransferJob;
import org.mag.domain.entity.SysDeviceTelemetry;
import org.mag.domain.mapper.MagGwConnectionMapper;
import org.mag.domain.mapper.MagPageMapper;
import org.mag.domain.mapper.MagTransferJobMapper;
import org.mag.domain.mapper.SysDeviceTelemetryMapper;
import org.mag.stream.model.IngestMessage;
import org.mag.stream.model.IngestRequest;
import org.mag.stream.service.MagGatewayMetricsProxyService;
import org.mag.stream.service.MagStreamIngestService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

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
@RequiredArgsConstructor
public class MagLiveDataController {

    /** 旧栈 MagTelemetryRecentBuffer.MAX（查询上限沿用同一容量口径）。 */
    private static final int RECENT_BUFFER_MAX = 800;

    private final MagStreamIngestService ingestService;
    private final MagGatewayMetricsProxyService gatewayMetricsProxy;
    private final SysDeviceTelemetryMapper telemetryMapper;
    private final MagPageMapper pageMapper;
    private final MagGwConnectionMapper gwConnectionMapper;
    private final MagTransferJobMapper transferJobMapper;
    private final ObjectMapper objectMapper;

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
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("devices", pageMapper.selectDeviceLatestPositions());
        return R.ok(vo);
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
        List<MagGwConnection> conns = gwConnectionMapper.selectList(
            new LambdaQueryWrapper<MagGwConnection>().orderByDesc(MagGwConnection::getConnectedAt).last("LIMIT 500"));
        long online = conns.stream().filter(c -> c.getStatus() != null
            && (c.getStatus().equalsIgnoreCase("ONLINE") || c.getStatus().equalsIgnoreCase("CONNECTED"))).count();
        List<MagTransferJob> transfers = transferJobMapper.selectList(
            new LambdaQueryWrapper<MagTransferJob>().orderByDesc(MagTransferJob::getCreatedAt).last("LIMIT 200"));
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

    @GetMapping("/dashboard/throughput-trend")
    public R<Map<String, Object>> dashboardThroughputTrend() {
        List<Map<String, Object>> ops = pageMapper.selectOpsMetrics();
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("telemetry", seriesByMetricType(ops, "cpu", 24, ingestService.receivedCount()));
        vo.put("gateway", seriesByMetricType(ops, "health", 24, ingestService.persistedCount()));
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

    /** 旧 MagLiveDataController.seriesByMetricType 逐语义移植。 */
    private static List<Double> seriesByMetricType(List<Map<String, Object>> ops, String metricType,
                                                   int n, long fallbackSeed) {
        List<Double> raw = new ArrayList<>();
        if (ops != null) {
            for (Map<String, Object> row : ops) {
                if (!metricType.equalsIgnoreCase(String.valueOf(row.get("metric_type")))) {
                    continue;
                }
                raw.add(toDouble(row.get("value")) / 100.0);
            }
        }
        if (raw.isEmpty() && fallbackSeed > 0) {
            double base = Math.min(0.95, 0.2 + (fallbackSeed % 50) / 100.0);
            for (int i = 0; i < n; i++) {
                raw.add(base);
            }
            return raw;
        }
        List<Double> out = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            out.add(raw.isEmpty() ? 0.25 : raw.get(i % raw.size()));
        }
        return out;
    }

    private static double toDouble(Object v) {
        if (v instanceof Number num) {
            return num.doubleValue();
        }
        try {
            return v == null ? 0.0 : Double.parseDouble(String.valueOf(v));
        } catch (NumberFormatException e) {
            return 0.0;
        }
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
