package org.mag.agentsvc.supervisor;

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
import org.springframework.beans.factory.annotation.Value;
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
import java.util.stream.Collectors;

/**
 * Supervisor 路由式多智能体编排（langchain4j-agentic 1.22.0-beta32）。
 *
 * <p>默认子智能体管线按规格指纹缓存，避免每次 ask 重建；per-request 追踪经
 * {@link ThreadLocal} 代理 listener 注入。自定义子智能体同样按指纹缓存。</p>
 */
@Slf4j
@Component
@ConditionalOnExpression("'${mag.agent.mode:local}' == 'local' and ${mag.agent.ai.enabled:false}")
public class MagSupervisorService {

    private final ChatModel chatModel;
    private final MagRunLogClient runLog;
    private final ObjectProvider<PlatformToolCatalog> platformTools;
    private final ObjectProvider<KnowledgeTools> knowledgeTools;
    private final ObjectProvider<SpaceWeatherTools> spaceWeatherTools;

    /** 单次 Supervisor 最多调度子智能体次数（含汇总） */
    @Value("${mag.agent.supervisor.max-invocations:6}")
    private int maxInvocations;

    private final ConcurrentHashMap<String, SupervisorAgent> pipelineCache = new ConcurrentHashMap<>();

    /** 当前 ask 的追踪 listener；缓存管线挂 PROXY，运行时切到本 ThreadLocal */
    private static final ThreadLocal<AgentListener> REQUEST_LISTENER = new ThreadLocal<>();

    private static final AgentListener PROXY_LISTENER = new AgentListener() {
        @Override
        public void beforeAgentInvocation(AgentRequest request) {
            AgentListener d = REQUEST_LISTENER.get();
            if (d != null) {
                d.beforeAgentInvocation(request);
            }
        }

        @Override
        public void afterAgentInvocation(AgentResponse response) {
            AgentListener d = REQUEST_LISTENER.get();
            if (d != null) {
                d.afterAgentInvocation(response);
            }
        }
    };

    public MagSupervisorService(ChatModel chatModel,
                                MagRunLogClient runLog,
                                ObjectProvider<PlatformToolCatalog> platformTools,
                                ObjectProvider<KnowledgeTools> knowledgeTools,
                                ObjectProvider<SpaceWeatherTools> spaceWeatherTools) {
        this.chatModel = chatModel;
        this.runLog = runLog;
        this.platformTools = platformTools;
        this.knowledgeTools = knowledgeTools;
        this.spaceWeatherTools = spaceWeatherTools;
    }

    public Map<String, Object> ask(String question, String runId) {
        return ask(question, runId, defaultSubAgents());
    }

    public Map<String, Object> ask(String question, String runId, List<SubAgentSpec> subAgents) {
        List<SubAgentSpec> specs = subAgents == null || subAgents.isEmpty() ? defaultSubAgents() : subAgents;
        long start = System.currentTimeMillis();
        String q = question == null || question.isBlank() ? "请简要介绍地磁平台" : question;
        String effRunId = runId == null || runId.isBlank() ? "supervisor-" + System.currentTimeMillis() : runId;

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

        SupervisorAgent supervisor = pipelineCache.computeIfAbsent(fingerprint(specs), k -> buildPipeline(specs));

        Map<String, Object> result = new LinkedHashMap<>();
        long elapsed = System.currentTimeMillis() - start;
        REQUEST_LISTENER.set(listener);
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
            result.put("pipelineCached", true);
            runLog.report(effRunId, q, answer, "SUCCEEDED", "supervisor", elapsed, null, trace);
        } catch (Exception e) {
            log.warn("supervisor 多智能体编排失败，降级: {}", e.getMessage());
            elapsed = System.currentTimeMillis() - start;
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
        } finally {
            REQUEST_LISTENER.remove();
        }
        result.put("runId", effRunId);
        return result;
    }

    private SupervisorAgent buildPipeline(List<SubAgentSpec> specs) {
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
                    .listener(PROXY_LISTENER);
            if (tools instanceof Object[] many) {
                if (many.length > 0) {
                    builder.tools(many);
                }
            } else if (tools != null) {
                builder.tools(tools);
            }
            agents.add(builder.build());
        }
        int cap = Math.min(Math.max(2, maxInvocations), Math.max(2, specs.size() * 2));
        log.info("supervisor pipeline built: agents={} maxInvocations={} fingerprint={}",
            specs.size(), cap, fingerprint(specs));
        return AgenticServices.supervisorBuilder()
                .chatModel(chatModel)
                .name("mag-supervisor").description("地磁平台多智能体总调度")
                .supervisorContext(supervisorContext(specs))
                .subAgents(agents)
                .maxAgentsInvocations(cap)
                .responseStrategy(SupervisorResponseStrategy.LAST)
                .listener(PROXY_LISTENER)
                .build();
    }

    private static String fingerprint(List<SubAgentSpec> specs) {
        return specs.stream()
            .map(s -> s.name() + "|" + s.toolCategory() + "|" + nullToEmpty(s.description())
                + "|" + nullToEmpty(s.systemMessage()))
            .collect(Collectors.joining("||"));
    }

    private static String nullToEmpty(String s) {
        return s == null ? "" : s;
    }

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

    private Object toolsFor(String category) {
        String c = category == null ? "" : category.trim().toLowerCase(Locale.ROOT);
        return switch (c) {
            case "platform", "device", "devices", "mission", "task" -> {
                PlatformToolCatalog catalog = platformTools.getIfAvailable();
                yield catalog == null ? null : catalog.all();
            }
            case "knowledge", "doc", "docs" -> knowledgeTools.getIfAvailable();
            case "weather", "space", "space-weather", "noaa" -> spaceWeatherTools.getIfAvailable();
            default -> null;
        };
    }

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

    public record SubAgentSpec(String name, String description, String systemMessage, String toolCategory) {
    }

    private List<String> routedAgents(List<Map<String, Object>> trace) {
        return trace.stream()
                .map(e -> String.valueOf(e.get("agent")))
                .filter(n -> !"mag-supervisor".equals(n))
                .distinct()
                .toList();
    }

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
