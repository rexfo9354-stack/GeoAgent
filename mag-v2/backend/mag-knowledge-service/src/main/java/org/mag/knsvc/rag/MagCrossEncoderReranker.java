package org.mag.knsvc.rag;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.mag.knsvc.config.MagKnowledgeProps;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 跨编码器重排：调用外部 HTTP 重排服务（TEI / Jina / Xinference 等）。
 * 未配置 baseUrl 或调用失败 → fail-open 原序截断。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MagCrossEncoderReranker {

    private final MagKnowledgeProps props;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public boolean enabled() {
        MagKnowledgeProps.Rerank r = props.getRerank();
        return r != null
            && "cross_encoder".equalsIgnoreCase(r.getMode())
            && r.getBaseUrl() != null
            && !r.getBaseUrl().isBlank();
    }

    public List<Map<String, Object>> rerank(String query, List<Map<String, Object>> hits) {
        if (hits == null || hits.isEmpty() || !enabled()) {
            return hits == null ? List.of() : hits;
        }
        MagKnowledgeProps.Rerank cfg = props.getRerank();
        int finalK = Math.max(cfg.getFinalK(), 1);
        try {
            List<String> docs = new ArrayList<>();
            for (Map<String, Object> h : hits) {
                Object c = h.get("content");
                docs.add(c == null ? "" : String.valueOf(c));
            }
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("model", cfg.getModel());
            body.put("query", query);
            body.put("documents", docs);
            // TEI 兼容字段
            body.put("texts", docs);

            HttpHeaders h = new HttpHeaders();
            h.setContentType(MediaType.APPLICATION_JSON);
            if (cfg.getApiKey() != null && !cfg.getApiKey().isBlank()) {
                h.setBearerAuth(cfg.getApiKey());
            }
            SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
            f.setConnectTimeout(5000);
            f.setReadTimeout(cfg.getTimeoutSeconds() * 1000);
            RestTemplate rt = new RestTemplate(f);
            String url = cfg.getBaseUrl().replaceAll("/$", "");
            if (!url.endsWith("/rerank")) {
                url = url + "/rerank";
            }
            ResponseEntity<String> resp = rt.postForEntity(url, new HttpEntity<>(body, h), String.class);
            JsonNode root = objectMapper.readTree(resp.getBody());
            JsonNode results = root.path("results");
            if (!results.isArray()) {
                results = root.path("data");
            }
            if (!results.isArray()) {
                log.warn("cross-encoder 响应无 results，原序截断");
                return truncate(hits, finalK);
            }
            List<Scored> scored = new ArrayList<>();
            for (JsonNode n : results) {
                int idx = n.path("index").asInt(-1);
                double score = n.path("relevance_score").asDouble(n.path("score").asDouble(0));
                if (idx >= 0 && idx < hits.size()) {
                    scored.add(new Scored(idx, score));
                }
            }
            if (scored.isEmpty()) {
                return truncate(hits, finalK);
            }
            scored.sort(Comparator.comparingDouble(Scored::score).reversed());
            List<Map<String, Object>> out = new ArrayList<>();
            for (Scored s : scored) {
                if (out.size() >= finalK) break;
                Map<String, Object> hit = new LinkedHashMap<>(hits.get(s.index()));
                hit.put("rerankScore", Math.round(s.score() * 10000.0) / 10000.0);
                hit.put("score", hit.get("rerankScore"));
                out.add(hit);
            }
            return out;
        } catch (Exception e) {
            log.warn("cross-encoder 降级原序: {}", e.getMessage());
            return truncate(hits, finalK);
        }
    }

    private static List<Map<String, Object>> truncate(List<Map<String, Object>> hits, int k) {
        return hits.size() <= k ? hits : new ArrayList<>(hits.subList(0, k));
    }

    private record Scored(int index, double score) {}
}
