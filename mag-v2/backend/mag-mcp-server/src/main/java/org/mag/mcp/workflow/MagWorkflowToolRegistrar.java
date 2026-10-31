package org.mag.mcp.workflow;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.modelcontextprotocol.server.McpStatelessServerFeatures;
import io.modelcontextprotocol.server.McpStatelessSyncServer;
import io.modelcontextprotocol.spec.McpSchema;
import lombok.extern.slf4j.Slf4j;
import org.mag.mcp.client.MagPlatformToolClient;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 按平台「已发布工作流目录」动态注册 MCP 工具：工具名 workflow_<key>，参数透传 inputSchema。
 * 启动时拉一次，之后定时增量对齐（新增/删除/变更），发布后无需重启。
 */
@Slf4j
@Component
public class MagWorkflowToolRegistrar {

    private final MagPlatformToolClient platform;
    private final McpStatelessSyncServer server;
    private final ObjectMapper objectMapper;

    /** toolName -> 目录签名（用于识别描述 / inputSchema 变更） */
    private final Map<String, String> signatures = new ConcurrentHashMap<>();

    public MagWorkflowToolRegistrar(
        MagPlatformToolClient platform,
        @Qualifier("magWorkflowMcpServer") McpStatelessSyncServer server,
        ObjectMapper objectMapper
    ) {
        this.platform = platform;
        this.server = server;
        this.objectMapper = objectMapper;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onReady() {
        refresh();
    }

    @Scheduled(fixedDelayString = "${mag.agent.workflow-mcp.refresh-ms:60000}")
    public void scheduled() {
        refresh();
    }

    /** 拉取目录并与已注册工具对齐 */
    public synchronized Map<String, Object> refresh() {
        Map<String, Object> result = new LinkedHashMap<>();
        List<Map<String, Object>> catalog;
        try {
            catalog = platform.listWorkflows();
        } catch (Exception e) {
            log.warn("load workflow catalog fail: {}", e.getMessage());
            result.put("ok", false);
            result.put("error", e.getMessage());
            return result;
        }

        Map<String, Map<String, Object>> desired = new LinkedHashMap<>();
        for (Map<String, Object> item : catalog == null ? List.<Map<String, Object>>of() : catalog) {
            String key = str(item.get("workflowKey"));
            if (key.isBlank()) {
                continue;
            }
            String name = toolName(key);
            if (desired.containsKey(name)) {
                log.warn("workflow tool name collision: {} -> {}", name, key);
                continue;
            }
            desired.put(name, item);
        }

        for (String name : new ArrayList<>(signatures.keySet())) {
            if (!desired.containsKey(name)) {
                server.removeTool(name);
                signatures.remove(name);
                log.info("workflow tool removed: {}", name);
            }
        }

        int added = 0;
        for (Map.Entry<String, Map<String, Object>> e : desired.entrySet()) {
            String name = e.getKey();
            Map<String, Object> item = e.getValue();
            String sig = signature(item);
            if (sig.equals(signatures.get(name))) {
                continue;
            }
            if (signatures.containsKey(name)) {
                server.removeTool(name);
            }
            server.addTool(specification(name, item));
            signatures.put(name, sig);
            added++;
        }

        result.put("ok", true);
        result.put("tools", signatures.size());
        result.put("added", added);
        result.put("names", new ArrayList<>(signatures.keySet()));
        return result;
    }

    private McpStatelessServerFeatures.SyncToolSpecification specification(String name, Map<String, Object> item) {
        String workflowKey = str(item.get("workflowKey"));
        String title = str(item.get("name"));
        String desc = str(item.get("description"));
        String description = (title.isBlank() ? workflowKey : title)
            + (desc.isBlank() ? "" : "：" + desc)
            + "（平台已发布工作流）";
        McpSchema.Tool tool = McpSchema.Tool.builder()
            .name(name)
            .title(title.isBlank() ? name : title)
            .description(description)
            .inputSchema(jsonSchema(item.get("inputSchema")))
            .build();
        return new McpStatelessServerFeatures.SyncToolSpecification(tool, (ctx, req) -> {
            try {
                Map<String, Object> args = req.arguments() == null ? Map.of() : req.arguments();
                Object data = platform.runWorkflow(workflowKey, args);
                return new McpSchema.CallToolResult(objectMapper.writeValueAsString(data), false);
            } catch (Exception ex) {
                String msg = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
                return new McpSchema.CallToolResult(msg, true);
            }
        });
    }

    private static McpSchema.JsonSchema jsonSchema(Object raw) {
        Map<String, Object> schema = raw instanceof Map<?, ?> m ? copy(m) : Map.of();
        String type = String.valueOf(schema.getOrDefault("type", "object"));
        Map<String, Object> properties = schema.get("properties") instanceof Map<?, ?> p ? copy(p) : Map.of();
        List<String> required = new ArrayList<>();
        if (schema.get("required") instanceof List<?> list) {
            for (Object o : list) {
                required.add(String.valueOf(o));
            }
        }
        return new McpSchema.JsonSchema(type, properties, required, false, null, null);
    }

    private String signature(Map<String, Object> item) {
        try {
            return str(item.get("workflowKey")) + "|" + str(item.get("name")) + "|"
                + str(item.get("description")) + "|" + objectMapper.writeValueAsString(item.get("inputSchema"));
        } catch (Exception e) {
            return str(item.get("workflowKey"));
        }
    }

    /** 工作流 key → MCP 工具名（仅保留字母数字下划线短横，最长 64） */
    static String toolName(String workflowKey) {
        String s = workflowKey.replaceAll("[^A-Za-z0-9_-]", "_");
        if (s.length() > 55) {
            s = s.substring(0, 55);
        }
        return "workflow_" + s;
    }

    private static Map<String, Object> copy(Map<?, ?> m) {
        Map<String, Object> out = new LinkedHashMap<>();
        m.forEach((k, v) -> out.put(String.valueOf(k), v));
        return out;
    }

    private static String str(Object v) {
        return v == null ? "" : String.valueOf(v);
    }
}
