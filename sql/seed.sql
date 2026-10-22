-- =====================================================================
-- 地磁导航综合管理平台 · 种子数据（示例数据 + RuoYi 菜单注入）
-- 库: ry-vue  全部幂等可重跑（先删后插）
-- 导入方式（勿用 PowerShell 管道，会损坏中文）：
--   docker cp sql/seed.sql ruoyi-mysql:/tmp/seed.sql
--   docker exec ruoyi-mysql mysql --default-character-set=utf8mb4 -uroot -proot ry-vue -e "source /tmp/seed.sql"
-- 仅修复业务数据乱码：sql/fix-mag-data.sql + fix-encoding-docker.ps1
-- =====================================================================

USE ry-vue;

SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;

-- ---------- 项目 ----------
DELETE FROM project;
INSERT INTO project (id, name, code, owner, status) VALUES
  (1, '华东试验场', 'proj-east', '规划部', 'active'),
  (2, '西北管廊区', 'proj-nw', '运维部', 'active'),
  (3, '演示项目',   'proj-demo', '演示部', 'active');

-- ---------- 空间对象（对齐原型 GIS_OBJECTS 15 个对象，GeoJSON geometry, code=SO-xxx） ----------
DELETE FROM spatial_object;
INSERT INTO spatial_object (id, obj_type, project_id, name, code, description, geometry, altitude_min, altitude_max, attrs, status, version, valid_from, valid_to, created_by, created_at, updated_at) VALUES
(101, 'project_area',       1, 'A区项目范围',  'SO-001', '121.43–121.51°E, 31.19–31.27°N', CAST('{"type":"Polygon","coordinates":[[[121.43,31.19],[121.51,31.19],[121.51,31.27],[121.43,31.27],[121.43,31.19]]]}' AS JSON),   0,  500, JSON_OBJECT('area_code','EA01-A','area_usage','建图/复测','exp_area_id','ea-east-a'), 'active', 1, '2026-08-01', NULL, '张规划', '2026-09-07 10:00:00', '2026-09-07 10:00:00'),
(102, 'airport_point',      1, '主起降场',     'SO-002', '121.435°E, 31.195°N',            CAST('{"type":"Point","coordinates":[121.435,31.195]}' AS JSON),                    0,    5, JSON_OBJECT('airport_type','takeoff_landing','safety_radius',50,'heading',45,'exp_area_id','ea-east-a'), 'active', 1, '2026-08-01', NULL, '张规划', '2026-09-01 10:00:00', '2026-09-01 10:00:00'),
(103, 'airway_corridor',    1, 'A区管廊',      'SO-003', '折线 4 点',                       CAST('{"type":"LineString","coordinates":[[121.44,31.21],[121.46,31.23],[121.48,31.25],[121.50,31.24]]}' AS JSON),                   0,  500, JSON_OBJECT('corridor_type','pipe','width',30,'exp_area_id','ea-east-a'), 'active', 1, '2026-08-01', NULL, '张规划', '2026-09-05 10:00:00', '2026-09-05 10:00:00'),
(104, 'restricted_zone',    1, '军事管制区',   'SO-004', '121.48–121.50°E',                CAST('{"type":"Polygon","coordinates":[[[121.48,31.24],[121.50,31.24],[121.50,31.26],[121.48,31.26],[121.48,31.24]]]}' AS JSON),   0, 1000, JSON_OBJECT('restrict_level','permanent','authority','空管','exp_area_id','ea-east-a'), 'active', 3, '2026-08-01', '2027-12-31', 'admin', '2026-08-20 10:00:00', '2026-09-08 10:00:00'),
(105, 'flight_level',       1, '100m 层',      'SO-005', '100m ± 5m',                    CAST('{"type":"Polygon","coordinates":[[[121.44,31.20],[121.50,31.20],[121.50,31.26],[121.44,31.26],[121.44,31.20]]]}' AS JSON),   95,  105, JSON_OBJECT('level_code','L100','flight_purpose','建图','exp_area_id','ea-east-a'), 'active', 1, '2026-08-01', NULL, '张规划', '2026-09-01 10:00:00', '2026-09-01 10:00:00'),
(106, 'operation_route',    1, 'MAP-0312 航线','SO-006', '24 航点',                      CAST('{"type":"LineString","coordinates":[[121.44,31.22],[121.46,31.24],[121.48,31.22],[121.50,31.25],[121.47,31.26]]}' AS JSON), 50,  120, JSON_OBJECT('route_type','scan','overlap_ratio',0.7,'waypoint_count',24,'exp_area_id','ea-east-a'), 'active', 2, '2026-09-01', NULL, '张规划', '2026-09-08 10:00:00', '2026-09-08 10:00:00'),
(107, 'safety_boundary',    1, 'A区边界',      'SO-007', '缓冲 50m',                     CAST('{"type":"Polygon","coordinates":[[[121.425,31.185],[121.515,31.185],[121.515,31.275],[121.425,31.275],[121.425,31.185]]]}' AS JSON), 0,  200, JSON_OBJECT('boundary_type','geofence','buffer_m',50,'action_on_breach','auto_return','exp_area_id','ea-east-a'), 'active', 1, '2026-08-01', NULL, '张规划', '2026-09-07 10:00:00', '2026-09-07 10:00:00'),
(108, 'project_area',       2, '管廊试验段',   'SO-008', '西北管廊试验段',                CAST('{"type":"Polygon","coordinates":[[[121.52,31.18],[121.58,31.18],[121.58,31.24],[121.52,31.24],[121.52,31.18]]]}' AS JSON),   0,  500, JSON_OBJECT('area_code','NW-P1','area_usage','管廊扫描','exp_area_id','ea-nw-pipe'), 'active', 1, '2026-08-01', NULL, '张规划', '2026-09-06 10:00:00', '2026-09-06 10:00:00'),
(109, 'restricted_zone',    2, '管廊禁入区',   'SO-009', '管廊核心区',                   CAST('{"type":"Polygon","coordinates":[[[121.54,31.20],[121.56,31.20],[121.56,31.22],[121.54,31.22],[121.54,31.20]]]}' AS JSON),   0, 1000, JSON_OBJECT('restrict_level','permanent','authority','管道局','exp_area_id','ea-nw-pipe'), 'active', 1, '2026-08-01', NULL, 'admin', '2026-08-15 10:00:00', '2026-08-15 10:00:00'),
(110, 'project_area',       1, 'B区项目范围',  'SO-010', '121.43–121.47°E, 31.19–31.23°N', CAST('{"type":"Polygon","coordinates":[[[121.43,31.19],[121.47,31.19],[121.47,31.23],[121.43,31.23],[121.43,31.19]]]}' AS JSON),   0,  500, JSON_OBJECT('area_code','EA01-B','area_usage','建图/复测','exp_area_id','ea-east-b'), 'active', 1, '2026-08-01', NULL, '张规划', '2026-09-08 10:00:00', '2026-09-08 10:00:00'),
(111, 'airport_point',      1, 'B区起降点',    'SO-011', '121.432°E, 31.192°N',           CAST('{"type":"Point","coordinates":[121.432,31.192]}' AS JSON),                   0,    5, JSON_OBJECT('airport_type','takeoff_landing','safety_radius',40,'heading',90,'exp_area_id','ea-east-b'), 'active', 1, '2026-08-01', NULL, '张规划', '2026-09-08 10:00:00', '2026-09-08 10:00:00'),
(112, 'operation_route',    1, 'B区补测航线',  'SO-012', '12 航点',                      CAST('{"type":"LineString","coordinates":[[121.435,31.20],[121.44,31.21],[121.445,31.22],[121.45,31.215]]}' AS JSON),          50,  120, JSON_OBJECT('route_type','scan','overlap_ratio',0.7,'waypoint_count',12,'exp_area_id','ea-east-b'), 'active', 1, '2026-09-01', NULL, '张规划', '2026-09-08 10:00:00', '2026-09-08 10:00:00'),
(113, 'flight_level',       1, '100m 层',      'SO-013', '100m ± 5m',                    CAST('{"type":"Polygon","coordinates":[[[121.43,31.19],[121.47,31.19],[121.47,31.23],[121.43,31.23],[121.43,31.19]]]}' AS JSON),   95,  105, JSON_OBJECT('level_code','L100','flight_purpose','建图','exp_area_id','ea-east-b'), 'active', 1, '2026-09-01', NULL, '张规划', '2026-09-08 10:00:00', '2026-09-08 10:00:00'),
(114, 'airway_corridor',    2, '管廊中心线',   'SO-014', '折线 4 点',                     CAST('{"type":"LineString","coordinates":[[121.44,31.21],[121.46,31.23],[121.48,31.25],[121.50,31.24]]}' AS JSON),                   0,  500, JSON_OBJECT('corridor_type','pipe','width',20,'exp_area_id','ea-nw-pipe'), 'active', 1, '2026-09-01', NULL, '张规划', '2026-09-06 10:00:00', '2026-09-06 10:00:00'),
(115, 'operation_route',    2, '管廊扫描航线', 'SO-015', '16 航点',                      CAST('{"type":"LineString","coordinates":[[121.44,31.22],[121.46,31.24],[121.48,31.22],[121.50,31.25],[121.47,31.26]]}' AS JSON), 50,  120, JSON_OBJECT('route_type','scan','overlap_ratio',0.7,'waypoint_count',16,'exp_area_id','ea-nw-pipe'), 'active', 1, '2026-09-01', NULL, '张规划', '2026-09-06 10:00:00', '2026-09-06 10:00:00');

-- ---------- 设备（SY-2: REGISTERED/ONLINE/OFFLINE/BUSY/FAULT 示例） ----------
DELETE FROM device;
INSERT INTO device (id, sn, model, hardware_version, fw_version, map_version, online_status, battery, signal_quality, last_seen) VALUES
  (501, 'UAV-001', 'MagUAV-X10', 'HW-1.2', 'FW-2.3.1', 'MAG-v2.3', 'ONLINE',  82.0, 96, NOW() - INTERVAL 5 SECOND),
  (502, 'UAV-002', 'MagUAV-X10', 'HW-1.2', 'FW-2.3.1', 'MAG-v2.3', 'BUSY',    65.0, 88, NOW() - INTERVAL 3 SECOND),
  (503, 'UAV-003', 'MagUAV-Lite','HW-1.0', 'FW-2.1.0', 'MAG-v2.2', 'OFFLINE', 12.0, NULL, NOW() - INTERVAL 3 HOUR),
  (504, 'UAV-004', 'MagUAV-X10', 'HW-1.3', 'FW-2.4.0', 'MAG-v2.4', 'FAULT',   40.0, 70, NOW() - INTERVAL 40 SECOND);

-- ---------- 设备证书 ----------
DELETE FROM device_cert;
INSERT INTO device_cert (id, device_id, cert_sn, not_before, not_after, status) VALUES
  (601, 501, 'CERT-001', NOW() - INTERVAL 180 DAY, NOW() + INTERVAL 365 DAY, 'valid'),
  (602, 502, 'CERT-002', NOW() - INTERVAL 120 DAY, NOW() + INTERVAL 300 DAY, 'valid'),
  (603, 503, 'CERT-003', NOW() - INTERVAL 200 DAY, NOW() + INTERVAL 90 DAY,  'valid'),
  (604, 504, 'CERT-004', NOW() - INTERVAL 300 DAY, NOW() + INTERVAL 30 DAY,  'valid');

-- ---------- 设备分组 ----------
DELETE FROM device_group_member;
DELETE FROM device_group;
INSERT INTO device_group (id, name, description, created_by, created_at) VALUES
  (701, '华东试验场-A组', '建图主力', 'admin', NOW()),
  (702, 'GNSS测试组',     '拒止导航测试', 'admin', NOW());
INSERT INTO device_group_member (group_id, device_id) VALUES
  (701, 501), (701, 504),
  (702, 503);

-- ---------- 任务（画图/复测/GNSS 各态示例） ----------
DELETE FROM transfer_job;
DELETE FROM mission_device;
DELETE FROM mission;
INSERT INTO mission (id, mission_type, name, code, project_id, height_layer, priority, status, progress, backfill_ratio, created_by, publish_time) VALUES
  (1001, 'mapping',         '华东机场区域建图任务',     'MAP-2026-0312', 1, 'FL-120', 'high',   'COMPLETED', 100, 100.00, 'zhanggui', NOW() - INTERVAL 2 DAY),
  (1002, 'mapping',         '河西走廊建图任务',         'MAP-2026-0313', 2, 'FL-120', 'normal', 'EXECUTING',  65, 58.00, 'zhanggui', NOW() - INTERVAL 3 HOUR),
  (1003, 'recheck',         '华东区域复测任务',         'CHK-2026-0042', 1, 'FL-120', 'normal', 'PENDING_REVIEW', 0, NULL, 'zhanggui', NULL),
  (1004, 'gnss_denied_nav', '管廊 GNSS 拒止导航验证',   'GNSS-2026-0015', 2, 'L80',    'high',   'PUBLISHED',    0, NULL, 'zhanggui', NOW()),
  (1005, 'calibration',     'UAV-001 载体磁标定',       'CAL-2026-0007', 1, NULL,      'normal', 'SAMPLING',     35, NULL, 'zhanggui', NULL),
  (1006, 'mapping',         '演示项目建图任务',         'MAP-2026-0401', 3, 'FL-120', 'normal', 'DRAFT',         0, NULL, 'zhanggui', NULL),
  (1007, 'calibration',     'UAV-005 旋回标定',         'CAL-2026-0022', 1, NULL,      'normal', 'PENDING_REVIEW', 0, NULL, 'zhanggui', NULL),
  (1008, 'calibration',     'UAV-003 多航向标定',       'CAL-2026-0018', 1, NULL,      'normal', 'ARCHIVED',    100, NULL, 'zhanggui', NOW() - INTERVAL 40 DAY);

INSERT INTO mission_device (mission_id, device_id, role, status, bind_time) VALUES
  (1002, 502, 'single', 'executing', NOW() - INTERVAL 3 HOUR),
  (1004, 503, 'single', 'bound', NOW() - INTERVAL 1 DAY);

INSERT INTO transfer_job (id, job_code, device_id, mission_id, transfer_type, total_chunks, done_chunks, progress, status, created_at) VALUES
  (801, 'T-001', 503, 1004, 'resume', 200, 134, 67, 'running', NOW() - INTERVAL 1 HOUR),
  (802, 'T-002', 502, 1002, 'offline', 180, 0, 0, 'pending', NOW() - INTERVAL 30 MINUTE);

-- ---------- 磁图产品（SM-3 示意） ----------
DELETE FROM mag_map_product;
INSERT INTO mag_map_product (id, map_code, name, project_id, version, status, coverage_ratio, resolution_m, uncertainty_m, valid_from, valid_to, drift_params, published_at, published_by) VALUES
  (2001, 'MAG-EA-120', '华东试验场 120m 层磁图', 1, 'v2.3', 'CURRENT', 0.92, 5.00, 3.5, '2026-01-01 00:00:00', '2027-01-01 00:00:00',
   JSON_OBJECT('model','linear','offsets',JSON_OBJECT('bx',12.3,'by',-8.1,'bz',5.6),'rate',JSON_OBJECT('bx',0.02,'by',-0.01,'bz',0.01),'base_version','v2.2'), NOW() - INTERVAL 10 DAY, 'admin'),
  (2002, 'MAG-NW-080', '西北管廊 80m 层磁图',    2, 'v1.5', 'GRAY',    0.78, 10.00, 6.0, '2026-06-01 00:00:00', '2026-12-01 00:00:00',
   JSON_OBJECT('model','linear','offsets',JSON_OBJECT('bx',-2.1,'by',4.4,'bz',0.9),'rate',JSON_OBJECT('bx',0.01,'by',0.01,'bz',0.00),'base_version','v1.4'), NOW() - INTERVAL 1 DAY, 'admin');

-- ---------- 磁图覆盖格点（8×6 网格，对应原型 buildMagCoverageCells 算法） ----------
DELETE FROM mag_coverage_cell;
INSERT INTO mag_coverage_cell (mag_map_id, cell_x, cell_y, lon_min, lon_max, lat_min, lat_max, covered, sigma_nT, quality)
WITH RECURSIVE xi AS (SELECT 0 AS i UNION ALL SELECT i+1 FROM xi WHERE i < 7),
     yj AS (SELECT 0 AS j UNION ALL SELECT j+1 FROM yj WHERE j < 5)
SELECT 2001, i, j,
       ROUND(121.43 + i*0.01, 6), ROUND(121.43 + i*0.01 + 0.009, 6),
       ROUND(31.27 - j*0.013 - 0.012, 6), ROUND(31.27 - j*0.013, 6),
       IF(((i*7+j*3+2)%10)/10 < 0.88, 1, 0),
       IF(((i*7+j*3+2)%10)/10 < 0.88, ROUND(1 + (i+j)*0.05, 2), NULL),
       IF(((i*7+j*3+2)%10)/10 < 0.88, 'good', NULL)
FROM xi CROSS JOIN yj;

INSERT INTO mag_coverage_cell (mag_map_id, cell_x, cell_y, lon_min, lon_max, lat_min, lat_max, covered, sigma_nT, quality)
WITH RECURSIVE xi AS (SELECT 0 AS i UNION ALL SELECT i+1 FROM xi WHERE i < 7),
     yj AS (SELECT 0 AS j UNION ALL SELECT j+1 FROM yj WHERE j < 5)
SELECT 2002, i, j,
       ROUND(121.52 + i*0.008, 6), ROUND(121.52 + i*0.008 + 0.007, 6),
       ROUND(31.24 - j*0.012 - 0.011, 6), ROUND(31.24 - j*0.012, 6),
       IF(((i*7+j*3+5)%10)/10 < 0.78, 1, 0),
       IF(((i*7+j*3+5)%10)/10 < 0.78, ROUND(1 + (i+j)*0.05, 2), NULL),
       IF(((i*7+j*3+5)%10)/10 < 0.78, 'good', NULL)
FROM xi CROSS JOIN yj;

-- ---------- 生产任务 / 算力节点 ----------
DELETE FROM prod_node;
INSERT INTO prod_node (id, addr, capacity, `load`, health, registered_at) VALUES
  (301, 'node-01:18080', 8, 3, 'healthy', NOW() - INTERVAL 30 DAY),
  (302, 'node-02:18080', 8, 8, 'degraded', NOW() - INTERVAL 30 DAY);

DELETE FROM prod_job;
INSERT INTO prod_job (id, source_batch, mission_id, status, stage, progress, priority, node_id, created_at) VALUES
  (3101, 'BATCH-2026-0313', 1002, 'RUNNING',  'solve',     42, 5, 301, NOW() - INTERVAL 4 HOUR),
  (3102, 'BATCH-2026-0312', 1001, 'SUCCEEDED','product',  100, 3, 301, NOW() - INTERVAL 2 DAY);

-- ---------- 导航结果（GNSS 任务示例，用于回放/曲线） ----------
DELETE FROM nav_result;
INSERT INTO nav_result (id, task_id, device_id, ts, lat, lon, altitude, heading, protection_level, confidence, nav_state, fusion_mode)
SELECT 4000 + n, 1004, 501, NOW() - INTERVAL (1000-n) SECOND, 34.60 + n*0.00005, 108.90 + n*0.00004, 82 + n*0.01, 120, 4.2 + n%10*0.3, 0.90, 'NAV', 'mag_imu'
FROM (SELECT 1 n UNION SELECT 2 UNION SELECT 3 UNION SELECT 4 UNION SELECT 5 UNION SELECT 6 UNION SELECT 7 UNION SELECT 8 UNION SELECT 9 UNION SELECT 10) t;

-- ---------- 告警 ----------
DELETE FROM alarm;
INSERT INTO alarm (id, level, alarm_type, source, message, status, created_at) VALUES
  (1, 'critical', 'AL-1',  'device:503',  'UAV-003 离线超时（3 小时未心跳）', 'open', NOW() - INTERVAL 2 HOUR),
  (2, 'warning',  'AL-7',  'mission:1004','航线 NW-RZ-1 禁飞区边缘接近',      'acknowledged', NOW() - INTERVAL 1 HOUR),
  (3, 'warning',  'AL-6',  'job:3101',    '生产任务重试 1 次',                 'open', NOW() - INTERVAL 5 MINUTE);

-- ---------- 操作审计 ----------
DELETE FROM audit_log;
INSERT INTO audit_log (operator, subject_type, action, resource, detail, ts) VALUES
  ('zhanggui','mission','mission.create','mission:1003', JSON_OBJECT('name','华东区域复测任务'), NOW() - INTERVAL 3 HOUR),
  ('lishen',  'mission','mission.review','mission:1003', JSON_OBJECT('action','approve'),        NOW() - INTERVAL 2 HOUR),
  ('admin',   'system', 'menu.update',   'sys_menu:1772000000000012001', JSON_OBJECT('menu','地磁平台'), NOW());

-- ---------- 航线规划 mission_plan（#/mission/plan 页面 list + 地图 route_json） ----------
DELETE FROM mission_plan;
INSERT INTO mission_plan
  (id, plan_name, mission_type, project_id, scan_pattern, height_layer, overlap_pct,
   sample_rate_hz, speed_ms, sensors_json, waypoints, route_json, nfz_conflict, route_valid,
   validation_json, status, mission_id, created_by, created_at, updated_at) VALUES
  (9001, '华东试验场-A区建图', 'mapping', 1, 'grid', '100m', 30, 100, 8,
   '{"mag":true,"imu":true,"gnss":true,"camera":false}', 24,
   '{"type":"LineString","coordinates":[[121.44,31.22],[121.46,31.24],[121.48,31.22],[121.5,31.25],[121.47,31.26]]}',
   0, 1, '{"coord":true,"nfz":true,"clearance":true}', 'DRAFT', NULL, 'zhanggui',
   NOW() - INTERVAL 3 DAY, NOW() - INTERVAL 2 HOUR),
  (9002, '管廊 GNSS 拒止导航验证', 'gnss_denied_nav', 2, 'corridor', 'L80', 20, 200, 10,
   '{"mag":true,"imu":true,"gnss":false,"camera":true}', 16,
   '{"type":"LineString","coordinates":[[121.44,31.21],[121.46,31.23],[121.48,31.25],[121.5,31.24]]}',
   0, 1, '{"coord":true,"nfz":true,"clearance":true}', 'SUBMITTED', 1004, 'zhanggui',
   NOW() - INTERVAL 15 DAY, NOW() - INTERVAL 12 DAY),
  (9003, 'A区 100m 复测计划', 'recheck', 1, 'bow', '100m', 25, 100, 6,
   '{"mag":true,"imu":true,"gnss":true,"camera":false}', 30,
   '{"type":"LineString","coordinates":[[121.435,31.2],[121.44,31.21],[121.445,31.22],[121.45,31.215]]}',
   0, 0, '{"coord":true,"nfz":true,"clearance":false}', 'DRAFT', NULL, 'zhanggui',
   NOW() - INTERVAL 6 DAY, NOW() - INTERVAL 1 DAY);

SET FOREIGN_KEY_CHECKS = 1;

-- =====================================================================
-- RuoYi 菜单注入：顶级「地磁平台」+ 原型 21 个功能菜单
-- 父级 path=pp（无斜杠）+ is_frame=0，后端 getRouterPath 会生成 /pp；子级 path 相对
-- =====================================================================

SET @menu_dir = 1772000000000000001;
SET @sys_user_id = 1;

-- 1) 先清理旧注入（级联由 sys_role_menu 单独 DELETE）
DELETE FROM sys_menu WHERE menu_id BETWEEN 1772000000000000001 AND 1772000000000011021;

-- 顶级目录
INSERT INTO sys_menu (menu_id, menu_name, parent_id, order_num, path, component, is_frame, is_cache, menu_type, visible, status, perms, icon, create_by, create_time, update_by, update_time, remark)
VALUES (@menu_dir, '地磁平台', 0, 1, 'pp', '', 0, 0, 'M', '0', '0', '', 'platform', 1, NOW(), NULL, NULL, '地磁导航综合管理平台');

-- 21 个子菜单（view 与原型一致）
INSERT INTO sys_menu (menu_id, menu_name, parent_id, order_num, path, component, is_frame, is_cache, menu_type, visible, status, perms, icon, create_by, create_time, update_by, update_time, remark) VALUES
(1772000000000011001, '工作台',     @menu_dir, 1,  'dashboard',    'prototype/dashboard', 1, 0, 'C', '0', '0', '', 'dashboard', 1, NOW(), NULL, NULL, ''),
(1772000000000011002, 'GIS 资源管理',@menu_dir, 2, 'gis',          'prototype/gis', 1, 0, 'C', '0', '0', '', 'map',       1, NOW(), NULL, NULL, ''),
(1772000000000011003, '飞行任务',   @menu_dir, 3,  'tasks',        'prototype/tasks', 1, 0, 'C', '0', '0', '', 'task',      1, NOW(), NULL, NULL, ''),
(1772000000000011004, '航线规划',   @menu_dir, 4,  'mission-plan', 'prototype/mission-plan', 1, 0, 'C', '0', '0', '', 'guide',     1, NOW(), NULL, NULL, ''),
(1772000000000011005, '终端管控',   @menu_dir, 5,  'devices',      'prototype/devices', 1, 0, 'C', '0', '0', '', 'device',    1, NOW(), NULL, NULL, ''),
(1772000000000011006, '数据中心',   @menu_dir, 6,  'data',         'prototype/data', 1, 0, 'C', '0', '0', '', 'search',    1, NOW(), NULL, NULL, ''),
(1772000000000011007, '数据曲线',   @menu_dir, 7,  'curves',       'prototype/curves', 1, 0, 'C', '0', '0', '', 'chart',     1, NOW(), NULL, NULL, ''),
(1772000000000011008, '磁图生产',   @menu_dir, 8,  'mag-production', 'prototype/production', 1, 0, 'C', '0', '0', '', 'build',     1, NOW(), NULL, NULL, ''),
(1772000000000011009, '磁图产品库', @menu_dir, 9,  'magmap',       'prototype/magmap', 1, 0, 'C', '0', '0', '', 'international', 1, NOW(), NULL, NULL, ''),
(1772000000000011010, '分析算法',   @menu_dir, 10, 'algo',         'prototype/algo', 1, 0, 'C', '0', '0', '', 'calculator', 1, NOW(), NULL, NULL, ''),
(1772000000000011011, '算法调度',   @menu_dir, 11, 'python',       'prototype/python', 1, 0, 'C', '0', '0', '', 'code',      1, NOW(), NULL, NULL, ''),
(1772000000000011012, '数据源',     @menu_dir, 12, 'datasource',   'prototype/datasource', 1, 0, 'C', '0', '0', '', 'database',  1, NOW(), NULL, NULL, ''),
(1772000000000011013, '实时监控',   @menu_dir, 13, 'live-monitor', 'prototype/monitor', 1, 0, 'C', '0', '0', '', 'eye',       1, NOW(), NULL, NULL, ''),
(1772000000000011014, '数据回放',   @menu_dir, 14, 'replay',       'prototype/replay', 1, 0, 'C', '0', '0', '', 'time',      1, NOW(), NULL, NULL, ''),
(1772000000000011015, '通信网关',   @menu_dir, 15, 'gateway',      'prototype/gateway', 1, 0, 'C', '0', '0', '', 'send',      1, NOW(), NULL, NULL, ''),
(1772000000000011016, '告警中心',   @menu_dir, 16, 'alerts',       'prototype/alerts', 1, 0, 'C', '0', '0', '', 'warning',   1, NOW(), NULL, NULL, ''),
(1772000000000011017, '审计中心',   @menu_dir, 17, 'audit',        'prototype/audit', 1, 0, 'C', '0', '0', '', 'documentation', 1, NOW(), NULL, NULL, ''),
(1772000000000011018, '接口管理',   @menu_dir, 18, 'api',          'prototype/api', 1, 0, 'C', '0', '0', '', 'link',      1, NOW(), NULL, NULL, ''),
(1772000000000011020, '运维中心',   @menu_dir, 19, 'ops',          'prototype/ops', 1, 0, 'C', '0', '0', '', 'tool',      1, NOW(), NULL, NULL, ''),
(1772000000000011021, '需求对照',   @menu_dir, 20, 'gaps',         'prototype/gaps', 1, 0, 'C', '0', '0', '', 'form',      1, NOW(), NULL, NULL, '');

-- 授权给管理员角色（superadmin, role_id=1761300000000000001）
DELETE FROM sys_role_menu WHERE role_id = 1761300000000000001 AND menu_id BETWEEN 1772000000000011001 AND 1772000000000011021;
INSERT INTO sys_role_menu (role_id, menu_id)
SELECT 1761300000000000001, menu_id FROM sys_menu WHERE menu_id BETWEEN 1772000000000011001 AND 1772000000000011021;

-- 授权给普通角色（test1, role_id=1761300000000000003）
DELETE FROM sys_role_menu WHERE role_id = 1761300000000000003 AND menu_id BETWEEN 1772000000000000001 AND 1772000000000011021;
INSERT INTO sys_role_menu (role_id, menu_id)
SELECT 1761300000000000003, menu_id FROM sys_menu WHERE menu_id = 1772000000000000001 OR (menu_id BETWEEN 1772000000000011001 AND 1772000000000011017);