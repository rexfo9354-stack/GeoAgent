package org.mag.agent.workflow.node;

/**
 * 容器节点 SPI：节点内部还包含一张子图（迭代 / 循环）。
 *
 * <p>与普通 {@link WorkflowNodeExecutor} 的差别只有执行入口：引擎发现节点实现了本接口时，
 * 会额外注入 {@link SubGraphInvoker}，容器用它在每一轮次执行子图。</p>
 */
public interface ContainerNodeExecutor extends WorkflowNodeExecutor {

    /**
     * 容器节点不能脱离引擎单独执行（没有子图执行能力），
     * 由引擎统一走 {@link #execute(NodeContext, SubGraphInvoker)}。
     */
    @Override
    default NodeResult execute(NodeContext ctx) {
        throw new UnsupportedOperationException("容器节点必须由引擎注入 SubGraphInvoker 执行");
    }

    /** 执行容器节点：按轮次派生子作用域并调用 invoker 执行子图 */
    NodeResult execute(NodeContext ctx, SubGraphInvoker invoker) throws Exception;
}
