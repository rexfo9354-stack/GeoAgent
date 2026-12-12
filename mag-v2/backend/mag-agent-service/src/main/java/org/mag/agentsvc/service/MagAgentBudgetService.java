package org.mag.agentsvc.service;

import org.mag.agentsvc.knowledge.MagAgentRequestContext;
import org.mag.common.core.exception.ServiceException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.TimeUnit;

/**
 * 运行预算（Redis）：
 * <ul>
 *   <li>API：HTTP 入口次数（{@code max-api-calls-per-run}）</li>
 *   <li>Tool：LC4j 环内工具调用次数（{@code max-tool-calls-per-run}）</li>
 * </ul>
 * 另含应用小时配额与每分钟限流。
 */
@Component
public class MagAgentBudgetService {

    private static final DateTimeFormatter HOUR = DateTimeFormatter.ofPattern("yyyyMMddHH");

    private final StringRedisTemplate redis;

    /** LC4j 环内工具调用上限（真正的 tool 预算） */
    @Value("${mag.agent.max-tool-calls-per-run:30}")
    private int maxToolCalls;

    /** HTTP API 入口调用上限（catalog/tools/chat 等）；与工具预算分开 */
    @Value("${mag.agent.max-api-calls-per-run:60}")
    private int maxApiCalls;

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

    /** HTTP 入口计数（chat / tools REST / duty 等） */
    public void checkAndCountApi(String runId) {
        bump("mag:agent:budget:api:run:", runId, Math.max(1, maxApiCalls), "API 调用预算");
    }

    /** LC4j 环内工具调用计数 */
    public void checkAndCountTool(String runId) {
        bump("mag:agent:budget:tool:run:", runId, Math.max(1, maxToolCalls), "工具调用预算");
    }

    /**
     * 从请求上下文扣减工具预算；无上下文时用 anon（仍受上限约束，避免漏计）。
     * 供 Platform/Knowledge/MCP 等工具入口统一调用。
     */
    public void countToolFromContext() {
        MagAgentRequestContext.Ctx ctx = MagAgentRequestContext.get();
        checkAndCountTool(ctx == null ? null : ctx.runId());
    }

    /**
     * @deprecated 语义曾被误当成「工具预算」，实际计的是 HTTP；请改用 {@link #checkAndCountApi}。
     */
    @Deprecated
    public void checkAndCount(String runId) {
        checkAndCountApi(runId);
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

    /** 管理/诊断用：清空指定 run 的 API+工具计数 */
    public void reset(String runId) {
        if (runId == null || runId.isBlank()) {
            return;
        }
        String id = runId.trim();
        redis.delete("mag:agent:budget:api:run:" + id);
        redis.delete("mag:agent:budget:tool:run:" + id);
        // 兼容旧 key
        redis.delete("mag:agent:budget:run:" + id);
    }

    private void bump(String keyPrefix, String runId, int limit, String label) {
        String id = (runId == null || runId.isBlank()) ? "anon" : runId.trim();
        String key = keyPrefix + id;
        Long n = redis.opsForValue().increment(key);
        if (n != null && n == 1L) {
            redis.expire(key, Duration.ofHours(24));
        }
        if (n != null && n > limit) {
            throw new ServiceException("run " + id + " 超出" + label + " " + limit);
        }
    }
}
