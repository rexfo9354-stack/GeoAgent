-- =====================================================================
-- 补种：设备证书 / 设备分组（对齐 pages-v2.js DEV_CERTS / DEV_GROUPS）
-- =====================================================================
SET FOREIGN_KEY_CHECKS = 0;

-- ---------- 设备证书（CMC 平台终端证书） ----------
DELETE FROM device_cert;
INSERT INTO device_cert (id, device_id, cert_sn, cert_pem, not_before, not_after, status, created_at) VALUES
  (5101, 501, 'CERT-001', '-----BEGIN CERTIFICATE-----\nMIIBZzCCARACFA==\n-----END CERTIFICATE-----', '2026-03-01 00:00:00', '2027-03-01 00:00:00', 'valid',    NOW() - INTERVAL 194 DAY),
  (5102, 503, 'CERT-003', NULL,                                                 '2026-01-15 00:00:00', '2027-01-15 00:00:00', 'valid',    NOW() - INTERVAL 240 DAY),
  (5103, 505, 'CERT-005', NULL,                                                 '2026-06-01 00:00:00', '2027-06-01 00:00:00', 'valid',    NOW() - INTERVAL 102 DAY),
  (5104, 507, 'CERT-007', NULL,                                                 '2025-12-01 00:00:00', '2026-12-01 00:00:00', 'valid',    NOW() - INTERVAL 284 DAY),
  (5105, 509, 'CERT-009', NULL,                                                 '2026-03-01 00:00:00', '2027-03-01 00:00:00', 'valid',    NOW() - INTERVAL 194 DAY);

-- ---------- 设备分组 + 成员 ----------
DELETE FROM device_group_member;
DELETE FROM device_group;
INSERT INTO device_group (id, name, description, created_by, created_at) VALUES
  (901, '华东试验场-A组', '建图主力', 'zhanggui', NOW() - INTERVAL 60 DAY),
  (902, 'GNSS测试组',    '拒止导航测试', 'zhanggui', NOW() - INTERVAL 45 DAY),
  (903, '待升级组',      '固件 v1.8.0 以下', 'admin', NOW() - INTERVAL 30 DAY);

INSERT INTO device_group_member (group_id, device_id) VALUES
  (901, 501), (901, 505),
  (902, 503),
  (903, 507), (903, 509);

SET FOREIGN_KEY_CHECKS = 1;