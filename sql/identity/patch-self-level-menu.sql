-- patch-self-level-menu.sql — 修复「本人级用户」切换后 403（2026-11-04）
-- 现象：前端快速切换「本人级用户」（test1 / 角色 test2）后跳到 /403，提示「当前账号没有访问该页面的权限」。
-- 根因：role_key=test2 只授权了 13 个 demo 菜单（1761400000000000005 测试菜单子树），
--       没有任何 /pp 业务菜单。前端 collectBusinessPaths() 只收 /pp 分组下路径，
--       因此 menuPaths=[] 且 menusLoaded=true → canSeeBusiness() 全 false
--       → firstAllowedPath() 返回 null → 路由守卫 next('/403')。
--       （超级管理员走 isSuperAdmin 放行，故 admin 无此问题；部门级 test1 角色有 123 菜单，也正常。）
-- 修复：按 docs/ACCOUNT_DESIGN.md「本人级用户 = 业务面（收窄）」授权三棵业务子树：
--       地磁平台(pp) / 我的任务 / AI会话。
--       数据面仍由 data_scope=5（仅本人）+ 租户行级隔离约束，不靠菜单收敛。
-- 幂等：可重复执行（NOT EXISTS 去重）。
-- 验证：文末 SELECT 输出菜单数，并复验 /system/menu/getRouters 含 pp 树。

USE `ry-vue`;

SET @self_role = (SELECT role_id FROM sys_role WHERE role_key = 'test2' LIMIT 1);

-- ---------- 授权：地磁平台(pp) + 我的任务 + AI会话（递归含按钮） ----------
INSERT INTO sys_role_menu (role_id, menu_id)
WITH RECURSIVE roots(id) AS (
    SELECT 1772000000000000001 UNION ALL  -- 地磁平台（/pp 业务根）
    SELECT 1761400000000011618 UNION ALL  -- 我的任务
    SELECT 1761400000000000008            -- AI会话
),
tree(menu_id) AS (
    SELECT m.menu_id FROM sys_menu m JOIN roots r ON m.menu_id = r.id
    UNION ALL
    SELECT c.menu_id FROM sys_menu c JOIN tree t ON c.parent_id = t.menu_id
)
SELECT DISTINCT @self_role, t.menu_id
FROM tree t
WHERE NOT EXISTS (
    SELECT 1 FROM sys_role_menu rm
    WHERE rm.role_id = @self_role AND rm.menu_id = t.menu_id
);

-- ---------- 验证输出 ----------
SELECT r.role_key, r.role_name, r.data_scope, COUNT(rm.menu_id) AS menu_count
FROM sys_role r
LEFT JOIN sys_role_menu rm ON rm.role_id = r.role_id
WHERE r.role_key = 'test2'
GROUP BY r.role_id;

-- 业务根是否已授权（应为 1 行）
SELECT rm.role_id, rm.menu_id, m.menu_name, m.path
FROM sys_role_menu rm
JOIN sys_menu m ON m.menu_id = rm.menu_id
WHERE rm.role_id = @self_role
  AND m.path = 'pp';
