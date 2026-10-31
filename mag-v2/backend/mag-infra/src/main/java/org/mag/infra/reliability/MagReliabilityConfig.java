package org.mag.infra.reliability;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 阶段2 可靠事件：Outbox 积压/死信采样调度。
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(prefix = "mag.reliability", name = "outbox-metrics-enabled", havingValue = "true", matchIfMissing = true)
public class MagReliabilityConfig {
}
