package org.mag.agentsvc.knowledge;

import dev.langchain4j.model.chat.ChatModel;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 答案忠实度判定（faithfulness）：把答案拆成断言，逐条判断「它引用的片段是否支持它」。
 *
 * <p>与 {@link MagCitationGuard} 的分工：guard 只证明"有引用、编号合法"（citation coverage），
 * 这里是"引用是否支撑结论"（faithfulness）。两者不可互相替代 —— 模型完全可以写一句
 * "设备每 7 天校准一次【引用:1】"，而[1]里写的是 30 天。</p>
 *
 * <p>判定分两档：
 * <ul>
 *   <li>heuristic（默认）：数字一致性硬校验 + 字符 bigram 覆盖率。离线、可重复、无模型依赖，
 *       适合放进 CI 当回归门禁；</li>
 *   <li>llm：走本地 ChatModel 做蕴涵判定，精度更高但依赖模型可用；失败自动降级到 heuristic，
 *       保证不会因为模型抖动把评测打挂。</li>
 * </ul>
 * 判定结果只描述事实，是否拦截由调用方按阈值决定（默认只观测不拦）。</p>
 */
@Slf4j
@Component
public class MagFaithfulnessJudge {

    public enum Label { SUPPORTED, PARTIAL, UNSUPPORTED, UNCITED }

    /** 一条断言的判定结果 */
    public record ClaimVerdict(String text, List<Integer> refs, Label label,
                               double coverage, String reason) {}

    /** 整段答案的汇总 */
    public record Report(int claimCount, int supported, int partial, int unsupported, int uncited,
                         double supportRate, double groundedRate, String mode, String verdict,
                         List<ClaimVerdict> claims) {
        public Map<String, Object> toMap() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("claimCount", claimCount);
            m.put("supported", supported);
            m.put("partial", partial);
            m.put("unsupported", unsupported);
            m.put("uncited", uncited);
            m.put("supportRate", round(supportRate));
            m.put("groundedRate", round(groundedRate));
            m.put("mode", mode);
            m.put("verdict", verdict);
            m.put("claims", claims.stream().map(c -> {
                Map<String, Object> one = new LinkedHashMap<>();
                one.put("text", c.text());
                one.put("refs", c.refs());
                one.put("label", c.label().name());
                one.put("coverage", round(c.coverage()));
                one.put("reason", c.reason());
                return one;
            }).toList());
            return m;
        }

        private static double round(double v) {
            return Math.round(v * 10000d) / 10000d;
        }
    }

    /** 数字（含小数 / 千分位）—— 幻觉最常见的落点，单独硬校验 */
    private static final Pattern NUMBER = Pattern.compile("\\d+(?:\\.\\d+)?");
    private static final Pattern NON_WORD = Pattern.compile("[^0-9a-z\\u4e00-\\u9fa5]+");

    @Value("${mag.agent.knowledge.faithfulness.enabled:false}")
    private boolean enabled;

    /** heuristic | llm；llm 不可用时自动回落 */
    @Value("${mag.agent.knowledge.faithfulness.mode:heuristic}")
    private String mode;

    /** 覆盖率 ≥ 该值判 supported */
    @Value("${mag.agent.knowledge.faithfulness.support-threshold:0.55}")
    private double supportThreshold;

    /** 覆盖率 ≥ 该值判 partial（否则 unsupported） */
    @Value("${mag.agent.knowledge.faithfulness.partial-threshold:0.30}")
    private double partialThreshold;

    /** verdict=OK 所需的最低支持率 */
    @Value("${mag.agent.knowledge.faithfulness.min-support-rate:0.70}")
    private double minSupportRate;

    private final ObjectProvider<ChatModel> chatModelProvider;

    public MagFaithfulnessJudge(ObjectProvider<ChatModel> chatModelProvider) {
        this.chatModelProvider = chatModelProvider;
    }

    public boolean enabled() {
        return enabled;
    }

    /**
     * @param answer 模型回答（含引用标记）
     * @param cites  本轮真实命中的片段（顺序即编号）
     */
    public Report judge(String answer, List<MagCitationContext.Cite> cites) {
        List<MagClaimSplitter.Claim> claims = MagClaimSplitter.split(answer);
        if (claims.isEmpty()) {
            return new Report(0, 0, 0, 0, 0, 0d, 0d, "none", "EMPTY", List.of());
        }
        Map<Integer, String> refText = new LinkedHashMap<>();
        for (MagCitationContext.Cite c : cites) {
            refText.put(c.index(), (c.title() == null ? "" : c.title() + " ")
                + (c.content() == null ? "" : c.content()));
        }
        boolean useLlm = "llm".equalsIgnoreCase(mode) && chatModelProvider.getIfAvailable() != null;
        String usedMode = useLlm ? "llm" : "heuristic";

        List<ClaimVerdict> verdicts = new ArrayList<>();
        int supported = 0;
        int partial = 0;
        int unsupported = 0;
        int uncited = 0;
        for (MagClaimSplitter.Claim claim : claims) {
            ClaimVerdict v = useLlm ? llmVerdict(claim, refText) : null;
            if (v == null) {
                v = heuristicVerdict(claim, refText);
            }
            verdicts.add(v);
            switch (v.label()) {
                case SUPPORTED -> supported++;
                case PARTIAL -> partial++;
                case UNSUPPORTED -> unsupported++;
                default -> uncited++;
            }
        }
        int total = verdicts.size();
        double supportRate = total == 0 ? 0d : (double) supported / total;
        double groundedRate = total == 0 ? 0d : (double) (supported + partial) / total;
        String verdict = supportRate >= minSupportRate ? "OK" : "LOW_FAITHFULNESS";
        return new Report(total, supported, partial, unsupported, uncited,
            supportRate, groundedRate, usedMode, verdict, verdicts);
    }

    // ---------- heuristic ----------

    ClaimVerdict heuristicVerdict(MagClaimSplitter.Claim claim, Map<Integer, String> refText) {
        if (claim.refs().isEmpty()) {
            return new ClaimVerdict(claim.text(), claim.refs(), Label.UNCITED, 0d, "断言未标注引用");
        }
        StringBuilder sb = new StringBuilder();
        for (Integer r : claim.refs()) {
            String t = refText.get(r);
            if (t != null) {
                sb.append(t).append('\n');
            }
        }
        String refs = sb.toString();
        if (refs.isBlank()) {
            // 引用了本轮不存在的编号：属于编号幻觉，直接判无依据
            return new ClaimVerdict(claim.text(), claim.refs(), Label.UNSUPPORTED, 0d, "引用编号不在本轮片段中");
        }
        // 1) 数字硬校验：答案里的数字必须能在被引用片段里找到（单位换写也算命中，如 "30天" ⊃ "30"）
        Set<String> refNums = numbers(refs);
        List<String> missing = new ArrayList<>();
        for (String n : numbers(claim.text())) {
            if (!refNums.contains(n)) {
                missing.add(n);
            }
        }
        if (!missing.isEmpty()) {
            return new ClaimVerdict(claim.text(), claim.refs(), Label.UNSUPPORTED, 0d,
                "数字在被引用片段中不存在：" + String.join(",", missing));
        }
        double cov = coverage(claim.text(), refs);
        Label label = cov >= supportThreshold ? Label.SUPPORTED
            : cov >= partialThreshold ? Label.PARTIAL : Label.UNSUPPORTED;
        String reason = switch (label) {
            case SUPPORTED -> "片段覆盖充分";
            case PARTIAL -> "片段仅部分覆盖";
            default -> "片段几乎不覆盖该断言";
        };
        return new ClaimVerdict(claim.text(), claim.refs(), label, cov, reason);
    }

    /** 字符 bigram 覆盖率：claim 的二元组有多少比例出现在引用文本里（中文短句上比词重叠稳） */
    static double coverage(String claim, String refs) {
        Set<String> a = bigrams(claim);
        if (a.isEmpty()) {
            return 0d;
        }
        Set<String> b = bigrams(refs);
        int hit = 0;
        for (String g : a) {
            if (b.contains(g)) {
                hit++;
            }
        }
        return (double) hit / a.size();
    }

    private static Set<String> bigrams(String s) {
        Set<String> out = new LinkedHashSet<>();
        String norm = NON_WORD.matcher(s == null ? "" : s.toLowerCase(Locale.ROOT)).replaceAll("");
        for (int i = 0; i + 1 < norm.length(); i++) {
            out.add(norm.substring(i, i + 2));
        }
        // 单字词（如 "磁"）也保留，避免极短断言覆盖率为 0
        if (norm.length() == 1) {
            out.add(norm);
        }
        return out;
    }

    private static Set<String> numbers(String s) {
        Set<String> out = new LinkedHashSet<>();
        Matcher m = NUMBER.matcher(s == null ? "" : s);
        while (m.find()) {
            String v = m.group();
            out.add(v.endsWith(".0") ? v.substring(0, v.length() - 2) : v);
        }
        return out;
    }

    // ---------- llm ----------

    private ClaimVerdict llmVerdict(MagClaimSplitter.Claim claim, Map<Integer, String> refText) {
        if (claim.refs().isEmpty()) {
            return new ClaimVerdict(claim.text(), claim.refs(), Label.UNCITED, 0d, "断言未标注引用");
        }
        StringBuilder ctx = new StringBuilder();
        for (Integer r : claim.refs()) {
            String t = refText.get(r);
            if (t != null) {
                ctx.append('[').append(r).append("] ").append(t, 0, Math.min(t.length(), 900)).append('\n');
            }
        }
        if (ctx.length() == 0) {
            return new ClaimVerdict(claim.text(), claim.refs(), Label.UNSUPPORTED, 0d, "引用编号不在本轮片段中");
        }
        String prompt = """
                你是严格的引用核查员。判断【断言】是否能由【片段】直接支持。
                只输出一行 JSON：{"label":"SUPPORTED|PARTIAL|UNSUPPORTED","coverage":0.0到1.0,"reason":"不超过20字"}
                规则：
                - 片段中明确写出或可直接推出 → SUPPORTED
                - 片段只支持其中一部分 → PARTIAL
                - 片段没提到、或数字/结论与片段冲突 → UNSUPPORTED
                不要补充外部知识，不要解释。

                【片段】
                %s
                【断言】
                %s
                """.formatted(ctx, claim.text());
        try {
            String raw = chatModelProvider.getIfAvailable().chat(prompt);
            Map<?, ?> json = parseJsonObject(raw);
            if (json == null) {
                return null; // 交给 heuristic
            }
            Label label = Label.valueOf(String.valueOf(json.get("label")).trim().toUpperCase(Locale.ROOT));
            double cov = json.get("coverage") instanceof Number n ? n.doubleValue() : 0d;
            String reason = json.get("reason") == null ? "llm 判定" : String.valueOf(json.get("reason"));
            return new ClaimVerdict(claim.text(), claim.refs(), label, cov, "llm: " + reason);
        } catch (Exception e) {
            log.debug("faithfulness llm fallback: {}", e.getMessage());
            return null;
        }
    }

    /** 从模型输出里抠出第一个 JSON 对象（模型常带 ```json 包裹或前后寒暄） */
    private static Map<?, ?> parseJsonObject(String raw) {
        if (raw == null) {
            return null;
        }
        int from = raw.indexOf('{');
        int to = raw.lastIndexOf('}');
        if (from < 0 || to <= from) {
            return null;
        }
        try {
            return new com.fasterxml.jackson.databind.ObjectMapper()
                .readValue(raw.substring(from, to + 1), Map.class);
        } catch (Exception e) {
            return null;
        }
    }
}
