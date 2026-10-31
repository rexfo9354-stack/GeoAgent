-- Prompt 模板表（阶段3 prompt 管理）
CREATE TABLE IF NOT EXISTS prompt_template (
    id          BIGSERIAL PRIMARY KEY,
    code        VARCHAR(64)  NOT NULL UNIQUE,
    name        VARCHAR(128) NOT NULL,
    content     TEXT         NOT NULL,
    version     INT          NOT NULL DEFAULT 1,
    status      VARCHAR(16)  NOT NULL DEFAULT 'ACTIVE',
    tenant_id   BIGINT       NOT NULL DEFAULT 0,
    created_by  VARCHAR(64),
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_prompt_code ON prompt_template (code, status);

-- 应用发布表（阶段3 应用管理）
CREATE TABLE IF NOT EXISTS agent_app (
    id          BIGSERIAL PRIMARY KEY,
    app_key     VARCHAR(64)  NOT NULL UNIQUE,
    name        VARCHAR(128) NOT NULL,
    description TEXT,
    prompt_code VARCHAR(64)  NOT NULL DEFAULT 'default',
    tools       JSONB        NOT NULL DEFAULT '[]',
    knowledge   BOOLEAN      NOT NULL DEFAULT false,
    api_key     VARCHAR(128) NOT NULL UNIQUE,
    status      VARCHAR(16)  NOT NULL DEFAULT 'ACTIVE',
    tenant_id   BIGINT       NOT NULL DEFAULT 0,
    created_by  VARCHAR(64),
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_agent_app_key ON agent_app (app_key, status);
