package org.mag.agentsvc.llm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.ToolExecutionResultMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.openai.internal.OpenAiUtils;
import dev.langchain4j.model.openai.internal.chat.Function;
import dev.langchain4j.model.output.FinishReason;
import lombok.extern.slf4j.Slf4j;
import org.mag.agentsvc.retry.MagRetryExecutor;
import org.mag.agentsvc.retry.RetryingChatModel;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.RestTemplate;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * LangChain4j ChatModel 装配：支持直连或经 model-gateway 转发。
 * 直连模式（默认）：OpenAI 兼容口（Ollama）；网关模式：mag.agent.ai.gateway-url 非空时启用。
 * 外层统一套 {@link RetryingChatModel}（瞬态失败退避重试）。
 */
@Configuration
public class MagChatModelFactory {

    @Bean
    @ConditionalOnExpression("'${mag.agent.mode:platform}' == 'local' and ${mag.agent.ai.enabled:false} and '${mag.agent.ai.gateway-url:}'.isEmpty()")
    public ChatModel directChatModel(
            @Value("${mag.agent.ai.base-url:http://127.0.0.1:11434/v1}") String baseUrl,
            @Value("${mag.agent.ai.api-key:ollama}") String apiKey,
            @Value("${mag.agent.ai.model:qwen2.5:7b}") String model,
            @Value("${mag.agent.ai.timeout-seconds:60}") long timeoutSeconds,
            @Value("${mag.agent.ai.temperature:0.2}") double temperature,
            MagRetryExecutor retry) {
        ChatModel raw = dev.langchain4j.model.openai.OpenAiChatModel.builder()
                .baseUrl(baseUrl)
                .apiKey(apiKey)
                .modelName(model)
                .temperature(temperature)
                .timeout(Duration.ofSeconds(timeoutSeconds))
                .build();
        return new RetryingChatModel(raw, retry);
    }

    @Bean
    @ConditionalOnExpression("'${mag.agent.mode:platform}' == 'local' and ${mag.agent.ai.enabled:false} and !'${mag.agent.ai.gateway-url:}'.isEmpty()")
    public ChatModel gatewayChatModel(
            @Value("${mag.agent.ai.gateway-url:}") String gatewayUrl,
            @Value("${mag.agent.ai.gateway-key:}") String gatewayKey,
            @Value("${mag.agent.ai.model:}") String model,
            @Value("${mag.agent.ai.temperature:0.2}") double temperature,
            @Value("${mag.agent.ai.timeout-seconds:60}") long timeoutSeconds,
            MagRetryExecutor retry) {
        return new RetryingChatModel(
            new GatewayChatModel(gatewayUrl, gatewayKey, model, temperature, timeoutSeconds), retry);
    }

    /**
     * 经 model-gateway 的 ChatModel 适配器（实现 LangChain4j ChatModel 接口）。
     */
    @Slf4j
    public static class GatewayChatModel implements ChatModel {

        private final String gatewayUrl;
        private final String gatewayKey;
        private final String provider;
        private final String model;
        private final double temperature;
        private final long timeoutSeconds;
        private final RestTemplate restTemplate;
        private final ObjectMapper objectMapper = new ObjectMapper();

        public GatewayChatModel(String gatewayUrl, String gatewayKey, String model,
                                double temperature, long timeoutSeconds) {
            this(gatewayUrl, gatewayKey, "default", model, temperature, timeoutSeconds);
        }

        public GatewayChatModel(String gatewayUrl, String gatewayKey, String provider, String model,
                                double temperature, long timeoutSeconds) {
            this.gatewayUrl = gatewayUrl.replaceAll("/$", "");
            this.gatewayKey = gatewayKey;
            this.provider = provider == null || provider.isBlank() ? "default" : provider;
            this.model = model;
            this.temperature = temperature;
            this.timeoutSeconds = timeoutSeconds;
            SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
            f.setConnectTimeout(5000);
            f.setReadTimeout((int) (timeoutSeconds * 1000));
            this.restTemplate = new RestTemplate(f);
        }

        /** 按应用热切 Provider/模型（不改全局 Bean） */
        public GatewayChatModel withRouting(String chatProvider, String chatModel) {
            String p = chatProvider == null || chatProvider.isBlank() ? this.provider : chatProvider;
            String m = chatModel == null || chatModel.isBlank() ? this.model : chatModel;
            return new GatewayChatModel(gatewayUrl, gatewayKey, p, m, temperature, timeoutSeconds);
        }

        @Override
        public ChatResponse chat(List<ChatMessage> messages) {
            return chat(ChatRequest.builder().messages(messages).build());
        }

        /**
         * 工具调用主入口：AiServices 带 tools 时走 chat(ChatRequest)。
         * 负责 ToolSpecification → OpenAI tools 格式下发，以及 tool_calls 响应解析。
         */
        @Override
        public ChatResponse chat(ChatRequest request) {
            List<Map<String, Object>> msgs = new ArrayList<>();
            for (ChatMessage m : request.messages()) {
                Map<String, Object> msg = new LinkedHashMap<>();
                if (m instanceof SystemMessage sm) {
                    msg.put("role", "system");
                    msg.put("content", sm.text());
                } else if (m instanceof UserMessage um) {
                    msg.put("role", "user");
                    msg.put("content", um.singleText());
                } else if (m instanceof AiMessage am) {
                    msg.put("role", "assistant");
                    msg.put("content", am.text() != null ? am.text() : "");
                    if (am.hasToolExecutionRequests()) {
                        List<Map<String, Object>> toolCalls = new ArrayList<>();
                        for (ToolExecutionRequest ter : am.toolExecutionRequests()) {
                            Map<String, Object> fn = new LinkedHashMap<>();
                            fn.put("name", ter.name());
                            fn.put("arguments", ter.arguments());
                            Map<String, Object> tc = new LinkedHashMap<>();
                            tc.put("id", ter.id());
                            tc.put("type", "function");
                            tc.put("function", fn);
                            toolCalls.add(tc);
                        }
                        msg.put("tool_calls", toolCalls);
                    }
                } else if (m instanceof ToolExecutionResultMessage term) {
                    msg.put("role", "tool");
                    msg.put("tool_call_id", term.id());
                    msg.put("name", term.toolName());
                    msg.put("content", term.text());
                }
                msgs.add(msg);
            }

            Map<String, Object> req = new LinkedHashMap<>();
            String provider = this.provider == null || this.provider.isBlank() ? "default" : this.provider;
            req.put("provider", provider);
            String useModel = this.model;
            if (useModel != null && !useModel.isBlank()) {
                req.put("model", useModel);
            }
            req.put("messages", msgs);
            req.put("temperature", temperature);
            // 工具规格 → OpenAI tools 格式（经网关透传至 /chat/completions）
            List<ToolSpecification> specs = request.toolSpecifications();
            if (specs != null && !specs.isEmpty()) {
                List<Map<String, Object>> tools = new ArrayList<>();
                for (Function fn : OpenAiUtils.toFunctions(specs)) {
                    Map<String, Object> fnMap = new LinkedHashMap<>();
                    fnMap.put("name", fn.name());
                    if (fn.description() != null) {
                        fnMap.put("description", fn.description());
                    }
                    if (fn.parameters() != null) {
                        fnMap.put("parameters", fn.parameters());
                    }
                    Map<String, Object> tool = new LinkedHashMap<>();
                    tool.put("type", "function");
                    tool.put("function", fnMap);
                    tools.add(tool);
                }
                req.put("tools", tools);
            }

            HttpHeaders h = new HttpHeaders();
            h.setContentType(MediaType.APPLICATION_JSON);
            h.set("X-Mag-Model-Key", gatewayKey);
            h.set("X-Mag-Caller", "mag-agent-service");
            HttpEntity<Map<String, Object>> entity = new HttpEntity<>(req, h);

            try {
                ResponseEntity<String> resp = restTemplate.postForEntity(
                    gatewayUrl + "/model/v1/chat", entity, String.class);
                JsonNode root = objectMapper.readTree(resp.getBody());
                JsonNode data = root.path("data");
                JsonNode msgNode = data.path("choices").path(0).path("message");
                String content = msgNode.path("content").isTextual()
                    ? msgNode.path("content").asText() : "";
                // 解析 tool_calls → ToolExecutionRequest
                List<ToolExecutionRequest> terList = new ArrayList<>();
                JsonNode toolCalls = msgNode.path("tool_calls");
                if (toolCalls.isArray()) {
                    for (JsonNode tc : toolCalls) {
                        JsonNode fn = tc.path("function");
                        terList.add(ToolExecutionRequest.builder()
                            .id(tc.path("id").asText(""))
                            .name(fn.path("name").asText(""))
                            .arguments(fn.path("arguments").isTextual()
                                ? fn.path("arguments").asText()
                                : objectMapper.writeValueAsString(fn.path("arguments")))
                            .build());
                    }
                }
                AiMessage ai = terList.isEmpty()
                    ? AiMessage.from(content)
                    : AiMessage.from(content, terList);
                return ChatResponse.builder()
                    .aiMessage(ai)
                    .finishReason(FinishReason.STOP)
                    .build();
            } catch (RestClientResponseException e) {
                log.warn("gateway chat fail: {} {}", e.getStatusCode(), e.getResponseBodyAsString());
                throw new RuntimeException("模型网关调用失败: " + e.getStatusCode().value());
            } catch (Exception e) {
                log.warn("gateway chat error: {}", e.getMessage());
                throw new RuntimeException("模型网关调用失败: " + e.getMessage());
            }
        }
    }
}
