package org.mag.agentsvc.knowledge;

import java.util.List;

/**
 * 本轮知识工具命中的可引用条目（供强制引用校验）。
 *
 * <p>线程模型：同步链路里工具与校验同线程；流式链路的工具在 lc4j 执行线程上跑，与 Tomcat 请求线程
 * 可能不是同一个。ThreadLocal 只 remove 不重置会留下跨请求残留，一旦下一个请求（可能是别的租户）
 * 没有重新检索，就会读到上一轮的 cites —— 拦截文案会回显别的租户的片段标题与正文，即跨租户泄漏。</p>
 *
 * <p>因此这里不用「读到最后一次写入」的语义，而是<b>按请求代际认领</b>：
 * 调用方在请求入口取一个 {@link #beginRequest()} 水位，结束时用 {@link #claim(long)} 认领；
 * 只有写入时刻晚于该水位的 cites 才会被接受，并且认领即清空（一次性消费）。
 * 上个请求的残留必然早于本次水位，无论落在哪个线程上都不会被本次误读。</p>
 */
public final class MagCitationContext {

    private static final ThreadLocal<Bag> TL = new ThreadLocal<>();

    private MagCitationContext() {}

    /** 请求入口调用：取本次请求的时间水位（单调时钟，不受系统时间调整影响） */
    public static long beginRequest() {
        TL.remove();
        return System.nanoTime();
    }

    /** 工具侧写入本轮命中条目；同时记录写入时刻，供 claim 判断归属 */
    public static void set(List<Cite> cites) {
        TL.set(new Bag(System.nanoTime(), cites == null ? List.of() : List.copyOf(cites)));
    }

    /**
     * 认领本请求的 cites：只接受 requestStartNanos 之后写入的内容，认领后立即清空。
     * 早于水位的残留（上一请求遗留）一律丢弃，避免跨请求 / 跨租户串用。
     */
    public static List<Cite> claim(long requestStartNanos) {
        Bag b = TL.get();
        TL.remove();
        if (b == null) {
            return List.of();
        }
        // 水位相同也视作本请求（nanoTime 分辨率足够，等号仅出现在同一次调用内）
        return b.writtenNanos >= requestStartNanos ? b.cites() : List.of();
    }

    /** 只读窥视（排障 / 单测用，不参与校验，不具备消费语义） */
    public static List<Cite> peek() {
        Bag b = TL.get();
        return b == null ? List.of() : b.cites();
    }

    public static void clear() {
        TL.remove();
    }

    private record Bag(long writtenNanos, List<Cite> cites) {}

    public record Cite(int index, String title, String source, String content) {}
}
