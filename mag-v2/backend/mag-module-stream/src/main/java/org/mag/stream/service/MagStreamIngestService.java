package org.mag.stream.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.mag.stream.domain.entity.MagTelemetryIngestItem;
import org.mag.stream.domain.entity.SysDeviceTelemetry;
import org.mag.stream.domain.mapper.MagTelemetryIngestItemMapper;
import org.mag.stream.domain.mapper.SysDeviceTelemetryMapper;
import org.mag.stream.model.IngestMessage;
import org.mag.stream.model.IngestRequest;
import org.mag.stream.worker.MagTelemetryOutboxWorker;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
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
 * ingest 管线：归一化后按 {@code mag.stream.ingest.mode} 分流——
 * {@code memory}（默认）→ {@link MagIngestWriter} 进程内队列；
 * {@code outbox} → 写入 {@code telemetry_ingest_item}，由 {@link MagTelemetryOutboxWorker} 跨进程落库。
 */
@Slf4j
@Service
@ConditionalOnProperty(prefix = "mag.stream", name = "api-enabled", havingValue = "true", matchIfMissing = true)
public class MagStreamIngestService {

    private final ObjectProvider<MagIngestWriter> writerProvider;
    private final ObjectProvider<MagTelemetryOutboxWorker> outboxWorkerProvider;
    private final MagTelemetryIngestItemMapper outboxMapper;
    private final SysDeviceTelemetryMapper telemetryMapper;
    private final ObjectMapper objectMapper;

    @Value("${mag.stream.ingest.mode:memory}")
    private String ingestMode;

    private final AtomicLong received = new AtomicLong();
    private final AtomicLong rejected = new AtomicLong();
    private final AtomicLong outboxFailed = new AtomicLong();
    private final long startedAt = System.currentTimeMillis();

    private volatile String lastDevice;
    private volatile String lastType;
    private volatile long lastTs;

    public MagStreamIngestService(ObjectProvider<MagIngestWriter> writerProvider,
                                  ObjectProvider<MagTelemetryOutboxWorker> outboxWorkerProvider,
                                  MagTelemetryIngestItemMapper outboxMapper,
                                  SysDeviceTelemetryMapper telemetryMapper,
                                  ObjectMapper objectMapper) {
        this.writerProvider = writerProvider;
        this.outboxWorkerProvider = outboxWorkerProvider;
        this.outboxMapper = outboxMapper;
        this.telemetryMapper = telemetryMapper;
        this.objectMapper = objectMapper;
    }

    private boolean outboxMode() {
        return "outbox".equalsIgnoreCase(ingestMode);
    }

    /**
     * 归一化并入队/投递 Outbox。
     *
     * @return true = 本批全部接受；false = 部分/全部因背压被丢弃（仅 memory 模式）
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
                markNormalizeFailed();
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
                markNormalizeFailed();
                log.warn("ingest serialize failed device={} point={}: {}", deviceId, m.getPointCode(), e.getMessage());
            }
        }
        if (rows.isEmpty()) {
            return true;
        }
        if (outboxMode()) {
            int accepted = enqueueOutbox(rows);
            received.addAndGet(accepted);
            return accepted == rows.size();
        }
        MagIngestWriter writer = writerProvider.getIfAvailable();
        if (writer == null) {
            log.error("ingest mode=memory but MagIngestWriter missing");
            return false;
        }
        int accepted = writer.offer(rows);
        received.addAndGet(accepted);
        return accepted == rows.size();
    }

    private int enqueueOutbox(List<SysDeviceTelemetry> rows) {
        LocalDateTime now = LocalDateTime.now();
        List<MagTelemetryIngestItem> items = new ArrayList<>(rows.size());
        for (SysDeviceTelemetry row : rows) {
            MagTelemetryIngestItem item = new MagTelemetryIngestItem();
            item.setDeviceId(row.getDeviceId());
            item.setDataType(row.getDataType());
            item.setDataJson(row.getDataJson());
            item.setTs(row.getTs());
            item.setNextAttemptAt(now);
            item.setCreatedAt(now);
            item.setUpdatedAt(now);
            items.add(item);
        }
        try {
            return outboxMapper.insertBatchPending(items);
        } catch (Exception e) {
            log.warn("ingest outbox enqueue failed (rows={}): {}", rows.size(), e.getMessage());
            outboxFailed.addAndGet(rows.size());
            return 0;
        }
    }

    /**
     * 入队并等待落库完成（供同步自检路径）。
     */
    public void ingestAndAwait(IngestRequest body, long timeoutMs) {
        if (!outboxMode()) {
            ingest(body);
            MagIngestWriter writer = writerProvider.getIfAvailable();
            if (writer != null) {
                writer.awaitIdle(timeoutMs);
            }
            return;
        }
        long before = countOutboxPending();
        ingest(body);
        long deadline = System.currentTimeMillis() + Math.max(0L, timeoutMs);
        while (System.currentTimeMillis() < deadline) {
            if (countOutboxPending() <= before) {
                return;
            }
            try {
                Thread.sleep(20L);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    private long countOutboxPending() {
        return outboxMapper.selectCount(Wrappers.<MagTelemetryIngestItem>lambdaQuery()
            .in(MagTelemetryIngestItem::getStatus, "PENDING", "RETRYING", "RUNNING"));
    }

    private void markNormalizeFailed() {
        if (outboxMode()) {
            outboxFailed.incrementAndGet();
        } else {
            MagIngestWriter writer = writerProvider.getIfAvailable();
            if (writer != null) {
                writer.markFailed();
            }
        }
    }

    public void markRejected() {
        rejected.incrementAndGet();
    }

    public long receivedCount() {
        return received.get();
    }

    public long persistedCount() {
        if (outboxMode()) {
            MagTelemetryOutboxWorker w = outboxWorkerProvider.getIfAvailable();
            return w != null ? w.persisted() : 0L;
        }
        MagIngestWriter writer = writerProvider.getIfAvailable();
        return writer != null ? writer.persisted() : 0L;
    }

    public long failedCount() {
        if (outboxMode()) {
            MagTelemetryOutboxWorker w = outboxWorkerProvider.getIfAvailable();
            long workerFailed = w != null ? w.failed() : 0L;
            return workerFailed + outboxFailed.get();
        }
        MagIngestWriter writer = writerProvider.getIfAvailable();
        return writer != null ? writer.failed() : outboxFailed.get();
    }

    public long droppedCount() {
        if (outboxMode()) {
            return 0L;
        }
        MagIngestWriter writer = writerProvider.getIfAvailable();
        return writer != null ? writer.dropped() : 0L;
    }

    public Map<String, Object> metrics() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("ingestMode", outboxMode() ? "outbox" : "memory");
        m.put("ingestReceived", received.get());
        m.put("ingestPersisted", persistedCount());
        m.put("ingestRejected", rejected.get());
        m.put("ingestFailed", failedCount());
        m.put("ingestDropped", droppedCount());
        if (outboxMode()) {
            MagTelemetryOutboxWorker w = outboxWorkerProvider.getIfAvailable();
            m.put("ingestBatches", w != null ? w.batches() : 0L);
            m.put("ingestQueueDepth", countOutboxPending());
            m.put("ingestQueueCapacity", -1);
        } else {
            MagIngestWriter writer = writerProvider.getIfAvailable();
            m.put("ingestBatches", writer != null ? writer.batches() : 0L);
            m.put("ingestQueueDepth", writer != null ? writer.queueDepth() : 0);
            m.put("ingestQueueCapacity", writer != null ? writer.queueCapacity() : 0);
        }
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
