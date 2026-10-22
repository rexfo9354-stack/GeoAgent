-- 地磁原型 → RuoYi 菜单（扁平二级：地磁平台 → 20 页面，与 8766 NAV 顺序一致）
-- 侧栏分组标题由前端 magSidebarMenu 渲染；路由 path 为 /pp/{page}
-- 注意: GIS 类型字典(gis-type-catalog)已迁移至系统管理，见 migration-gis-type-catalog-system.sql
-- 应用：docker cp 到 ruoyi-mysql 后 source，客户端 --default-character-set=utf8mb4
SET NAMES utf8mb4;

SET @menu_dir = 1772000000000000001;

DELETE FROM sys_role_menu WHERE menu_id = 1772000000000000001 OR menu_id BETWEEN 1772000000000010101 AND 1772000000000011021;
DELETE FROM sys_menu WHERE menu_id BETWEEN 1772000000000000001 AND 1772000000000011021;

INSERT INTO sys_menu (menu_id, menu_name, parent_id, order_num, path, component, is_frame, is_cache, menu_type, visible, status, perms, icon, create_by, create_time, update_by, update_time, remark)
VALUES (@menu_dir, '地磁平台', 0, 1, 'pp', NULL, 'N', 'Y', 'M', '0', '0', '', 'model', 1, NOW(), NULL, NULL, '地磁导航综合管理平台');

INSERT INTO sys_menu (menu_id, menu_name, parent_id, order_num, path, component, is_frame, is_cache, menu_type, visible, status, perms, icon, create_by, create_time, update_by, update_time, remark) VALUES
(1772000000000011001, '工作台', @menu_dir, 1, 'dashboard', 'prototype/dashboard', 'N', 'N', 'C', '0', '0', '', 'dashboard', 1, NOW(), NULL, NULL, '概览'),
(1772000000000011002, 'GIS 资源管理', @menu_dir, 2, 'gis', 'prototype/gis', 'N', 'N', 'C', '0', '0', '', 'guide', 1, NOW(), NULL, NULL, '业务'),
(1772000000000011003, '飞行任务', @menu_dir, 3, 'tasks', 'prototype/tasks', 'N', 'N', 'C', '0', '0', '', 'my-task', 1, NOW(), NULL, NULL, '业务'),
(1772000000000011004, '航线规划', @menu_dir, 4, 'mission-plan', 'prototype/mission-plan', 'N', 'N', 'C', '0', '0', '', 'tree', 1, NOW(), NULL, NULL, '业务'),
(1772000000000011005, '终端管控', @menu_dir, 5, 'devices', 'prototype/devices', 'N', 'N', 'C', '0', '0', '', 'server', 1, NOW(), NULL, NULL, '业务'),
(1772000000000011006, '数据中心', @menu_dir, 6, 'data', 'prototype/data', 'N', 'N', 'C', '0', '0', '', 'search', 1, NOW(), NULL, NULL, '业务'),
(1772000000000011007, '数据曲线', @menu_dir, 7, 'curves', 'prototype/curves', 'N', 'N', 'C', '0', '0', '', 'chart', 1, NOW(), NULL, NULL, '业务'),
(1772000000000011008, '磁图生产', @menu_dir, 8, 'mag-production', 'prototype/production', 'N', 'N', 'C', '0', '0', '', 'build', 1, NOW(), NULL, NULL, '生产'),
(1772000000000011009, '磁图产品库', @menu_dir, 9, 'magmap', 'prototype/magmap', 'N', 'N', 'C', '0', '0', '', 'international', 1, NOW(), NULL, NULL, '生产'),
(1772000000000011010, '分析算法', @menu_dir, 10, 'algo', 'prototype/algo', 'N', 'N', 'C', '0', '0', '', 'number', 1, NOW(), NULL, NULL, '生产'),
(1772000000000011011, '算法调度', @menu_dir, 11, 'python', 'prototype/python', 'N', 'N', 'C', '0', '0', '', 'code', 1, NOW(), NULL, NULL, '生产'),
(1772000000000011012, '数据源', @menu_dir, 12, 'datasource', 'prototype/datasource', 'N', 'N', 'C', '0', '0', '', 'redis', 1, NOW(), NULL, NULL, '生产'),
(1772000000000011013, '实时监控', @menu_dir, 13, 'live-monitor', 'prototype/monitor', 'N', 'N', 'C', '0', '0', '', 'eye', 1, NOW(), NULL, NULL, '监控'),
(1772000000000011014, '数据回放', @menu_dir, 14, 'replay', 'prototype/replay', 'N', 'N', 'C', '0', '0', '', 'time', 1, NOW(), NULL, NULL, '监控'),
(1772000000000011015, '通信网关', @menu_dir, 15, 'gateway', 'prototype/gateway', 'N', 'N', 'C', '0', '0', '', 'upload', 1, NOW(), NULL, NULL, '监控'),
(1772000000000011016, '告警中心', @menu_dir, 16, 'alerts', 'prototype/alerts', 'N', 'N', 'C', '0', '0', '', 'message', 1, NOW(), NULL, NULL, '监控'),
(1772000000000011017, '审计中心', @menu_dir, 17, 'audit', 'prototype/audit', 'N', 'N', 'C', '0', '0', '', 'documentation', 1, NOW(), NULL, NULL, '系统'),
(1772000000000011018, '接口管理', @menu_dir, 18, 'api', 'prototype/api', 'N', 'N', 'C', '0', '0', '', 'link', 1, NOW(), NULL, NULL, '系统'),
(1772000000000011020, '运维中心', @menu_dir, 19, 'ops', 'prototype/ops', 'N', 'N', 'C', '0', '0', '', 'tool', 1, NOW(), NULL, NULL, '系统'),
(1772000000000011021, '需求对照', @menu_dir, 20, 'gaps', 'prototype/gaps', 'N', 'N', 'C', '0', '0', '', 'form', 1, NOW(), NULL, NULL, '系统');

INSERT INTO sys_role_menu (role_id, menu_id)
SELECT 1761300000000000001, menu_id FROM sys_menu
WHERE menu_id = @menu_dir OR menu_id BETWEEN 1772000000000011001 AND 1772000000000011021;

INSERT INTO sys_role_menu (role_id, menu_id)
SELECT 1761300000000000003, menu_id FROM sys_menu
WHERE menu_id = @menu_dir OR menu_id BETWEEN 1772000000000011001 AND 1772000000000011017;