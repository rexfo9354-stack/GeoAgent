-- =====================================================================
-- M1 内部平台化 · 租户隔离 + 开放 API 客户端
-- 执行前请备份 ry-vue 库；幂等设计（可重复执行）
-- =====================================================================

USE `ry-vue`;

-- ---------- 1. 租户主表 ----------
CREATE TABLE IF NOT EXISTS mag_tenant (
  id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  tenant_code   VARCHAR(64)     NOT NULL COMMENT '租户编码',
  tenant_name   VARCHAR(128)    NOT NULL,
  status        VARCHAR(16)     NOT NULL DEFAULT 'active',
  contact       VARCHAR(64)     NULL,
  remark        VARCHAR(255)    NULL,
  created_at    DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at    DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_mag_tenant_code (tenant_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='Mag 平台租户';

INSERT INTO mag_tenant (id, tenant_code, tenant_name, status, remark)
VALUES (1, 'default', '默认租户', 'active', 'M1 迁移：历史数据归属')
ON DUPLICATE KEY UPDATE tenant_name = VALUES(tenant_name);

-- ---------- 2. 开放 API 客户端（client credentials） ----------
CREATE TABLE IF NOT EXISTS mag_api_client (
  id              BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  tenant_id       BIGINT UNSIGNED NOT NULL DEFAULT 1,
  client_id       VARCHAR(64)     NOT NULL,
  client_secret   VARCHAR(128)    NOT NULL COMMENT 'BCrypt 或 SHA256 存储',
  client_name     VARCHAR(128)    NOT NULL,
  scopes          VARCHAR(512)    NULL COMMENT '逗号分隔：mag:read,mag:write',
  rate_limit_rpm  INT             NOT NULL DEFAULT 600 COMMENT '每分钟请求上限',
  status          VARCHAR(16)     NOT NULL DEFAULT 'active',
  expire_at       DATETIME(3)     NULL,
  created_at      DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at      DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_mag_api_client_id (client_id),
  KEY idx_mag_api_client_tenant (tenant_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='Mag 开放 API 客户端';

INSERT INTO mag_api_client (tenant_id, client_id, client_secret, client_name, scopes, rate_limit_rpm, status)
SELECT 1, 'mag-demo-client', SHA2('mag-demo-secret-change-me', 256), '演示客户端', 'mag:read,mag:write', 600, 'active'
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM mag_api_client WHERE client_id = 'mag-demo-client');

-- ---------- 3. sys_user 租户字段（登录态绑定） ----------
SET @col_exists = (SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_user' AND COLUMN_NAME = 'tenant_id');
SET @sql = IF(@col_exists = 0,
  'ALTER TABLE sys_user ADD COLUMN tenant_id BIGINT UNSIGNED NOT NULL DEFAULT 1 COMMENT ''Mag租户ID'' AFTER dept_id, ADD KEY idx_sys_user_tenant (tenant_id)',
  'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

UPDATE sys_user SET tenant_id = 1 WHERE tenant_id IS NULL OR tenant_id = 0;

-- ---------- 4. 业务表 tenant_id（核心 Mag 表） ----------
-- 存储过程：为表添加 tenant_id 并回填默认租户
DROP PROCEDURE IF EXISTS mag_add_tenant_column;
DELIMITER //
CREATE PROCEDURE mag_add_tenant_column(IN tbl VARCHAR(64))
BEGIN
  SET @exists = (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = tbl AND COLUMN_NAME = 'tenant_id');
  IF @exists = 0 THEN
    SET @ddl = CONCAT('ALTER TABLE `', tbl, '` ADD COLUMN tenant_id BIGINT UNSIGNED NOT NULL DEFAULT 1 COMMENT ''租户ID'' AFTER id, ADD KEY idx_', tbl, '_tenant (tenant_id)');
    PREPARE s FROM @ddl; EXECUTE s; DEALLOCATE PREPARE s;
    SET @upd = CONCAT('UPDATE `', tbl, '` SET tenant_id = 1 WHERE tenant_id IS NULL OR tenant_id = 0');
    PREPARE s2 FROM @upd; EXECUTE s2; DEALLOCATE PREPARE s2;
  END IF;
END //
DELIMITER ;

CALL mag_add_tenant_column('project');
CALL mag_add_tenant_column('spatial_object');
CALL mag_add_tenant_column('device');
CALL mag_add_tenant_column('device_cert');
CALL mag_add_tenant_column('device_param');
CALL mag_add_tenant_column('device_version');
CALL mag_add_tenant_column('ota_task');
CALL mag_add_tenant_column('mission');
CALL mag_add_tenant_column('mission_review');
CALL mag_add_tenant_column('mission_event');
CALL mag_add_tenant_column('mission_device');
CALL mag_add_tenant_column('transfer_chunk');
CALL mag_add_tenant_column('mag_raw');
CALL mag_add_tenant_column('imu_gnss');
CALL mag_add_tenant_column('image_meta');
CALL mag_add_tenant_column('nav_result');
CALL mag_add_tenant_column('mag_map_product');
CALL mag_add_tenant_column('prod_job');
CALL mag_add_tenant_column('prod_node');
CALL mag_add_tenant_column('algo_task');
CALL mag_add_tenant_column('algo_task_shard');
CALL mag_add_tenant_column('alarm');
CALL mag_add_tenant_column('audit_log');
CALL mag_add_tenant_column('data_source');
CALL mag_add_tenant_column('mission_plan');
-- schema_v2
CALL mag_add_tenant_column('spatial_object_version');
CALL mag_add_tenant_column('spatial_geo_tree');
CALL mag_add_tenant_column('device_group');
CALL mag_add_tenant_column('calib_coeff');
CALL mag_add_tenant_column('fp_library');
CALL mag_add_tenant_column('algo_library');
CALL mag_add_tenant_column('algo_fusion_config');
CALL mag_add_tenant_column('algo_scenario');
CALL mag_add_tenant_column('algo_deploy_target');
CALL mag_add_tenant_column('algo_sim_env');
CALL mag_add_tenant_column('algo_field_test');
CALL mag_add_tenant_column('quality_report');
CALL mag_add_tenant_column('py_worker');
CALL mag_add_tenant_column('py_instance');
CALL mag_add_tenant_column('py_workflow');
CALL mag_add_tenant_column('infra_connection');
CALL mag_add_tenant_column('gw_connection');
CALL mag_add_tenant_column('transfer_job');
CALL mag_add_tenant_column('api_endpoint');
CALL mag_add_tenant_column('security_baseline');
CALL mag_add_tenant_column('ops_service');
CALL mag_add_tenant_column('ops_metric');
CALL mag_add_tenant_column('mag_coverage_cell');
CALL mag_add_tenant_column('replay_event');
-- seed_v6
CALL mag_add_tenant_column('data_catalog');
CALL mag_add_tenant_column('mag_map_history');
CALL mag_add_tenant_column('gap_checklist');

DROP PROCEDURE IF EXISTS mag_add_tenant_column;

-- spatial_object_audit 无独立 tenant，通过 obj_id 关联；可选加 tenant_id 便于拦截
CALL mag_add_tenant_column('spatial_object_audit');

-- device_group_member 关联表：继承 group 租户，加 tenant_id 便于拦截
CALL mag_add_tenant_column('device_group_member');

-- gis_type_dict 全局字典可不加 tenant；若需租户定制可后续加
-- rf_route_index, proto_sys_user 为原型辅助表，M2 再处理

SELECT 'M1 platform SQL applied' AS result;
