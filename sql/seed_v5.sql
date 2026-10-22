-- =====================================================================
-- 航线规划（mission_plan）：/pp/tasks#/mission/plan 全部交互数据
-- =====================================================================
CREATE TABLE IF NOT EXISTS mission_plan (
  id            BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
  plan_name     VARCHAR(128) NOT NULL,
  mission_type  VARCHAR(24)  NOT NULL DEFAULT 'mapping',
  project_id    BIGINT UNSIGNED NULL,
  scan_pattern  VARCHAR(24)  NULL,
  height_layer  VARCHAR(24)  NULL,
  overlap_pct   INT          NULL,
  sample_rate_hz INT         NULL,
  speed_ms      INT          NULL,
  sensors_json  JSON         NULL,
  waypoints     INT          NULL DEFAULT 0,
  route_json    JSON         NULL,
  nfz_conflict  TINYINT(1)   NOT NULL DEFAULT 0,
  route_valid   TINYINT(1)   NOT NULL DEFAULT 1,
  validation_json JSON       NULL,
  status        VARCHAR(24)  NOT NULL DEFAULT 'DRAFT',
  mission_id    BIGINT UNSIGNED NULL,
  created_by    VARCHAR(64)  NULL,
  created_at    DATETIME     NULL,
  updated_at    DATETIME     NULL,
  KEY idx_mp_status (status),
  KEY idx_mp_project (project_id),
  KEY idx_mp_updated (updated_at),
  CONSTRAINT fk_mp_mission FOREIGN KEY (mission_id) REFERENCES mission (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='航线规划草稿';

-- ---------- 种子数据 ----------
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