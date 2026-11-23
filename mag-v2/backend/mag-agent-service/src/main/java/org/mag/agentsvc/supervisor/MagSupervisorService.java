package org.mag.agentsvc.supervisor;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.langchain4j.agentic.AgenticServices;
import dev.langchain4j.agentic.UntypedAgent;
import dev.langchain4j.agentic.observability.AgentListener;
import dev.langchain4j.agentic.supervisor.SupervisorAgent;
import dev.langchain4j.agentic.supervisor.SupervisorResponseStrategy;
import dev.langchain4j.agentic.observability.AgentRequest;
import dev.langchain4j.agentic.observability.AgentResponse;
import dev.langchain4j.agentic.scope.ResultWithAgenticScope;
import dev.langchain4j.model.chat.ChatModel;
import lombok.extern.slf4j.Slf4j;
import org.mag.agentsvc.client.MagRunLogClient;
import org.mag.agentsvc.tools.KnowledgeTools;
import org.mag.agentsvc.tools.PlatformToolCatalog;
import org.mag.agentsvc.tools.SpaceWeatherTools;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Supervisor 路由式多智能体编排（langchain4j-agentic 1.22.0-beta32）。
 *
 * 管线 = 三个专业子智能体（设备运维 / 知识检索 / 空间天气）+ 一个 Supervisor 调度中枢。
 * Supervisor 读用户问题 → 依据各子智能体的 @Agent.description 路由到对应专家 →
 * 可多轮调度（maxAgentsInvocations 防循环）→ 最终汇总成一份答复。
 *
 * 与已有模式的关系：
 *  - DutyBriefingService = 并行采集 + 串行汇总（无路由，固定管线）
 *  - DispatchApprovalService = 串行 + 人机回环（无路由）
 *  - 本服务 = 动态路由（Supervisor 决策「该派给谁」），三者互补，覆盖多智能体三种主流形态。
 *
 * 红线沿用：副作用（executeDispatch）永不进入子智能体工具面，子智能体只读查询/检索。
 * 降级：任一子智能体失败不炸整体，Supervisor 汇总时说明，整 run 记 DEGRADED 而非 FAILED。
 */
@Slf4j
@Component
@ConditionalOnExpression("'${mag.agent.mode:platform}' == 'local' and ${mag.agent.ai.enabled:false}")
public class MagSupervisorService {

    private final ChatModel chatModel;
    private final MagRunLogClient runLog;
    private final ObjectMapper objectMapper;
    private final ObjectProvider<PlatformToolCatalog> platformTools;
    private final ObjectProvider<KnowledgeTools> knowledgeTools;
    private final ObjectProvider<SpaceWeatherTools> spaceWeatherTools;

    public MagSupervisorService(ChatModel chatModel,
                                MagRunLogClient runLog,
                                ObjectMapper objectMapper,
                                ObjectProvider<PlatformToolCatalog> platformTools,
                                ObjectProvider<KnowledgeTools> knowledgeTools,
                                ObjectProvider<SpaceWeatherTools> spaceWeatherTools) {
        this.chatModel = chatModel;
        this.runLog = runLog;
        this.objectMapper = objectMapper;
        this.platformTools = platformTools;
        this.knowledgeTools = knowledgeTools;
        this.spaceWeatherTools = spaceWeatherTools;
    }

    /**
     * 运行 Supervisor 路由式多智能体管线。runId 用于运行留痕关联。
     *
     * @param question 用户问题
     * @param runId    运行 ID（可为空，自动生成）
     * @return 含答复、路由 trace、降级标记的结果
     */
    public Map<String, Object> ask(String question, String runId) {
        return ask(question, runId, defaultSubAgents());
    }

    /**
     * 运行 Supervisor 路由式多智能体管线（自定义子智能体）。
     *
     * <p>子智能体由 {@code subAgents} 描述，运行时用 {@code UntypedAgentBuilder} 动态构建
     * （不依赖静态 {@code @Agent} 接口），从而让工作流里的 supervisor 节点可自由增删改
     * 子智能体：每个子图节点即一个子智能体，其名称 / 角色 / 绑定工具面均可配置。</p>
     *
     * @param question 用户问题
     * @param runId    运行 ID
     * @param subAgents 子智能体规格列表（名称、描述、系统提示、工具类别）
     * @return 含答复、路由 trace、降级标记的结果
     */
    public Map<String, Object> ask(String question, String runId, List<SubAgentSpec> subAgents) {
        List<SubAgentSpec> specs = subAgents == null || subAgents.isEmpty() ? defaultSubAgents() : subAgents;
        long start = System.currentTimeMillis();
        String q = question == null || question.isBlank() ? "请简要介绍地磁平台" : question;
        String effRunId = runId == null || runId.isBlank() ? "supervisor-" + System.currentTimeMillis() : runId;

        // 追踪：每个子智能体是否被路由到 + 调用耗时 + 输出（AgentListener 由 agentic 回调）
        List<Map<String, Object>> trace = new CopyOnWriteArrayList<>();
        Map<String, Long> starts = new ConcurrentHashMap<>();
        AgentListener listener = new AgentListener() {
            @Override
            public void beforeAgentInvocation(AgentRequest request) {
                starts.put(request.agentName(), System.currentTimeMillis());
            }

            @Override
            public void afterAgentInvocation(AgentResponse response) {
                Long s = starts.remove(response.agentName());
                Map<String, Object> e = new LinkedHashMap<>();
                e.put("agent", response.agentName());
                e.put("ms", s == null ? 0L : System.currentTimeMillis() - s);
                Object out = response.output();
                if (out != null) {
                    e.put("output", out instanceof String str ? str : String.valueOf(out));
                }
                trace.add(e);
            }
        };

        // —— 动态构建子智能体：按规格绑定工具面（无静态接口注解）——
        List<UntypedAgent> agents = new ArrayList<>(specs.size());
        for (SubAgentSpec spec : specs) {
            Object tools = toolsFor(spec.toolCategory());
            dev.langchain4j.agentic.agent.UntypedAgentBuilder builder = AgenticServices.agentBuilder()
                    .chatModel(chatModel)
                    .name(spec.name())
                    .description(spec.description())
                    .inputKey(String.class, "task")
                    .systemMessage(spec.systemMessage())
                    .userMessage("你被委派了以下任务，请使用可用工具完成并返回最终结论。委派任务：{{task}}")
                    .listener(listener);
            if (tools instanceof Object[] many) {
                if (many.length > 0) {
                    builder.tools(many);
                }
            } else if (tools != null) {
                builder.tools(tools);
            }
            agents.add(builder.build());
        }

        // —— Supervisor 调度中枢：动态路由，最终汇总为一份中文答复 ——
        SupervisorAgent supervisor = AgenticServices.supervisorBuilder()
                .chatModel(chatModel)
                .name("mag-supervisor").description("地磁平台多智能体总调度")
                .supervisorContext(supervisorContext(specs))
                .subAgents(agents)
                .maxAgentsInvocations(Math.min(20, Math.max(3, specs.size() * 3)))
                .responseStrategy(SupervisorResponseStrategy.LAST)
                .listener(listener)
                .build();

        Map<String, Object> result = new LinkedHashMap<>();
        long elapsed = System.currentTimeMillis() - start;
        try {
            ResultWithAgenticScope<String> r = supervisor.invokeWithAgenticScope(q);
            String answer = r.result();
            if (answer == null || answer.isBlank()) {
                answer = String.valueOf(r.agenticScope().readState("finalAnswer", ""));
            }
            elapsed = System.currentTimeMillis() - start;
            result.put("answer", answer);
            result.put("mode", "agentic-supervisor");
            result.put("trace", trace);
            result.put("routedAgents", routedAgents(trace));
            result.put("elapsedMs", elapsed);
            result.put("degraded", false);
            runLog.report(effRunId, q, answer, "SUCCEEDED", "supervisor", elapsed, null, trace);
        } catch (Exception e) {
            log.warn("supervisor 多智能体编排失败，降级: {}", e.getMessage());
            elapsed = System.currentTimeMillis() - start;
            // 降级兜底：supervisor 汇总（done 动作 JSON 解析）偶发失败时，
            // 子智能体其实已成功执行，从 trace 提取其真实输出拼成答复，而非只回「调度失败」。
            String degraded = salvageSubagentOutputs(trace);
            if (degraded == null) {
                degraded = "【多智能体答复 · 降级】调度失败：" + safeErr(e) + "。请稍后重试或直接查看设备/知识/天气模块。";
            }
            result.put("answer", degraded);
            result.put("error", safeErr(e));
            result.put("mode", "agentic-supervisor");
            result.put("trace", trace);
            result.put("routedAgents", routedAgents(trace));
            result.put("elapsedMs", elapsed);
            result.put("degraded", true);
            runLog.report(effRunId, q, degraded, "DEGRADED", "supervisor", elapsed, safeErr(e), trace);
        }
        result.put("runId", effRunId);
        return result;
    }

    /** 默认三个专业子智能体（设备运维 / 知识检索 / 空间天气），兼容旧配置 */
    private List<SubAgentSpec> defaultSubAgents() {
        return List.of(
            new SubAgentSpec("device-ops",
                "地磁设备运维专家：查询设备在线状态、活动告警、任务列表与详情",
                "你是地磁平台设备运维专家。只回答设备状态、告警、任务相关问题；所有数字必须来自工具返回，禁止编造。",
                "platform"),
            new SubAgentSpec("knowledge",
                "知识检索专家：检索地磁探测原理、设备使用说明、平台操作指南等领域知识",
                "你是地磁平台知识检索专家。回答前必须调用知识检索工具，关键事实标注引用编号，未命中时如实说明。",
                "knowledge"),
            new SubAgentSpec("space-weather",
                "空间天气专家：查询 NOAA SWPC 的 Kp 指数、预报与磁暴等级，判断作业窗口",
                "你是空间天气专家。只回答 Kp 指数、磁暴窗口、NOAA 等级相关问题；所有数字必须来自工具返回。",
                "weather"));
    }

    /** 按工具类别返回对应的工具面对象（供 UntypedAgentBuilder.tools 绑定） */
    private Object toolsFor(String category) {
        String c = category == null ? "" : category.trim().toLowerCase(Locale.ROOT);
        return switch (c) {
            case "platform", "device", "devices", "mission", "task" -> {
                PlatformToolCatalog catalog = platformTools.getIfAvailable();
                yield catalog == null ? null : catalog.all();
            }
            case "knowledge", "doc", "docs" -> knowledgeTools.getIfAvailable();
            case "weather", "space", "space-weather", "noaa" -> spaceWeatherTools.getIfAvailable();
            default -> null; // 无工具面的纯 LLM 子智能体
        };
    }

    /** 依据子智能体列表动态生成 Supervisor 调度提示（路由规则来自每个子智能体的 name/description） */
    private String supervisorContext(List<SubAgentSpec> specs) {
        StringBuilder sb = new StringBuilder();
        sb.append("你是地磁平台（MAG）的多智能体总调度。分析用户问题，判断该交给哪个子智能体处理：\n");
        for (SubAgentSpec spec : specs) {
            sb.append("- 子智能体「").append(spec.name()).append("」：").append(spec.description()).append("\n");
        }
        sb.append("一个复杂问题可能涉及多个领域，可以依次调度多个子智能体获取结果。\n");
        sb.append("最后基于各子智能体的返回，用简洁中文汇总一份完整答复；子智能体未命中或失败时如实说明，禁止编造。\n\n");
        sb.append("【输出格式硬性要求】结束时以 agentName=\"done\"、arguments 里带一个名为 \"response\" 的参数返回。\n");
        sb.append("response 的值必须是「单段、无换行、无 Markdown 符号（不要用 # * - 列表）的纯文本中文答复」，控制在 200 字以内。\n");
        sb.append("不要输出多余字段、不要用 JSON 嵌套，保持最简结构：{\"agentName\":\"done\",\"arguments\":{\"response\":\"……简洁答复……\"}}");
        return sb.toString();
    }

    /** 子智能体规格：由工作流 supervisor 节点子图中的每个节点解析而来 */
    public record SubAgentSpec(String name, String description, String systemMessage, String toolCategory) {
    }

    /** 从 trace 提取被实际路由到的子智能体名（去重，保持顺序） */
    private List<String> routedAgents(List<Map<String, Object>> trace) {
        return trace.stream()
                .map(e -> String.valueOf(e.get("agent")))
                .filter(n -> !"mag-supervisor".equals(n))
                .distinct()
                .toList();
    }

    /** 降级兜底：supervisor 汇总解析失败时，从 trace 提取子智能体真实输出拼成答复 */
    private String salvageSubagentOutputs(List<Map<String, Object>> trace) {
        StringBuilder sb = new StringBuilder();
        boolean any = false;
        for (Map<String, Object> e : trace) {
            String agent = String.valueOf(e.get("agent"));
            if ("mag-supervisor".equals(agent)) {
                continue;
            }
            Object out = e.get("output");
            if (out == null || String.valueOf(out).isBlank()) {
                continue;
            }
            String text = String.valueOf(out);
            if (text.length() > 800) {
                text = text.substring(0, 800) + "…";
            }
            if (any) {
                sb.append('\n');
            }
            sb.append(text);
            any = true;
        }
        if (!any) {
            return null;
        }
        return "【多智能体答复 · 降级汇总】" + sb;
    }

    private String safeErr(Exception e) {
        String m = e.getMessage();
        return m == null || m.isBlank() ? "unknown" : m.replace("\n", " ");
    }
}
