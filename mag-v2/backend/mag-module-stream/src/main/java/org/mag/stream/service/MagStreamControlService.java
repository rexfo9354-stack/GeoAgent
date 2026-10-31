package org.mag.stream.service;

import lombok.RequiredArgsConstructor;
import org.mag.common.core.StringUtils;
import org.mag.stream.model.MagControlResult;
import org.mag.stream.model.MagControlStatus;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "mag.stream", name = "api-enabled", havingValue = "true", matchIfMissing = true)
public class MagStreamControlService {

    @Value("${mag.stream.gateway-base-url:http://127.0.0.1:8000}")
    private String gatewayBaseUrl;

    private final MagControlAuditService auditService;
    /** 阶段0：统一超时 HTTP 客户端 + 任务下发密钥（platform→gateway 方向） */
    private final RestTemplate restTemplate;

    @Value("${mag.gw.dispatch-key:${mag.stream.gateway-key:}}")
    private String dispatchKey;

    public MagControlResult submit(String deviceId, String pointCode, Object value, String operator, String bizNo) {
        long start = System.currentTimeMillis();
        if (StringUtils.isBlank(operator)) {
            return fail(deviceId, pointCode, bizNo, "operator required", start);
        }
        if (StringUtils.isBlank(bizNo)) {
            bizNo = UUID.randomUUID().toString().replace("-", "");
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("deviceId", deviceId);
        body.put("pointCode", pointCode);
        body.put("value", value);
        body.put("operator", operator);
        body.put("bizNo", bizNo);
        String url = gatewayBaseUrl + "/api/control";
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            if (StringUtils.isNotBlank(dispatchKey)) {
                headers.set("X-Mag-Gateway-Key", dispatchKey);
            }
            restTemplate.postForEntity(url, new HttpEntity<>(body, headers), Map.class);
            MagControlResult ok = new MagControlResult();
            ok.setBizNo(bizNo);
            ok.setDeviceId(deviceId);
            ok.setPointCode(pointCode);
            ok.setStatus(MagControlStatus.PUBLISHED);
            ok.setMessage("gateway mqtt published");
            ok.setElapsedMs(System.currentTimeMillis() - start);
            auditService.record(ok, operator);
            return ok;
        } catch (RuntimeException e) {
            MagControlResult r = fail(deviceId, pointCode, bizNo, e.getMessage(), start);
            auditService.record(r, operator);
            return r;
        }
    }

    private MagControlResult fail(String deviceId, String pointCode, String bizNo, String msg, long start) {
        MagControlResult r = new MagControlResult();
        r.setBizNo(bizNo);
        r.setDeviceId(deviceId);
        r.setPointCode(pointCode);
        r.setStatus(MagControlStatus.FAILED);
        r.setMessage(msg);
        r.setElapsedMs(System.currentTimeMillis() - start);
        return r;
    }
}
