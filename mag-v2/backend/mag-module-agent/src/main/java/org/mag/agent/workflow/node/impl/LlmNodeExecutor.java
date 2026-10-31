package org.mag.agent.workflow.node.impl;

import org.mag.agent.workflow.WorkflowModelClient;
import org.mag.agent.workflow.node.WorkflowNodeExecutor;
import org.mag.common.core.exception.ServiceException;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * llm 节点：systemPrompt / prompt 支持 {{变量}} 插值，统一走模型网关。
 * 输出：text（回答）、model、usage；并写入全局别名 lastLlm（end 节点可引用）。
 */
@Component
public class LlmNodeExecutor implements WorkflowNodeExecutor {

    private final WorkflowModelClient modelClient;

    public LlmNodeExecutor(WorkflowModelClient modelClient) {
        this.modelClient = modelClient;
    }

    @Override
    public String type() {
        return "llm";
    }

    @Override
    public NodeResult execute(NodeContext ctx) {
        String prompt = ctx.vars().render(ctx.text("prompt"));
        if (prompt.isBlank()) {
            throw new ServiceException("llm 节点 prompt 不能为空");
        }
        String systemPrompt = ctx.vars().render(ctx.text("systemPrompt"));

        List<Map<String, Object>> messages = new ArrayList<>();
        if (!systemPrompt.isBlank()) {
            messages.add(Map.of("role", "system", "content", systemPrompt));
        }
        messages.add(Map.of("role", "user", "content", prompt));

        Double temperature = ctx.node("temperature") != null && ctx.node("temperature").isNumber()
            ? ctx.doubleValue("temperature", 0.2) : null;
        Integer maxTokens = ctx.node("maxTokens") != null && ctx.node("maxTokens").isNumber()
            ? ctx.intValue("maxTokens", 0) : null;

        WorkflowModelClient.ChatResponse resp = modelClient.chat(
            messages, ctx.text("model"), temperature, maxTokens);

        String text = resp.content() == null ? "" : resp.content();
        Map<String, Object> outputs = new LinkedHashMap<>();
        outputs.put("text", text);
        outputs.put("model", resp.model());
        outputs.put("usage", resp.usage());
        ctx.vars().putAlias("lastLlm", text);
        ctx.vars().putAlias("llm", text);

        Map<String, Object> trace = new LinkedHashMap<>();
        trace.put("systemPrompt", systemPrompt);
        trace.put("prompt", prompt);
        trace.put("model", resp.model());
        trace.put("usage", resp.usage());
        return new NodeResult(outputs, null, trace);
    }
}
