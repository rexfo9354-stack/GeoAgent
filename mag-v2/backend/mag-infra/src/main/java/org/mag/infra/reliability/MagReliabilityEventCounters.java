package org.mag.infra.reliability;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * 进程内可靠事件计数（Worker 在置 FAILED/TIMEOUT/ACK 时累加；与表采样 Gauge 互补）。
 */
@Component
public class MagReliabilityEventCounters {

    private final ObjectProvider<MeterRegistry> meterRegistry;

    public MagReliabilityEventCounters(ObjectProvider<MeterRegistry> meterRegistry) {
        this.meterRegistry = meterRegistry;
    }

    public void deadLetter(String outbox, String reason) {
        MeterRegistry registry = meterRegistry.getIfAvailable();
        if (registry == null) {
            return;
        }
        Counter.builder("mag_outbox_events_total")
            .tag("outbox", outbox)
            .tag("result", "dead_letter")
            .tag("reason", reason == null ? "unknown" : reason)
            .register(registry)
            .increment();
    }

    public void acked(String outbox) {
        MeterRegistry registry = meterRegistry.getIfAvailable();
        if (registry == null) {
            return;
        }
        Counter.builder("mag_outbox_events_total")
            .tag("outbox", outbox)
            .tag("result", "acked")
            .tag("reason", "ok")
            .register(registry)
            .increment();
    }
}
