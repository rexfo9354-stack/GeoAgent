package org.mag.agentsvc.llm;

import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.openai.OpenAiStreamingChatModel;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

/**
 * 流式模型工厂。
 *
 * <p>生产约定：流式<strong>始终直连</strong> OpenAI 兼容口（默认 Ollama {@code stream-base-url}），
 * 以保留 AiServices 工具环（tool_calls）。同步对话可继续走 model-gateway；
 * 网关 SSE 口历史上不透传 tools/tool 消息，不宜作为带工具的流式后端。</p>
 *
 * <p>{@code /agent/v1/chat/stream} 仅支持默认助手（无 appKey）；应用级编排请用同步 {@code /chat}。</p>
 */
@Slf4j
@Configuration
public class MagStreamingModelFactory {

    @Bean
    @ConditionalOnExpression("'${mag.agent.mode:local}' == 'local' and ${mag.agent.ai.enabled:false} and ${mag.agent.ai.stream-enabled:true}")
    public StreamingChatModel magStreamingChatModel(
            @Value("${mag.agent.ai.stream-base-url:http://127.0.0.1:11434/v1}") String baseUrl,
            @Value("${mag.agent.ai.api-key:ollama}") String apiKey,
            @Value("${mag.agent.ai.model:qwen2.5:7b}") String model,
            @Value("${mag.agent.ai.timeout-seconds:60}") int timeoutSeconds,
            @Value("${mag.agent.ai.gateway-url:}") String gatewayUrl) {
        if (gatewayUrl != null && !gatewayUrl.isBlank()) {
            log.info("流式模型直连 {}（忽略 gateway-url，以保留工具环；同步对话仍可走网关）", baseUrl);
        }
        return OpenAiStreamingChatModel.builder()
                .baseUrl(baseUrl)
                .apiKey(apiKey)
                .modelName(model)
                .timeout(Duration.ofSeconds(timeoutSeconds))
                .build();
    }
}
