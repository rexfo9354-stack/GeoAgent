package org.mag.gateway.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

@Data
@Component
@ConfigurationProperties(prefix = "mag.model")
public class MagModelProps {

    /** 服务间密钥（X-Mag-Model-Key）；空 = fail-closed */
    private String key = "";

    /** 上游 Provider 配置 */
    private Map<String, Provider> providers = new LinkedHashMap<>();

    /** 限流：每秒请求数（全局） */
    private int rateLimitPerSecond = 50;

    /** 限流：每服务每秒请求数 */
    private int rateLimitPerService = 20;

    /** 本地市场根目录 (providers/<id>/manifest.json); 空则用 classpath 副本 */
    private String marketplaceDir = "";

    @Data
    public static class Provider {
        /** openai / ollama / azure / anthropic */
        private String type = "openai";
        private String baseUrl;
        private String apiKey;
        /** 默认模型名 */
        private String defaultModel;
        /** 超时秒 */
        private int timeoutSeconds = 60;
        /** 是否启用 */
        private boolean enabled = true;
    }
}
