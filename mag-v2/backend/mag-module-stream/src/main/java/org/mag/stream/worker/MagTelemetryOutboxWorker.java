package org.mag.stream.worker;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.mag.infra.reliability.MagReliabilityEventCounters;
import org.mag.stream.domain.entity.MagTelemetryIngestItem;
import org.mag.stream.domain.entity.SysDeviceTelemetry;
import org.mag.stream.domain.mapper.MagTelemetryIngestItemMapper;
import org.mag.stream.domain.mapper.SysDeviceTelemetryMapper;
import org.mag.stream.service.MagFrameWriter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 遥测 Outbox 消费者（阶段1）：认领 {@code telemetry_ingest_item} → 批量写入
 * {@code sys_device_telemetry} → 删除 Outbox 行。
 *
 * <p>在线 {@code /mag/stream/ingest} 留在 mag-server；本组件在
 * {@code mag-telemetry-worker}（或单进程 mode=outbox 且 worker-enabled）启用。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "mag.stream.ingest", name = "worker-enabled", havingValue = "true")
public class MagTelemetryOutboxWorker {

    private final MagTelemetryIngestItemMapper outboxMapper;
    private final SysDeviceTelemetryMapper telemetryMapper;
    private final MagReliabilityEventCounters reliabilityCounters;
    private final MagFrameWriter frameWriter;

    @Value("${mag.stream.ingest.worker-id:}")
    private String configuredWorkerId;

    @Value("${mag.stream.ingest.worker-batch:200}")
    private int batchLimit;

    @Value("${mag.stream.ingest.worker-lease-ms:30000}")
    private long leaseMs;

    @Value("${mag.stream.ingest.worker-max-retries:5}")
    private int maxRetries;

    @Value("${mag.stream.ingest.worker-backoff-ms:5000}")
    private long backoffMs;

    private volatile String workerId;
    private final AtomicLong persisted = new AtomicLong();
    private final AtomicLong failed = new AtomicLong();
    private final AtomicLong batches = new AtomicLong();

    @Scheduled(fixedDelayString = "${mag.stream.ingest.worker-poll-ms:500}")
    public void pump() {
        ensureWorkerId();
        LocalDateTime now = LocalDateTime.now();
        List<MagTelemetryIngestItem> due = outboxMapper.selectDue(now, batchLimit);
        if (due.isEmpty()) {
            return;
        }
        List<MagTelemetryIngestItem> claimed = new ArrayList<>();
        for (MagTelemetryIngestItem item : due) {
            LocalDateTime lease = now.plusNanos(leaseMs * 1_000_000L);
            if (outboxMapper.claim(item.getId(), item.getStatus(), item.getNextAttemptAt(),
                lease, workerId, now) == 1) {
                claimed.add(item);
            }
        }
        if (claimed.isEmpty()) {
            return;
        }
        persistClaimed(claimed);
    }

    private void persistClaimed(List<MagTelemetryIngestItem> claimed) {
        List<SysDeviceTelemetry> rows = new ArrayList<>(claimed.size());
        List<Long> ids = new ArrayList<>(claimed.size());
        for (MagTelemetryIngestItem item : claimed) {
            SysDeviceTelemetry row = new SysDeviceTelemetry();
            row.setDeviceId(item.getDeviceId());
            row.setDataType(item.getDataType());
            row.setDataJson(item.getDataJson());
            row.setTs(item.getTs());
            rows.add(row);
            ids.add(item.getId());
        }
        LocalDateTime now = LocalDateTime.now();
        try {
            frameWriter.write(rows);
            int n = telemetryMapper.insertBatch(rows);
            outboxMapper.deleteByIds(ids);
            persisted.addAndGet(n > 0 ? n : rows.size());
            batches.incrementAndGet();
            log.debug("telemetry outbox flushed rows={} by {}", rows.size(), workerId);
        } catch (org.mag.common.core.exception.ServiceException e) {
            log.warn("telemetry frame lookup unavailable, outbox will retry: {}", e.getMessage());
        } catch (Exception e) {
            log.warn("telemetry outbox batch failed (rows={}), fallback per-row: {}",
                rows.size(), e.getMessage());
            for (int i = 0; i < claimed.size(); i++) {
                MagTelemetryIngestItem item = claimed.get(i);
                SysDeviceTelemetry row = rows.get(i);
                try {
                    telemetryMapper.insert(row);
                    outboxMapper.deleteByIds(List.of(item.getId()));
                    persisted.incrementAndGet();
                } catch (Exception ex) {
                    failOrRetry(item, ex.getMessage(), now);
                }
            }
            batches.incrementAndGet();
        }
    }

    private void failOrRetry(MagTelemetryIngestItem item, String message, LocalDateTime now) {
        int retry = (item.getRetryCount() == null ? 0 : item.getRetryCount()) + 1;
        String err = message == null ? "persist error" : message;
        if (err.length() > 500) {
            err = err.substring(0, 500);
        }
        failed.incrementAndGet();
        if (retry >= maxRetries) {
            outboxMapper.updateResult(item.getId(), "FAILED", retry, err, now, now);
            reliabilityCounters.deadLetter("telemetry_ingest", "max_retries");
            log.warn("telemetry outbox item {} FAILED after {} retries: {}", item.getId(), retry, err);
        } else {
            LocalDateTime next = now.plusNanos(backoffMs * 1_000_000L);
            outboxMapper.updateResult(item.getId(), "RETRYING", retry, err, next, now);
        }
    }

    private void ensureWorkerId() {
        if (workerId != null) {
            return;
        }
        if (configuredWorkerId != null && !configuredWorkerId.isBlank()) {
            workerId = configuredWorkerId.trim();
        } else {
            workerId = "tw-" + UUID.randomUUID().toString().substring(0, 8);
        }
        log.info("telemetry outbox worker id={}", workerId);
    }

    public long persisted() {
        return persisted.get();
    }

    public long failed() {
        return failed.get();
    }

    public long batches() {
        return batches.get();
    }
}
