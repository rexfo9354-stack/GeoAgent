package org.mag.agent.workflow.node.impl;

import org.mag.agent.workflow.node.WorkflowNodeExecutor;
import org.mag.common.core.exception.ServiceException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URI;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * HTTP 请求节点（生产约束）：
 * <ul>
 *   <li>仅允许 http/https，且 host 必须命中 {@code mag.workflow.http.allowed-hosts} 白名单（精确或子域）；</li>
 *   <li>默认拒绝 loopback / 元数据地址，除非显式写入白名单；</li>
 *   <li>禁用自动跟随重定向，防止用 302 绕过白名单（SSRF）；</li>
 *   <li>响应体超长截断，避免把大文件拖进工作流内存。</li>
 * </ul>
 * 输出：status、body、json（可解析时）。
 */
@Component
public class HttpNodeExecutor implements WorkflowNodeExecutor {

    private static final int MAX_RESPONSE_CHARS = 512 * 1024;

    @Value("${mag.workflow.http.allowed-hosts:}")
    private String allowedHostsRaw;

    private final RestTemplate restTemplate;

    public HttpNodeExecutor(@Value("${mag.workflow.http.timeout-ms:15000}") int timeoutMs) {
        this.restTemplate = createRestTemplate(Math.max(1000, Math.min(timeoutMs, 60000)));
    }

    @Override
    public String type() {
        return "http";
    }

    @Override
    public NodeResult execute(NodeContext ctx) {
        List<String> allow = allowList();
        if (allow.isEmpty()) {
            throw new ServiceException("HTTP 节点未启用：mag.workflow.http.allowed-hosts 为空");
        }
        String url = ctx.vars().render(ctx.text("url")).trim();
        if (url.isBlank()) {
            throw new ServiceException("HTTP 节点 url 不能为空");
        }
        URI uri = parse(url, allow);

        String method = ctx.text("method").isBlank() ? "GET" : ctx.text("method").toUpperCase(Locale.ROOT);
        HttpMethod httpMethod = HttpMethod.valueOf(method);

        HttpHeaders headers = new HttpHeaders();
        org.mag.agent.workflow.WorkflowVariables vars = ctx.vars();
        if (ctx.node("headers") != null && ctx.node("headers").isObject()) {
            ctx.node("headers").fields().forEachRemaining(e ->
                headers.add(e.getKey(), vars.render(e.getValue().asText(""))));
        }
        Object body = null;
        String rawBody = ctx.text("body");
        if (!rawBody.isBlank() && httpMethod != HttpMethod.GET && httpMethod != HttpMethod.HEAD) {
            String rendered = vars.render(rawBody);
            body = rendered;
            if (!headers.containsKey(HttpHeaders.CONTENT_TYPE)) {
                headers.setContentType(MediaType.APPLICATION_JSON);
            }
        }

        ResponseEntity<String> resp;
        try {
            resp = restTemplate.exchange(uri, httpMethod, new HttpEntity<>(body, headers), String.class);
        } catch (Exception e) {
            throw new ServiceException("HTTP 请求失败: " + e.getMessage());
        }

        String respBody = resp.getBody() == null ? "" : resp.getBody();
        boolean truncated = respBody.length() > MAX_RESPONSE_CHARS;
        if (truncated) {
            respBody = respBody.substring(0, MAX_RESPONSE_CHARS);
        }
        Object json = null;
        String contentType = String.valueOf(resp.getHeaders().getFirst(HttpHeaders.CONTENT_TYPE));
        if (contentType.contains("json") || respBody.trim().startsWith("{") || respBody.trim().startsWith("[")) {
            json = parseJson(respBody);
        }

        Map<String, Object> outputs = new LinkedHashMap<>();
        outputs.put("status", resp.getStatusCode().value());
        outputs.put("body", respBody);
        outputs.put("json", json);
        outputs.put("truncated", truncated);

        Map<String, Object> trace = new LinkedHashMap<>();
        trace.put("method", method);
        trace.put("url", uri.toString());
        trace.put("status", resp.getStatusCode().value());
        trace.put("truncated", truncated);
        return new NodeResult(outputs, null, trace);
    }

    private URI parse(String url, List<String> allow) {
        URI uri;
        try {
            uri = URI.create(url);
        } catch (Exception e) {
            throw new ServiceException("HTTP 节点 url 不合法: " + url);
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!"http".equals(scheme) && !"https".equals(scheme)) {
            throw new ServiceException("HTTP 节点仅支持 http/https: " + url);
        }
        if (uri.getHost() == null || uri.getHost().isBlank()) {
            throw new ServiceException("HTTP 节点 url 缺少主机名: " + url);
        }
        if (uri.getUserInfo() != null) {
            throw new ServiceException("HTTP 节点 url 不允许携带用户信息");
        }
        String host = uri.getHost().toLowerCase(Locale.ROOT);
        boolean matched = allow.stream().anyMatch(a -> host.equals(a) || host.endsWith("." + a));
        if (!matched) {
            throw new ServiceException("HTTP 节点目标主机不在白名单: " + host
                + "（允许: " + String.join(",", allow) + "）");
        }
        return uri;
    }

    private List<String> allowList() {
        if (allowedHostsRaw == null || allowedHostsRaw.isBlank()) {
            return List.of();
        }
        return Arrays.stream(allowedHostsRaw.split("[,\\s]+"))
            .map(s -> s.trim().toLowerCase(Locale.ROOT))
            .filter(s -> !s.isEmpty())
            .toList();
    }

    private Object parseJson(String body) {
        try {
            return new com.fasterxml.jackson.databind.ObjectMapper().readValue(body, Object.class);
        } catch (Exception e) {
            return null;
        }
    }

    private static RestTemplate createRestTemplate(int timeoutMs) {
        SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory() {
            @Override
            protected void prepareConnection(HttpURLConnection connection, String httpMethod) throws IOException {
                super.prepareConnection(connection, httpMethod);
                // 禁止 302 自动跳转，避免绕过域名白名单
                connection.setInstanceFollowRedirects(false);
            }
        };
        f.setConnectTimeout(5000);
        f.setReadTimeout(timeoutMs);
        return new RestTemplate(f);
    }
}
