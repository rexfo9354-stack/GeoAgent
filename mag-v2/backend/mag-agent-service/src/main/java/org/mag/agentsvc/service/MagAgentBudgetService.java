package org.mag.agentsvc.service;

import org.mag.common.core.exception.ServiceException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.TimeUnit;

/**
 * 运行预算（Redis）：每个 runId 最多 N 次工具调用；可选按 appKey 每小时配额。
 * 无 Redis 时降级为抛错前的 fail-open 不可接受——依赖已有 Redis 会话记忆配置。
 */
@Component
public class MagAgentBudgetService {

    private static final DateTimeFormatter HOUR = DateTimeFormatter.ofPattern("yyyyMMddHH");

    private final StringRedisTemplate redis;

    @Value("${mag.agent.max-tool-calls-per-run:30}")
    private int maxCalls;

    /** 未在 agent_app.quota_per_hour 配置时的默认每应用每小时上限；0=不限制 */
    @Value("${mag.agent.max-calls-per-app-per-hour:0}")
    private int defaultAppQuotaPerHour;

    /** 会话或租户每分钟调用上限；0=不限制 */
    @Value("${mag.agent.rate-limit-per-minute:30}")
    private int ratePerMinute;

    public MagAgentBudgetService(StringRedisTemplate redis) {
        this.redis = redis;
    }

    /**
     * 每分钟限流。bucket 用租户，没有租户时用会话 id，避免轮换 runId 绕过。
     */
    public void checkRate(String bucket) {
        if (ratePerMinute <= 0) {
            return;
        }
        String id = (bucket == null || bucket.isBlank()) ? "anon" : bucket.trim();
        String minute = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmm"));
        String key = "mag:agent:rate:" + id + ":" + minute;
        Long n = redis.opsForValue().increment(key);
        if (n != null && n == 1L) {
            redis.expire(key, 2, TimeUnit.MINUTES);
        }
        if (n != null && n > ratePerMinute) {
            throw new ServiceException("调用过于频繁，请稍后再试（上限 " + ratePerMinute + " 次/分钟）");
        }
    }

    public void checkAndCount(String runId) {
        String id = (runId == null || runId.isBlank()) ? "anon" : runId.trim();
        String key = "mag:agent:budget:run:" + id;
        Long n = redis.opsForValue().increment(key);
        if (n != null && n == 1L) {
            redis.expire(key, Duration.ofHours(24));
        }
        if (n != null && n > Math.max(1, maxCalls)) {
            throw new ServiceException("run " + id + " 超出工具调用预算 " + maxCalls);
        }
    }

    /**
     * 应用级小时配额。quotaOverride 来自 agent_app.quota_per_hour；null 则用配置默认值。
     */
    public void checkAppQuota(String appKey, Integer quotaOverride) {
        if (appKey == null || appKey.isBlank()) {
            return;
        }
        int limit = quotaOverride != null && quotaOverride > 0
            ? quotaOverride
            : defaultAppQuotaPerHour;
        if (limit <= 0) {
            return;
        }
        String hour = LocalDateTime.now().format(HOUR);
        String key = "mag:agent:budget:app:" + appKey.trim() + ":" + hour;
        Long n = redis.opsForValue().increment(key);
        if (n != null && n == 1L) {
            redis.expire(key, 2, TimeUnit.HOURS);
        }
        if (n != null && n > limit) {
            throw new ServiceException("应用 " + appKey + " 超出每小时调用配额 " + limit);
        }
    }

    /** 管理/诊断用：清空指定 run 计数（空=按前缀扫除成本高，仅删单 key） */
    public void reset(String runId) {
        if (runId == null || runId.isBlank()) {
            return;
        }
        redis.delete("mag:agent:budget:run:" + runId.trim());
    }
}
