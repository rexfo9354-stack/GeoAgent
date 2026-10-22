-- ============================================================================
-- sys_device_telemetry 保留策略 / 容量上限（时序策略落地：继续用 MySQL）
-- ----------------------------------------------------------------------------
-- 事实源：MySQL ry-vue.sys_device_telemetry —— mag-v2 stream ingest 的唯一落库目标
--         （/mag/stream/ingest）。当前无 TTL、无分区，长期增长需定时清理。
--
-- 本脚本：
--   1) 补齐 ts 索引（时间范围查询 / 清理所需）；
--   2) 按保留天数分批删除历史遥测（默认 30 天），避免长事务与大 undo；
--   3) 可选：按行数硬上限（capacity cap）裁剪最旧数据。
--
-- 建议：Windows 计划任务或 cron 每日执行一次，例如：
--   mysql -h127.0.0.1 -P3306 -uroot -p"***" ry-vue < sql/cleanup/sys_device_telemetry_retention.sql
-- 容量上限建议：单表 <= 2000 万行 / 磁盘 <= 5GB 触发告警（见 端口与凭证清单.md §安全与时序）。
-- 回滚：数据删除不可逆；如需留存，先 mysqldump 或落到归档表。
-- ============================================================================

-- 1) ts 索引（幂等：MySQL 无 CREATE INDEX IF NOT EXISTS，先探测再加）
SET @idx_exists := (
  SELECT COUNT(*) FROM information_schema.statistics
   WHERE table_schema = DATABASE()
     AND table_name   = 'sys_device_telemetry'
     AND index_name   = 'idx_sdt_ts'
);
SET @ddl := IF(@idx_exists = 0,
  'CREATE INDEX idx_sdt_ts ON sys_device_telemetry (ts)',
  'SELECT ''idx_sdt_ts exists'' AS note');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 2) 按保留天数分批删除（默认 30 天；每批 5 万，循环至无可删）
DROP PROCEDURE IF EXISTS prune_device_telemetry;
DELIMITER $$
CREATE PROCEDURE prune_device_telemetry(IN p_retain_days INT, IN p_batch INT)
BEGIN
  DECLARE v_deleted INT DEFAULT 1;
  DECLARE v_cutoff  DATETIME(3);
  SET v_cutoff := DATE_SUB(NOW(3), INTERVAL p_retain_days DAY);
  WHILE v_deleted > 0 DO
    DELETE FROM sys_device_telemetry
     WHERE ts < v_cutoff
     ORDER BY ts
     LIMIT p_batch;
    SET v_deleted := ROW_COUNT();
    DO SLEEP(0.05);
  END WHILE;
END$$
DELIMITER ;

CALL prune_device_telemetry(30, 50000);
DROP PROCEDURE prune_device_telemetry;

-- 3) 可选：行数硬上限（capacity cap）。取消注释启用，保留最新 N 行。
--    注意 OFFSET 扫描代价随数据量增长，仅在明确需要时低频执行。
-- SET @max_rows := 20000000;
-- DELETE t FROM sys_device_telemetry t
--   JOIN (
--     SELECT id FROM sys_device_telemetry ORDER BY id DESC
--     LIMIT 18446744073709551615 OFFSET @max_rows
--   ) x ON t.id = x.id;

-- 4) 现状核对
SELECT COUNT(*) AS rows_now, MIN(ts) AS oldest_ts, MAX(ts) AS newest_ts
  FROM sys_device_telemetry;
