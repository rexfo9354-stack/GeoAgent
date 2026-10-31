package org.mag.agentsvc.hitl;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.langchain4j.agentic.AgenticServices;
import dev.langchain4j.agentic.UntypedAgent;
import dev.langchain4j.agentic.scope.AgenticScope;
import dev.langchain4j.agentic.scope.ResultWithAgenticScope;
import dev.langchain4j.agentic.workflow.HumanInTheLoop;
import lombok.extern.slf4j.Slf4j;
import org.mag.agentsvc.client.MagPlatformToolClient;
import org.mag.agentsvc.client.MagRunLogClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * 阶段7：HITL 派发审批——把人工确认收进智能体循环（humanInTheLoopBuilder）。
 * 管线 = dispatch-preparer（非AI智能体，调平台 prepareDispatch 出确认单）
 *       → human-in-the-loop（阻塞等待人工决策，超时自动拒绝）。
 * 决策通过后由本服务（非模型路径）调用平台 executeDispatch 落单——
 * 副作用工具永远不暴露给模型（§红线不变），双保险：平台侧 confirmId/TTL 仍然生效。
 */
@Slf4j
@Component
@ConditionalOnExpression("'${mag.agent.mode:platform}' == 'local'")
public class DispatchApprovalService {

    public record Pending(AgenticScope scope, Map<String, Object> plan,
                          CompletableFuture<String> decision, Instant deadline) {
    }

    private final MagPlatformToolClient platform;
    private final MagRunLogClient runLog;
    private final ObjectMapper objectMapper;

    @Value("${mag.agent.dispatch.confirm-timeout-sec:300}")
    private long confirmTimeoutSec;

    /** 待人工决策的运行（runId → pending） */
    private final ConcurrentHashMap<String, Pending> pendings = new ConcurrentHashMap<>();
    /** 已完成的运行结果（供 status 查询，简单限量） */
    private final ConcurrentHashMap<String, Map<String, Object>> results = new ConcurrentHashMap<>();

    private final ExecutorService pipelineExecutor = Executors.newFixedThreadPool(4, r -> {
        Thread t = new Thread(r, "dispatch-pipeline");
        t.setDaemon(true);
        return t;
    });

    public DispatchApprovalService(MagPlatformToolClient platform, MagRunLogClient runLog,
                                   ObjectMapper objectMapper) {
        this.platform = platform;
        this.runLog = runLog;
        this.objectMapper = objectMapper;
    }

    /**
     * 启动派发审批管线：立即返回，确认单生成后进入 PENDING_CONFIRM，
     * 等待 decision 端点裁决；超时自动拒绝。
     */
    public Map<String, Object> start(Long missionId, String runId) {
        String effRunId = runId == null || runId.isBlank() ? "dispatch-" + UUID.randomUUID() : runId;
        CompletableFuture<String> decision = new CompletableFuture<>();
        AtomicPlan planRef = new AtomicPlan();
        long startMs = System.currentTimeMillis();

        // 1) 非AI智能体：生成任务下发确认单（确定性平台调用，不经模型）
        var preparer = AgenticServices.nonAiAgentBuilder((AgenticScope s) -> {
                    Map<String, Object> plan = platform.prepareDispatch(missionId);
                    planRef.set(plan);
                    return plan;
                })
                .name("dispatch-preparer").description("生成任务下发确认单")
                .outputKey("dispatchPlan")
                .build();

        // 2) 环内人工确认：responseProvider 阻塞等待决策；超时自动拒绝
        HumanInTheLoop hitl = AgenticServices.humanInTheLoopBuilder()
                .description("任务派发需要人工确认：" + missionId)
                .responseProvider(scope -> {
                    pendings.put(effRunId, new Pending(scope, planRef.get(), decision,
                            Instant.now().plusSeconds(confirmTimeoutSec)));
                    try {
                        return decision.get(confirmTimeoutSec, TimeUnit.SECONDS);
                    } catch (TimeoutException te) {
                        return "REJECTED:CONFIRM_TIMEOUT";
                    } catch (Exception e) {
                        return "REJECTED:" + e.getMessage();
                    } finally {
                        pendings.remove(effRunId);
                    }
                })
                .outputKey("decision")
                .build();

        Object pipeline = AgenticServices.sequenceBuilder().subAgents(preparer, hitl).build();

        pipelineExecutor.submit(() -> {
            try {
                ResultWithAgenticScope<String> r = ((UntypedAgent) pipeline)
                        .invokeWithAgenticScope(Map.of("missionId", missionId));
                String decisionText = String.valueOf(r.agenticScope().readState("decision", ""));
                boolean approved = decisionText.startsWith("APPROVED");
                String execution;
                if (approved) {
                    Map<String, Object> plan = planRef.get();
                    Object confirmId = plan == null ? null : plan.get("confirmId");
                    if (confirmId != null && !String.valueOf(confirmId).isBlank()) {
                        execution = objectMapper.writeValueAsString(
                                platform.executeDispatch(String.valueOf(confirmId), true));
                    } else {
                        execution = "平台确认单缺少 confirmId，未执行";
                    }
                } else {
                    execution = "未执行（决策=" + decisionText + "）";
                }
                long elapsed = System.currentTimeMillis() - startMs;
                Map<String, Object> done = new LinkedHashMap<>();
                done.put("runId", effRunId);
                done.put("state", approved ? "EXECUTED" : "REJECTED");
                done.put("decision", decisionText);
                done.put("execution", execution);
                done.put("elapsedMs", elapsed);
                results.put(effRunId, done);
                trimResults();
                runLog.report(effRunId, "派发审批 missionId=" + missionId,
                        objectMapper.writeValueAsString(done), approved ? "SUCCEEDED" : "REJECTED",
                        "agentic-hitl", elapsed, null, Map.of("plan", planRef.safe(), "decision", decisionText));
            } catch (Exception e) {
                log.warn("dispatch pipeline failed: {}", e.getMessage());
                Map<String, Object> done = new LinkedHashMap<>();
                done.put("runId", effRunId);
                done.put("state", "FAILED");
                done.put("error", String.valueOf(e.getMessage()));
                results.put(effRunId, done);
                runLog.report(effRunId, "派发审批 missionId=" + missionId, null, "FAILED",
                        "agentic-hitl", System.currentTimeMillis() - startMs,
                        String.valueOf(e.getMessage()), planRef.safe());
            }
        });

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("runId", effRunId);
        out.put("missionId", missionId);
        out.put("state", "STARTING");
        out.put("note", "任务下发确认单生成后进入 PENDING_CONFIRM；" + confirmTimeoutSec + " 秒未决策自动拒绝");
        return out;
    }

    /** 查询状态：等待决策 → PENDING_CONFIRM（带确认单）；否则已完成结果 */
    public Map<String, Object> status(String runId) {
        Pending p = pendings.get(runId);
        if (p != null) {
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("runId", runId);
            out.put("state", "PENDING_CONFIRM");
            out.put("deadline", p.deadline().toString());
            out.put("plan", p.plan());
            return out;
        }
        Map<String, Object> done = results.get(runId);
        if (done != null) {
            return done;
        }
        return Map.of("runId", runId, "state", "UNKNOWN");
    }

    /** 人工决策：APPROVED → 管线继续执行；REJECTED → 管线终止 */
    public Map<String, Object> decide(String runId, boolean approve, String note) {
        Pending p = pendings.get(runId);
        if (p == null) {
            throw new org.mag.common.core.exception.ServiceException("无待确认的派发运行：" + runId);
        }
        String d = (approve ? "APPROVED" : "REJECTED") + (note == null || note.isBlank() ? "" : ":" + note);
        p.decision().complete(d);
        return Map.of("runId", runId, "decision", d, "accepted", true);
    }

    /** 简单限量，避免长期运行累积 */
    private void trimResults() {
        if (results.size() > 500) {
            Iterator<String> it = results.keys().asIterator();
            for (int i = 0; i < 100 && it.hasNext(); i++) {
                results.remove(it.next());
            }
        }
    }

    /** planRef 的线程安全包装（plan 由 preparer 线程写，status/trace 线程读） */
    private static final class AtomicPlan {
        private volatile Map<String, Object> plan;

        void set(Map<String, Object> p) {
            this.plan = p;
        }

        Map<String, Object> get() {
            return plan;
        }

        Map<String, Object> safe() {
            Map<String, Object> p = plan;
            return p == null ? Map.of() : p;
        }
    }
}
