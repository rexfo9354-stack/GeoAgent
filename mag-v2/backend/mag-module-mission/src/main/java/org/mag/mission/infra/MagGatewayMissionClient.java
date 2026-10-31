package org.mag.mission.infra;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.mag.common.core.StringUtils;
import org.mag.device.api.DeviceRef;
import org.mag.mission.entity.MagMission;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 任务下发 → device-gateway（阶段0：不再直读 device 表，SN 解析走设备查询接口；
 * HTTP 副作用彻底离开任务事务，由 {@link org.mag.mission.infra.MagMissionDispatchWorker}
 * 在事务外调用本客户端）。
 *
 * <p>与阶段0改造对齐：命令带 commandId 与过期时间；使用独立的
 * {@code mag.gw.dispatch-key}（任务下发密钥），不再复用网关回传密钥。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MagGatewayMissionClient {

    @Value("${mag.stream.gateway-base-url:http://127.0.0.1:8000}")
    private String gatewayBaseUrl;

    /** 任务下发密钥（platform→gateway 方向；未显式配置时回退旧聚合密钥，兼容既有 .env） */
    @Value("${mag.gw.dispatch-key:${mag.stream.gateway-key:}}")
    private String dispatchKey;

    private final RestTemplate restTemplate;

    /**
     * @return 网关是否接收（HTTP 2xx）。异常向上抛出，由投递器计重试。
     */
    public boolean dispatch(MagMission mission, DeviceRef device, String commandId) {
        if (mission == null) {
            return false;
        }
        String deviceSn = device != null ? device.sn() : null;
        if (StringUtils.isBlank(deviceSn)) {
            deviceSn = "demo-dev";
            log.warn("mission {} dispatch without device, fallback sn={}", mission.getCode(), deviceSn);
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("deviceId", deviceSn);
        body.put("missionId", mission.getCode());
        body.put("missionConfig", mission.getParamsSnapshot());
        body.put("commandId", commandId);
        body.put("timestamp", System.currentTimeMillis());
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("X-Mag-Gateway-Key", dispatchKey);
        String url = gatewayBaseUrl + "/api/mission/dispatch";
        restTemplate.postForEntity(url, new HttpEntity<>(body, headers), Map.class);
        log.info("gateway mission dispatch mission={} device={} commandId={}", mission.getCode(), deviceSn, commandId);
        return true;
    }
}
