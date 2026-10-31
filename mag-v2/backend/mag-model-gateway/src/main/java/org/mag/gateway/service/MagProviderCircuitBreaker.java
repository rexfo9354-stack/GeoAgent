package org.mag.gateway.service;

import org.mag.common.core.exception.ServiceException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 上游 Provider 简易熔断：连续失败达到阈值 → OPEN；冷却后 HALF_OPEN 试探一次。
 */
@Component
public class MagProviderCircuitBreaker {

    @Value("${mag.model.circuit.failure-threshold:5}")
    private int failureThreshold;

    @Value("${mag.model.circuit.open-ms:30000}")
    private long openMs;

    private final Map<String, State> states = new ConcurrentHashMap<>();

    public void beforeCall(String provider) {
        String key = key(provider);
        State s = states.computeIfAbsent(key, k -> new State());
        synchronized (s) {
            if (s.status == Status.OPEN) {
                if (System.currentTimeMillis() - s.openedAt >= openMs) {
                    s.status = Status.HALF_OPEN;
                } else {
                    throw new ServiceException("模型 Provider 熔断中: " + key
                        + "（冷却 " + openMs + "ms，连续失败 " + s.failures.get() + "）");
                }
            }
        }
    }

    public void onSuccess(String provider) {
        State s = states.computeIfAbsent(key(provider), k -> new State());
        synchronized (s) {
            s.failures.set(0);
            s.status = Status.CLOSED;
        }
    }

    public void onFailure(String provider) {
        State s = states.computeIfAbsent(key(provider), k -> new State());
        synchronized (s) {
            int n = s.failures.incrementAndGet();
            if (s.status == Status.HALF_OPEN || n >= Math.max(1, failureThreshold)) {
                s.status = Status.OPEN;
                s.openedAt = System.currentTimeMillis();
            }
        }
    }

    /** 诊断：各 Provider 熔断状态 */
    public Map<String, Object> snapshot() {
        Map<String, Object> out = new ConcurrentHashMap<>();
        states.forEach((k, s) -> {
            Map<String, Object> m = new ConcurrentHashMap<>();
            synchronized (s) {
                m.put("status", s.status.name());
                m.put("failures", s.failures.get());
                m.put("openedAt", s.openedAt);
            }
            out.put(k, m);
        });
        return out;
    }

    private static String key(String provider) {
        return provider == null || provider.isBlank() ? "default" : provider.trim();
    }

    private enum Status { CLOSED, OPEN, HALF_OPEN }

    private static final class State {
        final AtomicInteger failures = new AtomicInteger();
        volatile Status status = Status.CLOSED;
        volatile long openedAt;
    }
}
