package org.mag.stream.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration
@EnableScheduling
@ConditionalOnProperty(prefix = "mag.stream.ingest", name = "worker-enabled", havingValue = "true")
public class MagStreamWorkerConfig {
}
