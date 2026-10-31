package org.mag.agentsvc.dialog;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

/**
 * 对话状态 Redis 存储：key = mag:agent:dialog:{runId}，与会话记忆同 TTL 量级。
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "mag.agent.dialog.enabled", havingValue = "true", matchIfMissing = true)
public class MagDialogStateStore implements MagDialogStore {

    private static final String KEY_PREFIX = "mag:agent:dialog:";

    private final StringRedisTemplate redis;
    private final ObjectMapper objectMapper;
    private final long ttlHours;

    public MagDialogStateStore(StringRedisTemplate redis,
                               ObjectMapper objectMapper,
                               @Value("${mag.agent.dialog.ttl-hours:24}") long ttlHours) {
        this.redis = redis;
        this.objectMapper = objectMapper;
        this.ttlHours = Math.max(1L, ttlHours);
    }

    public MagDialogSnapshot load(String runId) {
        if (runId == null || runId.isBlank()) {
            return MagDialogSnapshot.idle();
        }
        try {
            String json = redis.opsForValue().get(key(runId));
            if (json == null || json.isBlank()) {
                return MagDialogSnapshot.idle();
            }
            Map<String, Object> raw = objectMapper.readValue(json, new TypeReference<>() {});
            MagDialogState state = parseState(raw.get("state"));
            MagDialogIntent intent = parseIntent(raw.get("intent"));
            Map<String, String> slots = new HashMap<>();
            Object sl = raw.get("slots");
            if (sl instanceof Map<?, ?> m) {
                m.forEach((k, v) -> {
                    if (k != null && v != null) {
                        slots.put(String.valueOf(k), String.valueOf(v));
                    }
                });
            }
            String err = raw.get("lastError") == null ? null : String.valueOf(raw.get("lastError"));
            long updated = raw.get("updatedAtEpochMs") instanceof Number n
                ? n.longValue() : System.currentTimeMillis();
            int turns = raw.get("turnCount") instanceof Number n ? n.intValue() : 0;
            return new MagDialogSnapshot(state, intent, Map.copyOf(slots), err, updated, turns);
        } catch (Exception e) {
            log.warn("dialog load fail runId={}: {}", runId, e.getMessage());
            return MagDialogSnapshot.idle();
        }
    }

    public void save(String runId, MagDialogSnapshot snap) {
        if (runId == null || runId.isBlank() || snap == null) {
            return;
        }
        try {
            redis.opsForValue().set(key(runId), objectMapper.writeValueAsString(snap.toMap()),
                Duration.ofHours(ttlHours));
        } catch (Exception e) {
            log.warn("dialog save fail runId={}: {}", runId, e.getMessage());
        }
    }

    public void delete(String runId) {
        if (runId == null || runId.isBlank()) {
            return;
        }
        redis.delete(key(runId));
    }

    private static String key(String runId) {
        return KEY_PREFIX + runId.trim();
    }

    private static MagDialogState parseState(Object o) {
        if (o == null) {
            return MagDialogState.IDLE;
        }
        try {
            return MagDialogState.valueOf(String.valueOf(o).trim().toUpperCase());
        } catch (Exception e) {
            return MagDialogState.IDLE;
        }
    }

    private static MagDialogIntent parseIntent(Object o) {
        if (o == null) {
            return MagDialogIntent.UNKNOWN;
        }
        try {
            return MagDialogIntent.valueOf(String.valueOf(o).trim().toUpperCase());
        } catch (Exception e) {
            return MagDialogIntent.UNKNOWN;
        }
    }
}
