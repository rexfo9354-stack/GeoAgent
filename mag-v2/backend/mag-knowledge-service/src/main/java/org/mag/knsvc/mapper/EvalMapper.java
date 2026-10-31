package org.mag.knsvc.mapper;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 检索评测持久化（阶段4-F）：eval_case / eval_run，租户隔离。
 */
@Repository
public class EvalMapper {

    private final JdbcClient jdbc;

    public EvalMapper(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    // ---------- 用例 ----------

    public List<Map<String, Object>> listCases(long tenantId) {
        return jdbc.sql("SELECT * FROM eval_case WHERE tenant_id = ? ORDER BY id")
            .param(tenantId)
            .query((rs, i) -> Map.<String, Object>of(
                "id", rs.getLong("id"),
                "tenantId", rs.getLong("tenant_id"),
                "question", rs.getString("question"),
                "expectedTitle", rs.getString("expected_title"),
                "createdAt", rs.getTimestamp("created_at").toInstant().toString()))
            .list();
    }

    public int insertCase(long tenantId, String question, String expectedTitle) {
        return jdbc.sql("INSERT INTO eval_case (tenant_id, question, expected_title) VALUES (?, ?, ?)")
            .params(tenantId, question, expectedTitle)
            .update();
    }

    /** 删除限当前租户（防跨租户删除） */
    public int deleteCase(long tenantId, long id) {
        return jdbc.sql("DELETE FROM eval_case WHERE id = ? AND tenant_id = ?")
            .params(id, tenantId)
            .update();
    }

    // ---------- 运行记录 ----------

    public long insertRun(long tenantId, int total, int top1Hits, BigDecimal hitRate, String detailJson) {
        return jdbc.sql("""
                INSERT INTO eval_run (tenant_id, total, top1_hits, hit_rate, detail)
                VALUES (?, ?, ?, ?, ?::jsonb) RETURNING id
                """)
            .params(tenantId, total, top1Hits, hitRate, detailJson)
            .query(Long.class)
            .single();
    }

    public List<Map<String, Object>> listRuns(long tenantId) {
        return jdbc.sql("""
                SELECT id, tenant_id, total, top1_hits, hit_rate, created_at
                FROM eval_run WHERE tenant_id = ? ORDER BY id DESC LIMIT 50
                """)
            .param(tenantId)
            .query((rs, i) -> Map.<String, Object>of(
                "id", rs.getLong("id"),
                "tenantId", rs.getLong("tenant_id"),
                "total", rs.getInt("total"),
                "top1Hits", rs.getInt("top1_hits"),
                "hitRate", rs.getBigDecimal("hit_rate"),
                "createdAt", rs.getTimestamp("created_at").toInstant().toString()))
            .list();
    }

    /** 详情限当前租户 */
    public Optional<Map<String, Object>> findRun(long tenantId, long id) {
        return jdbc.sql("SELECT * FROM eval_run WHERE id = ? AND tenant_id = ?")
            .params(id, tenantId)
            .query((rs, i) -> Map.<String, Object>of(
                "id", rs.getLong("id"),
                "tenantId", rs.getLong("tenant_id"),
                "total", rs.getInt("total"),
                "top1Hits", rs.getInt("top1_hits"),
                "hitRate", rs.getBigDecimal("hit_rate"),
                "detail", rs.getString("detail"),
                "createdAt", rs.getTimestamp("created_at").toInstant().toString()))
            .optional();
    }
}
