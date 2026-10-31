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
 */
@Slf4j
@Component
public class MagCitationGuard {

    private static final Pattern CITE_REF = Pattern.compile(
        "\\[\\s*(\\d{1,2})\\s*]|【\\s*引用\\s*[:：]?\\s*(\\d{1,2})\\s*】|依据\\s*\\[\\s*(\\d{1,2})\\s*]");

    @Value("${mag.agent.knowledge.citation-guard:true}")
    private boolean enabled;

    public boolean enabled() {
        return enabled;
    }

    /**
     * @return null=通过；非 null=拦截后的安全回复
     */
    public String validateOrBlock(String answer) {
        if (!enabled) {
            return null;
        }
        List<MagCitationContext.Cite> cites = MagCitationContext.get();
        if (cites.isEmpty()) {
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

    private static Set<Integer> extractRefs(String answer) {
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
