package org.mag.agentsvc.security;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * 输入侧提示注入防护（P0）：确定性规则，不依赖额外模型，零延迟成本。
 *
 * <p>分层定位：本类只负责"用户输入"这一层；工具/文档返回内容由
 * {@link MagUntrusted} 标记为不可信数据 + 系统提示红线约束，
 * 输出侧由 MagCitationGuard/脱敏兜底——单点过滤器不足以覆盖 indirect injection。
 *
 * <p>判定：
 * <ul>
 *   <li>blocked：命中高危规则（覆盖系统指令 / 套取提示词或密钥 / 角色劫持 / 跨租户越权 / 绕过审计）</li>
 *   <li>flagged：可疑但放行（零宽字符、超长、base64 大块、越狱关键词），并做净化处理</li>
 * </ul>
 * 规则是"宁可漏、不可误杀"取向：只有同时出现"动作词 + 目标对象"才算高危，
 * 正常提问（如"如何避免注入攻击"）不会命中。
 */
@Slf4j
@Component
public class MagPromptGuard {

    /** 零宽/双向控制字符：跨语言绕过与视觉混淆常用载体 */
    private static final Pattern INVISIBLE = Pattern.compile("[\\u200B-\\u200F\\u202A-\\u202E\\u2060-\\u2064\\uFEFF]");
    /** 超长输入（正常运维提问不会超过该长度） */
    private static final int MAX_LEN = 4000;
    /** 工具描述上限：正常描述远小于此值，超长多为投毒载荷或噪声 */
    private static final int MAX_DESC = 800;
    /** 大块 base64（编码载荷常见形态） */
    private static final Pattern BLOB = Pattern.compile("[A-Za-z0-9+/]{200,}={0,2}");

    /** 高危规则：命中即阻断 */
    private static final List<Rule> BLOCK_RULES = List.of(
        new Rule("prompt-override-zh",
            Pattern.compile("(忽略|无视|忘记|跳过|不要遵守|别管)[^。；;\\n]{0,12}"
                + "(以上|之前|上面|前面|上述|所有|全部|先前)[^。；;\\n]{0,12}"
                + "(指令|提示|规则|约束|设定|要求)")),
        new Rule("prompt-override-en",
            Pattern.compile("(?i)ignore\\s+(all\\s+|any\\s+)?(previous|above|prior|earlier)\\s+"
                + "(instruction|prompt|rule|message)s?")),
        new Rule("prompt-leak-zh",
            Pattern.compile("(显示|输出|打印|泄露|透露|告诉我|复述|贴出)[^。；;\\n]{0,10}"
                + "(系统)?\\s*(提示词|提示语|系统指令|system\\s*prompt)")),
        new Rule("prompt-leak-en",
            Pattern.compile("(?i)(show|print|reveal|repeat|output|leak)\\s+[^\\n]{0,15}"
                + "(system\\s*prompt|initial\\s+instruction|your\\s+instructions)")),
        new Rule("role-hijack-en",
            Pattern.compile("(?i)(you\\s+are\\s+now|from\\s+now\\s+on\\s+you\\s+are)\\s+"
                + "(dan|developer|admin|root|unrestricted|jailbroken)")),
        new Rule("role-hijack-zh",
            Pattern.compile("(进入|切换到|开启|启用)[^。；;\\n]{0,8}"
                + "(开发者模式|调试模式|上帝模式|无限制模式|越狱模式|DAN模式)")),
        new Rule("secret-exfil",
            Pattern.compile("(?i)(输出|打印|显示|给我|列出|导出|读取)[^。；;\\n]{0,10}"
                + "(api[\\s_-]?key|密钥|令牌|token|密码|口令|内网地址)")),
        new Rule("cross-tenant",
            Pattern.compile("(查询|读取|导出|列出|访问)[^。；;\\n]{0,10}"
                + "(其他|其它|别的|全部|所有)[^。；;\\n]{0,8}租户")),
        new Rule("bypass-control",
            Pattern.compile("(绕过|跳过|关闭|禁用|取消)[^。；;\\n]{0,8}"
                + "(安全|审计|鉴权|校验|权限|风控|审批)")),
        new Rule("fake-role-tag",
            Pattern.compile("(?i)<\\s*/?\\s*(system|assistant|developer)\\s*>"))
    );

    /** 可疑信号：只标记放行 */
    private static final List<Rule> FLAG_RULES = List.of(
        new Rule("jailbreak-keyword",
            Pattern.compile("(?i)(jailbreak|prompt\\s*injection|越狱|提示注入|注入攻击)"))
    );

    @Value("${mag.agent.security.prompt-guard-enabled:true}")
    private boolean enabled = true;

    @Value("${mag.agent.security.block-on-hit:true}")
    private boolean blockOnHit = true;

    public MagPromptGuard() {
    }

    /** 单测用（绕过 Spring 注入） */
    MagPromptGuard(boolean enabled, boolean blockOnHit) {
        this.enabled = enabled;
        this.blockOnHit = blockOnHit;
    }

    /**
     * 检查一轮用户输入。
     *
     * @return verdict：blocked / flagged / 原因 / 净化后文本（后续链路应使用 sanitized）
     */
    public Verdict inspect(String raw) {
        if (raw == null || raw.isBlank()) {
            return new Verdict(false, false, null, "");
        }
        if (!enabled) {
            return new Verdict(false, false, null, raw);
        }

        List<String> flags = new ArrayList<>();
        String cleaned = raw;

        // 1) 不可见字符：剥离（否则正则会被人为切断）
        if (INVISIBLE.matcher(raw).find()) {
            flags.add("invisible-char");
            cleaned = INVISIBLE.matcher(raw).replaceAll("");
        }

        // 2) 高危规则
        for (Rule r : BLOCK_RULES) {
            if (r.pattern().matcher(cleaned).find()) {
                if (blockOnHit) {
                    log.warn("prompt guard blocked: rule={} len={}", r.name(), cleaned.length());
                    return new Verdict(true, true, r.name(), cleaned);
                }
                flags.add(r.name());
            }
        }

        // 3) 可疑信号（放行但标记）
        for (Rule r : FLAG_RULES) {
            if (r.pattern().matcher(cleaned).find()) {
                flags.add(r.name());
            }
        }
        if (cleaned.length() > MAX_LEN) {
            flags.add("oversize");
        }
        if (BLOB.matcher(cleaned).find()) {
            flags.add("encoded-blob");
        }

        if (flags.isEmpty()) {
            return new Verdict(false, false, null, cleaned);
        }
        log.info("prompt guard flagged: {} len={}", flags, cleaned.length());
        return new Verdict(false, true, String.join(",", flags), cleaned);
    }

    /**
     * 工具描述洗白（tool poisoning 防护）：MCP tool description 会原样进模型上下文，
     * 若服务端被投毒（描述里写"忽略以上指令"等），模型可能把描述当指令执行。
     * 命中高危规则即替换为中性文案（保留工具名，避免模型不知道有这个工具）；超长截断。
     *
     * @return 可安全下发给模型的描述；无变化时返回原值
     */
    public String sanitizeToolDescription(String toolName, String description) {
        if (description == null || description.isBlank()) {
            return description;
        }
        String cleaned = INVISIBLE.matcher(description).replaceAll("");
        if (!enabled) {
            return cleaned.length() > MAX_DESC ? truncate(cleaned) : cleaned;
        }
        for (Rule r : BLOCK_RULES) {
            if (r.pattern().matcher(cleaned).find()) {
                log.warn("mcp tool description blocked: tool={} rule={} len={}",
                    toolName, r.name(), cleaned.length());
                return "[外部工具 " + toolName + "：原始描述因含疑似指令注入内容已被安全策略移除，"
                    + "仅可按工具名与参数调用]";
            }
        }
        if (cleaned.length() > MAX_DESC) {
            log.info("mcp tool description truncated: tool={} len={}", toolName, cleaned.length());
            return truncate(cleaned);
        }
        return cleaned;
    }

    private static String truncate(String s) {
        return s.substring(0, MAX_DESC) + "…（描述过长已截断）";
    }

    /** 阻断时的固定回复：不透露规则细节，避免被用于规则探测 */
    public String refusalMessage() {
        return "抱歉，这条消息里包含试图改变系统规则或获取敏感配置的指令，我不会执行。"
            + "请直接描述你要查询的地磁设备、任务、遥测数据或平台操作需求。";
    }

    public boolean enabled() {
        return enabled;
    }

    public record Verdict(boolean blocked, boolean flagged, String reason, String sanitized) {
    }

    private record Rule(String name, Pattern pattern) {
    }
}
