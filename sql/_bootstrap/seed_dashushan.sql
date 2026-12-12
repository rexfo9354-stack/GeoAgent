-- =====================================================================
-- seed_dashushan：合肥大蜀山地磁采集作业区（ry-vue 单体兼容参考）
-- 四至：117.18–117.20°E，31.85–31.86°N
-- 图层：项目区 / 起降点 / 管廊 / 管制区 / 高度层 / 作业航线 / 安全边界 / 标注 + 无人机
--
-- 阶段0 多库环境下请改用分文件 + scripts/apply_seed_dashushan.ps1：
--   seed_dashushan_spatial.sql  → mag_spatial（图层）
--   seed_dashushan_project.sql  → ry-vue.project
--   seed_dashushan_device.sql   → mag_device
--   seed_dashushan_mission.sql  → mag_mission
-- =====================================================================
USE `ry-vue`;
SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;

-- 幂等清理（本包专用 ID 段）
DELETE FROM mission_device WHERE mission_id BETWEEN 1201 AND 1299;
DELETE FROM mission_plan WHERE id BETWEEN 9101 AND 9199;
DELETE FROM mission WHERE id BETWEEN 1201 AND 1299;
DELETE FROM device_group_member WHERE group_id = 710;
DELETE FROM device_group WHERE id = 710;
DELETE FROM device_cert WHERE id BETWEEN 610 AND 619;
DELETE FROM device WHERE id BETWEEN 510 AND 519;
DELETE FROM mag_coverage_cell WHERE mag_map_id = 2010;
DELETE FROM mag_map_product WHERE id = 2010;
DELETE FROM spatial_object WHERE id BETWEEN 4001 AND 4099;
DELETE FROM project WHERE id = 7;

-- ---------- 项目 ----------
INSERT INTO project (id, name, code, owner, status) VALUES
  (7, '大蜀山地磁采集区', 'proj-ds', '合肥试验组', 'active');

-- ---------- 磁图产品（示意覆盖） ----------
INSERT INTO mag_map_product
  (id, map_code, name, project_id, version, status, coverage_ratio, resolution_m, uncertainty_m,
   valid_from, valid_to, drift_params, published_at, published_by)
VALUES
  (2010, 'MAG-DS-100', '大蜀山 100m 层磁图', 7, 'v0.1', 'GRAY', 0.35, 10.0, 5.0,
   '2026-12-01 00:00:00', '2027-12-01 00:00:00',
   CAST('{"model":"linear","offsets":{"bx":1.2,"by":-0.6,"bz":0.4}}' AS JSON),
   NOW(), 'seed_ds');

INSERT INTO mag_coverage_cell
  (mag_map_id, cell_x, cell_y, lon_min, lon_max, lat_min, lat_max, covered, sigma_nT, quality)
VALUES
  (2010, 0, 0, 117.180000, 117.185000, 31.850000, 31.852500, 1, 12.4, 'good'),
  (2010, 1, 0, 117.185000, 117.190000, 31.850000, 31.852500, 1, 11.8, 'good'),
  (2010, 2, 0, 117.190000, 117.195000, 31.850000, 31.852500, 0, NULL, NULL),
  (2010, 3, 0, 117.195000, 117.200000, 31.850000, 31.852500, 1, 13.1, 'fair'),
  (2010, 0, 1, 117.180000, 117.185000, 31.852500, 31.855000, 1, 10.9, 'good'),
  (2010, 1, 1, 117.185000, 117.190000, 31.852500, 31.855000, 1, 9.7,  'good'),
  (2010, 2, 1, 117.190000, 117.195000, 31.852500, 31.855000, 1, 10.2, 'good'),
  (2010, 3, 1, 117.195000, 117.200000, 31.852500, 31.855000, 0, NULL, NULL),
  (2010, 0, 2, 117.180000, 117.185000, 31.855000, 31.857500, 1, 11.5, 'good'),
  (2010, 1, 2, 117.185000, 117.190000, 31.855000, 31.857500, 1, 8.9,  'good'),
  (2010, 2, 2, 117.190000, 117.195000, 31.855000, 31.857500, 1, 9.4,  'good'),
  (2010, 3, 2, 117.195000, 117.200000, 31.855000, 31.857500, 1, 12.0, 'good'),
  (2010, 0, 3, 117.180000, 117.185000, 31.857500, 31.860000, 0, NULL, NULL),
  (2010, 1, 3, 117.185000, 117.190000, 31.857500, 31.860000, 1, 10.1, 'good'),
  (2010, 2, 3, 117.190000, 117.195000, 31.857500, 31.860000, 1, 9.8,  'good'),
  (2010, 3, 3, 117.195000, 117.200000, 31.857500, 31.860000, 1, 11.2, 'good');

-- ---------- 空间对象（GIS 图层） ----------
-- 用户给定四至（闭合环）：
--   (117.18,31.86) (117.18,31.85) (117.20,31.85) (117.20,31.86)
INSERT INTO spatial_object
  (id, obj_type, project_id, name, code, description, geometry,
   altitude_min, altitude_max, attrs, status, version, valid_from, valid_to,
   created_by, created_at, updated_at)
VALUES
-- 1) 项目区
(4001, 'project_area', 7, '大蜀山项目区', 'SO-DS-01',
 '117.18–117.20°E, 31.85–31.86°N 地磁采集作业区',
 CAST('{"type":"Polygon","coordinates":[[[117.18,31.86],[117.18,31.85],[117.20,31.85],[117.20,31.86],[117.18,31.86]]]}' AS JSON),
 0, 500,
 CAST('{"area_code":"DS01","area_usage":"地磁采集/建图","exp_area_id":"ea-ds-main","region":"合肥大蜀山"}' AS JSON),
 'active', 1, '2026-12-01', NULL, 'seed_ds', NOW(3), NOW(3)),

-- 2) 起降点（西南侧主起降 + 东北备降）
(4002, 'airport_point', 7, '大蜀山主起降点', 'SO-DS-02',
 '117.182°E, 31.8515°N',
 CAST('{"type":"Point","coordinates":[117.182,31.8515]}' AS JSON),
 0, 5,
 CAST('{"airport_type":"takeoff_landing","safety_radius":50,"heading":45,"exp_area_id":"ea-ds-main"}' AS JSON),
 'active', 1, '2026-12-01', NULL, 'seed_ds', NOW(3), NOW(3)),

(4003, 'airport_point', 7, '大蜀山备降点', 'SO-DS-03',
 '117.198°E, 31.8585°N',
 CAST('{"type":"Point","coordinates":[117.198,31.8585]}' AS JSON),
 0, 5,
 CAST('{"airport_type":"emergency","safety_radius":40,"heading":225,"exp_area_id":"ea-ds-main"}' AS JSON),
 'active', 1, '2026-12-01', NULL, 'seed_ds', NOW(3), NOW(3)),

-- 3) 管廊（东西向管廊中心线）
(4004, 'airway_corridor', 7, '大蜀山管廊', 'SO-DS-04',
 '东西向管廊中心线，宽 30m',
 CAST('{"type":"LineString","coordinates":[[117.181,31.855],[117.186,31.8552],[117.191,31.855],[117.196,31.8548],[117.199,31.855]]}' AS JSON),
 0, 500,
 CAST('{"corridor_type":"pipe","width":30,"exp_area_id":"ea-ds-main"}' AS JSON),
 'active', 1, '2026-12-01', NULL, 'seed_ds', NOW(3), NOW(3)),

-- 4) 管制区（东北角永久管制）
(4005, 'restricted_zone', 7, '大蜀山管制区', 'SO-DS-05',
 '东北角永久禁飞/管制',
 CAST('{"type":"Polygon","coordinates":[[[117.194,31.857],[117.1995,31.857],[117.1995,31.8595],[117.194,31.8595],[117.194,31.857]]]}' AS JSON),
 0, 1000,
 CAST('{"restrict_level":"permanent","authority":"空管","exp_area_id":"ea-ds-main"}' AS JSON),
 'active', 1, '2026-12-01', '2027-12-31', 'seed_ds', NOW(3), NOW(3)),

-- 5) 高度层（80m / 100m）
(4006, 'flight_level', 7, '大蜀山 80m 高度层', 'SO-DS-06',
 '80m ± 5m 扫描层',
 CAST('{"type":"Polygon","coordinates":[[[117.18,31.86],[117.18,31.85],[117.20,31.85],[117.20,31.86],[117.18,31.86]]]}' AS JSON),
 75, 85,
 CAST('{"level_code":"L80","flight_purpose":"地磁采集","exp_area_id":"ea-ds-main"}' AS JSON),
 'active', 1, '2026-12-01', NULL, 'seed_ds', NOW(3), NOW(3)),

(4007, 'flight_level', 7, '大蜀山 100m 高度层', 'SO-DS-07',
 '100m ± 5m 建图层',
 CAST('{"type":"Polygon","coordinates":[[[117.18,31.86],[117.18,31.85],[117.20,31.85],[117.20,31.86],[117.18,31.86]]]}' AS JSON),
 95, 105,
 CAST('{"level_code":"L100","flight_purpose":"建图","exp_area_id":"ea-ds-main"}' AS JSON),
 'active', 1, '2026-12-01', NULL, 'seed_ds', NOW(3), NOW(3)),

-- 6) 作业航线（往复扫描，避开东北管制区）
(4008, 'operation_route', 7, '大蜀山作业航线', 'SO-DS-08',
 '往复扫描 12 航点，航高 100m',
 CAST('{"type":"LineString","coordinates":[[117.182,31.8515],[117.182,31.852],[117.193,31.852],[117.193,31.8535],[117.182,31.8535],[117.182,31.855],[117.193,31.855],[117.193,31.8565],[117.182,31.8565],[117.182,31.858],[117.193,31.858],[117.198,31.8585]]}' AS JSON),
 95, 105,
 CAST('{"route_type":"scan","overlap_ratio":0.7,"waypoint_count":12,"exp_area_id":"ea-ds-main","business":"mapping"}' AS JSON),
 'active', 1, '2026-12-01', NULL, 'seed_ds', NOW(3), NOW(3)),

-- 7) 安全边界（项目区外扩约 200m 缓冲）
(4009, 'safety_boundary', 7, '大蜀山安全边界', 'SO-DS-09',
 '项目区外扩约 200m 电子围栏',
 CAST('{"type":"Polygon","coordinates":[[[117.178,31.848],[117.202,31.848],[117.202,31.862],[117.178,31.862],[117.178,31.848]]]}' AS JSON),
 0, 200,
 CAST('{"boundary_type":"geofence","buffer_m":200,"action_on_breach":"auto_return","exp_area_id":"ea-ds-main"}' AS JSON),
 'active', 1, '2026-12-01', NULL, 'seed_ds', NOW(3), NOW(3)),

-- 8) 标注
(4010, 'map_note', 7, '大蜀山采集区', 'SO-DS-10',
 '中心标注',
 CAST('{"type":"Point","coordinates":[117.19,31.855]}' AS JSON),
 0, 200,
 CAST('{"text":"大蜀山地磁采集作业区","exp_area_id":"ea-ds-main"}' AS JSON),
 'active', 1, '2026-12-01', NULL, 'seed_ds', NOW(3), NOW(3)),

(4011, 'map_note', 7, '主起降场标注', 'SO-DS-11',
 '起降点旁标注',
 CAST('{"type":"Point","coordinates":[117.1825,31.8518]}' AS JSON),
 0, 50,
 CAST('{"text":"主起降场","exp_area_id":"ea-ds-main"}' AS JSON),
 'active', 1, '2026-12-01', NULL, 'seed_ds', NOW(3), NOW(3)),

(4012, 'map_note', 7, '管制区警示', 'SO-DS-12',
 '管制区警示标注',
 CAST('{"type":"Point","coordinates":[117.1965,31.8582]}' AS JSON),
 0, 200,
 CAST('{"text":"永久管制区 禁入","exp_area_id":"ea-ds-main"}' AS JSON),
 'active', 1, '2026-12-01', NULL, 'seed_ds', NOW(3), NOW(3));

-- ---------- 无人机设备 ----------
INSERT INTO device
  (id, sn, model, hardware_version, fw_version, map_version, online_status,
   battery, signal_quality, last_seen, capabilities, status)
VALUES
  (510, 'UAV-DS-01', 'MagUAV-X10', 'HW-1.3', 'FW-2.4.0', 'MAG-DS-v0.1', 'ONLINE',
   88.0, 95, NOW() - INTERVAL 8 SECOND,
   CAST('{"sensors":["mag","imu","gnss"],"max_alt":150,"payload":"mag-probe","home":[117.182,31.8515]}' AS JSON),
   'active'),
  (511, 'UAV-DS-02', 'MagUAV-Lite', 'HW-1.1', 'FW-2.2.0', 'MAG-DS-v0.1', 'BUSY',
   61.0, 90, NOW() - INTERVAL 4 SECOND,
   CAST('{"sensors":["mag","imu","gnss"],"max_alt":120,"payload":"mag-probe","home":[117.182,31.8515]}' AS JSON),
   'active');

INSERT INTO device_cert (id, device_id, cert_sn, not_before, not_after, status) VALUES
  (610, 510, 'CERT-DS-01', NOW() - INTERVAL 30 DAY, NOW() + INTERVAL 335 DAY, 'valid'),
  (611, 511, 'CERT-DS-02', NOW() - INTERVAL 20 DAY, NOW() + INTERVAL 345 DAY, 'valid');

INSERT INTO device_group (id, name, description, created_by, created_at) VALUES
  (710, '大蜀山采集组', '合肥大蜀山地磁采集无人机编组', 'seed_ds', NOW());

INSERT INTO device_group_member (group_id, device_id) VALUES
  (710, 510), (710, 511);

-- ---------- 任务 / 航线计划 ----------
INSERT INTO mission
  (id, mission_type, name, code, project_id, height_layer, priority, status,
   progress, backfill_ratio, created_by, publish_time)
VALUES
  (1201, 'mapping', '大蜀山地磁建图任务', 'MAP-DS-2026-1201', 7, 'L100', 'high',
   'PUBLISHED', 0, NULL, 'seed_ds', NOW());

INSERT INTO mission_device (mission_id, device_id, role, status, bind_time) VALUES
  (1201, 510, 'leader', 'bound', NOW()),
  (1201, 511, 'member', 'bound', NOW());

INSERT INTO mission_plan
  (id, plan_name, mission_type, project_id, scan_pattern, height_layer, overlap_pct,
   sample_rate_hz, speed_ms, sensors_json, waypoints, route_json, nfz_conflict, route_valid,
   validation_json, status, mission_id, created_by, created_at, updated_at)
VALUES
  (9101, '大蜀山往复建图航线', 'mapping', 7, 'grid', '100m', 30, 100, 8,
   '{"mag":true,"imu":true,"gnss":true,"camera":false}', 12,
   '{"type":"LineString","coordinates":[[117.182,31.8515],[117.182,31.852],[117.193,31.852],[117.193,31.8535],[117.182,31.8535],[117.182,31.855],[117.193,31.855],[117.193,31.8565],[117.182,31.8565],[117.182,31.858],[117.193,31.858],[117.198,31.8585]]}',
   0, 1, '{"coord":true,"nfz":true,"clearance":true}', 'APPROVED', 1201, 'seed_ds',
   NOW(), NOW());

SET FOREIGN_KEY_CHECKS = 1;

-- 校验摘要
SELECT 'project' AS kind, COUNT(*) AS cnt FROM project WHERE id = 7
UNION ALL
SELECT 'spatial_object', COUNT(*) FROM spatial_object WHERE project_id = 7
UNION ALL
SELECT 'device', COUNT(*) FROM device WHERE id IN (510, 511)
UNION ALL
SELECT 'mission', COUNT(*) FROM mission WHERE id = 1201;
