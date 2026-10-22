package org.mag.biz.infra;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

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

    private final RestTemplate restTemplate = new RestTemplate();

    private final org.springframework.beans.factory.ObjectProvider<MagPostgisSpatialService> postgisSpatialService;
    private final org.springframework.beans.factory.ObjectProvider<MagPostgisSyncService> postgisSyncService;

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
        MagPostgisSpatialService pg = postgisSpatialService.getIfAvailable();
        if (pg == null) {
            m.put("status", "degraded");
            m.put("records", "数据源未装配");
            return m;
        }
        try {
            List<Map<String, Object>> feats = pg.listFeatures(1);
            m.put("status", "online");
            String records = feats.size() + "+ features · PostGIS";
            MagPostgisSyncService sync = postgisSyncService.getIfAvailable();
            if (sync != null) {
                Map<String, Object> st = sync.getLastSyncStatus();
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