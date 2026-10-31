package org.mag.agent.workflow.node.impl;

import org.mag.agent.workflow.node.WorkflowNodeExecutor;
import org.mag.common.core.exception.ServiceException;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 旧版 condition 节点（单表达式）：保留兼容，出边条件用 true / false。
 * 新图请使用 if-else 节点。
 */
@Component
public class ConditionNodeExecutor implements WorkflowNodeExecutor {

    private static final Pattern PATTERN =
        Pattern.compile("^(.+?)\\s*(==|!=|contains|>=|<=|>|<)\\s*(.+)$", Pattern.CASE_INSENSITIVE);

    @Override
    public String type() {
        return "condition";
    }

    @Override
    public NodeResult execute(NodeContext ctx) {
        String expr = ctx.text("expression").trim();
        if (expr.isBlank()) {
            throw new ServiceException("condition 节点 expression 不能为空");
        }
        boolean result;
        if ("true".equalsIgnoreCase(expr) || "false".equalsIgnoreCase(expr)) {
            result = Boolean.parseBoolean(expr);
        } else {
            Matcher m = PATTERN.matcher(expr);
            if (!m.matches()) {
                throw new ServiceException("condition 表达式不支持: " + expr
                    + "（仅支持 变量 比较符 字面量，或 true/false）");
            }
            String left = operand(ctx, m.group(1).trim());
            String op = m.group(2).toLowerCase();
            String right = operand(ctx, m.group(3).trim());
            result = IfElseNodeExecutor.compare(left, op, right);
        }
        String branch = result ? "true" : "false";
        Map<String, Object> outputs = new LinkedHashMap<>();
        outputs.put("result", result);
        Map<String, Object> trace = new LinkedHashMap<>();
        trace.put("expression", expr);
        trace.put("result", result);
        return new NodeResult(outputs, branch, trace);
    }

    private String operand(NodeContext ctx, String raw) {
        String s = raw.trim();
        if (s.startsWith("{{") && s.endsWith("}}")) {
            Object v = ctx.vars().resolve(s);
            return v == null ? "" : ctx.vars().stringify(v);
        }
        if (s.length() >= 2 && ((s.startsWith("\"") && s.endsWith("\"")) || (s.startsWith("'") && s.endsWith("'")))) {
            return s.substring(1, s.length() - 1);
        }
        Object v = ctx.vars().resolve(s);
        return v == null ? s : ctx.vars().stringify(v);
    }
}
