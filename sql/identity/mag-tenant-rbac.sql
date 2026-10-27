-- 租户管理菜单与权限（可选执行；超级管理员已具备 *:*:*，非超管角色需分配）
USE `ry-vue`;

SET @parent_id = (SELECT menu_id FROM sys_menu WHERE menu_name = '系统管理' AND parent_id = 0 LIMIT 1);

INSERT INTO sys_menu (menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_by, create_time, update_by, update_time, remark)
SELECT '租户管理', @parent_id, 2, 'tenant', 'system/tenant/index', NULL, 1, 0, 'C', '0', '0', 'system:tenant:list', 'tree', 1, NOW(), NULL, NULL, 'Mag 多租户'
FROM DUAL
WHERE @parent_id IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM sys_menu WHERE perms = 'system:tenant:list');

SET @tenant_menu = (SELECT menu_id FROM sys_menu WHERE perms = 'system:tenant:list' LIMIT 1);

INSERT INTO sys_menu (menu_name, parent_id, order_num, path, component, menu_type, visible, status, perms, create_by, create_time)
SELECT '租户查询', @tenant_menu, 1, '#', '', 'F', '0', '0', 'system:tenant:query', 1, NOW() FROM DUAL
WHERE @tenant_menu IS NOT NULL AND NOT EXISTS (SELECT 1 FROM sys_menu WHERE perms = 'system:tenant:query');
INSERT INTO sys_menu (menu_name, parent_id, order_num, path, component, menu_type, visible, status, perms, create_by, create_time)
SELECT '租户新增', @tenant_menu, 2, '#', '', 'F', '0', '0', 'system:tenant:add', 1, NOW() FROM DUAL
WHERE @tenant_menu IS NOT NULL AND NOT EXISTS (SELECT 1 FROM sys_menu WHERE perms = 'system:tenant:add');
INSERT INTO sys_menu (menu_name, parent_id, order_num, path, component, menu_type, visible, status, perms, create_by, create_time)
SELECT '租户修改', @tenant_menu, 3, '#', '', 'F', '0', '0', 'system:tenant:edit', 1, NOW() FROM DUAL
WHERE @tenant_menu IS NOT NULL AND NOT EXISTS (SELECT 1 FROM sys_menu WHERE perms = 'system:tenant:edit');
INSERT INTO sys_menu (menu_name, parent_id, order_num, path, component, menu_type, visible, status, perms, create_by, create_time)
SELECT '租户删除', @tenant_menu, 4, '#', '', 'F', '0', '0', 'system:tenant:remove', 1, NOW() FROM DUAL
WHERE @tenant_menu IS NOT NULL AND NOT EXISTS (SELECT 1 FROM sys_menu WHERE perms = 'system:tenant:remove');
