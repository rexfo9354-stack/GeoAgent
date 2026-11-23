package org.mag.agentsvc.client;

import lombok.RequiredArgsConstructor;
import org.mag.agentsvc.knowledge.MagAgentRequestContext;
import org.mag.agentsvc.retry.MagRetryExecutor;
import org.mag.common.core.exception.ServiceException;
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

import java.util.List;
import java.util.Map;

/**
 * 调用 mag-server 工具面；仅携带 X-Mag-Agent-Key。
 * 瞬态 HTTP/网络失败经 {@link MagRetryExecutor} 退避重试（业务码非 200 不重试）。
 */
@Component
@RequiredArgsConstructor
public class MagPlatformToolClient {

    private final RestTemplate agentRestTemplate;
    private final MagRetryExecutor retry;

    @Value("${mag.agent.platform-base-url:http://127.0.0.1:8083}")
    private String platformBaseUrl;

    @Value("${mag.agent.tool-key:}")
    private String toolKey;

    public Map<String, Object> catalog() {
        return get("/mag/agent/tools/catalog", new ParameterizedTypeReference<>() {});
    }

    public List<Map<String, Object>> listDevices(int limit) {
        String path = UriComponentsBuilder.fromPath("/mag/agent/tools/devices")
            .queryParam("limit", limit).toUriString();
        return get(path, new ParameterizedTypeReference<>() {});
    }

    public List<Map<String, Object>> listMissions(int limit) {
        String path = UriComponentsBuilder.fromPath("/mag/agent/tools/missions")
            .queryParam("limit", limit).toUriString();
        return get(path, new ParameterizedTypeReference<>() {});
    }

    public Map<String, Object> getMission(Long id) {
        return get("/mag/agent/tools/missions/" + id, new ParameterizedTypeReference<>() {});
    }

    public Map<String, Object> inspectDevice(Long deviceId, String sn) {
        UriComponentsBuilder builder = UriComponentsBuilder.fromPath("/mag/agent/tools/device-inspect");
        if (deviceId != null) {
            builder.queryParam("deviceId", deviceId);
        }
        if (sn != null && !sn.isBlank()) {
            builder.queryParam("sn", sn);
        }
        return get(builder.toUriString(), new ParameterizedTypeReference<>() {});
    }

    public List<Map<String, Object>> querySpatial(Long objectId, String keyword, int limit) {
        UriComponentsBuilder builder = UriComponentsBuilder.fromPath("/mag/agent/tools/spatial")
            .queryParam("limit", limit);
        if (objectId != null) {
            builder.queryParam("objectId", objectId);
        }
        if (keyword != null && !keyword.isBlank()) {
            builder.queryParam("keyword", keyword);
        }
        return get(builder.toUriString(), new ParameterizedTypeReference<>() {});
    }

    public Map<String, Object> prepareDispatch(Long missionId) {
        return post("/mag/agent/tools/missions/" + missionId + "/dispatch/prepare", null,
            new ParameterizedTypeReference<>() {});
    }

    public Map<String, Object> executeDispatch(String confirmId, boolean confirmed) {
        return post("/mag/agent/tools/missions/dispatch/execute",
            Map.of("confirmId", confirmId, "confirmed", confirmed),
            new ParameterizedTypeReference<>() {});
    }

    public Map<String, Object> chat(String question) {
        return post("/mag/agent/tools/chat", Map.of("question", question == null ? "" : question),
            new ParameterizedTypeReference<>() {});
    }

    /** 阶段7：活动告警（值班简报告警采集器用） */
    public List<Map<String, Object>> listAlarms(int limit) {
        String path = UriComponentsBuilder.fromPath("/mag/agent/tools/alarms")
            .queryParam("limit", limit).toUriString();
        return get(path, new ParameterizedTypeReference<>() {});
    }

    /** 阶段7：运营 KPI 快照（值班简报 KPI 采集器用） */
    public Map<String, Object> kpiSnapshot() {
        return get("/mag/agent/tools/kpi", new ParameterizedTypeReference<>() {});
    }

    private <T> T get(String path, ParameterizedTypeReference<Map<String, Object>> type) {
        ensureKey();
        return retry.call(MagRetryExecutor.Kind.TOOL, "GET " + path, () -> {
            ResponseEntity<Map<String, Object>> resp = agentRestTemplate.exchange(
                platformBaseUrl + path, HttpMethod.GET, new HttpEntity<>(headers()), type);
            return unwrap(resp.getBody());
        });
    }

    private <T> T post(String path, Object body, ParameterizedTypeReference<Map<String, Object>> type) {
        ensureKey();
        return retry.call(MagRetryExecutor.Kind.TOOL, "POST " + path, () -> {
            HttpHeaders h = headers();
            h.setContentType(MediaType.APPLICATION_JSON);
            ResponseEntity<Map<String, Object>> resp = agentRestTemplate.exchange(
                platformBaseUrl + path, HttpMethod.POST, new HttpEntity<>(body, h), type);
            return unwrap(resp.getBody());
        });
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
        MagAgentRequestContext.Ctx ctx = MagAgentRequestContext.get();
        if (ctx != null && ctx.tenantId() != null && ctx.tenantId() > 0) {
            h.set("X-Mag-Tenant-Id", String.valueOf(ctx.tenantId()));
        }
        return h;
    }

    private void ensureKey() {
        if (toolKey == null || toolKey.isBlank()) {
            throw new ServiceException("MAG_AGENT_TOOL_KEY 未配置");
        }
    }
}
