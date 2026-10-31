package org.mag.agentsvc.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.mag.agentsvc.knowledge.MagAgentRequestContext;
import org.mag.agentsvc.knowledge.MagAppKnowledgeContext;
import org.mag.agentsvc.retry.MagRetryExecutor;
import org.springframework.beans.factory.annotation.Value;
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
 * 知识服务客户端（阶段2）：mag-agent-service local 模式 @Tool knowledgeSearch 直调
 * mag-knowledge-service /knowledge/v1/search（X-Mag-Knowledge-Key）。
 * 不依赖 mag-module-agent（保持无库服务边界）；失败降级，不中断对话。
 */
@Slf4j
@Component
public class MagKnowledgeClient {

    private static final String KEY_HEADER = "X-Mag-Knowledge-Key";

    private final ObjectMapper objectMapper;
    private final RestTemplate restTemplate;
    private final MagRetryExecutor retry;

    @Value("${mag.agent.knowledge.base-url:}")
    private String baseUrl;

    @Value("${mag.agent.knowledge.key:}")
    private String key;

    /** local 模式无会话租户上下文：单租户部署默认 1；多租户检索走 platform 链路（mag-server 签发租户） */
    @Value("${mag.agent.knowledge.tenant-id:1}")
    private long tenantId;

    @Value("${mag.agent.knowledge.top-k:5}")
    private int topK;

    /** 阶段7：检索模式 dense/sparse/hybrid，默认 hybrid（dense+sparse RRF） */
    @Value("${mag.agent.knowledge.mode:hybrid}")
    private String mode;

    /** 阶段7：重排召回数（先取 candidate-k 条再 LLM 重排） */
    @Value("${mag.agent.knowledge.rerank-candidate-k:20}")
    private int candidateK;

    public MagKnowledgeClient(
        ObjectMapper objectMapper,
        MagRetryExecutor retry,
        @Value("${mag.agent.knowledge.connect-timeout-ms:3000}") int connectTimeoutMs,
        @Value("${mag.agent.knowledge.read-timeout-ms:10000}") int readTimeoutMs) {
        this.objectMapper = objectMapper;
        this.retry = retry;
        SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
        f.setConnectTimeout(connectTimeoutMs);
        f.setReadTimeout(readTimeoutMs);
        this.restTemplate = new RestTemplate(f);
    }

    public boolean configured() {
        return baseUrl != null && !baseUrl.isBlank() && key != null && !key.isBlank();
    }

    /** 阶段7：原始命中列表（供重排）；topK <= 0 时取重排召回数 candidateK */
    public SearchOut searchHits(String query, int topK) {
        return searchHits(query, topK, null, null, false, null, null, null);
    }

    public SearchOut searchHits(String query, int topK, List<String> collectionCodes,
                                String modeOverride, boolean serverRerank) {
        return searchHits(query, topK, collectionCodes, modeOverride, serverRerank, null, null, null);
    }

    public SearchOut searchHits(String query, int topK, List<String> collectionCodes,
                                String modeOverride, boolean serverRerank,
                                List<String> extraQueries, String hydePassage, Boolean graphExpand) {
        SearchOut out = new SearchOut();
        if (!configured()) {
            out.setStatus("SKIPPED");
            out.setNote("knowledge 未配置 base-url/key");
            return out;
        }
        try {
            return retry.call(MagRetryExecutor.Kind.TOOL, "knowledge.search", () -> doSearch(
                out, query, topK, collectionCodes, modeOverride, serverRerank,
                extraQueries, hydePassage, graphExpand));
        } catch (RestClientResponseException e) {
            log.warn("knowledge search http fail: {} {}", e.getStatusCode(), e.getMessage());
            out.setStatus("FAILED");
            out.setNote("HTTP " + e.getStatusCode().value());
            return out;
        } catch (Exception e) {
            log.warn("knowledge search error: {}", e.getMessage());
            out.setStatus("FAILED");
            out.setNote(e.getMessage());
            return out;
        }
    }

    private SearchOut doSearch(SearchOut out, String query, int topK, List<String> collectionCodes,
                               String modeOverride, boolean serverRerank,
                               List<String> extraQueries, String hydePassage, Boolean graphExpand) {
        try {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("tenantId", resolveTenantId());
            body.put("query", query);
            body.put("topK", topK > 0 ? topK : candidateK);
            String useMode = modeOverride != null && !modeOverride.isBlank() ? modeOverride
                : (mode == null || mode.isBlank() ? "hybrid" : mode);
            body.put("mode", useMode);
            if (collectionCodes != null && !collectionCodes.isEmpty()) {
                body.put("collectionCodes", collectionCodes);
            }
            if (serverRerank) {
                body.put("rerank", true);
            }
            if (extraQueries != null && !extraQueries.isEmpty()) {
                body.put("queries", extraQueries);
            }
            if (hydePassage != null && !hydePassage.isBlank()) {
                body.put("hydePassage", hydePassage);
            }
            if (graphExpand != null) {
                body.put("graphExpand", graphExpand);
            }
            HttpHeaders h = new HttpHeaders();
            h.setContentType(MediaType.APPLICATION_JSON);
            h.set(KEY_HEADER, key);
            ResponseEntity<String> resp = restTemplate.postForEntity(
                baseUrl.replaceAll("/$", "") + "/knowledge/v1/search",
                new HttpEntity<>(body, h), String.class);
            JsonNode root = objectMapper.readTree(resp.getBody());
            JsonNode data = root.path("data");
            out.getHits().clear();
            for (JsonNode hit : data.path("hits")) {
                Hit e = new Hit();
                e.setTitle(hit.path("title").asText(""));
                e.setSource(hit.path("source").asText(""));
                e.setContent(hit.path("content").asText(""));
                e.setScore((float) hit.path("score").asDouble(0.0));
                if (hit.has("chunkId") && !hit.path("chunkId").isNull()) {
                    e.setChunkId(hit.path("chunkId").asLong());
                }
                out.getHits().add(e);
            }
            out.setStatus("OK");
            return out;
        } catch (RestClientResponseException e) {
            throw e;
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    /**
     * 租户解析优先级：应用装配上下文 → 请求头上下文 → 配置默认。
     * 保证多租户 RAG 会话级透传，避免固定 tenant-id 串库。
     */
    private long resolveTenantId() {
        MagAppKnowledgeContext.Scope scope = MagAppKnowledgeContext.get();
        if (scope != null && scope.tenantId() != null && scope.tenantId() > 0) {
            return scope.tenantId();
        }
        MagAgentRequestContext.Ctx req = MagAgentRequestContext.get();
        if (req != null && req.tenantId() != null && req.tenantId() > 0) {
            return req.tenantId();
        }
        return tenantId;
    }

    /** 兼容旧签名：direct 检索并拼装 snippet（不做重排；重排走 KnowledgeTools + MagKnowledgeReranker） */
    public Result search(String query) {
        Result r = new Result();
        SearchOut out = searchHits(query, topK);
        if (!"OK".equals(out.getStatus())) {
            r.setStatus(out.getStatus());
            r.setNote(out.getNote());
            return r;
        }
        StringBuilder sb = new StringBuilder();
        for (Hit hit : out.getHits()) {
            if (!sb.isEmpty()) {
                sb.append("\n\n");
            }
            sb.append("【").append(hit.getTitle()).append("】");
            if (hit.getSource() != null && !hit.getSource().isBlank()) {
                sb.append("(").append(hit.getSource()).append(")");
            }
            sb.append('\n').append(hit.getContent());
        }
        r.setStatus("OK");
        r.setSnippet(sb.toString());
        r.setHits(out.getHits().size());
        return r;
    }

    @Data
    public static class Result {
        private String status;
        private String note;
        private String snippet;
        private int hits;
    }

    /** 阶段7：单条命中（重排输入/输出单元） */
    @Data
    public static class Hit {
        private Long chunkId;
        private String title;
        private String source;
        private String content;
        private float score;
        /** LLM 重排相关性分 0-10；未重排为 null */
        private Double rerankScore;
    }

    /** 阶段7：检索原始输出（状态 + 命中列表） */
    @Data
    public static class SearchOut {
        private String status;
        private String note;
        private List<Hit> hits = new ArrayList<>();
    }
}
