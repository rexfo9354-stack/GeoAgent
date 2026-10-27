-- 修复地磁业务表中文乱码（重灌 seed 业务段，勿手改）
-- 应用：docker cp 后 source，客户端必须 --default-character-set=utf8mb4
SET NAMES utf8mb4;
USE ry-vue;
SET FOREIGN_KEY_CHECKS = 0;

DELETE FROM project;
INSERT INTO project (id, name, code, owner, status) VALUES
  (1, '华东试验场', 'proj-east', '规划部', 'active'),
  (2, '西北管廊区', 'proj-nw', '运维部', 'active'),
  (3, '演示项目',   'proj-demo', '演示部', 'active');

DELETE FROM spatial_object;
INSERT INTO spatial_object (id, obj_type, project_id, name, code, altitude_min, altitude_max, attrs) VALUES
  (11, 'project_area',    1, '华东核心试验区', 'EA-CORE',     0,  500, JSON_OBJECT('area_code','EA01','area_usage','建图/复测')),
  (12, 'airport_point',   1, '浦东起飞点',     'PUD-AIR',     0,    5, JSON_OBJECT('airport_type','takeoff_landing','safety_radius',50)),
  (13, 'air_corridor',    2, '西北输气管廊',   'NW-GAS-L1', -20,  500, JSON_OBJECT('corridor_type','gas','width',30)),
  (14, 'restricted_zone', 2, '西北禁飞区',     'NW-RZ-1',     0, 1000, JSON_OBJECT('restrict_level','permanent','authority','空管')),
  (15, 'flight_level',    1, '建图高度层 120m','FL-120',    110,  130, JSON_OBJECT('level_code','L120','flight_purpose','建图')),
  (16, 'operation_route', 3, '演示巡逻航线',   'DEMO-RT-1',  50,  120, JSON_OBJECT('route_type','scan','overlap_ratio',0.7)),
  (17, 'safety_boundary', 3, '演示安全边界',   'DEMO-SB-1',   0,  200, JSON_OBJECT('boundary_type','geofence','action_on_breach','auto_return'));

DELETE FROM device;
INSERT INTO device (id, sn, model, hardware_version, fw_version, map_version, online_status, battery, signal_quality, last_seen) VALUES
  (501, 'UAV-001', 'MagUAV-X10', 'HW-1.2', 'FW-2.3.1', 'MAG-v2.3', 'ONLINE',  82.0, 96, NOW() - INTERVAL 5 SECOND),
  (502, 'UAV-002', 'MagUAV-X10', 'HW-1.2', 'FW-2.3.1', 'MAG-v2.3', 'BUSY',    65.0, 88, NOW() - INTERVAL 3 SECOND),
  (503, 'UAV-003', 'MagUAV-Lite','HW-1.0', 'FW-2.1.0', 'MAG-v2.2', 'OFFLINE', 12.0, NULL, NOW() - INTERVAL 3 HOUR),
  (504, 'UAV-004', 'MagUAV-X10', 'HW-1.3', 'FW-2.4.0', 'MAG-v2.4', 'FAULT',   40.0, 70, NOW() - INTERVAL 40 SECOND);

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

DELETE FROM mag_map_product;
INSERT INTO mag_map_product (id, map_code, name, project_id, version, status, coverage_ratio, resolution_m, uncertainty_m, valid_from, valid_to, drift_params, published_at, published_by) VALUES
  (2001, 'MAG-EA-120', '华东试验场 120m 层磁图', 1, 'v2.3', 'CURRENT', 0.92, 5.00, 3.5, '2026-01-01 00:00:00', '2027-01-01 00:00:00',
   JSON_OBJECT('model','linear','offsets',JSON_OBJECT('bx',12.3,'by',-8.1,'bz',5.6),'rate',JSON_OBJECT('bx',0.02,'by',-0.01,'bz',0.01),'base_version','v2.2'), NOW() - INTERVAL 10 DAY, 'admin'),
  (2002, 'MAG-NW-080', '西北管廊 80m 层磁图',    2, 'v1.5', 'GRAY',    0.78, 10.00, 6.0, '2026-06-01 00:00:00', '2026-12-01 00:00:00',
   JSON_OBJECT('model','linear','offsets',JSON_OBJECT('bx',-2.1,'by',4.4,'bz',0.9),'rate',JSON_OBJECT('bx',0.01,'by',0.01,'bz',0.00),'base_version','v1.4'), NOW() - INTERVAL 1 DAY, 'admin');

DELETE FROM prod_node;
INSERT INTO prod_node (id, addr, capacity, `load`, health, registered_at) VALUES
  (301, 'node-01:18080', 8, 3, 'healthy', NOW() - INTERVAL 30 DAY),
  (302, 'node-02:18080', 8, 8, 'degraded', NOW() - INTERVAL 30 DAY);

DELETE FROM prod_job;
INSERT INTO prod_job (id, source_batch, mission_id, status, stage, progress, priority, node_id, created_at) VALUES
  (3101, 'BATCH-2026-0313', 1002, 'RUNNING',  'solve',     42, 5, 301, NOW() - INTERVAL 4 HOUR),
  (3102, 'BATCH-2026-0312', 1001, 'SUCCEEDED','product',  100, 3, 301, NOW() - INTERVAL 2 DAY);

DELETE FROM nav_result;
INSERT INTO nav_result (id, task_id, device_id, ts, lat, lon, altitude, heading, protection_level, confidence, nav_state, fusion_mode)
SELECT 4000 + n, 1004, 501, NOW() - INTERVAL (1000-n) SECOND, 34.60 + n*0.00005, 108.90 + n*0.00004, 82 + n*0.01, 120, 4.2 + n%10*0.3, 0.90, 'NAV', 'mag_imu'
FROM (SELECT 1 n UNION SELECT 2 UNION SELECT 3 UNION SELECT 4 UNION SELECT 5 UNION SELECT 6 UNION SELECT 7 UNION SELECT 8 UNION SELECT 9 UNION SELECT 10) t;

DELETE FROM alarm;
INSERT INTO alarm (id, level, alarm_type, source, message, status, created_at) VALUES
  (1, 'critical', 'AL-1',  'device:503',  'UAV-003 离线超时（3 小时未心跳）', 'open', NOW() - INTERVAL 2 HOUR),
  (2, 'warning',  'AL-7',  'mission:1004','航线 NW-RZ-1 禁飞区边缘接近',      'acknowledged', NOW() - INTERVAL 1 HOUR),
  (3, 'warning',  'AL-6',  'job:3101',    '生产任务重试 1 次',                 'open', NOW() - INTERVAL 5 MINUTE);

DELETE FROM audit_log;
INSERT INTO audit_log (operator, subject_type, action, resource, detail, ts) VALUES
  ('zhanggui','mission','mission.create','mission:1003', JSON_OBJECT('name','华东区域复测任务'), NOW() - INTERVAL 3 HOUR),
  ('lishen',  'mission','mission.review','mission:1003', JSON_OBJECT('action','approve'),        NOW() - INTERVAL 2 HOUR),
  ('admin',   'system', 'menu.update',   'sys_menu:1772000000000012001', JSON_OBJECT('menu','地磁平台'), NOW());

SET FOREIGN_KEY_CHECKS = 1;
