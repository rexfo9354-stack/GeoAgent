package org.mag.agent.workflow.node.impl;

import com.fasterxml.jackson.databind.JsonNode;
import org.mag.agent.workflow.node.WorkflowNodeExecutor;
import org.mag.common.core.exception.ServiceException;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 变量聚合节点：多分支汇聚后按 first（第一个非空）或 concat（拼接）产出。
 * 输出：output，以及每个来源单独的快照 results。
 */
@Component
public class AggregatorNodeExecutor implements WorkflowNodeExecutor {

    @Override
    public String type() {
        return "aggregator";
    }

    @Override
    public NodeResult execute(NodeContext ctx) {
        JsonNode varsNode = ctx.node("variables");
        if (varsNode == null || !varsNode.isArray() || varsNode.isEmpty()) {
            throw new ServiceException("变量聚合节点至少需要一个变量");
        }
        String mode = ctx.text("mode").isBlank() ? "first" : ctx.text("mode");
        String separator = ctx.text("separator").isBlank() ? "\n" : ctx.vars().render(ctx.text("separator"));

        List<Map<String, Object>> items = new ArrayList<>();
        List<String> values = new ArrayList<>();
        for (JsonNode v : varsNode) {
            String path = v.asText("");
            if (path.isBlank()) {
                continue;
            }
            Object value = ctx.vars().resolve(path);
            String text = value == null ? "" : ctx.vars().stringify(value);
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("variable", path);
            item.put("value", text);
            item.put("empty", text.isBlank());
            items.add(item);
            values.add(text);
        }

        String output;
        if ("concat".equalsIgnoreCase(mode)) {
            output = String.join(separator, values);
        } else {
            output = values.stream().filter(s -> !s.isBlank()).findFirst().orElse("");
        }

        Map<String, Object> outputs = new LinkedHashMap<>();
        outputs.put("output", output);
        outputs.put("text", output);
        outputs.put("results", items);

        Map<String, Object> trace = new LinkedHashMap<>();
        trace.put("mode", mode);
        trace.put("items", items);
        return new NodeResult(outputs, null, trace);
    }
}
