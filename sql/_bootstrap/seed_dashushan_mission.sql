USE `mag_mission`;
SET NAMES utf8mb4;
DELETE FROM mission_device WHERE mission_id = 1201;
DELETE FROM mission_plan WHERE id = 9101;
DELETE FROM mission WHERE id = 1201;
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
SELECT id, code, name, status FROM mission WHERE id = 1201;
