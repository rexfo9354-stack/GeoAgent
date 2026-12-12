package org.mag.agentsvc.controller;

import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.mag.agentsvc.client.MagPlatformToolClient;
import org.mag.agentsvc.client.MagPpigrfClient;
import org.mag.agentsvc.dialog.MagDialogSnapshot;
import org.mag.agentsvc.dialog.MagDialogStateMachine;
import org.mag.agentsvc.duty.DutyBriefingService;
import org.mag.agentsvc.hitl.DispatchApprovalService;
import org.mag.agentsvc.knowledge.MagCitationContext;
import org.mag.agentsvc.knowledge.MagCitationGuard;
import org.mag.agentsvc.orchestration.MagAiService.MagAssistant;
import org.mag.agentsvc.orchestration.MagAiService.MagStreamAssistant;
import org.mag.agentsvc.security.MagPromptGuard;
import org.mag.agentsvc.service.MagAgentBudgetService;
import org.mag.agentsvc.supervisor.MagSupervisorService;
import org.mag.common.core.R;
import org.mag.common.core.exception.ServiceException;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Agent 对外编排 API。内部只调平台工具面。
 * chat 双模式：local=LangChain4j 本地编排（阶段1）；platform=旧链路转发 mag-server（含 Dify 知识与 AI 审计）。
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/agent/v1")
public class MagAgentApiController {

    private final MagPlatformToolClient platform;
    private final MagPpigrfClient ppigrf;
    private final MagAgentBudgetService budget;
    private final ObjectProvider<MagAssistant> assistantProvider;
    private final ObjectProvider<org.mag.agentsvc.orchestration.MagAppAssemblyService> appAssemblyProvider;
    private final ObjectProvider<org.mag.agentsvc.mcp.MagMcpToolRegistry> mcpRegistryProvider;
    private final ObjectProvider<MagStreamAssistant> streamAssistantProvider;
    private final ObjectProvider<DutyBriefingService> dutyProvider;
    private final ObjectProvider<DispatchApprovalService> dispatchProvider;
    private final ObjectProvider<MagSupervisorService> supervisorProvider;
    private final ObjectProvider<org.mag.agentsvc.client.MagRunLogClient> runLogProvider;
    private final ObjectProvider<MagDialogStateMachine> dialogProvider;
    private final MagCitationGuard citationGuard;
    private final org.mag.agentsvc.knowledge.MagFaithfulnessJudge faithfulnessJudge;
    private final MagPromptGuard promptGuard;

    @Value("${mag.agent.mode:local}")
    private String mode;

    @Value("${mag.agent.mcp.enabled:false}")
    private boolean mcpEnabled;

    @Value("${mag.agent.tools.max-list-limit:50}")
    private int maxListLimit;

    private int clampListLimit(int limit) {
        int cap = Math.max(1, maxListLimit);
        if (limit <= 0) {
            return Math.min(20, cap);
        }
        return Math.min(limit, cap);
    }

    @GetMapping("/catalog")
    public R<Map<String, Object>> catalog(@RequestHeader(value = "X-Mag-Run-Id", required = false) String runId) {
        budget.checkAndCountApi(runId);
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("platform", platform.catalog());
        vo.put("orchestration", mode);
        vo.put("geomag", Map.of(
            "tools", List.of("geomagReferenceField", "geomagGridExport"),
            "configured", ppigrf != null && ppigrf.configured(),
            "plugin", "ppigrf-reference"
        ));
        vo.put("note", "飞行任务下发必须先 prepare 再人工确认 execute；IGRF 为模型参考场非实测");
        return R.ok(vo);
    }

    @PostMapping("/tools/geomag/point")
    public R<Map<String, Object>> geomagPoint(@RequestHeader(value = "X-Mag-Run-Id", required = false) String runId,
                                              @RequestBody GeomagPointBody body) {
        budget.checkAndCountApi(runId);
        if (body == null) {
            body = new GeomagPointBody();
        }
        return R.ok(ppigrf.point(body.getLon(), body.getLat(), body.getAltM(), body.getTime()));
    }

    @PostMapping("/tools/geomag/grid")
    public R<Map<String, Object>> geomagGrid(@RequestHeader(value = "X-Mag-Run-Id", required = false) String runId,
                                             @RequestBody GeomagGridBody body) {
        budget.checkAndCountApi(runId);
        if (body == null) {
            body = new GeomagGridBody();
        }
        return R.ok(ppigrf.grid(
            body.getWest(), body.getSouth(), body.getEast(), body.getNorth(),
            body.getAltM(), body.getTime(), body.getStepDeg(), body.getFormat(), body.getField()));
    }

    @GetMapping("/tools/devices")
    public R<List<Map<String, Object>>> devices(@RequestHeader(value = "X-Mag-Run-Id", required = false) String runId,
                                                @RequestParam(defaultValue = "20") int limit) {
        budget.checkAndCountApi(runId);
        return R.ok(platform.listDevices(clampListLimit(limit)));
    }

    @GetMapping("/tools/missions")
    public R<List<Map<String, Object>>> missions(@RequestHeader(value = "X-Mag-Run-Id", required = false) String runId,
                                                 @RequestParam(defaultValue = "20") int limit) {
        budget.checkAndCountApi(runId);
        return R.ok(platform.listMissions(clampListLimit(limit)));
    }

    @GetMapping("/tools/missions/{id}")
    public R<Map<String, Object>> mission(@RequestHeader(value = "X-Mag-Run-Id", required = false) String runId,
                                         @PathVariable Long id) {
        budget.checkAndCountApi(runId);
        return R.ok(platform.getMission(id));
    }

    @PostMapping("/tools/missions/{id}/dispatch/prepare")
    public R<Map<String, Object>> prepare(@RequestHeader(value = "X-Mag-Run-Id", required = false) String runId,
                                          @PathVariable Long id) {
        budget.checkAndCountApi(runId);
        return R.ok(platform.prepareDispatch(id));
    }

    @PostMapping("/tools/missions/dispatch/execute")
    public R<Map<String, Object>> execute(@RequestHeader(value = "X-Mag-Run-Id", required = false) String runId,
                                          @RequestBody ExecuteBody body) {
        budget.checkAndCountApi(runId);
        if (body == null) {
            body = new ExecuteBody();
        }
        return R.ok(platform.executeDispatch(body.getConfirmId(), body.isConfirmed()));
    }

    /** 提问 → 规划 → 地磁工具 → 汇总。local=LangChain4j 本地编排；platform=旧链路（mag-server 编排+Dify 知识+AI 审计）。
     *  阶段4-C：local 模式且携带 appKey 时按 agent_app 配置动态装配（prompt/工具白名单/知识开关）。 */
    @PostMapping("/chat")
    public R<Map<String, Object>> chat(@RequestHeader(value = "X-Mag-Run-Id", required = false) String runId,
                                       @RequestHeader(value = "X-Mag-Tenant-Id", required = false) String tenantHeader,
                                       @RequestBody ChatBody body) {
        String memoryId = resolveMemoryId(runId);
        budget.checkRate(rateBucket(parseTenant(tenantHeader), memoryId));
        budget.checkAndCountApi(memoryId);
        String q = body == null ? null : body.getQuestion();

        // P0 安全：输入侧提示注入防护（两种编排模式都过闸；local/platform 共用）
        MagPromptGuard.Verdict guard = promptGuard.inspect(q);
        if (guard.blocked()) {
            String refusal = promptGuard.refusalMessage();
            var blockedLog = runLogProvider.getIfAvailable();
            if (blockedLog != null) {
                blockedLog.report(memoryId, q, refusal, "SECURITY_BLOCKED", "prompt-guard",
                        0L, guard.reason(), null);
            }
            Map<String, Object> blockedVo = new LinkedHashMap<>();
            blockedVo.put("answer", refusal);
            blockedVo.put("mode", "local".equalsIgnoreCase(mode) ? "local" : "platform");
            blockedVo.put("runId", memoryId);
            blockedVo.put("securityBlocked", true);
            blockedVo.put("securityRule", guard.reason());
            return R.ok(blockedVo);
        }
        q = guard.sanitized();

        if ("local".equalsIgnoreCase(mode)) {
            long start = System.currentTimeMillis();
            // 引用归属水位：只有本次请求开始之后写入的检索片段才会被认领（防跨请求/跨租户残留）
            long citeWatermark = MagCitationContext.beginRequest();
            String answer;
            String appKey = body == null ? null : body.getAppKey();
            var runLog = runLogProvider.getIfAvailable();
            MagDialogStateMachine dialog = dialogProvider.getIfAvailable();
            MagDialogSnapshot dialogSnap = null;
            Long tenantId = parseTenant(tenantHeader);
            org.mag.agentsvc.knowledge.MagAgentRequestContext.set(
                new org.mag.agentsvc.knowledge.MagAgentRequestContext.Ctx(memoryId, tenantId, appKey));
            try {
                if (dialog != null && dialog.enabled()) {
                    dialogSnap = dialog.onUserTurn(memoryId, q);
                }
                if (appKey != null && !appKey.isBlank()) {
                    var assembly = appAssemblyProvider.getIfAvailable();
                    if (assembly == null) {
                        throw new ServiceException("appKey 装配未生效：需 MAG_AGENT_MODE=local、MAG_AGENT_AI_ENABLED=true 且配置模型网关（MAG_AGENT_AI_GATEWAY_URL/KEY）");
                    }
                    var app = assembly.peekApp(appKey.trim());
                    // P0 越权防护：appKey 归属租户必须与请求头租户一致（tenant_id=0 视为公共应用，不校验）
                    Long appTenant = app == null ? null : toLong(app.get("tenantId"));
                    if (appTenant != null && appTenant > 0 && tenantId != null && !appTenant.equals(tenantId)) {
                        throw new ServiceException("应用与租户不匹配：appKey 不属于该租户");
                    }
                    Integer quota = app == null ? null : toInt(app.get("quotaPerHour"));
                    budget.checkAppQuota(appKey.trim(), quota);
                    // 会话记忆按应用隔离，避免跨应用串忆
                    answer = assembly.resolve(appKey.trim()).chat(appKey.trim() + ":" + memoryId, q == null ? "" : q);
                } else {
                    MagAssistant assistant = assistantProvider.getIfAvailable();
                    if (assistant == null) {
                        throw new ServiceException("本地编排未生效：需 MAG_AGENT_MODE=local 且 MAG_AGENT_AI_ENABLED=true");
                    }
                    answer = assistant.chat(memoryId, q == null ? "" : q);
                }
                boolean citationBlocked = false;
                List<MagCitationContext.Cite> cites = MagCitationContext.claim(citeWatermark);
                String blocked = citationGuard.validateOrBlockWith(answer, cites);
                if (blocked != null) {
                    answer = blocked;
                    citationBlocked = true;
                }
                // 忠实度：断言级判定（只观测不拦截，阈值由配置决定是否升级为硬拦）
                Map<String, Object> faith = null;
                if (!citationBlocked && faithfulnessJudge.enabled() && !cites.isEmpty()) {
                    faith = faithfulnessJudge.judge(answer, cites).toMap();
                }
                if (dialog != null && dialog.enabled()) {
                    dialogSnap = dialog.onTurnSuccess(memoryId, answer);
                }
                // 阶段7：运行留痕回写 mag_agent_run（agent-service 无数据库）
                if (runLog != null) {
                    runLog.report(memoryId, q, answer, citationBlocked ? "CITATION_BLOCKED" : "SUCCEEDED", "lc4j",
                            System.currentTimeMillis() - start,
                            citationBlocked ? "citation-guard" : null, null);
                }
                Map<String, Object> vo = new LinkedHashMap<>();
                vo.put("answer", answer);
                vo.put("mode", "local");
                vo.put("runId", memoryId);
                if (appKey != null && !appKey.isBlank()) {
                    vo.put("appKey", appKey.trim());
                }
                if (dialogSnap != null) {
                    vo.put("dialog", dialogSnap.toMap());
                }
                if (citationBlocked) {
                    vo.put("citationBlocked", true);
                }
                if (faith != null) {
                    vo.put("faithfulness", faith);
                }
                vo.put("sceneCommands", org.mag.agentsvc.gis.GisSceneCommandContext.claim());
                vo.put("elapsedMs", System.currentTimeMillis() - start);
                return R.ok(vo);
            } catch (RuntimeException e) {
                if (dialog != null && dialog.enabled()) {
                    dialogSnap = dialog.onTurnFailed(memoryId, e.getMessage());
                }
                if (runLog != null) {
                    runLog.report(memoryId, q, null, "FAILED", "lc4j",
                            System.currentTimeMillis() - start, String.valueOf(e.getMessage()), null);
                }
                throw e;
            } finally {
                clearAgentContext();
            }
        }
        return R.ok(platform.chat(q));
    }

    /**
     * 流式对话（SSE）。需 local + ai.enabled + stream-enabled。
     * <p>流式模型直连 Ollama 兼容口以保留 tool_calls；应用级 Prompt/白名单请用同步 {@code /chat}+appKey。
     * 请求携带 appKey 时直接拒绝，避免 silently 落到默认助手。</p>
     */
    @PostMapping(value = "/chat/stream")
    public SseEmitter chatStream(@RequestHeader(value = "X-Mag-Run-Id", required = false) String runId,
                                 @RequestHeader(value = "X-Mag-Tenant-Id", required = false) String tenantHeader,
                                 @RequestBody ChatBody body) {
        String memoryId = resolveMemoryId(runId);
        budget.checkRate(rateBucket(parseTenant(tenantHeader), memoryId));
        budget.checkAndCountApi(memoryId);
        String appKey = body == null ? null : body.getAppKey();
        if (appKey != null && !appKey.isBlank()) {
            throw new ServiceException("流式暂不支持 appKey，请使用 POST /agent/v1/chat（同步）并携带 appKey");
        }
        MagStreamAssistant assistant = streamAssistantProvider.getIfAvailable();
        if (assistant == null) {
            throw new ServiceException("流式编排未生效：需 MAG_AGENT_MODE=local、MAG_AGENT_AI_ENABLED=true 且 MAG_AGENT_AI_STREAM_ENABLED=true");
        }
        String q = body == null ? null : body.getQuestion();
        // P0 安全：流式口同样过输入闸，命中直接以 SSE error 事件收尾（不进入编排）
        MagPromptGuard.Verdict guard = promptGuard.inspect(q);
        if (guard.blocked()) {
            SseEmitter blockedEmitter = new SseEmitter(0L);
            try {
                blockedEmitter.send(SseEmitter.event().name("error").data("SECURITY_BLOCKED:" + guard.reason()));
                blockedEmitter.send(SseEmitter.event().name("done").data("blocked"));
            } catch (Exception ignored) {
                // 客户端已断开
            }
            blockedEmitter.complete();
            return blockedEmitter;
        }
        final String sanitizedQ = guard.sanitized();
        Long tenantId = parseTenant(tenantHeader);
        MagDialogStateMachine dialog = dialogProvider.getIfAvailable();
        // 引用归属水位：流式工具在 lc4j 执行线程上写 cites，只能靠水位区分「本次」与「上一请求残留」
        long citeWatermark = MagCitationContext.beginRequest();
        org.mag.agentsvc.knowledge.MagAgentRequestContext.set(
            new org.mag.agentsvc.knowledge.MagAgentRequestContext.Ctx(memoryId, tenantId, null));
        if (dialog != null && dialog.enabled()) {
            dialog.onUserTurn(memoryId, sanitizedQ);
        }
        SseEmitter emitter = new SseEmitter(180_000L);
        emitter.onCompletion(this::clearAgentContext);
        emitter.onTimeout(this::clearAgentContext);
        StringBuilder full = new StringBuilder();
        long start = System.currentTimeMillis();
        var runLog = runLogProvider.getIfAvailable();
        assistant.stream(memoryId, sanitizedQ == null ? "" : sanitizedQ)
                .onPartialResponse(token -> {
                    full.append(token);
                    try {
                        emitter.send(SseEmitter.event().name("delta").data(token));
                    } catch (Exception ignored) {
                        // 客户端断开等：等待 onError/onComplete 收尾
                    }
                })
                .onToolExecuted(tool -> {
                    try {
                        emitter.send(SseEmitter.event().name("tool")
                                .data(tool.request() == null ? "tool" : String.valueOf(tool.request().name())));
                    } catch (Exception ignored) {
                        // 忽略单次事件发送失败
                    }
                })
                .onCompleteResponse(resp -> {
                    String answer = full.toString();
                    boolean citationBlocked = false;
                    Map<String, Object> faith = null;
                    try {
                        // 与非流式同一道校验：delta 已下发无法撤回，故校验失败时补发 replace 事件整段替换
                        List<MagCitationContext.Cite> cites = MagCitationContext.claim(citeWatermark);
                        String blocked = citationGuard.validateOrBlockWith(answer, cites);
                        if (blocked != null) {
                            answer = blocked;
                            citationBlocked = true;
                            emitter.send(SseEmitter.event().name("replace")
                                    .data(Map.of("text", answer, "reason", "citation-guard")));
                        } else if (faithfulnessJudge.enabled() && !cites.isEmpty()) {
                            faith = faithfulnessJudge.judge(answer, cites).toMap();
                            emitter.send(SseEmitter.event().name("faithfulness").data(faith));
                        }
                        MagDialogSnapshot snap = null;
                        if (dialog != null && dialog.enabled()) {
                            snap = dialog.onTurnSuccess(memoryId, answer);
                        }
                        if (snap != null) {
                            emitter.send(SseEmitter.event().name("dialog").data(snap.toMap()));
                        }
                        java.util.List<java.util.Map<String, Object>> scenes =
                            org.mag.agentsvc.gis.GisSceneCommandContext.claim();
                        if (!scenes.isEmpty()) {
                            emitter.send(SseEmitter.event().name("scene").data(scenes));
                        }
                        emitter.send(SseEmitter.event().name("done").data("ok"));
                    } catch (Exception e) {
                        // 校验或下发自身异常：不能把可能不合规的原文留在用户侧
                        log.warn("stream citation guard fail: {}", e.getMessage());
                        try {
                            emitter.send(SseEmitter.event().name("replace").data(Map.of(
                                    "text", "【引用校验异常 · 已拦截】本次回答未通过引用校验，已撤回，请重试。",
                                    "reason", "citation-guard-error")));
                        } catch (Exception ignored) {
                            // 客户端已断开
                        }
                    } finally {
                        emitter.complete();
                        clearAgentContext();
                    }
                    if (runLog != null) {
                        runLog.report(memoryId, sanitizedQ, answer, citationBlocked ? "CITATION_BLOCKED" : "SUCCEEDED", "lc4j-stream",
                                System.currentTimeMillis() - start, citationBlocked ? "citation-guard" : null, null);
                    }
                })
                .onError(e -> {
                    try {
                        MagDialogSnapshot snap = null;
                        if (dialog != null && dialog.enabled()) {
                            snap = dialog.onTurnFailed(memoryId, e.getMessage());
                        }
                        if (snap != null) {
                            emitter.send(SseEmitter.event().name("dialog").data(snap.toMap()));
                        }
                        emitter.send(SseEmitter.event().name("error").data(String.valueOf(e.getMessage())));
                    } catch (Exception ignored) {
                        // 忽略
                    } finally {
                        emitter.complete();
                        clearAgentContext();
                    }
                    if (runLog != null) {
                        runLog.report(memoryId, sanitizedQ, full.toString(), "FAILED", "lc4j-stream",
                                System.currentTimeMillis() - start, String.valueOf(e.getMessage()), null);
                    }
                })
                .start();
        return emitter;
    }

    /** 清空请求级 ThreadLocal（流式回调在 lc4j 执行线程上收尾，必须显式清，避免线程池复用后串到下个请求） */
    private void clearAgentContext() {
        org.mag.agentsvc.knowledge.MagAgentRequestContext.clear();
        MagCitationContext.clear();
        org.mag.agentsvc.gis.GisSceneCommandContext.clear();
    }

    private static String rateBucket(Long tenantId, String memoryId) {
        if (tenantId != null && tenantId > 0) {
            return "tenant:" + tenantId;
        }
        return "run:" + (memoryId == null || memoryId.isBlank() ? "anon" : memoryId);
    }

    /**
     * 忠实度评测（离线 / CI 用）：给定答案与片段，返回断言级判定。
     * 与 /chat 的实时观测走同一套逻辑，保证"线上看到的分数"和"回归门禁卡的分数"是同一个定义。
     */
    @PostMapping("/eval/faithfulness")
    public R<Map<String, Object>> evalFaithfulness(@RequestBody FaithBody body) {
        if (body == null || body.getAnswer() == null || body.getAnswer().isBlank()) {
            throw new ServiceException("answer 不能为空");
        }
        List<MagCitationContext.Cite> cites = new java.util.ArrayList<>();
        if (body.getCites() != null) {
            for (CiteBody c : body.getCites()) {
                if (c == null || c.getIndex() == null) {
                    continue;
                }
                cites.add(new MagCitationContext.Cite(c.getIndex(), c.getTitle(), c.getSource(), c.getContent()));
            }
        }
        return R.ok(faithfulnessJudge.judge(body.getAnswer(), cites).toMap());
    }

    /** 对话状态机快照（只读，不计工具预算） */
    @GetMapping("/dialog/state")
    public R<Map<String, Object>> dialogState(@RequestHeader(value = "X-Mag-Run-Id", required = false) String runId,
                                             @RequestParam(required = false) String runIdParam) {
        MagDialogStateMachine dialog = requireDialog();
        String id = resolveMemoryId(runIdParam != null && !runIdParam.isBlank() ? runIdParam : runId);
        Map<String, Object> vo = new LinkedHashMap<>(dialog.get(id).toMap());
        vo.put("runId", id);
        vo.put("enabled", dialog.enabled());
        return R.ok(vo);
    }

    /** 重置对话状态机（保留 Redis 会话记忆；不计工具预算） */
    @PostMapping("/dialog/reset")
    public R<Map<String, Object>> dialogReset(@RequestHeader(value = "X-Mag-Run-Id", required = false) String runId,
                                              @RequestBody(required = false) DialogResetBody body) {
        MagDialogStateMachine dialog = requireDialog();
        String id = resolveMemoryId(body != null && body.getRunId() != null && !body.getRunId().isBlank()
            ? body.getRunId() : runId);
        dialog.reset(id);
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("runId", id);
        vo.put("reset", true);
        vo.put("dialog", dialog.get(id).toMap());
        return R.ok(vo);
    }

    private MagDialogStateMachine requireDialog() {
        MagDialogStateMachine dialog = dialogProvider.getIfAvailable();
        if (dialog == null || !dialog.enabled()) {
            throw new ServiceException("对话状态机未启用（mag.agent.dialog.enabled=false）");
        }
        return dialog;
    }

    /** 空白 runId 时生成独立会话 id，禁止共享 "default" 记忆 */
    private static String resolveMemoryId(String runId) {
        if (runId == null || runId.isBlank()) {
            return "run-" + UUID.randomUUID();
        }
        String id = runId.trim();
        if ("default".equalsIgnoreCase(id)) {
            return "run-" + UUID.randomUUID();
        }
        return id;
    }

    private static Long parseTenant(String header) {
        if (header == null || header.isBlank()) {
            return null;
        }
        try {
            return Long.parseLong(header.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Integer toInt(Object o) {
        if (o instanceof Number n) {
            return n.intValue();
        }
        if (o == null) {
            return null;
        }
        try {
            return Integer.parseInt(String.valueOf(o));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Long toLong(Object o) {
        if (o instanceof Number n) {
            return n.longValue();
        }
        if (o == null) {
            return null;
        }
        try {
            return Long.parseLong(String.valueOf(o));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** 阶段7：多智能体值班简报（agentic 并行采集 + 汇总；运行留痕回写 mag_agent_run） */
    @PostMapping("/duty/briefing")
    public R<Map<String, Object>> dutyBriefing(@RequestHeader(value = "X-Mag-Run-Id", required = false) String runId,
                                               @RequestBody(required = false) DutyBody body) {
        String memoryId = resolveMemoryId(runId);
        budget.checkAndCountApi(memoryId);
        DutyBriefingService duty = dutyProvider.getIfAvailable();
        if (duty == null) {
            throw new ServiceException("多智能体编排未生效：需 MAG_AGENT_MODE=local 且 MAG_AGENT_AI_ENABLED=true");
        }
        Map<String, Object> vo = duty.briefing(body == null ? null : body.getQuestion(), memoryId,
                body == null ? null : body.getLimit());
        vo.putIfAbsent("runId", memoryId);
        return R.ok(vo);
    }

    /** 阶段7：HITL 派发审批——启动管线（prepare → 环内人工确认），返回 runId */
    @PostMapping("/dispatch/run")
    public R<Map<String, Object>> dispatchRun(@RequestHeader(value = "X-Mag-Run-Id", required = false) String runId,
                                              @RequestBody DispatchRunBody body) {
        budget.checkAndCountApi(runId);
        DispatchApprovalService svc = dispatchProvider.getIfAvailable();
        if (svc == null) {
            throw new ServiceException("HITL 派发未生效：需 MAG_AGENT_MODE=local");
        }
        if (body == null || body.getMissionId() == null) {
            throw new ServiceException("需要 missionId");
        }
        return R.ok(svc.start(body.getMissionId(), runId));
    }

    /** 阶段7：HITL 派发审批——查询状态（PENDING_CONFIRM / EXECUTED / REJECTED / FAILED） */
    @GetMapping("/dispatch/status")
    public R<Map<String, Object>> dispatchStatus(@RequestParam String runId) {
        DispatchApprovalService svc = dispatchProvider.getIfAvailable();
        if (svc == null) {
            throw new ServiceException("HITL 派发未生效：需 MAG_AGENT_MODE=local");
        }
        return R.ok(svc.status(runId));
    }

    /** 阶段7：HITL 派发审批——人工决策；approve=true 才执行派发，超时未决策自动拒绝 */
    @PostMapping("/dispatch/decision")
    public R<Map<String, Object>> dispatchDecision(@RequestHeader(value = "X-Mag-Run-Id", required = false) String runId,
                                                   @RequestBody DispatchDecisionBody body) {
        budget.checkAndCountApi(runId);
        DispatchApprovalService svc = dispatchProvider.getIfAvailable();
        if (svc == null) {
            throw new ServiceException("HITL 派发未生效：需 MAG_AGENT_MODE=local");
        }
        if (body == null || body.getRunId() == null || body.getRunId().isBlank()) {
            throw new ServiceException("需要 runId");
        }
        return R.ok(svc.decide(body.getRunId(), body.isApprove(), body.getNote()));
    }

    /** 阶段7：Supervisor 路由式多智能体编排——调度中枢按问题动态路由到专业子智能体并汇总 */
    @PostMapping("/multi/run")
    public R<Map<String, Object>> multiRun(@RequestHeader(value = "X-Mag-Run-Id", required = false) String runId,
                                           @RequestBody(required = false) MultiBody body) {
        String memoryId = resolveMemoryId(runId);
        budget.checkAndCountApi(memoryId);
        MagSupervisorService svc = supervisorProvider.getIfAvailable();
        if (svc == null) {
            throw new ServiceException("Supervisor 多智能体编排未生效：需 MAG_AGENT_MODE=local 且 MAG_AGENT_AI_ENABLED=true");
        }
        List<MagSupervisorService.SubAgentSpec> specs = body == null || body.getSubAgents() == null
            ? List.of()
            : body.getSubAgents().stream()
                .map(s -> new MagSupervisorService.SubAgentSpec(
                    s.getName(), s.getDescription(), s.getSystemMessage(), s.getToolCategory()))
                .toList();
        Map<String, Object> vo = specs.isEmpty()
            ? svc.ask(body == null ? null : body.getQuestion(), memoryId)
            : svc.ask(body == null ? null : body.getQuestion(), memoryId, specs);
        vo.putIfAbsent("runId", memoryId);
        return R.ok(vo);
    }

    /** 外部 MCP Server 连接诊断：只读，不计入工具调用预算 */
    @GetMapping("/mcp/servers")
    public R<List<Map<String, Object>>> mcpServers() {
        var registry = mcpRegistryProvider.getIfAvailable();
        if (!mcpEnabled || registry == null) {
            return R.ok(List.of(Map.of("note", "MCP 未启用（mag.agent.mcp.enabled=false）")));
        }
        return R.ok(registry.describeServers());
    }

    /** 外部 MCP 工具清单：只读，不计入工具调用预算 */
    @GetMapping("/mcp/tools")
    public R<List<Map<String, Object>>> mcpTools() {
        var registry = mcpRegistryProvider.getIfAvailable();
        if (!mcpEnabled || registry == null) {
            return R.ok(List.of(Map.of("note", "MCP 未启用（mag.agent.mcp.enabled=false）")));
        }
        return R.ok(registry.describeTools());
    }

    /** MCP 工具调用审计最近记录（进程内环形缓冲） */
    @GetMapping("/mcp/audit")
    public R<List<Map<String, Object>>> mcpAudit(@RequestParam(defaultValue = "50") int limit) {
        return R.ok(org.mag.agentsvc.mcp.MagMcpCallAudit.recent(limit));
    }

    /**
     * 直接调用一次外部 MCP 工具（工作流 tool 节点用）。
     * body：{server, tool, arguments}；复用 MCP 连接池、server 侧白名单与预算。
     */
    @PostMapping("/mcp/call")
    public R<Map<String, Object>> mcpCall(@RequestHeader(value = "X-Mag-Run-Id", required = false) String runId,
                                         @RequestHeader(value = "X-Mag-Tenant-Id", required = false) String tenantHeader,
                                         @RequestBody McpCallBody body) {
        String memoryId = resolveMemoryId(runId);
        budget.checkAndCountApi(memoryId);
        if (!mcpEnabled || mcpRegistryProvider.getIfAvailable() == null) {
            throw new ServiceException("MCP 未启用（mag.agent.mcp.enabled=false）");
        }
        if (body == null || body.getServer() == null || body.getServer().isBlank()
            || body.getTool() == null || body.getTool().isBlank()) {
            throw new ServiceException("MCP 调用需要 server 与 tool");
        }
        org.mag.agentsvc.knowledge.MagAgentRequestContext.set(
            new org.mag.agentsvc.knowledge.MagAgentRequestContext.Ctx(memoryId, parseTenant(tenantHeader), null));
        MagCitationContext.beginRequest();
        try {
            var result = mcpRegistryProvider.getObject()
                .execute(body.getServer(), body.getTool(), body.getArguments());
            Map<String, Object> vo = new LinkedHashMap<>();
            vo.put("server", result.server());
            vo.put("tool", result.tool());
            vo.put("result", result.text());
            vo.put("raw", result.raw());
            vo.put("isError", result.error());
            vo.put("elapsedMs", result.elapsedMs());
            vo.put("runId", memoryId);
            return R.ok(vo);
        } finally {
            clearAgentContext();
        }
    }

    /**
     * 运行时登记 / 覆盖一台 MCP server（mag-server 的 mag_mcp_server 表下发）。
     * body：{name,url,enabled,authType,headerName,secret,toolNames}
     */
    @PutMapping("/mcp/servers")
    public R<Map<String, Object>> mcpUpsertServer(@RequestBody McpServerBody body) {
        var registry = requireRegistry();
        if (body == null || body.getName() == null || body.getName().isBlank()) {
            throw new ServiceException("MCP server name 不能为空");
        }
        return R.ok(registry.register(body.getName(), body.getUrl(),
            body.getEnabled() == null || body.getEnabled(), body.getAuthType(), body.getHeaderName(),
            body.getSecret(), body.getToolNames()));
    }

    /** 删除运行时登记的 MCP server（按 name） */
    @DeleteMapping("/mcp/servers/{name}")
    public R<Map<String, Object>> mcpDeleteServer(@PathVariable String name) {
        requireRegistry().unregister(name);
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("name", name);
        vo.put("deleted", true);
        return R.ok(vo);
    }

    /** 全量同步运行时登记列表（mag-server 启动 / 手工同步） */
    @PostMapping("/mcp/servers/sync")
    public R<List<Map<String, Object>>> mcpSyncServers(@RequestBody(required = false) McpSyncBody body) {
        var registry = requireRegistry();
        List<org.mag.agentsvc.mcp.MagMcpToolRegistry.ServerSpec> specs = new java.util.ArrayList<>();
        if (body != null && body.getServers() != null) {
            for (McpServerBody s : body.getServers()) {
                if (s == null || s.getName() == null || s.getName().isBlank()) {
                    continue;
                }
                specs.add(registry.spec(s.getName(), s.getUrl(),
                    s.getEnabled() == null || s.getEnabled(), s.getAuthType(), s.getHeaderName(),
                    s.getSecret(), s.getToolNames()));
            }
        }
        return R.ok(registry.syncDynamic(specs));
    }

    /** 强制重连一台 MCP server（管理页「刷新」） */
    @PostMapping("/mcp/servers/{name}/refresh")
    public R<Map<String, Object>> mcpRefreshServer(@PathVariable String name) {
        return R.ok(requireRegistry().refresh(name));
    }

    private org.mag.agentsvc.mcp.MagMcpToolRegistry requireRegistry() {
        var registry = mcpRegistryProvider.getIfAvailable();
        if (!mcpEnabled || registry == null) {
            throw new ServiceException("MCP 未启用（mag.agent.mcp.enabled=false）");
        }
        return registry;
    }

    @Data
    public static class GeomagPointBody {
        private double lon;
        private double lat;
        private double altM;
        private String time;
    }

    @Data
    public static class GeomagGridBody {
        private double west;
        private double south;
        private double east;
        private double north;
        private double altM;
        private String time;
        private double stepDeg = 0.05;
        private String format = "geojson";
        private String field = "fNt";
    }

    @Data
    public static class ExecuteBody {
        private String confirmId;
        private boolean confirmed;
    }

    @Data
    public static class ChatBody {
        private String question;
        /** 阶段4-C：应用标识；非空时按 agent_app 配置动态装配 */
        private String appKey;
    }

    @Data
    public static class DialogResetBody {
        private String runId;
    }

    /** 阶段7：多智能体值班简报请求体 */
    @Data
    public static class DutyBody {
        private String question;
        private Integer limit;
    }

    /** 阶段7：Supervisor 路由式多智能体请求体（可携带自定义子智能体规格） */
    @Data
    public static class MultiBody {
        private String question;
        private List<SubAgentSpecBody> subAgents;
    }

    /** 自定义子智能体规格（由工作流 supervisor 节点子图节点解析而来） */
    @Data
    public static class SubAgentSpecBody {
        private String name;
        private String description;
        private String systemMessage;
        private String toolCategory;
    }

    /** 阶段7：HITL 派发启动体 */
    @Data
    public static class DispatchRunBody {
        private Long missionId;
    }

    /** 阶段7：HITL 人工决策体 */
    @Data
    public static class DispatchDecisionBody {
        private String runId;
        private boolean approve;
        private String note;
    }

    /** 工作流 tool 节点调用体：server=已登记的 MCP server 名，tool=工具名 */
    @Data
    public static class McpCallBody {
        private String server;
        private String tool;
        private java.util.Map<String, Object> arguments;
    }

    /** MCP server 登记体（mag_mcp_server 一行） */
    @Data
    public static class McpServerBody {
        private String name;
        private String url;
        private Boolean enabled;
        private String authType;
        private String headerName;
        private String secret;
        private List<String> toolNames;
    }

    /** 全量同步体：servers=[McpServerBody] */
    @Data
    public static class McpSyncBody {
        private List<McpServerBody> servers;
    }

    /** 忠实度评测请求：答案 + 本轮片段（离线复算同一套判定） */
    @Data
    public static class FaithBody {
        private String answer;
        private List<CiteBody> cites;
    }

    @Data
    public static class CiteBody {
        private Integer index;
        private String title;
        private String source;
        private String content;
    }
}
