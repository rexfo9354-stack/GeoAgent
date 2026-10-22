-- 任务 / 终端部门归属，供 @DataPermission 按 dept_id 过滤。
-- 幂等。已有行回填到创建人部门，找不到则落到 user_id=1 的部门。
USE `ry-vue`;

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'mission' AND COLUMN_NAME = 'dept_id');
SET @sql = IF(@col = 0,
    'ALTER TABLE mission ADD COLUMN dept_id BIGINT UNSIGNED NULL COMMENT ''归属部门''',
    'SELECT 1');
PREPARE s FROM @sql; EXECUTE s; DEALLOCATE PREPARE s;

SET @idx = (SELECT COUNT(*) FROM information_schema.STATISTICS
            WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'mission' AND INDEX_NAME = 'idx_mission_dept');
SET @sql = IF(@idx = 0, 'ALTER TABLE mission ADD KEY idx_mission_dept (dept_id)', 'SELECT 1');
PREPARE s FROM @sql; EXECUTE s; DEALLOCATE PREPARE s;

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'device' AND COLUMN_NAME = 'dept_id');
SET @sql = IF(@col = 0,
    'ALTER TABLE device ADD COLUMN dept_id BIGINT UNSIGNED NULL COMMENT ''归属部门''',
    'SELECT 1');
PREPARE s FROM @sql; EXECUTE s; DEALLOCATE PREPARE s;

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'device' AND COLUMN_NAME = 'created_by');
SET @sql = IF(@col = 0,
    'ALTER TABLE device ADD COLUMN created_by VARCHAR(64) NULL COMMENT ''创建人用户名''',
    'SELECT 1');
PREPARE s FROM @sql; EXECUTE s; DEALLOCATE PREPARE s;

SET @idx = (SELECT COUNT(*) FROM information_schema.STATISTICS
            WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'device' AND INDEX_NAME = 'idx_device_dept');
SET @sql = IF(@idx = 0, 'ALTER TABLE device ADD KEY idx_device_dept (dept_id)', 'SELECT 1');
PREPARE s FROM @sql; EXECUTE s; DEALLOCATE PREPARE s;

UPDATE mission m
LEFT JOIN sys_user u
  ON u.user_name = m.created_by COLLATE utf8mb4_0900_ai_ci
 AND u.del_flag = '0'
SET m.dept_id = COALESCE(u.dept_id, (SELECT dept_id FROM sys_user WHERE user_id = 1 LIMIT 1))
WHERE m.dept_id IS NULL;

UPDATE device
SET dept_id = (SELECT dept_id FROM sys_user WHERE user_id = 1 LIMIT 1)
WHERE dept_id IS NULL;

UPDATE device
SET created_by = 'admin'
WHERE created_by IS NULL OR created_by = '';
