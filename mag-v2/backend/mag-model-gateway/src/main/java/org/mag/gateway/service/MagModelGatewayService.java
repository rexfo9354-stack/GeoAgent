package org.mag.gateway.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.mag.common.core.exception.ServiceException;
import org.mag.gateway.config.MagModelProps;
import org.mag.gateway.entity.ModelProvider;
import org.mag.gateway.mapper.ModelProviderMapper;
import org.mag.gateway.mapper.ModelUsageMapper;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.RestTemplate;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 统一 LLM / Embedding 转发：密钥集中、计量、限流。
 * 支持 OpenAI 兼容接口（Ollama / vLLM / 官方 OpenAI 等）。
 * 阶段4：Provider 解析 DB 优先 yml 兜底；usage 计量异步落库（重启不丢）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MagModelGatewayService {

    private final MagModelProps props;
    private final ModelProviderMapper providerMapper;
    private final ModelUsageMapper usageMapper;
    private final ModelUsageRecorder usageRecorder;
    private final MagProviderCircuitBreaker circuitBreaker;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final RestTemplate restTemplate = createRestTemplate();
    /** 探活/列模型用短超时，避免页面等待过久 */
    private final RestTemplate probeTemplate = createProbeRestTemplate();

    /** 限流：全局滑动窗口（秒级） */
    private final AtomicInteger globalWindow = new AtomicInteger(0);
    private volatile long windowStart = System.currentTimeMillis();

    // ---------- Chat ----------

    public Map<String, Object> chat(String provider, String model, List<Map<String, Object>> messages,
                                    Double temperature, Integer maxTokens, List<Map<String, Object>> tools,
                                    String caller) {
        ResolvedProvider p = resolveProvider(provider);
        String m = model != null && !model.isBlank() ? model : p.defaultModel;
        checkRateLimit();

        Map<String, Object> req = new LinkedHashMap<>();
        req.put("model", m);
        req.put("messages", messages);
        if (temperature != null) {
            req.put("temperature", temperature);
        }
        if (maxTokens != null) {
            req.put("max_tokens", maxTokens);
        }
        if (tools != null && !tools.isEmpty()) {
            req.put("tools", tools);
        }
        // OpenAI 兼容：stream=false 默认
        String url = p.baseUrl.replaceAll("/$", "") + "/chat/completions";
        return forward(url, p.apiKey, req, caller, p.name, m, p.name);
    }

    /**
     * 流式对话（阶段5）：把上游 OpenAI 兼容 SSE 逐行透传到 out，不缓冲整段响应。
     * 计量：末块若带 usage（stream_options.include_usage）则异步落库，否则本次不计。
     */
    public void chatStream(String provider, String model, List<Map<String, Object>> messages,
                           Double temperature, Integer maxTokens, List<Map<String, Object>> tools,
                           String caller, OutputStream out) throws IOException {
        ResolvedProvider p = resolveProvider(provider);
        String m = model != null && !model.isBlank() ? model : p.defaultModel;
        checkRateLimit();

        Map<String, Object> req = new LinkedHashMap<>();
        req.put("model", m);
        req.put("messages", messages);
        if (temperature != null) {
            req.put("temperature", temperature);
        }
        if (maxTokens != null) {
            req.put("max_tokens", maxTokens);
        }
        if (tools != null && !tools.isEmpty()) {
            req.put("tools", tools);
        }
        req.put("stream", true);

        String url = p.baseUrl.replaceAll("/$", "") + "/chat/completions";
        circuitBreaker.beforeCall(p.name);
        HttpURLConnection conn = (HttpURLConnection) URI.create(url).toURL().openConnection();
        conn.setRequestMethod("POST");
        conn.setDoOutput(true);
        conn.setConnectTimeout(5000);
        conn.setReadTimeout(300000);
        conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
        conn.setRequestProperty("Accept", "text/event-stream");
        if (p.apiKey() != null && !p.apiKey().isBlank()) {
            conn.setRequestProperty("Authorization", "Bearer " + p.apiKey());
        }
        try {
            try (OutputStream body = conn.getOutputStream()) {
                body.write(objectMapper.writeValueAsBytes(req));
            }
            int code = conn.getResponseCode();
            if (code >= 400) {
                String err = readAll(conn.getErrorStream());
                log.warn("model gateway stream fail {}: {} {}", url, code, trim(err, 300));
                circuitBreaker.onFailure(p.name);
                throw new ServiceException("模型调用失败: " + code + " " + trim(err, 160));
            }
            try (InputStream in = conn.getInputStream();
                 BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
                String line;
                StringBuilder block = new StringBuilder();
                while ((line = reader.readLine()) != null) {
                    if (line.startsWith("data:")) {
                        if (line.contains("\"usage\"")) {
                            recordStreamUsage(line, caller, p.name(), m);
                        }
                        block.append(line).append('\n');
                        // 单事件单 data 行：读到一条即下发一条并 flush，保证逐字到达
                        out.write((block + "\n").getBytes(StandardCharsets.UTF_8));
                        out.flush();
                        block.setLength(0);
                    } else if (!line.isBlank()) {
                        block.append(line).append('\n');
                    }
                }
                if (block.length() > 0) {
                    out.write((block + "\n").getBytes(StandardCharsets.UTF_8));
                    out.flush();
                }
            }
            circuitBreaker.onSuccess(p.name);
        } catch (ServiceException e) {
            throw e;
        } catch (Exception e) {
            circuitBreaker.onFailure(p.name);
            throw e;
        } finally {
            conn.disconnect();
        }
    }

    /** 流式分块里的 usage（OpenAI stream_options.include_usage 末块）→ 计量 */
    private void recordStreamUsage(String sseLine, String caller, String provider, String model) {
        try {
            String json = sseLine.substring(sseLine.indexOf(':') + 1).trim();
            JsonNode usage = objectMapper.readTree(json).path("usage");
            if (usage.isObject()) {
                usageRecorder.record(caller, provider, model,
                    usage.path("prompt_tokens").asInt(0),
                    usage.path("completion_tokens").asInt(0),
                    usage.path("total_tokens").asInt(0));
            }
        } catch (Exception e) {
            log.debug("stream usage parse skip: {}", e.getMessage());
        }
    }

    private static String readAll(InputStream in) {
        if (in == null) {
            return "";
        }
        try (in) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return "";
        }
    }

    // ---------- Embedding ----------

    public Map<String, Object> embed(String provider, String model, List<String> texts, String caller) {
        ResolvedProvider p = resolveProvider(provider);
        String m = model != null && !model.isBlank() ? model : p.defaultModel;
        checkRateLimit();

        Map<String, Object> req = new LinkedHashMap<>();
        req.put("model", m);
        req.put("input", texts);
        String url = p.baseUrl.replaceAll("/$", "") + "/embeddings";
        return forward(url, p.apiKey, req, caller, p.name, m, p.name);
    }

    // ---------- 计量查询（阶段4-D：读 DB） ----------

    public Map<String, Object> circuitSnapshot() {
        return circuitBreaker.snapshot();
    }

    public Map<String, Object> usage() {
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("windowStart", windowStart);
        vo.put("globalCount", globalWindow.get());
        vo.put("totals", usageMapper.totals());
        vo.put("summary24h", usageMapper.summary24h());
        vo.put("recent", usageMapper.recent(100));
        vo.put("circuit", circuitBreaker.snapshot());
        return vo;
    }

    /** 时序聚合（趋势图） */
    public Map<String, Object> usageTimeseries(String bucket, int hours) {
        String b = "day".equalsIgnoreCase(bucket) ? "day" : "hour";
        int h = Math.min(Math.max(hours, 1), 24 * 90);
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("bucket", b);
        vo.put("hours", h);
        vo.put("points", usageMapper.timeseries(b, h));
        return vo;
    }

    /** 分布聚合（按模型 / 调用方 / Provider） */
    public Map<String, Object> usageBreakdown(String dim, int hours) {
        int h = Math.min(Math.max(hours, 1), 24 * 90);
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("dim", dim == null ? "model" : dim);
        vo.put("hours", h);
        vo.put("items", usageMapper.breakdown(dim, h));
        return vo;
    }

    // ---------- Provider 连通性 / 模型列表 ----------

    /** 探活：请求 {baseUrl}/models，返回连通性 + 模型数 + 可选模型列表 */
    public Map<String, Object> testProvider(String name) {
        long t0 = System.currentTimeMillis();
        Map<String, Object> vo = new LinkedHashMap<>();
        ResolvedProvider p;
        try {
            p = resolveProvider(name);
        } catch (Exception e) {
            vo.put("name", name);
            vo.put("ok", false);
            vo.put("latencyMs", 0L);
            vo.put("modelCount", 0);
            vo.put("models", List.of());
            vo.put("message", e.getMessage());
            return vo;
        }
        vo.put("name", p.name());
        vo.put("baseUrl", p.baseUrl());
        vo.put("defaultModel", p.defaultModel());
        try {
            List<String> models = fetchModels(p);
            vo.put("ok", true);
            vo.put("latencyMs", System.currentTimeMillis() - t0);
            vo.put("modelCount", models.size());
            vo.put("models", models);
            vo.put("message", "连通正常：/models 返回 " + models.size() + " 个模型");
        } catch (Exception e) {
            vo.put("ok", false);
            vo.put("latencyMs", System.currentTimeMillis() - t0);
            vo.put("modelCount", 0);
            vo.put("models", List.of());
            vo.put("message", e.getMessage());
        }
        return vo;
    }

    /** 拉取 Provider 可用模型 ID 列表（OpenAI 兼容 /models） */
    public List<String> listModels(String name) {
        return fetchModels(resolveProvider(name));
    }

    private List<String> fetchModels(ResolvedProvider p) {
        String url = p.baseUrl().replaceAll("/$", "") + "/models";
        HttpHeaders h = new HttpHeaders();
        h.setAccept(List.of(MediaType.APPLICATION_JSON));
        if (p.apiKey() != null && !p.apiKey().isBlank()) {
            h.setBearerAuth(p.apiKey());
        }
        HttpEntity<Void> entity = new HttpEntity<>(h);
        try {
            ResponseEntity<String> resp = probeTemplate.exchange(url, HttpMethod.GET, entity, String.class);
            JsonNode node = objectMapper.readTree(resp.getBody());
            List<String> out = new ArrayList<>();
            JsonNode data = node.path("data");
            if (data.isArray()) {
                for (JsonNode it : data) {
                    String id = it.path("id").asText(null);
                    if (id != null && !id.isBlank()) {
                        out.add(id);
                    }
                }
            } else {
                // 兼容 Ollama 原生 /api/tags 结构
                for (JsonNode it : node.path("models")) {
                    String id = it.path("name").asText(null);
                    if (id != null && !id.isBlank()) {
                        out.add(id);
                    }
                }
            }
            out.sort(String::compareTo);
            return out;
        } catch (RestClientResponseException e) {
            throw new ServiceException("HTTP " + e.getStatusCode().value() + "："
                + trim(e.getResponseBodyAsString(), 200));
        } catch (ServiceException se) {
            throw se;
        } catch (Exception e) {
            throw new ServiceException(e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
        }
    }

    // ---------- 内部 ----------

    /** Provider 解析：DB 优先（enabled=true），yml 兜底 */
    private ResolvedProvider resolveProvider(String name) {
        String key = name != null && !name.isBlank() ? name : "default";
        try {
            ModelProvider db = providerMapper.findByName(key).orElse(null);
            if (db != null) {
                if (!Boolean.TRUE.equals(db.getEnabled())) {
                    throw new ServiceException("模型 Provider 已禁用: " + key);
                }
                return new ResolvedProvider(db.getName(), db.getBaseUrl(), db.getApiKey(), db.getDefaultModel());
            }
        } catch (ServiceException se) {
            throw se;
        } catch (Exception e) {
            // DB 不可用时降级 yml，保证主链路可用
            log.warn("provider db resolve fail {}, fallback to yml: {}", key, e.getMessage());
        }
        MagModelProps.Provider p = props.getProviders().get(key);
        if (p == null || !p.isEnabled()) {
            throw new ServiceException("模型 Provider 未配置或已禁用: " + key);
        }
        if (p.getBaseUrl() == null || p.getBaseUrl().isBlank()) {
            throw new ServiceException("模型 Provider base-url 未配置: " + key);
        }
        return new ResolvedProvider(key, p.getBaseUrl(), p.getApiKey(), p.getDefaultModel());
    }

    private void checkRateLimit() {
        long now = System.currentTimeMillis();
        if (now - windowStart > 1000) {
            windowStart = now;
            globalWindow.set(0);
        }
        int g = globalWindow.incrementAndGet();
        if (g > props.getRateLimitPerSecond()) {
            throw new ServiceException("模型网关限流：全局每秒 " + props.getRateLimitPerSecond() + " 次");
        }
    }

    private Map<String, Object> forward(String url, String apiKey, Map<String, Object> body,
                                        String caller, String provider, String model, String circuitKey) {
        circuitBreaker.beforeCall(circuitKey);
        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.APPLICATION_JSON);
        if (apiKey != null && !apiKey.isBlank()) {
            h.setBearerAuth(apiKey);
        }
        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(body, h);
        try {
            ResponseEntity<String> resp = restTemplate.postForEntity(url, entity, String.class);
            JsonNode node = objectMapper.readTree(resp.getBody());
            // 提取 usage 计量 → 异步落库（阶段4-D）
            JsonNode usage = node.path("usage");
            if (!usage.isMissingNode()) {
                usageRecorder.record(caller, provider, model,
                    usage.path("prompt_tokens").asInt(0),
                    usage.path("completion_tokens").asInt(0),
                    usage.path("total_tokens").asInt(0));
            }
            circuitBreaker.onSuccess(circuitKey);
            return objectMapper.convertValue(node, Map.class);
        } catch (RestClientResponseException e) {
            circuitBreaker.onFailure(circuitKey);
            log.warn("model gateway forward fail {}: {} {}", url, e.getStatusCode(),
                trim(e.getResponseBodyAsString(), 300));
            throw new ServiceException("模型调用失败: " + e.getStatusCode().value());
        } catch (ServiceException e) {
            throw e;
        } catch (Exception e) {
            circuitBreaker.onFailure(circuitKey);
            log.warn("model gateway forward error {}: {}", url, e.getMessage());
            throw new ServiceException("模型调用失败: " + e.getMessage());
        }
    }

    /** DB / yml 统一视图 */
    private record ResolvedProvider(String name, String baseUrl, String apiKey, String defaultModel) {
    }

    private static RestTemplate createRestTemplate() {
        SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
        f.setConnectTimeout(5000);
        f.setReadTimeout(120000);
        return new RestTemplate(f);
    }

    private static RestTemplate createProbeRestTemplate() {
        SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
        f.setConnectTimeout(3000);
        f.setReadTimeout(8000);
        return new RestTemplate(f);
    }

    private static String trim(String s, int max) {
        if (s == null) {
            return "";
        }
        return s.length() <= max ? s : s.substring(0, max);
    }
}
