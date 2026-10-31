package org.mag.agentsvc.mcp;

import lombok.extern.slf4j.Slf4j;
import org.mag.agentsvc.knowledge.MagAgentRequestContext;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * MCP / 工具调用统一审计面：结构化日志 + 进程内环形缓冲（供诊断接口拉取）。
 * 不落本地库（agent-service 无 DB）；关键字段进日志，可由集中日志检索。
 */
@Slf4j
public final class MagMcpCallAudit {

    private static final int CAPACITY = 500;
    private static final CopyOnWriteArrayList<Map<String, Object>> RING = new CopyOnWriteArrayList<>();

    private MagMcpCallAudit() {}

    public static void record(String server, String tool, boolean ok, long elapsedMs, String error) {
        MagAgentRequestContext.Ctx ctx = MagAgentRequestContext.get();
        Map<String, Object> e = new LinkedHashMap<>();
        e.put("ts", System.currentTimeMillis());
        e.put("server", server);
        e.put("tool", tool);
        e.put("ok", ok);
        e.put("elapsedMs", elapsedMs);
        if (error != null && !error.isBlank()) {
            e.put("error", error.length() > 300 ? error.substring(0, 300) : error);
        }
        if (ctx != null) {
            e.put("runId", ctx.runId());
            e.put("appKey", ctx.appKey());
            e.put("tenantId", ctx.tenantId());
        }
        if (ok) {
            log.info("mcp.audit ok server={} tool={} ms={} runId={}",
                server, tool, elapsedMs, ctx == null ? null : ctx.runId());
        } else {
            log.warn("mcp.audit fail server={} tool={} ms={} err={} runId={}",
                server, tool, elapsedMs, error, ctx == null ? null : ctx.runId());
        }
        RING.add(e);
        while (RING.size() > CAPACITY) {
            RING.remove(0);
        }
    }

    /** 最近调用（新→旧），最多 limit 条 */
    public static List<Map<String, Object>> recent(int limit) {
        int n = Math.max(1, Math.min(limit, CAPACITY));
        List<Map<String, Object>> all = new ArrayList<>(RING);
        if (all.size() <= n) {
            java.util.Collections.reverse(all);
            return all;
        }
        List<Map<String, Object>> slice = all.subList(all.size() - n, all.size());
        List<Map<String, Object>> out = new ArrayList<>(slice);
        java.util.Collections.reverse(out);
        return out;
    }
}
