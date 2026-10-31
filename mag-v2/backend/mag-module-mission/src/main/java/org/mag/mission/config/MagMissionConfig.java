package org.mag.mission.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 任务域装配：仅在 dispatch-worker 启用时打开 @Scheduled。
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(prefix = "mag.mission", name = "dispatch-worker-enabled", havingValue = "true", matchIfMissing = true)
public class MagMissionConfig {
}
