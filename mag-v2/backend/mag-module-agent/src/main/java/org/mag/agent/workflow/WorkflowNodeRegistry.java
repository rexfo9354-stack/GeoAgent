package org.mag.agent.workflow;

import lombok.extern.slf4j.Slf4j;
import org.mag.agent.workflow.node.WorkflowNodeExecutor;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 节点执行器注册表：新增节点类型只需新增一个 Spring Bean 实现 WorkflowNodeExecutor。
 */
@Slf4j
@Component
public class WorkflowNodeRegistry {

    private final Map<String, WorkflowNodeExecutor> byType = new LinkedHashMap<>();

    public WorkflowNodeRegistry(List<WorkflowNodeExecutor> executors) {
        for (WorkflowNodeExecutor executor : executors) {
            WorkflowNodeExecutor prev = byType.put(executor.type(), executor);
            if (prev != null) {
                log.warn("workflow node executor duplicated: type={} old={} new={}",
                    executor.type(), prev.getClass().getSimpleName(), executor.getClass().getSimpleName());
            }
        }
        log.info("workflow node registry ready: types={}", byType.keySet());
    }

    public WorkflowNodeExecutor get(String type) {
        return byType.get(type);
    }

    public boolean supports(String type) {
        return byType.containsKey(type);
    }

    public java.util.Set<String> types() {
        return byType.keySet();
    }
}
