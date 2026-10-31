package org.mag.gateway.mapper;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;

/**
 * model_usage 计量落库（阶段4-D）：替代内存计数，重启不丢。
 * 运行时账号 mag_knowledge_w 仅 DML（V1 已 GRANT）。
 */
@Repository
public class ModelUsageMapper {

    private final JdbcClient jdbc;

    public ModelUsageMapper(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public int insert(String caller, String provider, String model,
                      int promptTokens, int completionTokens, int totalTokens) {
        return jdbc.sql("""
                INSERT INTO model_usage (caller, provider, model, prompt_tokens, completion_tokens, total_tokens)
                VALUES (?, ?, ?, ?, ?, ?)
                """)
            .params(caller, provider, model, promptTokens, completionTokens, totalTokens)
            .update();
    }

    /** 近 24h 按 caller/provider/model 分组汇总 */
    public List<Map<String, Object>> summary24h() {
        return jdbc.sql("""
                SELECT caller, provider, model, COUNT(*) AS calls,
                       SUM(prompt_tokens) AS prompt_tokens,
                       SUM(completion_tokens) AS completion_tokens,
                       SUM(total_tokens) AS total_tokens
                FROM model_usage
                WHERE created_at > now() - interval '24 hours'
                GROUP BY caller, provider, model
                ORDER BY total_tokens DESC
                """)
            .query((rs, i) -> Map.<String, Object>of(
                "caller", rs.getString("caller"),
                "provider", rs.getString("provider"),
                "model", rs.getString("model"),
                "calls", rs.getLong("calls"),
                "promptTokens", rs.getLong("prompt_tokens"),
                "completionTokens", rs.getLong("completion_tokens"),
                "totalTokens", rs.getLong("total_tokens")))
            .list();
    }

    /** 全量累计 */
    public Map<String, Object> totals() {
        return jdbc.sql("""
                SELECT COUNT(*) AS calls,
                       COALESCE(SUM(prompt_tokens), 0) AS prompt_tokens,
                       COALESCE(SUM(completion_tokens), 0) AS completion_tokens,
                       COALESCE(SUM(total_tokens), 0) AS total_tokens
                FROM model_usage
                """)
            .query((rs, i) -> Map.<String, Object>of(
                "calls", rs.getLong("calls"),
                "promptTokens", rs.getLong("prompt_tokens"),
                "completionTokens", rs.getLong("completion_tokens"),
                "totalTokens", rs.getLong("total_tokens")))
            .single();
    }

    /** 最近调用明细（页面展示） */
    public List<Map<String, Object>> recent(int limit) {
        return jdbc.sql("""
                SELECT id, caller, provider, model, prompt_tokens, completion_tokens, total_tokens, created_at
                FROM model_usage ORDER BY id DESC LIMIT ?
                """)
            .param(limit)
            .query((rs, i) -> Map.<String, Object>of(
                "id", rs.getLong("id"),
                "caller", rs.getString("caller"),
                "provider", rs.getString("provider"),
                "model", rs.getString("model"),
                "promptTokens", rs.getInt("prompt_tokens"),
                "completionTokens", rs.getInt("completion_tokens"),
                "totalTokens", rs.getInt("total_tokens"),
                "createdAt", rs.getTimestamp("created_at").toInstant().toString()))
            .list();
    }

    /**
     * 时序聚合（趋势图）：bucket=hour|day，hours=回看小时数。
     * 用 generate_series 补齐空桶，避免折线断点。
     */
    public List<Map<String, Object>> timeseries(String bucket, int hours) {
        String trunc = "day".equalsIgnoreCase(bucket) ? "day" : "hour";
        return jdbc.sql("""
                WITH span AS (
                    SELECT generate_series(
                        date_trunc(?, now() - make_interval(hours => ?)),
                        date_trunc(?, now()),
                        make_interval(hours => ?)
                    ) AS bucket
                )
                SELECT s.bucket AS bucket,
                       COALESCE(u.calls, 0) AS calls,
                       COALESCE(u.prompt_tokens, 0) AS prompt_tokens,
                       COALESCE(u.completion_tokens, 0) AS completion_tokens,
                       COALESCE(u.total_tokens, 0) AS total_tokens
                FROM span s
                LEFT JOIN (
                    SELECT date_trunc(?, created_at) AS bucket, COUNT(*) AS calls,
                           SUM(prompt_tokens) AS prompt_tokens,
                           SUM(completion_tokens) AS completion_tokens,
                           SUM(total_tokens) AS total_tokens
                    FROM model_usage
                    WHERE created_at > now() - make_interval(hours => ?)
                    GROUP BY 1
                ) u ON u.bucket = s.bucket
                ORDER BY s.bucket
                """)
            .params(trunc, hours, trunc, "day".equalsIgnoreCase(trunc) ? 24 : 1, trunc, hours)
            .query((rs, i) -> Map.<String, Object>of(
                "bucket", rs.getTimestamp("bucket").toInstant().toString(),
                "calls", rs.getLong("calls"),
                "promptTokens", rs.getLong("prompt_tokens"),
                "completionTokens", rs.getLong("completion_tokens"),
                "totalTokens", rs.getLong("total_tokens")))
            .list();
    }

    /** 分布聚合：dim=model|caller|provider，按总 tokens 倒序 */
    public List<Map<String, Object>> breakdown(String dim, int hours) {
        String col = switch (dim == null ? "model" : dim.toLowerCase()) {
            case "caller" -> "caller";
            case "provider" -> "provider";
            default -> "model";
        };
        // col 来自白名单枚举，非用户输入，可直接拼接
        return jdbc.sql("""
                SELECT %s AS name, COUNT(*) AS calls,
                       SUM(prompt_tokens) AS prompt_tokens,
                       SUM(completion_tokens) AS completion_tokens,
                       SUM(total_tokens) AS total_tokens
                FROM model_usage
                WHERE created_at > now() - make_interval(hours => ?)
                GROUP BY 1 ORDER BY total_tokens DESC LIMIT 30
                """.formatted(col))
            .param(hours)
            .query((rs, i) -> Map.<String, Object>of(
                "name", rs.getString("name") == null ? "(未知)" : rs.getString("name"),
                "calls", rs.getLong("calls"),
                "promptTokens", rs.getLong("prompt_tokens"),
                "completionTokens", rs.getLong("completion_tokens"),
                "totalTokens", rs.getLong("total_tokens")))
            .list();
    }
}
