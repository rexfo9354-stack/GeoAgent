-- Stage C：应用发布时冻结 Prompt 版本（回滚可恢复）
ALTER TABLE agent_app ADD COLUMN IF NOT EXISTS prompt_version INT;

COMMENT ON COLUMN agent_app.prompt_version IS '发布/启用时冻结的 Prompt 版本号；NULL 表示跟随最新';
