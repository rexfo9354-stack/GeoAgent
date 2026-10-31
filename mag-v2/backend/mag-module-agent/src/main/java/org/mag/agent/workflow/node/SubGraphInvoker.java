package org.mag.agent.workflow.node;

import com.fasterxml.jackson.databind.JsonNode;
import org.mag.agent.workflow.WorkflowVariables;

import java.util.List;
import java.util.Map;

/**
 * 子图执行回调：由引擎在调用容器节点时注入。
 *
 * <p>容器节点（迭代 / 循环）只拿到这个函数式接口，不感知引擎实现，
 * 因此既能独立单测（mock 一个 invoker），也不会与
 * {@code MagLlmWorkflowExecutor} 形成 Spring 构造器循环依赖。</p>
 */
@FunctionalInterface
public interface SubGraphInvoker {

    /**
     * 执行一次子图。
     *
     * @param subGraph   子图对象（{@code config.subGraph}，含 nodes / edges）
     * @param scope      已 fork 并注入局部变量的子作用域（item / index / iterationIndex）
     * @param childRunId 子运行 id：{@code {rootRunId}:{nodeId}#{index}}，取消按前缀传播
     * @param index      轮次 / 元素下标（从 0 开始）
     */
    SubGraphOutcome invoke(JsonNode subGraph, WorkflowVariables scope, String childRunId, int index);

    /** 子图执行结果 */
    record SubGraphOutcome(String status,
                           Object finalValue,
                           int executedNodes,
                           List<Map<String, Object>> trace,
                           String error,
                           long ms) {

        public boolean ok() {
            return "SUCCEEDED".equals(status);
        }

        public static SubGraphOutcome failed(String error) {
            return new SubGraphOutcome("FAILED", null, 0, List.of(), error, 0);
        }
    }
}
