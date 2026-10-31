package org.mag.stream.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 设备网关指标代理（移植自旧栈 {@code org.dromara.mag.gateway.MagGatewayProxyService}，
 * 逐语义对齐：GET {gatewayBaseUrl}/api/monitor/metrics，失败不抛出而是回
 * {@code reachable=false} 信封）。
 *
 * <p>gatewayBaseUrl 取旧栈 {@code MagStreamProperties.gatewayBaseUrl} 默认常量
 * {@code http://127.0.0.1:8000}（设备遥测网关既有部署，端口/绑定不变）。</p>
 *
 * @author mag-v2
 */
@Slf4j
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "mag.stream", name = "api-enabled", havingValue = "true", matchIfMissing = true)
public class MagGatewayMetricsProxyService {

    /** 旧栈 MagStreamProperties.gatewayBaseUrl 默认值（quirk 对齐）。 */
    private static final String GATEWAY_BASE_URL = "http://127.0.0.1:8000";

    private final RestTemplate restTemplate;

    @SuppressWarnings("unchecked")
    public Map<String, Object> fetchGatewayMetrics() {
        String base = GATEWAY_BASE_URL;
        if (base == null || base.isBlank()) {
            return Map.of("reachable", false, "reason", "gatewayBaseUrl 未配置");
        }
        String url = base.replaceAll("/$", "") + "/api/monitor/metrics";
        try {
            Map<String, Object> raw = restTemplate.getForObject(url, Map.class);
            Map<String, Object> vo = new LinkedHashMap<>();
            vo.put("reachable", true);
            vo.put("url", url);
            if (raw != null) {
                vo.putAll(raw);
            }
            return vo;
        } catch (RuntimeException e) {
            log.debug("gateway metrics proxy failed: {}", e.getMessage());
            Map<String, Object> vo = new LinkedHashMap<>();
            vo.put("reachable", false);
            vo.put("url", url);
            vo.put("reason", e.getMessage());
            return vo;
        }
    }
}
