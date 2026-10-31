package org.mag.agent.workflow.node.impl;

import com.fasterxml.jackson.databind.JsonNode;
import org.mag.agent.workflow.WorkflowVariables;
import org.mag.agent.workflow.node.ContainerNodeExecutor;
import org.mag.agent.workflow.node.SubGraphInvoker;
import org.mag.common.core.exception.ServiceException;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 循环节点：条件为真则执行一轮子图，直到条件为假或达到 maxIterations。
 *
 * <p>轮次串行（下一轮依赖上一轮的输出回灌），每轮 fork 子作用域并注入
 * {@code iterationIndex}；子图最终值写回 {@code conditionVar}，供下一轮条件求值。</p>
 *
 * <p>输出：{@code output}（最后一轮最终值）、{@code iterations}（实际轮次）。</p>
 */
@Component
public class LoopNodeExecutor implements ContainerNodeExecutor {

    private static final Pattern EXPR =
        Pattern.compile("^(.+?)\\s*(==|!=|contains|>=|<=|>|<)\\s*(.+)$", Pattern.CASE_INSENSITIVE);
    private static final int HARD_MAX_ITERATIONS = 100;

    @Override
    public String type() {
        return "loop";
    }

    @Override
    public NodeResult execute(NodeContext ctx, SubGraphInvoker invoker) {
        String condition = ctx.text("condition").trim();
        if (condition.isBlank()) {
            throw new ServiceException("循环节点 condition 不能为空");
        }
        JsonNode subGraph = ctx.node("subGraph");
        if (subGraph == null || !subGraph.path("nodes").isArray() || subGraph.path("nodes").isEmpty()) {
            throw new ServiceException("循环节点缺少子流程");
        }
        int maxIterations = Math.max(1, Math.min(HARD_MAX_ITERATIONS, ctx.intValue("maxIterations", 10)));
        String conditionVar = blankTo(ctx.text("conditionVar"), "loopResult");
        long t0 = System.currentTimeMillis();

        List<Map<String, Object>> rounds = new ArrayList<>();
        Object last = null;
        int done = 0;
        for (int i = 0; i < maxIterations; i++) {
            if (!evalCondition(ctx, condition)) {
                break;
            }
            WorkflowVariables scope = ctx.vars().fork();
            scope.putLocal("iterationIndex", i);
            SubGraphInvoker.SubGraphOutcome outcome = invoker.invoke(subGraph, scope,
                ctx.runId() + ":" + ctx.nodeId() + "#" + i, i);

            Map<String, Object> round = new LinkedHashMap<>();
            round.put("index", i);
            round.put("status", outcome.status());
            round.put("ms", outcome.ms());
            if (outcome.error() != null) {
                round.put("error", outcome.error());
            }
            rounds.add(round);

            if (!outcome.ok()) {
                throw new ServiceException("循环第 " + (i + 1) + " 轮执行失败: " + outcome.error());
            }
            last = outcome.finalValue();
            ctx.vars().putAlias(conditionVar, last);
            done = i + 1;
        }

        Map<String, Object> outputs = new LinkedHashMap<>();
        outputs.put("output", last);
        outputs.put("iterations", done);
        String alias = ctx.text("outputVar").trim();
        if (!alias.isBlank()) {
            ctx.vars().putAlias(alias, last);
        }

        Map<String, Object> trace = new LinkedHashMap<>();
        trace.put("condition", condition);
        trace.put("maxIterations", maxIterations);
        trace.put("iterations", done);
        trace.put("conditionVar", conditionVar);
        trace.put("rounds", rounds);
        trace.put("ms", System.currentTimeMillis() - t0);
        return new NodeResult(outputs, null, trace);
    }

    /** 条件求值：true/false 字面量、单表达式（变量 比较符 字面量）、或纯变量真值判断 */
    private boolean evalCondition(NodeContext ctx, String expr) {
        if ("true".equalsIgnoreCase(expr)) {
            return true;
        }
        if ("false".equalsIgnoreCase(expr)) {
            return false;
        }
        Matcher m = EXPR.matcher(expr);
        if (!m.matches()) {
            return truthy(ctx.vars().resolve(expr));
        }
        String left = operand(ctx, m.group(1).trim());
        String op = m.group(2).toLowerCase(Locale.ROOT);
        String right = operand(ctx, m.group(3).trim());
        return IfElseNodeExecutor.compare(left, op, right);
    }

    private String operand(NodeContext ctx, String raw) {
        if (raw.startsWith("{{") && raw.endsWith("}}")) {
            Object v = ctx.vars().resolve(raw);
            return v == null ? "" : ctx.vars().stringify(v);
        }
        if (raw.length() >= 2 && ((raw.startsWith("\"") && raw.endsWith("\""))
            || (raw.startsWith("'") && raw.endsWith("'")))) {
            return raw.substring(1, raw.length() - 1);
        }
        Object v = ctx.vars().resolve(raw);
        return v == null ? raw : ctx.vars().stringify(v);
    }

    private static boolean truthy(Object value) {
        if (value == null) {
            return false;
        }
        if (value instanceof Boolean b) {
            return b;
        }
        if (value instanceof Number n) {
            return n.doubleValue() != 0;
        }
        if (value instanceof Collection<?> c) {
            return !c.isEmpty();
        }
        if (value instanceof Map<?, ?> m) {
            return !m.isEmpty();
        }
        String s = String.valueOf(value).trim();
        return !s.isEmpty() && !"false".equalsIgnoreCase(s) && !"0".equals(s);
    }

    private static String blankTo(String value, String def) {
        return value == null || value.isBlank() ? def : value.trim();
    }
}
