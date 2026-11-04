-- patch-role-scope-tighten.sql — 收回两类角色的越界授权（2026-11-04）
-- 背景：patch-account-taxonomy.sql 早期版本以「系统管理」目录为根递归授权，
--       把角色/菜单/字典/参数/客户端/监控/工作流管理整棵子树连带按钮一并授给了 tenant_admin；
--       test1（部门级用户）沿用的是若依默认「普通角色」，同样携带全部系统管理写权限点。
--       前端接入按钮级权限（v-has-perm）后，这些越界授权会直接表现为「按钮可见且可点」，
--       与 docs/ACCOUNT_DESIGN.md 的边界冲突，故按文档收回。
--
-- 目标边界（见 docs/ACCOUNT_DESIGN.md §账户矩阵）：
--   tenant_admin：业务面 + 租户内身份管理（用户/部门/岗位/通知公告/文件）；不含平台治理面
--   test1（部门级）：业务面（地磁平台/我的任务/AI会话）
--   两者均保留 workflow:task:*（我的待办属业务面）
--
-- 幂等：DELETE 天然幂等，可重复执行。
-- 验证：文末 SELECT

USE `ry-vue`;

SET @ta = (SELECT role_id FROM sys_role WHERE role_key = 'tenant_admin' LIMIT 1);
SET @t1 = (SELECT role_id FROM sys_role WHERE role_key = 'test1' LIMIT 1);

-- ---------- 1. tenant_admin：回收平台治理面 ----------
DELETE rm
FROM sys_role_menu rm
JOIN sys_menu m ON m.menu_id = rm.menu_id
WHERE rm.role_id = @ta
  AND (
      m.perms REGEXP '^system:(role|menu|dict|config|client|tenant):'
      OR m.perms REGEXP '^monitor:'
      OR m.perms REGEXP '^workflow:(category|definition|spel|instance):'
  );

-- 治理面 C 类菜单（perms 为空但挂在系统管理目录下、且不在保留清单内）
DELETE rm
FROM sys_role_menu rm
JOIN sys_menu m ON m.menu_id = rm.menu_id
WHERE rm.role_id = @ta
  AND m.parent_id = 1761400000000000001
  AND m.menu_id NOT IN (1761400000000000100, 1761400000000000103, 1761400000000000104,
                        1761400000000000107, 1761400000000000118);

-- ---------- 2. test1（部门级）：回收全部系统管理 / 监控 / 工作流管理面 ----------
DELETE rm
FROM sys_role_menu rm
JOIN sys_menu m ON m.menu_id = rm.menu_id
WHERE rm.role_id = @t1
  AND (
      m.perms REGEXP '^system:'
      OR m.perms REGEXP '^monitor:'
      OR m.perms REGEXP '^workflow:(category|definition|spel|instance):'
  );

DELETE rm
FROM sys_role_menu rm
WHERE rm.role_id = @t1
  AND rm.menu_id IN (
      SELECT menu_id FROM sys_menu
      WHERE menu_id = 1761400000000000001
         OR parent_id = 1761400000000000001
  );

-- ---------- 3. 验证 ----------
SELECT r.role_key,
       COUNT(DISTINCT rm.menu_id) AS menus,
       COUNT(DISTINCT CASE WHEN m.menu_type = 'F' THEN m.menu_id END) AS btn_pts,
       COUNT(DISTINCT CASE WHEN m.perms REGEXP ':(add|edit|remove|resetPwd)$' THEN m.perms END) AS write_pts
FROM sys_role r
LEFT JOIN sys_role_menu rm ON rm.role_id = r.role_id
LEFT JOIN sys_menu m ON m.menu_id = rm.menu_id
WHERE r.role_key IN ('superadmin', 'tenant_admin', 'test1', 'test2')
GROUP BY r.role_key;

SELECT r.role_key, GROUP_CONCAT(DISTINCT m.perms ORDER BY m.perms) AS platform_perms
FROM sys_role r
JOIN sys_role_menu rm ON rm.role_id = r.role_id
JOIN sys_menu m ON m.menu_id = rm.menu_id
WHERE r.role_key IN ('tenant_admin', 'test1')
  AND m.perms REGEXP '^system:'
GROUP BY r.role_key;
