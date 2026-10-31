package org.mag.agentsvc.knowledge;

import java.util.List;

/**
 * 当前应用知识检索上下文（装配时写入，Tool 调用时读取）。
 */
public final class MagAppKnowledgeContext {

    private static final ThreadLocal<Scope> TL = new ThreadLocal<>();

    private MagAppKnowledgeContext() {}

    public static void set(Scope scope) {
        TL.set(scope);
    }

    public static Scope get() {
        return TL.get();
    }

    public static void clear() {
        TL.remove();
    }

    public record Scope(
        List<String> collectionCodes,
        String mode,
        String rerankMode,
        Long tenantId
    ) {
        /** 兼容旧 3 参构造 */
        public Scope(List<String> collectionCodes, String mode, String rerankMode) {
            this(collectionCodes, mode, rerankMode, null);
        }
    }
}
