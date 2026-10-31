package org.mag.agent.workflow.node.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.mag.agent.mcp.MagMcpAgentClient;
import org.mag.agent.workflow.node.WorkflowNodeExecutor;
import org.mag.common.core.exception.ServiceException;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * tool 节点：调用已登记的 MCP Server 工具。
 *
 * <p>配置形如：
 * <pre>{@code
 * {
 *   "serverId": "mag-mcp-server",
 *   "toolName": "mission_list",
 *   "params": {
 *     "limit":   {"mode": "fixed",    "value": "5"},
 *     "keyword": {"mode": "variable", "value": "{{start_1.question}}"}
 *   },
 *   "outputVar": "missions",
 *   "timeoutMs": 30000
 * }
 * }</pre>
 * 参数归一（字符串 → schema 声明的 integer/number/boolean/object/array）由 agent-service 侧完成。</p>
 * 输出：output（文本回显）/ raw（结构化结果）/ isError / elapsedMs。
 */
@Component
public class ToolNodeExecutor implements WorkflowNodeExecutor {

    private final MagMcpAgentClient mcpClient;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public ToolNodeExecutor(MagMcpAgentClient mcpClient) {
        this.mcpClient = mcpClient;
    }

    @Override
    public String type() {
        return "tool";
    }

    @Override
    public NodeResult execute(NodeContext ctx) {
        String server = ctx.vars().render(ctx.text("serverId")).trim();
        String tool = ctx.vars().render(ctx.text("toolName")).trim();
        if (server.isBlank()) {
            throw new ServiceException("tool 节点 serverId 不能为空");
        }
        if (tool.isBlank()) {
            throw new ServiceException("tool 节点 toolName 不能为空");
        }
        Map<String, Object> args = renderParams(ctx);
        long start = System.currentTimeMillis();
        MagMcpAgentClient.Result result = mcpClient.call(server, tool, args, ctx.runId(), ctx.intValue("timeoutMs", 0));
        if (result.error()) {
            throw new ServiceException("MCP 工具返回错误: " + result.text());
        }

        Map<String, Object> outputs = new LinkedHashMap<>();
        outputs.put("output", result.text());
        outputs.put("raw", result.raw());
        outputs.put("isError", false);
        outputs.put("elapsedMs", result.elapsedMs());

        String alias = ctx.text("outputVar");
        if (!alias.isBlank()) {
            ctx.vars().putAlias(alias, result.text());
        }

        Map<String, Object> trace = new LinkedHashMap<>();
        trace.put("server", server);
        trace.put("tool", tool);
        trace.put("args", args);
        trace.put("isError", false);
        trace.put("elapsedMs", result.elapsedMs());
        trace.put("totalMs", System.currentTimeMillis() - start);
        return new NodeResult(outputs, null, trace);
    }

    /** 参数逐项渲染：{mode:fixed|variable, value}；普通标量按固定值处理 */
    private Map<String, Object> renderParams(NodeContext ctx) {
        Map<String, Object> args = new LinkedHashMap<>();
        JsonNode params = ctx.node("params");
        if (params == null || !params.isObject()) {
            return args;
        }
        params.fields().forEachRemaining(e -> {
            JsonNode spec = e.getValue();
            if (spec != null && spec.isObject() && spec.has("mode")) {
                String mode = spec.path("mode").asText("fixed");
                String raw = spec.path("value").asText("");
                args.put(e.getKey(), "variable".equalsIgnoreCase(mode) ? ctx.vars().render(raw) : raw);
            } else if (spec != null && spec.isTextual()) {
                args.put(e.getKey(), ctx.vars().render(spec.asText()));
            } else if (spec != null && !spec.isNull()) {
                args.put(e.getKey(), objectMapper.convertValue(spec, Object.class));
            }
        });
        return args;
    }
}
