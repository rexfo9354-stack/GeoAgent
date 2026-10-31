package org.mag.agentsvc.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.mag.agentsvc.marketplace.ToolMarketplaceCatalogService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.RestTemplate;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * ppigrf 参考场算法客户端（marketplace/tools/ppigrf-reference）。
 * 优先 Redis 安装绑定，其次 mag.agent.geomag.*；未配置时 Tool 降级。
 */
@Slf4j
@Component
public class MagPpigrfClient {

    private static final String KEY_HEADER = "X-Mag-Algo-Key";
    private static final String PLUGIN_ID = "ppigrf-reference";

    private final ObjectMapper objectMapper;
    private final RestTemplate restTemplate;
    private final ObjectProvider<ToolMarketplaceCatalogService> catalogProvider;

    @Value("${mag.agent.geomag.base-url:}")
    private String baseUrl;

    @Value("${mag.agent.geomag.key:}")
    private String key;

    public MagPpigrfClient(
        ObjectMapper objectMapper,
        ObjectProvider<ToolMarketplaceCatalogService> catalogProvider,
        @Value("${mag.agent.geomag.connect-timeout-ms:3000}") int connectTimeoutMs,
        @Value("${mag.agent.geomag.read-timeout-ms:60000}") int readTimeoutMs) {
        this.objectMapper = objectMapper;
        this.catalogProvider = catalogProvider;
        SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
        f.setConnectTimeout(connectTimeoutMs);
        f.setReadTimeout(readTimeoutMs);
        this.restTemplate = new RestTemplate(f);
    }

    public boolean configured() {
        return resolveBaseUrl() != null;
    }

    private String resolveBaseUrl() {
        // compose/env 优先：host 跑算法时 Redis 里可能仍是 compose 服务名 mag-algo-ppigrf
        String fromEnv = blankToNull(baseUrl);
        if (fromEnv != null) {
            return fromEnv;
        }
        Optional<Map<String, Object>> binding = findBinding();
        if (binding.isPresent()) {
            Object u = binding.get().get("baseUrl");
            if (u != null && !String.valueOf(u).isBlank()) {
                return String.valueOf(u).trim();
            }
        }
        return null;
    }

    private String resolveKey() {
        Optional<Map<String, Object>> binding = findBinding();
        if (binding.isPresent()) {
            Object k = binding.get().get("apiKey");
            if (k != null && !String.valueOf(k).isBlank()) {
                return String.valueOf(k).trim();
            }
        }
        return blankToNull(key);
    }

    private Optional<Map<String, Object>> findBinding() {
        ToolMarketplaceCatalogService catalog = catalogProvider.getIfAvailable();
        if (catalog == null) {
            return Optional.empty();
        }
        try {
            return catalog.findEnabledBinding(PLUGIN_ID);
        } catch (Exception e) {
            log.debug("tool binding lookup fail: {}", e.getMessage());
            return Optional.empty();
        }
    }

    public Map<String, Object> point(double lon, double lat, double altM, String timeIso) {
        if (!configured()) {
            return skipped("geomag 未配置 mag.agent.geomag.base-url");
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("lon", lon);
        body.put("lat", lat);
        body.put("altM", altM);
        if (timeIso != null && !timeIso.isBlank()) {
            body.put("time", timeIso);
        }
        return post("/v1/igrf/point", body);
    }

    public Map<String, Object> grid(double west, double south, double east, double north,
                                    double altM, String timeIso, double stepDeg,
                                    String format, String field) {
        if (!configured()) {
            return skipped("geomag 未配置 mag.agent.geomag.base-url");
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("west", west);
        body.put("south", south);
        body.put("east", east);
        body.put("north", north);
        body.put("altM", altM);
        if (timeIso != null && !timeIso.isBlank()) {
            body.put("time", timeIso);
        }
        body.put("stepDeg", stepDeg > 0 ? stepDeg : 0.05);
        body.put("format", blankTo(format, "geojson"));
        body.put("field", blankTo(field, "fNt"));
        return post("/v1/igrf/grid", body);
    }

    private Map<String, Object> post(String path, Map<String, Object> body) {
        String root = resolveBaseUrl();
        if (root == null) {
            return skipped("geomag 未配置 mag.agent.geomag.base-url / 未安装 ppigrf-reference");
        }
        String url = trimSlash(root) + path;
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            String algoKey = resolveKey();
            if (algoKey != null) {
                headers.set(KEY_HEADER, algoKey);
            }
            ResponseEntity<String> resp = restTemplate.postForEntity(url, new HttpEntity<>(body, headers), String.class);
            return parseEnvelope(resp.getBody());
        } catch (RestClientResponseException e) {
            log.warn("ppigrf {} HTTP {}: {}", path, e.getStatusCode().value(), e.getResponseBodyAsString());
            Map<String, Object> fromBody = tryParseDetail(e.getResponseBodyAsString());
            if (fromBody != null) {
                return fromBody;
            }
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("ok", false);
            out.put("error", Map.of("code", "HTTP_" + e.getStatusCode().value(), "message", e.getStatusText()));
            return out;
        } catch (Exception e) {
            log.warn("ppigrf {} fail: {}", path, e.getMessage());
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("ok", false);
            out.put("error", Map.of("code", "INTERNAL", "message", e.getMessage() == null ? "request failed" : e.getMessage()));
            return out;
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> parseEnvelope(String raw) throws Exception {
        if (raw == null || raw.isBlank()) {
            return Map.of("ok", false, "error", Map.of("code", "EMPTY", "message", "empty response"));
        }
        JsonNode root = objectMapper.readTree(raw);
        return objectMapper.convertValue(root, Map.class);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> tryParseDetail(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            JsonNode root = objectMapper.readTree(raw);
            if (root.has("detail")) {
                JsonNode detail = root.get("detail");
                if (detail.isObject()) {
                    return objectMapper.convertValue(detail, Map.class);
                }
            }
            if (root.has("ok")) {
                return objectMapper.convertValue(root, Map.class);
            }
        } catch (Exception ignored) {
            // fall through
        }
        return null;
    }

    private static Map<String, Object> skipped(String note) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("ok", false);
        out.put("status", "SKIPPED");
        out.put("error", Map.of("code", "SKIPPED", "message", note));
        return out;
    }

    private static String trimSlash(String u) {
        if (u.endsWith("/")) {
            return u.substring(0, u.length() - 1);
        }
        return u;
    }

    private static String blankTo(String v, String dft) {
        return v == null || v.isBlank() ? dft : v.trim();
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
