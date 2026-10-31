package org.mag.agentsvc.memory;

import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.ChatMessageDeserializer;
import dev.langchain4j.data.message.ChatMessageSerializer;
import dev.langchain4j.store.memory.chat.ChatMemoryStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * 会话记忆存储：Redis db9（key = mag:agent:memory:{memoryId}，TTL 默认 24h）。
 * agent-service 保持无 SQL 库边界；memoryId = X-Mag-Run-Id。
 */
@Component
@ConditionalOnProperty(name = "mag.agent.ai.enabled", havingValue = "true")
public class RedisChatMemoryStore implements ChatMemoryStore {

    private static final String KEY_PREFIX = "mag:agent:memory:";

    private final StringRedisTemplate redis;
    private final long ttlHours;

    public RedisChatMemoryStore(StringRedisTemplate redis,
                                @Value("${mag.agent.memory.ttl-hours:24}") long ttlHours) {
        this.redis = redis;
        this.ttlHours = ttlHours;
    }

    @Override
    public List<ChatMessage> getMessages(Object memoryId) {
        String json = redis.opsForValue().get(key(memoryId));
        if (json == null || json.isBlank()) {
            return new ArrayList<>();
        }
        return ChatMessageDeserializer.messagesFromJson(json);
    }

    @Override
    public void updateMessages(Object memoryId, List<ChatMessage> messages) {
        redis.opsForValue().set(key(memoryId), ChatMessageSerializer.messagesToJson(messages),
                Duration.ofHours(ttlHours));
    }

    @Override
    public void deleteMessages(Object memoryId) {
        redis.delete(key(memoryId));
    }

    private String key(Object memoryId) {
        return KEY_PREFIX + memoryId;
    }
}
