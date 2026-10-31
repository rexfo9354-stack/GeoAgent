-- 异步任务状态扩展：PENDING 状态用于异步入库（阶段3）
-- kb_ingest_task.status 已有：RUNNING / SUCCEEDED / FAILED；新增 PENDING 为合法值
-- 本迁移仅做注释说明，无 DDL 变更（V1 已建表）

-- 若需约束 status 枚举，可执行：
-- ALTER TABLE kb_ingest_task ADD CONSTRAINT chk_task_status
--   CHECK (status IN ('PENDING', 'RUNNING', 'SUCCEEDED', 'FAILED'));
