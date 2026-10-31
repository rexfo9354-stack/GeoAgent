package org.mag.agentsvc.duty;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.langchain4j.agentic.AgenticServices;
import dev.langchain4j.agentic.Agent;
import dev.langchain4j.agentic.UntypedAgent;
import dev.langchain4j.agentic.observability.AgentListener;
import dev.langchain4j.agentic.observability.AgentRequest;
import dev.langchain4j.agentic.observability.AgentResponse;
import dev.langchain4j.agentic.scope.AgenticScope;
import dev.langchain4j.agentic.scope.ResultWithAgenticScope;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.service.V;
import lombok.extern.slf4j.Slf4j;
import org.mag.agentsvc.client.MagPlatformToolClient;
import org.mag.agentsvc.client.MagRunLogClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 阶段7：多智能体值班简报（langchain4j-agentic 1.22.0-beta32）。
 * 管线 = 并行采集（设备/任务/告警/KPI 四个非AI智能体，确定性调用平台工具，不经模型）
 *       → 顺序汇总（AI 智能体，@V 绑定采集状态）。
 * 采集不经模型：避免小模型工具调用幻觉；汇总经模型：输出结构化值班简报。
 * 运行留痕经 MagRunLogClient 异步回写 mag-server（mag_agent_run）。
 */
@Slf4j
@Component
@ConditionalOnExpression("'${mag.agent.mode:platform}' == 'local' and ${mag.agent.ai.enabled:false}")
public class DutyBriefingService {

    /** 汇总智能体：@V 从 scope 绑定并行采集智能体写入的各域 JSON */
    public interface DutySummaryAgent {

        @Agent(description = "汇总值班简报")
        String summarize(@V("question") String question,
                         @V("devices") String devices,
                         @V("tasks") String tasks,
                         @V("alarms") String alarms,
                         @V("kpi") String kpi);
    }

    private final MagPlatformToolClient platform;
    private final ChatModel chatModel;
    private final MagRunLogClient runLog;
    private final ObjectMapper objectMapper;

    @Value("${mag.agent.duty.limit:10}")
    private int limit;

    private final ExecutorService collectorExecutor = Executors.newFixedThreadPool(4, r -> {
        Thread t = new Thread(r, "duty-collector");
        t.setDaemon(true);
        return t;
    });

    public DutyBriefingService(MagPlatformToolClient platform, ChatModel chatModel,
                               MagRunLogClient runLog, ObjectMapper objectMapper) {
        this.platform = platform;
        this.chatModel = chatModel;
        this.runLog = runLog;
        this.objectMapper = objectMapper;
    }

    /**
     * 运行多智能体值班简报管线。runId 用于运行留痕关联。
     */
    public Map<String, Object> briefing(String question, String runId, Integer limitOverride) {
        long start = System.currentTimeMillis();
        int effLimit = limitOverride != null && limitOverride > 0 ? Math.min(limitOverride, 50) : limit;
        String q = question == null || question.isBlank() ? "值班简报" : question;

        // 追踪：每个子智能体的调用耗时（AgentListener 由 agentic 回调）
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
                trace.add(e);
            }
        };

        // —— 并行采集（非AI智能体：确定性平台工具调用，失败降级为错误 JSON，不炸管线）——
        var devices = AgenticServices.nonAiAgentBuilder((AgenticScope s) -> safeJson(() -> platform.listDevices(effLimit)))
                .name("device-collector").description("并行采集设备状态").outputKey("devices").listener(listener).build();
        var tasks = AgenticServices.nonAiAgentBuilder((AgenticScope s) -> safeJson(() -> platform.listMissions(effLimit)))
                .name("task-collector").description("并行采集任务状态").outputKey("tasks").listener(listener).build();
        var alarms = AgenticServices.nonAiAgentBuilder((AgenticScope s) -> safeJson(() -> platform.listAlarms(effLimit)))
                .name("alarm-collector").description("并行采集活动告警").outputKey("alarms").listener(listener).build();
        var kpi = AgenticServices.nonAiAgentBuilder((AgenticScope s) -> safeJson(() -> platform.kpiSnapshot()))
                .name("kpi-collector").description("并行采集运营KPI").outputKey("kpi").listener(listener).build();

        // —— 汇总（AI 智能体：@V 绑定采集状态）——
        DutySummaryAgent summary = AgenticServices.agentBuilder(DutySummaryAgent.class)
                .chatModel(chatModel)
                .name("duty-summarizer").description("汇总值班简报")
                .systemMessage("""
                        你是地磁平台（MAG）的值班简报官。基于四个领域采集器提供的 JSON 数据汇总一份值班简报，
                        包含：总体态势、设备健康、任务进展、告警与处置建议。只使用给定数据，禁止编造。
                        用简洁中文，按小节输出，总量控制在 300 字以内。
                        """)
                .userMessage("""
                        值班问题：{{question}}
                        == 设备状态 ==
                        {{devices}}
                        == 任务状态 ==
                        {{tasks}}
                        == 告警 ==
                        {{alarms}}
                        == KPI ==
                        {{kpi}}
                        """)
                .outputKey("summary")
                .listener(listener)
                .build();

        Object collectors = AgenticServices.parallelBuilder()
                .subAgents(devices, tasks, alarms, kpi)
                .executor(collectorExecutor)
                .build();
        Object pipeline = AgenticServices.sequenceBuilder()
                .subAgents(collectors, summary)
                .build();

        Map<String, Object> result = new LinkedHashMap<>();
        long elapsed = System.currentTimeMillis() - start;
        try {
            ResultWithAgenticScope<String> r = ((UntypedAgent) pipeline)
                    .invokeWithAgenticScope(Map.of("question", q));
            String briefing = String.valueOf(r.agenticScope().readState("summary", ""));
            elapsed = System.currentTimeMillis() - start;
            result.put("briefing", briefing);
            result.put("mode", "agentic-parallel");
            result.put("agents", List.of("device-collector", "task-collector", "alarm-collector",
                    "kpi-collector", "duty-summarizer"));
            result.put("elapsedMs", elapsed);
            result.put("trace", trace);
            result.put("degraded", false);
            runLog.report(runId, q, briefing, "SUCCEEDED", "agentic", elapsed, null, trace);
        } catch (Exception e) {
            // 汇总失败降级：尽量从 scope/采集结果拼装可读简报，整 run 记 DEGRADED 而非 FAILED（非 5xx）
            log.warn("duty briefing summary failed, degrade: {}", e.getMessage());
            elapsed = System.currentTimeMillis() - start;
            String degraded = buildDegradedBriefing(q, e.getMessage());
            result.put("briefing", degraded);
            result.put("error", String.valueOf(e.getMessage()));
            result.put("mode", "agentic-parallel");
            result.put("elapsedMs", elapsed);
            result.put("trace", trace);
            result.put("degraded", true);
            result.put("agents", List.of("device-collector", "task-collector", "alarm-collector",
                    "kpi-collector", "duty-summarizer"));
            runLog.report(runId, q, degraded, "DEGRADED", "agentic", elapsed,
                    String.valueOf(e.getMessage()), trace);
        }
        return result;
    }

    /** 采集成功 + 汇总失败时的可读降级文案（不抛异常，调用方仍 200） */
    private String buildDegradedBriefing(String question, String err) {
        return """
                【值班简报 · 降级】汇总模型暂时不可用，以下为采集结果占位说明。
                问题：%s
                设备/任务/告警/KPI 已并行采集（见 trace）；AI 汇总失败：%s
                请稍后重试汇总，或直接在控制台查看设备与告警列表。
                """.formatted(question,
                err == null || err.isBlank() ? "unknown" : err.replace("\n", " "));
    }

    @FunctionalInterface
    private interface ThrowingSupplier<T> {
        T get() throws Exception;
    }

    /** 采集失败降级：返回错误 JSON，保证管线继续（其余域数据不受影响） */
    private String safeJson(ThrowingSupplier<?> call) {
        try {
            return objectMapper.writeValueAsString(call.get());
        } catch (Exception e) {
            return "{\"error\":\"" + (e.getMessage() == null ? "unknown" : e.getMessage().replace("\"", "'")) + "\"}";
        }
    }
}
