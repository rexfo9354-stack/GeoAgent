package org.mag.agent.workflow;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 工作流图校验（生产级运行前置条件）：
 * 结构（单 start、至少一个 end、无环、边不断裂）+ 节点配置必填 + 变量引用可达性。
 * 校验不通过直接拒绝运行，避免跑到一半才失败。
 */
@Component
public class WorkflowGraphValidator {

    public static final Set<String> SUPPORTED_TYPES = Set.of(
        "start", "end", "llm", "knowledge", "condition", "if-else",
        "template", "http", "aggregator", "question-classifier", "iteration", "loop", "tool",
        "agent-app", "duty-briefing", "supervisor");

    public record Issue(String level, String nodeId, String message) {
    }

    public record Result(boolean ok, List<Issue> errors, List<Issue> warnings) {
        public String errorText() {
            if (errors.isEmpty()) {
                return "";
            }
            List<String> list = new ArrayList<>();
            for (Issue i : errors) {
                list.add((i.nodeId() == null || i.nodeId().isBlank() ? "" : i.nodeId() + ": ") + i.message());
            }
            return String.join("；", list);
        }
    }

    private final ObjectMapper objectMapper;

    public WorkflowGraphValidator(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public Result validate(JsonNode root) {
        return validate(root, Set.of(), 0);
    }

    /**
     * 带额外全局变量的校验（子图用）：{@code item} / {@code index} / {@code iterationIndex}
     * 以及父级可见变量在子图内视为已声明，不再报「引用不存在的节点」。
     */
    public Result validate(JsonNode root, Set<String> extraGlobals) {
        return validate(root, extraGlobals, 0);
    }

    private Result validate(JsonNode root, Set<String> extraGlobals, int depth) {
        List<Issue> errors = new ArrayList<>();
        List<Issue> warnings = new ArrayList<>();
        if (root == null || root.isMissingNode() || !root.isObject()) {
            errors.add(new Issue("error", null, "graph 不是合法对象"));
            return new Result(false, errors, warnings);
        }
        JsonNode nodesNode = root.path("nodes");
        JsonNode edgesNode = root.path("edges");
        if (!nodesNode.isArray() || nodesNode.isEmpty()) {
            errors.add(new Issue("error", null, "graph 至少需要一个节点"));
            return new Result(false, errors, warnings);
        }

        Map<String, JsonNode> byId = new LinkedHashMap<>();
        int startCount = 0;
        int endCount = 0;
        for (JsonNode n : nodesNode) {
            String id = n.path("id").asText("").trim();
            if (id.isBlank()) {
                errors.add(new Issue("error", null, "存在缺少 id 的节点"));
                continue;
            }
            if (byId.containsKey(id)) {
                errors.add(new Issue("error", id, "节点 id 重复"));
                continue;
            }
            String type = n.path("type").asText("");
            if (!SUPPORTED_TYPES.contains(type)) {
                errors.add(new Issue("error", id, "不支持的节点类型: " + type));
            }
            if ("start".equals(type)) {
                startCount++;
            }
            if ("end".equals(type)) {
                endCount++;
            }
            byId.put(id, n);
            validateConfig(id, type, n.path("config"), errors, warnings, extraGlobals, depth);
        }
        if (startCount != 1) {
            errors.add(new Issue("error", null, "必须且只能有一个 start 节点（当前 " + startCount + "）"));
        }
        if (endCount == 0) {
            errors.add(new Issue("error", null, "至少需要一个 end 节点"));
        }

        List<Edge> edges = new ArrayList<>();
        Set<String> edgeKeys = new HashSet<>();
        Map<String, Integer> incomingCount = new HashMap<>();
        Map<String, List<Edge>> incoming = new HashMap<>();
        if (edgesNode.isArray()) {
            for (JsonNode e : edgesNode) {
                String from = edgeFrom(e);
                String to = edgeTo(e);
                String cond = e.path("condition").asText(e.path("branch").asText("always"));
                if (from.isBlank() || to.isBlank()) {
                    errors.add(new Issue("error", null, "存在缺少起点/终点的连线"));
                    continue;
                }
                if (!byId.containsKey(from)) {
                    errors.add(new Issue("error", from, "连线起点不存在"));
                }
                if (!byId.containsKey(to)) {
                    errors.add(new Issue("error", to, "连线终点不存在"));
                }
                if (from.equals(to)) {
                    errors.add(new Issue("error", from, "节点不能连向自身"));
                }
                String key = from + "->" + to + "#" + cond;
                if (!edgeKeys.add(key)) {
                    warnings.add(new Issue("warning", from, "存在重复连线: " + to + "(" + cond + ")"));
                }
                Edge edge = new Edge(key, from, to, cond);
                edges.add(edge);
                incomingCount.merge(to, 1, Integer::sum);
                incoming.computeIfAbsent(to, k -> new ArrayList<>()).add(edge);
            }
        }

        String startId = byId.entrySet().stream()
            .filter(e -> "start".equals(e.getValue().path("type").asText("")))
            .map(Map.Entry::getKey).findFirst().orElse(null);
        if (startId != null) {
            for (Edge e : edges) {
                if (startId.equals(e.to())) {
                    errors.add(new Issue("error", startId, "start 节点不允许有入边"));
                }
            }
            for (Map.Entry<String, JsonNode> en : byId.entrySet()) {
                if ("end".equals(en.getValue().path("type").asText("")) && !incoming.containsKey(en.getKey())) {
                    warnings.add(new Issue("warning", en.getKey(), "end 节点没有入边"));
                }
            }
            detectCycle(byId, edges, errors);
            Set<String> reachable = reachableFrom(startId, edges);
            for (String id : byId.keySet()) {
                if (!reachable.contains(id)) {
                    warnings.add(new Issue("warning", id, "从 start 不可达，运行时会被跳过"));
                }
            }
            for (Map.Entry<String, JsonNode> en : byId.entrySet()) {
                String type = en.getValue().path("type").asText("");
                boolean hasOut = edges.stream().anyMatch(e -> e.from().equals(en.getKey()));
                if (!"end".equals(type) && !hasOut) {
                    warnings.add(new Issue("warning", en.getKey(), "节点没有出边，流程可能提前结束"));
                }
            }
            validateVariableRefs(byId, edges, startId, errors, warnings, extraGlobals);
        }

        return new Result(errors.isEmpty(), errors, warnings);
    }

    /** 兼容旧图 from/to 与新图 source/target */
    public static String edgeFrom(JsonNode e) {
        String v = e.path("from").asText("");
        return v.isBlank() ? e.path("source").asText("") : v;
    }

    public static String edgeTo(JsonNode e) {
        String v = e.path("to").asText("");
        return v.isBlank() ? e.path("target").asText("") : v;
    }

    private void validateConfig(String id, String type, JsonNode config, List<Issue> errors,
                                List<Issue> warnings, Set<String> extraGlobals, int depth) {
        JsonNode c = config == null ? objectMapper.createObjectNode() : config;
        switch (type) {
            case "llm" -> {
                if (c.path("prompt").asText("").isBlank()) {
                    errors.add(new Issue("error", id, "llm 节点 prompt 不能为空"));
                }
            }
            case "knowledge" -> {
                if (c.path("query").asText("").isBlank()) {
                    errors.add(new Issue("error", id, "知识检索节点 query 不能为空"));
                }
            }
            case "template" -> {
                if (c.path("template").asText("").isBlank()) {
                    errors.add(new Issue("error", id, "模板转换节点 template 不能为空"));
                }
            }
            case "http" -> {
                if (c.path("url").asText("").isBlank()) {
                    errors.add(new Issue("error", id, "HTTP 节点 url 不能为空"));
                }
            }
            case "tool" -> {
                if (c.path("serverId").asText("").isBlank()) {
                    errors.add(new Issue("error", id, "工具调用节点 serverId 不能为空"));
                }
                if (c.path("toolName").asText("").isBlank()) {
                    errors.add(new Issue("error", id, "工具调用节点 toolName 不能为空"));
                }
            }
            case "agent-app" -> {
                if (c.path("appKey").asText("").isBlank()) {
                    errors.add(new Issue("error", id, "应用调用节点 appKey 不能为空"));
                }
                if (c.path("message").asText("").isBlank()) {
                    errors.add(new Issue("error", id, "应用调用节点 message 不能为空"));
                }
            }
            case "duty-briefing" -> {
                // question 可空，后端默认「值班简报」
            }
            case "supervisor" -> {
                // question 可空，后端默认「请简要说明当前平台状态」；子智能体由图定义（subGraph）
                JsonNode sub = c.path("subGraph");
                if (!sub.isObject() || !sub.path("nodes").isArray() || sub.path("nodes").isEmpty()) {
                    errors.add(new Issue("error", id, "多智能体编排节点缺少子智能体（subGraph）"));
                } else {
                    validateSupervisorSubGraph(id, c, errors, warnings, extraGlobals, depth);
                }
            }
            case "aggregator" -> {
                JsonNode v = c.path("variables");
                if (!v.isArray() || v.isEmpty()) {
                    errors.add(new Issue("error", id, "变量聚合节点至少需要一个变量"));
                }
            }
            case "if-else" -> {
                JsonNode cases = c.path("cases");
                if (!cases.isArray() || cases.isEmpty()) {
                    errors.add(new Issue("error", id, "条件分支节点至少需要一个条件组"));
                } else {
                    Set<String> caseIds = new HashSet<>();
                    for (JsonNode one : cases) {
                        String caseId = one.path("id").asText("");
                        if (caseId.isBlank()) {
                            errors.add(new Issue("error", id, "条件组缺少 id"));
                        } else if (!caseIds.add(caseId)) {
                            errors.add(new Issue("error", id, "条件组 id 重复: " + caseId));
                        }
                        JsonNode conds = one.path("conditions");
                        if (!conds.isArray() || conds.isEmpty()) {
                            errors.add(new Issue("error", id, "条件组 " + caseId + " 缺少条件"));
                        }
                    }
                }
            }
            case "question-classifier" -> {
                JsonNode classes = c.path("classes");
                if (!classes.isArray() || classes.isEmpty()) {
                    errors.add(new Issue("error", id, "问题分类节点至少需要一个类别"));
                }
                if (c.path("input").asText("").isBlank()) {
                    errors.add(new Issue("error", id, "问题分类节点 input 不能为空"));
                }
            }
            case "iteration" -> {
                if (c.path("inputVar").asText("").isBlank()) {
                    errors.add(new Issue("error", id, "迭代节点 inputVar 不能为空"));
                }
                validateSubGraph(id, c, errors, warnings, extraGlobals, depth, false);
            }
            case "loop" -> {
                if (c.path("condition").asText("").isBlank()) {
                    errors.add(new Issue("error", id, "循环节点 condition 不能为空"));
                }
                int max = c.path("maxIterations").asInt(10);
                if (max < 1 || max > 100) {
                    errors.add(new Issue("error", id, "循环节点 maxIterations 必须在 1..100（当前 " + max + "）"));
                }
                validateSubGraph(id, c, errors, warnings, extraGlobals, depth, true);
            }
            default -> {
                // start / end / condition 无强制配置
            }
        }
    }

    /**
     * 容器节点子图校验：与顶层同构（单 start、至少一个 end、无环、边不断裂、变量可达），
     * 但把容器的局部变量（item / index / iterationIndex）加入可用全局集。
     *
     * <p>嵌套深度只放一层：再深的子图只告警不递归，避免校验开销与提示噪音随嵌套爆炸。</p>
     */
    private void validateSubGraph(String id, JsonNode c, List<Issue> errors, List<Issue> warnings,
                                  Set<String> extraGlobals, int depth, boolean loop) {
        JsonNode sub = c.path("subGraph");
        if (!sub.isObject() || !sub.path("nodes").isArray() || sub.path("nodes").isEmpty()) {
            errors.add(new Issue("error", id, (loop ? "循环" : "迭代") + "节点缺少子流程"));
            return;
        }
        if (depth >= 1) {
            warnings.add(new Issue("warning", id, "子流程嵌套层级过深，已跳过深层校验"));
            return;
        }
        Set<String> childGlobals = new LinkedHashSet<>(extraGlobals);
        childGlobals.add(blankTo(c.path("itemVar").asText(""), "item"));
        childGlobals.add(blankTo(c.path("indexVar").asText(""), "index"));
        childGlobals.add("iterationIndex");

        Result r = validate(sub, childGlobals, depth + 1);
        for (Issue e : r.errors()) {
            errors.add(new Issue("error", id, "子流程" + subRef(e.nodeId()) + ": " + e.message()));
        }
        for (Issue w : r.warnings()) {
            warnings.add(new Issue("warning", id, "子流程" + subRef(w.nodeId()) + ": " + w.message()));
        }
    }

    private static String subRef(String nodeId) {
        return nodeId == null || nodeId.isBlank() ? "" : "/" + nodeId;
    }

    /**
     * supervisor 节点子图校验（子智能体编排图）。
     *
     * <p>与迭代/循环子图不同，这里的子图节点是「子智能体定义」而非要完整 DAG 执行的工作流：
     * 子智能体之间是并列可路由关系，连线仅用于可视化表达编排依赖。因此：
     * <ul>
     *   <li>不要求单 start / 至少一个 end；</li>
     *   <li>不要求无环（Supervisor 动态路由不受子图连线的拓扑约束）；</li>
     *   <li>仅要求每个子智能体节点 id 唯一、type 受支持、且有可识别名称。</li>
     * </ul>
     */
    private void validateSupervisorSubGraph(String id, JsonNode c, List<Issue> errors, List<Issue> warnings,
                                            Set<String> extraGlobals, int depth) {
        JsonNode sub = c.path("subGraph");
        JsonNode nodes = sub.path("nodes");
        java.util.Set<String> seen = new java.util.HashSet<>();
        int agentCount = 0;
        for (JsonNode n : nodes) {
            String nodeId = n.path("id").asText("").trim();
            if (nodeId.isBlank()) {
                errors.add(new Issue("error", id, "子智能体存在缺少 id 的节点"));
                continue;
            }
            if (!seen.add(nodeId)) {
                errors.add(new Issue("error", id, "子智能体 id 重复: " + nodeId));
            }
            String type = n.path("type").asText("");
            if ("start".equals(type) || "end".equals(type)) {
                continue; // 子图出入口
            }
            if (!SUPPORTED_TYPES.contains(type)) {
                errors.add(new Issue("error", id, "子智能体不支持的节点类型: " + type));
                continue;
            }
            agentCount++;
        }
        if (agentCount == 0) {
            errors.add(new Issue("error", id, "多智能体编排节点至少需要一个子智能体"));
        }
    }

    private static String blankTo(String value, String def) {
        return value == null || value.isBlank() ? def : value.trim();
    }

    private void detectCycle(Map<String, JsonNode> byId, List<Edge> edges, List<Issue> errors) {
        Map<String, List<String>> adj = new HashMap<>();
        for (Edge e : edges) {
            adj.computeIfAbsent(e.from(), k -> new ArrayList<>()).add(e.to());
        }
        Map<String, Integer> color = new HashMap<>();
        for (String id : byId.keySet()) {
            if (color.getOrDefault(id, 0) == 0 && dfsCycle(id, adj, color)) {
                errors.add(new Issue("error", id, "工作流存在环"));
                return;
            }
        }
    }

    private boolean dfsCycle(String node, Map<String, List<String>> adj, Map<String, Integer> color) {
        color.put(node, 1);
        for (String next : adj.getOrDefault(node, List.of())) {
            int c = color.getOrDefault(next, 0);
            if (c == 1) {
                return true;
            }
            if (c == 0 && dfsCycle(next, adj, color)) {
                return true;
            }
        }
        color.put(node, 2);
        return false;
    }

    private Set<String> reachableFrom(String startId, List<Edge> edges) {
        Map<String, List<String>> adj = new HashMap<>();
        for (Edge e : edges) {
            adj.computeIfAbsent(e.from(), k -> new ArrayList<>()).add(e.to());
        }
        Set<String> visited = new LinkedHashSet<>();
        java.util.Deque<String> stack = new java.util.ArrayDeque<>();
        stack.push(startId);
        while (!stack.isEmpty()) {
            String cur = stack.pop();
            if (!visited.add(cur)) {
                continue;
            }
            for (String next : adj.getOrDefault(cur, List.of())) {
                if (!visited.contains(next)) {
                    stack.push(next);
                }
            }
        }
        return visited;
    }

    /** 变量引用检查：nodeId.var 的 nodeId 必须是上游节点；裸变量必须来自 start schema 或任一声明的 outputVar */
    private void validateVariableRefs(Map<String, JsonNode> byId, List<Edge> edges, String startId,
                                      List<Issue> errors, List<Issue> warnings, Set<String> extraGlobals) {
        Map<String, Set<String>> ancestors = ancestors(byId, edges);
        Set<String> declared = new LinkedHashSet<>(extraGlobals);
        JsonNode startCfg = byId.get(startId).path("config").path("variables");
        if (startCfg.isArray()) {
            startCfg.forEach(v -> {
                String name = v.path("name").asText("");
                if (!name.isBlank()) {
                    declared.add(name);
                }
            });
        }
        for (JsonNode n : byId.values()) {
            String alias = n.path("config").path("outputVar").asText("");
            if (!alias.isBlank()) {
                declared.add(alias);
            }
        }
        Set<String> reported = new HashSet<>();
        for (Map.Entry<String, JsonNode> en : byId.entrySet()) {
            String id = en.getKey();
            Set<String> up = ancestors.getOrDefault(id, Set.of());
            collectConfigTokens(en.getValue().path("config"), tokens -> {
                for (String t : tokens) {
                    String path = t;
                    if (path.startsWith("#") && path.endsWith("#")) {
                        path = path.substring(1, path.length() - 1);
                    }
                    int dot = path.indexOf('.');
                    String key = id + ":" + path;
                    if (!reported.add(key)) {
                        continue;
                    }
                    if (dot > 0) {
                        String prefix = path.substring(0, dot);
                        if (extraGlobals.contains(prefix)) {
                            // 子图局部变量（item / index）或父级全局变量的属性访问
                            continue;
                        }
                        if (id.equals(prefix)) {
                            errors.add(new Issue("error", id, "不能引用自身输出: " + path));
                        } else if (!byId.containsKey(prefix)) {
                            errors.add(new Issue("error", id, "引用了不存在的节点: " + path));
                        } else if (!up.contains(prefix)) {
                            errors.add(new Issue("error", id, "只能引用上游节点输出: " + path));
                        }
                    } else if (!declared.contains(path)) {
                        warnings.add(new Issue("warning", id, "变量 " + path + " 未在 start 输入或节点 outputVar 中声明"));
                    }
                }
            });
        }
    }

    /**
     * 收集节点配置里的变量占位符，但跳过容器节点的 {@code subGraph}：
     * 子图有自己的作用域与局部变量，由 {@link #validateSubGraph} 递归校验，
     * 否则父级会误判子图内的 {@code t1.text} 为「引用了不存在的节点」。
     */
    private void collectConfigTokens(JsonNode config, java.util.function.Consumer<List<String>> consumer) {
        if (config != null && config.isObject()) {
            config.fields().forEachRemaining(f -> {
                if (!"subGraph".equals(f.getKey())) {
                    collectTokens(f.getValue(), consumer);
                }
            });
            return;
        }
        collectTokens(config, consumer);
    }

    private void collectTokens(JsonNode node, java.util.function.Consumer<List<String>> consumer) {
        if (node == null) {
            return;
        }
        if (node.isTextual()) {
            List<String> tokens = WorkflowVariables.tokens(node.asText(""));
            if (!tokens.isEmpty()) {
                consumer.accept(tokens);
            }
            return;
        }
        if (node.isObject()) {
            node.fields().forEachRemaining(e -> collectTokens(e.getValue(), consumer));
            return;
        }
        if (node.isArray()) {
            node.forEach(child -> collectTokens(child, consumer));
        }
    }

    /** 每个节点的上游集合（沿入边反向可达；start 也是合法上游，可用 start_id.var 引用） */
    private Map<String, Set<String>> ancestors(Map<String, JsonNode> byId, List<Edge> edges) {
        Map<String, List<String>> rev = new HashMap<>();
        for (Edge e : edges) {
            rev.computeIfAbsent(e.to(), k -> new ArrayList<>()).add(e.from());
        }
        Map<String, Set<String>> result = new HashMap<>();
        for (String id : byId.keySet()) {
            Set<String> visited = new LinkedHashSet<>();
            java.util.Deque<String> stack = new java.util.ArrayDeque<>(rev.getOrDefault(id, List.of()));
            while (!stack.isEmpty()) {
                String cur = stack.pop();
                if (visited.add(cur)) {
                    for (String prev : rev.getOrDefault(cur, List.of())) {
                        stack.push(prev);
                    }
                }
            }
            result.put(id, visited);
        }
        return result;
    }

    public record Edge(String key, String from, String to, String condition) {
    }
}
