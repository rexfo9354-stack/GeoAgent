-- ============================================================
-- 阶段0 · 六域 MySQL 账号与最小权限授权
-- 见 mag-v2/docs/PHASE0_NOTES.md §5「数据库账号一分为六」。
--
-- 政策：
--   * 每个域账号只持有所属表的权限，无 GRANT OPTION、无跨域读写。
--   * 遥测、产品、设备、任务、空间、告警各自独立 schema，并在自己的库里跑 Flyway。
--   * 身份、流程、Agent 留在 ry-vue。数据权限用的部门 id 在登录态里，领域账号不授 sys_dept。
--   * identity 域账号额外持有框架/工作流/调度表（sys_*、flow_*、sj_*、gen_* 等）：
--     这些表在阶段1 由 Identity(System) 服务独占写入。
--   * mag-server 运行时账号是 mag_server_r。mag_app 保留账号但不再持有任何库权限。
--   * mag_migrator 只改 ry-vue。六个业务库的 DDL 由各域写入账号在自己的 Flyway 里执行。
--   * 密码不在本文件中：占位符 @@MAG_*_PASSWORD@@ 由 apply_db_accounts.ps1 从本地 script/docker/.env 注入（该文件不入库）。
--
-- 执行方式：mysql -uroot -p < sql/phase0/db_accounts.sql
-- 验证方式：见文件末尾 §VERIFY（用各账号 INSERT/UPDATE 跨域表应被拒绝）。
-- ============================================================

-- ---------- 旧运行时账号。账号保留，不再授予任何库。 ----------
CREATE USER IF NOT EXISTS 'mag_app'@'%' IDENTIFIED BY '@@MAG_APP_PASSWORD@@';
ALTER USER 'mag_app'@'%' IDENTIFIED BY '@@MAG_APP_PASSWORD@@';

-- ---------- Flyway 迁移账号。只改 ry-vue；业务库 DDL 由各域写入账号执行。 ----------
CREATE USER IF NOT EXISTS 'mag_migrator'@'%' IDENTIFIED BY '@@MAG_MIGRATOR_PASSWORD@@';
ALTER USER 'mag_migrator'@'%' IDENTIFIED BY '@@MAG_MIGRATOR_PASSWORD@@';
GRANT ALL PRIVILEGES ON `ry-vue`.* TO 'mag_migrator'@'%';
-- 六个领域库由本脚本建好。属主账号在自己的库里跑 Flyway。
CREATE DATABASE IF NOT EXISTS `mag_tele` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE IF NOT EXISTS `mag_prod` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE IF NOT EXISTS `mag_device` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE IF NOT EXISTS `mag_mission` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE IF NOT EXISTS `mag_spatial` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE IF NOT EXISTS `mag_alarm` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;

-- ---------- 身份/系统域 ----------
CREATE USER IF NOT EXISTS 'mag_identity_w'@'%' IDENTIFIED BY '@@MAG_IDENTITY_PASSWORD@@';
ALTER USER 'mag_identity_w'@'%' IDENTIFIED BY '@@MAG_IDENTITY_PASSWORD@@';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`sys_user`        TO 'mag_identity_w'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`sys_role`        TO 'mag_identity_w'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`sys_menu`        TO 'mag_identity_w'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`sys_dept`        TO 'mag_identity_w'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`sys_post`        TO 'mag_identity_w'@'%';
-- sys_tenant 在本库不存在（多租户表为 mag_tenant，上一行已授权）；
-- GRANT 引用不存在的表会整脚本中止，故移除。若后续引入 sys_tenant 再补回。
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`mag_tenant`      TO 'mag_identity_w'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`sys_user_role`   TO 'mag_identity_w'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`sys_role_menu`   TO 'mag_identity_w'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`sys_role_dept`   TO 'mag_identity_w'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`sys_user_post`   TO 'mag_identity_w'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`sys_config`      TO 'mag_identity_w'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`sys_dict_type`   TO 'mag_identity_w'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`sys_dict_data`   TO 'mag_identity_w'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`sys_oss`         TO 'mag_identity_w'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`sys_oss_config`  TO 'mag_identity_w'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`sys_client`      TO 'mag_identity_w'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`sys_social`      TO 'mag_identity_w'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`sys_login_info`  TO 'mag_identity_w'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`sys_oper_log`    TO 'mag_identity_w'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`sys_message`     TO 'mag_identity_w'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`sys_notice`      TO 'mag_identity_w'@'%';
-- alarm / audit_log 的写入方是告警进程（告警变更会追加审计哈希链）
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`gap_checklist`   TO 'mag_identity_w'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`rf_route_index`  TO 'mag_identity_w'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`flow_definition` TO 'mag_identity_w'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`flow_node`       TO 'mag_identity_w'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`flow_skip`       TO 'mag_identity_w'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`flow_instance`   TO 'mag_identity_w'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`flow_instance_biz_ext` TO 'mag_identity_w'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`flow_task`       TO 'mag_identity_w'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`flow_his_task`   TO 'mag_identity_w'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`flow_user`       TO 'mag_identity_w'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`flow_category`   TO 'mag_identity_w'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`flow_spel`       TO 'mag_identity_w'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`project`         TO 'mag_identity_w'@'%';

-- ---------- 设备域（schema mag_device；Flyway 由 mag-device-service 以本账号执行） ----------
CREATE USER IF NOT EXISTS 'mag_device_w'@'%' IDENTIFIED BY '@@MAG_DEVICE_PASSWORD@@';
ALTER USER 'mag_device_w'@'%' IDENTIFIED BY '@@MAG_DEVICE_PASSWORD@@';
GRANT ALL PRIVILEGES ON `mag_device`.* TO 'mag_device_w'@'%';

-- ---------- 任务域（schema mag_mission；Flyway 由 mag-mission-service 以本账号执行） ----------
CREATE USER IF NOT EXISTS 'mag_mission_w'@'%' IDENTIFIED BY '@@MAG_MISSION_PASSWORD@@';
ALTER USER 'mag_mission_w'@'%' IDENTIFIED BY '@@MAG_MISSION_PASSWORD@@';
GRANT ALL PRIVILEGES ON `mag_mission`.* TO 'mag_mission_w'@'%';

-- ---------- 遥测域（schema mag_tele；Flyway 由 mag-stream-service 以本账号执行） ----------
CREATE USER IF NOT EXISTS 'mag_tele_w'@'%' IDENTIFIED BY '@@MAG_TELE_PASSWORD@@';
ALTER USER 'mag_tele_w'@'%' IDENTIFIED BY '@@MAG_TELE_PASSWORD@@';
GRANT ALL PRIVILEGES ON `mag_tele`.* TO 'mag_tele_w'@'%';

-- ---------- 产品域（schema mag_prod；Flyway 由 mag-product-service 以本账号执行） ----------
CREATE USER IF NOT EXISTS 'mag_prod_w'@'%' IDENTIFIED BY '@@MAG_PROD_PASSWORD@@';
ALTER USER 'mag_prod_w'@'%' IDENTIFIED BY '@@MAG_PROD_PASSWORD@@';
GRANT ALL PRIVILEGES ON `mag_prod`.* TO 'mag_prod_w'@'%';

-- ---------- 空间域（schema mag_spatial；Flyway 由 mag-spatial-service 以本账号执行） ----------
CREATE USER IF NOT EXISTS 'mag_spatial_w'@'%' IDENTIFIED BY '@@MAG_SPATIAL_PASSWORD@@';
ALTER USER 'mag_spatial_w'@'%' IDENTIFIED BY '@@MAG_SPATIAL_PASSWORD@@';
GRANT ALL PRIVILEGES ON `mag_spatial`.* TO 'mag_spatial_w'@'%';
-- gap_checklist / rf_route_index 的写入方是 biz，不在空间账号。
-- 已授权过的库收回写权限；未授权时这条查询不执行 REVOKE，避免脚本中止。
SET @revoke_gap = (
  SELECT IF(COUNT(*) > 0,
    'REVOKE INSERT, UPDATE, DELETE ON `ry-vue`.`gap_checklist` FROM ''mag_spatial_w''@''%''',
    'DO 0')
  FROM information_schema.table_privileges
  WHERE GRANTEE = '''mag_spatial_w''@''%'''
    AND TABLE_SCHEMA = 'ry-vue'
    AND TABLE_NAME = 'gap_checklist'
    AND PRIVILEGE_TYPE = 'INSERT');
PREPARE revoke_gap_stmt FROM @revoke_gap;
EXECUTE revoke_gap_stmt;
DEALLOCATE PREPARE revoke_gap_stmt;
SET @revoke_rf = (
  SELECT IF(COUNT(*) > 0,
    'REVOKE INSERT, UPDATE, DELETE ON `ry-vue`.`rf_route_index` FROM ''mag_spatial_w''@''%''',
    'DO 0')
  FROM information_schema.table_privileges
  WHERE GRANTEE = '''mag_spatial_w''@''%'''
    AND TABLE_SCHEMA = 'ry-vue'
    AND TABLE_NAME = 'rf_route_index'
    AND PRIVILEGE_TYPE = 'INSERT');
PREPARE revoke_rf_stmt FROM @revoke_rf;
EXECUTE revoke_rf_stmt;
DEALLOCATE PREPARE revoke_rf_stmt;
-- project 归身份账号。空间进程只保存 project_id，不读写 project 表。

-- ---------- 告警域（schema mag_alarm；Flyway 由 mag-alarm-service 以本账号执行） ----------
CREATE USER IF NOT EXISTS 'mag_alarm_w'@'%' IDENTIFIED BY '@@MAG_ALARM_PASSWORD@@';
ALTER USER 'mag_alarm_w'@'%' IDENTIFIED BY '@@MAG_ALARM_PASSWORD@@';
GRANT ALL PRIVILEGES ON `mag_alarm`.* TO 'mag_alarm_w'@'%';
-- 身份账号若曾持有告警表权限，写和读都收回；未授权时不执行 REVOKE。
SET @revoke_alarm = (
  SELECT IF(COUNT(*) > 0,
    'REVOKE INSERT, UPDATE, DELETE ON `ry-vue`.`alarm` FROM ''mag_identity_w''@''%''',
    'DO 0')
  FROM information_schema.table_privileges
  WHERE GRANTEE = '''mag_identity_w''@''%'''
    AND TABLE_SCHEMA = 'ry-vue'
    AND TABLE_NAME = 'alarm'
    AND PRIVILEGE_TYPE = 'INSERT');
PREPARE revoke_alarm_stmt FROM @revoke_alarm;
EXECUTE revoke_alarm_stmt;
DEALLOCATE PREPARE revoke_alarm_stmt;
SET @revoke_audit = (
  SELECT IF(COUNT(*) > 0,
    'REVOKE INSERT, UPDATE, DELETE ON `ry-vue`.`audit_log` FROM ''mag_identity_w''@''%''',
    'DO 0')
  FROM information_schema.table_privileges
  WHERE GRANTEE = '''mag_identity_w''@''%'''
    AND TABLE_SCHEMA = 'ry-vue'
    AND TABLE_NAME = 'audit_log'
    AND PRIVILEGE_TYPE = 'INSERT');
PREPARE revoke_audit_stmt FROM @revoke_audit;
EXECUTE revoke_audit_stmt;
DEALLOCATE PREPARE revoke_audit_stmt;
SET @revoke_alarm_r = (
  SELECT IF(COUNT(*) > 0,
    'REVOKE SELECT ON `ry-vue`.`alarm` FROM ''mag_identity_w''@''%''',
    'DO 0')
  FROM information_schema.table_privileges
  WHERE GRANTEE = '''mag_identity_w''@''%'''
    AND TABLE_SCHEMA = 'ry-vue'
    AND TABLE_NAME = 'alarm'
    AND PRIVILEGE_TYPE = 'SELECT');
PREPARE revoke_alarm_r_stmt FROM @revoke_alarm_r;
EXECUTE revoke_alarm_r_stmt;
DEALLOCATE PREPARE revoke_alarm_r_stmt;
SET @revoke_audit_r = (
  SELECT IF(COUNT(*) > 0,
    'REVOKE SELECT ON `ry-vue`.`audit_log` FROM ''mag_identity_w''@''%''',
    'DO 0')
  FROM information_schema.table_privileges
  WHERE GRANTEE = '''mag_identity_w''@''%'''
    AND TABLE_SCHEMA = 'ry-vue'
    AND TABLE_NAME = 'audit_log'
    AND PRIVILEGE_TYPE = 'SELECT');
PREPARE revoke_audit_r_stmt FROM @revoke_audit_r;
EXECUTE revoke_audit_r_stmt;
DEALLOCATE PREPARE revoke_audit_r_stmt;

-- ---------- 收回全库 SELECT（已部署过的库；新库没有这条权限时跳过） ----------
-- 表级 GRANT 保留。REVOKE 只拿掉 `ry-vue`.* 这一层。
SET @revoke_star = (
  SELECT IF(COUNT(*) > 0,
    'REVOKE SELECT ON `ry-vue`.* FROM ''mag_identity_w''@''%''',
    'DO 0')
  FROM information_schema.schema_privileges
  WHERE GRANTEE = '''mag_identity_w''@''%'''
    AND TABLE_SCHEMA = 'ry-vue'
    AND PRIVILEGE_TYPE = 'SELECT');
PREPARE revoke_star_stmt FROM @revoke_star;
EXECUTE revoke_star_stmt;
DEALLOCATE PREPARE revoke_star_stmt;
SET @revoke_star = (
  SELECT IF(COUNT(*) > 0,
    'REVOKE SELECT ON `ry-vue`.* FROM ''mag_device_w''@''%''',
    'DO 0')
  FROM information_schema.schema_privileges
  WHERE GRANTEE = '''mag_device_w''@''%'''
    AND TABLE_SCHEMA = 'ry-vue'
    AND PRIVILEGE_TYPE = 'SELECT');
PREPARE revoke_star_stmt FROM @revoke_star;
EXECUTE revoke_star_stmt;
DEALLOCATE PREPARE revoke_star_stmt;
SET @revoke_star = (
  SELECT IF(COUNT(*) > 0,
    'REVOKE SELECT ON `ry-vue`.* FROM ''mag_mission_w''@''%''',
    'DO 0')
  FROM information_schema.schema_privileges
  WHERE GRANTEE = '''mag_mission_w''@''%'''
    AND TABLE_SCHEMA = 'ry-vue'
    AND PRIVILEGE_TYPE = 'SELECT');
PREPARE revoke_star_stmt FROM @revoke_star;
EXECUTE revoke_star_stmt;
DEALLOCATE PREPARE revoke_star_stmt;
SET @revoke_star = (
  SELECT IF(COUNT(*) > 0,
    'REVOKE SELECT ON `ry-vue`.* FROM ''mag_tele_w''@''%''',
    'DO 0')
  FROM information_schema.schema_privileges
  WHERE GRANTEE = '''mag_tele_w''@''%'''
    AND TABLE_SCHEMA = 'ry-vue'
    AND PRIVILEGE_TYPE = 'SELECT');
PREPARE revoke_star_stmt FROM @revoke_star;
EXECUTE revoke_star_stmt;
DEALLOCATE PREPARE revoke_star_stmt;
SET @revoke_star = (
  SELECT IF(COUNT(*) > 0,
    'REVOKE SELECT ON `ry-vue`.* FROM ''mag_prod_w''@''%''',
    'DO 0')
  FROM information_schema.schema_privileges
  WHERE GRANTEE = '''mag_prod_w''@''%'''
    AND TABLE_SCHEMA = 'ry-vue'
    AND PRIVILEGE_TYPE = 'SELECT');
PREPARE revoke_star_stmt FROM @revoke_star;
EXECUTE revoke_star_stmt;
DEALLOCATE PREPARE revoke_star_stmt;
SET @revoke_star = (
  SELECT IF(COUNT(*) > 0,
    'REVOKE SELECT ON `ry-vue`.* FROM ''mag_spatial_w''@''%''',
    'DO 0')
  FROM information_schema.schema_privileges
  WHERE GRANTEE = '''mag_spatial_w''@''%'''
    AND TABLE_SCHEMA = 'ry-vue'
    AND PRIVILEGE_TYPE = 'SELECT');
PREPARE revoke_star_stmt FROM @revoke_star;
EXECUTE revoke_star_stmt;
DEALLOCATE PREPARE revoke_star_stmt;
SET @revoke_star = (
  SELECT IF(COUNT(*) > 0,
    'REVOKE SELECT ON `ry-vue`.* FROM ''mag_alarm_w''@''%''',
    'DO 0')
  FROM information_schema.schema_privileges
  WHERE GRANTEE = '''mag_alarm_w''@''%'''
    AND TABLE_SCHEMA = 'ry-vue'
    AND PRIVILEGE_TYPE = 'SELECT');
PREPARE revoke_star_stmt FROM @revoke_star;
EXECUTE revoke_star_stmt;
DEALLOCATE PREPARE revoke_star_stmt;

-- 跨表只读若曾经授予，收回。新库没有这些权限时跳过。
SET @revoke_cross = (
  SELECT IF(COUNT(*) > 0, 'REVOKE SELECT ON `ry-vue`.`device` FROM ''mag_mission_w''@''%''', 'DO 0')
  FROM information_schema.table_privileges
  WHERE GRANTEE = '''mag_mission_w''@''%''' AND TABLE_SCHEMA = 'ry-vue'
    AND TABLE_NAME = 'device' AND PRIVILEGE_TYPE = 'SELECT');
PREPARE revoke_cross_stmt FROM @revoke_cross;
EXECUTE revoke_cross_stmt;
DEALLOCATE PREPARE revoke_cross_stmt;
SET @revoke_cross = (
  SELECT IF(COUNT(*) > 0, 'REVOKE SELECT ON `ry-vue`.`device` FROM ''mag_tele_w''@''%''', 'DO 0')
  FROM information_schema.table_privileges
  WHERE GRANTEE = '''mag_tele_w''@''%''' AND TABLE_SCHEMA = 'ry-vue'
    AND TABLE_NAME = 'device' AND PRIVILEGE_TYPE = 'SELECT');
PREPARE revoke_cross_stmt FROM @revoke_cross;
EXECUTE revoke_cross_stmt;
DEALLOCATE PREPARE revoke_cross_stmt;
SET @revoke_cross = (
  SELECT IF(COUNT(*) > 0, 'REVOKE SELECT ON `ry-vue`.`mission` FROM ''mag_tele_w''@''%''', 'DO 0')
  FROM information_schema.table_privileges
  WHERE GRANTEE = '''mag_tele_w''@''%''' AND TABLE_SCHEMA = 'ry-vue'
    AND TABLE_NAME = 'mission' AND PRIVILEGE_TYPE = 'SELECT');
PREPARE revoke_cross_stmt FROM @revoke_cross;
EXECUTE revoke_cross_stmt;
DEALLOCATE PREPARE revoke_cross_stmt;
SET @revoke_cross = (
  SELECT IF(COUNT(*) > 0, 'REVOKE SELECT ON `ry-vue`.`imu_gnss` FROM ''mag_spatial_w''@''%''', 'DO 0')
  FROM information_schema.table_privileges
  WHERE GRANTEE = '''mag_spatial_w''@''%''' AND TABLE_SCHEMA = 'ry-vue'
    AND TABLE_NAME = 'imu_gnss' AND PRIVILEGE_TYPE = 'SELECT');
PREPARE revoke_cross_stmt FROM @revoke_cross;
EXECUTE revoke_cross_stmt;
DEALLOCATE PREPARE revoke_cross_stmt;

-- ---------- mag-server 运行时（业务表只读） ----------
-- 设备、任务、告警、空间对象、产品、遥测的写已经在各自进程。
-- 本账号不写这些表，也不写 project（因此不用 mag_identity_w）。
-- 仍可写身份、流程、代码生成、Agent 留痕、需求对照：这些 HTTP 还在 mag-server。
-- Flyway 继续用 mag_migrator，不使用本账号。
CREATE USER IF NOT EXISTS 'mag_server_r'@'%' IDENTIFIED BY '@@MAG_SERVER_PASSWORD@@';
ALTER USER 'mag_server_r'@'%' IDENTIFIED BY '@@MAG_SERVER_PASSWORD@@';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`sys_user`        TO 'mag_server_r'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`sys_role`        TO 'mag_server_r'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`sys_menu`        TO 'mag_server_r'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`sys_dept`        TO 'mag_server_r'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`sys_post`        TO 'mag_server_r'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`mag_tenant`      TO 'mag_server_r'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`sys_user_role`   TO 'mag_server_r'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`sys_role_menu`   TO 'mag_server_r'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`sys_role_dept`   TO 'mag_server_r'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`sys_user_post`   TO 'mag_server_r'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`sys_config`      TO 'mag_server_r'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`sys_dict_type`   TO 'mag_server_r'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`sys_dict_data`   TO 'mag_server_r'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`sys_oss`         TO 'mag_server_r'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`sys_oss_config`  TO 'mag_server_r'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`sys_client`      TO 'mag_server_r'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`sys_social`      TO 'mag_server_r'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`sys_login_info`  TO 'mag_server_r'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`sys_oper_log`    TO 'mag_server_r'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`sys_message`     TO 'mag_server_r'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`sys_notice`      TO 'mag_server_r'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`gap_checklist`   TO 'mag_server_r'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`rf_route_index`  TO 'mag_server_r'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`flow_definition` TO 'mag_server_r'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`flow_node`       TO 'mag_server_r'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`flow_skip`       TO 'mag_server_r'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`flow_instance`   TO 'mag_server_r'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`flow_instance_biz_ext` TO 'mag_server_r'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`flow_task`       TO 'mag_server_r'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`flow_his_task`   TO 'mag_server_r'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`flow_user`       TO 'mag_server_r'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`flow_category`   TO 'mag_server_r'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`flow_spel`       TO 'mag_server_r'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`gen_table`           TO 'mag_server_r'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`gen_table_column`    TO 'mag_server_r'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`test_leave`          TO 'mag_server_r'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`mag_api_client`      TO 'mag_server_r'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`mag_dify_link`       TO 'mag_server_r'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`mag_agent_run`       TO 'mag_server_r'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`mag_agent_tool_call` TO 'mag_server_r'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`mag_llm_workflow`     TO 'mag_server_r'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`mag_llm_workflow_run` TO 'mag_server_r'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`mag_mcp_server`       TO 'mag_server_r'@'%';
-- 系统引导页仍在本进程。GIS 类型目录改向空间进程读取。
GRANT SELECT ON `ry-vue`.`proto_sys_user`    TO 'mag_server_r'@'%';
GRANT SELECT ON `ry-vue`.`security_baseline` TO 'mag_server_r'@'%';
-- 引导页上的运维、工人、接口和连接台账没有领域写入方，留在 mag-server。
GRANT SELECT ON `ry-vue`.`ops_metric`        TO 'mag_server_r'@'%';
GRANT SELECT ON `ry-vue`.`ops_service`       TO 'mag_server_r'@'%';
GRANT SELECT ON `ry-vue`.`py_worker`         TO 'mag_server_r'@'%';
GRANT SELECT ON `ry-vue`.`py_instance`       TO 'mag_server_r'@'%';
GRANT SELECT ON `ry-vue`.`api_endpoint`      TO 'mag_server_r'@'%';
GRANT SELECT ON `ry-vue`.`infra_connection`  TO 'mag_server_r'@'%';
SET @revoke_server_star = (
  SELECT IF(COUNT(*) > 0,
    'REVOKE SELECT ON `ry-vue`.* FROM ''mag_server_r''@''%''',
    'DO 0')
  FROM information_schema.schema_privileges
  WHERE GRANTEE = '''mag_server_r''@''%'''
    AND TABLE_SCHEMA = 'ry-vue'
    AND PRIVILEGE_TYPE = 'SELECT');
PREPARE revoke_server_star_stmt FROM @revoke_server_star;
EXECUTE revoke_server_star_stmt;
DEALLOCATE PREPARE revoke_server_star_stmt;

-- 领域账号上曾经多出来的跨表只读，收回。新库没有这些权限时跳过。
SET @revoke_cross = (
  SELECT IF(COUNT(*) > 0, 'REVOKE SELECT ON `ry-vue`.`ops_metric` FROM ''mag_tele_w''@''%''', 'DO 0')
  FROM information_schema.table_privileges
  WHERE GRANTEE = '''mag_tele_w''@''%''' AND TABLE_SCHEMA = 'ry-vue'
    AND TABLE_NAME = 'ops_metric' AND PRIVILEGE_TYPE = 'SELECT');
PREPARE revoke_cross_stmt FROM @revoke_cross;
EXECUTE revoke_cross_stmt;
DEALLOCATE PREPARE revoke_cross_stmt;
SET @revoke_cross = (
  SELECT IF(COUNT(*) > 0, 'REVOKE SELECT ON `ry-vue`.`ops_service` FROM ''mag_tele_w''@''%''', 'DO 0')
  FROM information_schema.table_privileges
  WHERE GRANTEE = '''mag_tele_w''@''%''' AND TABLE_SCHEMA = 'ry-vue'
    AND TABLE_NAME = 'ops_service' AND PRIVILEGE_TYPE = 'SELECT');
PREPARE revoke_cross_stmt FROM @revoke_cross;
EXECUTE revoke_cross_stmt;
DEALLOCATE PREPARE revoke_cross_stmt;
SET @revoke_cross = (
  SELECT IF(COUNT(*) > 0, 'REVOKE SELECT ON `ry-vue`.`py_worker` FROM ''mag_prod_w''@''%''', 'DO 0')
  FROM information_schema.table_privileges
  WHERE GRANTEE = '''mag_prod_w''@''%''' AND TABLE_SCHEMA = 'ry-vue'
    AND TABLE_NAME = 'py_worker' AND PRIVILEGE_TYPE = 'SELECT');
PREPARE revoke_cross_stmt FROM @revoke_cross;
EXECUTE revoke_cross_stmt;
DEALLOCATE PREPARE revoke_cross_stmt;
SET @revoke_cross = (
  SELECT IF(COUNT(*) > 0, 'REVOKE SELECT ON `ry-vue`.`py_instance` FROM ''mag_prod_w''@''%''', 'DO 0')
  FROM information_schema.table_privileges
  WHERE GRANTEE = '''mag_prod_w''@''%''' AND TABLE_SCHEMA = 'ry-vue'
    AND TABLE_NAME = 'py_instance' AND PRIVILEGE_TYPE = 'SELECT');
PREPARE revoke_cross_stmt FROM @revoke_cross;
EXECUTE revoke_cross_stmt;
DEALLOCATE PREPARE revoke_cross_stmt;
SET @revoke_cross = (
  SELECT IF(COUNT(*) > 0, 'REVOKE SELECT ON `ry-vue`.`api_endpoint` FROM ''mag_prod_w''@''%''', 'DO 0')
  FROM information_schema.table_privileges
  WHERE GRANTEE = '''mag_prod_w''@''%''' AND TABLE_SCHEMA = 'ry-vue'
    AND TABLE_NAME = 'api_endpoint' AND PRIVILEGE_TYPE = 'SELECT');
PREPARE revoke_cross_stmt FROM @revoke_cross;
EXECUTE revoke_cross_stmt;
DEALLOCATE PREPARE revoke_cross_stmt;
SET @revoke_cross = (
  SELECT IF(COUNT(*) > 0, 'REVOKE SELECT ON `ry-vue`.`infra_connection` FROM ''mag_prod_w''@''%''', 'DO 0')
  FROM information_schema.table_privileges
  WHERE GRANTEE = '''mag_prod_w''@''%''' AND TABLE_SCHEMA = 'ry-vue'
    AND TABLE_NAME = 'infra_connection' AND PRIVILEGE_TYPE = 'SELECT');
PREPARE revoke_cross_stmt FROM @revoke_cross;
EXECUTE revoke_cross_stmt;
DEALLOCATE PREPARE revoke_cross_stmt;
SET @revoke_cross = (
  SELECT IF(COUNT(*) > 0, 'REVOKE SELECT, INSERT, UPDATE, DELETE ON `ry-vue`.`project` FROM ''mag_spatial_w''@''%''', 'DO 0')
  FROM information_schema.table_privileges
  WHERE GRANTEE = '''mag_spatial_w''@''%''' AND TABLE_SCHEMA = 'ry-vue'
    AND TABLE_NAME = 'project' AND PRIVILEGE_TYPE = 'SELECT');
PREPARE revoke_cross_stmt FROM @revoke_cross;
EXECUTE revoke_cross_stmt;
DEALLOCATE PREPARE revoke_cross_stmt;
SET @revoke_cross = (
  SELECT IF(COUNT(*) > 0, 'REVOKE SELECT ON `ry-vue`.`gap_checklist` FROM ''mag_spatial_w''@''%''', 'DO 0')
  FROM information_schema.table_privileges
  WHERE GRANTEE = '''mag_spatial_w''@''%''' AND TABLE_SCHEMA = 'ry-vue'
    AND TABLE_NAME = 'gap_checklist' AND PRIVILEGE_TYPE = 'SELECT');
PREPARE revoke_cross_stmt FROM @revoke_cross;
EXECUTE revoke_cross_stmt;
DEALLOCATE PREPARE revoke_cross_stmt;
SET @revoke_cross = (
  SELECT IF(COUNT(*) > 0, 'REVOKE SELECT ON `ry-vue`.`rf_route_index` FROM ''mag_spatial_w''@''%''', 'DO 0')
  FROM information_schema.table_privileges
  WHERE GRANTEE = '''mag_spatial_w''@''%''' AND TABLE_SCHEMA = 'ry-vue'
    AND TABLE_NAME = 'rf_route_index' AND PRIVILEGE_TYPE = 'SELECT');
PREPARE revoke_cross_stmt FROM @revoke_cross;
EXECUTE revoke_cross_stmt;
DEALLOCATE PREPARE revoke_cross_stmt;

-- 遥测、产品账号退出 ry-vue。领域账号不授 sys_dept，部门范围在登录态里。
USE `ry-vue`;
DROP PROCEDURE IF EXISTS mag_revoke_table_privs;
DELIMITER $$
CREATE PROCEDURE mag_revoke_table_privs(IN p_user VARCHAR(64), IN p_schema VARCHAR(64), IN p_table VARCHAR(64))
BEGIN
  DECLARE done INT DEFAULT 0;
  DECLARE v_table VARCHAR(64);
  DECLARE v_privs TEXT;
  DECLARE cur CURSOR FOR
    SELECT TABLE_NAME, GROUP_CONCAT(PRIVILEGE_TYPE SEPARATOR ', ')
    FROM information_schema.table_privileges
    WHERE GRANTEE = CONCAT('''', p_user, '''@''%''')
      AND TABLE_SCHEMA = p_schema
      AND (p_table IS NULL OR TABLE_NAME = p_table)
    GROUP BY TABLE_NAME;
  DECLARE CONTINUE HANDLER FOR NOT FOUND SET done = 1;
  OPEN cur;
  revoke_loop: LOOP
    FETCH cur INTO v_table, v_privs;
    IF done = 1 THEN
      LEAVE revoke_loop;
    END IF;
    SET @revoke_sql = CONCAT(
      'REVOKE ', v_privs, ' ON `', p_schema, '`.`', v_table, '` FROM ''', p_user, '''@''%''');
    PREPARE revoke_stmt FROM @revoke_sql;
    EXECUTE revoke_stmt;
    DEALLOCATE PREPARE revoke_stmt;
  END LOOP;
  CLOSE cur;
END$$
DELIMITER ;
CALL mag_revoke_table_privs('mag_tele_w', 'ry-vue', NULL);
CALL mag_revoke_table_privs('mag_prod_w', 'ry-vue', NULL);
CALL mag_revoke_table_privs('mag_device_w', 'ry-vue', NULL);
CALL mag_revoke_table_privs('mag_mission_w', 'ry-vue', NULL);
CALL mag_revoke_table_privs('mag_spatial_w', 'ry-vue', NULL);
CALL mag_revoke_table_privs('mag_alarm_w', 'ry-vue', NULL);
CALL mag_revoke_table_privs('mag_server_r', 'ry-vue', 'gis_type_dict');
CALL mag_revoke_table_privs('mag_app', 'ry-vue', NULL);
CALL mag_revoke_table_privs('mag_app', 'mag_tele', NULL);
CALL mag_revoke_table_privs('mag_app', 'mag_prod', NULL);
CALL mag_revoke_table_privs('mag_app', 'mag_device', NULL);
CALL mag_revoke_table_privs('mag_app', 'mag_mission', NULL);
CALL mag_revoke_table_privs('mag_app', 'mag_spatial', NULL);
CALL mag_revoke_table_privs('mag_app', 'mag_alarm', NULL);
CALL mag_revoke_table_privs('mag_migrator', 'mag_tele', NULL);
CALL mag_revoke_table_privs('mag_migrator', 'mag_prod', NULL);
CALL mag_revoke_table_privs('mag_migrator', 'mag_device', NULL);
CALL mag_revoke_table_privs('mag_migrator', 'mag_mission', NULL);
CALL mag_revoke_table_privs('mag_migrator', 'mag_spatial', NULL);
CALL mag_revoke_table_privs('mag_migrator', 'mag_alarm', NULL);
DROP PROCEDURE mag_revoke_table_privs;

-- 库级授权：迁移账号退出六个业务库，mag_app 退出 ry-vue。未授权时不执行 REVOKE。
DROP PROCEDURE IF EXISTS mag_revoke_schema_privs;
DELIMITER $$
CREATE PROCEDURE mag_revoke_schema_privs(IN p_user VARCHAR(64), IN p_schema VARCHAR(64))
BEGIN
  DECLARE v_privs TEXT;
  SELECT GROUP_CONCAT(PRIVILEGE_TYPE SEPARATOR ', ') INTO v_privs
  FROM information_schema.schema_privileges
  WHERE GRANTEE = CONCAT('''', p_user, '''@''%''')
    AND TABLE_SCHEMA = p_schema;
  IF v_privs IS NOT NULL THEN
    SET @revoke_sql = CONCAT(
      'REVOKE ', v_privs, ' ON `', p_schema, '`.* FROM ''', p_user, '''@''%''');
    PREPARE revoke_stmt FROM @revoke_sql;
    EXECUTE revoke_stmt;
    DEALLOCATE PREPARE revoke_stmt;
  END IF;
END$$
DELIMITER ;
CALL mag_revoke_schema_privs('mag_migrator', 'mag_tele');
CALL mag_revoke_schema_privs('mag_migrator', 'mag_prod');
CALL mag_revoke_schema_privs('mag_migrator', 'mag_device');
CALL mag_revoke_schema_privs('mag_migrator', 'mag_mission');
CALL mag_revoke_schema_privs('mag_migrator', 'mag_spatial');
CALL mag_revoke_schema_privs('mag_migrator', 'mag_alarm');
CALL mag_revoke_schema_privs('mag_app', 'ry-vue');
CALL mag_revoke_schema_privs('mag_app', 'mag_tele');
CALL mag_revoke_schema_privs('mag_app', 'mag_prod');
CALL mag_revoke_schema_privs('mag_app', 'mag_device');
CALL mag_revoke_schema_privs('mag_app', 'mag_mission');
CALL mag_revoke_schema_privs('mag_app', 'mag_spatial');
CALL mag_revoke_schema_privs('mag_app', 'mag_alarm');
DROP PROCEDURE mag_revoke_schema_privs;

-- ============================================================
-- §VERIFY · 库账号级拒绝测试（阶段0 验收标准原文：
--   mag_mission_w 不能 UPDATE device 表）
-- 逐条执行。1–9 与 11 应报错 ERROR 1142；6 与 10 应成功。
-- ============================================================
-- 1) 任务域写设备表 → 拒绝
--    mysql -umag_mission_w -p<见 .env 中对应 MAG_*_PASSWORD> ry-vue -e
--    "UPDATE device SET online_status='HACKED' WHERE id=1;"
-- 2) 遥测域写任务表 → 拒绝
--    mysql -umag_tele_w -p<见 .env 中对应 MAG_*_PASSWORD> ry-vue -e
--    "UPDATE mission SET status='DRAFT' WHERE id=1;"
-- 3) 设备域写遥测表 → 拒绝
--    mysql -umag_device_w -p<见 .env 中对应 MAG_*_PASSWORD> ry-vue -e
--    "INSERT INTO sys_device_telemetry (device_id, ts) VALUES (1, NOW());"
-- 4) 空间域写产品表 → 拒绝
--    mysql -umag_spatial_w -p<见 .env 中对应 MAG_*_PASSWORD> ry-vue -e
--    "UPDATE mag_map_product SET status='x' WHERE id=1;"
-- 5) mag_app 读 ry-vue → 拒绝
--    mysql -umag_app -p<见 .env 中对应 MAG_*_PASSWORD> ry-vue -e "SELECT COUNT(*) FROM sys_user;"
-- 6) mag_migrator 读业务库 → 拒绝；读 ry-vue.sys_user → 成功
--    mysql -umag_migrator -p<见 .env> mag_device -e "SELECT COUNT(*) FROM device;"
-- 7) 设备域读任务表 → 拒绝
--    mysql -umag_device_w -p<见 .env> ry-vue -e "SELECT COUNT(*) FROM mission;"
-- 8) 任务域读设备表 → 拒绝
--    mysql -umag_mission_w -p<见 .env> ry-vue -e "SELECT id FROM device LIMIT 1;"
-- 9) 遥测域读任务表 → 拒绝
--    mysql -umag_tele_w -p<见 .env> ry-vue -e "SELECT COUNT(*) FROM mission;"
-- 10) mag_server_r 读身份表 → 成功
--    mysql -umag_server_r -p<见 .env> ry-vue -e "SELECT COUNT(*) FROM sys_user;"
-- 11) mag_server_r 读遥测表 → 拒绝
--    mysql -umag_server_r -p<见 .env> ry-vue -e "SELECT COUNT(*) FROM mag_raw;"
