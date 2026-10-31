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

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * NOAA SWPC 公开 JSON（marketplace/tools/noaa-swpc）。
 * 只取最近若干条，供日变/磁暴窗口判断，不解释地壳异常。
 */
@Slf4j
@Component
public class NoaaSwpcClient {

    private static final String PLUGIN_ID = "noaa-swpc";
    private static final String DEFAULT_BASE = "https://services.swpc.noaa.gov";

    private final ObjectMapper objectMapper;
    private final RestTemplate restTemplate;
    private final ObjectProvider<ToolMarketplaceCatalogService> catalogProvider;

    @Value("${mag.agent.swpc.base-url:https://services.swpc.noaa.gov}")
    private String baseUrl;

    public NoaaSwpcClient(
        ObjectMapper objectMapper,
        ObjectProvider<ToolMarketplaceCatalogService> catalogProvider,
        @Value("${mag.agent.swpc.connect-timeout-ms:3000}") int connectTimeoutMs,
        @Value("${mag.agent.swpc.read-timeout-ms:8000}") int readTimeoutMs) {
        this.objectMapper = objectMapper;
        this.catalogProvider = catalogProvider;
        SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
        f.setConnectTimeout(connectTimeoutMs);
        f.setReadTimeout(readTimeoutMs);
        this.restTemplate = new RestTemplate(f);
    }

    public Map<String, Object> planetaryKp() {
        return recent("/products/noaa-planetary-k-index.json", 8, true);
    }

    public Map<String, Object> kpForecast() {
        return recent("/products/noaa-planetary-k-index-forecast.json", 8, false);
    }

    public Map<String, Object> scales() {
        if (!installed()) {
            return skipped("未安装 noaa-swpc。请在模型 Provider 页的工具市场安装后再调用");
        }
        try {
            JsonNode root = fetch("/products/noaa-scales.json");
            Map<String, Object> out = ok("/products/noaa-scales.json");
            out.put("scales", compactScales(root));
            out.put("note", "R/S/G 是空间天气等级。G 为地磁暴等级，不能解释地壳磁异常");
            return out;
        } catch (Exception e) {
            return failed(e);
        }
    }

    private Map<String, Object> recent(String path, int keep, boolean flagStorm) {
        if (!installed()) {
            return skipped("未安装 noaa-swpc。请在模型 Provider 页的工具市场安装后再调用");
        }
        try {
            JsonNode root = fetch(path);
            List<JsonNode> rows = lastRows(root, keep);
            Map<String, Object> out = ok(path);
            out.put("count", rows.size());
            out.put("rows", rows);
            if (flagStorm) {
                Double max = maxKp(rows);
                out.put("maxKp", max);
                out.put("stormWindow", max != null && max >= 5.0);
                out.put("note", "Kp 0–9，≥5 视为磁暴窗口。这是全球活动指数，不是测点总场，也不能解释地壳磁异常");
            } else {
                out.put("note", "预报 Kp，用于作业窗口。不是磁力仪读数");
            }
            return out;
        } catch (Exception e) {
            return failed(e);
        }
    }

    private JsonNode fetch(String path) throws Exception {
        String url = trimSlash(resolveBaseUrl()) + path;
        HttpHeaders headers = new HttpHeaders();
        headers.setAccept(List.of(MediaType.APPLICATION_JSON));
        headers.set(HttpHeaders.USER_AGENT, "MAG-GeoAgent/1.0");
        ResponseEntity<String> resp;
        try {
            resp = restTemplate.exchange(url, HttpMethod.GET, new HttpEntity<>(headers), String.class);
        } catch (RestClientResponseException e) {
            throw new IllegalStateException("SWPC HTTP " + e.getStatusCode().value());
        }
        String body = resp.getBody();
        if (body == null || body.isBlank()) {
            throw new IllegalStateException("SWPC 空响应");
        }
        String trim = body.strip();
        if (!trim.startsWith("{") && !trim.startsWith("[")) {
            throw new IllegalStateException("SWPC 返回的不是 JSON");
        }
        return objectMapper.readTree(trim);
    }

    /** 对象数组取尾部；首行是列名数组时按列名压成对象。 */
    private List<JsonNode> lastRows(JsonNode root, int keep) {
        List<JsonNode> out = new ArrayList<>();
        if (root == null || !root.isArray() || root.isEmpty()) {
            return out;
        }
        boolean columnar = root.get(0).isArray();
        int from = columnar ? 1 : 0;
        int start = Math.max(from, root.size() - keep);
        JsonNode header = columnar ? root.get(0) : null;
        for (int i = start; i < root.size(); i++) {
            JsonNode row = root.get(i);
            if (columnar && row.isArray() && header != null) {
                Map<String, Object> obj = new LinkedHashMap<>();
                for (int c = 0; c < header.size() && c < row.size(); c++) {
                    obj.put(header.get(c).asText(), row.get(c).asText());
                }
                out.add(objectMapper.valueToTree(obj));
            } else {
                out.add(row);
            }
        }
        return out;
    }

    private Double maxKp(List<JsonNode> rows) {
        Double max = null;
        for (JsonNode row : rows) {
            JsonNode kp = row.get("Kp");
            if (kp == null) {
                kp = row.get("kp");
            }
            if (kp == null || kp.isNull()) {
                continue;
            }
            try {
                double v = kp.isNumber() ? kp.doubleValue() : Double.parseDouble(kp.asText().trim());
                if (max == null || v > max) {
                    max = v;
                }
            } catch (NumberFormatException ignored) {
                // 跳过无法解析的行
            }
        }
        return max;
    }

    private Object compactScales(JsonNode root) {
        if (root == null || root.isNull()) {
            return Map.of();
        }
        if (root.isArray()) {
            List<JsonNode> head = new ArrayList<>();
            int n = Math.min(2, root.size());
            for (int i = 0; i < n; i++) {
                head.add(root.get(i));
            }
            return head;
        }
        if (root.isObject()) {
            Map<String, Object> keep = new LinkedHashMap<>();
            if (root.has("0")) {
                keep.put("current", root.get("0"));
            }
            if (root.has("1")) {
                keep.put("next", root.get("1"));
            }
            if (!keep.isEmpty()) {
                return keep;
            }
        }
        String raw = root.toString();
        if (raw.length() > 4000) {
            return raw.substring(0, 4000);
        }
        return root;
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
            log.debug("swpc binding lookup fail: {}", e.getMessage());
            return Optional.empty();
        }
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

    private Map<String, Object> ok(String path) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("ok", true);
        out.put("source", "noaa-swpc");
        out.put("path", path);
        return out;
    }

    private Map<String, Object> skipped(String message) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("ok", false);
        out.put("source", "noaa-swpc");
        out.put("error", message);
        return out;
    }

    private Map<String, Object> failed(Exception e) {
        log.warn("swpc call fail: {}", e.getMessage());
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("ok", false);
        out.put("source", "noaa-swpc");
        out.put("error", e.getMessage() == null ? "SWPC 调用失败" : e.getMessage());
        return out;
    }

    private static String trimSlash(String u) {
        return u.endsWith("/") ? u.substring(0, u.length() - 1) : u;
    }
}
