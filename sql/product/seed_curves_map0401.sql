-- MAP-2026-0401 (mission 1006) + UAV-001 (device 501) 曲线原始数据
-- 供 GET /mag/curves/series?missionCode=MAP-2026-0401&deviceSn=UAV-001&from=2026-09-08T08:00
SET NAMES utf8mb4;

DELETE FROM mag_raw WHERE task_id = 1006 AND device_id = 501;
DELETE FROM imu_gnss WHERE task_id = 1006 AND device_id = 501;

INSERT INTO mag_raw (device_id, task_id, ts, mag_x, mag_y, mag_z, quality, lat, lon)
SELECT 501, 1006,
       DATE_ADD('2026-09-08 08:00:00', INTERVAL n SECOND),
       0.482 + SIN(n * 0.085) * 0.218 + n * 0.00008,
       0.391 + COS(n * 0.072) * 0.195 + SIN(n * 0.031) * 0.04,
       0.528 + SIN(n * 0.058) * 0.162 + COS(n * 0.019) * 0.03,
       IF(n % 9 = 0, 1, IF(n % 37 = 0, 0, 2)),
       31.2200 + n * 0.000012,
       121.4600 + n * 0.000015
FROM (
  SELECT @r := @r + 1 AS n
  FROM (SELECT 0 UNION SELECT 1 UNION SELECT 2 UNION SELECT 3 UNION SELECT 4 UNION SELECT 5 UNION SELECT 6 UNION SELECT 7 UNION SELECT 8 UNION SELECT 9) t1,
       (SELECT 0 UNION SELECT 1 UNION SELECT 2 UNION SELECT 3 UNION SELECT 4 UNION SELECT 5 UNION SELECT 6 UNION SELECT 7 UNION SELECT 8 UNION SELECT 9) t2,
       (SELECT 0 UNION SELECT 1 UNION SELECT 2 UNION SELECT 3 UNION SELECT 4 UNION SELECT 5 UNION SELECT 6) t3,
       (SELECT @r := -1) init
) seq
WHERE n < 600;

INSERT INTO imu_gnss (device_id, task_id, ts, accel_x, accel_y, accel_z, gyro_x, gyro_y, gyro_z, gnss_lat, gnss_lon, gnss_fix, heading)
SELECT 501, 1006,
       DATE_ADD('2026-09-08 08:00:00', INTERVAL n SECOND),
       0.018 + SIN(n * 0.14) * 0.072 + COS(n * 0.03) * 0.01,
       0.012 + COS(n * 0.11) * 0.058 + SIN(n * 0.05) * 0.008,
       9.806 + SIN(n * 0.047) * 0.018,
       SIN(n * 0.19) * 0.038 + 0.002,
       COS(n * 0.16) * 0.028,
       SIN(n * 0.09) * 0.022,
       31.2200 + n * 0.000012,
       121.4600 + n * 0.000015,
       IF(n < 3, 1, IF(n BETWEEN 120 AND 125, 2, 4)),
       MOD(n * 2.5, 360)
FROM (
  SELECT @i := @i + 1 AS n
  FROM (SELECT 0 UNION SELECT 1 UNION SELECT 2 UNION SELECT 3 UNION SELECT 4 UNION SELECT 5 UNION SELECT 6 UNION SELECT 7 UNION SELECT 8 UNION SELECT 9) t1,
       (SELECT 0 UNION SELECT 1 UNION SELECT 2 UNION SELECT 3 UNION SELECT 4 UNION SELECT 5 UNION SELECT 6 UNION SELECT 7 UNION SELECT 8 UNION SELECT 9) t2,
       (SELECT 0 UNION SELECT 1 UNION SELECT 2 UNION SELECT 3 UNION SELECT 4 UNION SELECT 5 UNION SELECT 6) t3,
       (SELECT @i := -1) init
) seq
WHERE n < 600;

-- data_catalog 可选（需先执行 seed_v6_pages.sql 建表）
-- INSERT INTO data_catalog ...

SELECT 'mag_raw' AS tbl, COUNT(*) AS cnt FROM mag_raw WHERE task_id = 1006 AND device_id = 501
UNION ALL
SELECT 'imu_gnss', COUNT(*) FROM imu_gnss WHERE task_id = 1006 AND device_id = 501;
