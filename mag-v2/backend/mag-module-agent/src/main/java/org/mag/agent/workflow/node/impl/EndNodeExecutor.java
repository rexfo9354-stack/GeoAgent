package org.mag.agent.workflow.node.impl;

import com.fasterxml.jackson.databind.JsonNode;
import org.mag.agent.workflow.node.WorkflowNodeExecutor;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 结束节点：按 outputs 映射输出；未配置时取 outputVar 或最后一个 LLM 回答。
 * 多字段输出时返回对象，单字段返回标量。
 */
@Component
public class EndNodeExecutor implements WorkflowNodeExecutor {

    @Override
    public String type() {
        return "end";
    }

    @Override
    public NodeResult execute(NodeContext ctx) {
        JsonNode outputsNode = ctx.node("outputs");
        Map<String, Object> trace = new LinkedHashMap<>();
        Object finalOutput;

        if (outputsNode != null && outputsNode.isArray() && !outputsNode.isEmpty()) {
            Map<String, Object> mapped = new LinkedHashMap<>();
            for (JsonNode o : outputsNode) {
                String name = o.path("name").asText("").trim();
                if (name.isBlank()) {
                    continue;
                }
                String value = o.path("value").asText("");
                mapped.put(name, ctx.vars().render(value));
            }
            finalOutput = mapped.size() == 1 ? mapped.values().iterator().next() : mapped;
            trace.put("outputs", mapped);
        } else {
            String varName = ctx.text("outputVar").trim();
            Object value = varName.isBlank() ? null : ctx.vars().resolve(varName);
            if (value == null) {
                Object last = ctx.vars().resolve("lastLlm");
                value = last == null ? "" : last;
            }
            finalOutput = value;
            trace.put("outputVar", varName.isBlank() ? "lastLlm" : varName);
        }

        Map<String, Object> outputs = new LinkedHashMap<>();
        outputs.put("__final", finalOutput);
        trace.put("final", finalOutput);
        return new NodeResult(outputs, null, trace);
    }
}
