package org.mag.agentsvc.knowledge;

/**
 * 单次 Agent 请求上下文（chat/stream）：runId / 租户 / appKey。
 * Tool 与知识客户端读取租户时优先于配置默认值。
 */
public final class MagAgentRequestContext {

    private static final ThreadLocal<Ctx> TL = new ThreadLocal<>();

    private MagAgentRequestContext() {}

    public static void set(Ctx ctx) {
        TL.set(ctx);
    }

    public static Ctx get() {
        return TL.get();
    }

    public static void clear() {
        TL.remove();
    }

    public record Ctx(String runId, Long tenantId, String appKey) {}
}
