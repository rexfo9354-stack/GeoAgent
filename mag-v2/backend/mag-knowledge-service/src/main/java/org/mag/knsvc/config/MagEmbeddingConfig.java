package org.mag.knsvc.config;

import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.model.output.Response;
import lombok.extern.slf4j.Slf4j;
import org.mag.common.core.exception.ServiceException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.RestTemplate;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * EmbeddingModel 装配：支持直连或经 model-gateway 转发。
 * 直连模式（默认）：OpenAI 兼容口；网关模式：mag.knowledge.embedding.gateway-url 非空时启用。
 */
@Configuration
public class MagEmbeddingConfig {

    @Bean
    @org.springframework.boot.autoconfigure.condition.ConditionalOnExpression("'${mag.knowledge.embedding.gateway-url:}'.isEmpty()")
    public EmbeddingModel directEmbeddingModel(
            @Value("${mag.knowledge.embedding.base-url:http://127.0.0.1:11434/v1}") String baseUrl,
            @Value("${mag.knowledge.embedding.api-key:ollama}") String apiKey,
            @Value("${mag.knowledge.embedding.model:nomic-embed-text}") String model,
            @Value("${mag.knowledge.embedding.timeout-seconds:60}") long timeoutSeconds) {
        return dev.langchain4j.model.openai.OpenAiEmbeddingModel.builder()
                .baseUrl(baseUrl)
                .apiKey(apiKey)
                .modelName(model)
                .timeout(java.time.Duration.ofSeconds(timeoutSeconds))
                .build();
    }

    @Bean
    @org.springframework.boot.autoconfigure.condition.ConditionalOnExpression("!'${mag.knowledge.embedding.gateway-url:}'.isEmpty()")
    public EmbeddingModel gatewayEmbeddingModel(
            @Value("${mag.knowledge.embedding.gateway-url:}") String gatewayUrl,
            @Value("${mag.knowledge.embedding.gateway-key:}") String gatewayKey,
            @Value("${mag.knowledge.embedding.model:nomic-embed-text}") String model,
            @Value("${mag.knowledge.embedding.timeout-seconds:60}") long timeoutSeconds) {
        return new GatewayEmbeddingModel(gatewayUrl, gatewayKey, model, timeoutSeconds);
    }

    /**
     * 经 model-gateway 的 EmbeddingModel 适配器。
     */
    @Slf4j
    public static class GatewayEmbeddingModel implements EmbeddingModel {

        private final String gatewayUrl;
        private final String gatewayKey;
        private final String model;
        private final RestTemplate restTemplate;

        public GatewayEmbeddingModel(String gatewayUrl, String gatewayKey, String model, long timeoutSeconds) {
            this.gatewayUrl = gatewayUrl.replaceAll("/$", "");
            this.gatewayKey = gatewayKey;
            this.model = model;
            SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
            f.setConnectTimeout(5000);
            f.setReadTimeout((int) (timeoutSeconds * 1000));
            this.restTemplate = new RestTemplate(f);
        }

        @Override
        public Response<List<Embedding>> embedAll(List<TextSegment> segments) {
            List<String> texts = new ArrayList<>();
            for (TextSegment s : segments) {
                texts.add(s.text());
            }
            Map<String, Object> req = new LinkedHashMap<>();
            req.put("provider", "embedding");
            req.put("model", model);
            req.put("texts", texts);

            HttpHeaders h = new HttpHeaders();
            h.setContentType(MediaType.APPLICATION_JSON);
            h.set("X-Mag-Model-Key", gatewayKey);
            h.set("X-Mag-Caller", "mag-knowledge-service");
            HttpEntity<Map<String, Object>> entity = new HttpEntity<>(req, h);

            try {
                ResponseEntity<Map> resp = restTemplate.postForEntity(
                    gatewayUrl + "/model/v1/embed", entity, Map.class);
                Map<String, Object> body = resp.getBody();
                if (body == null || !body.containsKey("data")) {
                    throw new ServiceException("模型网关返回空响应");
                }
                Map<String, Object> data = (Map<String, Object>) body.get("data");
                List<Map<String, Object>> embeddings = (List<Map<String, Object>>) data.get("data");
                List<Embedding> result = new ArrayList<>();
                for (Map<String, Object> e : embeddings) {
                    List<Double> vec = (List<Double>) e.get("embedding");
                    float[] f = new float[vec.size()];
                    for (int i = 0; i < vec.size(); i++) {
                        f[i] = vec.get(i).floatValue();
                    }
                    result.add(Embedding.from(f));
                }
                return Response.from(result);
            } catch (RestClientResponseException e) {
                log.warn("gateway embed fail: {} {}", e.getStatusCode(), e.getResponseBodyAsString());
                throw new ServiceException("模型网关调用失败: " + e.getStatusCode().value());
            } catch (Exception e) {
                log.warn("gateway embed error: {}", e.getMessage());
                throw new ServiceException("模型网关调用失败: " + e.getMessage());
            }
        }
    }
}
