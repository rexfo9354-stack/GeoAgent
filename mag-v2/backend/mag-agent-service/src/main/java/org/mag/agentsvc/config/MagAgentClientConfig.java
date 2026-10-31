package org.mag.agentsvc.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestTemplate;

@Configuration
public class MagAgentClientConfig {

    @Value("${mag.agent.http.connect-timeout-ms:3000}")
    private int connectTimeoutMs;

    @Value("${mag.agent.http.read-timeout-ms:10000}")
    private int readTimeoutMs;

    @Bean
    public RestTemplate agentRestTemplate() {
        SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
        f.setConnectTimeout(connectTimeoutMs);
        f.setReadTimeout(readTimeoutMs);
        return new RestTemplate(f);
    }
}
