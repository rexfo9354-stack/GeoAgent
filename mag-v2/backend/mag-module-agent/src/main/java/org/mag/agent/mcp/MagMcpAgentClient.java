package org.mag.agent.mcp;

import lombok.extern.slf4j.Slf4j;
import org.mag.common.core.exception.ServiceException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.RestTemplate;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 工作流 tool 节点访问 mag-agent-service 的 MCP 调用客户端。
 *
 * <p>不在本模块另建 MCP 连接：工具发现、连接池、server 侧白名单与预算都在 agent-service 内，
 * 这里只做一次受控 HTTP 转发（{@code POST /agent/v1/mcp/call}）。</p>
 */
@Slf4j
@Component
public class MagMcpAgentClient {

    private static final int MIN_TIMEOUT_MS = 1000;
    private static final int MAX_TIMEOUT_MS = 120000;

    @Value("${mag.agent.mcp.base-url:}")
    private String baseUrl;

    @Value("${mag.agent.mcp.connect-timeout-ms:2000}")
    private int connectTimeoutMs;

    @Value("${mag.agent.mcp.read-timeout-ms:60000}")
    private int readTimeoutMs;

    /**
     * 调用一次外部 MCP 工具。
     *
     * @param server    已登记的 MCP server 名
     * @param tool      工具名
     * @param arguments 已渲染好的参数
     * @param runId     运行标识（透传为 X-Mag-Run-Id，用于预算计数）
     * @param timeoutMs 节点级超时；{@code <=0} 时用全局配置
     */
    public Result call(String server, String tool, Map<String, Object> arguments, String runId, int timeoutMs) {
        if (baseUrl == null || baseUrl.isBlank()) {
            throw new ServiceException("MCP 代理未配置（mag.agent.mcp.base-url）");
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("server", server);
        body.put("tool", tool);
        body.put("arguments", arguments == null ? Map.of() : arguments);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (runId != null && !runId.isBlank()) {
            headers.set("X-Mag-Run-Id", runId);
        }
        String url = baseUrl.replaceAll("/$", "") + "/agent/v1/mcp/call";
        RestTemplate restTemplate = createRestTemplate(resolveTimeout(timeoutMs));
        try {
            ResponseEntity<Object> resp = restTemplate.exchange(
                url, HttpMethod.POST, new HttpEntity<>(body, headers), Object.class);
            Map<?, ?> envelope = resp.getBody() instanceof Map<?, ?> m ? m : null;
            if (envelope == null) {
                throw new ServiceException("MCP 调用返回空响应");
            }
            Object code = envelope.get("code");
            Object data = envelope.get("data");
            if (!(code instanceof Number) || ((Number) code).intValue() != 200) {
                Object msg = envelope.get("msg");
                throw new ServiceException(msg == null ? "MCP 调用失败" : msg.toString());
            }
            if (!(data instanceof Map<?, ?> d)) {
                throw new ServiceException("MCP 调用返回结构异常");
            }
            Object text = d.get("result");
            Object raw = d.get("raw");
            Object isError = d.get("isError");
            Object elapsed = d.get("elapsedMs");
            return new Result(
                text == null ? "" : text.toString(),
                raw,
                Boolean.TRUE.equals(isError),
                elapsed instanceof Number n ? n.longValue() : 0L);
        } catch (RestClientResponseException e) {
            log.warn("mcp call fail {}: {} {}", url, e.getStatusCode(), trim(e.getResponseBodyAsString(), 300));
            throw new ServiceException("MCP 调用失败: " + e.getStatusCode().value());
        } catch (ServiceException se) {
            throw se;
        } catch (Exception e) {
            log.warn("mcp call error {}: {}", url, e.getMessage());
            throw new ServiceException("MCP 调用失败: " + e.getMessage());
        }
    }

    private int resolveTimeout(int timeoutMs) {
        int t = timeoutMs > 0 ? timeoutMs : readTimeoutMs;
        return Math.max(MIN_TIMEOUT_MS, Math.min(t, MAX_TIMEOUT_MS));
    }

    // ---------- server 登记 / 同步（P2-4） ----------

    /** agent-service 当前登记的 server 状态（含静态 YAML 与运行时 DB 条目） */
    @SuppressWarnings("unchecked")
    public List<Map<String, Object>> servers() {
        Object data = exchange(HttpMethod.GET, "/agent/v1/mcp/servers", null, 15000);
        List<Map<String, Object>> out = new java.util.ArrayList<>();
        if (data instanceof List<?> list) {
            for (Object item : list) {
                if (item instanceof Map<?, ?> m) {
                    out.add((Map<String, Object>) m);
                }
            }
        }
        return out;
    }

    /** 登记 / 覆盖一台 server，返回最新连接状态 */
    @SuppressWarnings("unchecked")
    public Map<String, Object> upsertServer(Map<String, Object> server) {
        Object data = exchange(HttpMethod.PUT, "/agent/v1/mcp/servers", server, 30000);
        return data instanceof Map<?, ?> m ? (Map<String, Object>) m : Map.of();
    }

    /** 删除一台 server（按 name） */
    public void deleteServer(String name) {
        exchange(HttpMethod.DELETE, "/agent/v1/mcp/servers/" + encode(name), null, 10000);
    }

    /** 全量同步运行时列表（会清理已删除条目） */
    @SuppressWarnings("unchecked")
    public List<Map<String, Object>> syncServers(List<Map<String, Object>> servers) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("servers", servers);
        Object data = exchange(HttpMethod.POST, "/agent/v1/mcp/servers/sync", body, 60000);
        List<Map<String, Object>> out = new java.util.ArrayList<>();
        if (data instanceof List<?> list) {
            for (Object item : list) {
                if (item instanceof Map<?, ?> m) {
                    out.add((Map<String, Object>) m);
                }
            }
        }
        return out;
    }

    /** 强制重连并返回最新状态 */
    @SuppressWarnings("unchecked")
    public Map<String, Object> refreshServer(String name) {
        Object data = exchange(HttpMethod.POST, "/agent/v1/mcp/servers/" + encode(name) + "/refresh", null, 30000);
        return data instanceof Map<?, ?> m ? (Map<String, Object>) m : Map.of();
    }

    /**
     * 调用应用级对话（Function Calling 助手）：POST /agent/v1/chat。
     * appKey 非空时按 agent_app 白名单装配；为空则走默认本地助手。
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> chat(String appKey, String question, String runId, int timeoutMs) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("question", question == null ? "" : question);
        if (appKey != null && !appKey.isBlank()) {
            body.put("appKey", appKey.trim());
        }
        Object data = exchangeWithRunId(HttpMethod.POST, "/agent/v1/chat", body, resolveTimeout(timeoutMs), runId);
        return data instanceof Map<?, ?> m ? (Map<String, Object>) m : Map.of();
    }

    /**
     * 多智能体值班简报：POST /agent/v1/duty/briefing（并行采集 + AI 汇总）。
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> dutyBriefing(String question, Integer limit, String runId, int timeoutMs) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("question", question == null || question.isBlank() ? "值班简报" : question);
        if (limit != null && limit > 0) {
            body.put("limit", limit);
        }
        Object data = exchangeWithRunId(HttpMethod.POST, "/agent/v1/duty/briefing", body,
            resolveTimeout(timeoutMs), runId);
        return data instanceof Map<?, ?> m ? (Map<String, Object>) m : Map.of();
    }

    /**
     * 多智能体 Supervisor 编排：POST /agent/v1/multi/run（动态路由 + 汇总）。
     * 返回 answer / mode / trace / routedAgents / elapsedMs / degraded / runId。
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> supervisorRun(String question, String runId, int timeoutMs) {
        return supervisorRun(question, runId, timeoutMs, List.of());
    }

    /**
     * 多智能体 Supervisor 编排（自定义子智能体）：subAgents 由工作流 supervisor 节点子图解析而来。
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> supervisorRun(String question, String runId, int timeoutMs,
                                             List<Map<String, Object>> subAgents) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("question", question == null || question.isBlank() ? "请简要说明当前平台状态" : question);
        if (subAgents != null && !subAgents.isEmpty()) {
            body.put("subAgents", subAgents);
        }
        Object data = exchangeWithRunId(HttpMethod.POST, "/agent/v1/multi/run", body,
            resolveTimeout(timeoutMs), runId);
        return data instanceof Map<?, ?> m ? (Map<String, Object>) m : Map.of();
    }

    private static String encode(String name) {
        return java.net.URLEncoder.encode(name == null ? "" : name, java.nio.charset.StandardCharsets.UTF_8)
            .replace("+", "%20");
    }

    /** 统一解 {code,data,msg} 信封并返回 data */
    private Object exchange(HttpMethod method, String path, Object body, int timeoutMs) {
        return exchangeWithRunId(method, path, body, timeoutMs, null);
    }

    private Object exchangeWithRunId(HttpMethod method, String path, Object body, int timeoutMs, String runId) {
        if (baseUrl == null || baseUrl.isBlank()) {
            throw new ServiceException("MCP 代理未配置（mag.agent.mcp.base-url）");
        }
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (runId != null && !runId.isBlank()) {
            headers.set("X-Mag-Run-Id", runId);
        }
        String url = baseUrl.replaceAll("/$", "") + path;
        RestTemplate restTemplate = createRestTemplate(resolveTimeout(timeoutMs));
        try {
            ResponseEntity<Object> resp = restTemplate.exchange(
                url, method, new HttpEntity<>(body, headers), Object.class);
            Map<?, ?> envelope = resp.getBody() instanceof Map<?, ?> m ? m : null;
            if (envelope == null) {
                throw new ServiceException("Agent 服务返回空响应");
            }
            Object code = envelope.get("code");
            if (!(code instanceof Number) || ((Number) code).intValue() != 200) {
                Object msg = envelope.get("msg");
                throw new ServiceException(msg == null ? "Agent 服务调用失败" : msg.toString());
            }
            return envelope.get("data");
        } catch (RestClientResponseException e) {
            log.warn("agent call fail {}: {} {}", url, e.getStatusCode(), trim(e.getResponseBodyAsString(), 300));
            throw new ServiceException("Agent 服务调用失败: " + e.getStatusCode().value());
        } catch (ServiceException se) {
            throw se;
        } catch (Exception e) {
            log.warn("agent call error {}: {}", url, e.getMessage());
            throw new ServiceException("Agent 服务调用失败: " + e.getMessage());
        }
    }

    private RestTemplate createRestTemplate(int timeoutMs) {
        SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
        f.setConnectTimeout(Math.max(500, connectTimeoutMs));
        f.setReadTimeout(timeoutMs);
        return new RestTemplate(f);
    }

    private static String trim(String s, int max) {
        if (s == null) {
            return "";
        }
        return s.length() <= max ? s : s.substring(0, max);
    }

    /** 单次调用结果：text=文本回显，raw=结构化结果，error=MCP 侧 isError */
    public record Result(String text, Object raw, boolean error, long elapsedMs) {
    }
}
