-- mag_spatial baseline. Cross-schema foreign keys are omitted.
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `spatial_object` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `tenant_id` bigint unsigned NOT NULL DEFAULT '1',
  `obj_type` varchar(32) NOT NULL,
  `project_id` bigint unsigned NOT NULL,
  `name` varchar(128) NOT NULL,
  `code` varchar(64) DEFAULT NULL,
  `description` text,
  `geometry` json DEFAULT NULL COMMENT 'GeoJSON Geometry(4326)',
  `altitude_min` decimal(10,2) DEFAULT NULL COMMENT '米',
  `altitude_max` decimal(10,2) DEFAULT NULL,
  `attrs` json NOT NULL DEFAULT (json_object()) COMMENT '类型特有属性',
  `status` varchar(16) NOT NULL DEFAULT 'active',
  `version` int NOT NULL DEFAULT '1',
  `valid_from` datetime(3) DEFAULT NULL,
  `valid_to` datetime(3) DEFAULT NULL,
  `created_by` varchar(64) DEFAULT NULL,
  `updated_by` varchar(64) DEFAULT NULL,
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_so_code` (`project_id`,`obj_type`,`code`),
  KEY `idx_so_type` (`obj_type`),
  KEY `idx_so_project` (`project_id`),
  KEY `idx_so_status` (`status`),
  KEY `idx_spatial_object_tenant` (`tenant_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='空间对象（7类）';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `spatial_object_audit` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `tenant_id` bigint unsigned NOT NULL DEFAULT '1',
  `obj_id` bigint unsigned NOT NULL,
  `obj_type` varchar(32) NOT NULL,
  `action` varchar(16) NOT NULL COMMENT 'create/update/delete/import/restore',
  `version` int NOT NULL DEFAULT '1',
  `old_snapshot` json DEFAULT NULL,
  `new_snapshot` json DEFAULT NULL,
  `operator` varchar(64) DEFAULT NULL,
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  KEY `idx_soa_obj` (`obj_id`,`created_at`),
  KEY `idx_spatial_object_audit_tenant` (`tenant_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='空间对象审计';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `spatial_object_version` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `tenant_id` bigint unsigned NOT NULL DEFAULT '1',
  `obj_id` bigint unsigned NOT NULL,
  `version` int NOT NULL DEFAULT '1',
  `action` varchar(16) DEFAULT NULL COMMENT 'create/edit/import/rollback',
  `snapshot` json NOT NULL COMMENT 'å…¨é‡å¿«ç…§ GeoJSON+å±žæ€§',
  `summary` varchar(255) DEFAULT NULL,
  `operator` varchar(64) DEFAULT NULL,
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_sov_obj_ver` (`obj_id`,`version`),
  KEY `idx_spatial_object_version_tenant` (`tenant_id`),
  CONSTRAINT `fk_sov_obj` FOREIGN KEY (`obj_id`) REFERENCES `spatial_object` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='ç©ºé—´å¯¹è±¡ç‰ˆæœ¬å¿«ç…§';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `spatial_geo_tree` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `tenant_id` bigint unsigned NOT NULL DEFAULT '1',
  `project_id` bigint unsigned NOT NULL,
  `parent_id` bigint unsigned DEFAULT NULL,
  `node_type` varchar(16) NOT NULL COMMENT 'geo_node/exp_area',
  `code` varchar(64) NOT NULL,
  `name` varchar(128) NOT NULL,
  `sort_no` int NOT NULL DEFAULT '0',
  `enabled` tinyint NOT NULL DEFAULT '1',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_sgt_code` (`project_id`,`code`),
  KEY `idx_spatial_geo_tree_tenant` (`tenant_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='ç©ºé—´å±‚çº§æ ‘';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `nav_result` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `tenant_id` bigint unsigned NOT NULL DEFAULT '1',
  `task_id` bigint unsigned NOT NULL,
  `device_id` bigint unsigned NOT NULL,
  `ts` datetime(3) NOT NULL,
  `lat` double DEFAULT NULL,
  `lon` double DEFAULT NULL,
  `altitude` double DEFAULT NULL,
  `heading` double DEFAULT NULL,
  `protection_level` double DEFAULT NULL COMMENT 'PL 保护级(米)',
  `confidence` double DEFAULT NULL,
  `nav_state` varchar(16) DEFAULT NULL,
  `fusion_mode` varchar(20) DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_nr_task_time` (`task_id`,`ts`),
  KEY `fk_nr_device` (`device_id`),
  KEY `idx_nav_result_tenant` (`tenant_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='导航结果';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `mag_coverage_cell` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `tenant_id` bigint unsigned NOT NULL DEFAULT '1',
  `mag_map_id` bigint unsigned NOT NULL,
  `cell_x` int NOT NULL,
  `cell_y` int NOT NULL,
  `lon_min` decimal(10,6) NOT NULL,
  `lon_max` decimal(10,6) NOT NULL,
  `lat_min` decimal(10,6) NOT NULL,
  `lat_max` decimal(10,6) NOT NULL,
  `covered` tinyint NOT NULL DEFAULT '0',
  `sigma_nT` decimal(10,2) DEFAULT NULL,
  `quality` varchar(16) DEFAULT NULL,
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_mcc_map_cell` (`mag_map_id`,`cell_x`,`cell_y`),
  KEY `idx_mag_coverage_cell_tenant` (`tenant_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='ç£å›¾è¦†ç›–æ ¼ç‚¹';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `gis_type_dict` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `category` varchar(32) NOT NULL COMMENT 'å¤§ç±» idï¼šnatural/urban/air/restrict/util/...',
  `category_cn` varchar(64) DEFAULT NULL,
  `obj_type` varchar(32) NOT NULL,
  `label` varchar(64) NOT NULL,
  `icon` varchar(32) DEFAULT NULL,
  `geom` longtext COMMENT 'å‡ ä½•æ ‡æ³¨ GeoJSON æ–‡æœ¬',
  `is_demo` tinyint NOT NULL DEFAULT '0' COMMENT '1=æ¼”ç¤ºæ ‡æ³¨',
  `color` varchar(32) DEFAULT '#3388ff' COMMENT 'æ ‡æ³¨é¢œè‰²',
  `is_restrict` tinyint NOT NULL DEFAULT '0' COMMENT '1=ç¦é£žæ•æ„Ÿç±»(å‚ä¸Žå†²çªæ£€æµ‹)',
  `sort_no` int NOT NULL DEFAULT '0',
  `enabled` tinyint NOT NULL DEFAULT '1',
  `remark` varchar(255) DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_gtd_obj_type` (`obj_type`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='ç©ºé—´å¯¹è±¡ç±»åž‹å­—å…¸';
/*!40101 SET character_set_client = @saved_cs_client */;
