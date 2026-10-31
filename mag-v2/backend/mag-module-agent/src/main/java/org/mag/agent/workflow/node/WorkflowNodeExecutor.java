package org.mag.agent.workflow.node;

import com.fasterxml.jackson.databind.JsonNode;
import org.mag.agent.workflow.WorkflowVariables;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 节点执行器 SPI（阶段6 生产级）：新增节点只需实现本接口并由 Spring 注册，
 * 引擎不再使用 switch 硬编码节点类型。
 */
public interface WorkflowNodeExecutor {

    /** 节点类型标识（与 graph.nodes[].type 对齐） */
    String type();

    /** 执行节点；异常由引擎统一按重试 / 超时 / 错误策略处理 */
    NodeResult execute(NodeContext ctx) throws Exception;

    /** 节点上下文 */
    record NodeContext(String nodeId,
                       String nodeName,
                       JsonNode config,
                       WorkflowVariables vars,
                       String runId,
                       Long tenantId,
                       Long userId) {

        public String text(String key) {
            return config == null ? "" : config.path(key).asText("");
        }

        public int intValue(String key, int def) {
            JsonNode n = config == null ? null : config.path(key);
            return n != null && n.isNumber() ? n.asInt() : def;
        }

        public double doubleValue(String key, double def) {
            JsonNode n = config == null ? null : config.path(key);
            return n != null && n.isNumber() ? n.asDouble() : def;
        }

        public JsonNode node(String key) {
            return config == null ? null : config.path(key);
        }
    }

    /** 节点执行结果：outputs 写入 nodeId 命名空间，branch 决定选中哪条出边（null=所有 always 出边） */
    record NodeResult(Map<String, Object> outputs, String branch, Map<String, Object> traceInput) {

        public static NodeResult of(Map<String, Object> outputs) {
            return new NodeResult(outputs == null ? Map.of() : outputs, null, Map.of());
        }

        public static NodeResult branch(Map<String, Object> outputs, String branch) {
            return new NodeResult(outputs == null ? Map.of() : outputs, branch, Map.of());
        }

        public NodeResult withTraceInput(Map<String, Object> input) {
            return new NodeResult(outputs, branch, input == null ? Map.of() : input);
        }
    }

    /** 便捷构造有序输出表 */
    static Map<String, Object> outputs(Object... kv) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) {
            map.put(String.valueOf(kv[i]), kv[i + 1]);
        }
        return map;
    }

    /** 分支节点用：出边条件键列表（画布/校验共用） */
    static List<String> branchKeys(String... keys) {
        return List.of(keys);
    }
}
