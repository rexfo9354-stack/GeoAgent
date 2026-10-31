package org.mag.product.worker;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.mag.infra.reliability.MagReliabilityEventCounters;
import org.mag.product.entity.MagProdJob;
import org.mag.product.mapper.MagProdJobMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * 产品生产作业 Worker（阶段1）。
 *
 * <p>在线 API 留在 mag-server；本组件在 {@code mag-product-worker} 中启用。
 * 执行委托 {@link MagProdJobExecutor}（默认 {@link MagAlgoPipelineExecutor}）。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "mag.product.worker", name = "enabled", havingValue = "true")
public class MagProdJobWorker {

    private final MagProdJobMapper prodJobMapper;
    private final MagProdJobExecutor jobExecutor;
    private final MagReliabilityEventCounters reliabilityCounters;

    @Value("${mag.product.worker.id:}")
    private String configuredWorkerId;

    @Value("${mag.product.worker.poll-batch:10}")
    private int batchLimit;

    @Value("${mag.product.worker.lease-ms:60000}")
    private long leaseMs;

    @Value("${mag.product.worker.max-retries:3}")
    private int maxRetries;

    @Value("${mag.product.worker.retry-backoff-ms:10000}")
    private long backoffMs;

    private volatile String workerId;

    @Scheduled(fixedDelayString = "${mag.product.worker.poll-ms:3000}")
    public void pump() {
        ensureWorkerId();
        LocalDateTime now = LocalDateTime.now();
        List<MagProdJob> due = prodJobMapper.selectDue(now, batchLimit);
        if (due.isEmpty()) {
            return;
        }
        for (MagProdJob job : due) {
            if (!claim(job, now)) {
                continue;
            }
            try {
                execute(job);
            } catch (Exception e) {
                failOrRetry(job, e.getMessage(), LocalDateTime.now());
            }
        }
    }

    private void ensureWorkerId() {
        if (workerId != null) {
            return;
        }
        if (configuredWorkerId != null && !configuredWorkerId.isBlank()) {
            workerId = configuredWorkerId.trim();
        } else {
            workerId = "pw-" + UUID.randomUUID().toString().substring(0, 8);
        }
        log.info("product worker id={}", workerId);
    }

    private boolean claim(MagProdJob job, LocalDateTime now) {
        LocalDateTime lease = now.plusNanos(leaseMs * 1_000_000L);
        int n = prodJobMapper.claim(job.getId(), job.getStatus(), job.getNextAttemptAt(),
            lease, workerId, now);
        return n == 1;
    }

    private void execute(MagProdJob job) throws Exception {
        jobExecutor.execute(job, (stage, progress) -> {
            LocalDateTime now = LocalDateTime.now();
            LocalDateTime lease = now.plusNanos(leaseMs * 1_000_000L);
            prodJobMapper.updateRunResult(job.getId(), "RUNNING", progress, stage,
                null, null, lease, lease, now);
            log.debug("prod_job {} stage={} progress={}", job.getId(), stage, progress);
        });
        LocalDateTime done = LocalDateTime.now();
        prodJobMapper.updateRunResult(job.getId(), "SUCCEEDED", 100, "product",
            null, null, done, null, done);
        log.info("prod_job {} SUCCEEDED by {}", job.getId(), workerId);
    }

    private void failOrRetry(MagProdJob job, String message, LocalDateTime now) {
        int retry = (job.getRetryCount() == null ? 0 : job.getRetryCount()) + 1;
        String err = message == null ? "worker error" : message;
        if (err.length() > 500) {
            err = err.substring(0, 500);
        }
        if (retry >= maxRetries) {
            prodJobMapper.updateRunResult(job.getId(), "FAILED", job.getProgress(), job.getStage(),
                err, retry, now, null, now);
            reliabilityCounters.deadLetter("prod_job", "max_retries");
            log.warn("prod_job {} FAILED after {} retries: {}", job.getId(), retry, err);
        } else {
            LocalDateTime next = now.plusNanos(backoffMs * 1_000_000L);
            prodJobMapper.updateRunResult(job.getId(), "RETRYING", job.getProgress(), job.getStage(),
                err, retry, next, null, now);
            log.info("prod_job {} RETRYING attempt {} next={}", job.getId(), retry, next);
        }
    }
}
