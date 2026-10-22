package org.mag.openapi.web;

import lombok.RequiredArgsConstructor;
import org.mag.common.core.exception.ServiceException;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * M1 简易内存限流（RPM）；M2 可换 Redis 滑动窗口
 * （移植旧 MagOpenApiRateLimiter——每客户端每分钟窗、内存态，双实例各自计数）。
 *
 * @author mag-v2
 */
@Component
@RequiredArgsConstructor
public class MagOpenApiRateLimiter {

    private static final class Window {
        long minute;
        AtomicInteger count = new AtomicInteger(0);
    }

    private final Map<String, Window> windows = new ConcurrentHashMap<>();

    public void check(String clientId, int limitRpm) {
        long minute = System.currentTimeMillis() / 60_000L;
        Window w = windows.compute(clientId, (k, old) -> {
            if (old == null || old.minute != minute) {
                Window nw = new Window();
                nw.minute = minute;
                return nw;
            }
            return old;
        });
        if (w.count.incrementAndGet() > limitRpm) {
            throw new ServiceException("开放 API 请求超限（" + limitRpm + " RPM）");
        }
    }
}
