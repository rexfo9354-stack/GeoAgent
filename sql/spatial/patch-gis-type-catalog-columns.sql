-- GIS 类型字典表扩展字段 + 全量种子（与 gis-type-catalog.js 对齐）
USE `ry-vue`;

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'gis_type_dict' AND COLUMN_NAME = 'geom');
SET @sql = IF(@col = 0, 'ALTER TABLE gis_type_dict ADD COLUMN geom VARCHAR(32) NULL COMMENT ''几何类型'' AFTER label', 'SELECT 1');
PREPARE s FROM @sql; EXECUTE s; DEALLOCATE PREPARE s;

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'gis_type_dict' AND COLUMN_NAME = 'is_demo');
SET @sql = IF(@col = 0, 'ALTER TABLE gis_type_dict ADD COLUMN is_demo TINYINT NOT NULL DEFAULT 0 COMMENT ''1=可演示'' AFTER geom', 'SELECT 1');
PREPARE s FROM @sql; EXECUTE s; DEALLOCATE PREPARE s;

SET @col = (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'gis_type_dict' AND COLUMN_NAME = 'color');
SET @sql = IF(@col = 0, 'ALTER TABLE gis_type_dict ADD COLUMN color VARCHAR(16) NULL COMMENT ''默认色'' AFTER is_demo', 'SELECT 1');
PREPARE s FROM @sql; EXECUTE s; DEALLOCATE PREPARE s;

-- 清空后重灌（幂等：仅当无数据时插入；若需强制刷新可手动 TRUNCATE）
DELETE FROM gis_type_dict;

INSERT INTO gis_type_dict (category, category_cn, obj_type, label, icon, geom, is_demo, color, is_restrict, sort_no, enabled) VALUES
('airspace_control','空域管控','flyable_zone','适飞空域','⛔','面',1,'#00e676',0,10,1),
('airspace_control','空域管控','restricted_zone','禁飞区/管制空域','⛔','面',1,'#f85149',1,20,1),
('airspace_control','空域管控','temp_restricted_zone','临时禁飞区','⛔','面',1,'#ff5252',1,30,1),
('airspace_control','空域管控','controlled_airspace','管制空域','⛔','面',0,NULL,0,40,1),
('airspace_control','空域管控','airport_clearance','机场净空保护区','⛔','面',0,NULL,0,50,1),
('airspace_control','空域管控','military_zone','军事禁区','⛔','面',0,NULL,1,60,1),
('airspace_control','空域管控','key_target_zone','重点目标防护区','⛔','面',0,NULL,0,70,1),
('airspace_control','空域管控','linear_control_buffer','铁路/高压沿线管制带','⛔','线+缓冲',0,NULL,0,80,1),
('airspace_control','空域管控','geo_fence','电子围栏','⛔','面+缓冲',1,'#ffc107',1,90,1),
('airspace_control','空域管控','altitude_limit_zone','限高区','⛔','面',1,'#8b949e',0,100,1),
('airspace_control','空域管控','temp_airspace_apply','临时空域申请范围','⛔','面',0,NULL,0,110,1),
('flight_facility','飞行保障设施','airport_point','起降点','🛬','点',1,'#3fb950',0,10,1),
('flight_facility','飞行保障设施','vertiport','垂直起降场','🛬','面',0,NULL,0,20,1),
('flight_facility','飞行保障设施','hangar_apron','机库/停机坪','🛬','面',0,NULL,0,30,1),
('flight_facility','飞行保障设施','charge_station','充电/换电设施','🛬','点',0,NULL,0,40,1),
('flight_facility','飞行保障设施','emergency_landing','应急迫降点','🛬','点',0,NULL,0,50,1),
('flight_facility','飞行保障设施','cns_facility','CNS 监视设施','🛬','点',0,NULL,0,60,1),
('flight_facility','飞行保障设施','weather_station','气象观测站','🛬','点',0,NULL,0,70,1),
('flight_facility','飞行保障设施','comm_base','5G/卫星通信基站','🛬','点',0,NULL,0,80,1),
('flight_facility','飞行保障设施','uss_edge','USS 边缘计算节点','🛬','点',0,NULL,0,90,1),
('flight_facility','飞行保障设施','maint_facility','维修保障设施','🛬','点/面',0,NULL,0,100,1),
('traffic_network','低空交通网络','fixed_airway','固定低空航路','🛤','3D线',1,'#58a6ff',0,10,1),
('traffic_network','低空交通网络','operation_route','作业航线','🛤','3D线',1,'#d29922',0,20,1),
('traffic_network','低空交通网络','airway_corridor','航线走廊/UAM','🛤','3D线',1,'#3fb950',0,30,1),
('traffic_network','低空交通网络','access_procedure','进离场程序','🛤','3D线',0,NULL,0,40,1),
('traffic_network','低空交通网络','vertical_layer_unit','垂直分层单元','🛤','3D体',0,NULL,0,50,1),
('traffic_network','低空交通网络','beidou_grid_cell','北斗网格单元','🛤','3D体',0,NULL,0,60,1),
('traffic_network','低空交通网络','emergency_route','备用/应急航线','🛤','3D线',0,NULL,0,70,1),
('traffic_network','低空交通网络','transfer_route','转场航线','🛤','3D线',0,NULL,0,80,1),
('env_risk','环境与风险','em_sensitive_zone','电磁敏感区','⚡','面+缓冲',1,'#b388ff',0,10,1),
('env_risk','环境与风险','dense_population','人口密集区','⚡','面',0,NULL,0,20,1),
('env_risk','环境与风险','sparse_population','人口稀疏区','⚡','面',0,NULL,0,30,1),
('env_risk','环境与风险','building_cluster','高层建筑群','⚡','3D体',0,NULL,0,40,1),
('env_risk','环境与风险','weather_risk_zone','气象风险区','⚡','面',0,NULL,0,50,1),
('env_risk','环境与风险','terrain_complex','地形复杂区','⚡','面',0,NULL,0,60,1),
('env_risk','环境与风险','forest_fire_zone','森林防火区','⚡','面',0,NULL,0,70,1),
('env_risk','环境与风险','water_source','水源地/自然保护区','⚡','面',0,NULL,0,80,1),
('env_risk','环境与风险','heritage_zone','文物/纪念地保护区','⚡','面',0,NULL,0,90,1),
('geo_base','基础地理底座','project_area','项目区域','🗺','面',1,'#58a6ff',0,10,1),
('geo_base','基础地理底座','mesh_3d','实景三维模型','🗺','Mesh',0,NULL,0,20,1),
('geo_base','基础地理底座','dem_dsm','DEM/DSM 栅格','🗺','栅格',0,NULL,0,30,1),
('geo_base','基础地理底座','admin_boundary','行政区划边界','🗺','面',0,NULL,0,40,1),
('geo_base','基础地理底座','beidou_grid_ref','北斗网格基准','🗺','3D体',0,NULL,0,50,1),
('geo_base','基础地理底座','ortho_imagery','正射影像/地形图','🗺','栅格',0,NULL,0,60,1),
('geo_base','基础地理底座','cim_bim','CIM/BIM','🗺','3D体',0,NULL,0,70,1),
('ops_regulatory','运营与监管','flight_plan_scope','飞行计划范围','📋','面/3D体',0,NULL,0,10,1),
('ops_regulatory','运营与监管','live_flight_blob','实时飞行活动范围','📋','动态面',0,NULL,0,20,1),
('ops_regulatory','运营与监管','history_track','历史飞行轨迹','📋','3D线',0,NULL,0,30,1),
('ops_regulatory','运营与监管','violation_event','违规飞行事件范围','📋','点+缓冲',0,NULL,0,40,1),
('ops_regulatory','运营与监管','emergency_response','应急响应区域','📋','面',0,NULL,0,50,1),
('ops_regulatory','运营与监管','privacy_zone','隐私保护区','📋','面',0,NULL,0,60,1),
('ops_regulatory','运营与监管','data_security_cell','数据安全分级单元','📋','面',0,NULL,0,70,1),
('ops_regulatory','运营与监管','safety_boundary','安全边界','📋','面',1,'#58a6ff',0,80,1),
('ops_regulatory','运营与监管','flight_level','飞行高度层','📋','面',1,'#8b949e',0,90,1),
('industry_topic','行业应用专题','topic_logistics','物流配送走廊','🏷','3D线',0,NULL,0,10,1),
('industry_topic','行业应用专题','topic_uam','城市空中交通航路','🏷','3D线',0,NULL,0,20,1),
('industry_topic','行业应用专题','topic_emergency','应急救援空域','🏷','面',0,NULL,0,30,1),
('industry_topic','行业应用专题','topic_agri','农业植保作业区','🏷','面',0,NULL,0,40,1),
('industry_topic','行业应用专题','topic_powerline','电力巡检走廊','🏷','3D线',0,NULL,0,50,1),
('industry_topic','行业应用专题','topic_pipeline','油气管道巡检走廊','🏷','3D线',0,NULL,0,60,1),
('industry_topic','行业应用专题','topic_tourism','文旅观光航线','🏷','3D线',0,NULL,0,70,1),
('industry_topic','行业应用专题','topic_survey','测绘作业区','🏷','面',0,NULL,0,80,1),
('industry_topic','行业应用专题','topic_env_monitor','环境监测航线','🏷','3D线',0,NULL,0,90,1),
('industry_topic','行业应用专题','topic_police','警用巡逻区','🏷','面',0,NULL,0,100,1),
('industry_topic','行业应用专题','topic_marine','海洋监管区','🏷','面',0,NULL,0,110,1);

SELECT COUNT(*) AS gis_type_dict_rows FROM gis_type_dict;
