package org.mag.gateway.mapper;

import org.mag.gateway.entity.PromptTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Repository
public class PromptTemplateMapper {

    private final JdbcClient jdbc;

    public PromptTemplateMapper(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<PromptTemplate> findByCode(String code) {
        return jdbc.sql("SELECT * FROM prompt_template WHERE code = ? AND status = 'ACTIVE'")
            .param(code)
            .query(PromptTemplate.class)
            .optional();
    }

    public List<PromptTemplate> listAll(Long tenantId) {
        return jdbc.sql("SELECT * FROM prompt_template WHERE tenant_id IN (0, ?) ORDER BY code, version DESC")
            .param(tenantId)
            .query(PromptTemplate.class)
            .list();
    }

    public int insert(PromptTemplate t) {
        return jdbc.sql("""
                INSERT INTO prompt_template (code, name, content, version, status, tenant_id, created_by)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """)
            .params(t.getCode(), t.getName(), t.getContent(), t.getVersion(),
                t.getStatus(), t.getTenantId(), t.getCreatedBy())
            .update();
    }

    /** 追加内容（自动升版） */
    public int updateContent(Long id, String content, int newVersion) {
        return jdbc.sql("UPDATE prompt_template SET content = ?, version = ?, updated_at = now() WHERE id = ?")
            .params(content, newVersion, id)
            .update();
    }

    /** 回滚：把指定历史版本内容写回当前模板，版本号继续前进（不覆盖历史） */
    public int restoreContent(Long id, String content, int newVersion) {
        return updateContent(id, content, newVersion);
    }

    public int disable(Long id) {
        return jdbc.sql("UPDATE prompt_template SET status = 'DISABLED', updated_at = now() WHERE id = ?")
            .param(id)
            .update();
    }

    // ---------- 版本历史 ----------

    public int insertVersion(String code, String name, int version, String content, String note, String createdBy) {
        return jdbc.sql("""
                INSERT INTO prompt_template_version (code, name, version, content, note, created_by)
                VALUES (?, ?, ?, ?, ?, ?)
                ON CONFLICT (code, version) DO NOTHING
                """)
            .params(code, name, version, content, note, createdBy)
            .update();
    }

    /** 版本列表（不含正文，正文按需取） */
    public List<Map<String, Object>> listVersions(String code) {
        return jdbc.sql("""
                SELECT id, code, name, version, note, created_by, created_at, length(content) AS content_length
                FROM prompt_template_version WHERE code = ? ORDER BY version DESC
                """)
            .param(code)
            .query((rs, i) -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("id", rs.getLong("id"));
                m.put("code", rs.getString("code"));
                m.put("name", rs.getString("name"));
                m.put("version", rs.getInt("version"));
                m.put("note", rs.getString("note"));
                m.put("createdBy", rs.getString("created_by"));
                m.put("createdAt", rs.getTimestamp("created_at") == null ? null
                    : rs.getTimestamp("created_at").toInstant().toString());
                m.put("contentLength", rs.getInt("content_length"));
                return m;
            })
            .list();
    }

    public Optional<Map<String, Object>> findVersion(String code, int version) {
        return jdbc.sql("""
                SELECT id, code, name, version, content, note, created_by, created_at
                FROM prompt_template_version WHERE code = ? AND version = ?
                """)
            .params(code, version)
            .query((rs, i) -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("id", rs.getLong("id"));
                m.put("code", rs.getString("code"));
                m.put("name", rs.getString("name"));
                m.put("version", rs.getInt("version"));
                m.put("content", rs.getString("content"));
                m.put("note", rs.getString("note"));
                m.put("createdBy", rs.getString("created_by"));
                m.put("createdAt", rs.getTimestamp("created_at") == null ? null
                    : rs.getTimestamp("created_at").toInstant().toString());
                return m;
            })
            .optional();
    }
}
