package org.mag.agent.workflow;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.mag.common.core.R;
import org.mag.security.MagOperatorContext;
import org.mag.security.utils.LoginHelper;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicReference;

/**
 * LLM 工作流 CRUD + 校验 + 同步执行 + SSE 实时执行 + 取消（Sa-Token 鉴权）。
 * 租户/操作人只取自登录态，忽略前端传入的 tenantId。
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/mag/workflow")
public class MagLlmWorkflowController {

    private final MagLlmWorkflowService workflowService;
    private final Executor sseExecutor = createSseExecutor();

    @GetMapping("/list")
    public R<List<Map<String, Object>>> list() {
        return R.ok(workflowService.list(LoginHelper.getTenantId()));
    }

    @GetMapping("/{key}")
    public R<Map<String, Object>> get(@PathVariable("key") String key) {
        return R.ok(workflowService.get(key, LoginHelper.getTenantId()));
    }

    @PostMapping
    public R<Map<String, Object>> create(@RequestBody Map<String, Object> body) {
        Map<String, Object> b = body == null ? Map.of() : body;
        return R.ok(workflowService.create(
            str(b.get("workflowKey")),
            str(b.get("name")),
            str(b.get("description")),
            b.get("graph"),
            LoginHelper.getTenantId(),
            MagOperatorContext.current()));
    }

    @PutMapping("/{key}")
    public R<Map<String, Object>> update(@PathVariable("key") String key,
                                         @RequestBody Map<String, Object> body) {
        Map<String, Object> b = body == null ? Map.of() : body;
        return R.ok(workflowService.update(key, str(b.get("name")), str(b.get("description")),
            b.get("graph"), LoginHelper.getTenantId()));
    }

    @PutMapping("/{key}/disable")
    public R<Map<String, Object>> disable(@PathVariable("key") String key) {
        return R.ok(workflowService.disable(key, LoginHelper.getTenantId()));
    }

    /** 发布 / 取消发布为 MCP 工具（对标 Dify Publish MCP） */
    @PutMapping("/{key}/publish")
    public R<Map<String, Object>> publish(@PathVariable("key") String key,
                                          @RequestParam(value = "published", defaultValue = "true") boolean published) {
        return R.ok(workflowService.publish(key, published, LoginHelper.getTenantId()));
    }

    /** 图校验：运行前拦住结构 / 配置 / 变量引用错误 */
    @PostMapping("/{key}/validate")
    public R<Map<String, Object>> validate(@PathVariable("key") String key,
                                           @RequestBody(required = false) Map<String, Object> body) {
        return R.ok(workflowService.validate(key, body == null ? null : body.get("graph"),
            LoginHelper.getTenantId()));
    }

    @PostMapping("/{key}/run")
    public R<Map<String, Object>> run(@PathVariable("key") String key,
                                      @RequestBody(required = false) Map<String, Object> body) {
        return R.ok(workflowService.run(key, variables(body),
            LoginHelper.getTenantId(), LoginHelper.getUserId()));
    }

    /**
     * 单节点试运行（画布「运行此节点」）：只执行目标节点，上游节点用 mock 输出补齐变量上下文。
     * body: { nodeId, variables, upstream: { nodeId: { var: value } } }
     */
    @PostMapping("/{key}/run-node")
    public R<Map<String, Object>> runNode(@PathVariable("key") String key,
                                          @RequestBody(required = false) Map<String, Object> body) {
        Map<String, Object> b = body == null ? Map.of() : body;
        return R.ok(workflowService.runNode(key, str(b.get("nodeId")), variables(b), upstream(b),
            LoginHelper.getTenantId(), LoginHelper.getUserId()));
    }

    /**
     * 流式执行：事件 run_started / node_started / node_finished / run_finished / error。
     * 客户端断开或推送失败时自动取消本次运行。
     */
    @PostMapping("/{key}/run/stream")
    public SseEmitter runStream(@PathVariable("key") String key,
                                @RequestBody(required = false) Map<String, Object> body) {
        Map<String, Object> variables = variables(body);
        Long tenantId = LoginHelper.getTenantId();
        Long userId = LoginHelper.getUserId();
        SseEmitter emitter = new SseEmitter(600000L);
        AtomicReference<String> runId = new AtomicReference<>();

        sseExecutor.execute(() -> {
            try {
                workflowService.run(key, variables, tenantId, userId, event -> {
                    String type = String.valueOf(event.get("type"));
                    Object data = event.get("data");
                    if ("run_started".equals(type) && data instanceof Map<?, ?> dm) {
                        Object id = dm.get("runId");
                        if (id != null) {
                            runId.set(String.valueOf(id));
                        }
                    }
                    try {
                        emitter.send(SseEmitter.event().name(type).data(data));
                    } catch (Exception sendError) {
                        log.debug("workflow sse send fail, cancel run: {}", sendError.getMessage());
                        cancelQuietly(runId.get(), tenantId);
                    }
                });
                emitter.complete();
            } catch (Exception e) {
                String msg = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                log.warn("workflow run stream fail: {}", msg);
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

    @PutMapping("/runs/{runId}/cancel")
    public R<Map<String, Object>> cancel(@PathVariable("runId") String runId) {
        return R.ok(workflowService.cancel(runId, LoginHelper.getTenantId()));
    }

    @GetMapping("/runs/recent")
    public R<List<Map<String, Object>>> recentRuns(@RequestParam(defaultValue = "20") int limit) {
        return R.ok(workflowService.recentRuns(limit, LoginHelper.getTenantId()));
    }

    @GetMapping("/runs/{runId}")
    public R<Map<String, Object>> runDetail(@PathVariable String runId) {
        return R.ok(workflowService.getRun(runId, LoginHelper.getTenantId()));
    }

    private void cancelQuietly(String runId, Long tenantId) {
        if (runId == null || runId.isBlank()) {
            return;
        }
        try {
            workflowService.cancel(runId, tenantId);
        } catch (Exception ignored) {
            // 已结束或已取消
        }
    }

    private static Map<String, Object> variables(Map<String, Object> body) {
        Map<String, Object> variables = new LinkedHashMap<>();
        if (body != null && body.get("variables") instanceof Map<?, ?> vm) {
            vm.forEach((k, v) -> variables.put(String.valueOf(k), v));
        }
        return variables;
    }

    /** 上游节点 mock 输出：body.upstream = { nodeId: { var: value } } */
    private static Map<String, Map<String, Object>> upstream(Map<String, Object> body) {
        Map<String, Map<String, Object>> upstream = new LinkedHashMap<>();
        if (body != null && body.get("upstream") instanceof Map<?, ?> um) {
            um.forEach((k, v) -> {
                if (v instanceof Map<?, ?> vm) {
                    Map<String, Object> outs = new LinkedHashMap<>();
                    vm.forEach((kk, vv) -> outs.put(String.valueOf(kk), vv));
                    upstream.put(String.valueOf(k), outs);
                }
            });
        }
        return upstream;
    }

    private static String str(Object v) {
        return v == null ? null : String.valueOf(v);
    }

    private static Executor createSseExecutor() {
        ThreadPoolTaskExecutor e = new ThreadPoolTaskExecutor();
        e.setCorePoolSize(4);
        e.setMaxPoolSize(8);
        e.setQueueCapacity(16);
        e.setThreadNamePrefix("mag-wf-sse-");
        e.setRejectedExecutionHandler(new java.util.concurrent.ThreadPoolExecutor.CallerRunsPolicy());
        e.initialize();
        return e;
    }
}
