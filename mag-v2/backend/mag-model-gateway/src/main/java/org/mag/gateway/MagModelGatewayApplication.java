package org.mag.gateway;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;

/**
 * 阶段3 Model Gateway：统一 LLM / Embedding Provider 接入。
 * 密钥集中管理、Token 计量、限流；内部服务经 X-Mag-Model-Key 调用。
 * 阶段4：@EnableAsync 支撑计量异步落库（ModelUsageRecorder）。
 */
@EnableAsync
@SpringBootApplication
public class MagModelGatewayApplication {

    public static void main(String[] args) {
        SpringApplication.run(MagModelGatewayApplication.class, args);
    }
}
