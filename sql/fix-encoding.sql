-- 修复 sys_menu 中文乱码（导入时请使用 utf8mb4 客户端）
-- 推荐一键修复（菜单 + 业务数据 + 表注释）：
--   powershell -ExecutionPolicy Bypass -File sql/fix-encoding-docker.ps1

SET NAMES utf8mb4;

UPDATE sys_menu SET menu_name = '地磁平台', path = 'pp', is_frame = 0, icon = 'model' WHERE menu_id = 1772000000000000001;

UPDATE sys_menu SET menu_name = '概览', icon = 'dashboard' WHERE menu_id = 1772000000000010101;
UPDATE sys_menu SET menu_name = '业务', icon = 'category'  WHERE menu_id = 1772000000000010102;
UPDATE sys_menu SET menu_name = '生产', icon = 'build'     WHERE menu_id = 1772000000000010103;
UPDATE sys_menu SET menu_name = '监控', icon = 'monitor'   WHERE menu_id = 1772000000000010104;
UPDATE sys_menu SET menu_name = '系统', icon = 'system'    WHERE menu_id = 1772000000000010105;

UPDATE sys_menu SET menu_name = '工作台'     WHERE menu_id = 1772000000000011001;
UPDATE sys_menu SET menu_name = 'GIS 资源管理' WHERE menu_id = 1772000000000011002;
UPDATE sys_menu SET menu_name = '飞行任务'   WHERE menu_id = 1772000000000011003;
UPDATE sys_menu SET menu_name = '航线规划'   WHERE menu_id = 1772000000000011004;
UPDATE sys_menu SET menu_name = '终端管控'   WHERE menu_id = 1772000000000011005;
UPDATE sys_menu SET menu_name = '数据中心'   WHERE menu_id = 1772000000000011006;
UPDATE sys_menu SET menu_name = '数据曲线'   WHERE menu_id = 1772000000000011007;
UPDATE sys_menu SET menu_name = '磁图生产'   WHERE menu_id = 1772000000000011008;
UPDATE sys_menu SET menu_name = '磁图产品库' WHERE menu_id = 1772000000000011009;
UPDATE sys_menu SET menu_name = '分析算法'   WHERE menu_id = 1772000000000011010;
UPDATE sys_menu SET menu_name = '算法调度'   WHERE menu_id = 1772000000000011011;
UPDATE sys_menu SET menu_name = '数据源'     WHERE menu_id = 1772000000000011012;
UPDATE sys_menu SET menu_name = '实时监控'   WHERE menu_id = 1772000000000011013;
UPDATE sys_menu SET menu_name = '数据回放'   WHERE menu_id = 1772000000000011014;
UPDATE sys_menu SET menu_name = '通信网关'   WHERE menu_id = 1772000000000011015;
UPDATE sys_menu SET menu_name = '告警中心'   WHERE menu_id = 1772000000000011016;
UPDATE sys_menu SET menu_name = '审计中心'   WHERE menu_id = 1772000000000011017;
UPDATE sys_menu SET menu_name = '接口管理'   WHERE menu_id = 1772000000000011018;
UPDATE sys_menu SET menu_name = '系统管理'   WHERE menu_id = 1772000000000011019;
UPDATE sys_menu SET menu_name = '运维中心'   WHERE menu_id = 1772000000000011020;
UPDATE sys_menu SET menu_name = '需求对照'   WHERE menu_id = 1772000000000011021;
