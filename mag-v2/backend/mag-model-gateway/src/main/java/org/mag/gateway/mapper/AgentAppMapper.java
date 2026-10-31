package org.mag.gateway.mapper;

import org.mag.gateway.entity.AgentApp;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public class AgentAppMapper {

    private final JdbcClient jdbc;

    public AgentAppMapper(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<AgentApp> findByAppKey(String appKey) {
        return jdbc.sql("SELECT * FROM agent_app WHERE app_key = ? AND status = 'ACTIVE'")
            .param(appKey)
            .query(AgentApp.class)
            .optional();
    }

    public Optional<AgentApp> findByApiKey(String apiKey) {
        return jdbc.sql("SELECT * FROM agent_app WHERE api_key = ? AND status = 'ACTIVE'")
            .param(apiKey)
            .query(AgentApp.class)
            .optional();
    }

    public List<AgentApp> listAll(Long tenantId) {
        return jdbc.sql("SELECT * FROM agent_app WHERE tenant_id IN (0, ?) ORDER BY id DESC")
            .param(tenantId)
            .query(AgentApp.class)
            .list();
    }

    public int insert(AgentApp a) {
        return jdbc.sql("""
                INSERT INTO agent_app (app_key, name, description, prompt_code, prompt_version, tools, knowledge,
                                       knowledge_collections, chat_provider, chat_model, knowledge_mode, rerank_mode,
                                       api_key, status, tenant_id, created_by)
                VALUES (?, ?, ?, ?, ?, ?::jsonb, ?, ?::jsonb, ?, ?, ?, ?, ?, ?, ?, ?)
                """)
            .params(a.getAppKey(), a.getName(), a.getDescription(), a.getPromptCode(), a.getPromptVersion(),
                a.getTools(), a.getKnowledge(),
                a.getKnowledgeCollections() == null ? "[\"default\"]" : a.getKnowledgeCollections(),
                a.getChatProvider(), a.getChatModel(), a.getKnowledgeMode(), a.getRerankMode(),
                a.getApiKey(), a.getStatus(), a.getTenantId(), a.getCreatedBy())
            .update();
    }

    public int update(AgentApp a) {
        return jdbc.sql("""
                UPDATE agent_app SET name = ?, description = ?, prompt_code = ?, prompt_version = ?, tools = ?::jsonb,
                       knowledge = ?, knowledge_collections = COALESCE(?::jsonb, knowledge_collections),
                       chat_provider = ?, chat_model = ?, knowledge_mode = ?, rerank_mode = ?,
                       quota_per_hour = ?, status = ?, updated_at = now()
                WHERE id = ?
                """)
            .params(a.getName(), a.getDescription(), a.getPromptCode(), a.getPromptVersion(), a.getTools(),
                a.getKnowledge(), a.getKnowledgeCollections(),
                a.getChatProvider(), a.getChatModel(), a.getKnowledgeMode(), a.getRerankMode(),
                a.getQuotaPerHour(), a.getStatus(), a.getId())
            .update();
    }

    /** 仅轮换 api_key（与通用 update 分离，避免遗漏密钥列） */
    public int updateApiKey(Long id, String apiKey) {
        return jdbc.sql("UPDATE agent_app SET api_key = ?, updated_at = now() WHERE id = ?")
            .params(apiKey, id)
            .update();
    }

    public int disable(Long id) {
        return jdbc.sql("UPDATE agent_app SET status = 'DISABLED', updated_at = now() WHERE id = ?")
            .param(id)
            .update();
    }
}
