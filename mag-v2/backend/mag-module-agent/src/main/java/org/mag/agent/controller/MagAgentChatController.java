package org.mag.agent.controller;

import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.mag.agent.dify.MagDifyKnowledgeClient;
import org.mag.agent.entity.MagAgentRun;
import org.mag.agent.service.MagAgentChatService;
import org.mag.agent.service.MagDutyAskService;
import org.mag.agent.service.MagGisAskService;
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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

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
        Long userId = LoginHelper.getUserId();
        String q = body == null ? null : body.getQuestion();
        // 阶段2 §8.5：租户上下文由 mag-server 签发，随链路传给 KnowledgeProvider（http 实现召回层过滤）
        return R.ok(chatService.chat(q, LoginHelper.getTenantId(), userId, MagOperatorContext.current()));
    }

    /**
     * 提问（流式）：编排在 SSE 线程内执行，先把答案按段下发 delta，最后补一条 result 全量结果（侧栏审计用）。
     * 事件：meta{runId} / delta{text} / result{...} / error{message}
     */
    @PostMapping("/chat/stream")
    public SseEmitter chatStream(@RequestBody ChatBody body) {
        Long userId = LoginHelper.getUserId();
        Long tenantId = LoginHelper.getTenantId();
        String operator = MagOperatorContext.current();
        String q = body == null ? null : body.getQuestion();

        SseEmitter emitter = new SseEmitter(300000L);
        sseExecutor.execute(() -> {
            try {
                Map<String, Object> data = chatService.chat(q, tenantId, userId, operator);
                emitter.send(SseEmitter.event().name("meta")
                    .data(Map.of("runId", String.valueOf(data.getOrDefault("runId", "")))));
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

    private static RestTemplate createDutyRest() {
        SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
        f.setConnectTimeout(3000);
        // 值班简报 = 并行采集（秒级）+ LLM 汇总（本地小模型可达分钟级），放宽读超时
        f.setReadTimeout(180000);
        return new RestTemplate(f);
    }

    @Data
    public static class ChatBody {
        private String question;
    }

    /** 阶段7：多智能体值班简报请求体 */
    @Data
    public static class DutyBriefingBody {
        private String question;
        private Integer limit;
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
