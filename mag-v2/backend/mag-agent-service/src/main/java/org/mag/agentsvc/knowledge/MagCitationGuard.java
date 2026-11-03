package org.mag.agentsvc.knowledge;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 强制引用校验：本轮 knowledgeSearch 有命中时，回答必须标注 [1]/【引用:1】等。
 * 未通过：返回拦截文案（硬拦），不把无引用答案交给用户当事实。
 *
 * <p>cites 必须按「请求代际」认领（{@link MagCitationContext#claim(long)}），不接受直接读 ThreadLocal，
 * 否则线程复用时会拿到上一请求（可能属于别的租户）的片段。</p>
 */
@Slf4j
@Component
public class MagCitationGuard {

    private static final Pattern CITE_REF = Pattern.compile(
        "\\[\\s*(\\d{1,2})\\s*]|【\\s*引用\\s*[:：]?\\s*(\\d{1,2})\\s*】|依据\\s*\\[\\s*(\\d{1,2})\\s*]");

    @Value("${mag.agent.knowledge.citation-guard:true}")
    private boolean enabled;

    /** 未检索却写引用编号时是否硬拦（凭空引用） */
    @Value("${mag.agent.knowledge.citation-guard.block-hallucinated-refs:true}")
    private boolean blockHallucinatedRefs;

    public boolean enabled() {
        return enabled;
    }

    /**
     * @param requestStartNanos 请求入口的时间水位（{@link MagCitationContext#beginRequest()} 的返回值）
     * @return null=通过；非 null=拦截后的安全回复
     */
    public String validateOrBlock(String answer, long requestStartNanos) {
        List<MagCitationContext.Cite> cites = MagCitationContext.claim(requestStartNanos);
        return validateOrBlockWith(answer, cites);
    }

    /**
     * 用调用方已认领的片段做校验。
     * 当同一请求还要跑忠实度判定时走这个重载 —— cites 是「一次性消费」的，
     * 两边各 claim 一次会导致后跑的那边拿不到片段。
     */
    public String validateOrBlockWith(String answer, List<MagCitationContext.Cite> cites) {
        if (!enabled) {
            return null;
        }
        if (cites == null || cites.isEmpty()) {
            // 本轮没有命中任何片段，回答里却写了引用编号：模型照着提示词把 [1] 编了出来。
            // 这比"没有引用"更危险 —— 它看起来有据可查，实际结论没有任何出处。
            Set<Integer> used = extractRefs(answer);
            if (!used.isEmpty() && blockHallucinatedRefs) {
                log.warn("citation guard blocked: refs {} without any retrieval hit", used);
                return "【引用校验未通过 · 已拦截】本轮知识检索没有命中任何片段，回答中却出现了引用编号 "
                    + used + "，属于凭空引用。\n"
                    + "请勿把带编号的回答当作有依据——需要依据时请明确要求“查知识库”，未命中时应直接说明未命中。";
            }
            return null;
        }
        return check(answer, cites);
    }

    /** 纯函数：便于单测，不含线程与开关逻辑 */
    String check(String answer, List<MagCitationContext.Cite> cites) {
        if (cites == null || cites.isEmpty()) {
            return null;
        }
        Set<Integer> allowed = new LinkedHashSet<>();
        for (MagCitationContext.Cite c : cites) {
            allowed.add(c.index());
        }
        Set<Integer> used = extractRefs(answer);
        if (used.isEmpty()) {
            log.warn("citation guard blocked: no refs in answer, cites={}", allowed.size());
            return blockMessage(cites, "回答未标注知识引用（需使用 [1] 或【引用:1】）");
        }
        List<Integer> illegal = new ArrayList<>();
        for (Integer u : used) {
            if (!allowed.contains(u)) {
                illegal.add(u);
            }
        }
        if (!illegal.isEmpty()) {
            log.warn("citation guard blocked: illegal refs {}", illegal);
            return blockMessage(cites, "引用编号无效：" + illegal + "，仅允许 " + allowed);
        }
        return null;
    }

    static Set<Integer> extractRefs(String answer) {
        Set<Integer> out = new LinkedHashSet<>();
        if (answer == null || answer.isBlank()) {
            return out;
        }
        Matcher m = CITE_REF.matcher(answer);
        while (m.find()) {
            for (int g = 1; g <= m.groupCount(); g++) {
                String v = m.group(g);
                if (v != null) {
                    out.add(Integer.parseInt(v));
                }
            }
        }
        return out;
    }

    private static String blockMessage(List<MagCitationContext.Cite> cites, String reason) {
        StringBuilder sb = new StringBuilder();
        sb.append("【引用校验未通过 · 已拦截】").append(reason).append('\n');
        sb.append("以下为可引用知识片段，请仅基于此作答并标注编号：\n");
        for (MagCitationContext.Cite c : cites) {
            sb.append('[').append(c.index()).append("] ").append(c.title());
            if (c.source() != null && !c.source().isBlank()) {
                sb.append(" (").append(c.source()).append(')');
            }
            sb.append('\n');
            String content = c.content() == null ? "" : c.content();
            if (content.length() > 280) {
                content = content.substring(0, 280) + "…";
            }
            sb.append(content).append("\n\n");
        }
        return sb.toString().trim();
    }
}
