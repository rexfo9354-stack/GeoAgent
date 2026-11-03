package org.mag.agentsvc.knowledge;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 把答案拆成「可判定的断言」。
 *
 * <p>忠实度不能停在"整段答案有没有引用"这一层 —— 一段答案里常混着"有依据的结论"和"模型自己补的话"。
 * 拆成断言后才能逐条问：这句话是否被它引用的片段支持。</p>
 *
 * <p>切分故意保守：只按句末标点和换行切，丢弃寒暄/过短片段（"好的""如上"这类不承载事实），
 * 避免把"请参考以下内容"判成 unsupported 拉低指标。</p>
 */
public final class MagClaimSplitter {

    /** 句末标点 + 换行 + 分号（分号两侧常是两个独立事实） */
    private static final Pattern SENT_SPLIT = Pattern.compile("[。！？!?；;]+");
    /** 段落：两个换行。中文写作常把引用编号标在段末，段内句子共享该段引用 */
    private static final Pattern PARA_SPLIT = Pattern.compile("\\n\\s*\\n|\\n");
    /** 引用标记：判定前要去掉，否则会影响覆盖率 */
    private static final Pattern CITE_MARK = Pattern.compile(
        "\\[\\s*\\d{1,2}\\s*]|【\\s*引用\\s*[:：]?\\s*\\d{1,2}\\s*】|依据\\s*\\[\\s*\\d{1,2}\\s*]");
    /** 引用编号提取（与 MagCitationGuard 保持一致的口径） */
    private static final Pattern CITE_REF = Pattern.compile(
        "\\[\\s*(\\d{1,2})\\s*]|【\\s*引用\\s*[:：]?\\s*(\\d{1,2})\\s*】|依据\\s*\\[\\s*(\\d{1,2})\\s*]");
    /** 纯客套/引导句：不承载事实，不参与忠实度 */
    private static final Pattern CHITCHAT = Pattern.compile(
        "^(好的|好|嗯|明白了|收到|以下是|如下|总结如下|希望对你有帮助|如需|请参考|注意[:：]?$)[，,。.！!]*$");

    private static final int MIN_CLAIM_LEN = 8;
    private static final int MAX_CLAIMS = 40;

    private MagClaimSplitter() {}

    /** 一条断言：去引用标记后的文本 + 它引用的编号 */
    public record Claim(String text, List<Integer> refs) {}

    public static List<Claim> split(String answer) {
        List<Claim> out = new ArrayList<>();
        if (answer == null || answer.isBlank()) {
            return out;
        }
        // 文末「参考」列表里的编号：模型常把 [1] 单独写成一行，不挂在结论句上。
        // 这类行不是断言，但它的编号要回填给上面没有标注的结论句。
        Set<Integer> fallbackRefs = new LinkedHashSet<>();
        for (String para : PARA_SPLIT.split(answer)) {
            if (para == null || para.isBlank()) {
                continue;
            }
            // 段级引用：模型常只在段末标一个 [1]，段内每句都应视为引用了它
            Set<Integer> paraRefs = extractRefs(para);
            for (String raw : SENT_SPLIT.split(para)) {
                String seg = raw == null ? "" : raw.trim();
                if (seg.isEmpty()) {
                    continue;
                }
                if (isRefLine(seg)) {
                    fallbackRefs.addAll(extractRefs(seg));
                    continue;
                }
                Set<Integer> refs = new LinkedHashSet<>(extractRefs(seg));
                if (refs.isEmpty() && !paraRefs.isEmpty()) {
                    refs.addAll(paraRefs);
                }
                String text = CITE_MARK.matcher(seg).replaceAll("").replaceAll("\\s+", " ").trim();
                if (text.length() < MIN_CLAIM_LEN || CHITCHAT.matcher(text).matches()) {
                    continue;
                }
                out.add(new Claim(text, List.copyOf(refs)));
                if (out.size() >= MAX_CLAIMS) {
                    break;
                }
            }
        }
        if (!fallbackRefs.isEmpty()) {
            // 只补给"整段都没标注"的断言，不覆盖已有引用
            List<Claim> filled = new ArrayList<>(out.size());
            for (Claim c : out) {
                filled.add(c.refs().isEmpty() ? new Claim(c.text(), List.copyOf(fallbackRefs)) : c);
            }
            return filled;
        }
        return out;
    }

    /**
     * 是否是"引用列表行"而非事实陈述：`[1] 【标题】`、`[1] 标题`、`参考：…`。
     * 这类行本身不承载可判定的结论，混进断言只会把指标算歪。
     */
    static boolean isRefLine(String seg) {
        String s = seg.trim();
        if (s.isEmpty()) {
            return false;
        }
        if (s.startsWith("参考") || s.startsWith("依据") || s.startsWith("来源")) {
            return true;
        }
        // 引用块是"编号 + 标题"，没有句子结构：带逗号/句号或过长的一律当断言
        if (s.length() > 40 || s.contains("，") || s.contains("。") || s.contains(",")) {
            return false;
        }
        return s.matches("^[\\[【]\\s*\\d{1,2}\\s*[\\]】].*$");
    }

    static Set<Integer> extractRefs(String s) {
        Set<Integer> out = new LinkedHashSet<>();
        if (s == null || s.isBlank()) {
            return out;
        }
        Matcher m = CITE_REF.matcher(s);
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
}
