package org.mag.agentsvc.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.mag.agentsvc.marketplace.ToolMarketplaceCatalogService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * NOAA NGDC 地磁计算器（marketplace/tools/noaa-ngdc）。
 * key 只来自安装绑定或 MAG_AGENT_NGDC_KEY，不写进仓库。
 */
@Slf4j
@Component
public class NoaaNgdcClient {

    private static final String PLUGIN_ID = "noaa-ngdc";
    private static final String DEFAULT_BASE = "https://www.ngdc.noaa.gov";
    private static final String PATH = "/geomag-web/calculators/calculateIgrfwmm";
    private static final Set<String> MODELS = Set.of("WMM", "IGRF", "WMMHR");

    private final ObjectMapper objectMapper;
    private final RestTemplate restTemplate;
    private final ObjectProvider<ToolMarketplaceCatalogService> catalogProvider;

    @Value("${mag.agent.ngdc.base-url:https://www.ngdc.noaa.gov}")
    private String baseUrl;

    @Value("${mag.agent.ngdc.key:}")
    private String envKey;

    public NoaaNgdcClient(
        ObjectMapper objectMapper,
        ObjectProvider<ToolMarketplaceCatalogService> catalogProvider,
        @Value("${mag.agent.ngdc.connect-timeout-ms:3000}") int connectTimeoutMs,
        @Value("${mag.agent.ngdc.read-timeout-ms:15000}") int readTimeoutMs) {
        this.objectMapper = objectMapper;
        this.catalogProvider = catalogProvider;
        SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
        f.setConnectTimeout(connectTimeoutMs);
        f.setReadTimeout(readTimeoutMs);
        this.restTemplate = new RestTemplate(f);
    }

    public Map<String, Object> field(double lat, double lon, String model, Double elevationKm,
                                     Integer year, Integer month, Integer day) {
        if (!installed()) {
            return skipped("未安装 noaa-ngdc。请在工具市场安装并填写自己的 NOAA key");
        }
        if (lat < -90 || lat > 90 || lon < -180 || lon > 180) {
            return skipped("经纬度超出范围");
        }
        String useModel = model == null || model.isBlank() ? "WMM" : model.trim().toUpperCase(Locale.ROOT);
        if ("EMM".equals(useModel)) {
            return skipped("EMM 不在 calculateIgrfwmm。本工具只支持 WMM、IGRF、WMMHR，地壳场请不要用这次结果代替");
        }
        if (!MODELS.contains(useModel)) {
            return skipped("model 只能是 WMM、IGRF 或 WMMHR");
        }
        String key = resolveKey();
        if (key == null) {
            return skipped("缺少 NOAA key。到 https://www.ngdc.noaa.gov/geomag/CalcSurvey.shtml 注册后，在工具市场安装时填写");
        }
        double elev = elevationKm == null ? 0 : elevationKm;
        UriComponentsBuilder b = UriComponentsBuilder
            .fromHttpUrl(trimSlash(resolveBaseUrl()) + PATH)
            .queryParam("key", key)
            .queryParam("lat1", lat)
            .queryParam("lon1", lon)
            .queryParam("model", useModel)
            .queryParam("elevation", elev)
            .queryParam("elevationUnits", "K")
            .queryParam("resultFormat", "json");
        if (year != null) {
            b.queryParam("startYear", year);
        }
        if (month != null) {
            b.queryParam("startMonth", month);
        }
        if (day != null) {
            b.queryParam("startDay", day);
        }
        String url = b.toUriString();
        HttpHeaders headers = new HttpHeaders();
        headers.setAccept(List.of(MediaType.APPLICATION_JSON, MediaType.TEXT_PLAIN));
        headers.set(HttpHeaders.USER_AGENT, "MAG-GeoAgent/1.0");
        try {
            ResponseEntity<String> resp = restTemplate.exchange(url, HttpMethod.GET, new HttpEntity<>(headers), String.class);
            String body = resp.getBody() == null ? "" : resp.getBody().strip();
            if (!body.startsWith("{") && !body.startsWith("[")) {
                return failed("NOAA 返回的不是 JSON");
            }
            JsonNode root = objectMapper.readTree(body);
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("ok", true);
            out.put("source", "noaa-ngdc");
            out.put("model", useModel);
            out.put("lat", lat);
            out.put("lon", lon);
            out.put("elevationKm", elev);
            out.put("result", shrink(root));
            out.put("note", "官方参考场，不是设备实测。请串行调用，避免打满 NOAA 公共限额");
            return out;
        } catch (RestClientResponseException e) {
            return failed("NOAA HTTP " + e.getStatusCode().value());
        } catch (Exception e) {
            return failed(redact(e.getMessage()));
        }
    }

    private Object shrink(JsonNode root) {
        String raw = root.toString();
        if (raw.length() <= 6000) {
            return root;
        }
        if (root.has("result") && root.get("result").isArray() && !root.get("result").isEmpty()) {
            return root.get("result").get(0);
        }
        return raw.substring(0, 6000);
    }

    private boolean installed() {
        return findBinding().isPresent();
    }

    private Optional<Map<String, Object>> findBinding() {
        ToolMarketplaceCatalogService catalog = catalogProvider.getIfAvailable();
        if (catalog == null) {
            return Optional.empty();
        }
        try {
            return catalog.findEnabledBinding(PLUGIN_ID);
        } catch (Exception e) {
            log.debug("ngdc binding lookup fail: {}", e.getMessage());
            return Optional.empty();
        }
    }

    private String resolveKey() {
        Optional<Map<String, Object>> binding = findBinding();
        if (binding.isPresent()) {
            Object k = binding.get().get("apiKey");
            if (k != null && !String.valueOf(k).isBlank() && !"null".equals(String.valueOf(k))) {
                return String.valueOf(k).trim();
            }
        }
        if (envKey != null && !envKey.isBlank()) {
            return envKey.trim();
        }
        return null;
    }

    private String resolveBaseUrl() {
        Optional<Map<String, Object>> binding = findBinding();
        if (binding.isPresent()) {
            Object u = binding.get().get("baseUrl");
            if (u != null && !String.valueOf(u).isBlank()) {
                return String.valueOf(u).trim();
            }
        }
        if (baseUrl != null && !baseUrl.isBlank()) {
            return baseUrl.trim();
        }
        return DEFAULT_BASE;
    }

    private Map<String, Object> skipped(String message) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("ok", false);
        out.put("source", "noaa-ngdc");
        out.put("error", message);
        return out;
    }

    private Map<String, Object> failed(String message) {
        log.warn("ngdc call fail: {}", redact(message));
        return skipped(message == null ? "NOAA 调用失败" : message);
    }

    private static String redact(String msg) {
        if (msg == null) {
            return "";
        }
        return msg.replaceAll("(?i)key=[^&\\s]+", "key=***");
    }

    private static String trimSlash(String u) {
        return u.endsWith("/") ? u.substring(0, u.length() - 1) : u;
    }
}
