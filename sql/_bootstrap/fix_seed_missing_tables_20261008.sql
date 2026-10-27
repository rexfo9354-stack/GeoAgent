-- =====================================================================
-- 8092 前端系统 500 修复：补齐 seed_v6_pages.sql 中从未执行到本库的部分
-- 根因：/mag/{data,gaps,magmap,system}/bootstrap 与 /mag/data/list 查询的
--       原型时代表在 ry-vue 库中不存在（旧 jar 与 v2 共用同库，均为真 500）
-- 范围：仅 CREATE 缺失表 + 填充空表（ops_service/ops_metric/security_baseline
--       表已存在但 0 行）。不触碰已有数据的表（mag_raw/imu_gnss/replay/algo
--       等由 schema.sql+schema_v2.sql 建置且已有种子）。
-- 来源：E:\项目\地磁\sql\seed_v6_pages.sql（语句逐字摘录）
-- 日期：2026-10-08
-- =====================================================================
SET FOREIGN_KEY_CHECKS = 0;

-- ---------- 数据中心 catalog ----------
CREATE TABLE IF NOT EXISTS data_catalog (
  id            VARCHAR(32)     NOT NULL PRIMARY KEY,
  data_type     VARCHAR(32)     NOT NULL,
  mission_id    BIGINT UNSIGNED NULL,
  device_id     BIGINT UNSIGNED NULL,
  file_time     DATETIME(3)     NULL,
  size_label    VARCHAR(16)     NULL,
  hash_status   VARCHAR(16)     NULL DEFAULT 'OK',
  KEY idx_dc_mission (mission_id),
  KEY idx_dc_device (device_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='数据中心文件目录';

DELETE FROM data_catalog;
INSERT INTO data_catalog (id, data_type, mission_id, device_id, file_time, size_label, hash_status) VALUES
  ('D-88001', '地磁原始', 1001, 501, '2026-09-08 08:15:23', '128MB', 'OK'),
  ('D-88002', 'IMU',      1001, 501, '2026-09-08 08:15:23', '32MB',  'OK'),
  ('D-88003', 'GNSS',     1001, 501, '2026-09-08 08:15:23', '4MB',   'OK'),
  ('D-88004', '视觉图像', 1001, 501, '2026-09-08 08:16:01', '256MB', 'OK'),
  ('D-88005', '地磁原始', 1001, 501, '2026-09-08 08:30:00', '130MB', 'OK'),
  ('D-88006', '导航结果', 1004, 503, '2026-09-08 09:00:12', '2MB',   'OK'),
  ('D-88401', '地磁原始', 1006, 501, '2026-09-08 08:00:05', '145MB', 'OK'),
  ('D-88402', 'IMU',      1006, 501, '2026-09-08 08:00:05', '38MB',  'OK'),
  ('D-88403', 'GNSS',     1006, 501, '2026-09-08 08:00:05', '5MB',   'OK');

-- ---------- 磁图版本历史 ----------
CREATE TABLE IF NOT EXISTS mag_map_history (
  id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
  mag_map_id  BIGINT UNSIGNED NOT NULL,
  version     VARCHAR(32)     NOT NULL,
  change_note VARCHAR(255)    NULL,
  status      VARCHAR(16)     NULL,
  source_task VARCHAR(64)     NULL,
  publish_date DATE           NULL,
  KEY idx_mmh_map (mag_map_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='磁图版本历史';

DELETE FROM mag_map_history;
INSERT INTO mag_map_history (mag_map_id, version, change_note, status, source_task, publish_date) VALUES
  (2001, 'v2.3', 'A区完整覆盖，漂移修正 DRIFT-Q3', '当前生效', 'MAP-0301', '2026-09-01'),
  (2001, 'v2.2', 'B区补测增量更新', '已作废', 'MAP-0290', '2026-08-15'),
  (2001, 'v2.1', '初版建图', '已过期', 'MAP-0280', '2026-07-01');

-- ---------- 运维服务 / 指标（表已存在，原 0 行） ----------
DELETE FROM ops_metric;
DELETE FROM ops_service;
INSERT INTO ops_service (service_name, status, replicas, ready_replicas, cpu_pct, mem_pct, port, version) VALUES
  ('device-gateway', 'degraded', 2, 1, 89.0, 72.0, 1883, 'v1.2.0'),
  ('ruoyi-admin',    'healthy',  2, 2, 23.0, 45.0, 8080, 'v5.5.2'),
  ('mag-processor',  'healthy',  3, 3, 67.0, 58.0, 9090, 'v2.3.1'),
  ('postgis',        'healthy',  1, 1, 15.0, 32.0, 5432, '15.4'),
  ('minio',          'healthy',  1, 1,  8.0, 24.0, 9000, 'RELEASE.2024'),
  ('tdengine',       'healthy',  1, 1, 31.0, 40.0, 6041, '3.2.0');

INSERT INTO ops_metric (metric_type, name, value, unit) VALUES
  ('health', 'services_up', 11, 'count'),
  ('cpu',    'cluster_avg', 42, 'percent'),
  ('storage','used_pct',    68, 'percent'),
  ('backup', 'hours_since',  6, 'hours');

-- ---------- 安全基线（表已存在，原 0 行） ----------
DELETE FROM security_baseline;
INSERT INTO security_baseline (check_code, item, requirement, status, score, checked_at, operator) VALUES
  ('TLS-01', '传输加密 TLS1.2+', '全链路 HTTPS/MQTTS', 'pass', 100, NOW(), 'admin'),
  ('AUTH-02', 'Token 有效期', 'Access Token ≤ 2h', 'pass', 95, NOW(), 'admin'),
  ('AUDIT-03', '审计哈希链', 'SHA-256 链式校验', 'warn', 80, NOW(), 'admin');

-- ---------- 需求对照清单 ----------
CREATE TABLE IF NOT EXISTS gap_checklist (
  id          VARCHAR(16)     NOT NULL PRIMARY KEY,
  module      VARCHAR(16)     NOT NULL,
  name        VARCHAR(128)    NOT NULL,
  priority    VARCHAR(8)      NULL,
  demo_view   VARCHAR(32)     NULL,
  fn_name     VARCHAR(64)     NULL,
  status      VARCHAR(16)     NOT NULL DEFAULT 'pending',
  sort_no     INT             NOT NULL DEFAULT 0
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='需求对照清单';

DELETE FROM gap_checklist;
INSERT INTO gap_checklist (id, module, name, priority, demo_view, fn_name, status, sort_no) VALUES
  ('GIS-01', 'GIS-V2', '7大类50+类型字典树', 'P0', 'gis', NULL, 'done', 1),
  ('ALG-01', 'ALG-V2', '全链路模块+指纹库', 'P0', 'algo', NULL, 'done', 2),
  ('RF-01',  'RF-V1',  '路由 /datasource', 'P1', 'datasource', 'initDatasourceView', 'done', 3),
  ('TM-01',  'TM-V1',  '地图场景切换 user_pattern', 'P0', 'gis', 'initUserPattern', 'pending', 4),
  ('PY-04',  'PY-V1',  '任务队列 Worker 监控', 'P1', 'python', 'initPyQueueWorker', 'done', 5);

CREATE TABLE IF NOT EXISTS rf_route_index (
  id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
  path        VARCHAR(64)     NOT NULL,
  view_id     VARCHAR(32)     NOT NULL,
  label       VARCHAR(64)     NOT NULL,
  status      VARCHAR(16)     NOT NULL DEFAULT 'done',
  sort_no     INT             NOT NULL DEFAULT 0
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='路由对照索引';

DELETE FROM rf_route_index;
INSERT INTO rf_route_index (path, view_id, label, status, sort_no) VALUES
  ('/', '/gis', '工作台', 'done', 1),
  ('/gis', 'gis', 'GIS 资源管理', 'done', 2),
  ('/device', 'devices', '终端管控', 'done', 3),
  ('/task', 'tasks', '飞行任务', 'done', 4),
  ('/data/list', 'data', '数据中心检索', 'done', 5),
  ('/production', 'production', '磁图生产', 'done', 6),
  ('/algo', 'algo', '分析算法', 'done', 7),
  ('/python', 'python', '算法调度', 'done', 8),
  ('/datasource', 'datasource', '数据源管理', 'done', 9);

-- ---------- 原型系统用户（系统管理页展示，非 RuoYi sys_user 替换） ----------
CREATE TABLE IF NOT EXISTS proto_sys_user (
  id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
  username    VARCHAR(64)     NOT NULL,
  role_name   VARCHAR(64)     NOT NULL,
  status      VARCHAR(16)     NOT NULL DEFAULT 'enabled',
  last_login  DATE            NULL,
  UNIQUE KEY uk_psu_user (username)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='原型系统用户展示';

DELETE FROM proto_sys_user;
INSERT INTO proto_sys_user (username, role_name, status, last_login) VALUES
  ('admin', '系统管理员', 'enabled', '2026-09-08'),
  ('zhanggui', '任务规划员', 'enabled', '2026-09-08'),
  ('lishen', '任务审核员', 'enabled', '2026-09-07'),
  ('wangfei', '飞行操作员', 'enabled', '2026-09-08'),
  ('zhaoalgo', '数据分析工程师', 'enabled', '2026-09-06');

SET FOREIGN_KEY_CHECKS = 1;
