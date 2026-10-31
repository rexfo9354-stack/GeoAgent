-- ============================================================
-- 阶段8 · 多集合 + 真全文(BM25 风格) + 父子块元数据
-- BM25：CJK 插空 + simple 分词 + GIN(tsvector) + ts_rank_cd（PG 内建全文，非 Elasticsearch）
-- ============================================================

CREATE TABLE IF NOT EXISTS kb_collection (
    id               BIGSERIAL PRIMARY KEY,
    tenant_id        BIGINT       NOT NULL,
    code             VARCHAR(64)  NOT NULL,
    name             VARCHAR(128) NOT NULL,
    description      TEXT,
    embedding_model  VARCHAR(128),
    embedding_dim    INT,
    chunk_strategy   VARCHAR(32)  NOT NULL DEFAULT 'parent_child',
    status           VARCHAR(16)  NOT NULL DEFAULT 'ACTIVE',
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at       TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    UNIQUE (tenant_id, code)
);

INSERT INTO kb_collection (tenant_id, code, name, description, chunk_strategy)
VALUES (0, 'default', '默认知识库', '系统默认集合', 'parent_child'),
       (1, 'default', '默认知识库', '系统默认集合', 'parent_child')
ON CONFLICT (tenant_id, code) DO NOTHING;

INSERT INTO kb_collection (tenant_id, code, name, description, chunk_strategy)
SELECT DISTINCT d.tenant_id, 'default', '默认知识库', '系统默认集合', 'parent_child'
FROM kb_document d
WHERE NOT EXISTS (
    SELECT 1 FROM kb_collection c WHERE c.tenant_id = d.tenant_id AND c.code = 'default'
);

ALTER TABLE kb_document ADD COLUMN IF NOT EXISTS collection_id BIGINT REFERENCES kb_collection (id);
ALTER TABLE kb_document ADD COLUMN IF NOT EXISTS chunk_strategy VARCHAR(32);

UPDATE kb_document d
SET collection_id = c.id
FROM kb_collection c
WHERE c.tenant_id = d.tenant_id AND c.code = 'default' AND d.collection_id IS NULL;

ALTER TABLE kb_chunk ADD COLUMN IF NOT EXISTS collection_id BIGINT;
ALTER TABLE kb_chunk ADD COLUMN IF NOT EXISTS parent_id BIGINT REFERENCES kb_chunk (id) ON DELETE CASCADE;
ALTER TABLE kb_chunk ADD COLUMN IF NOT EXISTS chunk_level VARCHAR(16) NOT NULL DEFAULT 'leaf';
ALTER TABLE kb_chunk ADD COLUMN IF NOT EXISTS chunk_kind VARCHAR(16) NOT NULL DEFAULT 'text';
ALTER TABLE kb_chunk ADD COLUMN IF NOT EXISTS content_tsv tsvector;

-- 父块可不落向量；检索默认只打 leaf
ALTER TABLE kb_chunk ALTER COLUMN embedding DROP NOT NULL;
ALTER TABLE kb_chunk ALTER COLUMN embedding_model DROP NOT NULL;

UPDATE kb_chunk c
SET collection_id = d.collection_id
FROM kb_document d
WHERE d.id = c.document_id AND c.collection_id IS NULL;

-- CJK 字符间插空，便于 simple 分词近似中文词项
CREATE OR REPLACE FUNCTION mag_cjk_space(t text)
RETURNS text
LANGUAGE plpgsql
IMMUTABLE
AS $$
DECLARE
    i int;
    ch text;
    out text := '';
    prev_cjk boolean := false;
    cur_cjk boolean;
BEGIN
    IF t IS NULL OR t = '' THEN
        RETURN '';
    END IF;
    FOR i IN 1..char_length(t) LOOP
        ch := substr(t, i, 1);
        cur_cjk := ch ~ '[\u4e00-\u9fff]';
        IF i > 1 AND (prev_cjk OR cur_cjk) THEN
            out := out || ' ';
        END IF;
        out := out || ch;
        prev_cjk := cur_cjk;
    END LOOP;
    RETURN out;
END;
$$;

CREATE OR REPLACE FUNCTION kb_chunk_tsv_update()
RETURNS trigger
LANGUAGE plpgsql
AS $$
BEGIN
    NEW.content_tsv := to_tsvector('simple', mag_cjk_space(COALESCE(NEW.content, '')));
    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_kb_chunk_tsv ON kb_chunk;
CREATE TRIGGER trg_kb_chunk_tsv
    BEFORE INSERT OR UPDATE OF content ON kb_chunk
    FOR EACH ROW EXECUTE FUNCTION kb_chunk_tsv_update();

UPDATE kb_chunk
SET content_tsv = to_tsvector('simple', mag_cjk_space(content))
WHERE content_tsv IS NULL;

CREATE INDEX IF NOT EXISTS idx_kb_chunk_tsv ON kb_chunk USING GIN (content_tsv);
CREATE INDEX IF NOT EXISTS idx_kb_chunk_collection ON kb_chunk (collection_id);
CREATE INDEX IF NOT EXISTS idx_kb_chunk_level ON kb_chunk (chunk_level);
CREATE INDEX IF NOT EXISTS idx_kb_document_collection ON kb_document (collection_id);

DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'mag_knowledge_w') THEN
        GRANT SELECT, INSERT, UPDATE, DELETE ON kb_collection TO mag_knowledge_w;
        GRANT USAGE, SELECT ON SEQUENCE kb_collection_id_seq TO mag_knowledge_w;
    END IF;
END $$;
