-- 任务空域（airspace）能力增强：
-- 1) 空域面板/3D 图层按 (project_id, obj_type, status) 组合查询
-- 2) 航线空域核查按 obj_type + status 扫描 mission_route
-- V1 已有单列 idx_so_project / idx_so_type，这里补组合索引

ALTER TABLE `spatial_object`
    ADD INDEX `idx_so_airspace` (`obj_type`, `project_id`, `status`);
