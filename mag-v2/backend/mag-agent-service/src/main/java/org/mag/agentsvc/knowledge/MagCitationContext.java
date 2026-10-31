package org.mag.agentsvc.knowledge;

import java.util.ArrayList;
import java.util.List;

/**
 * 本轮知识工具命中的可引用条目（供强制引用校验）。
 */
public final class MagCitationContext {

    private static final ThreadLocal<List<Cite>> TL = new ThreadLocal<>();

    private MagCitationContext() {}

    public static void set(List<Cite> cites) {
        TL.set(cites == null ? List.of() : List.copyOf(cites));
    }

    public static List<Cite> get() {
        List<Cite> c = TL.get();
        return c == null ? List.of() : c;
    }

    public static void clear() {
        TL.remove();
    }

    public record Cite(int index, String title, String source, String content) {}
}
