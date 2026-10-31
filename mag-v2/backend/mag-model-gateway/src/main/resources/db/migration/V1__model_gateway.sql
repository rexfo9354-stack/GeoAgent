-- 模型用量表（阶段3 model-gateway）
CREATE TABLE IF NOT EXISTS model_usage (
    id          BIGSERIAL PRIMARY KEY,
    caller      VARCHAR(64)  NOT NULL,
    provider    VARCHAR(32)  NOT NULL,
    model       VARCHAR(64)  NOT NULL,
    prompt_tokens     INT DEFAULT 0,
    completion_tokens INT DEFAULT 0,
    total_tokens      INT DEFAULT 0,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_model_usage_caller ON model_usage (caller, created_at);
CREATE INDEX IF NOT EXISTS idx_model_usage_model  ON model_usage (model, created_at);
