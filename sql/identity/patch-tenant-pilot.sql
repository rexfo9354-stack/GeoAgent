-- ============================================================
-- patch-tenant-pilot.sql — R4/R6 专项收口：多租户业务化试点
-- 目的：补第二个租户 + 绑定一名非超管租户管理员，使"多租户行级隔离"
--       从"仅 default 单行"升级为可实测的两租户形态。
-- 幂等：全部语句可重复执行；不改动既有 device/mission 数据
--       （避免影响 golden 快照形状）。
-- 配套验证：mag-v2/backend/scripts/verify_multi_tenant.py
-- 用法：docker exec -i ruoyi-mysql mysql -uroot -p<MAG_DB_PASSWORD，见 script/docker/.env> < sql/patch-tenant-pilot.sql
-- ============================================================
USE `ry-vue`;

-- 1) 第二租户（试点租户B）
INSERT INTO mag_tenant (tenant_code, tenant_name, status, contact, remark, created_at, updated_at)
SELECT 'pilot-b', '试点租户B', 'active', 'tenantb@example.local', '多租户业务化试点（R4/R6 专项收口，2026-10-22）', NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM mag_tenant WHERE tenant_code = 'pilot-b');

SET @t2id = (SELECT id FROM mag_tenant WHERE tenant_code = 'pilot-b' LIMIT 1);

-- 2) 租户B管理员（非超管，绑定租户B；口令 666666，与 test/test1 同款哈希）
INSERT INTO sys_user (user_id, dept_id, tenant_id, user_name, nick_name, user_type, email, phone_number, gender, password, status, del_flag, create_time, update_time, remark)
SELECT 1761100000000000005, 1761000000000000101, @t2id, 'tenantb', '试点租户B管理员', 'sys_user', 'tenantb@example.local', '15800000002', '0',
       '$2a$10$b8yUzN0C71sbz.PhNOCgJe.Tu1yWC3RNrTyjSQ8p1W0.aaUXUJ.Ne', '0', '0', NOW(), NOW(), 'R4/R6 租户试点账号'
WHERE NOT EXISTS (SELECT 1 FROM sys_user WHERE user_name = 'tenantb');

-- 3) 角色绑定：本部门及以下（data_scope=4，含 system 系权限），使其可通过租户拦截器隔离可见面
INSERT INTO sys_user_role (user_id, role_id)
SELECT 1761100000000000005, 1761300000000000003
WHERE EXISTS (SELECT 1 FROM sys_user WHERE user_id = 1761100000000000005)
  AND NOT EXISTS (SELECT 1 FROM sys_user_role WHERE user_id = 1761100000000000005 AND role_id = 1761300000000000003);

-- 4) 校验输出
SELECT id, tenant_code, tenant_name, status FROM mag_tenant;
SELECT user_id, user_name, tenant_id, dept_id FROM sys_user WHERE user_name = 'tenantb';
