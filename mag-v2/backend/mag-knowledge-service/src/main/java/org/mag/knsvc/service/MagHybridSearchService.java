package org.mag.knsvc.service;

import dev.langchain4j.model.embedding.EmbeddingModel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.mag.common.core.exception.ServiceException;
import org.mag.knsvc.config.MagKnowledgeProps;
import org.mag.knsvc.rag.MagCrossEncoderReranker;
import org.mag.knsvc.rag.MagVectorStore;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 混合检索：dense（pgvector）+ bm25（ts_rank_cd）+ sparse（pg_trgm）→ RRF；
 * 可选跨编码器重排；leaf 命中可展开父块正文。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MagHybridSearchService {

    public static final String MODE_DENSE = "dense";
    public static final String MODE_SPARSE = "sparse";
    public static final String MODE_BM25 = "bm25";
    public static final String MODE_HYBRID = "hybrid";

    private final MagKnowledgeProps props;
    private final MagVectorStore store;
    private final EmbeddingModel embeddingModel;
    private final MagCrossEncoderReranker crossEncoder;

    public Map<String, Object> search(Long tenantId, String query, Integer topK, String mode) {
        return search(tenantId, query, topK, mode, null, false, null, null, null);
    }

    public Map<String, Object> search(Long tenantId, String query, Integer topK, String mode,
                                      List<String> collectionCodes, boolean requestRerank) {
        return search(tenantId, query, topK, mode, collectionCodes, requestRerank, null, null, null);
    }

    /**
     * @param extraQueries 多查询扩展（与主 query 一并检索后 RRF 融合）
     * @param hydePassage  HyDE：对假想答案段落做 dense 召回并融入
     * @param graphExpand  图扩展；null 时用配置默认
     */
    public Map<String, Object> search(Long tenantId, String query, Integer topK, String mode,
                                      List<String> collectionCodes, boolean requestRerank,
                                      List<String> extraQueries, String hydePassage, Boolean graphExpand) {
        validate(tenantId, query);
        String m = normalizeMode(mode);
        int k = resolveTopK(topK);
        List<Long> colIds = store.resolveCollectionIds(tenantId, collectionCodes);
        long t0 = System.currentTimeMillis();

        List<String> queries = new ArrayList<>();
        queries.add(query.trim());
        if (extraQueries != null) {
            for (String q : extraQueries) {
                if (q != null && !q.isBlank() && queries.stream().noneMatch(x -> x.equalsIgnoreCase(q.trim()))) {
                    queries.add(q.trim());
                }
            }
        }

        int perQueryLimit = requestRerank || crossEncoder.enabled()
            ? resolveCandidateK(k)
            : (queries.size() > 1
                ? Math.min(k * Math.max(props.getSearch().getMultiQueryCandidateMultiplier(), 1),
                    props.getSearch().getMaxTopK() * Math.max(props.getSearch().getCandidateMultiplier(), 1))
                : (MODE_HYBRID.equals(m) ? resolveCandidateK(k) : k));

        List<List<Map<String, Object>>> channelHits = new ArrayList<>();
        for (String q : queries) {
            channelHits.add(retrieveOne(tenantId, q, m, perQueryLimit, colIds));
        }
        if (hydePassage != null && !hydePassage.isBlank()) {
            // HyDE：假想答案只走 dense，补语义缺口
            List<Map<String, Object>> hydeHits = store.search(tenantId, embed(hydePassage), perQueryLimit, colIds)
                .stream().map(this::asHit).toList();
            for (Map<String, Object> h : hydeHits) {
                h.put("hyde", true);
            }
            channelHits.add(hydeHits);
        }

        List<Map<String, Object>> hits = fuseChannels(channelHits, perQueryLimit);

        boolean doGraph = graphExpand != null ? graphExpand : props.getSearch().isGraphExpand();
        if (doGraph) {
            hits = expandGraph(tenantId, hits, k * 2);
        }
        if (props.getSearch().isExpandParent()) {
            hits = expandParents(tenantId, hits);
        }
        if (requestRerank || crossEncoder.enabled()) {
            hits = crossEncoder.rerank(query.trim(), hits);
        }
        if (hits.size() > k) {
            hits = new ArrayList<>(hits.subList(0, k));
        }

        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("status", "OK");
        vo.put("query", query.trim());
        vo.put("queries", queries);
        vo.put("hyde", hydePassage != null && !hydePassage.isBlank());
        vo.put("graphExpand", doGraph);
        vo.put("tenantId", tenantId);
        vo.put("mode", m);
        vo.put("collectionCodes", collectionCodes == null ? List.of("default") : collectionCodes);
        vo.put("embeddingModel", props.getEmbedding().getModel());
        vo.put("tookMs", System.currentTimeMillis() - t0);
        vo.put("hits", hits);
        return vo;
    }

    private List<Map<String, Object>> retrieveOne(long tenantId, String query, String m, int limit,
                                                   List<Long> colIds) {
        if (MODE_SPARSE.equals(m)) {
            return store.searchSparse(tenantId, query, limit, props.getSearch().getSparseMinScore(), colIds)
                .stream().map(this::asHit).toList();
        }
        if (MODE_BM25.equals(m)) {
            return store.searchBm25(tenantId, query, limit, colIds).stream().map(this::asHit).toList();
        }
        if (MODE_HYBRID.equals(m)) {
            List<Map<String, Object>> dense = store.search(tenantId, embed(query), limit, colIds);
            List<Map<String, Object>> bm25 = store.searchBm25(tenantId, query, limit, colIds);
            List<Map<String, Object>> sparse = store.searchSparse(tenantId, query, limit,
                props.getSearch().getSparseMinScore(), colIds);
            return fuseThree(dense, bm25, sparse, limit);
        }
        return store.search(tenantId, embed(query), limit, colIds).stream().map(this::asHit).toList();
    }

    /** 多路查询结果再做一次 RRF（跨查询去重） */
    private List<Map<String, Object>> fuseChannels(List<List<Map<String, Object>>> channels, int limit) {
        if (channels.isEmpty()) {
            return List.of();
        }
        if (channels.size() == 1) {
            List<Map<String, Object>> only = channels.get(0);
            return only.size() > limit ? new ArrayList<>(only.subList(0, limit)) : new ArrayList<>(only);
        }
        int smooth = Math.max(props.getSearch().getRrfK(), 1);
        Map<String, Map<String, Object>> acc = new LinkedHashMap<>();
        for (int c = 0; c < channels.size(); c++) {
            List<Map<String, Object>> rows = channels.get(c);
            for (int i = 0; i < rows.size(); i++) {
                Map<String, Object> row = rows.get(i);
                String key = keyOfHit(row);
                Map<String, Object> h = acc.get(key);
                if (h == null) {
                    h = new LinkedHashMap<>(row);
                    h.put("rrfScore", 0.0);
                    acc.put(key, h);
                }
                h.put("rrfScore", toDouble(h.get("rrfScore")) + 1.0 / (smooth + i + 1));
                h.put("q" + c + "Rank", i + 1);
            }
        }
        List<Map<String, Object>> fused = new ArrayList<>(acc.values());
        fused.sort(Comparator.comparingDouble((Map<String, Object> h) -> toDouble(h.get("rrfScore"))).reversed());
        if (fused.size() > limit) {
            fused = new ArrayList<>(fused.subList(0, limit));
        }
        for (Map<String, Object> h : fused) {
            h.put("score", round(h.get("rrfScore")));
            h.remove("rrfScore");
        }
        return fused;
    }

    /** 同文档邻接 + 同 parent 兄弟 → 轻量图扩展 */
    private List<Map<String, Object>> expandGraph(long tenantId, List<Map<String, Object>> hits, int maxTotal) {
        Map<String, Map<String, Object>> acc = new LinkedHashMap<>();
        for (Map<String, Object> h : hits) {
            acc.put(keyOfHit(h), new LinkedHashMap<>(h));
        }
        int window = Math.max(0, props.getSearch().getGraphNeighborWindow());
        int siblingLimit = Math.max(0, props.getSearch().getGraphSiblingLimit());
        for (Map<String, Object> seed : hits) {
            Long chunkId = toLong(seed.get("chunkId"));
            Long docId = toLong(seed.get("documentId"));
            Integer seq = seed.get("seqNo") instanceof Number n ? n.intValue() : null;
            Long parentId = toLong(seed.get("parentId"));
            if (docId != null && seq != null && window > 0) {
                for (Map<String, Object> n : store.neighborLeaves(tenantId, docId, seq, window, chunkId)) {
                    Map<String, Object> hit = asHit(n);
                    hit.put("graph", "neighbor");
                    acc.putIfAbsent(keyOfHit(hit), hit);
                }
            }
            if (parentId != null && parentId > 0 && siblingLimit > 0) {
                for (Map<String, Object> n : store.siblingLeaves(tenantId, parentId, chunkId, siblingLimit)) {
                    Map<String, Object> hit = asHit(n);
                    hit.put("graph", "sibling");
                    acc.putIfAbsent(keyOfHit(hit), hit);
                }
            }
        }
        List<Map<String, Object>> out = new ArrayList<>(acc.values());
        if (out.size() > maxTotal) {
            out = new ArrayList<>(out.subList(0, maxTotal));
        }
        return out;
    }

    private static String keyOfHit(Map<String, Object> h) {
        Object cid = h.get("chunkId");
        if (cid == null) {
            cid = h.get("chunk_id");
        }
        if (cid != null) {
            return "c" + cid;
        }
        return String.valueOf(h.get("documentId")) + "#" + h.get("seqNo");
    }

    private static Long toLong(Object o) {
        if (o instanceof Number n) {
            return n.longValue();
        }
        return null;
    }

    public Map<String, Object> debug(Long tenantId, String query, Integer topK, Integer candidateK) {
        return debug(tenantId, query, topK, candidateK, null);
    }

    public Map<String, Object> debug(Long tenantId, String query, Integer topK, Integer candidateK,
                                     List<String> collectionCodes) {
        validate(tenantId, query);
        int k = resolveTopK(topK);
        int cand = candidateK != null && candidateK > 0
            ? Math.min(candidateK, props.getSearch().getMaxTopK() * props.getSearch().getCandidateMultiplier())
            : resolveCandidateK(k);
        List<Long> colIds = store.resolveCollectionIds(tenantId, collectionCodes);
        double minScore = props.getSearch().getSparseMinScore();

        long t0 = System.currentTimeMillis();
        float[] qvec = embed(query);
        long td = System.currentTimeMillis();
        List<Map<String, Object>> dense = store.search(tenantId, qvec, cand, colIds);
        long denseMs = System.currentTimeMillis() - td;

        long tb = System.currentTimeMillis();
        List<Map<String, Object>> bm25 = store.searchBm25(tenantId, query.trim(), cand, colIds);
        long bm25Ms = System.currentTimeMillis() - tb;

        long ts = System.currentTimeMillis();
        List<Map<String, Object>> sparse = store.searchSparse(tenantId, query.trim(), cand, minScore, colIds);
        long sparseMs = System.currentTimeMillis() - ts;

        long tf = System.currentTimeMillis();
        List<Map<String, Object>> hybrid = fuseThree(dense, bm25, sparse, k);
        long fuseMs = System.currentTimeMillis() - tf;

        Map<String, Object> timings = new LinkedHashMap<>();
        timings.put("denseMs", denseMs);
        timings.put("bm25Ms", bm25Ms);
        timings.put("sparseMs", sparseMs);
        timings.put("fuseMs", fuseMs);

        Map<String, Object> config = new LinkedHashMap<>();
        config.put("topK", k);
        config.put("candidateK", cand);
        config.put("sparseMinScore", minScore);
        config.put("rrfK", props.getSearch().getRrfK());
        config.put("embeddingModel", props.getEmbedding().getModel());

        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("status", "OK");
        vo.put("query", query.trim());
        vo.put("tenantId", tenantId);
        vo.put("tookMs", System.currentTimeMillis() - t0);
        vo.put("config", config);
        vo.put("timings", timings);
        vo.put("dense", dense.stream().map(this::asHit).toList());
        vo.put("bm25", bm25.stream().map(this::asHit).toList());
        vo.put("sparse", sparse.stream().map(this::asHit).toList());
        vo.put("hybrid", hybrid);
        return vo;
    }

    private List<Map<String, Object>> fuseThree(List<Map<String, Object>> dense,
                                                List<Map<String, Object>> bm25,
                                                List<Map<String, Object>> sparse,
                                                int limit) {
        int smooth = Math.max(props.getSearch().getRrfK(), 1);
        Map<String, Map<String, Object>> acc = new LinkedHashMap<>();
        addRank(acc, dense, "dense", smooth);
        addRank(acc, bm25, "bm25", smooth);
        addRank(acc, sparse, "sparse", smooth);

        List<Map<String, Object>> fused = new ArrayList<>(acc.values());
        fused.sort(Comparator.comparingDouble((Map<String, Object> h) -> toDouble(h.get("rrfScore"))).reversed());
        if (fused.size() > limit) {
            fused = new ArrayList<>(fused.subList(0, limit));
        }
        for (Map<String, Object> h : fused) {
            h.put("score", round(h.get("rrfScore")));
            h.put("matchedBy", matchedBy(h));
            h.remove("rrfScore");
        }
        return fused;
    }

    private void addRank(Map<String, Map<String, Object>> acc, List<Map<String, Object>> rows,
                         String channel, int smooth) {
        for (int i = 0; i < rows.size(); i++) {
            Map<String, Object> row = rows.get(i);
            String key = keyOf(row);
            Map<String, Object> h = acc.get(key);
            if (h == null) {
                h = asHit(row);
                h.put("rrfScore", 0.0);
                acc.put(key, h);
            }
            h.put(channel + "Rank", i + 1);
            h.put(channel + "Score", toDouble(row.get("score")));
            h.put("rrfScore", toDouble(h.get("rrfScore")) + 1.0 / (smooth + i + 1));
        }
    }

    private List<Map<String, Object>> expandParents(long tenantId, List<Map<String, Object>> hits) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> h : hits) {
            Map<String, Object> copy = new LinkedHashMap<>(h);
            Object parentId = h.get("parentId");
            if (parentId instanceof Number n && n.longValue() > 0) {
                Map<String, Object> parent = store.getChunkById(tenantId, n.longValue());
                if (parent != null && parent.get("content") != null) {
                    copy.put("leafContent", h.get("content"));
                    copy.put("content", parent.get("content"));
                    copy.put("expandedFromParent", true);
                }
            }
            out.add(copy);
        }
        return out;
    }

    private static String matchedBy(Map<String, Object> h) {
        List<String> parts = new ArrayList<>();
        if (h.containsKey("denseRank")) parts.add("DENSE");
        if (h.containsKey("bm25Rank")) parts.add("BM25");
        if (h.containsKey("sparseRank")) parts.add("SPARSE");
        return parts.isEmpty() ? "UNKNOWN" : String.join("+", parts);
    }

    private static String keyOf(Map<String, Object> row) {
        Object cid = row.get("chunk_id");
        if (cid != null) return "c" + cid;
        return row.get("document_id") + "#" + row.get("seq_no");
    }

    private Map<String, Object> asHit(Map<String, Object> row) {
        Map<String, Object> h = new LinkedHashMap<>();
        h.put("chunkId", row.get("chunk_id"));
        h.put("documentId", row.get("document_id"));
        h.put("title", row.get("title"));
        h.put("source", row.get("source"));
        h.put("page", row.get("page"));
        h.put("seqNo", row.get("seq_no"));
        h.put("content", row.get("content"));
        h.put("score", row.get("score"));
        h.put("parentId", row.get("parent_id"));
        h.put("chunkLevel", row.get("chunk_level"));
        h.put("chunkKind", row.get("chunk_kind"));
        h.put("collectionCode", row.get("collection_code"));
        return h;
    }

    private float[] embed(String query) {
        return embeddingModel.embed(query.trim()).content().vector();
    }

    private int resolveTopK(Integer topK) {
        int k = topK == null || topK <= 0 ? props.getSearch().getDefaultTopK() : topK;
        return Math.min(k, props.getSearch().getMaxTopK());
    }

    private int resolveCandidateK(int k) {
        return Math.min(k * Math.max(props.getSearch().getCandidateMultiplier(), 1),
            props.getSearch().getMaxTopK() * Math.max(props.getSearch().getCandidateMultiplier(), 1));
    }

    public String effectiveMode(String mode) {
        return normalizeMode(mode);
    }

    /**
     * 重排是否真的可用（mode=cross_encoder 且 rerank 服务可达）。
     * 评测的 rerank 开关在不可用时是空转的 —— 矩阵对比要把这件事显式告诉调用方，别让人误读成"重排无效"。
     */
    public boolean rerankActive() {
        return crossEncoder.enabled();
    }

    private String normalizeMode(String mode) {
        String raw = mode == null || mode.isBlank() ? props.getSearch().getDefaultMode() : mode;
        if (raw == null || raw.isBlank()) {
            return MODE_HYBRID;
        }
        String m = raw.trim().toLowerCase();
        if (!MODE_DENSE.equals(m) && !MODE_SPARSE.equals(m) && !MODE_BM25.equals(m) && !MODE_HYBRID.equals(m)) {
            throw new ServiceException("mode 仅支持 dense / sparse / bm25 / hybrid");
        }
        return m;
    }

    private static void validate(Long tenantId, String query) {
        if (tenantId == null) {
            throw new ServiceException("tenantId 不能为空");
        }
        if (query == null || query.isBlank()) {
            throw new ServiceException("query 不能为空");
        }
    }

    private static Object round(Object v) {
        return Math.round(toDouble(v) * 10000.0) / 10000.0;
    }

    private static double toDouble(Object v) {
        if (v instanceof Number n) {
            return n.doubleValue();
        }
        return 0.0;
    }
}
