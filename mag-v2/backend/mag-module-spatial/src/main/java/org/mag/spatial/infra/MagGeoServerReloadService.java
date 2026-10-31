package org.mag.spatial.infra;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

/**
 * GeoServer REST reload（移植 ruoyi-mag 同名服务，语义一致：
 * PostGIS 同步后触发图层配置重载；GeoServer 未启动不阻断同步）。
 *
 * @author mag-v2
 */
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "mag.spatial", name = "api-enabled", havingValue = "true", matchIfMissing = true)
public class MagGeoServerReloadService {

    @Value("${mag.stream.geoserver-base-url:http://127.0.0.1:8081/geoserver}")
    private String geoserverBaseUrl;

    @Value("${mag.stream.geoserver-admin-user:admin}")
    private String adminUser;

    /** 与 geoserver 容器 GEOSERVER_ADMIN_PASSWORD 同值（旧源码硬编码 geoserver123 已证 401） */
    @Value("${mag.stream.geoserver-admin-password:}")
    private String adminPassword;

    private final RestTemplate restTemplate;

    public void reload() {
        String base = geoserverBaseUrl;
        if (base == null || base.isBlank()) {
            return;
        }
        String url = base.replaceAll("/+$", "") + "/rest/reload";
        HttpHeaders headers = new HttpHeaders();
        headers.setBasicAuth(adminUser, adminPassword);
        try {
            restTemplate.exchange(url, HttpMethod.POST, new HttpEntity<>(headers), String.class);
        } catch (RuntimeException ignored) {
            // GeoServer 未启动时不阻断 PostGIS 同步
        }
    }
}
