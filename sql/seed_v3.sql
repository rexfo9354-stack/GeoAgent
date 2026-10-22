-- =====================================================================
-- 补种：设备 5-11 / 标定系数 / 网关连接 / 传输任务 / 生产任务补种
-- 与原型 mock（GW_CONNECTIONS/GW_TRANSFERS/CALIB_COEFFS/PROD_QUEUE）对齐
-- 导入：docker cp 后 docker exec ... mysql --default-character-set=utf8mb4
-- =====================================================================

SET FOREIGN_KEY_CHECKS = 0;

-- ---------- 设备补齐（SY-2 状态机示例，UAV-005/007/009/010/011） ----------
INSERT INTO device (id, sn, model, hardware_version, fw_version, map_version, online_status, battery, signal_quality, last_seen) VALUES
  (505, 'UAV-005', 'MagUAV-Lite','HW-1.0', 'FW-2.2.0', 'MAG-v2.3', 'ONLINE',   78.0, 92, NOW() - INTERVAL 8 SECOND),
  (506, 'UAV-006', 'MagUAV-X10', 'HW-1.3', 'FW-2.4.0', 'MAG-v1.5', 'ONLINE',   90.0, 99, NOW() - INTERVAL 2 SECOND),
  (507, 'UAV-007', 'MagUAV-X10', 'HW-1.2', 'FW-1.8.0', 'MAG-v1.8', 'OFFLINE',   6.0, NULL, NOW() - INTERVAL 26 HOUR),
  (508, 'UAV-008', 'MagUAV-X10', 'HW-1.3', 'FW-2.4.0', 'MAG-v2.3', 'BUSY',     71.0, 85, NOW() - INTERVAL 4 SECOND),
  (509, 'UAV-009', 'MagUAV-X10', 'HW-1.2', 'FW-2.0.0', 'MAG-v2.1', 'ONLINE',   66.0, 90, NOW() - INTERVAL 10 SECOND),
  (510, 'UAV-010', 'MagUAV-Lite','HW-1.1', 'FW-2.5.0-beta1','MAG-v2.3','UPDATING', 100.0, 80, NOW() - INTERVAL 1 MINUTE),
  (511, 'UAV-011', 'MagUAV-X10', 'HW-1.2', 'FW-2.1.0', 'MAG-v1.5', 'FAULT',    33.0, 55, NOW() - INTERVAL 15 MINUTE)
ON DUPLICATE KEY UPDATE sn = VALUES(sn);

-- ---------- 载体磁标定系数（算法页 SM-5 台账，对应 CALIB_COEFFS） ----------
DELETE FROM calib_coeff;
INSERT INTO calib_coeff (id, device_id, version, status, method, coefficient, residual_rms, max_residual, valid_from, valid_to, mission_id, project_id, reviewed_by, reviewed_at, created_by, created_at, updated_at) VALUES
  (4101, 503, 'CAL-v1.0.20260801', 'ACTIVE',      'multi_heading', JSON_OBJECT('scale',JSON_OBJECT('sx',1.002,'sy',0.998,'sz',1.001),'offset',JSON_OBJECT('ox',12.3,'oy',-8.1,'oz',5.6)), 28.00, 45.00, '2026-08-01 00:00:00', '2026-12-01 00:00:00', 1005, 1, 'zhaoalgo', NOW() - INTERVAL 40 DAY, 'zhaoalgo', NOW() - INTERVAL 40 DAY, NOW() - INTERVAL 40 DAY),
  (4102, 501, 'CAL-v1.0.20260715', 'ACTIVE',      'yaw_spin',     JSON_OBJECT('scale',JSON_OBJECT('sx',1.001,'sy',0.999,'sz',1.002),'offset',JSON_OBJECT('ox',5.6,'oy',3.2,'oz',-4.1)), 35.00, 48.00, '2026-07-15 00:00:00', '2026-11-15 00:00:00', 1005, 1, 'zhaoalgo', NOW() - INTERVAL 57 DAY, 'zhaoalgo', NOW() - INTERVAL 57 DAY, NOW() - INTERVAL 57 DAY),
  (4103, 505, 'CAL-v0.9.20260510', 'DEPRECATED',  NULL,           NULL, NULL, NULL, NULL, '2026-08-01 00:00:00', NULL, 1, 'zhaoalgo', NOW() - INTERVAL 70 DAY, 'zhaoalgo', NOW() - INTERVAL 70 DAY, NOW() - INTERVAL 70 DAY),
  (4104, 509, 'CAL-v1.0.20260620', 'ACTIVE',      'multi_heading', JSON_OBJECT('scale',JSON_OBJECT('sx',000,'sy',000,'sz',000),'offset',JSON_OBJECT('ox',2.1,'oy',5.4,'oz',-0.9)), 31.00, 42.00, '2026-06-20 00:00:00', '2026-10-20 00:00:00', 1005, 1, 'zhaoalgo', NOW() - INTERVAL 82 DAY, 'zhaoalgo', NOW() - INTERVAL 82 DAY, NOW() - INTERVAL 82 DAY),
  (4105, 503, 'CAL-v0.9.20260301', 'SUPERSEDED',  'multi_heading', JSON_OBJECT('scale',JSON_OBJECT('sx',002,'sy',001,'sz',000),'offset',JSON_OBJECT('ox',30.1,'oy',12.4,'oz',8.8)), 52.00, 78.00, '2026-03-01 00:00:00', '2026-06-01 00:00:00', 1005, 1, 'zhaoalgo', NOW() - INTERVAL 100 DAY, 'zhaoalgo', NOW() - INTERVAL 100 DAY, NOW() - INTERVAL 100 DAY);

-- ---------- 网关连接会话（网关页，对应 GW_CONNECTIONS） ----------
DELETE FROM gw_connection;
INSERT INTO gw_connection (id, device_id, proto, session_id, rate_bps, cache_bytes, server_host, status, connected_at, last_heartbeat, created_at) VALUES
  (4201, 501, 'MQTT/TLS', 'S-8821', 2516582, 0,    '10.0.1.10:1883', 'BUSY',    NOW() - INTERVAL 3 HOUR, NOW() - INTERVAL 1 SECOND, NOW() - INTERVAL 3 HOUR),
  (4202, 503, 'MQTT/TLS', 'S-8823', 1887436, 134217728, '10.0.1.10:1883', 'BUSY',    NOW() - INTERVAL 3 HOUR, NOW() - INTERVAL 1 SECOND, NOW() - INTERVAL 3 HOUR),
  (4203, 505, 'MQTT/TLS', 'S-8825', 524288,  0,    '10.0.1.10:1883', 'ONLINE',  NOW() - INTERVAL 3 HOUR, NOW() - INTERVAL 3 SECOND, NOW() - INTERVAL 3 HOUR),
  (4204, 507, NULL,       NULL,     NULL,     268435456, NULL,          'OFFLINE', NOW() - INTERVAL 1 DAY,  NULL,                     NOW() - INTERVAL 1 DAY),
  (4205, 509, 'MQTT/TLS', 'S-8829', 3250585,  0,    '10.0.1.10:1883', 'ONLINE',  NOW() - INTERVAL 3 HOUR, NOW() - INTERVAL 1 SECOND, NOW() - INTERVAL 3 HOUR),
  (4206, 510, 'MQTT/TLS', 'S-8830', 104857,   0,    '10.0.1.10:1883', 'UPDATING', NOW() - INTERVAL 3 HOUR, NOW() - INTERVAL 2 SECOND, NOW() - INTERVAL 3 HOUR),
  (4207, 511, 'MQTT/TLS', 'S-8831', 0,         67108864, '10.0.1.10:1883', 'FAULT',   NOW() - INTERVAL 3 HOUR, NOW() - INTERVAL 5 MINUTE, NOW() - INTERVAL 3 HOUR);

-- ---------- 传输任务批次（对应 GW_TRANSFERS） ----------
DELETE FROM transfer_job;
INSERT INTO transfer_job (id, job_code, device_id, mission_id, transfer_type, total_chunks, done_chunks, total_bytes, done_bytes, progress, status, error_msg, started_at, finished_at, created_at) VALUES
  (4301, 'T-001', 503, 1004, 'resume',  200, 134, 524288000, 351452160, 67, 'transferring', NULL, NOW() - INTERVAL 2 HOUR,  NULL, NOW() - INTERVAL 2 HOUR),
  (4302, 'T-002', 507, 1001, 'offline', 180, 0,   473201664, 0,         0,  'waiting',      '离线设备缓存未建立', NULL, NULL, NOW() - INTERVAL 1 DAY);

-- ---------- 生产任务补种（对应 PROD_QUEUE 其余行，FK 对齐 mission/prod_node） ----------
INSERT INTO prod_job (id, source_batch, mission_id, mag_map_id, priority, node_id, stage, progress, status, retry_count, error_msg, created_at, updated_at) VALUES
  (3103, 'MAP-2026-0312-B', 1001, 2001, 5, 302, 'product', 100, 'SUCCEEDED', 0, NULL, NOW() - INTERVAL 2 DAY, NOW() - INTERVAL 1 DAY),
  (3104, 'RET-2026-0080',   1003, NULL, 3, NULL, NULL,      0,   'QUEUED',    0, NULL, NOW() - INTERVAL 2 HOUR, NOW() - INTERVAL 2 HOUR),
  (3105, 'MAP-2026-0313-C', 1006, NULL, 5, NULL, NULL,      0,   'SCHEDULED', 0, NULL, NOW() - INTERVAL 1 HOUR, NOW() - INTERVAL 1 HOUR),
  (3106, 'MAP-2026-0314',   1002, NULL, 3, 302, 'solve',    30,  'RETRYING',  1, '节点 302 负载过高暂挂', NOW() - INTERVAL 5 HOUR, NOW() - INTERVAL 30 MINUTE),
  (3107, 'ABN-2026-0270',   1001, NULL, 7, NULL, NULL,      20,  'ABORTED',   0, '管理员终止',             NOW() - INTERVAL 7 DAY, NOW() - INTERVAL 6 DAY),
  (3108, NULL,              1002, NULL, 7, NULL, NULL,      0,   'PENDING',   0, NULL, NOW(),               NOW());

SET FOREIGN_KEY_CHECKS = 1;