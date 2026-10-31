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
 * start 节点：按声明的输入变量 schema 取值（必填校验 + 默认值），并注入变量表。
 * 未声明 schema 时兼容旧图：把运行输入原样作为全局变量。
 */
@Component
public class StartNodeExecutor implements WorkflowNodeExecutor {

    @Override
    public String type() {
        return "start";
    }

    @Override
    public NodeResult execute(NodeContext ctx) {
        JsonNode schema = ctx.node("variables");
        Map<String, Object> outputs = new LinkedHashMap<>();
        List<Map<String, Object>> declared = new ArrayList<>();
        Map<String, Object> traceInput = new LinkedHashMap<>();

        if (schema != null && schema.isArray() && !schema.isEmpty()) {
            for (JsonNode v : schema) {
                String name = v.path("name").asText("").trim();
                if (name.isBlank()) {
                    continue;
                }
                Object value = ctx.vars().resolve(name);
                if (value == null && v.has("default") && !v.get("default").isNull()) {
                    value = toJava(v.get("default"));
                }
                boolean required = v.path("required").asBoolean(false);
                if (value == null && required) {
                    throw new ServiceException("缺少必填输入变量: " + name);
                }
                Object finalValue = value == null ? "" : value;
                outputs.put(name, finalValue);
                ctx.vars().putAlias(name, finalValue);
                traceInput.put(name, finalValue);

                Map<String, Object> d = new LinkedHashMap<>();
                d.put("name", name);
                d.put("type", v.path("type").asText("string"));
                d.put("required", required);
                d.put("value", finalValue);
                declared.add(d);
            }
        } else {
            outputs.putAll(ctx.vars().globalSnapshot());
        }

        Map<String, Object> trace = new LinkedHashMap<>();
        trace.put("variables", declared.isEmpty() ? outputs : declared);
        return new NodeResult(outputs, null, trace);
    }

    private Object toJava(JsonNode n) {
        if (n == null || n.isNull()) {
            return null;
        }
        if (n.isTextual()) {
            return n.asText();
        }
        if (n.isNumber()) {
            return n.numberValue();
        }
        if (n.isBoolean()) {
            return n.asBoolean();
        }
        return n;
    }
}
