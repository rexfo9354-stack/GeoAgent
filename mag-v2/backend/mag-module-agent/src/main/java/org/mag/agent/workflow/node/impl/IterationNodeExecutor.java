package org.mag.agent.workflow.node.impl;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import org.mag.agent.workflow.WorkflowIterationPool;
import org.mag.agent.workflow.WorkflowVariables;
import org.mag.agent.workflow.node.ContainerNodeExecutor;
import org.mag.agent.workflow.node.SubGraphInvoker;
import org.mag.common.core.exception.ServiceException;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;

/**
 * 迭代节点：对输入数组逐元素执行子图。
 *
 * <p>每个元素 fork 一个子作用域并注入 {@code item} / {@code index}，
 * 因此子图既能看到父流程变量，又不会互相污染。并发走 {@link WorkflowIterationPool}，
 * 与引擎 nodePool 隔离，避免「容器等子图、子图等线程」死锁。</p>
 *
 * <p>输出：{@code output}（每轮 end 的最终值数组）、{@code length}。</p>
 */
@Component
@RequiredArgsConstructor
public class IterationNodeExecutor implements ContainerNodeExecutor {

    private static final int HARD_MAX_CONCURRENCY = 8;

    private final WorkflowIterationPool iterationPool;

    @Override
    public String type() {
        return "iteration";
    }

    @Override
    public NodeResult execute(NodeContext ctx, SubGraphInvoker invoker) {
        String inputPath = ctx.text("inputVar").trim();
        if (inputPath.isBlank()) {
            throw new ServiceException("迭代节点 inputVar 不能为空");
        }
        List<Object> items = asList(ctx.vars().resolve(inputPath), inputPath);
        JsonNode subGraph = ctx.node("subGraph");
        if (subGraph == null || !subGraph.path("nodes").isArray() || subGraph.path("nodes").isEmpty()) {
            throw new ServiceException("迭代节点缺少子流程");
        }

        String itemVar = blankTo(ctx.text("itemVar"), "item");
        String indexVar = blankTo(ctx.text("indexVar"), "index");
        int concurrency = Math.max(1, Math.min(HARD_MAX_CONCURRENCY, ctx.intValue("maxConcurrency", 1)));
        String errorStrategy = blankTo(ctx.text("errorStrategy"), "fail").toLowerCase(Locale.ROOT);
        long t0 = System.currentTimeMillis();

        List<Future<SubGraphInvoker.SubGraphOutcome>> futures = new ArrayList<>(items.size());
        for (int i = 0; i < items.size(); i++) {
            final int index = i;
            final Object item = items.get(i);
            futures.add(iterationPool.get().submit(() -> {
                WorkflowVariables scope = ctx.vars().fork();
                scope.putLocal(itemVar, item);
                scope.putLocal(indexVar, index);
                return invoker.invoke(subGraph, scope,
                    ctx.runId() + ":" + ctx.nodeId() + "#" + index, index);
            }));
        }

        List<Object> results = new ArrayList<>(items.size());
        List<Map<String, Object>> rounds = new ArrayList<>(items.size());
        for (int i = 0; i < futures.size(); i++) {
            SubGraphInvoker.SubGraphOutcome outcome;
            try {
                outcome = futures.get(i).get();
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
                futures.forEach(f -> f.cancel(true));
                throw new ServiceException("迭代被中断");
            } catch (ExecutionException ee) {
                Throwable cause = ee.getCause() == null ? ee : ee.getCause();
                outcome = SubGraphInvoker.SubGraphOutcome.failed(
                    cause.getMessage() == null ? cause.getClass().getSimpleName() : cause.getMessage());
            }

            Map<String, Object> round = new LinkedHashMap<>();
            round.put("index", i);
            round.put("status", outcome.status());
            round.put("ms", outcome.ms());
            if (outcome.error() != null) {
                round.put("error", outcome.error());
            }
            rounds.add(round);

            if (outcome.ok()) {
                results.add(outcome.finalValue());
                continue;
            }
            if ("fail".equals(errorStrategy)) {
                futures.forEach(f -> f.cancel(true));
                throw new ServiceException("迭代第 " + i + " 个元素执行失败: " + outcome.error());
            }
            if ("remove".equals(errorStrategy)) {
                continue;
            }
            // continue：占位 null，保证输出数组与输入下标对齐
            results.add(null);
        }

        Map<String, Object> outputs = new LinkedHashMap<>();
        outputs.put("output", results);
        outputs.put("length", results.size());
        String alias = ctx.text("outputVar").trim();
        if (!alias.isBlank()) {
            ctx.vars().putAlias(alias, results);
        }

        Map<String, Object> trace = new LinkedHashMap<>();
        trace.put("inputVar", inputPath);
        trace.put("items", items.size());
        trace.put("itemVar", itemVar);
        trace.put("indexVar", indexVar);
        trace.put("concurrency", concurrency);
        trace.put("errorStrategy", errorStrategy);
        trace.put("rounds", rounds);
        trace.put("ms", System.currentTimeMillis() - t0);
        return new NodeResult(outputs, null, trace);
    }

    /** 输入变量必须是数组；start 默认值可能是 JsonNode，这里一并展开 */
    private static List<Object> asList(Object raw, String path) {
        if (raw == null) {
            throw new ServiceException("迭代输入变量为空: " + path);
        }
        if (raw instanceof List<?> list) {
            return new ArrayList<>(list);
        }
        if (raw instanceof JsonNode node && node.isArray()) {
            List<Object> items = new ArrayList<>(node.size());
            node.forEach(child -> items.add(child.isTextual() ? child.asText()
                : child.isNumber() ? child.numberValue()
                : child.isBoolean() ? child.asBoolean() : child));
            return items;
        }
        throw new ServiceException("迭代输入必须是数组: " + path + "（当前类型 " + raw.getClass().getSimpleName() + "）");
    }

    private static String blankTo(String value, String def) {
        return value == null || value.isBlank() ? def : value.trim();
    }
}
