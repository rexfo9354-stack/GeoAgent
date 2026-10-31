-- mag_tele 基线。跨 schema 外键不建，避免账号通过外键碰到别的域。
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `image_meta` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `tenant_id` bigint unsigned NOT NULL DEFAULT '1',
  `object_key` varchar(512) NOT NULL,
  `thumb_key` varchar(512) DEFAULT NULL,
  `device_id` bigint unsigned NOT NULL,
  `task_id` bigint unsigned DEFAULT NULL,
  `ts` datetime(3) DEFAULT NULL,
  `geo` json DEFAULT NULL COMMENT 'GeoJSON Point',
  `file_sha256` varchar(64) DEFAULT NULL,
  `file_size` bigint DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_im_task_time` (`task_id`,`ts`),
  KEY `fk_im_device` (`device_id`),
  KEY `idx_image_meta_tenant` (`tenant_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='视觉图像元数据';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `imu_gnss` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `tenant_id` bigint unsigned NOT NULL DEFAULT '1',
  `device_id` bigint unsigned NOT NULL,
  `task_id` bigint unsigned DEFAULT NULL,
  `ts` datetime(3) NOT NULL,
  `accel_x` double DEFAULT NULL,
  `accel_y` double DEFAULT NULL,
  `accel_z` double DEFAULT NULL,
  `gyro_x` double DEFAULT NULL,
  `gyro_y` double DEFAULT NULL,
  `gyro_z` double DEFAULT NULL,
  `gnss_lat` double DEFAULT NULL,
  `gnss_lon` double DEFAULT NULL,
  `gnss_alt` double DEFAULT NULL,
  `gnss_fix` tinyint DEFAULT NULL,
  `heading` double DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_ig_dev_time` (`device_id`,`ts`),
  KEY `idx_ig_task_time` (`task_id`,`ts`),
  KEY `idx_imu_gnss_tenant` (`tenant_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='IMU/GNSS';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `mag_raw` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `tenant_id` bigint unsigned NOT NULL DEFAULT '1',
  `device_id` bigint unsigned NOT NULL,
  `task_id` bigint unsigned DEFAULT NULL,
  `ts` datetime(3) NOT NULL,
  `mag_x` double DEFAULT NULL,
  `mag_y` double DEFAULT NULL,
  `mag_z` double DEFAULT NULL,
  `lat` double DEFAULT NULL,
  `lon` double DEFAULT NULL,
  `alt` double DEFAULT NULL,
  `quality` tinyint DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_mr_dev_time` (`device_id`,`ts`),
  KEY `idx_mr_task_time` (`task_id`,`ts`),
  KEY `idx_mag_raw_tenant` (`tenant_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='地磁原始数据';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `quality_report` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `tenant_id` bigint unsigned NOT NULL DEFAULT '1',
  `algo_task_id` bigint unsigned DEFAULT NULL,
  `prod_job_id` bigint unsigned DEFAULT NULL,
  `score` decimal(5,1) DEFAULT NULL COMMENT 'ç»¼åˆè´¨é‡åˆ†',
  `bad_point_rate` decimal(6,4) DEFAULT NULL,
  `rmse` decimal(10,2) DEFAULT NULL,
  `max_residual` decimal(10,2) DEFAULT NULL,
  `drift_fit` varchar(8) DEFAULT NULL COMMENT 'PASS/WARN/FAIL/PENDING',
  `gate` varchar(8) NOT NULL DEFAULT 'PENDING' COMMENT 'PASS/FAIL/PENDING',
  `reviewer` varchar(64) DEFAULT NULL,
  `reviewed_at` datetime(3) DEFAULT NULL,
  `metrics` json DEFAULT NULL COMMENT '{coverage,sigmaP95,outlierTiles,...}',
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  KEY `idx_qr_task` (`algo_task_id`),
  KEY `fk_qr_job` (`prod_job_id`),
  KEY `idx_quality_report_tenant` (`tenant_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='ç”Ÿäº§è´¨é‡æŠ¥å‘Š';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `replay_event` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `tenant_id` bigint unsigned NOT NULL DEFAULT '1',
  `mission_id` bigint unsigned DEFAULT NULL,
  `device_id` bigint unsigned DEFAULT NULL,
  `pos` decimal(6,4) NOT NULL COMMENT 'æ—¶é—´è½´å½’ä¸€åŒ–ä½ç½® 0-1',
  `event_type` varchar(16) DEFAULT NULL COMMENT 'info/warn/fail',
  `label` varchar(128) DEFAULT NULL,
  `payload` json DEFAULT NULL,
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  KEY `idx_rep_mission` (`mission_id`),
  KEY `idx_replay_event_tenant` (`tenant_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='å›žæ”¾äº‹ä»¶é”šç‚¹';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `sys_device_telemetry` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '??',
  `device_id` varchar(64) NOT NULL COMMENT '????',
  `data_type` varchar(32) NOT NULL COMMENT '???? telemetry/magnetic/gnss/heartbeat',
  `data_json` json NOT NULL COMMENT '????(?? MAG ??)',
  `ts` datetime(3) NOT NULL COMMENT '??????',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '????',
  PRIMARY KEY (`id`),
  KEY `idx_dev_type` (`device_id`,`data_type`,`ts`),
  KEY `idx_sdt_ts` (`ts`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='????????';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `telemetry_ingest_item` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主键',
  `device_id` varchar(64) NOT NULL COMMENT '设备标识',
  `data_type` varchar(32) NOT NULL COMMENT '消息类型',
  `data_json` json NOT NULL COMMENT '消息原文',
  `ts` datetime(3) NOT NULL COMMENT '消息时间',
  `status` varchar(32) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/RUNNING/RETRYING/SUCCEEDED/FAILED',
  `next_attempt_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '可认领时间',
  `locked_until` datetime(3) DEFAULT NULL COMMENT '租约截止',
  `worker_id` varchar(64) DEFAULT NULL COMMENT '认领 Worker',
  `retry_count` int NOT NULL DEFAULT '0' COMMENT '重试次数',
  `error_msg` varchar(500) DEFAULT NULL COMMENT '最近错误',
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  KEY `idx_tii_worker_due` (`status`,`next_attempt_at`,`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='遥测 ingest Outbox（阶段1 跨进程消费）';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `transfer_chunk` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `tenant_id` bigint unsigned NOT NULL DEFAULT '1',
  `device_id` bigint unsigned NOT NULL,
  `task_id` bigint unsigned DEFAULT NULL,
  `chunk_no` int NOT NULL,
  `offset_bytes` bigint NOT NULL DEFAULT '0',
  `size_bytes` bigint NOT NULL DEFAULT '0',
  `checksum` varchar(64) DEFAULT NULL COMMENT 'SHA256',
  `status` varchar(16) NOT NULL DEFAULT 'pending' COMMENT 'pending/confirmed/failed',
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  KEY `idx_tc_dev_task` (`device_id`,`task_id`,`chunk_no`),
  KEY `fk_tc_mission` (`task_id`),
  KEY `idx_transfer_chunk_tenant` (`tenant_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='传输分片';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `transfer_job` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `tenant_id` bigint unsigned NOT NULL DEFAULT '1',
  `job_code` varchar(64) NOT NULL,
  `device_id` bigint unsigned NOT NULL,
  `mission_id` bigint unsigned DEFAULT NULL,
  `transfer_type` varchar(16) NOT NULL DEFAULT 'resume',
  `total_chunks` int NOT NULL DEFAULT '0',
  `done_chunks` int NOT NULL DEFAULT '0',
  `total_bytes` bigint DEFAULT NULL,
  `done_bytes` bigint DEFAULT NULL,
  `progress` int NOT NULL DEFAULT '0',
  `status` varchar(16) NOT NULL DEFAULT 'waiting' COMMENT 'waiting/transferring/complete/failed',
  `error_msg` text,
  `started_at` datetime(3) DEFAULT NULL,
  `finished_at` datetime(3) DEFAULT NULL,
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_tj_code` (`job_code`),
  KEY `idx_tj_dev_stat` (`device_id`,`status`),
  KEY `fk_tj_mission` (`mission_id`),
  KEY `idx_transfer_job_tenant` (`tenant_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='ä¼ è¾“ä»»åŠ¡æ‰¹æ¬¡';
/*!40101 SET character_set_client = @saved_cs_client */;
