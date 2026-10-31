-- ============================================================
-- 阶段2 · mag_knowledge 初始 schema（pgvector）
-- 执行者：Flyway（账号 mag_knowledge_m，库 owner；运行时账号 mag_knowledge_w 仅 DML）
-- 关联：架构文档 §8.6 —— 文档元数据含 tenantId/source/embeddingModel；
--       向量记录绑定模型版本，更换 Embedding 模型必须新建迁移重建索引（禁止静默换维）。
-- ============================================================

CREATE EXTENSION IF NOT EXISTS vector;

-- 知识文档（租户隔离的事实源在 kb_document/kb_chunk 两表 tenant_id 列）
CREATE TABLE IF NOT EXISTS kb_document (
    id              BIGSERIAL PRIMARY KEY,
    tenant_id       BIGINT       NOT NULL,
    title           VARCHAR(256) NOT NULL,
    source          VARCHAR(512),
    doc_type        VARCHAR(32)  NOT NULL DEFAULT 'text',
    embedding_model VARCHAR(128) NOT NULL,
    embedding_dim   INT          NOT NULL,
    chunk_count     INT          NOT NULL DEFAULT 0,
    status          VARCHAR(16)  NOT NULL DEFAULT 'PROCESSING', -- PROCESSING/READY/FAILED
    created_by      VARCHAR(64),
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS idx_kb_document_tenant ON kb_document (tenant_id);

-- 分块 + 向量（nomic-embed-text = 768 维；HNSW 余弦索引）
CREATE TABLE IF NOT EXISTS kb_chunk (
    id              BIGSERIAL PRIMARY KEY,
    document_id     BIGINT      NOT NULL REFERENCES kb_document (id) ON DELETE CASCADE,
    tenant_id       BIGINT      NOT NULL,
    seq_no          INT         NOT NULL,
    content         TEXT        NOT NULL,
    page            INT,
    embedding       vector(768) NOT NULL,
    embedding_model VARCHAR(128) NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS idx_kb_chunk_tenant ON kb_chunk (tenant_id);
CREATE INDEX IF NOT EXISTS idx_kb_chunk_embedding ON kb_chunk USING HNSW (embedding vector_cosine_ops);

-- 入库任务留痕（阶段2 为同步执行 + 任务记录；异步化随管理端阶段）
CREATE TABLE IF NOT EXISTS kb_ingest_task (
    id          BIGSERIAL PRIMARY KEY,
    tenant_id   BIGINT      NOT NULL,
    document_id BIGINT,
    status      VARCHAR(16) NOT NULL DEFAULT 'RUNNING', -- RUNNING/SUCCEEDED/FAILED
    chunk_count INT         NOT NULL DEFAULT 0,
    error_msg   TEXT,
    duration_ms INT,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    finished_at TIMESTAMPTZ
);
CREATE INDEX IF NOT EXISTS idx_kb_ingest_task_tenant ON kb_ingest_task (tenant_id);

-- 运行时账号授权（仅 DML；角色由 mag-knowledge-db-init.sh 创建，本地手工建库时可能缺失 → 条件执行）
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'mag_knowledge_w') THEN
        GRANT SELECT, INSERT, UPDATE, DELETE ON kb_document, kb_chunk, kb_ingest_task TO mag_knowledge_w;
        GRANT USAGE, SELECT ON ALL SEQUENCES IN SCHEMA public TO mag_knowledge_w;
        ALTER DEFAULT PRIVILEGES IN SCHEMA public
            GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO mag_knowledge_w;
        ALTER DEFAULT PRIVILEGES IN SCHEMA public
            GRANT USAGE, SELECT ON SEQUENCES TO mag_knowledge_w;
    END IF;
END $$;
