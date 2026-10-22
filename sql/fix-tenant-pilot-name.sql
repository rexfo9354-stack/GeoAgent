-- 修复 pilot-b 租户名的双重编码脏数据（原始管道插入遗留，HEX 前缀 C3A8 证实 latin1 二次编码）
USE `ry-vue`;
-- 租户1（default）的历史损坏：6 个 0x3F 问号（原值见 m1-platform.sql：默认租户）
UPDATE mag_tenant
SET tenant_name = '默认租户'
WHERE tenant_code = 'default';
UPDATE mag_tenant
SET tenant_name = '试点租户B',
    remark = 'R4/R6 租户试点（R4/R6 专项收口，2026-10-22）'
WHERE tenant_code = 'pilot-b'
  AND tenant_name <> '试点租户B';
SELECT id, HEX(tenant_name) AS hex_name, tenant_name FROM mag_tenant;
