package org.mag.knsvc.mapper;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * 检索评测持久化（阶段4-F / P0 / P1）：eval_case / eval_run，租户隔离。
 *
 * <p>指标：hit_rate（top1）、recall_at_k、mrr、refusal_rate（负例拒答）；V7 起另有
 * metrics（Recall@k 曲线 + nDCG@k 全量快照）与 batch_id（一次配置矩阵一个批次）。</p>
 */
@Repository
public class EvalMapper {

    private final JdbcClient jdbc;

    public EvalMapper(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    // ---------- 用例 ----------

    public List<Map<String, Object>> listCases(long tenantId) {
        return jdbc.sql("""
                SELECT id, tenant_id, question, expected_title, negative, expected_document_id, note,
                       expected_titles, expected_document_ids, created_at
                FROM eval_case WHERE tenant_id = ? ORDER BY id
                """)
            .param(tenantId)
            .query((rs, i) -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("id", rs.getLong("id"));
                m.put("tenantId", rs.getLong("tenant_id"));
                m.put("question", rs.getString("question"));
                m.put("expectedTitle", rs.getString("expected_title"));
                m.put("negative", rs.getBoolean("negative"));
                long docId = rs.getLong("expected_document_id");
                m.put("expectedDocumentId", rs.wasNull() ? null : docId);
                m.put("expectedTitles", textArray(rs.getArray("expected_titles")));
                m.put("expectedDocumentIds", longArray(rs.getArray("expected_document_ids")));
                m.put("note", rs.getString("note"));
                m.put("createdAt", rs.getTimestamp("created_at").toInstant().toString());
                return m;
            })
            .list();
    }

    public int insertCase(CaseRow r) {
        return jdbc.sql("""
                INSERT INTO eval_case (tenant_id, question, expected_title, negative, expected_document_id,
                                       expected_titles, expected_document_ids)
                VALUES (?, ?, ?, ?, ?, ?::text[], ?::bigint[])
                """)
            .params(r.tenantId(), r.question(), r.expectedTitle(), r.negative(), r.expectedDocumentId(),
                pgTextArray(r.expectedTitles()), pgBigintArray(r.expectedDocumentIds()))
            .update();
    }

    /** 批量导入（同租户、逐条 INSERT，不做事务内大批量；用例量级为百级） */
    public int insertCases(List<CaseRow> rows) {
        int n = 0;
        for (CaseRow r : rows) {
            n += insertCase(r);
        }
        return n;
    }

    /** 删除限当前租户（防跨租户删除） */
    public int deleteCase(long tenantId, long id) {
        return jdbc.sql("DELETE FROM eval_case WHERE id = ? AND tenant_id = ?")
            .params(id, tenantId)
            .update();
    }

    // ---------- 运行记录 ----------

    /** 一次评测的入库快照（避免长参数列表） */
    public record RunInsert(long tenantId, int total, int top1Hits, BigDecimal hitRate,
                            BigDecimal recallAtK, BigDecimal mrr,
                            int positiveTotal, int negativeTotal, int refusalHits, BigDecimal refusalRate,
                            String configJson, String detailJson,
                            UUID batchId, String mode, boolean rerank, int topK, String metricsJson) {
    }

    /** 用例导入行；数组字段为空时回退单值字段（读侧同样回退，双写便于兼容旧数据） */
    public record CaseRow(long tenantId, String question, String expectedTitle,
                          boolean negative, Long expectedDocumentId,
                          List<String> expectedTitles, List<Long> expectedDocumentIds) {
    }

    public long insertRun(RunInsert r) {
        return jdbc.sql("""
                INSERT INTO eval_run (tenant_id, total, top1_hits, hit_rate, recall_at_k, mrr,
                                      positive_total, negative_total, refusal_hits, refusal_rate,
                                      config, detail, batch_id, mode, rerank, top_k, metrics)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?::jsonb, ?, ?, ?, ?, ?::jsonb) RETURNING id
                """)
            .params(r.tenantId(), r.total(), r.top1Hits(), r.hitRate(), r.recallAtK(), r.mrr(),
                r.positiveTotal(), r.negativeTotal(), r.refusalHits(), r.refusalRate(),
                r.configJson(), r.detailJson(),
                r.batchId(), r.mode(), r.rerank(), r.topK(), r.metricsJson())
            .query(Long.class)
            .single();
    }

    public List<Map<String, Object>> listRuns(long tenantId) {
        return jdbc.sql("""
                SELECT id, tenant_id, total, top1_hits, hit_rate, recall_at_k, mrr,
                       positive_total, negative_total, refusal_hits, refusal_rate, config, metrics,
                       batch_id, mode, rerank, top_k, created_at
                FROM eval_run WHERE tenant_id = ? ORDER BY id DESC LIMIT 50
                """)
            .param(tenantId)
            .query((rs, i) -> runRow(rs, false))
            .list();
    }

    /** 同一批次的所有配置结果，按 id 升序（即矩阵的录入顺序），用于横向对比 */
    public List<Map<String, Object>> listBatch(long tenantId, UUID batchId) {
        return jdbc.sql("""
                SELECT id, tenant_id, total, top1_hits, hit_rate, recall_at_k, mrr,
                       positive_total, negative_total, refusal_hits, refusal_rate, config, metrics,
                       batch_id, mode, rerank, top_k, created_at
                FROM eval_run WHERE tenant_id = ? AND batch_id = ? ORDER BY id
                """)
            .params(tenantId, batchId)
            .query((rs, i) -> runRow(rs, false))
            .list();
    }

    /** 详情限当前租户 */
    public Optional<Map<String, Object>> findRun(long tenantId, long id) {
        return jdbc.sql("SELECT * FROM eval_run WHERE id = ? AND tenant_id = ?")
            .params(id, tenantId)
            .query((rs, i) -> runRow(rs, true))
            .optional();
    }

    private static Map<String, Object> runRow(java.sql.ResultSet rs, boolean withDetail) {
        Map<String, Object> m = new LinkedHashMap<>();
        try {
            m.put("id", rs.getLong("id"));
            m.put("tenantId", rs.getLong("tenant_id"));
            m.put("total", rs.getInt("total"));
            m.put("top1Hits", rs.getInt("top1_hits"));
            m.put("hitRate", rs.getBigDecimal("hit_rate"));
            m.put("recallAtK", rs.getBigDecimal("recall_at_k"));
            m.put("mrr", rs.getBigDecimal("mrr"));
            m.put("positiveTotal", rs.getInt("positive_total"));
            m.put("negativeTotal", rs.getInt("negative_total"));
            m.put("refusalHits", rs.getInt("refusal_hits"));
            m.put("refusalRate", rs.getBigDecimal("refusal_rate"));
            m.put("config", rs.getString("config"));
            m.put("metrics", rs.getString("metrics"));
            Object batch = rs.getObject("batch_id");
            m.put("batchId", batch == null ? null : String.valueOf(batch));
            m.put("mode", rs.getString("mode"));
            m.put("rerank", rs.getBoolean("rerank"));
            m.put("topK", rs.getInt("top_k"));
            if (withDetail) {
                m.put("detail", rs.getString("detail"));
            }
            m.put("createdAt", rs.getTimestamp("created_at").toInstant().toString());
            return m;
        } catch (java.sql.SQLException e) {
            throw new IllegalStateException("read eval_run row failed: " + e.getMessage(), e);
        }
    }

    // ---------- 数组 <-> PG 字面量 ----------

    private static List<String> textArray(java.sql.Array arr) {
        if (arr == null) {
            return List.of();
        }
        try {
            String[] raw = (String[]) arr.getArray();
            return raw == null ? List.of() : List.of(raw);
        } catch (Exception e) {
            return List.of();
        }
    }

    private static List<Long> longArray(java.sql.Array arr) {
        if (arr == null) {
            return List.of();
        }
        try {
            Object raw = arr.getArray();
            if (raw instanceof Long[] ls) {
                return List.of(ls);
            }
            if (raw instanceof Object[] os) {
                List<Long> out = new ArrayList<>(os.length);
                for (Object o : os) {
                    if (o instanceof Number n) {
                        out.add(n.longValue());
                    }
                }
                return out;
            }
            return List.of();
        } catch (Exception e) {
            return List.of();
        }
    }

    /** PG 文本数组字面量：{"a","b"}，元素内的 " 与 \ 需转义 */
    static String pgTextArray(List<String> values) {
        if (values == null || values.isEmpty()) {
            return "{}";
        }
        StringBuilder sb = new StringBuilder("{");
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append('"');
            String v = values.get(i) == null ? "" : values.get(i);
            sb.append(v.replace("\\", "\\\\").replace("\"", "\\\""));
            sb.append('"');
        }
        return sb.append('}').toString();
    }

    static String pgBigintArray(List<Long> values) {
        if (values == null || values.isEmpty()) {
            return "{}";
        }
        StringBuilder sb = new StringBuilder("{");
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            Long v = values.get(i);
            if (v != null) {
                sb.append(v);
            }
        }
        return sb.append('}').toString();
    }
}
