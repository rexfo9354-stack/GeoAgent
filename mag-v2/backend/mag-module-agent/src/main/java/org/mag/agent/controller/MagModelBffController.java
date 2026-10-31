package org.mag.agent.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.mag.common.core.R;
import org.mag.common.core.exception.ServiceException;
import org.mag.security.MagOperatorContext;
import org.mag.security.utils.LoginHelper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;

/**
 * 模型网关 BFF（阶段4）：Sa-Token 鉴权 + 租户/操作人服务端签发，转发 mag-model-gateway。
 * X-Mag-Model-Key 仅存服务端；前端经 /mag/model/** 间接调用，不直连 :8091。
 * 覆盖：Prompt 模板 / 应用发布 / Provider 管理 / 用量查询。
 * 阶段5：应用调试支持 SSE 流式（/apps/{appKey}/debug/stream）。
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/mag/model")
public class MagModelBffController {

    private final RestTemplate restTemplate = createRestTemplate();
    private final ObjectMapper objectMapper = new ObjectMapper();
    /** SSE 推送线程池：有界队列，避免请求线程被模型生成长期占用 */
    private final Executor executor = createSseExecutor();

    @Value("${mag.model.base-url:}")
    private String baseUrl;

    @Value("${mag.model.key:}")
    private String key;

    /** 阶段5：mag-agent-service（MCP 外部工具目录只读代理） */
    @Value("${mag.agent.mcp.base-url:}")
    private String agentBaseUrl;

    // ---------- Prompt 模板 ----------

    @GetMapping("/prompts")
    public R<Object> promptList() {
        Long tenantId = LoginHelper.getTenantId();
        return R.ok(forward("GET", "/model/v1/prompts?tenantId=" + tenantId, null));
    }

    @PostMapping("/prompts")
    public R<Object> promptCreate(@RequestBody Map<String, Object> body) {
        Map<String, Object> req = withIdentity(body);
        return R.ok(forward("POST", "/model/v1/prompts", req));
    }

    @PutMapping("/prompts/{code}")
    public R<Object> promptUpdate(@PathVariable String code, @RequestBody Map<String, Object> body) {
        return R.ok(forward("PUT", "/model/v1/prompts/" + code, withIdentity(body)));
    }

    @PutMapping("/prompts/{code}/disable")
    public R<Object> promptDisable(@PathVariable String code) {
        return R.ok(forward("PUT", "/model/v1/prompts/" + code + "/disable", null));
    }

    /** 版本历史 */
    @GetMapping("/prompts/{code}/versions")
    public R<Object> promptVersions(@PathVariable String code) {
        return R.ok(forward("GET", "/model/v1/prompts/" + code + "/versions", null));
    }

    /** 指定版本正文 */
    @GetMapping("/prompts/{code}/versions/{version}")
    public R<Object> promptVersion(@PathVariable String code, @PathVariable int version) {
        return R.ok(forward("GET", "/model/v1/prompts/" + code + "/versions/" + version, null));
    }

    /** 回滚到指定版本（生成新版本） */
    @PostMapping("/prompts/{code}/versions/{version}/restore")
    public R<Object> promptRestore(@PathVariable String code, @PathVariable int version,
                                   @RequestBody(required = false) Map<String, Object> body) {
        return R.ok(forward("POST", "/model/v1/prompts/" + code + "/versions/" + version + "/restore",
            withIdentity(body)));
    }

    /**
     * Prompt 在线试跑：取当前模板正文 → 用 variables 渲染 {{var}} → 作为 system message 调模型。
     * 仅用于验证提示词效果，不落任何业务数据。
     */
    @PostMapping("/prompts/{code}/run")
    public R<Map<String, Object>> promptRun(@PathVariable String code, @RequestBody Map<String, Object> body) {
        String question = body == null ? null : String.valueOf(body.getOrDefault("question", ""));
        if (question == null || question.isBlank()) {
            throw new ServiceException("question 不能为空");
        }
        long t0 = System.currentTimeMillis();

        Object p = forward("GET", "/model/v1/prompts/" + code, null);
        if (!(p instanceof Map<?, ?> pm) || pm.get("content") == null) {
            throw new ServiceException("模板不存在或已禁用: " + code);
        }
        String content = String.valueOf(pm.get("content"));
        Object version = pm.get("version");

        Map<String, Object> vars = new LinkedHashMap<>();
        if (body.get("variables") instanceof Map<?, ?> vm) {
            vm.forEach((k, v) -> vars.put(String.valueOf(k), v));
        }
        String rendered = content;
        for (Map.Entry<String, Object> e : vars.entrySet()) {
            String v = e.getValue() == null ? "" : String.valueOf(e.getValue());
            rendered = rendered.replace("{{" + e.getKey() + "}}", v)
                .replace("{{ " + e.getKey() + " }}", v);
        }

        List<Map<String, Object>> messages = new ArrayList<>();
        messages.add(Map.of("role", "system", "content", rendered));
        messages.add(Map.of("role", "user", "content", question));

        Map<String, Object> req = new LinkedHashMap<>();
        req.put("messages", messages);
        if (body.get("temperature") instanceof Number n) {
            req.put("temperature", n.doubleValue());
        }
        Object chat = forward("POST", "/model/v1/chat", req);

        String answer = "";
        if (chat instanceof Map<?, ?> cm
            && cm.get("choices") instanceof List<?> list && !list.isEmpty()
            && list.get(0) instanceof Map<?, ?> first
            && first.get("message") instanceof Map<?, ?> msg) {
            answer = msg.get("content") == null ? "" : String.valueOf(msg.get("content"));
        }

        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("code", code);
        vo.put("version", version instanceof Number n2 ? n2.intValue() : 0);
        vo.put("rendered", rendered);
        vo.put("answer", answer);
        vo.put("tookMs", System.currentTimeMillis() - t0);
        return R.ok(vo);
    }

    // ---------- 应用发布 ----------

    @GetMapping("/apps")
    public R<Object> appList() {
        Long tenantId = LoginHelper.getTenantId();
        return R.ok(forward("GET", "/model/v1/apps?tenantId=" + tenantId, null));
    }

    @PostMapping("/apps")
    public R<Object> appCreate(@RequestBody Map<String, Object> body) {
        return R.ok(forward("POST", "/model/v1/apps", withIdentity(body)));
    }

    @PutMapping("/apps/{appKey}")
    public R<Object> appUpdate(@PathVariable String appKey, @RequestBody Map<String, Object> body) {
        return R.ok(forward("PUT", "/model/v1/apps/" + appKey, withIdentity(body)));
    }

    @PutMapping("/apps/{appKey}/disable")
    public R<Object> appDisable(@PathVariable String appKey) {
        return R.ok(forward("PUT", "/model/v1/apps/" + appKey + "/disable", null));
    }

    @PostMapping("/apps/{appKey}/rotate-key")
    public R<Object> appRotateKey(@PathVariable String appKey) {
        return R.ok(forward("POST", "/model/v1/apps/" + appKey + "/rotate-key", null));
    }

    /** Stage B：应用启用/调试预检 */
    @GetMapping("/apps/{appKey}/precheck")
    public R<Object> appPrecheck(@PathVariable String appKey) {
        return R.ok(forward("GET", "/model/v1/apps/" + appKey + "/precheck", null));
    }

    /** Stage C：冻结 Prompt 版本 */
    @PostMapping("/apps/{appKey}/freeze-prompt")
    public R<Object> appFreezePrompt(@PathVariable String appKey, @RequestBody(required = false) Map<String, Object> body) {
        return R.ok(forward("POST", "/model/v1/apps/" + appKey + "/freeze-prompt", body == null ? Map.of() : body));
    }

    /**
     * 应用调试：按 appKey 装配 Prompt → 调模型网关，验证提示词与模型连通。
     * 工具不在此处执行（运行时由 Agent 链路负责），页面会明确提示。
     */
    @PostMapping("/apps/{appKey}/debug")
    public R<Map<String, Object>> appDebug(@PathVariable String appKey, @RequestBody Map<String, Object> body) {
        Map<String, Object> vo = new LinkedHashMap<>();
        List<Map<String, Object>> messages = buildDebugMessages(appKey, body, vo);
        long t0 = (long) vo.remove("_t0");

        Map<String, Object> req = new LinkedHashMap<>();
        req.put("messages", messages);
        if (body != null && body.get("temperature") instanceof Number n) {
            req.put("temperature", n.doubleValue());
        }
        Object chat = forward("POST", "/model/v1/chat", req);

        String answer = "";
        if (chat instanceof Map<?, ?> cm) {
            Object choices = cm.get("choices");
            if (choices instanceof List<?> list && !list.isEmpty()
                && list.get(0) instanceof Map<?, ?> first
                && first.get("message") instanceof Map<?, ?> msg) {
                answer = msg.get("content") == null ? "" : String.valueOf(msg.get("content"));
            }
        }

        vo.put("appKey", appKey);
        vo.put("answer", answer);
        vo.put("tookMs", System.currentTimeMillis() - t0);
        return R.ok(vo);
    }

    /**
     * 应用调试（流式）：装配好的 Prompt + 历史 + 提问 → 模型网关 SSE，逐块以 {@code delta} 事件下发。
     * 事件：delta{text} / done{tookMs} / error{message}。
     */
    @PostMapping("/apps/{appKey}/debug/stream")
    public SseEmitter appDebugStream(@PathVariable String appKey, @RequestBody Map<String, Object> body) {
        Map<String, Object> meta = new LinkedHashMap<>();
        List<Map<String, Object>> messages = buildDebugMessages(appKey, body, meta);
        long t0 = (long) meta.remove("_t0");
        Double temperature = body != null && body.get("temperature") instanceof Number n ? n.doubleValue() : null;

        SseEmitter emitter = new SseEmitter(300000L);
        executor.execute(() -> {
            try {
                emitter.send(SseEmitter.event().name("meta").data(meta));
                Map<String, Object> req = new LinkedHashMap<>();
                req.put("messages", messages);
                if (temperature != null) {
                    req.put("temperature", temperature);
                }
                streamModelChat(req, emitter);
                emitter.send(SseEmitter.event().name("done")
                    .data(Map.of("tookMs", System.currentTimeMillis() - t0)));
                emitter.complete();
            } catch (Exception e) {
                log.warn("app debug stream fail {}: {}", appKey, e.getMessage());
                sendQuietly(emitter, SseEmitter.event().name("error")
                    .data(Map.of("message", e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage())));
                emitter.complete();
            }
        });
        return emitter;
    }

    /** 组装调试用消息数组（system Prompt + history + 当前提问），并把元信息写进 meta */
    private List<Map<String, Object>> buildDebugMessages(String appKey, Map<String, Object> body,
                                                         Map<String, Object> meta) {
        String question = body == null ? null : String.valueOf(body.getOrDefault("question", ""));
        if (question == null || question.isBlank()) {
            throw new ServiceException("question 不能为空");
        }
        meta.put("_t0", System.currentTimeMillis());

        Object appObj = forward("GET", "/model/v1/apps/" + appKey, null);
        if (!(appObj instanceof Map<?, ?> app)) {
            throw new ServiceException("应用不存在: " + appKey);
        }
        String promptCode = app.get("promptCode") == null ? "default" : String.valueOf(app.get("promptCode"));
        String tools = app.get("tools") == null ? "[]" : String.valueOf(app.get("tools"));
        boolean knowledge = Boolean.TRUE.equals(app.get("knowledge"));

        String systemPrompt = "";
        int promptVersion = 0;
        if (!"default".equalsIgnoreCase(promptCode)) {
            Object p = forward("GET", "/model/v1/prompts/" + promptCode, null);
            if (p instanceof Map<?, ?> pm) {
                systemPrompt = pm.get("content") == null ? "" : String.valueOf(pm.get("content"));
                Object v = pm.get("version");
                promptVersion = v instanceof Number ? ((Number) v).intValue() : 0;
            }
        }
        if (systemPrompt.isBlank()) {
            systemPrompt = "你是 MAG 地磁探测平台的智能助手。回答需准确、简洁；业务数据以平台工具返回为准，不要臆造。";
        }

        List<Map<String, Object>> messages = new ArrayList<>();
        messages.add(Map.of("role", "system", "content", systemPrompt));
        if (body != null && body.get("history") instanceof List<?> history) {
            for (Object h : history) {
                if (h instanceof Map<?, ?> m && m.get("role") != null && m.get("content") != null) {
                    messages.add(Map.of("role", String.valueOf(m.get("role")),
                        "content", String.valueOf(m.get("content"))));
                }
            }
        }
        messages.add(Map.of("role", "user", "content", question));

        meta.put("appKey", appKey);
        meta.put("promptCode", promptCode);
        meta.put("promptVersion", promptVersion);
        meta.put("systemPrompt", systemPrompt);
        meta.put("tools", parseTools(tools));
        meta.put("knowledge", knowledge);
        return messages;
    }

    /** 调模型网关 SSE，把 choices[].delta.content 以 delta 事件转发 */
    private void streamModelChat(Map<String, Object> req, SseEmitter emitter) {
        String url = baseUrl.replaceAll("/$", "") + "/model/v1/chat/stream";
        restTemplate.execute(url, HttpMethod.POST, request -> {
            request.getHeaders().setContentType(MediaType.APPLICATION_JSON);
            request.getHeaders().setAccept(List.of(MediaType.TEXT_EVENT_STREAM));
            request.getHeaders().set("X-Mag-Model-Key", key);
            new com.fasterxml.jackson.databind.ObjectMapper().writeValue(request.getBody(), req);
        }, response -> {
            try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(response.getBody(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (!line.startsWith("data:")) {
                        continue;
                    }
                    String payload = line.substring(line.indexOf(':') + 1).trim();
                    if (payload.isEmpty() || "[DONE]".equals(payload)) {
                        continue;
                    }
                    String delta = extractDelta(payload);
                    if (delta != null && !delta.isEmpty()) {
                        emitter.send(SseEmitter.event().name("delta").data(Map.of("text", delta)));
                    }
                }
            }
            return null;
        });
    }

    private String extractDelta(String json) {
        try {
            JsonNode node = objectMapper.readTree(json);
            JsonNode choices = node.path("choices");
            if (!choices.isArray() || choices.isEmpty()) {
                return null;
            }
            JsonNode content = choices.get(0).path("delta").path("content");
            return content.isMissingNode() || content.isNull() ? null : content.asText();
        } catch (Exception e) {
            return null;
        }
    }

    private void sendQuietly(SseEmitter emitter, SseEmitter.SseEventBuilder event) {
        try {
            emitter.send(event);
        } catch (Exception ignored) {
            // 客户端已断开
        }
    }

    private static List<String> parseTools(String tools) {
        try {
            Object arr = new com.fasterxml.jackson.databind.ObjectMapper().readValue(
                tools == null || tools.isBlank() ? "[]" : tools, Object.class);
            if (arr instanceof List<?> list) {
                return list.stream().map(String::valueOf).toList();
            }
        } catch (Exception ignored) {
            // 非法 JSON 视为无工具
        }
        return List.of();
    }

    // ---------- Provider 管理 ----------

    @GetMapping("/providers")
    public R<Object> providerList() {
        return R.ok(forward("GET", "/model/v1/providers", null));
    }

    @PostMapping("/providers")
    public R<Object> providerCreate(@RequestBody Map<String, Object> body) {
        return R.ok(forward("POST", "/model/v1/providers", withIdentity(body)));
    }

    @PutMapping("/providers/{name}")
    public R<Object> providerUpdate(@PathVariable String name, @RequestBody Map<String, Object> body) {
        return R.ok(forward("PUT", "/model/v1/providers/" + name, withIdentity(body)));
    }

    @PutMapping("/providers/{name}/toggle")
    public R<Object> providerToggle(@PathVariable String name, @RequestBody Map<String, Object> body) {
        return R.ok(forward("PUT", "/model/v1/providers/" + name + "/toggle", body));
    }

    /** 连通性测试 */
    @PostMapping("/providers/{name}/test")
    public R<Object> providerTest(@PathVariable String name) {
        return R.ok(forward("POST", "/model/v1/providers/" + name + "/test", null));
    }

    /** 可用模型列表 */
    @GetMapping("/providers/{name}/models")
    public R<Object> providerModels(@PathVariable String name) {
        return R.ok(forward("GET", "/model/v1/providers/" + name + "/models", null));
    }

    // ---------- 模型供应商市场（本地 catalog → 一键安装到 model_provider） ----------

    @GetMapping("/marketplace")
    public R<Object> marketplaceList() {
        return R.ok(forward("GET", "/model/v1/marketplace", null));
    }

    @GetMapping("/marketplace/{id}")
    public R<Object> marketplaceGet(@PathVariable String id) {
        return R.ok(forward("GET", "/model/v1/marketplace/" + id, null));
    }

    @PostMapping("/marketplace/{id}/install")
    public R<Object> marketplaceInstall(@PathVariable String id, @RequestBody(required = false) Map<String, Object> body) {
        return R.ok(forward("POST", "/model/v1/marketplace/" + id + "/install", withIdentity(body == null ? Map.of() : body)));
    }

    // ---------- 用量 ----------

    @GetMapping("/usage")
    public R<Object> usage() {
        return R.ok(forward("GET", "/model/v1/usage", null));
    }

    /** 用量趋势 */
    @GetMapping("/usage/timeseries")
    public R<Object> usageTimeseries(@RequestParam(defaultValue = "hour") String bucket,
                                     @RequestParam(defaultValue = "24") int hours) {
        return R.ok(forward("GET", "/model/v1/usage/timeseries?bucket=" + bucket + "&hours=" + hours, null));
    }

    /** 用量分布 */
    @GetMapping("/usage/breakdown")
    public R<Object> usageBreakdown(@RequestParam(defaultValue = "model") String dim,
                                    @RequestParam(defaultValue = "168") int hours) {
        return R.ok(forward("GET", "/model/v1/usage/breakdown?dim=" + dim + "&hours=" + hours, null));
    }

    // ---------- Agent 工具市场（本地 tools catalog → Redis 绑定） ----------

    @GetMapping("/marketplace/tools")
    public R<Object> toolMarketplaceList() {
        return R.ok(forwardAgent("/agent/v1/marketplace/tools"));
    }

    @GetMapping("/marketplace/tools/{id}")
    public R<Object> toolMarketplaceGet(@PathVariable String id) {
        return R.ok(forwardAgent("/agent/v1/marketplace/tools/" + id));
    }

    @PostMapping("/marketplace/tools/{id}/install")
    public R<Object> toolMarketplaceInstall(@PathVariable String id, @RequestBody(required = false) Map<String, Object> body) {
        return R.ok(forwardAgentPost("/agent/v1/marketplace/tools/" + id + "/install",
            withIdentity(body == null ? Map.of() : body)));
    }

    /** 代理 IGRF 点查（专题页 / 调试） */
    @PostMapping("/tools/geomag/point")
    public R<Object> geomagPoint(@RequestBody Map<String, Object> body) {
        return R.ok(forwardAgentPost("/agent/v1/tools/geomag/point", body == null ? Map.of() : body));
    }

    /** 代理 IGRF 网格导出（专题页 Cesium） */
    @PostMapping("/tools/geomag/grid")
    public R<Object> geomagGrid(@RequestBody Map<String, Object> body) {
        return R.ok(forwardAgentPost("/agent/v1/tools/geomag/grid", body == null ? Map.of() : body));
    }

    // ---------- MCP 外部工具目录（阶段5：与 mag-mcp-server 形成双向闭环） ----------

    /** 外部 MCP Server 连接诊断（只读代理 mag-agent-service；未启用时返回 note） */
    @GetMapping("/mcp/servers")
    public R<Object> mcpServers() {
        return R.ok(forwardAgent("/agent/v1/mcp/servers"));
    }

    /** 外部 MCP 工具清单（server/name/description/inputSchema/ok） */
    @GetMapping("/mcp/tools")
    public R<Object> mcpTools() {
        return R.ok(forwardAgent("/agent/v1/mcp/tools"));
    }

    /** 测试调用：转发一次 MCP 工具调用（管理页 / 工作流调试共用） */
    @PostMapping("/mcp/call")
    public R<Object> mcpCall(@RequestBody Map<String, Object> body) {
        return R.ok(forwardAgentPost("/agent/v1/mcp/call", body));
    }

    // ---------- 内部 ----------

    /** 服务端注入租户与操作人，前端传入一律覆盖（防越权） */
    private Map<String, Object> withIdentity(Map<String, Object> body) {
        Map<String, Object> req = body != null ? new LinkedHashMap<>(body) : new LinkedHashMap<>();
        req.put("tenantId", LoginHelper.getTenantId());
        String operator = MagOperatorContext.current();
        req.put("createdBy", operator != null ? operator : String.valueOf(LoginHelper.getUserId()));
        return req;
    }

    private Object forward(String method, String path, Object body) {
        if (baseUrl == null || baseUrl.isBlank() || key == null || key.isBlank()) {
            throw new ServiceException("模型网关未配置（mag.model.base-url / key）");
        }
        String url = baseUrl.replaceAll("/$", "") + path;
        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.APPLICATION_JSON);
        h.set("X-Mag-Model-Key", key);
        HttpEntity<Object> entity = new HttpEntity<>(body, h);

        try {
            ResponseEntity<Object> resp = restTemplate.exchange(
                url, HttpMethod.valueOf(method), entity, Object.class);
            Object respBody = resp.getBody();
            if (!(respBody instanceof Map<?, ?> map)) {
                throw new ServiceException("模型网关返回空响应");
            }
            Object code = map.get("code");
            Object data = map.get("data");
            Object msg = map.get("msg");
            if (code instanceof Number && ((Number) code).intValue() == 200) {
                return data;
            }
            throw new ServiceException(msg != null ? msg.toString() : "模型网关调用失败");
        } catch (RestClientResponseException e) {
            log.warn("model bff forward fail {} {}: {} {}", method, url, e.getStatusCode(),
                trim(e.getResponseBodyAsString(), 300));
            throw new ServiceException("模型网关调用失败: " + e.getStatusCode().value());
        } catch (ServiceException se) {
            throw se;
        } catch (Exception e) {
            log.warn("model bff forward error {} {}: {}", method, url, e.getMessage());
            throw new ServiceException("模型网关调用失败: " + e.getMessage());
        }
    }

    /**
     * 只读代理 mag-agent-service（解 R 信封）。未配置 base-url 时返回 note，
     * 让页面能正常展示「MCP 未启用」而不是报错。
     */
    private Object forwardAgent(String path) {
        if (agentBaseUrl == null || agentBaseUrl.isBlank()) {
            log.debug("agent mcp proxy skipped: mag.agent.mcp.base-url 未配置");
            return List.of(Map.of("note", "MCP 代理未配置（mag.agent.mcp.base-url）"));
        }
        String url = agentBaseUrl.replaceAll("/$", "") + path;
        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.APPLICATION_JSON);
        try {
            ResponseEntity<Object> resp = restTemplate.exchange(url, HttpMethod.GET,
                new HttpEntity<>(null, h), Object.class);
            Object respBody = resp.getBody();
            if (!(respBody instanceof Map<?, ?> map)) {
                return List.of();
            }
            Object code = map.get("code");
            Object data = map.get("data");
            if (code instanceof Number && ((Number) code).intValue() == 200) {
                return data == null ? List.of() : data;
            }
            String msg = map.get("msg") == null ? "agent-service 调用失败" : map.get("msg").toString();
            return List.of(Map.of("note", msg));
        } catch (Exception e) {
            log.warn("agent mcp proxy fail {}: {}", url, e.getMessage());
            return List.of(Map.of("note", "MCP 目录不可达: " + e.getMessage()));
        }
    }

    /** 代理 POST 到 mag-agent-service（动作类调用，失败直接抛错给前端） */
    private Object forwardAgentPost(String path, Map<String, Object> body) {
        if (agentBaseUrl == null || agentBaseUrl.isBlank()) {
            throw new ServiceException("MCP 代理未配置（mag.agent.mcp.base-url）");
        }
        String url = agentBaseUrl.replaceAll("/$", "") + path;
        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.APPLICATION_JSON);
        try {
            ResponseEntity<Object> resp = restTemplate.exchange(url, HttpMethod.POST,
                new HttpEntity<>(body, h), Object.class);
            if (!(resp.getBody() instanceof Map<?, ?> map)) {
                throw new ServiceException("MCP 调用返回空响应");
            }
            Object code = map.get("code");
            Object data = map.get("data");
            if (code instanceof Number && ((Number) code).intValue() == 200) {
                return data;
            }
            Object msg = map.get("msg");
            throw new ServiceException(msg != null ? msg.toString() : "MCP 调用失败");
        } catch (RestClientResponseException e) {
            log.warn("agent mcp call fail {}: {} {}", url, e.getStatusCode(), trim(e.getResponseBodyAsString(), 300));
            throw new ServiceException("MCP 调用失败: " + e.getStatusCode().value());
        } catch (ServiceException se) {
            throw se;
        } catch (Exception e) {
            log.warn("agent mcp call error {}: {}", url, e.getMessage());
            throw new ServiceException("MCP 调用失败: " + e.getMessage());
        }
    }

    private static RestTemplate createRestTemplate() {
        SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
        f.setConnectTimeout(3000);
        // 应用调试会同步等待模型补全，放宽读超时
        f.setReadTimeout(120000);
        return new RestTemplate(f);
    }

    /** SSE 推送线程池：核心 7、峰值 64、有界队列；满则回退调用线程（不丢请求） */
    private static Executor createSseExecutor() {
        ThreadPoolTaskExecutor e = new ThreadPoolTaskExecutor();
        e.setCorePoolSize(7);
        e.setMaxPoolSize(64);
        e.setQueueCapacity(128);
        e.setThreadNamePrefix("mag-sse-");
        e.setRejectedExecutionHandler(new java.util.concurrent.ThreadPoolExecutor.CallerRunsPolicy());
        e.initialize();
        return e;
    }

    private static String trim(String s, int max) {
        if (s == null) {
            return "";
        }
        return s.length() <= max ? s : s.substring(0, max);
    }
}
