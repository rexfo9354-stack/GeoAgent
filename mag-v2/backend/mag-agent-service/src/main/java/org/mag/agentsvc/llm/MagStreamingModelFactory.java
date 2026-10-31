package org.mag.agentsvc.llm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.chat.response.StreamingChatResponseHandler;
import dev.langchain4j.model.openai.OpenAiStreamingChatModel;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 流式模型：有 gateway-url 时经 model-gateway /model/v1/chat/stream；否则直连 OpenAI 兼容口。
 */
@Configuration
public class MagStreamingModelFactory {

    @Bean
    @ConditionalOnExpression("'${mag.agent.mode:platform}' == 'local' and ${mag.agent.ai.enabled:false} and ${mag.agent.ai.stream-enabled:true} and '${mag.agent.ai.gateway-url:}'.isEmpty()")
    public StreamingChatModel magStreamingChatModelDirect(
            @Value("${mag.agent.ai.stream-base-url:http://127.0.0.1:11434/v1}") String baseUrl,
            @Value("${mag.agent.ai.api-key:ollama}") String apiKey,
            @Value("${mag.agent.ai.model:qwen2.5:7b}") String model,
            @Value("${mag.agent.ai.timeout-seconds:60}") int timeoutSeconds) {
        return OpenAiStreamingChatModel.builder()
                .baseUrl(baseUrl)
                .apiKey(apiKey)
                .modelName(model)
                .timeout(Duration.ofSeconds(timeoutSeconds))
                .build();
    }

    @Bean
    @ConditionalOnExpression("'${mag.agent.mode:platform}' == 'local' and ${mag.agent.ai.enabled:false} and ${mag.agent.ai.stream-enabled:true} and !'${mag.agent.ai.gateway-url:}'.isEmpty()")
    public StreamingChatModel magStreamingChatModelGateway(
            @Value("${mag.agent.ai.gateway-url:}") String gatewayUrl,
            @Value("${mag.agent.ai.gateway-key:}") String gatewayKey,
            @Value("${mag.agent.ai.model:qwen2.5:7b}") String model,
            @Value("${mag.agent.ai.timeout-seconds:60}") int timeoutSeconds) {
        return new GatewayStreamingChatModel(gatewayUrl, gatewayKey, model, timeoutSeconds);
    }

    /** 经 model-gateway 流式口的 StreamingChatModel（SSE 透传 delta） */
    @Slf4j
    static final class GatewayStreamingChatModel implements StreamingChatModel {

        private final String gatewayUrl;
        private final String gatewayKey;
        private final String model;
        private final int timeoutSeconds;
        private final ObjectMapper om = new ObjectMapper();

        GatewayStreamingChatModel(String gatewayUrl, String gatewayKey, String model, int timeoutSeconds) {
            this.gatewayUrl = gatewayUrl.replaceAll("/$", "");
            this.gatewayKey = gatewayKey;
            this.model = model;
            this.timeoutSeconds = timeoutSeconds;
        }

        @Override
        public void doChat(ChatRequest request, StreamingChatResponseHandler handler) {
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
                } else {
                    continue;
                }
                msgs.add(msg);
            }
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("provider", "default");
            if (model != null && !model.isBlank()) {
                body.put("model", model);
            }
            body.put("messages", msgs);

            HttpURLConnection conn = null;
            StringBuilder full = new StringBuilder();
            try {
                conn = (HttpURLConnection) URI.create(gatewayUrl + "/model/v1/chat/stream").toURL().openConnection();
                conn.setRequestMethod("POST");
                conn.setDoOutput(true);
                conn.setConnectTimeout(5000);
                conn.setReadTimeout(timeoutSeconds * 1000);
                conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
                conn.setRequestProperty("Accept", "text/event-stream");
                conn.setRequestProperty("X-Mag-Model-Key", gatewayKey);
                conn.setRequestProperty("X-Mag-Caller", "mag-agent-service-stream");
                try (OutputStream os = conn.getOutputStream()) {
                    os.write(om.writeValueAsBytes(body));
                }
                int code = conn.getResponseCode();
                if (code >= 400) {
                    throw new RuntimeException("模型网关流式失败: HTTP " + code);
                }
                try (InputStream in = conn.getInputStream();
                     BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
                    String line;
                    String event = "message";
                    while ((line = reader.readLine()) != null) {
                        if (line.startsWith("event:")) {
                            event = line.substring(6).trim();
                            continue;
                        }
                        if (!line.startsWith("data:")) {
                            continue;
                        }
                        String data = line.substring(5).trim();
                        if ("error".equals(event)) {
                            handler.onError(new RuntimeException(data));
                            return;
                        }
                        if ("[DONE]".equals(data) || data.isEmpty()) {
                            continue;
                        }
                        String token = extractDelta(data);
                        if (token != null && !token.isEmpty()) {
                            full.append(token);
                            handler.onPartialResponse(token);
                        }
                    }
                }
                handler.onCompleteResponse(ChatResponse.builder()
                    .aiMessage(AiMessage.from(full.toString()))
                    .build());
            } catch (Exception e) {
                log.warn("gateway stream error: {}", e.getMessage());
                handler.onError(e);
            } finally {
                if (conn != null) {
                    conn.disconnect();
                }
            }
        }

        private String extractDelta(String data) {
            try {
                JsonNode n = om.readTree(data);
                if (n.has("message") && n.path("message").isTextual()) {
                    return n.path("message").asText();
                }
                JsonNode delta = n.path("choices").path(0).path("delta").path("content");
                if (delta.isTextual()) {
                    return delta.asText();
                }
                // 网关可能直接透传上游 OpenAI chunk
                return null;
            } catch (Exception e) {
                return data;
            }
        }
    }
}
