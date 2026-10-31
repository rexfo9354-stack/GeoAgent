package org.mag.agentsvc.retry;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientResponseException;

import java.net.SocketTimeoutException;
import java.util.concurrent.Callable;
import java.util.function.Supplier;

/**
 * 可配置指数退避重试。仅瞬态失败重试；业务/鉴权错误立即抛出。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MagRetryExecutor {

    public enum Kind { LLM, TOOL }

    private final MagRetryProperties props;

    public <T> T call(Kind kind, String op, Supplier<T> action) {
        int max = maxAttempts(kind);
        long backoff = initialBackoff(kind);
        double mult = multiplier(kind);
        long maxBackoff = maxBackoff(kind);
        RuntimeException last = null;
        for (int attempt = 1; attempt <= max; attempt++) {
            try {
                return action.get();
            } catch (RuntimeException e) {
                last = e;
                if (!props.isEnabled() || attempt >= max || !isRetryable(e)) {
                    throw e;
                }
                log.warn("retryable {} fail op={} attempt={}/{}: {}",
                    kind, op, attempt, max, brief(e));
                sleep(backoff);
                backoff = Math.min(maxBackoff, (long) (backoff * mult));
            }
        }
        throw last != null ? last : new IllegalStateException("retry exhausted: " + op);
    }

    public void run(Kind kind, String op, Runnable action) {
        call(kind, op, () -> {
            action.run();
            return null;
        });
    }

    public <T> T callChecked(Kind kind, String op, Callable<T> action) {
        return call(kind, op, () -> {
            try {
                return action.call();
            } catch (RuntimeException e) {
                throw e;
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
    }

    static boolean isRetryable(Throwable t) {
        Throwable cur = t;
        while (cur != null) {
            if (cur instanceof RestClientResponseException http) {
                int code = http.getStatusCode().value();
                return code == 408 || code == 429 || code >= 500;
            }
            if (cur instanceof ResourceAccessException
                || cur instanceof SocketTimeoutException
                || cur instanceof java.io.IOException) {
                return true;
            }
            String msg = cur.getMessage();
            if (msg != null) {
                String m = msg.toLowerCase();
                if (m.contains("timed out") || m.contains("timeout")
                    || m.contains("connection reset") || m.contains("connection refused")
                    || m.contains("broken pipe") || m.contains("temporarily")) {
                    return true;
                }
                // GatewayChatModel 包装：模型网关调用失败: 502
                if (m.contains("模型网关调用失败")) {
                    if (m.matches(".*\\b(408|429|5\\d\\d)\\b.*")) {
                        return true;
                    }
                    // 无状态码的网络类文案
                    if (m.contains("i/o") || m.contains("connect")) {
                        return true;
                    }
                }
            }
            cur = cur.getCause();
        }
        return false;
    }

    private int maxAttempts(Kind kind) {
        if (!props.isEnabled()) {
            return 1;
        }
        return Math.max(1, kind == Kind.LLM ? props.getLlmMaxAttempts() : props.getToolMaxAttempts());
    }

    private long initialBackoff(Kind kind) {
        return Math.max(0L, kind == Kind.LLM ? props.getLlmBackoffMs() : props.getToolBackoffMs());
    }

    private double multiplier(Kind kind) {
        double m = kind == Kind.LLM ? props.getLlmBackoffMultiplier() : props.getToolBackoffMultiplier();
        return m < 1.0d ? 1.0d : m;
    }

    private long maxBackoff(Kind kind) {
        return Math.max(0L, kind == Kind.LLM ? props.getLlmMaxBackoffMs() : props.getToolMaxBackoffMs());
    }

    private static void sleep(long ms) {
        if (ms <= 0) {
            return;
        }
        try {
            Thread.sleep(ms);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("retry interrupted", ie);
        }
    }

    private static String brief(Throwable e) {
        String m = e.getMessage();
        if (m == null || m.isBlank()) {
            return e.getClass().getSimpleName();
        }
        return m.length() > 160 ? m.substring(0, 160) + "…" : m;
    }
}
