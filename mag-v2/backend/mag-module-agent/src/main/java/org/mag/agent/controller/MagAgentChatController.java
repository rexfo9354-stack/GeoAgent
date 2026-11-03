package org.mag.agent.controller;

import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.mag.agent.dify.MagDifyKnowledgeClient;
import org.mag.agent.entity.MagAgentRun;
import org.mag.agent.service.MagAgentChatService;
import org.mag.agent.service.MagDutyAskService;
import org.mag.agent.service.MagGisAskService;
import org.mag.agent.plan.MagChatTurn;
import org.mag.common.core.R;
import org.mag.common.core.exception.ServiceException;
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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executor;

/**
 * 控制台提问入口（Sa-Token）。机器调用见 {@link MagAgentToolController} 下 chat。
 * 阶段5：/chat/stream 以 SSE 推送（meta → delta 逐段 → result 全量），前端气泡逐字打印。
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/mag/agent")
public class MagAgentChatController {

    private final MagAgentChatService chatService;
    private final MagDutyAskService dutyAskService;
    private final MagGisAskService gisAskService;

    /** 阶段7：mag-agent-service 基址（与 MCP 代理共用 mag.agent.mcp.base-url） */
    @Value("${mag.agent.mcp.base-url:}")
    private String agentBaseUrl;

    /** 阶段7：agent 工具面密钥（防御性携带；当前 /duty/briefing 在内网 + 预算护栏下运行） */
    @Value("${mag.agent.tool-key:}")
    private String toolKey;

    /** 值班简报为同步长调用（并行采集 + LLM 汇总），读超时放宽 */
    private final RestTemplate dutyRest = createDutyRest();

    /** SSE 推送线程池：有界队列 + 调用线程兜底，避免请求线程被长回答占用 */
    private final Executor sseExecutor = createSseExecutor();

    @PostMapping("/chat")
    public R<Map<String, Object>> chat(@RequestBody ChatBody body) {
        LoginHelper.getUserId();
        return R.ok(forwardLc4jChat(body, LoginHelper.getTenantId()));
    }

    /**
     * 提问（流式）：编排在 SSE 线程内执行，先把答案按段下发 delta，最后补一条 result 全量结果（侧栏审计用）。
     * 事件：meta{runId} / delta{text} / result{...} / error{message}
     */
    @PostMapping("/chat/stream")
    public SseEmitter chatStream(@RequestBody ChatBody body) {
        LoginHelper.getUserId();
        Long tenantId = LoginHelper.getTenantId();

        SseEmitter emitter = new SseEmitter(300000L);
        sseExecutor.execute(() -> {
            try {
                Map<String, Object> data = forwardLc4jChat(body, tenantId);
                emitter.send(SseEmitter.event().name("meta")
                    .data(Map.of("runId", String.valueOf(data.getOrDefault("runId", "")),
                        "planner", "lc4j")));
                String answer = String.valueOf(data.getOrDefault("answer", ""));
                // 逐段下发：6 字符一段 + 22ms 间隔（约 270 字/秒），前端气泡呈现可见的打字效果
                for (int i = 0; i < answer.length(); i += 6) {
                    String piece = answer.substring(i, Math.min(i + 6, answer.length()));
                    emitter.send(SseEmitter.event().name("delta").data(Map.of("text", piece)));
                    try {
                        Thread.sleep(22);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
                emitter.send(SseEmitter.event().name("result").data(data));
                emitter.complete();
            } catch (Exception e) {
                log.warn("agent chat stream fail: {}", e.getMessage());
                String msg = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                try {
                    emitter.send(SseEmitter.event().name("error").data(Map.of("message", msg)));
                } catch (Exception ignored) {
                    // 客户端已断开
                }
                emitter.complete();
            }
        });
        return emitter;
    }

    private static Executor createSseExecutor() {
        ThreadPoolTaskExecutor e = new ThreadPoolTaskExecutor();
        e.setCorePoolSize(4);
        e.setMaxPoolSize(32);
        e.setQueueCapacity(64);
        e.setThreadNamePrefix("mag-agent-sse-");
        e.setRejectedExecutionHandler(new java.util.concurrent.ThreadPoolExecutor.CallerRunsPolicy());
        e.initialize();
        return e;
    }

    /**
     * 全局值班浮层：问数走 MAG 只读工具，问答走 Dify，任务下发只引导到飞行任务页。
     */
    @PostMapping("/dashboard-chat")
    public R<MagDifyKnowledgeClient.ChatTurn> dashboardChat(@RequestBody DashboardChatBody body) {
        String q = body == null ? null : body.getQuestion();
        if (q == null || q.isBlank()) {
            return R.fail("问题不能为空");
        }
        if (q.length() > 1800) {
            return R.fail("问题过长");
        }
        return R.ok(dutyAskService.ask(
            q.trim(),
            body.getConversationId(),
            LoginHelper.getTenantId(),
            LoginHelper.getUserId()));
    }

    /**
     * gis-map「地磁智航」助手：知识检索 / 业务检索 / 场景命令（白名单）。
     */
    @PostMapping("/gis-ask")
    public R<Map<String, Object>> gisAsk(@RequestBody GisAskBody body) {
        String q = body == null ? null : body.getQuestion();
        if (q == null || q.isBlank()) {
            return R.fail("问题不能为空");
        }
        if (q.length() > 1800) {
            return R.fail("问题过长");
        }
        return R.ok(gisAskService.ask(
            q.trim(),
            body.getConversationId(),
            body.getForceMode(),
            body.getMapContext(),
            LoginHelper.getTenantId(),
            LoginHelper.getUserId()));
    }

    @GetMapping("/runs/recent")
    public R<List<MagAgentRun>> recent(@RequestParam(defaultValue = "20") int limit) {
        return R.ok(chatService.recent(limit));
    }

    @GetMapping("/runs/{runId}")
    public R<Map<String, Object>> run(@PathVariable String runId) {
        return R.ok(chatService.getRun(runId));
    }

    /**
     * 阶段7：多智能体值班简报（Sa-Token 控制台入口）。
     * 服务端签发 runId 透传 mag-agent-service /agent/v1/duty/briefing，
     * 复用其 agentic 管线（4 并行采集 + AI 汇总）与 mag_agent_run 留痕；
     * 前端不接触 agent 密钥与内部拓扑。
     */
    @PostMapping("/duty/briefing")
    public R<Map<String, Object>> dutyBriefing(@RequestBody(required = false) DutyBriefingBody body) {
        Long userId = LoginHelper.getUserId(); // 未登录在此抛出（Sa-Token 全局拦截兜底）
        String runId = "duty-u" + userId + "-" + UUID.randomUUID().toString().substring(0, 8);
        Map<String, Object> req = new LinkedHashMap<>();
        req.put("question", body == null ? null : body.getQuestion());
        req.put("limit", body == null ? null : body.getLimit());
        Map<String, Object> data = forwardDutyBriefing(runId, req);
        data.put("runId", runId); // 回填 runId，前端可凭它查 /mag/agent/runs/{runId} 留痕
        return R.ok(data);
    }

    /**
     * 阶段7：Supervisor 路由式多智能体（Sa-Token 控制台入口）。
     * 透传 mag-agent-service /agent/v1/multi/run，Supervisor 按问题动态路由到
     * 设备运维 / 知识检索 / 空间天气三个专业子智能体并汇总；
     * 前端不接触 agent 密钥与内部拓扑。
     */
    @PostMapping("/multi/run")
    public R<Map<String, Object>> multiRun(@RequestBody(required = false) MultiRunBody body) {
        LoginHelper.getUserId();
        String runId = "multi-u" + LoginHelper.getUserId() + "-" + UUID.randomUUID().toString().substring(0, 8);
        Map<String, Object> req = new LinkedHashMap<>();
        req.put("question", body == null ? null : body.getQuestion());
        if (body != null && body.getSubAgents() != null && !body.getSubAgents().isEmpty()) {
            List<Map<String, Object>> specs = body.getSubAgents().stream().map(s -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("name", s.getName());
                m.put("description", s.getDescription());
                m.put("systemMessage", s.getSystemMessage());
                m.put("toolCategory", s.getToolCategory());
                return m;
            }).toList();
            req.put("subAgents", specs);
        }
        Map<String, Object> data = forwardMultiRun(runId, req);
        data.put("runId", runId); // 回填 runId，前端可凭它查留痕
        return R.ok(data);
    }

    /**
     * 控制台智航对话走 mag-agent-service 的 LangChain4j AiServices。
     * conversationId 作为 X-Mag-Run-Id，Redis 会话记忆按它续写。
     */
    private Map<String, Object> forwardLc4jChat(ChatBody body, Long tenantId) {
        String q = body == null ? null : body.getQuestion();
        if (q == null || q.isBlank()) {
            throw new ServiceException("question 不能为空");
        }
        if (q.length() > 1800) {
            throw new ServiceException("question 过长");
        }
        if (agentBaseUrl == null || agentBaseUrl.isBlank()) {
            throw new ServiceException("LangChain4j 编排未配置（mag.agent.mcp.base-url）");
        }
        String memoryId = sanitizeMemoryId(body.getConversationId());
        Map<String, Object> req = new LinkedHashMap<>();
        req.put("question", q.trim());
        if (body.getAppKey() != null && !body.getAppKey().isBlank()) {
            req.put("appKey", body.getAppKey().trim());
        }
        String url = agentBaseUrl.replaceAll("/$", "") + "/agent/v1/chat";
        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.APPLICATION_JSON);
        h.set("X-Mag-Run-Id", memoryId);
        if (tenantId != null) {
            h.set("X-Mag-Tenant-Id", String.valueOf(tenantId));
        }
        if (toolKey != null && !toolKey.isBlank()) {
            h.set("X-Mag-Agent-Key", toolKey);
        }
        long t0 = System.currentTimeMillis();
        try {
            ResponseEntity<Object> resp = dutyRest.exchange(url, HttpMethod.POST,
                new HttpEntity<>(req, h), Object.class);
            if (!(resp.getBody() instanceof Map<?, ?> map)) {
                throw new ServiceException("agent-service 返回空响应");
            }
            Object code = map.get("code");
            Object data = map.get("data");
            if (!(code instanceof Number) || ((Number) code).intValue() != 200 || !(data instanceof Map<?, ?> raw)) {
                Object msg = map.get("msg");
                throw new ServiceException(msg != null ? msg.toString() : "LangChain4j 调用失败");
            }
            Map<String, Object> vo = new LinkedHashMap<>();
            Object runId = raw.get("runId");
            vo.put("runId", runId == null || String.valueOf(runId).isBlank() ? memoryId : String.valueOf(runId));
            vo.put("status", Boolean.TRUE.equals(raw.get("citationBlocked")) ? "CITATION_BLOCKED" : "SUCCEEDED");
            vo.put("planner", "lc4j");
            vo.put("mode", raw.get("mode") == null ? "local" : raw.get("mode"));
            vo.put("answer", raw.get("answer") == null ? "" : String.valueOf(raw.get("answer")));
            if (raw.get("appKey") != null) {
                vo.put("appKey", raw.get("appKey"));
            }
            if (raw.get("dialog") != null) {
                vo.put("dialog", raw.get("dialog"));
            }
            // 忠实度（断言级）：{claimCount, supported, unsupported, uncited, supportRate, verdict, claims}
            if (raw.get("faithfulness") != null) {
                vo.put("faithfulness", raw.get("faithfulness"));
            }
            Object elapsed = raw.get("elapsedMs");
            vo.put("durationMs", elapsed instanceof Number ? ((Number) elapsed).longValue()
                : System.currentTimeMillis() - t0);
            Map<String, Object> difyVo = new LinkedHashMap<>();
            difyVo.put("status", "SKIPPED");
            difyVo.put("note", "LangChain4j AiServices，未走 Dify");
            vo.put("dify", difyVo);
            vo.put("observations", List.of());
            return vo;
        } catch (RestClientResponseException e) {
            log.warn("lc4j chat forward fail: {} {}", e.getStatusCode(),
                e.getResponseBodyAsString() == null ? "" : e.getResponseBodyAsString().substring(0,
                    Math.min(300, e.getResponseBodyAsString().length())));
            throw new ServiceException("LangChain4j 调用失败: " + e.getStatusCode().value());
        } catch (ServiceException se) {
            throw se;
        } catch (Exception e) {
            log.warn("lc4j chat forward error: {}", e.getMessage());
            throw new ServiceException("LangChain4j 调用失败: " + e.getMessage());
        }
    }

    private static String sanitizeMemoryId(String raw) {
        if (raw != null) {
            String id = raw.trim();
            if (id.matches("[A-Za-z0-9_.:\\-]{8,80}") && !"default".equalsIgnoreCase(id)) {
                return id;
            }
        }
        return "web-" + UUID.randomUUID();
    }

    /** 透传 mag-agent-service 值班简报（解 R 信封；失败抛业务异常给前端） */
    private Map<String, Object> forwardDutyBriefing(String runId, Map<String, Object> body) {
        if (agentBaseUrl == null || agentBaseUrl.isBlank()) {
            throw new ServiceException("多智能体编排未配置（mag.agent.mcp.base-url）");
        }
        String url = agentBaseUrl.replaceAll("/$", "") + "/agent/v1/duty/briefing";
        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.APPLICATION_JSON);
        h.set("X-Mag-Run-Id", runId);
        if (toolKey != null && !toolKey.isBlank()) {
            h.set("X-Mag-Agent-Key", toolKey);
        }
        try {
            ResponseEntity<Object> resp = dutyRest.exchange(url, HttpMethod.POST,
                new HttpEntity<>(body, h), Object.class);
            if (!(resp.getBody() instanceof Map<?, ?> map)) {
                throw new ServiceException("agent-service 返回空响应");
            }
            Object code = map.get("code");
            Object data = map.get("data");
            if (code instanceof Number && ((Number) code).intValue() == 200 && data instanceof Map) {
                @SuppressWarnings("unchecked")
                Map<String, Object> out = (Map<String, Object>) data;
                return new LinkedHashMap<>(out);
            }
            Object msg = map.get("msg");
            throw new ServiceException(msg != null ? msg.toString() : "agent-service 调用失败");
        } catch (RestClientResponseException e) {
            log.warn("duty bff forward fail: {} {}", e.getStatusCode(),
                e.getResponseBodyAsString() == null ? "" : e.getResponseBodyAsString().substring(0,
                    Math.min(300, e.getResponseBodyAsString().length())));
            throw new ServiceException("值班简报调用失败: " + e.getStatusCode().value());
        } catch (ServiceException se) {
            throw se;
        } catch (Exception e) {
            log.warn("duty bff forward error: {}", e.getMessage());
            throw new ServiceException("值班简报调用失败: " + e.getMessage());
        }
    }

    /** 透传 mag-agent-service Supervisor 多智能体（解 R 信封；失败抛业务异常给前端） */
    private Map<String, Object> forwardMultiRun(String runId, Map<String, Object> body) {
        if (agentBaseUrl == null || agentBaseUrl.isBlank()) {
            throw new ServiceException("多智能体编排未配置（mag.agent.mcp.base-url）");
        }
        String url = agentBaseUrl.replaceAll("/$", "") + "/agent/v1/multi/run";
        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.APPLICATION_JSON);
        h.set("X-Mag-Run-Id", runId);
        if (toolKey != null && !toolKey.isBlank()) {
            h.set("X-Mag-Agent-Key", toolKey);
        }
        try {
            ResponseEntity<Object> resp = dutyRest.exchange(url, HttpMethod.POST,
                new HttpEntity<>(body, h), Object.class);
            if (!(resp.getBody() instanceof Map<?, ?> map)) {
                throw new ServiceException("agent-service 返回空响应");
            }
            Object code = map.get("code");
            Object data = map.get("data");
            if (code instanceof Number && ((Number) code).intValue() == 200 && data instanceof Map) {
                @SuppressWarnings("unchecked")
                Map<String, Object> out = (Map<String, Object>) data;
                return new LinkedHashMap<>(out);
            }
            Object msg = map.get("msg");
            throw new ServiceException(msg != null ? msg.toString() : "agent-service 调用失败");
        } catch (RestClientResponseException e) {
            log.warn("multi bff forward fail: {} {}", e.getStatusCode(),
                e.getResponseBodyAsString() == null ? "" : e.getResponseBodyAsString().substring(0,
                    Math.min(300, e.getResponseBodyAsString().length())));
            throw new ServiceException("多智能体调用失败: " + e.getStatusCode().value());
        } catch (ServiceException se) {
            throw se;
        } catch (Exception e) {
            log.warn("multi bff forward error: {}", e.getMessage());
            throw new ServiceException("多智能体调用失败: " + e.getMessage());
        }
    }

    private static RestTemplate createDutyRest() {
        SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
        f.setConnectTimeout(3000);
        // 值班简报 = 并行采集（秒级）+ LLM 汇总（本地小模型可达分钟级），放宽读超时
        f.setReadTimeout(180000);
        return new RestTemplate(f);
    }

    private static List<MagChatTurn> toTurns(List<HistoryTurn> raw) {
        if (raw == null || raw.isEmpty()) {
            return List.of();
        }
        int from = Math.max(0, raw.size() - 8);
        List<MagChatTurn> out = new ArrayList<>();
        for (int i = from; i < raw.size(); i++) {
            HistoryTurn t = raw.get(i);
            if (t == null || t.getContent() == null || t.getContent().isBlank()) {
                continue;
            }
            String role = t.getRole() == null ? "" : t.getRole().trim().toLowerCase();
            if (!"user".equals(role) && !"assistant".equals(role)) {
                continue;
            }
            String content = t.getContent().trim();
            if (content.length() > 1000) {
                content = content.substring(0, 1000);
            }
            out.add(new MagChatTurn(role, content));
        }
        return out;
    }

    @Data
    public static class ChatBody {
        private String question;
        /** 本页已完成的问答。控制台对话改走 AiServices 记忆，此字段不再参与编排。 */
        private List<HistoryTurn> history;
        /** 同一段对话固定不变，作为 LangChain4j memoryId */
        private String conversationId;
        /** 非空时按应用装配 AiServices（工具白名单 / Prompt） */
        private String appKey;
    }

    @Data
    public static class HistoryTurn {
        private String role;
        private String content;
    }

    /** 阶段7：多智能体值班简报请求体 */
    @Data
    public static class DutyBriefingBody {
        private String question;
        private Integer limit;
    }

    /** 阶段7：Supervisor 路由式多智能体请求体（可携带自定义子智能体规格） */
    @Data
    public static class MultiRunBody {
        private String question;
        private List<SubAgentSpecBody> subAgents;
    }

    /** 自定义子智能体规格 */
    @Data
    public static class SubAgentSpecBody {
        private String name;
        private String description;
        private String systemMessage;
        private String toolCategory;
    }

    @Data
    public static class DashboardChatBody {
        private String question;
        private String conversationId;
    }

    @Data
    public static class GisAskBody {
        private String question;
        private String conversationId;
        /** knowledge | business | scene | 空=自动 */
        private String forceMode;
        private Map<String, Object> mapContext;
    }
}
