package org.mag.agent.service;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.UUID;

/**
 * 高风险工具人工确认票（Redis，短 TTL）。
 */
@Component
@RequiredArgsConstructor
public class MagAgentConfirmStore {

    private static final String KEY_PREFIX = "mag:agent:confirm:";

    private final StringRedisTemplate redis;

    @Value("${mag.agent.confirm-ttl-sec:300}")
    private long ttlSec;

    public String issue(String action, Long missionId) {
        String id = "cfm-" + UUID.randomUUID();
        String payload = action + "|" + missionId;
        redis.opsForValue().set(KEY_PREFIX + id, payload, Duration.ofSeconds(Math.max(30, ttlSec)));
        return id;
    }

    /**
     * @return missionId if valid; null if missing/expired/mismatch
     */
    public Long consume(String confirmId, String expectedAction) {
        if (confirmId == null || confirmId.isBlank()) {
            return null;
        }
        String key = KEY_PREFIX + confirmId;
        String payload = redis.opsForValue().get(key);
        if (payload == null) {
            return null;
        }
        redis.delete(key);
        String[] parts = payload.split("\\|", 2);
        if (parts.length != 2 || !expectedAction.equals(parts[0])) {
            return null;
        }
        try {
            return Long.parseLong(parts[1]);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public long ttlSec() {
        return Math.max(30, ttlSec);
    }
}
