-- =====================================================================
-- 16 个业务页 seed：数据中心/曲线/生产/磁图库/算法/调度/数据源/回放/网关/告警/审计/接口/系统/运维/需求对照
-- 依赖 schema.sql + schema_v2.sql 已执行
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

-- ---------- 曲线采样 mag_raw / imu_gnss ----------
DELETE FROM mag_raw;
INSERT INTO mag_raw (device_id, task_id, ts, mag_x, mag_y, mag_z, quality)
SELECT 502, 1002, NOW() - INTERVAL (60 - n) SECOND,
       0.50 + SIN(n * 0.06) * 0.25,
       0.40 + COS(n * 0.05) * 0.20,
       0.55 + SIN(n * 0.04) * 0.15,
       IF(n % 5 = 0, 1, 2)
FROM (SELECT @r := @r + 1 AS n FROM (SELECT 0 UNION SELECT 1 UNION SELECT 2 UNION SELECT 3 UNION SELECT 4 UNION SELECT 5 UNION SELECT 6 UNION SELECT 7 UNION SELECT 8 UNION SELECT 9) t1,
      (SELECT 0 UNION SELECT 1 UNION SELECT 2 UNION SELECT 3 UNION SELECT 4 UNION SELECT 5) t2, (SELECT @r := 0) init) seq WHERE n <= 60;

DELETE FROM imu_gnss;
INSERT INTO imu_gnss (device_id, task_id, ts, accel_x, accel_y, gyro_x, gnss_lat, gnss_lon, gnss_fix)
SELECT 502, 1002, NOW() - INTERVAL (60 - n) SECOND,
       0.50 + RAND() * 0.10, 0.30 + SIN(n * 0.08) * 0.15,
       SIN(n * 0.1) * 0.05, 31.23 + n * 0.00001, 121.47 + n * 0.00001,
       IF(n % 10 > 1, 4, 1)
FROM (SELECT @i := @i + 1 AS n FROM (SELECT 0 UNION SELECT 1 UNION SELECT 2 UNION SELECT 3 UNION SELECT 4 UNION SELECT 5 UNION SELECT 6 UNION SELECT 7 UNION SELECT 8 UNION SELECT 9) t1,
      (SELECT 0 UNION SELECT 1 UNION SELECT 2 UNION SELECT 3 UNION SELECT 4 UNION SELECT 5) t2, (SELECT @i := 0) init) seq WHERE n <= 60;

-- MAP-2026-0401 + UAV-001 曲线（2026-09-08 08:00 起 600 点）
INSERT INTO mag_raw (device_id, task_id, ts, mag_x, mag_y, mag_z, quality, lat, lon)
SELECT 501, 1006,
       DATE_ADD('2026-09-08 08:00:00', INTERVAL n SECOND),
       0.482 + SIN(n * 0.085) * 0.218 + n * 0.00008,
       0.391 + COS(n * 0.072) * 0.195 + SIN(n * 0.031) * 0.04,
       0.528 + SIN(n * 0.058) * 0.162 + COS(n * 0.019) * 0.03,
       IF(n % 9 = 0, 1, IF(n % 37 = 0, 0, 2)),
       31.2200 + n * 0.000012, 121.4600 + n * 0.000015
FROM (SELECT @m := @m + 1 AS n FROM (SELECT 0 UNION SELECT 1 UNION SELECT 2 UNION SELECT 3 UNION SELECT 4 UNION SELECT 5 UNION SELECT 6 UNION SELECT 7 UNION SELECT 8 UNION SELECT 9) t1,
      (SELECT 0 UNION SELECT 1 UNION SELECT 2 UNION SELECT 3 UNION SELECT 4 UNION SELECT 5 UNION SELECT 6 UNION SELECT 7 UNION SELECT 8 UNION SELECT 9) t2,
      (SELECT 0 UNION SELECT 1 UNION SELECT 2 UNION SELECT 3 UNION SELECT 4 UNION SELECT 5 UNION SELECT 6) t3, (SELECT @m := -1) init) seq WHERE n < 600;

INSERT INTO imu_gnss (device_id, task_id, ts, accel_x, accel_y, accel_z, gyro_x, gyro_y, gyro_z, gnss_lat, gnss_lon, gnss_fix, heading)
SELECT 501, 1006,
       DATE_ADD('2026-09-08 08:00:00', INTERVAL n SECOND),
       0.018 + SIN(n * 0.14) * 0.072, 0.012 + COS(n * 0.11) * 0.058, 9.806 + SIN(n * 0.047) * 0.018,
       SIN(n * 0.19) * 0.038, COS(n * 0.16) * 0.028, SIN(n * 0.09) * 0.022,
       31.2200 + n * 0.000012, 121.4600 + n * 0.000015,
       IF(n < 3, 1, IF(n BETWEEN 120 AND 125, 2, 4)), MOD(n * 2.5, 360)
FROM (SELECT @g := @g + 1 AS n FROM (SELECT 0 UNION SELECT 1 UNION SELECT 2 UNION SELECT 3 UNION SELECT 4 UNION SELECT 5 UNION SELECT 6 UNION SELECT 7 UNION SELECT 8 UNION SELECT 9) t1,
      (SELECT 0 UNION SELECT 1 UNION SELECT 2 UNION SELECT 3 UNION SELECT 4 UNION SELECT 5 UNION SELECT 6 UNION SELECT 7 UNION SELECT 8 UNION SELECT 9) t2,
      (SELECT 0 UNION SELECT 1 UNION SELECT 2 UNION SELECT 3 UNION SELECT 4 UNION SELECT 5 UNION SELECT 6) t3, (SELECT @g := -1) init) seq WHERE n < 600;

-- ---------- 回放事件锚点 ----------
DELETE FROM replay_event;
INSERT INTO replay_event (mission_id, device_id, pos, event_type, label) VALUES
  (1004, 503, 0.12, 'info', '任务开始'),
  (1004, 503, 0.35, 'warn', 'PL 升高 > 5m'),
  (1004, 503, 0.58, 'info', '磁匹配得分 0.84'),
  (1004, 503, 0.82, 'fail', 'GNSS 拒止区进入');

-- ---------- 算法任务 + 分片 ----------
DELETE FROM algo_task_shard;
DELETE FROM quality_report;
DELETE FROM algo_task;
INSERT INTO algo_task (id, task_type, prod_job_id, mission_id, priority, status, progress, shard_total, shard_done, created_by, created_at) VALUES
  (5001, 'map_build',       3101, 1001, 5, 'SUCCEEDED', 100, 8, 8, 'zhaoalgo', NOW() - INTERVAL 2 DAY),
  (5002, 'calib_solve',     NULL, 1005, 3, 'RUNNING',    65, 4, 3, 'zhaoalgo', NOW() - INTERVAL 1 HOUR),
  (5003, 'nav_replay_eval', NULL, 1004, 5, 'PENDING',     0, 6, 0, 'zhaoalgo', NOW() - INTERVAL 30 MINUTE);

INSERT INTO algo_task_shard (task_id, shard_key, status, input_path, output_path) VALUES
  (5002, 'shard-0', 'SUCCESS', '/data/calib/0.in',  '/data/calib/0.out'),
  (5002, 'shard-1', 'SUCCESS', '/data/calib/1.in',  '/data/calib/1.out'),
  (5002, 'shard-2', 'RUNNING', '/data/calib/2.in',  NULL),
  (5002, 'shard-3', 'PENDING', '/data/calib/3.in',  NULL);

INSERT INTO quality_report (algo_task_id, prod_job_id, score, bad_point_rate, rmse, drift_fit, gate, reviewer, metrics) VALUES
  (5001, 3101, 92.5, 0.012, 3.2, 'PASS', 'PASS', 'zhaoalgo', JSON_OBJECT('coverage',0.92,'sigmaP95',4.1));

-- ---------- 算法库 / 指纹 / 融合 / 场景 / 部署 / 仿真 / 外场 ----------
DELETE FROM algo_field_test;
DELETE FROM algo_sim_env;
DELETE FROM algo_deploy_target;
DELETE FROM algo_scenario;
DELETE FROM algo_fusion_config;
DELETE FROM fp_library;
DELETE FROM algo_library;

INSERT INTO algo_library (code, name, module, version, status, lang, description) VALUES
  ('feat_extract', '地磁特征提取', 'mag_feature.py', 'v1.2', 'ACTIVE', 'python', 'Bx/By/Bz 梯度、曲率、局部方差特征'),
  ('fp_build',     '指纹库构建',   'fp_index.py',    'v2.0', 'ACTIVE', 'python', '网格化磁异常指纹 + 空间索引'),
  ('match_pos',    '匹配定位',     'corr_2d.py',     'v1.4', 'ACTIVE', 'python', '2D 相关匹配 / DTW 序列匹配'),
  ('dyn_comp',     '动态环境补偿', 'igrf_wmm.py',    'v1.1', 'ACTIVE', 'python', 'IGRF/WMM 主磁场 + 载体补偿');

INSERT INTO fp_library (code, mag_map_id, project_id, region, tiles, resolution_m, points_count, version, status) VALUES
  ('FP-EA-A', 2001, 1, 'A区实验区域', 128, 50, 1200000, 'v2.3', 'CURRENT'),
  ('FP-EA-B', 2001, 1, 'B区补测区',    42, 50,  380000, 'v1.1', 'GRAY'),
  ('FP-NW',   2002, 2, '管廊实验段',   64, 30,  520000, 'v1.0', 'CURRENT');

INSERT INTO algo_fusion_config (code, filter_type, sensors, imu_rate, mag_rate, process_noise, meas_noise, lidar_weight, vision_weight, status) VALUES
  ('default', 'EKF', JSON_OBJECT('mag',true,'imu',true,'gnss',false,'lidar',false,'vision',false), 200, 100, 0.02, 1.5, 0.3, 0.25, 'ACTIVE');

INSERT INTO algo_scenario (code, name, icon, map_overlap, sample_hz, match_window, pl_target, power, active, remark) VALUES
  ('open_field',   '开阔场',     '🌾', 30, 100, 64,  5.0, 'normal', 1, NULL),
  ('underground',  '地下/管廊',  '🏗', 40, 150, 96,  3.0, 'high',   0, NULL),
  ('deep_sea',     '深海/远海',  '🌊', 25,  50, 48,  8.0, 'low',    0, NULL),
  ('urban_metal',  '金属密集区', '🏙', 35, 120, 128, 4.0, 'high',   0, NULL);

INSERT INTO algo_deploy_target (code, platform, os, runtime, latency_ms, memory_mb, status) VALUES
  ('arm-jetson', 'ARM · Jetson Orin NX', 'Linux 5.15', 'ONNX + TensorRT', 12, 256, 'verified'),
  ('arm-rk3588', 'ARM · RK3588',         'Linux 5.10', 'NCNN',            18, 180, 'verified'),
  ('fpga-zynq',  'FPGA · Zynq UltraScale+', 'Petalinux', 'HLS mag_pre',   3,  64,  'beta');

INSERT INTO algo_sim_env (code, name, scene, host, last_run, pass_count, fail_count, status) VALUES
  ('gazebo', 'Gazebo Harmonic', 'urban_mag_world.sdf', 'sim-01', NOW() - INTERVAL 1 DAY, 12, 1, 'ready'),
  ('webots', 'Webots R2025a',   'pipeline_corridor.wbt', 'sim-02', NOW() - INTERVAL 2 DAY, 8, 0, 'ready');

INSERT INTO algo_field_test (code, site, test_date, cep_m, pl95_m, duration, report_key, result) VALUES
  ('FT-2026-09', '华东试验场 A区', '2026-09-06', 2.1, 4.8, '45min', 'field_report_0906.pdf', 'pass'),
  ('FT-2026-08', '西北管廊段',     '2026-08-28', 3.4, 6.2, '30min', 'field_report_0828.pdf', 'pass');

-- ---------- Python Worker / Instance ----------
DELETE FROM py_instance;
DELETE FROM py_worker;
INSERT INTO py_worker (worker_code, host, cpu_pct, mem_pct, gpu_pct, task_count, status, last_heartbeat) VALUES
  ('worker-01', 'gpu-node-01', 67.0, 54.0, 82.0, 2, 'busy', NOW()),
  ('worker-02', 'gpu-node-02', 23.0, 41.0, 12.0, 0, 'idle', NOW()),
  ('worker-03', 'cpu-node-01', 45.0, 38.0,  0.0, 1, 'busy', NOW());

INSERT INTO py_instance (instance_code, instance_type, image, cpu_cores, memory_gb, gpu_count, status) VALUES
  ('inst-mag-v23', 'mag_solver',     'mag-processor:2.3', '4', '16Gi', '1', 'running'),
  ('inst-preproc', 'preprocess',     'mag-pre:1.1',       '2', '8Gi',  '0', 'running'),
  ('inst-qa',      'quality_check',  'mag-qa:1.0',        '1', '4Gi',  '0', 'stopped');

-- ---------- 基础设施数据源 ----------
DELETE FROM infra_connection;
INSERT INTO infra_connection (name, conn_type, endpoint, status, metrics, last_check) VALUES
  ('TDengine 时序库', 'timeseries', 'tdengine:6041', 'online',   JSON_OBJECT('records','12.4M'), NOW()),
  ('MinIO 对象存储',  'object',     'minio:9000',    'online',   JSON_OBJECT('records','8.2 TB'), NOW()),
  ('PostGIS 空间库',  'spatial',    'postgis:5432',  'online',   JSON_OBJECT('records','45K features'), NOW()),
  ('Redis 缓存',      'cache',      'redis:6379',    'online',   JSON_OBJECT('records','2.1K keys'), NOW()),
  ('Kafka 消息流',    'stream',     'kafka:9092',    'degraded', JSON_OBJECT('records','340K/min'), NOW());

-- ---------- 接口台账 ----------
DELETE FROM api_endpoint;
INSERT INTO api_endpoint (ep_code, ep_type, service_name, method, proto, topic, mqtt_dir, qos, version, status, remark) VALUES
  ('spatial-objects', 'rest', 'mag-service', 'GET', '/api/v1/spatial-objects', NULL, NULL, NULL, 'v1', 'ok', '空间对象 CRUD'),
  ('missions-create', 'rest', 'mag-service', 'POST', '/api/v1/missions', NULL, NULL, NULL, 'v1', 'ok', '创建任务'),
  ('telemetry-mag',   'mqtt', NULL, NULL, NULL, 'v1/{sn}/telemetry/mag', 'in', 1, 'v1', 'ok', '地磁遥测'),
  ('cmd-task',        'mqtt', NULL, NULL, NULL, 'v1/{sn}/cmd/task', 'out', 1, 'v1', 'ok', '任务下发'),
  ('NavService',      'grpc', 'nav-grpc', 'MatchPosition', 'nav.proto', NULL, NULL, NULL, 'v1', 'ok', '磁匹配定位');

-- ---------- 运维服务 / 指标 ----------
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

-- ---------- 安全基线 ----------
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

-- 审计日志补 hash（若为空则由 Java 重建链）
UPDATE audit_log SET hash = SHA2(CONCAT(IFNULL(operator,''), action, IFNULL(resource,''), ts), 256) WHERE hash IS NULL OR hash = '';

SET FOREIGN_KEY_CHECKS = 1;
