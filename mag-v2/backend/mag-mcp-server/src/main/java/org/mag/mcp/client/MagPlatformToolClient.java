package org.mag.mcp.client;

import org.mag.common.core.exception.ServiceException;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 调用 mag-server 工具面；仅携带 X-Mag-Agent-Key。不封装 dispatch.execute。
 */
@Component
public class MagPlatformToolClient {

    private final RestTemplate restTemplate;

    @Value("${mag.agent.platform-base-url:http://127.0.0.1:8083}")
    private String platformBaseUrl;

    @Value("${mag.agent.tool-key:}")
    private String toolKey;

    public MagPlatformToolClient(@Qualifier("mcpPlatformRestTemplate") RestTemplate restTemplate) {
        this.restTemplate = restTemplate;
    }

    public List<Map<String, Object>> listDevices(int limit) {
        String path = UriComponentsBuilder.fromPath("/mag/agent/tools/devices")
            .queryParam("limit", limit).toUriString();
        return get(path);
    }

    public List<Map<String, Object>> listMissions(int limit) {
        String path = UriComponentsBuilder.fromPath("/mag/agent/tools/missions")
            .queryParam("limit", limit).toUriString();
        return get(path);
    }

    public Map<String, Object> getMission(long id) {
        return get("/mag/agent/tools/missions/" + id);
    }

    public Map<String, Object> kpiSnapshot() {
        return get("/mag/agent/tools/kpi");
    }

    public List<Map<String, Object>> listOpenAlarms(int limit) {
        String path = UriComponentsBuilder.fromPath("/mag/agent/tools/alarms")
            .queryParam("limit", limit).toUriString();
        return get(path);
    }

    public Map<String, Object> prepareDispatch(long missionId) {
        return post("/mag/agent/tools/missions/" + missionId + "/dispatch/prepare", Map.of());
    }

    public Map<String, Object> dutyBriefing(int limit) {
        String path = UriComponentsBuilder.fromPath("/mag/agent/tools/duty-briefing")
            .queryParam("limit", limit).toUriString();
        return get(path);
    }

    public Map<String, Object> deviceInspect(Long deviceId, String sn) {
        UriComponentsBuilder b = UriComponentsBuilder.fromPath("/mag/agent/tools/device-inspect");
        if (deviceId != null) {
            b.queryParam("deviceId", deviceId);
        }
        if (sn != null && !sn.isBlank()) {
            b.queryParam("sn", sn);
        }
        return get(b.toUriString());
    }

    /** 已发布工作流目录（每项含 workflowKey/name/description/inputSchema） */
    public List<Map<String, Object>> listWorkflows() {
        return get("/mag/agent/tools/workflows");
    }

    /** 执行已发布工作流 */
    public Map<String, Object> runWorkflow(String workflowKey, Map<String, Object> inputs) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("workflowKey", workflowKey);
        body.put("inputs", inputs == null ? Map.of() : inputs);
        return post("/mag/agent/tools/workflows/run", body);
    }

    @SuppressWarnings("unchecked")
    private <T> T get(String path) {
        ensureKey();
        ResponseEntity<Map<String, Object>> resp = restTemplate.exchange(
            platformBaseUrl + path, HttpMethod.GET, new HttpEntity<>(headers()),
            new ParameterizedTypeReference<>() {});
        return unwrap(resp.getBody());
    }

    @SuppressWarnings("unchecked")
    private <T> T post(String path, Object body) {
        ensureKey();
        HttpHeaders h = headers();
        h.setContentType(MediaType.APPLICATION_JSON);
        ResponseEntity<Map<String, Object>> resp = restTemplate.exchange(
            platformBaseUrl + path, HttpMethod.POST, new HttpEntity<>(body, h),
            new ParameterizedTypeReference<>() {});
        return unwrap(resp.getBody());
    }

    @SuppressWarnings("unchecked")
    private static <T> T unwrap(Map<String, Object> body) {
        if (body == null) {
            throw new ServiceException("empty platform response");
        }
        Object code = body.get("code");
        if (code instanceof Number n && n.intValue() != 200) {
            throw new ServiceException(String.valueOf(body.getOrDefault("msg", "platform error")));
        }
        return (T) body.get("data");
    }

    private HttpHeaders headers() {
        HttpHeaders h = new HttpHeaders();
        h.set("X-Mag-Agent-Key", toolKey);
        return h;
    }

    private void ensureKey() {
        if (toolKey == null || toolKey.isBlank()) {
            throw new ServiceException("MAG_AGENT_TOOL_KEY 未配置");
        }
    }
}
