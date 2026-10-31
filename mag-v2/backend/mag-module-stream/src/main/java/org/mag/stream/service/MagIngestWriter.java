package org.mag.stream.service;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.mag.stream.domain.entity.SysDeviceTelemetry;
import org.mag.stream.domain.mapper.SysDeviceTelemetryMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * R3 ingest 写侧背压管线：有界队列 + 专用线程池 + 批量落库。
 *
 * <p>解决问题：旧实现 {@code MagStreamIngestService.ingest()} 在 Tomcat 请求线程内
 * 逐条 {@code insert}，大流量注入时请求线程全部阻塞在 DB 写，CRUD 面 P99 退化。</p>
 *
 * <p>隔离模型：请求线程只做 O(1) {@link #offer(List)} 入队；落库由本类自有的
 * {@code mag-ingest-writer} 线程池消费，批量合并为多值 INSERT。因此 ingest 与
 * CRUD 走不同线程，互不阻塞。</p>
 *
 * <p>背压：队列容量有界；队满时新行被丢弃并计入 {@code dropped}（不阻塞调用方，
 * 亦不反压网关心跳）。可选秒窗限流 {@code mag.stream.ingest.max-rate-per-sec}
 * （默认 0=关，保持旧行为）。</p>
 *
 * <p>可靠性：队列行全部落库或失败后 {@code completed} 才推进；单批失败按行回退
 * （坏行失败、其余照落）。{@code @PreDestroy} 优雅停机并排空队列（重启不丢已收数据）。</p>
 *
 * @author mag-v2
 */
@Slf4j
@Component
@ConditionalOnProperty(prefix = "mag.stream.ingest", name = "mode", havingValue = "memory", matchIfMissing = true)
public class MagIngestWriter {

    private final SysDeviceTelemetryMapper telemetryMapper;
    private final MagFrameWriter frameWriter;

    /** 有界队列容量（行）。 */
    @Value("${mag.stream.ingest.queue-capacity:20000}")
    private int queueCapacity;

    /** 单批最大行数（多值 INSERT 的 VALUES 个数）。 */
    @Value("${mag.stream.ingest.batch-size:500}")
    private int batchSize;

    /** 空队列时的最长等待（毫秒）——超过即触发一次 flush，压低落库延迟。 */
    @Value("${mag.stream.ingest.flush-interval-ms:200}")
    private int flushIntervalMs;

    /** 落库线程数（1 = 单写者，天然有序合并；>1 = 并发批写）。 */
    @Value("${mag.stream.ingest.threads:1}")
    private int threads;

    /** 秒窗限流上限（行/秒）；0 或负 = 不限流。 */
    @Value("${mag.stream.ingest.max-rate-per-sec:0}")
    private int maxRatePerSec;

    private BlockingQueue<SysDeviceTelemetry> queue;
    private ExecutorService workers;
    private volatile boolean running;

    private final AtomicLong persisted = new AtomicLong();
    private final AtomicLong failed = new AtomicLong();
    private final AtomicLong dropped = new AtomicLong();
    private final AtomicLong batches = new AtomicLong();
    /** 已入队行数（不含被丢弃行）。 */
    private final AtomicLong enqueued = new AtomicLong();
    /** 已处理行数（落库成功 + 失败），用于 awaitIdle 判定。 */
    private final AtomicLong completed = new AtomicLong();

    /** 秒窗限流状态。 */
    private final AtomicLong rateWindowSec = new AtomicLong(-1L);
    private final AtomicLong rateWindowCount = new AtomicLong();

    /** 背压告警节流间隔（毫秒），避免丢弃风暴刷屏。 */
    private static final long WARN_INTERVAL_MS = 10_000L;
    private final AtomicLong lastDropWarnMs = new AtomicLong(0L);
    private final AtomicLong lastDepthWarnMs = new AtomicLong(0L);

    public MagIngestWriter(SysDeviceTelemetryMapper telemetryMapper, MagFrameWriter frameWriter) {
        this.telemetryMapper = telemetryMapper;
        this.frameWriter = frameWriter;
    }

    @PostConstruct
    void start() {
        this.batchSize = Math.max(1, batchSize);
        this.queueCapacity = Math.max(this.batchSize, queueCapacity);
        this.threads = Math.max(1, Math.min(threads, 8));
        this.flushIntervalMs = Math.max(10, flushIntervalMs);
        this.queue = new ArrayBlockingQueue<>(this.queueCapacity);
        this.running = true;
        this.workers = Executors.newFixedThreadPool(this.threads, r -> {
            Thread t = new Thread(r, "mag-ingest-writer");
            t.setDaemon(true);
            return t;
        });
        for (int i = 0; i < this.threads; i++) {
            this.workers.execute(this::drainLoop);
        }
        log.info("ingest 写管线启动: queue={} batch={} threads={} flushMs={} rate={}",
            this.queueCapacity, this.batchSize, this.threads, this.flushIntervalMs,
            maxRatePerSec > 0 ? maxRatePerSec + "/s" : "off");
    }

    @PreDestroy
    void stop() {
        running = false;
        if (workers == null) {
            return;
        }
        workers.shutdown();
        try {
            if (!workers.awaitTermination(flushIntervalMs * 10L + 3000L, TimeUnit.MILLISECONDS)) {
                workers.shutdownNow();
            }
        } catch (InterruptedException e) {
            workers.shutdownNow();
            Thread.currentThread().interrupt();
        }
        log.info("ingest 写管线停止: persisted={} failed={} dropped={} batches={}",
            persisted.get(), failed.get(), dropped.get(), batches.get());
    }

    /**
     * 逐行入队（队列满即丢弃该行，不阻塞）。返回成功入队行数。
     */
    public int offer(List<SysDeviceTelemetry> rows) {
        if (rows == null || rows.isEmpty()) {
            return 0;
        }
        int accepted = 0;
        int rejected = 0;
        for (SysDeviceTelemetry row : rows) {
            if (!rateAllowed()) {
                dropped.incrementAndGet();
                rejected++;
                continue;
            }
            if (queue.offer(row)) {
                accepted++;
            } else {
                dropped.incrementAndGet();
                rejected++;
            }
        }
        if (accepted > 0) {
            enqueued.addAndGet(accepted);
        }
        if (rejected > 0) {
            warnDropThrottled(rejected);
        } else {
            warnDepthThrottled();
        }
        return accepted;
    }

    /** 丢弃告警（节流）：让「丢数据」成为可见事件而非静默。 */
    private void warnDropThrottled(int rejected) {
        long now = System.currentTimeMillis();
        long last = lastDropWarnMs.get();
        if (now - last >= WARN_INTERVAL_MS && lastDropWarnMs.compareAndSet(last, now)) {
            log.warn("ingest 背压丢弃: 本次 {} 行, 累计 dropped={} persisted={} queue={}/{} (告警节流 {}s)",
                rejected, dropped.get(), persisted.get(), queue.size(), queueCapacity, WARN_INTERVAL_MS / 1000);
        }
    }

    /** 队列高水位（>=80%）告警，节流；用于在丢弃发生前提前暴露积压。 */
    private void warnDepthThrottled() {
        int depth = queue == null ? 0 : queue.size();
        if (depth < (int) (queueCapacity * 0.8)) {
            return;
        }
        long now = System.currentTimeMillis();
        long last = lastDepthWarnMs.get();
        if (now - last >= WARN_INTERVAL_MS && lastDepthWarnMs.compareAndSet(last, now)) {
            log.warn("ingest 队列高水位: {}/{} ({:.0f}%), 累计 dropped={} (告警节流 {}s)",
                depth, queueCapacity, depth * 100.0 / queueCapacity, dropped.get(), WARN_INTERVAL_MS / 1000);
        }
    }

    /**
     * 等待队列排空且所有已入队行处理完毕（供同步自检路径使用）。
     *
     * @return true = 在超时内排空；false = 超时仍有在途
     */
    public boolean awaitIdle(long timeoutMs) {
        long deadline = System.currentTimeMillis() + Math.max(0L, timeoutMs);
        while (System.currentTimeMillis() < deadline) {
            if (queue.isEmpty() && completed.get() >= enqueued.get()) {
                return true;
            }
            try {
                Thread.sleep(5L);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        return queue.isEmpty() && completed.get() >= enqueued.get();
    }

    private boolean rateAllowed() {
        if (maxRatePerSec <= 0) {
            return true;
        }
        long sec = System.currentTimeMillis() / 1000L;
        if (rateWindowSec.get() != sec) {
            synchronized (this) {
                if (rateWindowSec.get() != sec) {
                    rateWindowSec.set(sec);
                    rateWindowCount.set(0L);
                }
            }
        }
        return rateWindowCount.incrementAndGet() <= maxRatePerSec;
    }

    private void drainLoop() {
        List<SysDeviceTelemetry> batch = new ArrayList<>(batchSize);
        while (running || !queue.isEmpty()) {
            try {
                SysDeviceTelemetry first = queue.poll(flushIntervalMs, TimeUnit.MILLISECONDS);
                if (first == null) {
                    continue;
                }
                batch.clear();
                batch.add(first);
                queue.drainTo(batch, batchSize - 1);
                persist(batch);
                completed.addAndGet(batch.size());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            } catch (Exception e) {
                log.warn("ingest 写循环异常: {}", e.getMessage());
            }
        }
    }

    /** 批量落库；整批失败则按行回退，坏行计入 failed、其余照落。 */
    private void persist(List<SysDeviceTelemetry> batch) {
        persistTelemetry(batch);
        frameWriter.write(batch);
    }

    private void persistTelemetry(List<SysDeviceTelemetry> batch) {
        if (batch.isEmpty()) {
            return;
        }
        try {
            int n = telemetryMapper.insertBatch(batch);
            persisted.addAndGet(n > 0 ? n : batch.size());
            batches.incrementAndGet();
        } catch (Exception e) {
            log.warn("ingest 批量落库失败(rows={})，按行回退: {}", batch.size(), e.getMessage());
            for (SysDeviceTelemetry row : batch) {
                try {
                    telemetryMapper.insert(row);
                    persisted.incrementAndGet();
                } catch (Exception ex) {
                    failed.incrementAndGet();
                    log.warn("ingest 单行落库失败 device={}: {}", row.getDeviceId(), ex.getMessage());
                }
            }
            batches.incrementAndGet();
        }
    }

    /** 归一化/序列化阶段即判定失败的一次计数（缺设备号、JSON 序列化失败）。 */
    public void markFailed() {
        failed.incrementAndGet();
    }

    public long persisted() {
        return persisted.get();
    }

    public long failed() {
        return failed.get();
    }

    public long dropped() {
        return dropped.get();
    }

    public long batches() {
        return batches.get();
    }

    public int queueDepth() {
        return queue == null ? 0 : queue.size();
    }

    public int queueCapacity() {
        return queueCapacity;
    }
}
