-- 删除「GIS 类型字典」管理页（撤销迁移 menu 1772000000000011022）
-- 背景：此菜单原属地磁平台左侧栏「业务」分组；经 migration-gis-type-catalog-system.sql
--       迁移到系统管理(1761400000000000001)后确认页面展示不受控，按需整体移除。
-- 幂等：可重复执行（DELETE 按 menu_id 精确匹配）。
SET NAMES utf8mb4;

DELETE FROM sys_role_menu WHERE menu_id = 1772000000000011022;
DELETE FROM sys_datasource WHERE menu_id = 1772000000000011022;

DELETE FROM sys_menu WHERE menu_id = 1772000000000011022;
