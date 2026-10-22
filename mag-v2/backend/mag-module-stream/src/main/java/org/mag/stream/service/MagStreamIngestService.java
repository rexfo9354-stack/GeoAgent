package org.mag.stream.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.mag.domain.entity.SysDeviceTelemetry;
import org.mag.domain.mapper.SysDeviceTelemetryMapper;
import org.mag.stream.model.IngestMessage;
import org.mag.stream.model.IngestRequest;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/**
 * ingest 管线（归一化 + 入队）→ {@link MagIngestWriter} 异步批量落库。
 *
 * <p>R3 变更：请求线程只做归一化（deviceId 解析 / 类型归一 / JSON 序列化 / 时间换算）
 * 与 O(1) 入队，落库交给 {@link MagIngestWriter} 的独立线程池；由此 ingest 大流量
 * 不再占用 Tomcat 请求线程，CRUD 面不受牵连。计数语义保持：{@code ingestReceived}
 * = 已入队行数，{@code ingestPersisted} = 已落库行数（异步后存在短时可观测滞后）。</p>
 *
 * @author mag-v2
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MagStreamIngestService {

    private final MagIngestWriter writer;
    private final SysDeviceTelemetryMapper telemetryMapper;
    private final ObjectMapper objectMapper;

    private final AtomicLong received = new AtomicLong();
    private final AtomicLong rejected = new AtomicLong();
    private final long startedAt = System.currentTimeMillis();

    private volatile String lastDevice;
    private volatile String lastType;
    private volatile long lastTs;

    /**
     * 归一化并入队（异步批量落库）。
     *
     * @return true = 本批全部入队；false = 部分/全部因背压（或限流）被丢弃
     */
    public boolean ingest(IngestRequest body) {
        if (body == null || body.getMessages() == null || body.getMessages().isEmpty()) {
            return true;
        }
        List<SysDeviceTelemetry> rows = new ArrayList<>(body.getMessages().size());
        for (IngestMessage m : body.getMessages()) {
            String deviceId = (m.getDeviceId() != null && !m.getDeviceId().isBlank())
                ? m.getDeviceId() : body.getDeviceId();
            if (deviceId == null || deviceId.isBlank()) {
                writer.markFailed();
                continue;
            }
            try {
                SysDeviceTelemetry row = new SysDeviceTelemetry();
                row.setDeviceId(deviceId);
                row.setDataType(normalizeType(m.getType()));
                row.setDataJson(objectMapper.writeValueAsString(m));
                row.setTs(toLocalDateTime(m.getTimestamp()));
                rows.add(row);
                lastDevice = deviceId;
                lastType = row.getDataType();
                lastTs = m.getTimestamp() > 0 ? m.getTimestamp() : System.currentTimeMillis();
            } catch (JsonProcessingException e) {
                writer.markFailed();
                log.warn("ingest serialize failed device={} point={}: {}", deviceId, m.getPointCode(), e.getMessage());
            }
        }
        int accepted = writer.offer(rows);
        received.addAndGet(accepted);
        return accepted == rows.size();
    }

    /**
     * 入队并等待落库完成（供同步自检路径，如 /mag/monitor/trace/send）。
     * 异步管线下的「写后可读」由本方法保证（有界等待）。
     */
    public void ingestAndAwait(IngestRequest body, long timeoutMs) {
        ingest(body);
        writer.awaitIdle(timeoutMs);
    }

    public void markRejected() {
        rejected.incrementAndGet();
    }

    /** ingest 已入队计数（/mag/monitor/telemetry/recent 的 pipelineReceived 语义源）。 */
    public long receivedCount() {
        return received.get();
    }

    /** ingest 已落库计数（throughput-trend 的 gateway 序列 fallbackSeed 语义源）。 */
    public long persistedCount() {
        return writer.persisted();
    }

    public long failedCount() {
        return writer.failed();
    }

    public long droppedCount() {
        return writer.dropped();
    }

    /**
     * 指标快照（/mag/monitor/metrics）。dbRows 为实时 COUNT，跨重启可证。
     */
    public Map<String, Object> metrics() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("ingestReceived", received.get());
        m.put("ingestPersisted", writer.persisted());
        m.put("ingestRejected", rejected.get());
        m.put("ingestFailed", writer.failed());
        m.put("ingestDropped", writer.dropped());
        m.put("ingestBatches", writer.batches());
        m.put("ingestQueueDepth", writer.queueDepth());
        m.put("ingestQueueCapacity", writer.queueCapacity());
        try {
            m.put("dbRows", telemetryMapper.selectCount(null));
        } catch (Exception e) {
            m.put("dbRows", -1);
        }
        m.put("lastDevice", lastDevice);
        m.put("lastType", lastType);
        m.put("lastTs", lastTs);
        m.put("uptimeSec", (System.currentTimeMillis() - startedAt) / 1000);
        return m;
    }

    private static String normalizeType(String type) {
        return (type == null || type.isBlank()) ? "telemetry" : type.toLowerCase();
    }

    private static LocalDateTime toLocalDateTime(long epochMs) {
        if (epochMs <= 0) {
            return LocalDateTime.now();
        }
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(epochMs), ZoneId.systemDefault());
    }
}
