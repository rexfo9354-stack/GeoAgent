package org.mag.agentsvc.knowledge;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * cites 的请求代际归属：跨请求残留不得被下一个请求认领（否则拦截文案会回显别人租户的片段）。
 */
class MagCitationContextTest {

    @AfterEach
    void tearDown() {
        MagCitationContext.clear();
    }

    private static MagCitationContext.Cite cite(int i) {
        return new MagCitationContext.Cite(i, "标题" + i, "doc-" + i, "正文" + i);
    }

    @Test
    void claimReturnsEmptyWhenNothingWritten() {
        long w = MagCitationContext.beginRequest();
        assertTrue(MagCitationContext.claim(w).isEmpty());
    }

    @Test
    void claimIsOneShot() {
        long w = MagCitationContext.beginRequest();
        MagCitationContext.set(List.of(cite(1), cite(2)));
        assertEquals(2, MagCitationContext.claim(w).size());
        // 已消费：重复 claim 不得再拿到（同一请求内多次校验也不会复用上一批片段）
        assertTrue(MagCitationContext.claim(w).isEmpty());
        assertTrue(MagCitationContext.peek().isEmpty());
    }

    @Test
    void staleCitesFromPreviousRequestAreRejected() {
        // 场景：异步线程先处理请求 A 写入 cites，随后同一线程又处理请求 B。
        // 请求 B 的水位在请求线程取得，晚于 A 的写入时刻 → A 的 cites 必须被丢弃。
        MagCitationContext.set(List.of(cite(1)));
        long laterWatermark = System.nanoTime() + TimeUnit.MICROSECONDS.toNanos(1);
        assertTrue(MagCitationContext.claim(laterWatermark).isEmpty(),
            "上一请求残留的 cites 不得被新请求认领");
    }

    @Test
    void beginRequestInvalidatesEarlierWrites() {
        MagCitationContext.set(List.of(cite(1)));
        long w = MagCitationContext.beginRequest();
        assertTrue(MagCitationContext.claim(w).isEmpty());
    }

    @Test
    void threadsDoNotShareCites() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch done = new CountDownLatch(2);
        AtomicReference<List<MagCitationContext.Cite>> t1 = new AtomicReference<>();
        AtomicReference<List<MagCitationContext.Cite>> t2 = new AtomicReference<>();
        try {
            pool.submit(() -> {
                try {
                    long w = MagCitationContext.beginRequest();
                    MagCitationContext.set(List.of(cite(1), cite(2), cite(3)));
                    ready.countDown();
                    ready.await(2, TimeUnit.SECONDS);
                    t1.set(MagCitationContext.claim(w));
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    done.countDown();
                }
            });
            pool.submit(() -> {
                try {
                    long w = MagCitationContext.beginRequest();
                    ready.countDown();
                    ready.await(2, TimeUnit.SECONDS);
                    t2.set(MagCitationContext.claim(w));
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    done.countDown();
                }
            });
            assertTrue(done.await(5, TimeUnit.SECONDS), "两个线程应在超时前完成");
            assertEquals(3, t1.get().size());
            assertTrue(t2.get().isEmpty(), "未写入 cites 的线程不得读到别的线程的片段");
        } finally {
            pool.shutdownNow();
        }
    }
}
