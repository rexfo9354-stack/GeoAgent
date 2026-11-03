-- 评测指标扩展（P0）：从"只有 top1 命中率"扩到 5 指标
--   1) hit_rate        top1 命中率（沿用，正例）
--   2) recall_at_k     前 K 条是否命中文档（正例）
--   3) mrr             平均倒数排名（正例）
--   4) refusal_rate    无答案题的拒答率（负例：应判"未命中"）
--   5) config          本次运行配置快照（mode/rerank/topK/minScore），支撑 A/B 对比
-- 说明：字段全部带默认值，历史 eval_run 行不受影响（回填 0 / '{}'）。

ALTER TABLE eval_case ADD COLUMN IF NOT EXISTS negative BOOLEAN NOT NULL DEFAULT false;
ALTER TABLE eval_case ADD COLUMN IF NOT EXISTS expected_document_id BIGINT;
ALTER TABLE eval_case ADD COLUMN IF NOT EXISTS note VARCHAR(256);

COMMENT ON COLUMN eval_case.negative IS '无答案题：期望检索"未命中"/低置信，用于衡量拒答率';
COMMENT ON COLUMN eval_case.expected_document_id IS '期望命中文档 id（可选，优先于标题匹配；标题重复时更稳）';
COMMENT ON COLUMN eval_case.note IS '用例备注（标注来源/难度，便于复盘）';

ALTER TABLE eval_run ADD COLUMN IF NOT EXISTS config JSONB NOT NULL DEFAULT '{}'::jsonb;
ALTER TABLE eval_run ADD COLUMN IF NOT EXISTS recall_at_k NUMERIC(5,4) NOT NULL DEFAULT 0;
ALTER TABLE eval_run ADD COLUMN IF NOT EXISTS mrr NUMERIC(6,4) NOT NULL DEFAULT 0;
ALTER TABLE eval_run ADD COLUMN IF NOT EXISTS positive_total INT NOT NULL DEFAULT 0;
ALTER TABLE eval_run ADD COLUMN IF NOT EXISTS negative_total INT NOT NULL DEFAULT 0;
ALTER TABLE eval_run ADD COLUMN IF NOT EXISTS refusal_hits INT NOT NULL DEFAULT 0;
ALTER TABLE eval_run ADD COLUMN IF NOT EXISTS refusal_rate NUMERIC(5,4) NOT NULL DEFAULT 0;

COMMENT ON COLUMN eval_run.config IS '运行配置快照 {mode,rerank,topK,minScore}，A/B 对比用';
COMMENT ON COLUMN eval_run.recall_at_k IS '正例前 K 条命中率';
COMMENT ON COLUMN eval_run.mrr IS '正例平均倒数排名 (Mean Reciprocal Rank)';
COMMENT ON COLUMN eval_run.refusal_rate IS '负例拒答率 = refusal_hits / negative_total';

CREATE INDEX IF NOT EXISTS idx_eval_run_config ON eval_run USING gin (config);

-- 运行时账号授权（V3 已授表级权限，新增列无需重复授权；此处仅兜底幂等）
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'mag_knowledge_w') THEN
        GRANT SELECT, INSERT, UPDATE, DELETE ON eval_case, eval_run TO mag_knowledge_w;
    END IF;
END $$;
