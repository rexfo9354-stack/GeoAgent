-- 评测扩展（P1）：多正例标注 + Recall@k 曲线 + mode/rerank 配置矩阵
--
-- 背景：V6 让一次评测能算 recall_at_k / mrr / refusal_rate，但仍有三个缺口：
--   1) 一题只能标一个正确文档 → K>1 时 Recall@K 退化成 hit@K，多相关文档场景无法定义；
--   2) 只算一个 K（=topK）→ 看不到"K 从 1 加到 5 召回是否还长"；
--   3) 一个 eval_run 只有一个配置 → dense / hybrid / hybrid+rerank 要靠人工点多次、且历史里对不上。
--
-- 本迁移只加列，不改语义、不动历史行（全部带默认值），幂等可重复执行。
-- 指标汇总写 eval_run.metrics（JSONB），单点指标列（hit_rate/recall_at_k/mrr…）继续保留以兼容看板。

-- 1. 多正例：数组为空时回退到单值列（expected_title / expected_document_id）
ALTER TABLE eval_case ADD COLUMN IF NOT EXISTS expected_titles       TEXT[]   NOT NULL DEFAULT '{}';
ALTER TABLE eval_case ADD COLUMN IF NOT EXISTS expected_document_ids BIGINT[]  NOT NULL DEFAULT '{}';

COMMENT ON COLUMN eval_case.expected_titles IS '期望命中的文档标题集合（多正例；为空则回退 expected_title）';
COMMENT ON COLUMN eval_case.expected_document_ids IS '期望命中文档 id 集合（优先于标题匹配；为空则回退 expected_document_id）';

-- 2. 历史单值回填到数组（只补空数组，不覆盖已标注的多正例）
UPDATE eval_case
   SET expected_titles = ARRAY[expected_title]
 WHERE cardinality(expected_titles) = 0
   AND expected_title IS NOT NULL
   AND expected_title <> '';

UPDATE eval_case
   SET expected_document_ids = ARRAY[expected_document_id]
 WHERE cardinality(expected_document_ids) = 0
   AND expected_document_id IS NOT NULL;

-- 3. 运行记录：配置矩阵分组 + 指标全量快照
ALTER TABLE eval_run ADD COLUMN IF NOT EXISTS batch_id UUID;
ALTER TABLE eval_run ADD COLUMN IF NOT EXISTS mode     VARCHAR(32);
ALTER TABLE eval_run ADD COLUMN IF NOT EXISTS rerank   BOOLEAN NOT NULL DEFAULT false;
ALTER TABLE eval_run ADD COLUMN IF NOT EXISTS top_k    INT     NOT NULL DEFAULT 0;
ALTER TABLE eval_run ADD COLUMN IF NOT EXISTS metrics  JSONB   NOT NULL DEFAULT '{}'::jsonb;

COMMENT ON COLUMN eval_run.batch_id IS '同一次配置矩阵评测的批次号（一次 /eval/run/matrix 一个批次）';
COMMENT ON COLUMN eval_run.metrics IS '指标快照 {recall:{k:rate}, ndcg:{k:score}, mrr, hitRate, refusalRate, positiveTotal, negativeTotal}';
COMMENT ON COLUMN eval_run.top_k IS '本次检索深度 K（recall@k 曲线的上限）';

-- 4. 按批次横向对比、按指标过滤（GIN 便于查 metrics->>''recall'' 之类）
CREATE INDEX IF NOT EXISTS idx_eval_run_batch ON eval_run (batch_id) WHERE batch_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_eval_run_metrics ON eval_run USING gin (metrics);
CREATE INDEX IF NOT EXISTS idx_eval_case_titles ON eval_case USING gin (expected_titles);

-- 5. 运行时账号授权（幂等兜底）
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'mag_knowledge_w') THEN
        GRANT SELECT, INSERT, UPDATE, DELETE ON eval_case, eval_run TO mag_knowledge_w;
    END IF;
END $$;

-- 回滚（如需）：
--   DROP INDEX IF EXISTS idx_eval_case_titles; DROP INDEX IF EXISTS idx_eval_run_metrics;
--   DROP INDEX IF EXISTS idx_eval_run_batch;
--   ALTER TABLE eval_run DROP COLUMN IF EXISTS metrics, DROP COLUMN IF EXISTS top_k,
--                          DROP COLUMN IF EXISTS rerank, DROP COLUMN IF EXISTS mode,
--                          DROP COLUMN IF EXISTS batch_id;
--   ALTER TABLE eval_case DROP COLUMN IF EXISTS expected_document_ids, DROP COLUMN IF EXISTS expected_titles;
