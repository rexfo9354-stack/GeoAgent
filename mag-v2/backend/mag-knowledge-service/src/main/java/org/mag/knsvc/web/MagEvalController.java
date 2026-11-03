package org.mag.knsvc.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.mag.common.core.R;
import org.mag.common.core.exception.ServiceException;
import org.mag.knsvc.mapper.EvalMapper;
import org.mag.knsvc.service.EvalMetrics;
import org.mag.knsvc.service.MagHybridSearchService;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 检索评测 API（/knowledge/v1/eval/**，经 MagKnowledgeKeyFilter 鉴权，阶段4-F）。
 *
 * <p>指标（同一评测集、同一份 detail 一次产出）：
 * <ul>
 *   <li>hitRate：正例 top1 命中文档</li>
 *   <li>recall@k：k∈{1,3,5,…,topK} 的召回曲线（多正例时才是真 recall，单正例等价 hit@k）</li>
 *   <li>nDCG@k：把"相关文档排得靠前"计入，比 recall 更贴近用户体感</li>
 *   <li>mrr：正例平均倒数排名</li>
 *   <li>refusalRate：负例（无答案题）被正确判"未命中/低置信"的比例</li>
 *   <li>config / batchId：运行配置快照与批次号，支撑 dense / hybrid / hybrid+rerank 的横向对比</li>
 * </ul>
 * 命中判定：优先 expectedDocumentIds / expectedDocumentId 精确匹配；否则回退标题集合 / 标题字符串。
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/knowledge/v1/eval")
public class MagEvalController {

    private static final int TOP_K_DEFAULT = 5;
    private static final int TOP_K_MAX = 20;
    /** 默认的召回曲线位置；topK 不在其中时会自动补上 */
    private static final List<Integer> DEFAULT_KS = List.of(1, 3, 5);
    /** 矩阵组合上限：防止一次点爆检索服务 */
    private static final int MATRIX_MAX_COMBOS = 12;

    private final EvalMapper mapper;
    private final MagHybridSearchService hybridSearchService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    // ---------- 用例 ----------

    @GetMapping("/cases")
    public R<List<Map<String, Object>>> cases(@RequestParam Long tenantId) {
        return R.ok(mapper.listCases(tenantId));
    }

    @PostMapping("/cases")
    public R<Map<String, Object>> createCase(@RequestBody CaseBody body) {
        mapper.insertCase(toRow(body));
        return R.ok(Map.of("ok", true));
    }

    /** 批量导入（评测集扩容用）：一次提交多条，逐条校验后入库 */
    @PostMapping("/cases/batch")
    public R<Map<String, Object>> batchCases(@RequestBody BatchBody body) {
        if (body == null || body.getTenantId() == null) {
            throw new ServiceException("tenantId 不能为空");
        }
        if (body.getCases() == null || body.getCases().isEmpty()) {
            throw new ServiceException("cases 不能为空");
        }
        List<EvalMapper.CaseRow> rows = new ArrayList<>();
        int idx = 0;
        for (CaseBody c : body.getCases()) {
            idx++;
            if (c == null) {
                throw new ServiceException("第 " + idx + " 条用例为空");
            }
            c.setTenantId(body.getTenantId());
            try {
                rows.add(toRow(c));
            } catch (ServiceException e) {
                throw new ServiceException("第 " + idx + " 条用例：" + e.getMessage());
            }
        }
        int inserted = mapper.insertCases(rows);
        return R.ok(Map.of("inserted", inserted));
    }

    @DeleteMapping("/cases/{id}")
    public R<Map<String, Object>> deleteCase(@PathVariable long id, @RequestParam Long tenantId) {
        int n = mapper.deleteCase(tenantId, id);
        return R.ok(Map.of("deleted", n));
    }

    // ---------- 运行 ----------

    /** 单配置运行：遍历租户用例 → 检索 topK → 多指标聚合（含 Recall@k 曲线）→ 落库 */
    @PostMapping("/run")
    public R<Map<String, Object>> run(@RequestBody RunBody body) {
        if (body == null || body.getTenantId() == null) {
            throw new ServiceException("tenantId 不能为空");
        }
        long tenantId = body.getTenantId();
        List<Map<String, Object>> cases = requireCases(tenantId);
        Cfg cfg = new Cfg(
            hybridSearchService.effectiveMode(body.getMode()),
            Boolean.TRUE.equals(body.getRerank()),
            resolveTopK(body.getTopK()),
            body.getMinScore(),
            resolveKs(body.getKs(), body.getTopK()));
        return R.ok(evaluate(tenantId, cases, cfg, null));
    }

    /**
     * 配置矩阵：同一评测集依次跑 modes × rerank 的组合，一个批次号串起来，便于横向对比。
     * 例：modes=[dense,hybrid]、rerank=[false,true] → 4 个 run。
     */
    @PostMapping("/run/matrix")
    public R<Map<String, Object>> runMatrix(@RequestBody MatrixBody body) {
        if (body == null || body.getTenantId() == null) {
            throw new ServiceException("tenantId 不能为空");
        }
        long tenantId = body.getTenantId();
        List<Map<String, Object>> cases = requireCases(tenantId);

        List<String> modes = body.getModes() == null || body.getModes().isEmpty()
            ? List.of("dense", "hybrid") : body.getModes();
        List<Boolean> reranks = body.getRerankOptions() == null || body.getRerankOptions().isEmpty()
            ? List.of(false, true) : body.getRerankOptions();
        int topK = resolveTopK(body.getTopK());
        int[] ks = resolveKs(body.getKs(), body.getTopK());

        int combos = modes.size() * reranks.size();
        if (combos > MATRIX_MAX_COMBOS) {
            throw new ServiceException("配置组合过多（" + combos + " > " + MATRIX_MAX_COMBOS + "），请减少 modes / rerankOptions");
        }

        UUID batchId = UUID.randomUUID();
        List<Map<String, Object>> results = new ArrayList<>();
        for (String rawMode : modes) {
            String mode;
            try {
                mode = hybridSearchService.effectiveMode(rawMode);
            } catch (RuntimeException e) {
                throw new ServiceException("不支持的 mode：" + rawMode);
            }
            for (Boolean rerank : reranks) {
                Cfg cfg = new Cfg(mode, Boolean.TRUE.equals(rerank), topK, body.getMinScore(), ks);
                try {
                    results.add(evaluate(tenantId, cases, cfg, batchId));
                } catch (RuntimeException e) {
                    log.warn("matrix combo fail mode={} rerank={}: {}", mode, rerank, e.getMessage());
                    Map<String, Object> failed = new LinkedHashMap<>();
                    failed.put("mode", mode);
                    failed.put("rerank", rerank);
                    failed.put("topK", topK);
                    failed.put("error", e.getMessage());
                    results.add(failed);
                }
            }
        }

        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("batchId", batchId.toString());
        vo.put("total", cases.size());
        vo.put("ks", ks);
        vo.put("rerankActive", hybridSearchService.rerankActive());
        vo.put("runs", results);
        vo.put("best", pickBest(results, ks.length > 0 ? ks[0] : 1));
        return R.ok(vo);
    }

    /** 批次内横向对比（按录入顺序） */
    @GetMapping("/runs/batch/{batchId}")
    public R<List<Map<String, Object>>> batch(@PathVariable String batchId, @RequestParam Long tenantId) {
        UUID id;
        try {
            id = UUID.fromString(batchId);
        } catch (IllegalArgumentException e) {
            throw new ServiceException("batchId 格式不正确");
        }
        return R.ok(mapper.listBatch(tenantId, id));
    }

    // ---------- 历史 ----------

    @GetMapping("/runs")
    public R<List<Map<String, Object>>> runs(@RequestParam Long tenantId) {
        return R.ok(mapper.listRuns(tenantId));
    }

    @GetMapping("/runs/{id}")
    public R<Map<String, Object>> runDetail(@PathVariable long id, @RequestParam Long tenantId) {
        return R.ok(mapper.findRun(tenantId, id)
            .orElseThrow(() -> new ServiceException("评测记录不存在")));
    }

    // ---------- 评测核心 ----------

    private record Cfg(String mode, boolean rerank, int topK, Double minScore, int[] ks) {}

    private List<Map<String, Object>> requireCases(long tenantId) {
        List<Map<String, Object>> cases = mapper.listCases(tenantId);
        if (cases.isEmpty()) {
            throw new ServiceException("评测用例为空，请先新增用例");
        }
        return cases;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> evaluate(long tenantId, List<Map<String, Object>> cases, Cfg cfg, UUID batchId) {
        List<Map<String, Object>> detail = new ArrayList<>();
        int positiveTotal = 0;
        int negativeTotal = 0;
        int top1Hits = 0;
        int recallHits = 0;
        int refusalHits = 0;
        double mrrSum = 0d;
        double ndcgSum = 0d;
        Map<Integer, List<Double>> recallAtK = new LinkedHashMap<>();
        Map<Integer, List<Double>> ndcgAtK = new LinkedHashMap<>();
        for (int k : cfg.ks()) {
            recallAtK.put(k, new ArrayList<>());
            ndcgAtK.put(k, new ArrayList<>());
        }

        for (Map<String, Object> c : cases) {
            String question = String.valueOf(c.get("question"));
            boolean negative = Boolean.TRUE.equals(c.get("negative"));
            List<String> relTitles = relevantTitles(c);
            List<Long> relDocIds = relevantDocIds(c);
            String expected = relTitles.isEmpty()
                ? (relDocIds.isEmpty() ? "" : relDocIds.toString())
                : String.join(" | ", relTitles);

            Map<String, Object> item = new LinkedHashMap<>();
            item.put("question", question);
            item.put("expected", expected);
            item.put("expectedTitles", relTitles);
            item.put("negative", negative);
            try {
                Map<String, Object> result = hybridSearchService.search(
                    tenantId, question, cfg.topK(), cfg.mode(), null, cfg.rerank(), null, null, null);
                List<Map<String, Object>> hits =
                    (List<Map<String, Object>>) result.getOrDefault("hits", List.of());
                Map<String, Object> top1 = hits.isEmpty() ? null : hits.get(0);
                String actual = top1 == null ? "" : String.valueOf(top1.get("title"));
                double topScore = top1 == null ? 0d : score(top1.get("score"));

                List<Integer> ranks = rankAll(hits, relTitles, relDocIds);
                int firstRank = firstHit(ranks);
                item.put("actual", actual);
                item.put("score", topScore);
                item.put("rank", firstRank);
                item.put("ranks", ranks);
                item.put("topTitles", topTitles(hits, Math.min(cfg.topK(), 5)));

                if (negative) {
                    negativeTotal++;
                    // 拒答判据：无命中，或（显式给出 minScore 时）top1 置信低于该阈值
                    boolean refused = hits.isEmpty() || (cfg.minScore() != null && topScore < cfg.minScore());
                    if (refused) {
                        refusalHits++;
                    }
                    item.put("hit", refused);
                    item.put("refused", refused);
                } else {
                    positiveTotal++;
                    int relevant = Math.max(1, Math.max(relTitles.size(), relDocIds.size()));
                    boolean top1Hit = firstRank == 0;
                    if (top1Hit) {
                        top1Hits++;
                    }
                    if (firstRank >= 0) {
                        recallHits++;
                        mrrSum += EvalMetrics.reciprocalRank(ranks);
                    }
                    ndcgSum += EvalMetrics.ndcgAtK(ranks, relevant, cfg.topK());
                    Map<String, Double> perCaseRecall = new LinkedHashMap<>();
                    Map<String, Double> perCaseNdcg = new LinkedHashMap<>();
                    for (int k : cfg.ks()) {
                        double r = EvalMetrics.recallAtK(ranks, relevant, k);
                        double n = EvalMetrics.ndcgAtK(ranks, relevant, k);
                        recallAtK.get(k).add(r);
                        ndcgAtK.get(k).add(n);
                        perCaseRecall.put(String.valueOf(k), round(r));
                        perCaseNdcg.put(String.valueOf(k), round(n));
                    }
                    item.put("recall", perCaseRecall);
                    item.put("ndcg", perCaseNdcg);
                    item.put("hit", top1Hit);
                    item.put("hitAtK", firstRank >= 0);
                }
            } catch (Exception e) {
                log.warn("eval case fail q={}: {}", question, e.getMessage());
                item.put("actual", "");
                item.put("score", 0d);
                item.put("rank", -1);
                item.put("hit", false);
                item.put("error", e.getMessage());
                if (negative) {
                    negativeTotal++;
                } else {
                    positiveTotal++;
                }
            }
            detail.add(item);
        }

        BigDecimal hitRate = ratio(top1Hits, positiveTotal);
        BigDecimal recallAtTopK = ratio(recallHits, positiveTotal);
        BigDecimal mrr = ratio4(positiveTotal == 0 ? 0d : mrrSum / positiveTotal);
        BigDecimal ndcg = ratio4(positiveTotal == 0 ? 0d : ndcgSum / positiveTotal);
        BigDecimal refusalRate = ratio(refusalHits, negativeTotal);

        Map<String, Object> recallCurve = new LinkedHashMap<>();
        Map<String, Object> ndcgCurve = new LinkedHashMap<>();
        for (int k : cfg.ks()) {
            recallCurve.put(String.valueOf(k), ratio4(EvalMetrics.mean(recallAtK.get(k))));
            ndcgCurve.put(String.valueOf(k), ratio4(EvalMetrics.mean(ndcgAtK.get(k))));
        }

        Map<String, Object> config = new LinkedHashMap<>();
        config.put("mode", cfg.mode());
        config.put("rerank", cfg.rerank());
        config.put("topK", cfg.topK());
        config.put("minScore", cfg.minScore());
        config.put("ks", cfg.ks());
        if (batchId != null) {
            config.put("batchId", batchId.toString());
        }

        Map<String, Object> metrics = new LinkedHashMap<>();
        metrics.put("positiveTotal", positiveTotal);
        metrics.put("negativeTotal", negativeTotal);
        metrics.put("hitRate", hitRate);
        metrics.put("recallAtK", recallAtTopK);
        metrics.put("mrr", mrr);
        metrics.put("ndcg", ndcg);
        metrics.put("refusalRate", refusalRate);
        metrics.put("ks", cfg.ks());
        metrics.put("recall", recallCurve);
        metrics.put("ndcgAtK", ndcgCurve);

        long runId = mapper.insertRun(new EvalMapper.RunInsert(
            tenantId, cases.size(), top1Hits, hitRate, recallAtTopK, mrr,
            positiveTotal, negativeTotal, refusalHits, refusalRate,
            toJson(config), toJson(detail),
            batchId, cfg.mode(), cfg.rerank(), cfg.topK(), toJson(metrics)));

        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("runId", runId);
        vo.put("total", cases.size());
        vo.put("positiveTotal", positiveTotal);
        vo.put("negativeTotal", negativeTotal);
        vo.put("top1Hits", top1Hits);
        vo.put("hitRate", hitRate);
        vo.put("recallAtK", recallAtTopK);
        vo.put("mrr", mrr);
        vo.put("ndcg", ndcg);
        vo.put("refusalHits", refusalHits);
        vo.put("refusalRate", refusalRate);
        vo.put("mode", cfg.mode());
        vo.put("rerank", cfg.rerank());
        vo.put("rerankActive", hybridSearchService.rerankActive());
        vo.put("topK", cfg.topK());
        vo.put("ks", cfg.ks());
        vo.put("recallCurve", recallCurve);
        vo.put("ndcgCurve", ndcgCurve);
        if (batchId != null) {
            vo.put("batchId", batchId.toString());
        }
        vo.put("config", config);
        vo.put("detail", detail);
        return vo;
    }

    /** 按第一个 k 的 Recall 挑最优配置（同分看 MRR，再同看 hitRate） */
    private static Map<String, Object> pickBest(List<Map<String, Object>> runs, int primaryK) {
        Map<String, Object> best = null;
        double bestScore = -1d;
        for (Map<String, Object> r : runs) {
            if (r.containsKey("error")) {
                continue;
            }
            double score = num(r.get("recallCurve"), String.valueOf(primaryK));
            if (score > bestScore) {
                bestScore = score;
                best = r;
            }
        }
        if (best == null) {
            return Map.of();
        }
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("mode", best.get("mode"));
        vo.put("rerank", best.get("rerank"));
        vo.put("runId", best.get("runId"));
        vo.put("recallCurve", best.get("recallCurve"));
        return vo;
    }

    @SuppressWarnings("unchecked")
    private static double num(Object curve, String key) {
        if (curve instanceof Map<?, ?> m) {
            Object v = m.get(key);
            return v instanceof Number n ? n.doubleValue() : 0d;
        }
        return 0d;
    }

    // ---------- 内部 ----------

    private EvalMapper.CaseRow toRow(CaseBody b) {
        if (b == null || b.getTenantId() == null) {
            throw new ServiceException("tenantId 不能为空");
        }
        if (b.getQuestion() == null || b.getQuestion().isBlank()) {
            throw new ServiceException("question 不能为空");
        }
        boolean negative = Boolean.TRUE.equals(b.getNegative());
        String title = b.getExpectedTitle() == null ? "" : b.getExpectedTitle().trim();
        List<String> titles = cleanTitles(b.getExpectedTitles());
        List<Long> docIds = cleanIds(b.getExpectedDocumentIds());
        if (!negative && titles.isEmpty() && docIds.isEmpty()
            && title.isBlank() && b.getExpectedDocumentId() == null) {
            throw new ServiceException("正例必须给出 expectedTitle(s) 或 expectedDocumentId(s)");
        }
        // 单值同时写进数组列，读侧统一从数组取（历史行由 V7 回填）
        if (titles.isEmpty() && !title.isBlank()) {
            titles = List.of(title);
        }
        if (docIds.isEmpty() && b.getExpectedDocumentId() != null) {
            docIds = List.of(b.getExpectedDocumentId());
        }
        return new EvalMapper.CaseRow(b.getTenantId(), b.getQuestion().trim(), title,
            negative, b.getExpectedDocumentId(), titles, docIds);
    }

    private static List<String> cleanTitles(List<String> raw) {
        if (raw == null || raw.isEmpty()) {
            return List.of();
        }
        Set<String> out = new LinkedHashSet<>();
        for (String s : raw) {
            if (s != null && !s.isBlank()) {
                out.add(s.trim());
            }
        }
        return List.copyOf(out);
    }

    private static List<Long> cleanIds(List<Long> raw) {
        if (raw == null || raw.isEmpty()) {
            return List.of();
        }
        Set<Long> out = new LinkedHashSet<>();
        for (Long v : raw) {
            if (v != null) {
                out.add(v);
            }
        }
        return List.copyOf(out);
    }

    /** 相关标题集合：优先数组列，回退单值列 */
    private static List<String> relevantTitles(Map<String, Object> c) {
        Object arr = c.get("expectedTitles");
        if (arr instanceof List<?> list && !list.isEmpty()) {
            List<String> out = new ArrayList<>();
            for (Object o : list) {
                if (o != null && !String.valueOf(o).isBlank()) {
                    out.add(String.valueOf(o));
                }
            }
            if (!out.isEmpty()) {
                return out;
            }
        }
        Object single = c.get("expectedTitle");
        return single == null || String.valueOf(single).isBlank() ? List.of() : List.of(String.valueOf(single));
    }

    /** 相关文档 id 集合：优先数组列，回退单值列 */
    private static List<Long> relevantDocIds(Map<String, Object> c) {
        Object arr = c.get("expectedDocumentIds");
        if (arr instanceof List<?> list && !list.isEmpty()) {
            List<Long> out = new ArrayList<>();
            for (Object o : list) {
                if (o instanceof Number n) {
                    out.add(n.longValue());
                }
            }
            if (!out.isEmpty()) {
                return out;
            }
        }
        Long single = toLong(c.get("expectedDocumentId"));
        return single == null ? List.of() : List.of(single);
    }

    private int resolveTopK(Integer topK) {
        if (topK == null) {
            return TOP_K_DEFAULT;
        }
        return Math.max(1, Math.min(topK, TOP_K_MAX));
    }

    /** k 集合：默认 {1,3,5}，去重排序并裁剪到 [1,topK]；topK 本身总在内 */
    static int[] resolveKs(List<Integer> raw, Integer topKRaw) {
        int topK = topKRaw == null ? TOP_K_DEFAULT : Math.max(1, Math.min(topKRaw, TOP_K_MAX));
        Set<Integer> set = new LinkedHashSet<>();
        for (Integer k : raw == null || raw.isEmpty() ? DEFAULT_KS : raw) {
            if (k != null && k >= 1 && k <= topK) {
                set.add(k);
            }
        }
        set.add(topK);
        return set.stream().mapToInt(Integer::intValue).sorted().toArray();
    }

    /** 每个相关文档在结果里的排名（0-based，-1=未命中）；docId 优先，回退标题精确匹配 */
    private static List<Integer> rankAll(List<Map<String, Object>> hits, List<String> titles, List<Long> docIds) {
        List<Integer> out = new ArrayList<>();
        if (!docIds.isEmpty()) {
            for (Long id : docIds) {
                out.add(indexOfDoc(hits, id));
            }
            return out;
        }
        for (String t : titles) {
            out.add(indexOfTitle(hits, t));
        }
        return out;
    }

    private static int indexOfDoc(List<Map<String, Object>> hits, Long docId) {
        for (int i = 0; i < hits.size(); i++) {
            if (docId.equals(toLong(hits.get(i).get("documentId")))) {
                return i;
            }
        }
        return -1;
    }

    private static int indexOfTitle(List<Map<String, Object>> hits, String title) {
        for (int i = 0; i < hits.size(); i++) {
            Object t = hits.get(i).get("title");
            if (t != null && String.valueOf(t).equals(title)) {
                return i;
            }
        }
        return -1;
    }

    /** 第一个相关文档的排名；无相关 → -1 */
    private static int firstHit(List<Integer> ranks) {
        int best = Integer.MAX_VALUE;
        for (Integer r : ranks) {
            if (r != null && r >= 0 && r < best) {
                best = r;
            }
        }
        return best == Integer.MAX_VALUE ? -1 : best;
    }

    private List<String> topTitles(List<Map<String, Object>> hits, int n) {
        List<String> out = new ArrayList<>();
        for (int i = 0; i < hits.size() && i < n; i++) {
            Object t = hits.get(i).get("title");
            out.add(t == null ? "" : String.valueOf(t));
        }
        return out;
    }

    private static double score(Object raw) {
        return raw instanceof Number n ? n.doubleValue() : 0d;
    }

    private static Long toLong(Object raw) {
        if (raw instanceof Number n) {
            return n.longValue();
        }
        if (raw == null) {
            return null;
        }
        try {
            return Long.parseLong(String.valueOf(raw));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static double round(double v) {
        return BigDecimal.valueOf(v).setScale(4, RoundingMode.HALF_UP).doubleValue();
    }

    private static BigDecimal ratio4(double v) {
        return BigDecimal.valueOf(v).setScale(4, RoundingMode.HALF_UP);
    }

    private static BigDecimal ratio(int hits, int total) {
        if (total <= 0) {
            return BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        }
        return BigDecimal.valueOf((double) hits / total).setScale(4, RoundingMode.HALF_UP);
    }

    private String toJson(Object o) {
        try {
            return objectMapper.writeValueAsString(o);
        } catch (Exception e) {
            return "[]";
        }
    }

    // ---------- 请求体 ----------

    @Data
    public static class CaseBody {
        private Long tenantId;
        private String question;
        private String expectedTitle;
        /** 多正例标题（与 expectedTitle 二选一或并给；数组优先） */
        private List<String> expectedTitles;
        /** 无答案题：期望检索未命中/低置信 */
        private Boolean negative;
        /** 期望命中文档 id（可选，优先于标题匹配） */
        private Long expectedDocumentId;
        /** 多正例文档 id（数组优先） */
        private List<Long> expectedDocumentIds;
    }

    @Data
    public static class BatchBody {
        private Long tenantId;
        private List<CaseBody> cases;
    }

    @Data
    public static class RunBody {
        private Long tenantId;
        /** dense | sparse | bm25 | hybrid；空 = 服务默认（hybrid） */
        private String mode;
        /** true = 走服务端 cross_encoder 重排（需 mag.knowledge.rerank.mode=cross_encoder 且服务可达） */
        private Boolean rerank;
        private Integer topK;
        /** 召回曲线位置，默认 [1,3,5]，会裁剪到 topK 并保证含 topK */
        private List<Integer> ks;
        /** 负例题拒答阈值：top1 分数低于此值视为"未命中"；空 = 仅按有无命中判定 */
        private Double minScore;
    }

    @Data
    public static class MatrixBody {
        private Long tenantId;
        /** 待对比的检索模式，默认 [dense, hybrid] */
        private List<String> modes;
        /** 待对比的重排开关，默认 [false, true] */
        private List<Boolean> rerankOptions;
        private Integer topK;
        private List<Integer> ks;
        private Double minScore;
    }
}
