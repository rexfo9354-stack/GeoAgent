-- Prompt 模板版本历史（阶段5-Dify 对标）：每次保存留档，支持版本对比与回滚参考
CREATE TABLE IF NOT EXISTS prompt_template_version (
    id          BIGSERIAL PRIMARY KEY,
    code        VARCHAR(64)  NOT NULL,
    name        VARCHAR(128),
    version     INT          NOT NULL,
    content     TEXT         NOT NULL,
    note        VARCHAR(256),
    created_by  VARCHAR(64),
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_prompt_version ON prompt_template_version (code, version);
CREATE INDEX IF NOT EXISTS idx_prompt_version_code ON prompt_template_version (code, version DESC);

-- 运行时账号授权（仅 DML）
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'mag_knowledge_w') THEN
        GRANT SELECT, INSERT, UPDATE, DELETE ON prompt_template_version TO mag_knowledge_w;
        GRANT USAGE, SELECT ON SEQUENCE prompt_template_version_id_seq TO mag_knowledge_w;
    END IF;
END $$;

-- 将既有 prompt_template 现状回填为 v1 历史（幂等）
INSERT INTO prompt_template_version (code, name, version, content, note, created_by, created_at)
SELECT t.code, t.name, t.version, t.content, '回填当前版本', t.created_by, t.updated_at
FROM prompt_template t
WHERE NOT EXISTS (
    SELECT 1 FROM prompt_template_version v WHERE v.code = t.code AND v.version = t.version
);
