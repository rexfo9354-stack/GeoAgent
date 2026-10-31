-- 模型 Provider 表（阶段4-E）：providers 从 yml 静态配置升级为 DB 表 + CRUD
-- 解析顺序：DB 优先（enabled=true），yml 兜底；启动时 ProviderSeedRunner 将 yml 播种进库（不覆盖已有）
CREATE TABLE IF NOT EXISTS model_provider (
    id              BIGSERIAL PRIMARY KEY,
    name            VARCHAR(64)  NOT NULL UNIQUE,  -- default / embedding / ...
    type            VARCHAR(32)  NOT NULL DEFAULT 'openai',
    base_url        VARCHAR(512) NOT NULL,
    api_key         VARCHAR(256),
    default_model   VARCHAR(128),
    timeout_seconds INT          NOT NULL DEFAULT 60,
    enabled         BOOLEAN      NOT NULL DEFAULT true,
    tenant_id       BIGINT       NOT NULL DEFAULT 0,
    created_by      VARCHAR(64),
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT now()
);

-- 运行时账号授权（仅 DML）
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'mag_knowledge_w') THEN
        GRANT SELECT, INSERT, UPDATE, DELETE ON model_provider TO mag_knowledge_w;
        GRANT USAGE, SELECT ON SEQUENCE model_provider_id_seq TO mag_knowledge_w;
    END IF;
END $$;
