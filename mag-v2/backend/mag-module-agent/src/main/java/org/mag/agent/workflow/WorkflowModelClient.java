package org.mag.agent.workflow;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.extern.slf4j.Slf4j;
import org.mag.common.core.exception.ServiceException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.RestTemplate;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 工作流节点统一模型调用通道：走 mag.model.base-url + X-Mag-Model-Key → /model/v1/chat。
 * 不直连厂商、不在节点里硬编码密钥。
 */
@Slf4j
@Component
public class WorkflowModelClient {

    @Value("${mag.model.base-url:}")
    private String baseUrl;

    @Value("${mag.model.key:}")
    private String key;

    private final RestTemplate restTemplate = createRestTemplate();

    public record ChatResponse(String content, String model, Map<String, Object> usage) {
    }

    /** 发起一次对话补全；任何网关错误转 ServiceException（由引擎按节点策略处理） */
    public ChatResponse chat(List<Map<String, Object>> messages, String model,
                             Double temperature, Integer maxTokens) {
        if (baseUrl == null || baseUrl.isBlank() || key == null || key.isBlank()) {
            throw new ServiceException("模型网关未配置（mag.model.base-url / key）");
        }
        Map<String, Object> req = new LinkedHashMap<>();
        req.put("messages", messages);
        if (model != null && !model.isBlank()) {
            req.put("model", model);
        }
        if (temperature != null) {
            req.put("temperature", temperature);
        }
        if (maxTokens != null && maxTokens > 0) {
            req.put("maxTokens", maxTokens);
        }

        String url = baseUrl.replaceAll("/$", "") + "/model/v1/chat";
        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.APPLICATION_JSON);
        h.set("X-Mag-Model-Key", key);
        try {
            ResponseEntity<JsonNode> resp = restTemplate.exchange(
                url, HttpMethod.POST, new HttpEntity<>(req, h), JsonNode.class);
            JsonNode body = resp.getBody();
            if (body == null) {
                throw new ServiceException("模型网关返回空响应");
            }
            JsonNode code = body.path("code");
            if (!code.isMissingNode() && code.asInt() != 200) {
                throw new ServiceException("模型网关调用失败: " + body.path("msg").asText("未知错误"));
            }
            JsonNode data = body.path("data");
            JsonNode choice = data.path("choices").path(0);
            String content = choice.path("message").path("content").asText("");
            Map<String, Object> usage = data.path("usage").isObject()
                ? toMap(data.path("usage")) : Map.of();
            return new ChatResponse(content, data.path("model").asText(model), usage);
        } catch (RestClientResponseException e) {
            log.warn("workflow model call fail {}: {}", url, e.getStatusCode());
            throw new ServiceException("模型网关调用失败: HTTP " + e.getStatusCode().value());
        } catch (ServiceException se) {
            throw se;
        } catch (Exception e) {
            log.warn("workflow model call error {}: {}", url, e.getMessage());
            throw new ServiceException("模型网关调用失败: " + e.getMessage());
        }
    }

    private Map<String, Object> toMap(JsonNode node) {
        Map<String, Object> map = new LinkedHashMap<>();
        node.fields().forEachRemaining(e -> {
            JsonNode v = e.getValue();
            map.put(e.getKey(), v.isNumber() ? v.numberValue() : v.asText());
        });
        return map;
    }

    private static RestTemplate createRestTemplate() {
        SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
        f.setConnectTimeout(3000);
        f.setReadTimeout(120000);
        return new RestTemplate(f);
    }
}
