package org.mag.agent.workflow.node.impl;

import org.mag.agent.mcp.MagMcpAgentClient;
import org.mag.agent.workflow.node.WorkflowNodeExecutor;
import org.mag.common.core.exception.ServiceException;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * agent-app 节点：按 appKey 调用 mag-agent-service 应用助手（含 Function Calling 工具白名单）。
 *
 * <pre>{@code
 * {
 *   "appKey": "duty-assistant",
 *   "message": "{{question}}",
 *   "outputVar": "agentReply",
 *   "timeoutMs": 120000
 * }
 * }</pre>
 * 输出：answer / appKey / mode / elapsedMs / raw。
 */
@Component
public class AgentAppNodeExecutor implements WorkflowNodeExecutor {

    private final MagMcpAgentClient agentClient;

    public AgentAppNodeExecutor(MagMcpAgentClient agentClient) {
        this.agentClient = agentClient;
    }

    @Override
    public String type() {
        return "agent-app";
    }

    @Override
    public NodeResult execute(NodeContext ctx) {
        String appKey = ctx.vars().render(ctx.text("appKey")).trim();
        if (appKey.isBlank()) {
            throw new ServiceException("agent-app 节点 appKey 不能为空");
        }
        String message = ctx.vars().render(ctx.text("message"));
        if (message.isBlank()) {
            throw new ServiceException("agent-app 节点 message 不能为空");
        }
        long start = System.currentTimeMillis();
        Map<String, Object> data = agentClient.chat(appKey, message, ctx.runId(), ctx.intValue("timeoutMs", 0));
        String answer = data.get("answer") == null ? "" : String.valueOf(data.get("answer"));

        Map<String, Object> outputs = new LinkedHashMap<>();
        outputs.put("answer", answer);
        outputs.put("text", answer);
        outputs.put("appKey", data.getOrDefault("appKey", appKey));
        outputs.put("mode", data.getOrDefault("mode", "local"));
        outputs.put("elapsedMs", data.getOrDefault("elapsedMs", System.currentTimeMillis() - start));
        outputs.put("raw", data);

        String alias = ctx.text("outputVar");
        if (!alias.isBlank()) {
            ctx.vars().putAlias(alias, answer);
        }
        ctx.vars().putAlias("lastAgent", answer);

        Map<String, Object> trace = new LinkedHashMap<>();
        trace.put("appKey", appKey);
        trace.put("message", message.length() > 500 ? message.substring(0, 500) + "…" : message);
        trace.put("elapsedMs", outputs.get("elapsedMs"));
        return new NodeResult(outputs, null, trace);
    }
}
