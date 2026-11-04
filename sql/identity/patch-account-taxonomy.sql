-- patch-account-taxonomy.sql — 六类账户设计落地（2026-11-04）
-- 目标：按 docs/ACCOUNT_DESIGN.md 的六类账户矩阵，补齐租户管理员独立角色
--   类型1 超级管理员 superadmin      —— 已存在（role_key=superadmin, data_scope=1）
--   类型2 部门级用户                  —— 已存在（role_key=test1,     data_scope=4）
--   类型3 本人级用户                  —— 已存在（role_key=test2,     data_scope=5）
--   类型4 API 客户端账户              —— 已存在（mag_api_client, scopes=mag:read,mag:write）
--   类型5 设备账户                    —— 已存在（device_cert + MQTT 凭证）
--   类型6 内部服务账户                —— 已存在（DB 域账号 mag_*_w/mag_migrator + 服务密钥）
-- 本补丁新增：类型2.5 租户管理员 tenant_admin —— R4/R6 的租户维度一等角色，
--   菜单=业务面（地磁平台/我的任务/AI会话）+ 租户内身份管理（用户/部门/岗位/公告/文件），
--   不含平台治理面（角色/菜单/字典/参数/客户端/监控/工具/工作流管理/租户管理）。
-- 幂等：可重复执行。
-- 验证：文末 SELECT + docs/ACCOUNT_DESIGN.md 矩阵核对

USE `ry-vue`;

-- ---------- 1. 租户管理员角色 ----------
INSERT INTO sys_role (role_id, role_name, role_key, role_sort, data_scope, menu_check_strictly, dept_check_strictly, status, del_flag, create_time, remark)
SELECT 1761300000000000010, '租户管理员', 'tenant_admin', 5, '4', 1, 1, '0', '0', NOW(),
       '六类账户设计：租户内业务+身份管理；不含平台治理面（R6 行级隔离约束其数据面）'
WHERE NOT EXISTS (SELECT 1 FROM sys_role WHERE role_key = 'tenant_admin');

SET @tenant_admin_role = (SELECT role_id FROM sys_role WHERE role_key = 'tenant_admin' LIMIT 1);

-- ---------- 2. 菜单授权（业务子树 + 租户内身份管理子树，递归含按钮） ----------
-- 子树根：地磁平台 / 我的任务 / AI会话 / 用户管理 / 部门管理 / 岗位管理 / 通知公告 / 文件管理
-- 注意：不再以「系统管理」目录为根递归——那会把角色/菜单/字典/参数/客户端/监控整棵子树带进来，
--       违反「租户管理员不含平台治理面」的边界（见 docs/ACCOUNT_DESIGN.md）。
INSERT INTO sys_role_menu (role_id, menu_id)
WITH RECURSIVE roots(id) AS (
    SELECT 1772000000000000001 UNION ALL  -- 地磁平台
    SELECT 1761400000000011618 UNION ALL  -- 我的任务
    SELECT 1761400000000000008 UNION ALL  -- AI会话
    SELECT 1761400000000000100 UNION ALL  -- 用户管理
    SELECT 1761400000000000103 UNION ALL  -- 部门管理
    SELECT 1761400000000000104 UNION ALL  -- 岗位管理
    SELECT 1761400000000000107 UNION ALL  -- 通知公告
    SELECT 1761400000000000118            -- 文件管理
),
tree(menu_id) AS (
    SELECT m.menu_id FROM sys_menu m JOIN roots r ON m.menu_id = r.id
    UNION ALL
    SELECT c.menu_id FROM sys_menu c JOIN tree t ON c.parent_id = t.menu_id
)
SELECT DISTINCT @tenant_admin_role, t.menu_id
FROM tree t
WHERE NOT EXISTS (
    SELECT 1 FROM sys_role_menu rm
    WHERE rm.role_id = @tenant_admin_role AND rm.menu_id = t.menu_id
);

-- 2.5 目录本身单授（不递归）：保证「系统管理」分组在菜单树里可达
INSERT INTO sys_role_menu (role_id, menu_id)
SELECT @tenant_admin_role, 1761400000000000001
WHERE NOT EXISTS (
    SELECT 1 FROM sys_role_menu
    WHERE role_id = @tenant_admin_role AND menu_id = 1761400000000000001
);

-- ---------- 3. tenantb 改绑租户管理员（替换此前的部门级 test1 绑定） ----------
SET @tenantb_user = (SELECT user_id FROM sys_user WHERE user_name = 'tenantb' LIMIT 1);
SET @test1_role = (SELECT role_id FROM sys_role WHERE role_key = 'test1' LIMIT 1);

DELETE FROM sys_user_role
WHERE user_id = @tenantb_user AND role_id = @test1_role;

INSERT INTO sys_user_role (user_id, role_id)
SELECT @tenantb_user, @tenant_admin_role
WHERE NOT EXISTS (
    SELECT 1 FROM sys_user_role WHERE user_id = @tenantb_user AND role_id = @tenant_admin_role
);

-- ---------- 3.5 tenantb 昵称乱码自愈（基线快照携带的双重编码，幂等：正常 UTF-8 不会命中） ----------
UPDATE sys_user
SET nick_name = CONVERT(CAST(CONVERT(nick_name USING latin1) AS BINARY) USING utf8mb4)
WHERE user_name = 'tenantb'
  AND HEX(nick_name) LIKE 'C3A8C2AF%';

-- ---------- 4. 验证输出 ----------
SELECT role_id, role_name, role_key, data_scope, status FROM sys_role WHERE role_key = 'tenant_admin';
SELECT COUNT(*) AS tenant_admin_menu_count
FROM sys_role_menu WHERE role_id = @tenant_admin_role;
SELECT u.user_name, r.role_key, r.role_name
FROM sys_user_role ur
JOIN sys_user u ON u.user_id = ur.user_id
JOIN sys_role r ON r.role_id = ur.role_id
WHERE u.user_name = 'tenantb';
