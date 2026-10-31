package org.mag.agent.workflow.node.impl;

import org.mag.agent.mcp.MagMcpAgentClient;
import org.mag.agent.workflow.node.WorkflowNodeExecutor;
import org.mag.common.core.exception.ServiceException;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * duty-briefing 节点：调用多智能体值班简报管线（并行采集 + AI 汇总）。
 *
 * <pre>{@code
 * {
 *   "question": "{{question}}",
 *   "limit": 10,
 *   "outputVar": "briefing",
 *   "timeoutMs": 120000
 * }
 * }</pre>
 * 输出：briefing / text / mode / agents / trace / elapsedMs / raw。
 */
@Component
public class DutyBriefingNodeExecutor implements WorkflowNodeExecutor {

    private final MagMcpAgentClient agentClient;

    public DutyBriefingNodeExecutor(MagMcpAgentClient agentClient) {
        this.agentClient = agentClient;
    }

    @Override
    public String type() {
        return "duty-briefing";
    }

    @Override
    public NodeResult execute(NodeContext ctx) {
        String question = ctx.vars().render(ctx.text("question"));
        if (question.isBlank()) {
            question = "值班简报";
        }
        Integer limit = null;
        if (ctx.node("limit") != null && ctx.node("limit").isNumber()) {
            limit = ctx.intValue("limit", 10);
        }
        long start = System.currentTimeMillis();
        Map<String, Object> data = agentClient.dutyBriefing(question, limit, ctx.runId(),
            ctx.intValue("timeoutMs", 0));
        if (data.get("error") != null && !String.valueOf(data.get("error")).isBlank()) {
            throw new ServiceException("多智能体值班简报失败: " + data.get("error"));
        }
        String briefing = data.get("briefing") == null ? "" : String.valueOf(data.get("briefing"));

        Map<String, Object> outputs = new LinkedHashMap<>();
        outputs.put("briefing", briefing);
        outputs.put("text", briefing);
        outputs.put("answer", briefing);
        outputs.put("mode", data.getOrDefault("mode", "agentic-parallel"));
        outputs.put("agents", data.get("agents"));
        outputs.put("trace", data.get("trace"));
        outputs.put("elapsedMs", data.getOrDefault("elapsedMs", System.currentTimeMillis() - start));
        outputs.put("raw", data);

        String alias = ctx.text("outputVar");
        if (!alias.isBlank()) {
            ctx.vars().putAlias(alias, briefing);
        }
        ctx.vars().putAlias("lastBriefing", briefing);

        Map<String, Object> trace = new LinkedHashMap<>();
        trace.put("question", question);
        trace.put("limit", limit);
        trace.put("mode", outputs.get("mode"));
        trace.put("agents", outputs.get("agents"));
        trace.put("elapsedMs", outputs.get("elapsedMs"));
        return new NodeResult(outputs, null, trace);
    }
}
