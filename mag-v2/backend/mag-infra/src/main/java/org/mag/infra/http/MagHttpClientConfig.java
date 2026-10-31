package org.mag.infra.http;

import org.mag.infra.web.MagTraceFilter;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestTemplate;

import java.time.Duration;

/**
 * 平台统一 HTTP 客户端（阶段0 §7 通信规约：同步调用必须带超时与有限重试边界）。
 *
 * <p>阶段0 前，mag-server 内有多处 {@code new RestTemplate()}（默认无超时，
 * 偶发连接挂起会拖死调用线程）。统一注入本 Bean：</p>
 * <ul>
 *   <li>connect-timeout 默认 3s（可配 mag.http.connect-timeout-ms）</li>
 *   <li>read-timeout 默认 10s（可配 mag.http.read-timeout-ms）</li>
 * </ul>
 * 有副作用的重试由调用方携带幂等键（如 mission commandId）。
 */
@Configuration
public class MagHttpClientConfig {

    @Value("${mag.http.connect-timeout-ms:3000}")
    private long connectTimeoutMs;

    @Value("${mag.http.read-timeout-ms:10000}")
    private long readTimeoutMs;

    @Bean
    public RestTemplate magRestTemplate() {
        SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
        f.setConnectTimeout((int) connectTimeoutMs);
        f.setReadTimeout((int) readTimeoutMs);
        RestTemplate rt = new RestTemplate(f);
        rt.getInterceptors().add((req, body, exec) -> {
            String trace = MDC.get(MagTraceFilter.MDC_KEY);
            if (trace == null || trace.isBlank()) {
                trace = Long.toHexString(System.nanoTime());
            }
            req.getHeaders().set(MagTraceFilter.HEADER, trace);
            return exec.execute(req, body);
        });
        return rt;
    }

    /** 供配置读取（未用 getter，保留语义占位）。 */
    public Duration readTimeout() {
        return Duration.ofMillis(readTimeoutMs);
    }
}
