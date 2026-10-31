package org.mag.product.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 仅在 mag.product.worker.enabled=true 时打开调度（ mag-product-worker 进程 ）。
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(prefix = "mag.product.worker", name = "enabled", havingValue = "true")
public class MagProductWorkerConfig {
}
