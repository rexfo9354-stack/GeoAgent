package org.mag.agentsvc.retry;

import org.junit.jupiter.api.Test;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.http.HttpStatus;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class MagRetryExecutorTest {

    @Test
    void retriesTransientThenSucceeds() {
        MagRetryProperties props = new MagRetryProperties();
        props.setEnabled(true);
        props.setLlmMaxAttempts(3);
        props.setLlmBackoffMs(1);
        MagRetryExecutor exec = new MagRetryExecutor(props);
        AtomicInteger n = new AtomicInteger();
        String out = exec.call(MagRetryExecutor.Kind.LLM, "t", () -> {
            if (n.incrementAndGet() < 3) {
                throw new ResourceAccessException("connection reset");
            }
            return "ok";
        });
        assertEquals("ok", out);
        assertEquals(3, n.get());
    }

    @Test
    void doesNotRetryBusiness4xx() {
        MagRetryProperties props = new MagRetryProperties();
        props.setEnabled(true);
        props.setToolMaxAttempts(3);
        props.setToolBackoffMs(1);
        MagRetryExecutor exec = new MagRetryExecutor(props);
        AtomicInteger n = new AtomicInteger();
        assertThrows(RuntimeException.class, () -> exec.call(MagRetryExecutor.Kind.TOOL, "t", () -> {
            n.incrementAndGet();
            throw new RuntimeException("MAG_AGENT_TOOL_KEY 未配置");
        }));
        assertEquals(1, n.get());
    }

    @Test
    void classifiesGateway5xxAsRetryable() {
        assertTrue(MagRetryExecutor.isRetryable(new RuntimeException("模型网关调用失败: 503")));
        assertTrue(MagRetryExecutor.isRetryable(
            HttpServerErrorException.create(HttpStatus.BAD_GATEWAY, "bad", null, null, null)));
        assertFalse(MagRetryExecutor.isRetryable(new RuntimeException("模型网关调用失败: 401")));
    }
}
