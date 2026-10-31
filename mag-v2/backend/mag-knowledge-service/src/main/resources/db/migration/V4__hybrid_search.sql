-- ============================================================
-- 阶段5 P0 · 混合检索：pg_trgm 稀疏索引
-- 中文无原生分词，稀疏侧采用 trigram 的 word_similarity
-- （短 query 对长 chunk 的局部相似度；similarity 会被长文长度稀释，实测 0.019，不可用）。
-- dense = pgvector HNSW；sparse = GIN(gin_trgm_ops)；融合在应用层 RRF。
-- ============================================================

CREATE EXTENSION IF NOT EXISTS pg_trgm;

CREATE INDEX IF NOT EXISTS idx_kb_chunk_content_trgm
    ON kb_chunk USING GIN (content gin_trgm_ops);
