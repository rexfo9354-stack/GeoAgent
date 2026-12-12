package org.mag.agentsvc.memory;

import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.ChatMessageDeserializer;
import dev.langchain4j.data.message.ChatMessageSerializer;
import dev.langchain4j.data.message.ToolExecutionResultMessage;
import dev.langchain4j.store.memory.chat.ChatMemoryStore;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * 会话记忆存储：Redis db9（key = mag:agent:memory:{memoryId}，TTL 默认 24h）。
 * 写入前裁剪过长的工具结果，避免挤掉系统约束与近期用户轮次。
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "mag.agent.ai.enabled", havingValue = "true")
public class RedisChatMemoryStore implements ChatMemoryStore {

    private static final String KEY_PREFIX = "mag:agent:memory:";

    private final StringRedisTemplate redis;
    private final long ttlHours;
    private final int maxToolResultChars;

    public RedisChatMemoryStore(StringRedisTemplate redis,
                                @Value("${mag.agent.memory.ttl-hours:24}") long ttlHours,
                                @Value("${mag.agent.memory.max-tool-result-chars:2500}") int maxToolResultChars) {
        this.redis = redis;
        this.ttlHours = ttlHours;
        this.maxToolResultChars = Math.max(400, maxToolResultChars);
    }

    @Override
    public List<ChatMessage> getMessages(Object memoryId) {
        String json = redis.opsForValue().get(key(memoryId));
        if (json == null || json.isBlank()) {
            return new ArrayList<>();
        }
        return trimAll(ChatMessageDeserializer.messagesFromJson(json));
    }

    @Override
    public void updateMessages(Object memoryId, List<ChatMessage> messages) {
        List<ChatMessage> trimmed = trimAll(messages);
        redis.opsForValue().set(key(memoryId), ChatMessageSerializer.messagesToJson(trimmed),
                Duration.ofHours(ttlHours));
    }

    @Override
    public void deleteMessages(Object memoryId) {
        redis.delete(key(memoryId));
    }

    private List<ChatMessage> trimAll(List<ChatMessage> messages) {
        if (messages == null || messages.isEmpty()) {
            return messages == null ? new ArrayList<>() : messages;
        }
        List<ChatMessage> out = new ArrayList<>(messages.size());
        for (ChatMessage m : messages) {
            out.add(trimOne(m));
        }
        return out;
    }

    private ChatMessage trimOne(ChatMessage m) {
        if (!(m instanceof ToolExecutionResultMessage term)) {
            return m;
        }
        String text = term.text();
        if (text == null || text.length() <= maxToolResultChars) {
            return m;
        }
        String cut = text.substring(0, maxToolResultChars) + "\n…[tool result truncated, chars="
            + text.length() + "]";
        log.debug("memory tool result truncated: tool={} from={} to={}",
            term.toolName(), text.length(), cut.length());
        return ToolExecutionResultMessage.from(term.id(), term.toolName(), cut);
    }

    private String key(Object memoryId) {
        return KEY_PREFIX + memoryId;
    }
}
