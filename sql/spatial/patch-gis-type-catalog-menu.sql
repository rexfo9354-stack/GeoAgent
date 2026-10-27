-- 已废弃：GIS 类型字典已迁移至系统管理（右上角系统菜单），见 migration-gis-type-catalog-system.sql
-- 本文件保留仅为兼容旧环境；新环境请直接执行 migration-gis-type-catalog-system.sql
SET NAMES utf8mb4;

SET @menu_dir = 1761400000000000001;

INSERT INTO sys_menu (menu_id, menu_name, parent_id, order_num, path, component, is_frame, is_cache, menu_type, visible, status, perms, icon, create_by, create_time, update_by, update_time, remark)
SELECT 1772000000000011022, 'GIS 类型字典', @menu_dir, 12, 'gis-type-catalog', 'prototype/gis-type-catalog', 'N', 'Y', 'C', '0', '0', '', 'list', 1, NOW(), NULL, NULL, 'GIS 类型字典（迁移自地磁平台）'
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE menu_id = 1772000000000011022);

INSERT INTO sys_role_menu (role_id, menu_id)
SELECT 1761300000000000001, 1772000000000011022 FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_role_menu WHERE role_id = 1761300000000000001 AND menu_id = 1772000000000011022);

INSERT INTO sys_role_menu (role_id, menu_id)
SELECT 1761300000000000003, 1772000000000011022 FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_role_menu WHERE role_id = 1761300000000000003 AND menu_id = 1772000000000011022);
