-- mag_prod 基线。跨 schema 外键不建，避免账号通过外键碰到别的域。
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `algo_deploy_target` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `tenant_id` bigint unsigned NOT NULL DEFAULT '1',
  `code` varchar(64) NOT NULL,
  `platform` varchar(128) NOT NULL,
  `os` varchar(64) DEFAULT NULL,
  `runtime` varchar(64) DEFAULT NULL COMMENT 'ONNX/TensorRT/NCNN/HLS',
  `latency_ms` int DEFAULT NULL,
  `memory_mb` int DEFAULT NULL,
  `status` varchar(16) NOT NULL DEFAULT 'verified' COMMENT 'verified/beta/disabled',
  `remark` varchar(255) DEFAULT NULL,
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_adt_code` (`code`),
  KEY `idx_algo_deploy_target_tenant` (`tenant_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='ç®—æ³•éƒ¨ç½²å°è´¦';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `algo_field_test` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `tenant_id` bigint unsigned NOT NULL DEFAULT '1',
  `code` varchar(64) NOT NULL,
  `site` varchar(128) NOT NULL,
  `test_date` date DEFAULT NULL,
  `cep_m` decimal(10,2) DEFAULT NULL,
  `pl95_m` decimal(10,2) DEFAULT NULL,
  `duration` varchar(32) DEFAULT NULL,
  `report_key` varchar(512) DEFAULT NULL,
  `result` varchar(16) DEFAULT NULL COMMENT 'pass/fail/pending',
  `remark` varchar(255) DEFAULT NULL,
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_aft_code` (`code`),
  KEY `idx_algo_field_test_tenant` (`tenant_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='ç®—æ³•å¤–åœºæµ‹è¯•';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `algo_fusion_config` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `tenant_id` bigint unsigned NOT NULL DEFAULT '1',
  `code` varchar(64) NOT NULL,
  `filter_type` varchar(16) NOT NULL DEFAULT 'EKF' COMMENT 'EKF/UKF/PF',
  `sensors` json DEFAULT NULL COMMENT '{mag,imu,gnss,lidar,vision}',
  `imu_rate` int DEFAULT NULL,
  `mag_rate` int DEFAULT NULL,
  `process_noise` decimal(10,4) DEFAULT NULL,
  `meas_noise` decimal(10,4) DEFAULT NULL,
  `lidar_weight` decimal(5,2) DEFAULT NULL,
  `vision_weight` decimal(5,2) DEFAULT NULL,
  `status` varchar(16) NOT NULL DEFAULT 'ACTIVE',
  `updated_by` varchar(64) DEFAULT NULL,
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_afc_code` (`code`),
  KEY `idx_algo_fusion_config_tenant` (`tenant_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='èžåˆç®—æ³•é…ç½®';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `algo_library` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `tenant_id` bigint unsigned NOT NULL DEFAULT '1',
  `code` varchar(64) NOT NULL,
  `name` varchar(128) NOT NULL,
  `module` varchar(128) DEFAULT NULL COMMENT 'å…¥å£è„šæœ¬/æœåŠ¡',
  `version` varchar(32) DEFAULT NULL,
  `status` varchar(16) NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE/BETA/DISABLED',
  `lang` varchar(32) DEFAULT NULL,
  `params` json DEFAULT NULL,
  `description` varchar(255) DEFAULT NULL,
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_alg_code_ver` (`code`,`version`),
  KEY `idx_algo_library_tenant` (`tenant_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='ç®—æ³•æ¨¡å—åº“';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `algo_scenario` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `tenant_id` bigint unsigned NOT NULL DEFAULT '1',
  `code` varchar(64) NOT NULL,
  `name` varchar(64) NOT NULL,
  `icon` varchar(8) DEFAULT NULL,
  `map_overlap` int DEFAULT NULL COMMENT 'èˆªå¸¦é‡å çŽ‡%',
  `sample_hz` int DEFAULT NULL,
  `match_window` int DEFAULT NULL,
  `pl_target` decimal(5,1) DEFAULT NULL COMMENT 'ç›®æ ‡ä¿æŠ¤çº§ m',
  `power` varchar(16) DEFAULT NULL COMMENT 'low/normal/high',
  `active` tinyint NOT NULL DEFAULT '0',
  `remark` varchar(255) DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_asc_code` (`code`),
  KEY `idx_algo_scenario_tenant` (`tenant_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='ç®—æ³•åœºæ™¯é¢„è®¾';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `algo_sim_env` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `tenant_id` bigint unsigned NOT NULL DEFAULT '1',
  `code` varchar(64) NOT NULL,
  `name` varchar(64) NOT NULL,
  `scene` varchar(128) DEFAULT NULL,
  `host` varchar(128) DEFAULT NULL,
  `last_run` datetime(3) DEFAULT NULL,
  `pass_count` int NOT NULL DEFAULT '0',
  `fail_count` int NOT NULL DEFAULT '0',
  `status` varchar(16) NOT NULL DEFAULT 'ready' COMMENT 'ready/busy/error',
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_ase_code` (`code`),
  KEY `idx_algo_sim_env_tenant` (`tenant_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='ç®—æ³•ä»¿çœŸçŽ¯å¢ƒ';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `algo_task` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `tenant_id` bigint unsigned NOT NULL DEFAULT '1',
  `task_type` varchar(32) NOT NULL COMMENT 'map_build/recheck_compare/drift_fit/quality_eval',
  `prod_job_id` bigint unsigned DEFAULT NULL,
  `mission_id` bigint unsigned DEFAULT NULL,
  `params` json DEFAULT NULL,
  `priority` smallint NOT NULL DEFAULT '5',
  `status` varchar(16) NOT NULL DEFAULT 'PENDING',
  `progress` int NOT NULL DEFAULT '0',
  `shard_total` int NOT NULL DEFAULT '0',
  `shard_done` int NOT NULL DEFAULT '0',
  `result_key` varchar(512) DEFAULT NULL,
  `quality_report` json DEFAULT NULL,
  `retry_count` int NOT NULL DEFAULT '0',
  `error_msg` text,
  `created_by` varchar(64) DEFAULT NULL,
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  KEY `idx_at_status_pri` (`status`,`priority`,`created_at`),
  KEY `fk_at_job` (`prod_job_id`),
  KEY `fk_at_mission` (`mission_id`),
  KEY `idx_algo_task_tenant` (`tenant_id`),
  CONSTRAINT `fk_at_job` FOREIGN KEY (`prod_job_id`) REFERENCES `prod_job` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='算法任务';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `algo_task_shard` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `tenant_id` bigint unsigned NOT NULL DEFAULT '1',
  `task_id` bigint unsigned NOT NULL,
  `shard_key` varchar(128) NOT NULL,
  `status` varchar(16) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/RUNNING/SUCCESS/FAILED',
  `input_path` varchar(512) DEFAULT NULL,
  `output_path` varchar(512) DEFAULT NULL,
  `retry_count` int NOT NULL DEFAULT '0',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_ats_task_shard` (`task_id`,`shard_key`),
  KEY `idx_ats_status` (`task_id`,`status`),
  KEY `idx_algo_task_shard_tenant` (`tenant_id`),
  CONSTRAINT `fk_ats_task` FOREIGN KEY (`task_id`) REFERENCES `algo_task` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='算法分片';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `calib_coeff` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `tenant_id` bigint unsigned NOT NULL DEFAULT '1',
  `device_id` bigint unsigned NOT NULL,
  `version` varchar(64) NOT NULL,
  `status` varchar(24) NOT NULL DEFAULT 'DRAFT',
  `method` varchar(32) DEFAULT NULL COMMENT 'multi_heading/yaw_spin/...',
  `coefficient` json DEFAULT NULL COMMENT 'ç¡¬ç£/è½¯ç£è¡¥å¿ç³»æ•° Bx By Bz çŸ©é˜µ',
  `residual_rms` decimal(10,2) DEFAULT NULL COMMENT 'æ®‹å·® RMS nT',
  `max_residual` decimal(10,2) DEFAULT NULL,
  `valid_from` datetime(3) DEFAULT NULL,
  `valid_to` datetime(3) DEFAULT NULL,
  `mission_id` bigint unsigned DEFAULT NULL,
  `project_id` bigint unsigned NOT NULL,
  `reviewed_by` varchar(64) DEFAULT NULL,
  `reviewed_at` datetime(3) DEFAULT NULL,
  `reject_reason` varchar(255) DEFAULT NULL,
  `created_by` varchar(64) DEFAULT NULL,
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_cc_dev_ver` (`device_id`,`version`),
  KEY `idx_cc_status` (`device_id`,`status`),
  KEY `fk_cc_mission` (`mission_id`),
  KEY `idx_calib_coeff_tenant` (`tenant_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='è½½ä½“ç£æ ‡å®šç³»æ•° SM-5';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `data_catalog` (
  `id` varchar(32) NOT NULL,
  `data_type` varchar(32) NOT NULL,
  `mission_id` bigint unsigned DEFAULT NULL,
  `device_id` bigint unsigned DEFAULT NULL,
  `file_time` datetime(3) DEFAULT NULL,
  `size_label` varchar(16) DEFAULT NULL,
  `hash_status` varchar(16) DEFAULT 'OK',
  PRIMARY KEY (`id`),
  KEY `idx_dc_mission` (`mission_id`),
  KEY `idx_dc_device` (`device_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='数据中心文件目录';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `data_source` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `tenant_id` bigint unsigned NOT NULL DEFAULT '1',
  `name` varchar(128) NOT NULL,
  `source_type` varchar(32) NOT NULL COMMENT 'terminal/external/manual',
  `device_id` bigint unsigned DEFAULT NULL,
  `task_id` bigint unsigned DEFAULT NULL,
  `batch_no` varchar(64) DEFAULT NULL,
  `record_count` bigint DEFAULT NULL,
  `total_size` bigint DEFAULT NULL,
  `status` varchar(16) DEFAULT NULL,
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  KEY `fk_ds_device` (`device_id`),
  KEY `fk_ds_mission` (`task_id`),
  KEY `idx_data_source_tenant` (`tenant_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='数据源台账';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `fp_library` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `tenant_id` bigint unsigned NOT NULL DEFAULT '1',
  `code` varchar(64) NOT NULL,
  `mag_map_id` bigint unsigned DEFAULT NULL,
  `project_id` bigint unsigned NOT NULL,
  `region` varchar(128) DEFAULT NULL,
  `tiles` int NOT NULL DEFAULT '0',
  `resolution_m` decimal(10,2) DEFAULT NULL,
  `points_count` bigint NOT NULL DEFAULT '0',
  `version` varchar(32) DEFAULT NULL,
  `status` varchar(16) NOT NULL DEFAULT 'CURRENT' COMMENT 'CURRENT/GRAY/DEPRECATED',
  `object_key` varchar(512) DEFAULT NULL,
  `hash` varchar(64) DEFAULT NULL,
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_fp_code` (`code`),
  KEY `idx_fp_mag` (`mag_map_id`),
  KEY `fk_fp_project` (`project_id`),
  KEY `idx_fp_library_tenant` (`tenant_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='ç£å›¾æŒ‡çº¹åº“';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `mag_map_history` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `mag_map_id` bigint unsigned NOT NULL,
  `version` varchar(32) NOT NULL,
  `change_note` varchar(255) DEFAULT NULL,
  `status` varchar(16) DEFAULT NULL,
  `source_task` varchar(64) DEFAULT NULL,
  `publish_date` date DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_mmh_map` (`mag_map_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='磁图版本历史';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `mag_map_product` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `tenant_id` bigint unsigned NOT NULL DEFAULT '1',
  `map_code` varchar(64) NOT NULL,
  `name` varchar(128) DEFAULT NULL,
  `project_id` bigint unsigned NOT NULL,
  `version` varchar(32) NOT NULL,
  `status` varchar(16) NOT NULL DEFAULT 'PROCESSING',
  `coverage_geom` json DEFAULT NULL COMMENT 'GeoJSON Polygon',
  `coverage_ratio` decimal(5,2) DEFAULT NULL,
  `height_layer_id` bigint unsigned DEFAULT NULL COMMENT '->spatial_object(flight_level)',
  `resolution_m` decimal(10,2) DEFAULT NULL,
  `uncertainty_m` decimal(10,2) DEFAULT NULL,
  `valid_from` datetime(3) DEFAULT NULL,
  `valid_to` datetime(3) DEFAULT NULL,
  `drift_params` json DEFAULT NULL COMMENT '{model,offsets,rate,base_version}',
  `drift_updated_at` datetime(3) DEFAULT NULL,
  `object_key` varchar(512) DEFAULT NULL,
  `file_sha256` varchar(64) DEFAULT NULL,
  `file_size` bigint DEFAULT NULL,
  `source_task_id` bigint unsigned DEFAULT NULL,
  `recheck_from_id` bigint unsigned DEFAULT NULL,
  `meta_json` json DEFAULT NULL,
  `published_at` datetime(3) DEFAULT NULL,
  `published_by` varchar(64) DEFAULT NULL,
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_mm_code_ver` (`map_code`,`version`),
  KEY `idx_mm_project_layer` (`project_id`,`height_layer_id`,`status`),
  KEY `idx_mm_valid` (`valid_to`),
  KEY `idx_mag_map_product_tenant` (`tenant_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='磁图产品 SM-3(7态)';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `prod_job` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `tenant_id` bigint unsigned NOT NULL DEFAULT '1',
  `source_batch` varchar(64) DEFAULT NULL,
  `mission_id` bigint unsigned DEFAULT NULL,
  `mag_map_id` bigint unsigned DEFAULT NULL,
  `priority` smallint NOT NULL DEFAULT '5',
  `node_id` bigint unsigned DEFAULT NULL,
  `stage` varchar(16) DEFAULT NULL COMMENT 'preprocess/solve/qc/product',
  `progress` int NOT NULL DEFAULT '0',
  `status` varchar(16) NOT NULL DEFAULT 'PENDING',
  `retry_count` int NOT NULL DEFAULT '0',
  `error_msg` text,
  `next_attempt_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT 'Worker 可认领时间',
  `locked_until` datetime(3) DEFAULT NULL COMMENT '认领租约截止，到期可被其他 Worker 重领',
  `worker_id` varchar(64) DEFAULT NULL COMMENT '当前认领 Worker 标识',
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  KEY `idx_pj_status_pri` (`status`,`priority`,`created_at`),
  KEY `fk_pj_mission` (`mission_id`),
  KEY `fk_pj_mag` (`mag_map_id`),
  KEY `idx_prod_job_tenant` (`tenant_id`),
  KEY `idx_pj_worker_due` (`status`,`next_attempt_at`,`priority`,`id`),
  CONSTRAINT `fk_pj_mag` FOREIGN KEY (`mag_map_id`) REFERENCES `mag_map_product` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='生产任务 SM-4(8态)';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `prod_node` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `tenant_id` bigint unsigned NOT NULL DEFAULT '1',
  `addr` varchar(128) NOT NULL,
  `capacity` int DEFAULT NULL,
  `load` int NOT NULL DEFAULT '0',
  `health` varchar(16) NOT NULL DEFAULT 'healthy' COMMENT 'healthy/degraded/offline',
  `last_heartbeat` datetime(3) DEFAULT NULL,
  `registered_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  KEY `idx_prod_node_tenant` (`tenant_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='算力节点';
/*!40101 SET character_set_client = @saved_cs_client */;
