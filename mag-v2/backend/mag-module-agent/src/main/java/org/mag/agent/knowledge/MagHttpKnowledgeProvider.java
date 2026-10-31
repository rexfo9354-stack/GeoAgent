package org.mag.agent.knowledge;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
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

/**
 * 自建知识服务实现（阶段2 主链路目标）：HTTP 调 mag-knowledge-service /knowledge/v1/search。
 * 召回阶段租户过滤在 knowledge-service SQL 层强制；本类只透传 tenantId，不信任前端改写。
 * 任何失败降级 FAILED（§8.4：超时则 knowledgeStatus=FAILED，chat 仍返回业务结果）。
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "mag.agent.knowledge.provider", havingValue = "http", matchIfMissing = true)
public class MagHttpKnowledgeProvider implements MagKnowledgeProvider {

    private static final String KEY_HEADER = "X-Mag-Knowledge-Key";

    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;

    @Value("${mag.agent.knowledge.base-url:}")
    private String baseUrl;

    @Value("${mag.agent.knowledge.key:}")
    private String key;

    @Value("${mag.agent.knowledge.top-k:5}")
    private int topK;

    @Value("${mag.agent.knowledge.mode:hybrid}")
    private String mode;

    @Value("${mag.agent.knowledge.collections:default}")
    private String collections;

    public MagHttpKnowledgeProvider(
        ObjectMapper objectMapper,
        @Value("${mag.agent.knowledge.connect-timeout-ms:3000}") int connectTimeoutMs,
        @Value("${mag.agent.knowledge.read-timeout-ms:10000}") int readTimeoutMs) {
        this.objectMapper = objectMapper;
        SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
        f.setConnectTimeout(connectTimeoutMs);
        f.setReadTimeout(readTimeoutMs);
        this.restTemplate = new RestTemplate(f);
    }

    @Override
    public String name() {
        return "http";
    }

    @Override
    public MagKnowledgeResult retrieve(String question, String runId, Long tenantId, Long userId) {
        MagKnowledgeResult r = new MagKnowledgeResult();
        r.setProvider(name());
        if (baseUrl == null || baseUrl.isBlank() || key == null || key.isBlank()) {
            r.setStatus("SKIPPED");
            r.setNote("knowledge provider=http 但 base-url/key 未配置（fail-closed）");
            return r;
        }
        try {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("tenantId", tenantId == null ? 0L : tenantId);
            body.put("query", question);
            body.put("topK", topK);
            body.put("mode", mode == null || mode.isBlank() ? "hybrid" : mode);
            if (collections != null && !collections.isBlank()) {
                List<String> codes = new ArrayList<>();
                for (String c : collections.split(",")) {
                    if (!c.isBlank()) codes.add(c.trim());
                }
                if (!codes.isEmpty()) {
                    body.put("collectionCodes", codes);
                }
            }
            HttpHeaders h = new HttpHeaders();
            h.setContentType(MediaType.APPLICATION_JSON);
            h.set(KEY_HEADER, key);
            ResponseEntity<String> resp = restTemplate.postForEntity(
                baseUrl.replaceAll("/$", "") + "/knowledge/v1/search",
                new HttpEntity<>(body, h), String.class);

            JsonNode root = objectMapper.readTree(resp.getBody());
            JsonNode data = root.path("data");
            StringBuilder snippet = new StringBuilder();
            List<Map<String, Object>> citations = new ArrayList<>();
            for (JsonNode hit : data.path("hits")) {
                String title = hit.path("title").asText("");
                String source = hit.path("source").asText("");
                String content = hit.path("content").asText("");
                citations.add(Map.of(
                    "documentId", hit.path("documentId").asLong(),
                    "title", title,
                    "source", source,
                    "page", hit.path("page").asInt(0),
                    "score", hit.path("score").asDouble()));
                if (!snippet.isEmpty()) {
                    snippet.append("\n\n");
                }
                snippet.append("【").append(title).append("】");
                if (!source.isBlank()) {
                    snippet.append("(").append(source).append(")");
                }
                snippet.append('\n').append(content);
            }
            r.setStatus("OK");
            r.setSnippet(snippet.toString());
            r.setCitations(citations);
            r.setNote("knowledge-service ok hits=" + citations.size());
            log.info("knowledge http ok runId={} hits={}", runId, citations.size());
            return r;
        } catch (RestClientResponseException e) {
            log.warn("knowledge http fail runId={}: {} {}", runId, e.getStatusCode(),
                trim(e.getResponseBodyAsString(), 300));
            r.setStatus("FAILED");
            r.setNote("HTTP " + e.getStatusCode().value() + " " + trim(e.getResponseBodyAsString(), 300));
            return r;
        } catch (Exception e) {
            log.warn("knowledge http error runId={}: {}", runId, e.getMessage());
            r.setStatus("FAILED");
            r.setNote(trim(e.getMessage(), 300));
            return r;
        }
    }

    private static String trim(String s, int max) {
        if (s == null) {
            return "";
        }
        return s.length() <= max ? s : s.substring(0, max);
    }
}
