-- patch-tenant-menu.sql — 补齐租户管理权限点（2026-11-04）
-- 背景：MagTenantController 使用 @SaCheckPermission("system:tenant:{list,query,add,edit,remove}")，
--   但 sys_menu 中不存在对应菜单与按钮，导致这 5 个权限点在 RBAC 体系里无记录：
--   · 除 superadmin（*:*:*）外无人可被授予；
--   · 前端 v-has-perm="'system:tenant:add'" 对非超管恒为 false。
-- 本补丁在「系统管理」目录下补建「租户管理」菜单 + 5 个按钮权限点。
-- 语义：租户治理属平台级能力，默认只授予 superadmin（其它角色需显式再分配，不自动绑定）。
-- 幂等：可重复执行。
-- 验证：文末 SELECT

USE `ry-vue`;

-- ---------- 1. 菜单：租户管理（C 类） ----------
INSERT INTO sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param,
                      is_frame, is_cache, menu_type, visible, status, perms, icon,
                      create_by, create_time, remark)
SELECT 1761400000000000134, '租户管理', 1761400000000000001, 12, 'tenant', 'admin/system/tenant/index', '',
       'N', 'Y', 'C', '0', '0', 'system:tenant:list', 'peoples',
       1, NOW(), '平台级：租户生命周期管理'
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE menu_id = 1761400000000000134);

-- ---------- 2. 按钮权限点（F 类） ----------
INSERT INTO sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param,
                      is_frame, is_cache, menu_type, visible, status, perms, icon,
                      create_by, create_time, remark)
SELECT 1761400000000000135, '租户查询', 1761400000000000134, 1, '', '', '',
       'N', 'Y', 'F', '0', '0', 'system:tenant:query', '#',
       1, NOW(), ''
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE menu_id = 1761400000000000135);

INSERT INTO sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param,
                      is_frame, is_cache, menu_type, visible, status, perms, icon,
                      create_by, create_time, remark)
SELECT 1761400000000000136, '租户新增', 1761400000000000134, 2, '', '', '',
       'N', 'Y', 'F', '0', '0', 'system:tenant:add', '#',
       1, NOW(), ''
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE menu_id = 1761400000000000136);

INSERT INTO sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param,
                      is_frame, is_cache, menu_type, visible, status, perms, icon,
                      create_by, create_time, remark)
SELECT 1761400000000000137, '租户修改', 1761400000000000134, 3, '', '', '',
       'N', 'Y', 'F', '0', '0', 'system:tenant:edit', '#',
       1, NOW(), ''
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE menu_id = 1761400000000000137);

INSERT INTO sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param,
                      is_frame, is_cache, menu_type, visible, status, perms, icon,
                      create_by, create_time, remark)
SELECT 1761400000000000138, '租户删除', 1761400000000000134, 4, '', '', '',
       'N', 'Y', 'F', '0', '0', 'system:tenant:remove', '#',
       1, NOW(), ''
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE menu_id = 1761400000000000138);

-- ---------- 3. 仅授予 superadmin（通配角色也保留显式绑定，便于菜单树自解释） ----------
INSERT INTO sys_role_menu (role_id, menu_id)
SELECT 1761300000000000001, m.menu_id
FROM sys_menu m
WHERE m.menu_id BETWEEN 1761400000000000134 AND 1761400000000000138
  AND NOT EXISTS (
      SELECT 1 FROM sys_role_menu rm
      WHERE rm.role_id = 1761300000000000001 AND rm.menu_id = m.menu_id
  );

-- ---------- 验证 ----------
SELECT menu_id, menu_name, menu_type, perms
FROM sys_menu
WHERE menu_id BETWEEN 1761400000000000134 AND 1761400000000000138
ORDER BY menu_id;
