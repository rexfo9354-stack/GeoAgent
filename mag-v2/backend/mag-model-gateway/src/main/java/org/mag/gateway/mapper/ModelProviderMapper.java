package org.mag.gateway.mapper;

import org.mag.gateway.entity.ModelProvider;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public class ModelProviderMapper {

    private final JdbcClient jdbc;

    public ModelProviderMapper(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<ModelProvider> findByName(String name) {
        return jdbc.sql("SELECT * FROM model_provider WHERE name = ?")
            .param(name)
            .query(ModelProvider.class)
            .optional();
    }

    public List<ModelProvider> listAll() {
        return jdbc.sql("SELECT * FROM model_provider ORDER BY id")
            .query(ModelProvider.class)
            .list();
    }

    public int insert(ModelProvider p) {
        return jdbc.sql("""
                INSERT INTO model_provider (name, type, base_url, api_key, default_model, timeout_seconds, enabled, tenant_id, created_by)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """)
            .params(p.getName(), p.getType(), p.getBaseUrl(), p.getApiKey(), p.getDefaultModel(),
                p.getTimeoutSeconds() != null ? p.getTimeoutSeconds() : 60,
                p.getEnabled() != null ? p.getEnabled() : true,
                p.getTenantId() != null ? p.getTenantId() : 0L, p.getCreatedBy())
            .update();
    }

    /** apiKey 为 null 时保留原值（页面留空=不改动） */
    public int update(ModelProvider p) {
        return jdbc.sql("""
                UPDATE model_provider SET type = ?, base_url = ?,
                       api_key = COALESCE(?, api_key),
                       default_model = ?, timeout_seconds = ?, enabled = ?, updated_at = now()
                WHERE name = ?
                """)
            .params(p.getType(), p.getBaseUrl(), p.getApiKey(), p.getDefaultModel(),
                p.getTimeoutSeconds() != null ? p.getTimeoutSeconds() : 60,
                p.getEnabled() != null ? p.getEnabled() : true, p.getName())
            .update();
    }

    public int setEnabled(String name, boolean enabled) {
        return jdbc.sql("UPDATE model_provider SET enabled = ?, updated_at = now() WHERE name = ?")
            .params(enabled, name)
            .update();
    }
}
