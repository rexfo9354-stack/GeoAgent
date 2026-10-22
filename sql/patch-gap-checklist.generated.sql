-- ============ 生成文件（gap_sync.py，勿手改） ============
-- 需求对照清单 gap_checklist 的库内状态导出（幂等：REPLACE 语义）。
-- 同步链路：需求对照页（POST /mag/gaps/checklist/{id}/status）
--           → DB → 本脚本导出 → 与 seed_v6_pages.sql 初始值叠加。
USE `ry-vue`;


REPLACE INTO gap_checklist (id, module, name, priority, demo_view, fn_name, status, sort_no) VALUES ('GIS-01', 'GIS-V2', '7??50+?????', 'P0', 'gis', NULL, 'done', '1');
REPLACE INTO gap_checklist (id, module, name, priority, demo_view, fn_name, status, sort_no) VALUES ('ALG-01', 'ALG-V2', '?????+???', 'P0', 'algo', NULL, 'done', '2');
REPLACE INTO gap_checklist (id, module, name, priority, demo_view, fn_name, status, sort_no) VALUES ('RF-01', 'RF-V1', '?? /datasource', 'P1', 'datasource', 'initDatasourceView', 'done', '3');
REPLACE INTO gap_checklist (id, module, name, priority, demo_view, fn_name, status, sort_no) VALUES ('TM-01', 'TM-V1', '?????? user_pattern', 'P0', 'gis', 'initUserPattern', 'done', '4');
REPLACE INTO gap_checklist (id, module, name, priority, demo_view, fn_name, status, sort_no) VALUES ('PY-04', 'PY-V1', '???? Worker ??', 'P1', 'python', 'initPyQueueWorker', 'done', '5');
