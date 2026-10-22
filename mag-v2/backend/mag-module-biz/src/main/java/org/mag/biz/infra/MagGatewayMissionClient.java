package org.mag.biz.infra;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.mag.common.core.StringUtils;
import org.mag.domain.entity.MagDevice;
import org.mag.domain.entity.MagMission;
import org.mag.domain.mapper.MagDeviceMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 任务分发 → device-gateway（移植 ruoyi-mag MagGatewayMissionClient）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MagGatewayMissionClient {

    @Value("${mag.stream.gateway-base-url:http://127.0.0.1:8000}")
    private String gatewayBaseUrl;

    @Value("${mag.stream.gateway-key:}")
    private String gatewayKey;

    private final MagDeviceMapper deviceMapper;
    private final RestTemplate restTemplate = new RestTemplate();

    public void dispatch(MagMission mission, Long deviceId) {
        if (mission == null) {
            return;
        }
        String deviceSn = resolveDeviceSn(deviceId);
        if (StringUtils.isBlank(deviceSn)) {
            deviceSn = "demo-dev";
            log.warn("mission {} dispatch without device, fallback sn={}", mission.getCode(), deviceSn);
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("deviceId", deviceSn);
        body.put("missionId", mission.getCode());
        body.put("missionConfig", mission.getParamsSnapshot());
        body.put("timestamp", System.currentTimeMillis());
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("X-Mag-Gateway-Key", gatewayKey);
        String url = gatewayBaseUrl + "/api/mission/dispatch";
        restTemplate.postForEntity(url, new HttpEntity<>(body, headers), Map.class);
        log.info("gateway mission dispatch mission={} device={}", mission.getCode(), deviceSn);
    }

    private String resolveDeviceSn(Long deviceId) {
        if (deviceId == null) {
            return null;
        }
        MagDevice d = deviceMapper.selectScopedById(deviceId);
        return d == null ? null : d.getSn();
    }
}
