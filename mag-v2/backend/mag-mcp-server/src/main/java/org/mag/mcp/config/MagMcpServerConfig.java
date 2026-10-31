package org.mag.mcp.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.modelcontextprotocol.common.McpTransportContext;
import io.modelcontextprotocol.json.jackson2.JacksonMcpJsonMapper;
import io.modelcontextprotocol.server.McpServer;
import io.modelcontextprotocol.server.McpStatelessSyncServer;
import io.modelcontextprotocol.server.transport.WebMvcStatelessServerTransport;
import io.modelcontextprotocol.spec.McpSchema;
import org.mag.mcp.client.MagPlatformToolClient;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.function.RouterFunction;
import org.springframework.web.servlet.function.ServerResponse;

import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;

/**
 * 无状态 MCP HTTP：POST /mcp 。不注册 dispatch.execute。
 */
@Configuration
public class MagMcpServerConfig {

    @Bean("magMcpTransport")
    public WebMvcStatelessServerTransport magMcpTransport(ObjectMapper objectMapper) {
        return WebMvcStatelessServerTransport.builder()
            .jsonMapper(new JacksonMcpJsonMapper(objectMapper))
            .messageEndpoint("/mcp")
            .build();
    }

    @Bean
    public RouterFunction<ServerResponse> magMcpRouter(
        @Qualifier("magMcpTransport") WebMvcStatelessServerTransport transport) {
        return transport.getRouterFunction();
    }

    @Bean
    public McpStatelessSyncServer magMcpServer(
        @Qualifier("magMcpTransport") WebMvcStatelessServerTransport transport,
        MagPlatformToolClient platform,
        ObjectMapper objectMapper
    ) {
        return McpServer.sync(transport)
            .serverInfo("mag-mcp", "1.0.0")
            .instructions("MAG 地磁导航工具。列表查询与研判只读；任务下发只能 prepare，execute 不在 MCP 暴露，须到飞行任务页 /pp/tasks 人工确认。")
            .immediateExecution(true)
            .strictToolNameValidation(true)
            .capabilities(McpSchema.ServerCapabilities.builder().tools(true).build())
            .toolCall(tool("kpi_snapshot", "值班 KPI 快照：在线设备、执行中任务、待审核、未处理告警。只读。", emptySchema()),
                wrap(objectMapper, (ctx, req) -> platform.kpiSnapshot()))
            .toolCall(tool("device_list", "查询地磁终端列表（id/sn/型号/在线状态）。只读。", limitSchema()),
                wrap(objectMapper, (ctx, req) -> platform.listDevices(limit(req))))
            .toolCall(tool("mission_list", "查询最近飞行任务列表（id/code/名称/状态）。只读。", limitSchema()),
                wrap(objectMapper, (ctx, req) -> platform.listMissions(limit(req))))
            .toolCall(tool("mission_get", "按任务 ID 查询飞行任务详情。只读。", missionIdSchema()),
                wrap(objectMapper, (ctx, req) -> platform.getMission(missionId(req))))
            .toolCall(tool("alarm_list", "查询未处理告警列表。只读。", limitSchema()),
                wrap(objectMapper, (ctx, req) -> platform.listOpenAlarms(limit(req))))
            .toolCall(tool("mission_dispatch_prepare",
                    "为已发布飞行任务生成下发确认单，只准备不执行。真正下发到设备必须到飞行任务页人工确认。",
                    missionIdSchema()),
                wrap(objectMapper, (ctx, req) -> platform.prepareDispatch(missionId(req))))
            .toolCall(tool("duty_briefing",
                    "值班研判快照：KPI、非在线设备、开告警、待审核与执行中任务。服务端聚合，只读。",
                    limitSchema()),
                wrap(objectMapper, (ctx, req) -> platform.dutyBriefing(limit(req))))
            .toolCall(tool("device_inspect",
                    "按 deviceId 或 SN 研判单台设备：在线、心跳、开告警、当前任务、放飞阻断原因。只读。至少填一项。",
                    deviceInspectSchema()),
                wrap(objectMapper, (ctx, req) -> platform.deviceInspect(optionalLong(req, "deviceId"), optionalString(req, "sn"))))
            .build();
    }

    private static McpSchema.Tool tool(String name, String description, McpSchema.JsonSchema schema) {
        return McpSchema.Tool.builder()
            .name(name)
            .title(name)
            .description(description)
            .inputSchema(schema)
            .build();
    }

    private static McpSchema.JsonSchema emptySchema() {
        return new McpSchema.JsonSchema("object", Map.of(), List.of(), false, null, null);
    }

    private static McpSchema.JsonSchema limitSchema() {
        return new McpSchema.JsonSchema("object",
            Map.of("limit", Map.of("type", "integer", "description", "最多返回条数，默认 20，上限 100")),
            List.of(), false, null, null);
    }

    private static McpSchema.JsonSchema missionIdSchema() {
        return new McpSchema.JsonSchema("object",
            Map.of("missionId", Map.of("type", "integer", "description", "任务 ID")),
            List.of("missionId"), false, null, null);
    }

    private static McpSchema.JsonSchema deviceInspectSchema() {
        return new McpSchema.JsonSchema("object",
            Map.of(
                "deviceId", Map.of("type", "integer", "description", "设备 ID，与 sn 至少填一项"),
                "sn", Map.of("type", "string", "description", "设备序列号，与 deviceId 至少填一项")
            ),
            List.of(), false, null, null);
    }

    private static BiFunction<McpTransportContext, McpSchema.CallToolRequest, McpSchema.CallToolResult> wrap(
        ObjectMapper mapper,
        BiFunction<McpTransportContext, McpSchema.CallToolRequest, Object> fn
    ) {
        return (ctx, req) -> {
            try {
                Object data = fn.apply(ctx, req);
                return new McpSchema.CallToolResult(mapper.writeValueAsString(data), false);
            } catch (Exception e) {
                return new McpSchema.CallToolResult(e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage(), true);
            }
        };
    }

    private static int limit(McpSchema.CallToolRequest req) {
        Object v = arg(req, "limit");
        if (v instanceof Number n) {
            return n.intValue();
        }
        if (v instanceof String s) {
            try {
                return Integer.parseInt(s);
            } catch (NumberFormatException ignored) {
                return 20;
            }
        }
        return 20;
    }

    private static long missionId(McpSchema.CallToolRequest req) {
        Object v = arg(req, "missionId");
        if (v instanceof Number n) {
            return n.longValue();
        }
        if (v instanceof String s) {
            return Long.parseLong(s);
        }
        throw new IllegalArgumentException("missionId 必填");
    }

    private static Object arg(McpSchema.CallToolRequest req, String key) {
        Map<String, Object> args = req.arguments();
        return args == null ? null : args.get(key);
    }

    private static Long optionalLong(McpSchema.CallToolRequest req, String key) {
        Object v = arg(req, key);
        if (v == null || (v instanceof String s && s.isBlank())) {
            return null;
        }
        if (v instanceof Number n) {
            return n.longValue();
        }
        return Long.parseLong(String.valueOf(v));
    }

    private static String optionalString(McpSchema.CallToolRequest req, String key) {
        Object v = arg(req, key);
        if (v == null) {
            return null;
        }
        String s = String.valueOf(v).trim();
        return s.isEmpty() ? null : s;
    }
}
