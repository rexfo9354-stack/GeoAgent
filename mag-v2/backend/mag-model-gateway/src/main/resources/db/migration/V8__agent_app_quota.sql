-- 应用级调用配额（每小时）；NULL/0 = 不限制（走网关全局限流）
ALTER TABLE agent_app ADD COLUMN IF NOT EXISTS quota_per_hour INT;
COMMENT ON COLUMN agent_app.quota_per_hour IS '每小时调用上限；NULL 或 0 表示不限制';
