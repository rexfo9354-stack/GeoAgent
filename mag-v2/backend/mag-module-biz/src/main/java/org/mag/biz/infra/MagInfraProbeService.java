package org.mag.biz.infra;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.mag.remote.DomainReadClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 基础设施探活卡片（移植 ruoyi-mag MagInfraProbeService 语义，5 卡契约不变：
 * name/type/host/status/records）。
 *
 * <p>v2 适配：TDengine / Kafka 不引入（设计 §1.5），对应卡片输出与旧系统关闭态
 * （tdengine-enabled=false / bus=memory）逐字段一致。PostGIS 已接入（旁路副本），
 * postgis-enabled=true 时探活输出与旧系统启用态逐字段一致
 * （同名同键 mag.stream.postgis-* 配置，host 取同一配置串）。</p>
 *
 * @author mag-v2
 */
@Service
@RequiredArgsConstructor
public class MagInfraProbeService {

    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;
    private final DomainReadClient reads;

    @Value("${mag.spatial.base-url:http://127.0.0.1:8094}")
    private String spatialBaseUrl;

    @Value("${mag.stream.gateway-base-url:http://127.0.0.1:8000}")
    private String gatewayBaseUrl;

    @Value("${mag.stream.geoserver-base-url:http://127.0.0.1:8081/geoserver}")
    private String geoserverBaseUrl;

    @Value("${mag.stream.postgis-enabled:false}")
    private boolean postgisEnabled;

    @Value("${mag.stream.postgis-jdbc-url:jdbc:postgresql://127.0.0.1:5433/mag_gis}")
    private String postgisJdbcUrl;

    public List<Map<String, Object>> datasourceCards() {
        return List.of(
            probeTdengine(),
            probePostgis(),
            probeGeoserver(),
            probeKafka(),
            probeGateway()
        );
    }

    private Map<String, Object> probeTdengine() {
        Map<String, Object> m = card("TDengine 时序库", "timeseries", "http://127.0.0.1:6041");
        m.put("status", "offline");
        m.put("records", "未启用");
        return m;
    }

    private Map<String, Object> probePostgis() {
        Map<String, Object> m = card("PostGIS 空间库", "spatial", postgisJdbcUrl);
        if (!postgisEnabled) {
            m.put("status", "offline");
            m.put("records", "未启用");
            return m;
        }
        try {
            JsonNode probe = reads.one("spatial", "probePostgis", java.util.Map.of());
            if (probe == null || !probe.path("ok").asBoolean(false)) {
                m.put("status", "degraded");
                m.put("records", probe == null ? "数据源未装配" : probe.path("message").asText("数据源未装配"));
                return m;
            }
            int sample = probe.path("sample").asInt(0);
            m.put("status", "online");
            String records = sample + "+ features · PostGIS";
            Map<String, Object> st = remoteSyncStatus();
            if (st != null) {
                Object stStatus = st.get("status");
                if ("error".equals(stStatus)) {
                    m.put("status", "degraded");
                    records = records + " · 最近同步失败: " + st.get("message");
                } else if ("never".equals(stStatus)) {
                    records = records + " · 尚未执行 MySQL→PostGIS 同步";
                } else if ("ok".equals(stStatus)) {
                    records = records + " · 最近同步 " + st.get("at");
                }
            }
            m.put("records", records);
        } catch (RuntimeException e) {
            m.put("status", "degraded");
            m.put("records", e.getMessage());
        }
        return m;
    }

    /** 同步状态在空间进程的内存里。探活页把当前登录态转过去读。 */
    private Map<String, Object> remoteSyncStatus() {
        try {
            HttpHeaders headers = new HttpHeaders();
            if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs) {
                String auth = attrs.getRequest().getHeader(HttpHeaders.AUTHORIZATION);
                if (auth != null && !auth.isBlank()) {
                    headers.set(HttpHeaders.AUTHORIZATION, auth);
                }
            }
            String base = spatialBaseUrl.endsWith("/")
                ? spatialBaseUrl.substring(0, spatialBaseUrl.length() - 1)
                : spatialBaseUrl;
            ResponseEntity<String> response = restTemplate.exchange(
                base + "/mag/infra/postgis/sync-status",
                HttpMethod.GET,
                new HttpEntity<>(headers),
                String.class);
            JsonNode root = objectMapper.readTree(response.getBody() == null ? "" : response.getBody());
            if (root.path("code").asInt(500) != 200 || !root.path("data").isObject()) {
                return null;
            }
            Map<String, Object> out = new LinkedHashMap<>();
            root.path("data").fields().forEachRemaining(entry -> {
                JsonNode value = entry.getValue();
                out.put(entry.getKey(), value.isNull() ? null : value.asText());
            });
            return out;
        } catch (RestClientException | java.io.IOException ex) {
            return null;
        }
    }

    private Map<String, Object> probeGeoserver() {
        String base = geoserverBaseUrl;
        Map<String, Object> m = card("GeoServer OGC", "geoserver", base != null ? base : "http://127.0.0.1:8081/geoserver");
        try {
            String url = (base != null ? base : "http://127.0.0.1:8081/geoserver")
                + "/wms?service=WMS&version=1.3.0&request=GetCapabilities";
            String body = restTemplate.getForObject(url, String.class);
            boolean okLayers = body != null && body.contains("mag:coverage") && body.contains("mag:spatial");
            m.put("status", okLayers ? "online" : "degraded");
            m.put("records", okLayers ? "MySQL 同步图层已发布" : "WMS 可达，请运行 scripts/gs_sync_all.ps1");
        } catch (RuntimeException e) {
            m.put("status", "offline");
            m.put("records", e.getMessage());
        }
        return m;
    }

    private Map<String, Object> probeKafka() {
        Map<String, Object> m = card("Kafka 消息流", "stream", "127.0.0.1:9092");
        m.put("status", "offline");
        m.put("records", "bus=memory");
        return m;
    }

    private Map<String, Object> probeGateway() {
        Map<String, Object> m = card("device-gateway", "gateway", gatewayBaseUrl);
        try {
            Map<?, ?> body = restTemplate.getForObject(gatewayBaseUrl + "/api/gateway/health", Map.class);
            m.put("status", body != null ? "online" : "degraded");
            m.put("records", body);
        } catch (RuntimeException e) {
            m.put("status", "degraded");
            m.put("records", e.getMessage());
        }
        return m;
    }

    private static Map<String, Object> card(String name, String type, String host) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", name);
        m.put("type", type);
        m.put("host", host);
        return m;
    }
}