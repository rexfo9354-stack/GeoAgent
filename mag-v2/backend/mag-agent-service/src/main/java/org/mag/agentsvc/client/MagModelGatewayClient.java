package org.mag.agentsvc.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.mag.common.core.exception.ServiceException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.RestTemplate;

import java.util.Map;

/**
 * model-gateway 配置面客户端（阶段4-C）：按 appKey 拉取应用配置 / 按 code 拉取 Prompt 模板。
 * 仅在 local 模式 + AI 开启 + 网关地址已配置时装配。
 */
@Slf4j
@Component
@ConditionalOnExpression("'${mag.agent.mode:platform}' == 'local' and ${mag.agent.ai.enabled:false} and !'${mag.agent.ai.gateway-url:}'.isEmpty()")
public class MagModelGatewayClient {

    private final String gatewayUrl;
    private final String gatewayKey;
    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public MagModelGatewayClient(
            @Value("${mag.agent.ai.gateway-url:}") String gatewayUrl,
            @Value("${mag.agent.ai.gateway-key:}") String gatewayKey) {
        this.gatewayUrl = gatewayUrl.replaceAll("/$", "");
        this.gatewayKey = gatewayKey;
        SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
        f.setConnectTimeout(3000);
        f.setReadTimeout(10000);
        this.restTemplate = new RestTemplate(f);
    }

    /** 应用配置（agent_app）：appKey/name/promptCode/tools(JSON字符串)/knowledge/status/updatedAt */
    @SuppressWarnings("unchecked")
    public Map<String, Object> getApp(String appKey) {
        return (Map<String, Object>) get("/model/v1/apps/" + appKey);
    }

    /** Prompt 模板（prompt_template）：code/name/content/version/status */
    @SuppressWarnings("unchecked")
    public Map<String, Object> getPrompt(String code) {
        return (Map<String, Object>) get("/model/v1/prompts/" + code);
    }

    /** Prompt 历史版本正文（Stage C 冻结装配） */
    @SuppressWarnings("unchecked")
    public Map<String, Object> getPromptVersion(String code, int version) {
        return (Map<String, Object>) get("/model/v1/prompts/" + code + "/versions/" + version);
    }

    private Object get(String path) {
        HttpHeaders h = new HttpHeaders();
        h.set("X-Mag-Model-Key", gatewayKey);
        try {
            ResponseEntity<String> resp = restTemplate.exchange(
                gatewayUrl + path, HttpMethod.GET, new HttpEntity<>(h), String.class);
            JsonNode root = objectMapper.readTree(resp.getBody());
            if (root.path("code").asInt() != 200) {
                throw new ServiceException("模型网关配置读取失败: " + root.path("msg").asText());
            }
            JsonNode data = root.path("data");
            if (data.isNull() || data.isMissingNode()) {
                return null;
            }
            return objectMapper.convertValue(data, Map.class);
        } catch (RestClientResponseException e) {
            log.warn("model gateway config get fail {}: {}", path, e.getStatusCode());
            throw new ServiceException("模型网关配置读取失败: " + e.getStatusCode().value());
        } catch (ServiceException se) {
            throw se;
        } catch (Exception e) {
            log.warn("model gateway config get error {}: {}", path, e.getMessage());
            throw new ServiceException("模型网关配置读取失败: " + e.getMessage());
        }
    }
}
