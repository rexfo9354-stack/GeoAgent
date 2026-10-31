package org.mag.infra.reliability;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

/**
 * 阶段2：周期性采样三条 Outbox/作业表，暴露 Prometheus Gauge，并在死信/积压超阈时打告警日志。
 *
 * <p>建议仅在 mag-server 启用（读账号 mag_app）；Worker 进程关闭本采样避免重复时间序列。</p>
 */
@Slf4j
@Component
@ConditionalOnProperty(prefix = "mag.reliability", name = "outbox-metrics-enabled", havingValue = "true", matchIfMissing = true)
public class MagOutboxMetricsSampler {

    private final JdbcTemplate jdbc;
    private final ObjectProvider<MeterRegistry> meterRegistry;

    @Value("${mag.reliability.dead-letter-warn-threshold:1}")
    private long deadLetterWarnThreshold;

    @Value("${mag.reliability.backlog-warn-threshold:200}")
    private long backlogWarnThreshold;

    @Value("${mag.reliability.stale-accepted-warn-threshold:1}")
    private long staleAcceptedWarnThreshold;

    @Value("${mag.reliability.alert-throttle-ms:60000}")
    private long alertThrottleMs;

    /** 本进程只采样自己库里的表。默认不采样，避免连到别的 schema。 */
    @Value("${mag.reliability.sample-domains:none}")
    private String sampleDomains;

    private final AtomicReference<MagOutboxSnapshot> latest = new AtomicReference<>();

    private final AtomicLong missionPending = new AtomicLong();
    private final AtomicLong missionAccepted = new AtomicLong();
    private final AtomicLong missionFailed = new AtomicLong();
    private final AtomicLong missionTimeout = new AtomicLong();
    private final AtomicLong missionStaleAccepted = new AtomicLong();
    private final AtomicLong missionDupCmd = new AtomicLong();
    private final AtomicLong missionOldestAge = new AtomicLong(-1);

    private final AtomicLong telePending = new AtomicLong();
    private final AtomicLong teleRunning = new AtomicLong();
    private final AtomicLong teleFailed = new AtomicLong();
    private final AtomicLong teleOldestAge = new AtomicLong(-1);

    private final AtomicLong prodPending = new AtomicLong();
    private final AtomicLong prodRunning = new AtomicLong();
    private final AtomicLong prodFailed = new AtomicLong();
    private final AtomicLong prodOldestAge = new AtomicLong(-1);

    private final AtomicLong lastAlertMs = new AtomicLong(0);

    /**
     * 注意：必须从主 DataSource（MySQL 业务库）自建 JdbcTemplate，不能直接注入 JdbcTemplate——
     * mag-module-spatial 的 magPostgisJdbc 是容器中唯一的 JdbcTemplate bean，
     * 它会抑制主库 JdbcTemplate 自动配置，直接注入会打到 PostGIS 连接池。
     */
    public MagOutboxMetricsSampler(DataSource dataSource, ObjectProvider<MeterRegistry> meterRegistry) {
        this.jdbc = new JdbcTemplate(dataSource);
        this.meterRegistry = meterRegistry;
    }

    @PostConstruct
    void bindGauges() {
        MeterRegistry registry = meterRegistry.getIfAvailable();
        if (registry == null) {
            log.warn("MeterRegistry missing; outbox gauges not bound (REST snapshot still works)");
            return;
        }
        bind(registry, "mag_outbox_backlog", "mission_dispatch", "pending", missionPending);
        bind(registry, "mag_outbox_backlog", "mission_dispatch", "gateway_accepted", missionAccepted);
        bind(registry, "mag_outbox_dead_letter", "mission_dispatch", "failed", missionFailed);
        bind(registry, "mag_outbox_dead_letter", "mission_dispatch", "timeout", missionTimeout);
        bind(registry, "mag_outbox_stale_accepted", "mission_dispatch", "stale", missionStaleAccepted);
        bind(registry, "mag_outbox_duplicate_command_id", "mission_dispatch", "dup", missionDupCmd);
        bind(registry, "mag_outbox_oldest_pending_age_seconds", "mission_dispatch", "age", missionOldestAge);

        bind(registry, "mag_outbox_backlog", "telemetry_ingest", "pending", telePending);
        bind(registry, "mag_outbox_backlog", "telemetry_ingest", "running", teleRunning);
        bind(registry, "mag_outbox_dead_letter", "telemetry_ingest", "failed", teleFailed);
        bind(registry, "mag_outbox_oldest_pending_age_seconds", "telemetry_ingest", "age", teleOldestAge);

        bind(registry, "mag_outbox_backlog", "prod_job", "pending", prodPending);
        bind(registry, "mag_outbox_backlog", "prod_job", "running", prodRunning);
        bind(registry, "mag_outbox_dead_letter", "prod_job", "failed", prodFailed);
        bind(registry, "mag_outbox_oldest_pending_age_seconds", "prod_job", "age", prodOldestAge);
        log.info("outbox reliability gauges bound");
    }

    private static void bind(MeterRegistry registry, String name, String outbox, String state, AtomicLong value) {
        Gauge.builder(name, value, v -> {
            long n = v.get();
            return n < 0 ? Double.NaN : n;
        }).tag("outbox", outbox).tag("state", state).register(registry);
    }

    @Scheduled(fixedDelayString = "${mag.reliability.sample-ms:15000}")
    public void sample() {
        try {
            MagOutboxSnapshot snap = collect();
            latest.set(snap);
            apply(snap);
            maybeAlert(snap);
        } catch (Exception e) {
            log.warn("outbox metrics sample failed: {}", e.getMessage());
        }
    }

    public MagOutboxSnapshot latest() {
        MagOutboxSnapshot s = latest.get();
        return s != null ? s : collect();
    }

    public MagOutboxSnapshot collect() {
        long mPending = 0;
        long mAccepted = 0;
        long mFailed = 0;
        long mTimeout = 0;
        long mStale = 0;
        long mDup = 0;
        Long mAge = null;
        if (samples("mission")) {
            mPending = count("SELECT COUNT(*) FROM mission_dispatch_item WHERE status='PENDING'");
            mAccepted = count("SELECT COUNT(*) FROM mission_dispatch_item WHERE status='GATEWAY_ACCEPTED'");
            mFailed = count("SELECT COUNT(*) FROM mission_dispatch_item WHERE status='FAILED'");
            mTimeout = count("SELECT COUNT(*) FROM mission_dispatch_item WHERE status='TIMEOUT'");
            mStale = count("""
                SELECT COUNT(*) FROM mission_dispatch_item
                WHERE status='GATEWAY_ACCEPTED' AND expire_at < NOW(3)
                """);
            mDup = count("""
                SELECT COALESCE(SUM(c),0) FROM (
                  SELECT COUNT(*) AS c FROM mission_dispatch_item
                  WHERE command_id IS NOT NULL AND command_id <> ''
                  GROUP BY command_id HAVING COUNT(*) > 1
                ) t
                """);
            mAge = ageSec("""
                SELECT TIMESTAMPDIFF(SECOND, MIN(next_attempt_at), NOW(3))
                FROM mission_dispatch_item WHERE status IN ('PENDING','GATEWAY_ACCEPTED')
                """);
        }

        long tPending = 0;
        long tRunning = 0;
        long tFailed = 0;
        Long tAge = null;
        if (samples("telemetry")) {
            tPending = count("""
                SELECT COUNT(*) FROM telemetry_ingest_item WHERE status IN ('PENDING','RETRYING')
                """);
            tRunning = count("SELECT COUNT(*) FROM telemetry_ingest_item WHERE status='RUNNING'");
            tFailed = count("SELECT COUNT(*) FROM telemetry_ingest_item WHERE status='FAILED'");
            tAge = ageSec("""
                SELECT TIMESTAMPDIFF(SECOND, MIN(next_attempt_at), NOW(3))
                FROM telemetry_ingest_item WHERE status IN ('PENDING','RETRYING')
                """);
        }

        long pPending = 0;
        long pRunning = 0;
        long pFailed = 0;
        Long pAge = null;
        if (samples("product")) {
            pPending = count("""
                SELECT COUNT(*) FROM prod_job
                WHERE status IN ('PENDING','QUEUED','SCHEDULED','RETRYING')
                """);
            pRunning = count("SELECT COUNT(*) FROM prod_job WHERE status='RUNNING'");
            pFailed = count("SELECT COUNT(*) FROM prod_job WHERE status='FAILED'");
            pAge = ageSec("""
                SELECT TIMESTAMPDIFF(SECOND, MIN(next_attempt_at), NOW(3))
                FROM prod_job WHERE status IN ('PENDING','QUEUED','SCHEDULED','RETRYING')
                """);
        }

        return new MagOutboxSnapshot(
            mPending, mAccepted, mFailed, mTimeout, mStale, mDup, mAge,
            tPending, tRunning, tFailed, tAge,
            pPending, pRunning, pFailed, pAge,
            System.currentTimeMillis()
        );
    }

    private void apply(MagOutboxSnapshot s) {
        missionPending.set(s.missionPending());
        missionAccepted.set(s.missionGatewayAccepted());
        missionFailed.set(s.missionFailed());
        missionTimeout.set(s.missionTimeout());
        missionStaleAccepted.set(s.missionStaleAccepted());
        missionDupCmd.set(s.missionDuplicateCommandIds());
        missionOldestAge.set(s.missionOldestPendingAgeSec() == null ? -1 : s.missionOldestPendingAgeSec());

        telePending.set(s.telemetryPending());
        teleRunning.set(s.telemetryRunning());
        teleFailed.set(s.telemetryFailed());
        teleOldestAge.set(s.telemetryOldestPendingAgeSec() == null ? -1 : s.telemetryOldestPendingAgeSec());

        prodPending.set(s.prodPending());
        prodRunning.set(s.prodRunning());
        prodFailed.set(s.prodFailed());
        prodOldestAge.set(s.prodOldestPendingAgeSec() == null ? -1 : s.prodOldestPendingAgeSec());
    }

    private void maybeAlert(MagOutboxSnapshot s) {
        long dead = s.missionFailed() + s.missionTimeout() + s.telemetryFailed() + s.prodFailed();
        long backlog = s.missionPending() + s.missionGatewayAccepted()
            + s.telemetryPending() + s.telemetryRunning()
            + s.prodPending() + s.prodRunning();
        boolean warn = dead >= deadLetterWarnThreshold
            || backlog >= backlogWarnThreshold
            || s.missionStaleAccepted() >= staleAcceptedWarnThreshold
            || s.missionDuplicateCommandIds() > 0;
        if (!warn) {
            return;
        }
        long now = System.currentTimeMillis();
        long last = lastAlertMs.get();
        if (now - last < alertThrottleMs || !lastAlertMs.compareAndSet(last, now)) {
            return;
        }
        log.warn("RELIABILITY_ALERT outbox deadLetter={} backlog={} staleAccepted={} dupCommandId={} "
                + "mission(p/a/f/t={}/{}/{}/{}) tele(p/r/f={}/{}/{}) prod(p/r/f={}/{}/{})",
            dead, backlog, s.missionStaleAccepted(), s.missionDuplicateCommandIds(),
            s.missionPending(), s.missionGatewayAccepted(), s.missionFailed(), s.missionTimeout(),
            s.telemetryPending(), s.telemetryRunning(), s.telemetryFailed(),
            s.prodPending(), s.prodRunning(), s.prodFailed());
    }

    private boolean samples(String domain) {
        for (String part : sampleDomains.split(",")) {
            if (domain.equals(part.trim())) {
                return true;
            }
        }
        return false;
    }

    private long count(String sql) {
        Long n = jdbc.queryForObject(sql, Long.class);
        return n == null ? 0L : n;
    }

    private Long ageSec(String sql) {
        Long n = jdbc.queryForObject(sql, Long.class);
        return n;
    }
}
