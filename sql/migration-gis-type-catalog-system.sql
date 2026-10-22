-- GIS 类型字典 迁移：地磁平台左侧栏 → 右上角「系统菜单 / 系统管理」
-- 背景：原来由 patch-gis-type-catalog-menu.sql 插入到地磁平台(@menu_dir, /pp/gis-type-catalog)，
--       经 plus-ui 侧栏配置展示在「业务」分组。现迁入系统管理(1761400000000000001)，
--       路由为 /system/gis-type-catalog，component 仍为 prototype/gis-type-catalog。
-- 幂等：可重复执行。
SET NAMES utf8mb4;

INSERT INTO sys_menu (menu_id, menu_name, parent_id, order_num, path, component, is_frame, is_cache, menu_type, visible, status, perms, icon, create_by, create_time, update_by, update_time, remark)
SELECT 1772000000000011022, 'GIS 类型字典', 1761400000000000001, 12, 'gis-type-catalog', 'prototype/gis-type-catalog', 'N', 'Y', 'C', '0', '0', '', 'list', 1, NOW(), NULL, NULL, 'GIS 类型字典（迁移自地磁平台）'
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE menu_id = 1772000000000011022);

UPDATE sys_menu
SET parent_id = 1761400000000000001,
    order_num = 12,
    menu_name = 'GIS 类型字典',
    component = 'prototype/gis-type-catalog'
WHERE menu_id = 1772000000000011022 AND parent_id <> 1761400000000000001;

INSERT INTO sys_role_menu (role_id, menu_id)
SELECT 1761300000000000001, 1772000000000011022 FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_role_menu WHERE role_id = 1761300000000000001 AND menu_id = 1772000000000011022);

INSERT INTO sys_role_menu (role_id, menu_id)
SELECT 1761300000000000003, 1772000000000011022 FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_role_menu WHERE role_id = 1761300000000000003 AND menu_id = 1772000000000011022);