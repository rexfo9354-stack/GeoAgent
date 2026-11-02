package org.mag.agent.workflow.node.impl;

import com.fasterxml.jackson.databind.JsonNode;
import org.mag.agent.mcp.MagMcpAgentClient;
import org.mag.agent.workflow.node.ContainerNodeExecutor;
import org.mag.agent.workflow.node.SubGraphInvoker;
import org.mag.agent.workflow.node.WorkflowNodeExecutor;
import org.mag.common.core.exception.ServiceException;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * supervisor 节点：多智能体 Supervisor 编排（自定义子智能体 + 动态路由 + 汇总）。
 *
 * <p>该节点是一个容器节点：其 {@code config.subGraph} 即「子智能体编排图」，
 * 子图里的每个节点 = 一个子智能体，可自由增删改拆、通过连线表达编排关系。
 * 子智能体能力由其节点名称、类型与角色描述共同决定：</p>
 *
 * <pre>{@code
 * {
 *   "question": "{{question}}",
 *   "outputVar": "supervisorAnswer",
 *   "timeoutMs": 120000,
 *   "subGraph": {
 *     "nodes": [
 *       { "id": "n1", "type": "agent-app", "name": "设备运维", "config": { "role": "查询设备/告警/任务", "toolCategory": "platform" } },
 *       { "id": "n2", "type": "llm", "name": "知识检索", "config": { "role": "检索地磁知识库", "toolCategory": "knowledge" } }
 *     ],
 *     "edges": [ { "from": "n1", "to": "n2", "condition": "always" } ]
 *   }
 * }
 * }</pre>
 *
 * <p>输出：answer / text / mode / routedAgents / trace / elapsedMs / degraded / runId / raw。</p>
 *
 * <p>执行时把每个子图节点解析为 {@code {name, description, systemMessage, toolCategory}} 传给
 * agent-service 的 {@code POST /agent/v1/multi/run}，由总调度智能体（Supervisor）
 * 依据问题动态路由到对应子智能体并多轮汇总。连线用于可视化编排与结构复用，
 * 路由决策仍由 Supervisor 依据子智能体描述完成。</p>
 */
@Component
public class SupervisorNodeExecutor implements ContainerNodeExecutor {

    private final MagMcpAgentClient agentClient;

    public SupervisorNodeExecutor(MagMcpAgentClient agentClient) {
        this.agentClient = agentClient;
    }

    @Override
    public String type() {
        return "supervisor";
    }

    @Override
    public NodeResult execute(NodeContext ctx, SubGraphInvoker invoker) {
        String question = ctx.vars().render(ctx.text("question"));
        if (question.isBlank()) {
            question = "请简要说明当前平台状态";
        }
        long start = System.currentTimeMillis();

        List<Map<String, Object>> subAgents = parseSubAgents(ctx);
        Map<String, Object> data = agentClient.supervisorRun(question, ctx.runId(),
            ctx.intValue("timeoutMs", 0), subAgents);

        String answer = data.get("answer") == null ? "" : String.valueOf(data.get("answer"));
        if (answer.isBlank() && data.get("error") != null && !String.valueOf(data.get("error")).isBlank()) {
            throw new ServiceException("多智能体 Supervisor 编排失败: " + data.get("error"));
        }

        Map<String, Object> outputs = new LinkedHashMap<>();
        outputs.put("answer", answer);
        outputs.put("text", answer);
        outputs.put("mode", data.getOrDefault("mode", "agentic-supervisor"));
        outputs.put("routedAgents", data.get("routedAgents"));
        outputs.put("trace", data.get("trace"));
        outputs.put("elapsedMs", data.getOrDefault("elapsedMs", System.currentTimeMillis() - start));
        outputs.put("degraded", data.getOrDefault("degraded", false));
        outputs.put("runId", data.get("runId"));
        outputs.put("raw", data);

        String alias = ctx.text("outputVar");
        if (!alias.isBlank()) {
            ctx.vars().putAlias(alias, answer);
        }
        ctx.vars().putAlias("lastSupervisor", answer);

        Map<String, Object> trace = new LinkedHashMap<>();
        trace.put("question", question);
        trace.put("mode", outputs.get("mode"));
        trace.put("routedAgents", outputs.get("routedAgents"));
        trace.put("elapsedMs", outputs.get("elapsedMs"));
        trace.put("degraded", outputs.get("degraded"));
        trace.put("subAgentCount", subAgents.size());
        return new NodeResult(outputs, null, trace);
    }

    /**
     * 把子图节点解析为子智能体规格列表。
     * 每个子图节点（除 start/end）即一个子智能体：
     * <ul>
     *   <li>name = 节点 name（缺省用 id）</li>
     *   <li>description = 节点 config.role（角色描述，缺省按类型生成）</li>
     *   <li>systemMessage = config.systemPrompt（LLM 子智能体）或按角色生成</li>
     *   <li>toolCategory = config.toolCategory（显式）或按类型推断</li>
     * </ul>
     */
    private List<Map<String, Object>> parseSubAgents(NodeContext ctx) {
        JsonNode sub = ctx.node("subGraph");
        List<Map<String, Object>> specs = new ArrayList<>();
        if (sub == null || !sub.path("nodes").isArray()) {
            return specs;
        }
        for (JsonNode n : sub.path("nodes")) {
            String type = n.path("type").asText("");
            if ("start".equals(type) || "end".equals(type) || type.isBlank()) {
                continue; // 子图出入口不是子智能体
            }
            String id = n.path("id").asText("agent");
            String name = n.path("name").asText("").trim();
            if (name.isBlank()) {
                name = id;
            }
            JsonNode cfg = n.path("config");
            String role = cfg.path("role").asText("").trim();
            if (role.isBlank()) {
                role = defaultRole(type, name);
            }
            String systemMessage = cfg.path("systemPrompt").asText("").trim();
            if (systemMessage.isBlank()) {
                systemMessage = "你是「" + name + "」子智能体。" + role + "。所有关键事实必须来自可用工具或检索结果，禁止编造。";
            }
            String toolCategory = cfg.path("toolCategory").asText("").trim();
            if (toolCategory.isBlank()) {
                toolCategory = inferToolCategory(type);
            }

            Map<String, Object> spec = new LinkedHashMap<>();
            spec.put("name", id);
            spec.put("description", role);
            spec.put("systemMessage", systemMessage);
            spec.put("toolCategory", toolCategory);
            specs.add(spec);
        }
        return specs;
    }

    /** 按节点类型生成默认角色描述（子智能体的路由依据） */
    private String defaultRole(String type, String name) {
        return switch (type) {
            case "agent-app" -> "作为「" + name + "」应用专家，处理相关领域问题";
            case "knowledge" -> "作为知识检索专家，检索地磁探测原理、设备说明、操作规范等领域知识";
            case "duty-briefing" -> "作为值班简报专家，采集设备/任务/告警/KPI 并汇总";
            case "tool" -> "作为工具调用专家，调用 MCP 工具查询数据";
            default -> "作为「" + name + "」专家，处理相关领域问题";
        };
    }

    /** 按节点类型推断工具面类别（与 agent-service toolsFor 对齐） */
    private String inferToolCategory(String type) {
        return switch (type.toLowerCase(Locale.ROOT)) {
            case "tool", "agent-app" -> "platform";
            case "knowledge", "duty-briefing" -> "knowledge";
            default -> ""; // llm 等纯对话子智能体，不绑定工具面
        };
    }
}
