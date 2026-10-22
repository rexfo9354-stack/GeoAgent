-- 从地磁平台侧栏移除「系统管理」(mag-system)
-- 系统管理功能请使用顶栏「系统菜单」
SET NAMES utf8mb4;

DELETE FROM sys_role_menu WHERE menu_id = 1772000000000011019;
DELETE FROM sys_menu WHERE menu_id = 1772000000000011019;
