package org.mag.agent.workflow.node.impl;

import com.fasterxml.jackson.databind.JsonNode;
import org.mag.agent.workflow.node.WorkflowNodeExecutor;
import org.mag.common.core.exception.ServiceException;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 条件分支节点（生产级）：多条件组，组内 AND/OR，出边按 caseId 选择；未命中走 else 出边。
 * 输出：result（命中的 caseId / else）、matched。
 *
 * <p>兼容旧图：类型 condition（单表达式）由 {@link ConditionNodeExecutor} 处理。</p>
 */
@Component
public class IfElseNodeExecutor implements WorkflowNodeExecutor {

    @Override
    public String type() {
        return "if-else";
    }

    @Override
    public NodeResult execute(NodeContext ctx) {
        JsonNode cases = ctx.node("cases");
        if (cases == null || !cases.isArray() || cases.isEmpty()) {
            throw new ServiceException("条件分支节点至少需要一个条件组");
        }
        List<Map<String, Object>> evaluated = new ArrayList<>();
        String matchedId = null;

        for (JsonNode c : cases) {
            String id = c.path("id").asText("");
            if (id.isBlank()) {
                id = "case_" + (evaluated.size() + 1);
            }
            String logic = c.path("logic").asText("AND").toUpperCase(Locale.ROOT);
            JsonNode conds = c.path("conditions");
            if (conds == null || !conds.isArray() || conds.isEmpty()) {
                throw new ServiceException("条件组 " + id + " 未配置条件");
            }
            boolean and = !"OR".equals(logic);
            boolean result = and;
            List<Map<String, Object>> rows = new ArrayList<>();
            for (JsonNode cond : conds) {
                String left = renderOperand(ctx, cond.path("left").asText(""));
                String op = cond.path("operator").asText("is").toLowerCase(Locale.ROOT);
                String right = renderOperand(ctx, cond.path("right").asText(""));
                boolean r = compare(left, op, right);
                if (and) {
                    result = result && r;
                } else {
                    result = result || r;
                }
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("left", left);
                row.put("operator", op);
                row.put("right", right);
                row.put("result", r);
                rows.add(row);
            }
            Map<String, Object> ev = new LinkedHashMap<>();
            ev.put("caseId", id);
            ev.put("logic", logic);
            ev.put("matched", result);
            ev.put("conditions", rows);
            evaluated.add(ev);
            if (result) {
                matchedId = id;
                break;
            }
        }

        String branch = matchedId == null ? "else" : matchedId;
        Map<String, Object> outputs = new LinkedHashMap<>();
        outputs.put("result", branch);
        outputs.put("matched", matchedId != null);

        Map<String, Object> trace = new LinkedHashMap<>();
        trace.put("cases", evaluated);
        trace.put("branch", branch);
        return new NodeResult(outputs, branch, trace);
    }

    /** 变量引用按原值渲染，字面量原样返回 */
    private String renderOperand(NodeContext ctx, String raw) {
        if (raw == null) {
            return "";
        }
        String s = raw.trim();
        if (s.startsWith("{{") && s.endsWith("}}") && s.indexOf("}}") == s.length() - 2) {
            Object v = ctx.vars().resolve(s);
            return v == null ? "" : ctx.vars().stringify(v);
        }
        return ctx.vars().render(raw);
    }

    static boolean compare(String left, String op, String right) {
        String l = left == null ? "" : left;
        String r = right == null ? "" : right;
        Double ln = number(l);
        Double rn = number(r);
        boolean bothNum = ln != null && rn != null;
        return switch (op) {
            case "is", "=", "==" -> bothNum ? ln.doubleValue() == rn.doubleValue() : l.equals(r);
            case "is_not", "≠", "!=" -> bothNum ? ln.doubleValue() != rn.doubleValue() : !l.equals(r);
            case "contains" -> l.contains(r);
            case "not_contains" -> !l.contains(r);
            case "starts_with" -> l.startsWith(r);
            case "ends_with" -> l.endsWith(r);
            case "empty" -> l.isBlank();
            case "not_empty" -> !l.isBlank();
            case ">" -> bothNum ? ln > rn : l.compareTo(r) > 0;
            case "<" -> bothNum ? ln < rn : l.compareTo(r) < 0;
            case ">=" -> bothNum ? ln >= rn : l.compareTo(r) >= 0;
            case "<=" -> bothNum ? ln <= rn : l.compareTo(r) <= 0;
            case "in" -> java.util.Arrays.stream(r.split(","))
                .map(String::trim).anyMatch(t -> t.equals(l));
            case "not_in" -> java.util.Arrays.stream(r.split(","))
                .map(String::trim).noneMatch(t -> t.equals(l));
            default -> throw new ServiceException("不支持的条件运算符: " + op);
        };
    }

    private static Double number(String s) {
        if (s == null || s.isBlank()) {
            return null;
        }
        try {
            return Double.valueOf(s.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
