package org.mag.agent.workflow;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.mag.agent.entity.MagLlmWorkflow;
import org.mag.agent.entity.MagLlmWorkflowRun;
import org.mag.agent.mapper.MagLlmWorkflowMapper;
import org.mag.agent.mapper.MagLlmWorkflowRunMapper;
import org.mag.common.core.exception.ServiceException;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * LLM 工作流 CRUD + 执行编排（生产级）。租户/操作人一律服务端注入。
 * 运行前校验图；运行落审计（输入 / 输出 / 全量 trace / 图快照 / 耗时 / 错误），支持取消与 SSE 事件。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MagLlmWorkflowService {

    private final MagLlmWorkflowMapper workflowMapper;
    private final MagLlmWorkflowRunMapper runMapper;
    private final MagLlmWorkflowExecutor executor;
    private final WorkflowGraphValidator graphValidator;
    private final WorkflowRunRegistry runRegistry;
    private final ObjectMapper objectMapper;

    public List<Map<String, Object>> list(Long tenantId) {
        List<MagLlmWorkflow> rows = workflowMapper.selectList(
            new LambdaQueryWrapper<MagLlmWorkflow>()
                .eq(tenantId != null, MagLlmWorkflow::getTenantId, tenantId)
                .orderByDesc(MagLlmWorkflow::getUpdatedAt));
        List<Map<String, Object>> list = new ArrayList<>();
        for (MagLlmWorkflow wf : rows) {
            Map<String, Object> vo = new LinkedHashMap<>();
            vo.put("workflowKey", wf.getWorkflowKey());
            vo.put("name", wf.getName());
            vo.put("description", wf.getDescription());
            vo.put("graph", parseJson(wf.getGraph()));
            vo.put("status", wf.getStatus());
            vo.put("published", Boolean.TRUE.equals(wf.getPublished()));
            vo.put("tenantId", wf.getTenantId());
            vo.put("createdBy", wf.getCreatedBy());
            vo.put("createdAt", wf.getCreatedAt());
            vo.put("updatedAt", wf.getUpdatedAt());
            list.add(vo);
        }
        return list;
    }

    public Map<String, Object> get(String workflowKey, Long tenantId) {
        MagLlmWorkflow wf = require(workflowKey, tenantId);
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("workflowKey", wf.getWorkflowKey());
        vo.put("name", wf.getName());
        vo.put("description", wf.getDescription());
        vo.put("graph", parseJson(wf.getGraph()));
        vo.put("status", wf.getStatus());
        vo.put("published", Boolean.TRUE.equals(wf.getPublished()));
        vo.put("tenantId", wf.getTenantId());
        vo.put("createdBy", wf.getCreatedBy());
        vo.put("createdAt", wf.getCreatedAt());
        vo.put("updatedAt", wf.getUpdatedAt());
        return vo;
    }

    public Map<String, Object> create(String workflowKey, String name, String description,
                                      Object graph, Long tenantId, String operator) {
        if (workflowKey == null || workflowKey.isBlank()) {
            throw new ServiceException("workflowKey 不能为空");
        }
        if (name == null || name.isBlank()) {
            throw new ServiceException("name 不能为空");
        }
        String key = workflowKey.trim();
        if (key.length() > 64) {
            throw new ServiceException("workflowKey 过长");
        }
        MagLlmWorkflow existing = workflowMapper.selectOne(new LambdaQueryWrapper<MagLlmWorkflow>()
            .eq(MagLlmWorkflow::getWorkflowKey, key).last("LIMIT 1"));
        if (existing != null) {
            throw new ServiceException("workflowKey 已存在: " + key);
        }
        MagLlmWorkflow wf = new MagLlmWorkflow();
        wf.setWorkflowKey(key);
        wf.setName(name.trim());
        wf.setDescription(description);
        wf.setGraph(normalizeGraph(graph));
        wf.setStatus("ACTIVE");
        wf.setPublished(false);
        wf.setTenantId(tenantId);
        wf.setCreatedBy(operator);
        wf.setCreatedAt(LocalDateTime.now());
        wf.setUpdatedAt(LocalDateTime.now());
        workflowMapper.insert(wf);
        return get(key, tenantId);
    }

    public Map<String, Object> update(String workflowKey, String name, String description,
                                      Object graph, Long tenantId) {
        MagLlmWorkflow wf = require(workflowKey, tenantId);
        if (name != null && !name.isBlank()) {
            wf.setName(name.trim());
        }
        if (description != null) {
            wf.setDescription(description);
        }
        if (graph != null) {
            wf.setGraph(normalizeGraph(graph));
        }
        wf.setUpdatedAt(LocalDateTime.now());
        workflowMapper.updateById(wf);
        return get(workflowKey, tenantId);
    }

    public Map<String, Object> disable(String workflowKey, Long tenantId) {
        MagLlmWorkflow wf = require(workflowKey, tenantId);
        wf.setStatus("DISABLED");
        wf.setUpdatedAt(LocalDateTime.now());
        workflowMapper.updateById(wf);
        return get(workflowKey, tenantId);
    }

    /** 发布 / 取消发布为 MCP 工具（Stage C：发布前强制图校验门禁） */
    public Map<String, Object> publish(String workflowKey, boolean published, Long tenantId) {
        MagLlmWorkflow wf = require(workflowKey, tenantId);
        if (published && "DISABLED".equalsIgnoreCase(wf.getStatus())) {
            throw new ServiceException("工作流已禁用，无法发布: " + workflowKey);
        }
        if (published) {
            Map<String, Object> vr = validate(workflowKey, null, tenantId);
            Object ok = vr.get("ok");
            if (!Boolean.TRUE.equals(ok)) {
                throw new ServiceException("发布门禁未过：工作流图校验失败，请先修复错误节点");
            }
        }
        wf.setPublished(published);
        wf.setUpdatedAt(LocalDateTime.now());
        workflowMapper.updateById(wf);
        return get(workflowKey, tenantId);
    }

    /** 已发布工作流目录（MCP 工具发现用）：含由 start 节点变量推导的 inputSchema */
    public List<Map<String, Object>> publishedCatalog() {
        List<MagLlmWorkflow> rows = workflowMapper.selectList(new LambdaQueryWrapper<MagLlmWorkflow>()
            .eq(MagLlmWorkflow::getPublished, Boolean.TRUE)
            .eq(MagLlmWorkflow::getStatus, "ACTIVE")
            .orderByAsc(MagLlmWorkflow::getWorkflowKey));
        List<Map<String, Object>> list = new ArrayList<>();
        for (MagLlmWorkflow wf : rows) {
            Map<String, Object> vo = new LinkedHashMap<>();
            vo.put("workflowKey", wf.getWorkflowKey());
            vo.put("name", wf.getName());
            vo.put("description", wf.getDescription());
            vo.put("inputSchema", inputSchema(wf.getGraph()));
            vo.put("updatedAt", wf.getUpdatedAt());
            list.add(vo);
        }
        return list;
    }

    /** 执行已发布工作流（MCP 工具调用入口）：租户取工作流归属，操作人为系统 */
    public Map<String, Object> runPublished(String workflowKey, Map<String, Object> inputs) {
        if (workflowKey == null || workflowKey.isBlank()) {
            throw new ServiceException("workflowKey 不能为空");
        }
        MagLlmWorkflow wf = workflowMapper.selectOne(new LambdaQueryWrapper<MagLlmWorkflow>()
            .eq(MagLlmWorkflow::getWorkflowKey, workflowKey.trim())
            .last("LIMIT 1"));
        if (wf == null || !Boolean.TRUE.equals(wf.getPublished())) {
            throw new ServiceException("工作流未发布: " + workflowKey);
        }
        if (!"ACTIVE".equalsIgnoreCase(wf.getStatus())) {
            throw new ServiceException("工作流未启用: " + workflowKey);
        }
        return run(wf.getWorkflowKey(), inputs, wf.getTenantId(), null);
    }

    /** 由 start 节点 config.variables 生成 JSON Schema */
    private Map<String, Object> inputSchema(String graph) {
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        Map<String, Object> properties = new LinkedHashMap<>();
        List<String> required = new ArrayList<>();
        try {
            JsonNode root = graph == null || graph.isBlank() ? null : objectMapper.readTree(graph);
            JsonNode nodes = root == null ? null : root.path("nodes");
            if (nodes != null && nodes.isArray()) {
                for (JsonNode node : nodes) {
                    if (!"start".equals(node.path("type").asText())) {
                        continue;
                    }
                    JsonNode vars = node.path("config").path("variables");
                    if (!vars.isArray()) {
                        continue;
                    }
                    for (JsonNode v : vars) {
                        String name = v.path("name").asText("").trim();
                        if (name.isBlank()) {
                            continue;
                        }
                        Map<String, Object> prop = new LinkedHashMap<>();
                        prop.put("type", schemaType(v.path("type").asText("string")));
                        if (v.hasNonNull("default")) {
                            prop.put("default", toJava(v.get("default")));
                        }
                        properties.put(name, prop);
                        if (v.path("required").asBoolean(false)) {
                            required.add(name);
                        }
                    }
                    break;
                }
            }
        } catch (Exception e) {
            log.warn("build workflow input schema fail: {}", e.getMessage());
        }
        schema.put("properties", properties);
        schema.put("required", required);
        return schema;
    }

    private static String schemaType(String type) {
        String t = type == null ? "" : type.trim().toLowerCase();
        return switch (t) {
            case "integer", "number", "boolean", "array", "object" -> t;
            default -> "string";
        };
    }

    private static Object toJava(JsonNode n) {
        if (n == null || n.isNull()) {
            return null;
        }
        if (n.isTextual()) {
            return n.asText();
        }
        if (n.isNumber()) {
            return n.numberValue();
        }
        if (n.isBoolean()) {
            return n.asBoolean();
        }
        return n;
    }

    /** 图校验：graph 为空时校验已保存版本 */
    public Map<String, Object> validate(String workflowKey, Object graph, Long tenantId) {
        Object target = graph;
        if (target == null) {
            target = require(workflowKey, tenantId).getGraph();
        }
        JsonNode root;
        try {
            String json = target instanceof String s ? s : objectMapper.writeValueAsString(target);
            root = objectMapper.readTree(json);
        } catch (Exception e) {
            throw new ServiceException("graph 不是合法 JSON: " + e.getMessage());
        }
        WorkflowGraphValidator.Result r = graphValidator.validate(root);
        List<Map<String, Object>> errors = new ArrayList<>();
        List<Map<String, Object>> warnings = new ArrayList<>();
        for (WorkflowGraphValidator.Issue i : r.errors()) {
            errors.add(issue(i));
        }
        for (WorkflowGraphValidator.Issue i : r.warnings()) {
            warnings.add(issue(i));
        }
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("ok", r.ok());
        vo.put("errors", errors);
        vo.put("warnings", warnings);
        vo.put("types", WorkflowGraphValidator.SUPPORTED_TYPES);
        return vo;
    }

    /** 同步执行一次（无事件推送）；供内部/脚本调用 */
    public Map<String, Object> run(String workflowKey, Map<String, Object> variables,
                                   Long tenantId, Long userId) {
        return run(workflowKey, variables, tenantId, userId, null);
    }

    /**
     * 执行一次工作流。events 非空时实时推送节点事件（SSE）。
     * 执行开始前写入 RUNNING 记录，结束后回填状态 / 输出 / trace / 图快照。
     */
    public Map<String, Object> run(String workflowKey, Map<String, Object> variables,
                                   Long tenantId, Long userId,
                                   Consumer<Map<String, Object>> events) {
        MagLlmWorkflow wf = require(workflowKey, tenantId);
        if ("DISABLED".equalsIgnoreCase(wf.getStatus())) {
            throw new ServiceException("工作流已禁用: " + workflowKey);
        }
        String runId = "wf_" + UUID.randomUUID().toString().replace("-", "");
        long t0 = System.currentTimeMillis();

        MagLlmWorkflowRun run = new MagLlmWorkflowRun();
        run.setRunId(runId);
        run.setWorkflowKey(wf.getWorkflowKey());
        run.setTenantId(tenantId);
        run.setUserId(userId);
        run.setStatus("RUNNING");
        run.setInputJson(toJson(variables == null ? new LinkedHashMap<>() : variables));
        run.setGraphJson(wf.getGraph());
        run.setCreatedAt(LocalDateTime.now());
        runMapper.insert(run);

        runRegistry.begin(runId);
        MagLlmWorkflowExecutor.ExecResult result;
        try {
            result = executor.execute(wf.getGraph(), variables, runId, tenantId, userId, events);
        } finally {
            runRegistry.end(runId);
        }

        int duration = (int) (System.currentTimeMillis() - t0);
        run.setStatus(result.status());
        run.setOutputJson(result.output() == null ? null : toJson(result.output()));
        run.setNodeTrace(toJson(result.trace()));
        run.setErrorMsg(trim(result.errorMsg(), 1000));
        run.setDurationMs(duration);
        run.setFinishedAt(LocalDateTime.now());
        runMapper.updateById(run);

        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("runId", runId);
        vo.put("workflowKey", wf.getWorkflowKey());
        vo.put("status", result.status());
        vo.put("output", result.output());
        vo.put("trace", result.trace());
        vo.put("durationMs", duration);
        if (result.errorMsg() != null) {
            vo.put("error", result.errorMsg());
        }
        return vo;
    }

    /**
     * 单节点试运行（画布「运行此节点」）：只执行目标节点，上游以传入的 mock 输出补齐变量上下文。
     * 不写审计记录，失败直接抛业务异常由前端展示。
     */
    public Map<String, Object> runNode(String workflowKey, String nodeId, Map<String, Object> variables,
                                       Map<String, Map<String, Object>> upstream, Long tenantId, Long userId) {
        MagLlmWorkflow wf = require(workflowKey, tenantId);
        if (nodeId == null || nodeId.isBlank()) {
            throw new ServiceException("nodeId 不能为空");
        }
        String runId = "wfnode_" + UUID.randomUUID().toString().replace("-", "");
        runRegistry.begin(runId);
        MagLlmWorkflowExecutor.ExecResult result;
        try {
            result = executor.executeNode(wf.getGraph(), nodeId, variables, upstream, runId, tenantId, userId);
        } finally {
            runRegistry.end(runId);
        }
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("nodeId", nodeId);
        vo.put("status", result.status());
        vo.put("output", result.output());
        vo.put("trace", result.trace());
        vo.put("ms", result.trace().isEmpty() ? 0 : result.trace().get(0).get("ms"));
        if (result.errorMsg() != null) {
            vo.put("error", result.errorMsg());
        }
        return vo;
    }

    /** 取消运行中的工作流（引擎在轮次 / 节点 / 重试前检查） */
    public Map<String, Object> cancel(String runId, Long tenantId) {
        if (runId == null || runId.isBlank()) {
            throw new ServiceException("runId 不能为空");
        }
        MagLlmWorkflowRun r = runMapper.selectOne(new LambdaQueryWrapper<MagLlmWorkflowRun>()
            .eq(MagLlmWorkflowRun::getRunId, runId)
            .eq(tenantId != null, MagLlmWorkflowRun::getTenantId, tenantId)
            .last("LIMIT 1"));
        if (r == null) {
            throw new ServiceException("run 不存在: " + runId);
        }
        if (!"RUNNING".equalsIgnoreCase(r.getStatus())) {
            throw new ServiceException("当前状态不可取消: " + r.getStatus());
        }
        runRegistry.cancel(runId);
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("runId", runId);
        vo.put("status", "CANCELLING");
        return vo;
    }

    public List<Map<String, Object>> recentRuns(int limit, Long tenantId) {
        int lim = Math.min(Math.max(limit, 1), 50);
        List<MagLlmWorkflowRun> rows = runMapper.selectList(new LambdaQueryWrapper<MagLlmWorkflowRun>()
            .eq(tenantId != null, MagLlmWorkflowRun::getTenantId, tenantId)
            .orderByDesc(MagLlmWorkflowRun::getCreatedAt)
            .last("LIMIT " + lim));
        List<Map<String, Object>> list = new ArrayList<>();
        for (MagLlmWorkflowRun r : rows) {
            Map<String, Object> vo = new LinkedHashMap<>();
            vo.put("runId", r.getRunId());
            vo.put("workflowKey", r.getWorkflowKey());
            vo.put("status", r.getStatus());
            vo.put("errorMsg", r.getErrorMsg());
            vo.put("durationMs", r.getDurationMs());
            vo.put("createdAt", r.getCreatedAt());
            vo.put("finishedAt", r.getFinishedAt());
            list.add(vo);
        }
        return list;
    }

    /** 单次执行明细（node_trace / 输入 / 输出 / 图快照解析后返回） */
    public Map<String, Object> getRun(String runId, Long tenantId) {
        MagLlmWorkflowRun r = runMapper.selectOne(new LambdaQueryWrapper<MagLlmWorkflowRun>()
            .eq(MagLlmWorkflowRun::getRunId, runId)
            .eq(tenantId != null, MagLlmWorkflowRun::getTenantId, tenantId)
            .last("LIMIT 1"));
        if (r == null) {
            throw new ServiceException("run 不存在");
        }
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("runId", r.getRunId());
        vo.put("workflowKey", r.getWorkflowKey());
        vo.put("status", r.getStatus());
        vo.put("input", parseJson(r.getInputJson()));
        vo.put("output", parseJson(r.getOutputJson()));
        vo.put("trace", parseJson(r.getNodeTrace()));
        vo.put("graph", parseJson(r.getGraphJson()));
        vo.put("errorMsg", r.getErrorMsg());
        vo.put("durationMs", r.getDurationMs());
        vo.put("createdAt", r.getCreatedAt());
        vo.put("finishedAt", r.getFinishedAt());
        return vo;
    }

    // ---------- 内部 ----------

    private MagLlmWorkflow require(String workflowKey, Long tenantId) {
        if (workflowKey == null || workflowKey.isBlank()) {
            throw new ServiceException("workflowKey 不能为空");
        }
        MagLlmWorkflow wf = workflowMapper.selectOne(new LambdaQueryWrapper<MagLlmWorkflow>()
            .eq(MagLlmWorkflow::getWorkflowKey, workflowKey.trim())
            .eq(tenantId != null, MagLlmWorkflow::getTenantId, tenantId)
            .last("LIMIT 1"));
        if (wf == null) {
            throw new ServiceException("工作流不存在: " + workflowKey);
        }
        return wf;
    }

    private static Map<String, Object> issue(WorkflowGraphValidator.Issue i) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("level", i.level());
        m.put("nodeId", i.nodeId());
        m.put("message", i.message());
        return m;
    }

    /** graph 允许传对象或字符串，统一序列化为 JSON 字符串并校验合法性 */
    private String normalizeGraph(Object graph) {
        if (graph == null) {
            throw new ServiceException("graph 不能为空");
        }
        String json = graph instanceof String s ? s.trim() : toJson(graph);
        if (json == null || json.isBlank()) {
            throw new ServiceException("graph 不能为空");
        }
        try {
            objectMapper.readTree(json);
        } catch (Exception e) {
            throw new ServiceException("graph 不是合法 JSON: " + e.getMessage());
        }
        return json;
    }

    private Object parseJson(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(json, Object.class);
        } catch (Exception e) {
            return json;
        }
    }

    private String toJson(Object o) {
        try {
            return objectMapper.writeValueAsString(o);
        } catch (Exception e) {
            throw new ServiceException("序列化失败: " + e.getMessage());
        }
    }

    private static String trim(String s, int max) {
        if (s == null) {
            return null;
        }
        return s.length() <= max ? s : s.substring(0, max);
    }
}
