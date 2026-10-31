package org.mag.agentsvc.retry;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Agent 环失败重试（LLM / 平台工具 / 知识检索瞬态错误）。
 * 鉴权失败、参数错误等 4xx（除 408/429）不重试。
 */
@Data
@ConfigurationProperties(prefix = "mag.agent.retry")
public class MagRetryProperties {

    /** 总开关；false 时执行器退化为单次调用 */
    private boolean enabled = true;

    private int llmMaxAttempts = 3;
    private long llmBackoffMs = 400L;
    private double llmBackoffMultiplier = 2.0d;
    private long llmMaxBackoffMs = 4_000L;

    private int toolMaxAttempts = 2;
    private long toolBackoffMs = 200L;
    private double toolBackoffMultiplier = 2.0d;
    private long toolMaxBackoffMs = 2_000L;
}
