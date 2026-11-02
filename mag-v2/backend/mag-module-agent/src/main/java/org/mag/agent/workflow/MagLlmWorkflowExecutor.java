package org.mag.agent.workflow;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.mag.agent.workflow.node.ContainerNodeExecutor;
import org.mag.agent.workflow.node.SubGraphInvoker;
import org.mag.agent.workflow.node.WorkflowNodeExecutor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

/**
 * LLM 工作流 DAG 执行器（生产级）：
 * <ul>
 *   <li>拓扑波次调度：同一波次内就绪节点并行执行，支持扇出/扇入；</li>
 *   <li>分支激活：只有被选中的出边才会激活下游，未激活路径标记 SKIPPED；</li>
 *   <li>变量命名空间：nodeId.var（Dify 风格），节点输出自动写入；</li>
 *   <li>节点级重试 / 超时（看门狗中断）/ 错误策略（fail | continue）；</li>
 *   <li>可取消 + 全量 trace（input/output 不截断，仅超长截断并标记）。</li>
 * </ul>
 */
@Slf4j
@Component
public class MagLlmWorkflowExecutor {

    /** 单次运行最多执行节点数（防失控） */
    public static final int MAX_NODES_EXECUTED = 200;
    /** 容器节点（迭代/循环/多智能体编排）类型：超时上限放宽到 10 分钟 */
    private static final Set<String> CONTAINER_TYPES = Set.of("iteration", "loop", "supervisor");
    /** trace 单字段落库上限（字符） */
    private static final int TRACE_VALUE_LIMIT = 32768;

    private final ObjectMapper objectMapper;
    private final WorkflowNodeRegistry registry;
    private final WorkflowGraphValidator validator;
    private final WorkflowRunRegistry runRegistry;
    private final ExecutorService nodePool;
    private final ScheduledExecutorService watchdog;
    private final long defaultTimeoutMs;
    private final Object eventLock = new Object();

    public MagLlmWorkflowExecutor(ObjectMapper objectMapper,
                                  WorkflowNodeRegistry registry,
                                  WorkflowGraphValidator validator,
                                  WorkflowRunRegistry runRegistry,
                                  @Value("${mag.workflow.node-timeout-ms:120000}") long defaultTimeoutMs) {
        this.objectMapper = objectMapper;
        this.registry = registry;
        this.validator = validator;
        this.runRegistry = runRegistry;
        this.defaultTimeoutMs = Math.max(5000, defaultTimeoutMs);
        int threads = Math.max(4, Math.min(16, Runtime.getRuntime().availableProcessors() * 2));
        this.nodePool = Executors.newFixedThreadPool(threads, r -> {
            Thread t = new Thread(r, "mag-wf-node");
            t.setDaemon(true);
            return t;
        });
        this.watchdog = Executors.newScheduledThreadPool(2, r -> {
            Thread t = new Thread(r, "mag-wf-watchdog");
            t.setDaemon(true);
            return t;
        });
    }

    /** 执行结果：status ∈ SUCCEEDED / FAILED / CANCELLED */
    public record ExecResult(String status, Object output, List<Map<String, Object>> trace, String errorMsg) {
    }

    /** 节点执行产物（内部） */
    private record NodeOutcome(String nodeId, String type, String name, String status, long ms, int attempts,
                               boolean retried, Map<String, Object> outputs, String branch,
                               Map<String, Object> traceInput, String error) {
    }

    /**
     * 执行一次工作流。
     *
     * @param events 可空；运行事件（run_started / node_started / node_finished / run_finished）
     */
    public ExecResult execute(String graphJson, Map<String, Object> inputVars,
                              String runId, Long tenantId, Long userId,
                              Consumer<Map<String, Object>> events) {
        long t0 = System.currentTimeMillis();
        List<Map<String, Object>> trace = Collections.synchronizedList(new ArrayList<>());

        JsonNode root;
        try {
            root = objectMapper.readTree(graphJson == null || graphJson.isBlank() ? "{}" : graphJson);
        } catch (Exception e) {
            return failed(trace, "graph 不是合法 JSON: " + e.getMessage(), events, runId, t0);
        }
        WorkflowGraphValidator.Result vr = validator.validate(root);
        if (!vr.ok()) {
            return failed(trace, "工作流校验未通过: " + vr.errorText(), events, runId, t0);
        }

        WorkflowVariables vars = new WorkflowVariables(objectMapper);
        vars.putInputs(inputVars);

        emit(events, "run_started", payload("runId", runId, "nodeCount", root.path("nodes").size()));

        return runGraph(root, trace, vars, runId, tenantId, userId, events, t0,
            new NodeBudget(MAX_NODES_EXECUTED));
    }

    /**
     * 运行级节点预算：顶层运行与所有子图（迭代/循环）共用同一实例，
     * 避免「迭代里套循环」把 JVM 打爆。
     */
    private static final class NodeBudget {

        private final int limit;
        private final java.util.concurrent.atomic.AtomicInteger used =
            new java.util.concurrent.atomic.AtomicInteger();

        NodeBudget(int limit) {
            this.limit = limit;
        }

        boolean tryAcquire(int n) {
            return used.addAndGet(n) <= limit;
        }

        int limit() {
            return limit;
        }
    }

    /**
     * 图级调度：拓扑波次 DAG（就绪集 → 并行执行 → 激活出边 → 标记跳过）。
     *
     * <p>顶层 {@link #execute} 与后续容器节点（迭代/循环）的子图执行共用这一实现，
     * 因此这里不解析 JSON、不做校验、不发 run_started——都由调用方负责。</p>
     *
     * @param vars 变量表：顶层是新建的，子图是 fork 出来的隔离作用域
     * @param t0   运行起始时间（子图沿用父运行起点，便于统计总耗时）
     * @param budget 运行级节点预算（父子运行共用同一计数器）
     */
    private ExecResult runGraph(JsonNode root, List<Map<String, Object>> trace, WorkflowVariables vars,
                                String runId, Long tenantId, Long userId,
                                Consumer<Map<String, Object>> events, long t0, NodeBudget budget) {
        Map<String, JsonNode> nodes = new LinkedHashMap<>();
        for (JsonNode n : root.path("nodes")) {
            nodes.put(n.path("id").asText(""), n);
        }
        List<WorkflowGraphValidator.Edge> edges = new ArrayList<>();
        Map<String, List<WorkflowGraphValidator.Edge>> outgoing = new LinkedHashMap<>();
        Map<String, List<WorkflowGraphValidator.Edge>> incoming = new LinkedHashMap<>();
        for (JsonNode e : root.path("edges")) {
            String from = WorkflowGraphValidator.edgeFrom(e);
            String to = WorkflowGraphValidator.edgeTo(e);
            String cond = e.path("condition").asText(e.path("branch").asText("always"));
            WorkflowGraphValidator.Edge edge = new WorkflowGraphValidator.Edge(
                from + "->" + to + "#" + cond, from, to, cond);
            edges.add(edge);
            outgoing.computeIfAbsent(from, k -> new ArrayList<>()).add(edge);
            incoming.computeIfAbsent(to, k -> new ArrayList<>()).add(edge);
        }
        String startId = nodes.entrySet().stream()
            .filter(e -> "start".equals(e.getValue().path("type").asText("")))
            .map(Map.Entry::getKey).findFirst().orElse(null);

        Set<String> executed = ConcurrentHashMap.newKeySet();
        Set<String> skipped = ConcurrentHashMap.newKeySet();
        Set<String> activeEdges = ConcurrentHashMap.newKeySet();
        AtomicReference<String> failure = new AtomicReference<>();
        AtomicReference<Object> finalOutput = new AtomicReference<>();
        boolean cancelled = false;

        try {
            for (int round = 0; round <= nodes.size() + 1; round++) {
                if (failure.get() != null) {
                    break;
                }
                if (runRegistry.isCancelled(runId)) {
                    cancelled = true;
                    break;
                }

                List<String> ready = readyNodes(nodes.keySet(), executed, skipped, incoming, activeEdges, startId);
                if (ready.isEmpty()) {
                    break;
                }
                if (!budget.tryAcquire(ready.size())) {
                    failure.set("超过最大执行节点数 " + budget.limit());
                    break;
                }

                List<Future<NodeOutcome>> futures = new ArrayList<>();
                for (String id : ready) {
                    JsonNode node = nodes.get(id);
                    futures.add(nodePool.submit(() ->
                        runNode(id, node, vars, runId, tenantId, userId, events, budget)));
                }
                for (int i = 0; i < futures.size(); i++) {
                    String id = ready.get(i);
                    JsonNode node = nodes.get(id);
                    NodeOutcome outcome;
                    try {
                        outcome = futures.get(i).get(nodeTimeoutMs(node) + 30000, TimeUnit.MILLISECONDS);
                    } catch (java.util.concurrent.TimeoutException te) {
                        futures.get(i).cancel(true);
                        outcome = new NodeOutcome(id, node.path("type").asText(""), node.path("name").asText(""),
                            "FAILED", 0, 1, false, Map.of(), null, Map.of(), "节点执行超时");
                    } catch (Exception e) {
                        Throwable cause = e.getCause() == null ? e : e.getCause();
                        outcome = new NodeOutcome(id, node.path("type").asText(""), node.path("name").asText(""),
                            "FAILED", 0, 1, false, Map.of(), null, Map.of(),
                            cause.getMessage() == null ? cause.getClass().getSimpleName() : cause.getMessage());
                    }

                    executed.add(id);
                    Map<String, Object> entry = traceEntry(outcome, node);
                    trace.add(entry);

                    if ("FAILED".equals(outcome.status())) {
                        boolean continueOnError = "continue".equalsIgnoreCase(
                            node.path("config").path("onError").asText("fail"));
                        if (!continueOnError) {
                            failure.compareAndSet(null, "节点 " + id + " 执行失败: " + outcome.error());
                        } else {
                            // 继续执行：按无条件出边放行
                            for (WorkflowGraphValidator.Edge e : outgoing.getOrDefault(id, List.of())) {
                                String cond = e.condition() == null ? "always" : e.condition();
                                if (cond.isBlank() || "always".equalsIgnoreCase(cond)) {
                                    activeEdges.add(e.key());
                                }
                            }
                            log.warn("workflow node failed but continue: runId={} node={} err={}",
                                runId, id, outcome.error());
                        }
                        emit(events, "node_finished", entry);
                        continue;
                    }

                    vars.putNode(id, outcome.outputs());
                    if ("end".equals(outcome.type()) && outcome.outputs().get("__final") != null) {
                        finalOutput.compareAndSet(null, outcome.outputs().get("__final"));
                    }
                    for (WorkflowGraphValidator.Edge e : outgoing.getOrDefault(id, List.of())) {
                        if (edgeActive(e, outcome.branch())) {
                            activeEdges.add(e.key());
                        }
                    }
                    emit(events, "node_finished", entry);
                }
                if (failure.get() != null || runRegistry.isCancelled(runId)) {
                    cancelled = cancelled || runRegistry.isCancelled(runId);
                    break;
                }
                // 本波次结束后：所有入边已决且无激活边的节点立即标记 SKIPPED，
                // 否则下游 join（聚合/结束）永远等不到就绪（分支未命中路径）。
                markSkipped(nodes.keySet(), executed, skipped, incoming, activeEdges, startId);
            }
        } catch (Exception e) {
            failure.compareAndSet(null, "工作流执行异常: " + e.getMessage());
            log.warn("workflow execute error runId={}: {}", runId, e.getMessage());
        }

        for (String id : nodes.keySet()) {
            if (!executed.contains(id)) {
                skipped.add(id);
                JsonNode node = nodes.get(id);
                Map<String, Object> entry = new LinkedHashMap<>();
                entry.put("nodeId", id);
                entry.put("type", node.path("type").asText(""));
                entry.put("name", node.path("name").asText(""));
                entry.put("status", "SKIPPED");
                entry.put("ms", 0);
                entry.put("attempts", 0);
                trace.add(entry);
            }
        }

        String status = cancelled ? "CANCELLED" : (failure.get() != null ? "FAILED" : "SUCCEEDED");
        Object output = finalOutput.get();
        if (output == null && "SUCCEEDED".equals(status)) {
            Object last = vars.resolve("lastLlm");
            output = last == null ? "" : last;
        }
        String error = failure.get();
        long duration = System.currentTimeMillis() - t0;

        Map<String, Object> finished = new LinkedHashMap<>();
        finished.put("runId", runId);
        finished.put("status", status);
        finished.put("output", output);
        finished.put("durationMs", duration);
        finished.put("trace", trace);
        if (error != null) {
            finished.put("error", error);
        }
        emit(events, "run_finished", finished);

        return new ExecResult(status, output, trace, error);
    }

    /**
     * 单节点试运行（画布调试用）：以运行输入 + 上游节点 mock 输出为上下文，只执行目标节点。
     * 不遍历整图、不落审计，用于「运行此节点」验证配置与变量引用。
     *
     * @param upstreamOutputs 上游 nodeId → 输出表（通常来自上一次运行 trace，或用户手工填写）
     */
    public ExecResult executeNode(String graphJson, String nodeId, Map<String, Object> inputVars,
                                  Map<String, Map<String, Object>> upstreamOutputs,
                                  String runId, Long tenantId, Long userId) {
        long t0 = System.currentTimeMillis();
        List<Map<String, Object>> trace = Collections.synchronizedList(new ArrayList<>());
        JsonNode root;
        try {
            root = objectMapper.readTree(graphJson == null || graphJson.isBlank() ? "{}" : graphJson);
        } catch (Exception e) {
            return failed(trace, "graph 不是合法 JSON: " + e.getMessage(), null, runId, t0);
        }
        JsonNode node = null;
        for (JsonNode n : root.path("nodes")) {
            if (nodeId.equals(n.path("id").asText(""))) {
                node = n;
                break;
            }
        }
        if (node == null) {
            return failed(trace, "节点不存在: " + nodeId, null, runId, t0);
        }

        WorkflowVariables vars = new WorkflowVariables(objectMapper);
        vars.putInputs(inputVars);
        if (upstreamOutputs != null) {
            upstreamOutputs.forEach((id, outs) -> {
                if (id != null && !id.isBlank() && outs != null) {
                    vars.putNode(id, outs);
                }
            });
        }

        NodeOutcome outcome;
        try {
            outcome = runNode(nodeId, node, vars, runId, tenantId, userId, null,
                new NodeBudget(MAX_NODES_EXECUTED));
        } catch (Exception e) {
            outcome = new NodeOutcome(nodeId, node.path("type").asText(""), node.path("name").asText(""),
                "FAILED", 0, 1, false, Map.of(), null, Map.of(),
                e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
        }
        Map<String, Object> entry = traceEntry(outcome, node);
        trace.add(entry);

        Object output = "OK".equals(outcome.status()) ? outcome.outputs() : null;
        return new ExecResult(outcome.status(), output, trace, outcome.error());
    }

    // ---------- 调度 ----------

    /** 入边全部已决且无一条激活的节点：确定不会执行，提前标记跳过 */
    private void markSkipped(Set<String> all, Set<String> executed, Set<String> skipped,
                             Map<String, List<WorkflowGraphValidator.Edge>> incoming,
                             Set<String> activeEdges, String startId) {
        for (String id : all) {
            if (executed.contains(id) || skipped.contains(id) || id.equals(startId)) {
                continue;
            }
            List<WorkflowGraphValidator.Edge> ins = incoming.getOrDefault(id, List.of());
            if (ins.isEmpty()) {
                // 无入边的孤立节点（非 start）
                skipped.add(id);
                continue;
            }
            boolean allDecided = true;
            boolean anyActive = false;
            for (WorkflowGraphValidator.Edge e : ins) {
                if (!executed.contains(e.from()) && !skipped.contains(e.from())) {
                    allDecided = false;
                    break;
                }
                if (activeEdges.contains(e.key())) {
                    anyActive = true;
                }
            }
            if (allDecided && !anyActive) {
                skipped.add(id);
            }
        }
    }

    private List<String> readyNodes(Set<String> all, Set<String> executed, Set<String> skipped,
                                    Map<String, List<WorkflowGraphValidator.Edge>> incoming,
                                    Set<String> activeEdges, String startId) {
        List<String> ready = new ArrayList<>();
        for (String id : all) {
            if (executed.contains(id) || skipped.contains(id)) {
                continue;
            }
            if (id.equals(startId)) {
                ready.add(id);
                continue;
            }
            List<WorkflowGraphValidator.Edge> ins = incoming.getOrDefault(id, List.of());
            if (ins.isEmpty()) {
                // 无入边的孤立节点（非 start）：不执行，最终标记 SKIPPED
                continue;
            }
            boolean allDecided = true;
            boolean anyActive = false;
            for (WorkflowGraphValidator.Edge e : ins) {
                if (!executed.contains(e.from()) && !skipped.contains(e.from())) {
                    allDecided = false;
                    break;
                }
                if (activeEdges.contains(e.key())) {
                    anyActive = true;
                }
            }
            if (allDecided && anyActive) {
                ready.add(id);
            }
        }
        return ready;
    }

    private static boolean edgeActive(WorkflowGraphValidator.Edge e, String branch) {
        String cond = e.condition() == null ? "always" : e.condition();
        if (branch == null) {
            return cond.isBlank() || "always".equalsIgnoreCase(cond);
        }
        return cond.equals(branch);
    }

    // ---------- 单节点执行（重试 + 超时） ----------

    private NodeOutcome runNode(String nodeId, JsonNode node, WorkflowVariables vars,
                                String runId, Long tenantId, Long userId,
                                Consumer<Map<String, Object>> events, NodeBudget budget) {
        String type = node.path("type").asText("");
        String name = node.path("name").asText("");
        WorkflowNodeExecutor executor = registry.get(type);
        if (executor == null) {
            return new NodeOutcome(nodeId, type, name, "FAILED", 0, 1, false,
                Map.of(), null, Map.of(), "不支持的节点类型: " + type);
        }
        JsonNode config = node.path("config");
        long timeoutMs = nodeTimeoutMs(node);
        int maxRetries = 0;
        long retryIntervalMs = 500;
        JsonNode retry = config.path("retry");
        if (retry.isObject() && retry.path("enabled").asBoolean(false)) {
            maxRetries = Math.max(0, Math.min(5, retry.path("maxRetries").asInt(2)));
            retryIntervalMs = Math.max(0, Math.min(30000, retry.path("intervalMs").asLong(500)));
        }

        emit(events, "node_started", payload("nodeId", nodeId, "type", type, "name", name));

        WorkflowNodeExecutor.NodeContext ctx = new WorkflowNodeExecutor.NodeContext(
            nodeId, name, config, vars, runId, tenantId, userId);

        Exception lastError = null;
        int attempts = 0;
        Object lastOutputs = null;
        WorkflowNodeExecutor.NodeResult result = null;

        for (int attempt = 0; attempt <= maxRetries; attempt++) {
            attempts = attempt + 1;
            if (runRegistry.isCancelled(runId)) {
                return new NodeOutcome(nodeId, type, name, "FAILED", 0, attempts, attempt > 0,
                    Map.of(), null, Map.of(), "已取消");
            }
            long t0 = System.currentTimeMillis();
            Thread thread = Thread.currentThread();
            ScheduledFuture<?> wd = watchdog.schedule(thread::interrupt, timeoutMs, TimeUnit.MILLISECONDS);
            try {
                result = (executor instanceof ContainerNodeExecutor container)
                    ? container.execute(ctx, (subGraph, scope, childRunId, index) ->
                        invokeSubGraph(subGraph, scope, childRunId, tenantId, userId, budget))
                    : executor.execute(ctx);
                lastError = null;
                return new NodeOutcome(nodeId, type, name, "OK",
                    System.currentTimeMillis() - t0, attempts, attempt > 0,
                    result.outputs(), result.branch(), result.traceInput(), null);
            } catch (Exception e) {
                lastError = e;
                log.warn("workflow node fail runId={} node={} type={} attempt={}: {}",
                    runId, nodeId, type, attempts, e.getMessage());
            } finally {
                wd.cancel(false);
                Thread.interrupted();
            }
            if (attempt < maxRetries && retryIntervalMs > 0) {
                try {
                    Thread.sleep(retryIntervalMs);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }
        String msg = lastError == null ? "未知错误" : (lastError.getMessage() == null
            ? lastError.getClass().getSimpleName() : lastError.getMessage());
        return new NodeOutcome(nodeId, type, name, "FAILED", 0, attempts, attempts > 1,
            Map.of(), null, Map.of(), msg);
    }

    /**
     * 容器节点的子图执行入口：校验 → 以 fork 作用域跑一遍 {@link #runGraph} → 汇总结果。
     *
     * <p>子图事件不转发到父 SSE（否则会和父节点的 node_started / node_finished 混淆），
     * 取消仍按 {@code childRunId} 前缀传播到根运行。</p>
     */
    private SubGraphInvoker.SubGraphOutcome invokeSubGraph(JsonNode subGraph, WorkflowVariables scope,
                                                           String childRunId, Long tenantId,
                                                           Long userId, NodeBudget budget) {
        long t0 = System.currentTimeMillis();
        WorkflowGraphValidator.Result vr = validator.validate(subGraph, scope.globalKeys());
        if (!vr.ok()) {
            return SubGraphInvoker.SubGraphOutcome.failed("子流程校验未通过: " + vr.errorText());
        }
        List<Map<String, Object>> childTrace = Collections.synchronizedList(new ArrayList<>());
        ExecResult result = runGraph(subGraph, childTrace, scope, childRunId, tenantId, userId, null, t0, budget);

        int split = childRunId.lastIndexOf(':');
        String parentRunId = split < 0 ? childRunId : childRunId.substring(0, split);
        String path = split < 0 ? childRunId : childRunId.substring(split + 1);
        for (Map<String, Object> entry : childTrace) {
            entry.put("parentRunId", parentRunId);
            entry.put("path", path);
        }
        return new SubGraphInvoker.SubGraphOutcome(result.status(), result.output(), childTrace.size(),
            childTrace, result.errorMsg(), System.currentTimeMillis() - t0);
    }

    private long nodeTimeoutMs(JsonNode node) {
        long cap = CONTAINER_TYPES.contains(node.path("type").asText("")) ? 600000L : 300000L;
        JsonNode t = node.path("config").path("timeoutMs");
        if (t.isNumber()) {
            return Math.max(1000, Math.min(cap, t.asLong()));
        }
        return Math.min(cap, defaultTimeoutMs);
    }

    private Map<String, Object> traceEntry(NodeOutcome outcome, JsonNode node) {
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("nodeId", outcome.nodeId());
        entry.put("type", outcome.type());
        entry.put("name", outcome.name());
        entry.put("status", outcome.status());
        entry.put("ms", outcome.ms());
        entry.put("attempts", outcome.attempts());
        entry.put("retried", outcome.retried());
        entry.put("input", cap(outcome.traceInput()));
        entry.put("output", cap(outcome.outputs()));
        if (outcome.branch() != null) {
            entry.put("branch", outcome.branch());
        }
        if (outcome.error() != null) {
            entry.put("error", outcome.error());
        }
        if (node.has("position") || node.has("x")) {
            entry.put("position", node.path("position"));
        }
        return entry;
    }

    private Object cap(Object value) {
        if (value == null) {
            return null;
        }
        try {
            String json = objectMapper.writeValueAsString(value);
            if (json.length() <= TRACE_VALUE_LIMIT) {
                return value;
            }
            return json.substring(0, TRACE_VALUE_LIMIT) + "…[truncated]";
        } catch (Exception e) {
            String s = String.valueOf(value);
            return s.length() <= TRACE_VALUE_LIMIT ? s : s.substring(0, TRACE_VALUE_LIMIT) + "…[truncated]";
        }
    }

    private ExecResult failed(List<Map<String, Object>> trace, String error,
                              Consumer<Map<String, Object>> events, String runId, long t0) {
        Map<String, Object> finished = new LinkedHashMap<>();
        finished.put("runId", runId);
        finished.put("status", "FAILED");
        finished.put("durationMs", System.currentTimeMillis() - t0);
        finished.put("error", error);
        finished.put("trace", trace);
        emit(events, "run_finished", finished);
        return new ExecResult("FAILED", null, trace, error);
    }

    private void emit(Consumer<Map<String, Object>> events, String type, Map<String, Object> data) {
        if (events == null) {
            return;
        }
        synchronized (eventLock) {
            try {
                events.accept(payload("type", type, "data", data));
            } catch (Exception e) {
                log.debug("workflow event sink error: {}", e.getMessage());
            }
        }
    }

    private static Map<String, Object> payload(Object... kv) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) {
            map.put(String.valueOf(kv[i]), kv[i + 1]);
        }
        return map;
    }
}
