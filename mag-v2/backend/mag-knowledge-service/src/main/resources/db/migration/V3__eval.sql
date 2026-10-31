-- 检索评测（阶段4-F）：评测用例 + 运行记录（top1 命中率）
CREATE TABLE IF NOT EXISTS eval_case (
    id              BIGSERIAL PRIMARY KEY,
    tenant_id       BIGINT       NOT NULL,
    question        TEXT         NOT NULL,
    expected_title  VARCHAR(256) NOT NULL,  -- 期望 top1 命中的文档标题（精确匹配）
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS idx_eval_case_tenant ON eval_case (tenant_id);

CREATE TABLE IF NOT EXISTS eval_run (
    id          BIGSERIAL PRIMARY KEY,
    tenant_id   BIGINT      NOT NULL,
    total       INT         NOT NULL DEFAULT 0,
    top1_hits   INT         NOT NULL DEFAULT 0,
    hit_rate    NUMERIC(5,4) NOT NULL DEFAULT 0,
    detail      JSONB       NOT NULL DEFAULT '[]',  -- 逐题结果 [{question,expected,actual,score,hit}]
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS idx_eval_run_tenant ON eval_run (tenant_id, created_at);

-- 运行时账号授权（仅 DML）
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'mag_knowledge_w') THEN
        GRANT SELECT, INSERT, UPDATE, DELETE ON eval_case, eval_run TO mag_knowledge_w;
        GRANT USAGE, SELECT ON SEQUENCE eval_case_id_seq TO mag_knowledge_w;
        GRANT USAGE, SELECT ON SEQUENCE eval_run_id_seq TO mag_knowledge_w;
    END IF;
END $$;
