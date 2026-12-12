USE `mag_device`;
SET NAMES utf8mb4;
DELETE FROM device_group_member WHERE group_id = 710;
DELETE FROM device_group WHERE id = 710;
DELETE FROM device_cert WHERE id IN (610, 611);
DELETE FROM gw_connection WHERE device_id IN (510, 511);
DELETE FROM device WHERE id IN (510, 511);
INSERT INTO device
  (id, sn, model, hardware_version, fw_version, map_version, online_status,
   battery, signal_quality, last_seen, capabilities, status)
VALUES
  (510, 'UAV-DS-01', 'MagUAV-X10', 'HW-1.3', 'FW-2.4.0', 'MAG-DS-v0.1', 'ONLINE',
   88.0, 95, NOW() - INTERVAL 8 SECOND,
   CAST('{"sensors":["mag","imu","gnss"],"max_alt":150,"home":[117.182,31.8515]}' AS JSON),
   'active'),
  (511, 'UAV-DS-02', 'MagUAV-Lite', 'HW-1.1', 'FW-2.2.0', 'MAG-DS-v0.1', 'BUSY',
   61.0, 90, NOW() - INTERVAL 4 SECOND,
   CAST('{"sensors":["mag","imu","gnss"],"max_alt":120,"home":[117.182,31.8515]}' AS JSON),
   'active');
INSERT INTO device_cert (id, device_id, cert_sn, not_before, not_after, status) VALUES
  (610, 510, 'CERT-DS-01', NOW() - INTERVAL 30 DAY, NOW() + INTERVAL 335 DAY, 'valid'),
  (611, 511, 'CERT-DS-02', NOW() - INTERVAL 20 DAY, NOW() + INTERVAL 345 DAY, 'valid');
INSERT INTO device_group (id, name, description, created_by, created_at) VALUES
  (710, '大蜀山采集组', '合肥大蜀山地磁采集无人机编组', 'seed_ds', NOW());
INSERT INTO device_group_member (group_id, device_id) VALUES
  (710, 510), (710, 511);
SELECT id, sn, online_status FROM device WHERE id IN (510, 511);
