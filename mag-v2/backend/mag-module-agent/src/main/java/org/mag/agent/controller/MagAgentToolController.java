package org.mag.agent.controller;

import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.mag.agent.service.MagAgentChatService;
import org.mag.agent.service.MagAgentToolService;
import org.mag.agent.service.MagAgentRunLogService;
import org.mag.agent.support.MagAgentKeyGuard;
import org.mag.agent.workflow.MagLlmWorkflowService;
import org.mag.common.core.R;
import org.mag.infra.tenant.TenantContext;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * 平台 Agent 工具面（阶段3）。鉴权：请求头 {@code X-Mag-Agent-Key} = MAG_AGENT_TOOL_KEY。
 * 不走 Sa-Token 登录；不暴露网关密钥。
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/mag/agent/tools")
public class MagAgentToolController {

    private final MagAgentKeyGuard keyGuard;
    private final MagAgentToolService toolService;
    private final MagAgentChatService chatService;
    private final MagLlmWorkflowService workflowService;
    private final MagAgentRunLogService runLogService;

    @GetMapping("/catalog")
    public R<Map<String, Object>> catalog(@RequestHeader(value = "X-Mag-Agent-Key", required = false) String key) {
        keyGuard.require(key);
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("tools", List.of(
            Map.of("name", "device.list", "sideEffect", false, "path", "GET /mag/agent/tools/devices"),
            Map.of("name", "mission.list", "sideEffect", false, "path", "GET /mag/agent/tools/missions"),
            Map.of("name", "mission.get", "sideEffect", false, "path", "GET /mag/agent/tools/missions/{id}"),
            Map.of("name", "kpi.snapshot", "sideEffect", false, "path", "GET /mag/agent/tools/kpi"),
            Map.of("name", "alarm.list", "sideEffect", false, "path", "GET /mag/agent/tools/alarms"),
            Map.of("name", "duty.briefing", "sideEffect", false, "path", "GET /mag/agent/tools/duty-briefing"),
            Map.of("name", "device.inspect", "sideEffect", false, "path", "GET /mag/agent/tools/device-inspect"),
            Map.of("name", "spatial.search", "sideEffect", false, "path", "GET /mag/agent/tools/spatial"),
            Map.of("name", "mission.dispatch", "sideEffect", true, "path",
                "POST .../missions/{id}/dispatch/prepare → POST .../missions/dispatch/execute")
        ));
        return R.ok(vo);
    }

    @GetMapping("/devices")
    public R<List<Map<String, Object>>> devices(@RequestHeader(value = "X-Mag-Agent-Key", required = false) String key,
                                                @RequestHeader(value = "X-Mag-Tenant-Id", required = false) String tenant,
                                                @RequestParam(defaultValue = "20") int limit) {
        keyGuard.require(key);
        return R.ok(withTenant(tenant, () -> toolService.listDevices(limit)));
    }

    /** 阶段7：LangChain4j 运行留痕回写（agent-service 无数据库，经此落 mag_agent_run） */
    @PostMapping("/run-log")
    public R<Map<String, Object>> runLog(@RequestHeader(value = "X-Mag-Agent-Key", required = false) String key,
                                         @RequestBody MagAgentRunLogService.MagAgentRunLogBody body) {
        keyGuard.require(key);
        return R.ok(runLogService.log(body));
    }

    @GetMapping("/missions")
    public R<List<Map<String, Object>>> missions(@RequestHeader(value = "X-Mag-Agent-Key", required = false) String key,
                                                 @RequestHeader(value = "X-Mag-Tenant-Id", required = false) String tenant,
                                                 @RequestParam(defaultValue = "20") int limit) {
        keyGuard.require(key);
        return R.ok(withTenant(tenant, () -> toolService.listMissions(limit)));
    }

    @GetMapping("/missions/{id}")
    public R<Map<String, Object>> mission(@RequestHeader(value = "X-Mag-Agent-Key", required = false) String key,
                                          @RequestHeader(value = "X-Mag-Tenant-Id", required = false) String tenant,
                                          @PathVariable Long id) {
        keyGuard.require(key);
        return R.ok(withTenant(tenant, () -> toolService.getMission(id)));
    }

    @GetMapping("/kpi")
    public R<Map<String, Object>> kpi(@RequestHeader(value = "X-Mag-Agent-Key", required = false) String key) {
        keyGuard.require(key);
        return R.ok(toolService.kpiSnapshot(true));
    }

    @GetMapping("/alarms")
    public R<List<Map<String, Object>>> alarms(@RequestHeader(value = "X-Mag-Agent-Key", required = false) String key,
                                               @RequestParam(defaultValue = "20") int limit) {
        keyGuard.require(key);
        return R.ok(toolService.listOpenAlarms(limit, true));
    }

    @GetMapping("/duty-briefing")
    public R<Map<String, Object>> dutyBriefing(@RequestHeader(value = "X-Mag-Agent-Key", required = false) String key,
                                               @RequestParam(defaultValue = "20") int limit) {
        keyGuard.require(key);
        return R.ok(toolService.dutyBriefing(limit, true));
    }

    @GetMapping("/device-inspect")
    public R<Map<String, Object>> deviceInspect(@RequestHeader(value = "X-Mag-Agent-Key", required = false) String key,
                                                @RequestHeader(value = "X-Mag-Tenant-Id", required = false) String tenant,
                                                @RequestParam(required = false) Long deviceId,
                                                @RequestParam(required = false) String sn) {
        keyGuard.require(key);
        return R.ok(withTenant(tenant, () -> toolService.deviceInspect(deviceId, sn, true)));
    }

    @GetMapping("/spatial")
    public R<List<Map<String, Object>>> spatial(@RequestHeader(value = "X-Mag-Agent-Key", required = false) String key,
                                                @RequestHeader(value = "X-Mag-Tenant-Id", required = false) String tenant,
                                                @RequestParam(required = false) Long objectId,
                                                @RequestParam(required = false) String keyword,
                                                @RequestParam(defaultValue = "5") int limit) {
        keyGuard.require(key);
        return R.ok(withTenant(tenant, () -> toolService.querySpatial(objectId, keyword, limit)));
    }

    @PostMapping("/missions/{id}/dispatch/prepare")
    public R<Map<String, Object>> prepareDispatch(@RequestHeader(value = "X-Mag-Agent-Key", required = false) String key,
                                                   @PathVariable Long id) {
        keyGuard.require(key);
        return R.ok(toolService.prepareDispatch(id));
    }

    @PostMapping("/missions/dispatch/execute")
    public R<Map<String, Object>> executeDispatch(@RequestHeader(value = "X-Mag-Agent-Key", required = false) String key,
                                                   @RequestBody ExecuteDispatchBody body) {
        keyGuard.require(key);
        if (body == null) {
            body = new ExecuteDispatchBody();
        }
        return R.ok(toolService.executeDispatch(body.getConfirmId(), body.isConfirmed()));
    }

    /** 已发布工作流目录（MCP Server 动态注册工具用）；inputSchema 由 start 节点变量推导 */
    @GetMapping("/workflows")
    public R<List<Map<String, Object>>> workflows(@RequestHeader(value = "X-Mag-Agent-Key", required = false) String key) {
        keyGuard.require(key);
        return R.ok(workflowService.publishedCatalog());
    }

    /** 执行已发布工作流（MCP 工具调用入口）：租户取工作流归属，操作人为系统 */
    @PostMapping("/workflows/run")
    public R<Map<String, Object>> runWorkflow(@RequestHeader(value = "X-Mag-Agent-Key", required = false) String key,
                                              @RequestBody WorkflowRunBody body) {
        keyGuard.require(key);
        if (body == null) {
            body = new WorkflowRunBody();
        }
        return R.ok(workflowService.runPublished(body.getWorkflowKey(), body.getInputs()));
    }

    /** 机器侧提问链路（Agent Key）；控制台走 /mag/agent/chat（Sa-Token）。 */
    @PostMapping("/chat")
    public R<Map<String, Object>> chat(@RequestHeader(value = "X-Mag-Agent-Key", required = false) String key,
                                       @RequestBody ChatBody body) {
        keyGuard.require(key);
        String q = body == null ? null : body.getQuestion();
        return R.ok(chatService.chat(q, null, null, "agent-key"));
    }

    private <T> T withTenant(String tenantHeader, Supplier<T> action) {
        Long tenantId = parseTenant(tenantHeader);
        if (tenantId == null) {
            return action.get();
        }
        Long previous = TenantContext.get();
        TenantContext.set(tenantId);
        try {
            return action.get();
        } finally {
            if (previous == null) {
                TenantContext.clear();
            } else {
                TenantContext.set(previous);
            }
        }
    }

    private static Long parseTenant(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            long tenantId = Long.parseLong(raw.trim());
            return tenantId > 0 ? tenantId : null;
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    @Data
    public static class ExecuteDispatchBody {
        private String confirmId;
        private boolean confirmed;
    }

    @Data
    public static class ChatBody {
        private String question;
    }

    @Data
    public static class WorkflowRunBody {
        private String workflowKey;
        private Map<String, Object> inputs;
    }
}
