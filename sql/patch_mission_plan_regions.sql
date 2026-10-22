-- 规划页区域 JSON（mission_plan.regions_json）
ALTER TABLE mission_plan
  ADD COLUMN regions_json JSON NULL COMMENT '规划页面临时空间对象' AFTER route_json;
