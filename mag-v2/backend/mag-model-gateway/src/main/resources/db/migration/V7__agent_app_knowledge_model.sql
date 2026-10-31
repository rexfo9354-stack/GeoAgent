-- 应用绑定知识集合 + 对话 Provider/模型热切 + 检索/重排策略
ALTER TABLE agent_app ADD COLUMN IF NOT EXISTS knowledge_collections JSONB NOT NULL DEFAULT '["default"]';
ALTER TABLE agent_app ADD COLUMN IF NOT EXISTS chat_provider VARCHAR(64);
ALTER TABLE agent_app ADD COLUMN IF NOT EXISTS chat_model VARCHAR(128);
ALTER TABLE agent_app ADD COLUMN IF NOT EXISTS knowledge_mode VARCHAR(16);
ALTER TABLE agent_app ADD COLUMN IF NOT EXISTS rerank_mode VARCHAR(16);

COMMENT ON COLUMN agent_app.knowledge_collections IS '绑定的知识集合 code 列表，如 ["default","ops"]';
COMMENT ON COLUMN agent_app.chat_provider IS '对话 Provider 名（model_provider.name）；空=default';
COMMENT ON COLUMN agent_app.chat_model IS '对话模型名；空=走 Provider 默认模型';
COMMENT ON COLUMN agent_app.knowledge_mode IS '检索模式 dense|sparse|bm25|hybrid；空=服务默认';
COMMENT ON COLUMN agent_app.rerank_mode IS '重排 none|llm|cross_encoder；空=服务默认';
