-- mag_mission baseline. Cross-schema foreign keys are omitted.
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `mission` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `tenant_id` bigint unsigned NOT NULL DEFAULT '1',
  `mission_type` varchar(24) NOT NULL,
  `name` varchar(128) NOT NULL,
  `code` varchar(64) NOT NULL,
  `project_id` bigint unsigned NOT NULL,
  `region` json DEFAULT NULL COMMENT 'GeoJSON Polygon',
  `route` json DEFAULT NULL COMMENT 'GeoJSON LineString',
  `height_layer` varchar(32) DEFAULT NULL,
  `priority` varchar(16) NOT NULL DEFAULT 'normal' COMMENT 'high/normal/low',
  `params_snapshot` json DEFAULT NULL COMMENT '三类任务特有参数+审核冻结快照',
  `status` varchar(32) NOT NULL DEFAULT 'DRAFT',
  `version` int NOT NULL DEFAULT '1',
  `reviewer` varchar(64) DEFAULT NULL,
  `reviewer_comment` text,
  `review_time` datetime(3) DEFAULT NULL,
  `publish_time` datetime(3) DEFAULT NULL,
  `progress` int NOT NULL DEFAULT '0' COMMENT '0-100',
  `backfill_ratio` decimal(5,2) DEFAULT NULL COMMENT '回传比例%',
  `created_by` varchar(64) DEFAULT NULL,
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  `dept_id` bigint unsigned DEFAULT NULL COMMENT '归属部门',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_mission_code` (`code`),
  KEY `idx_mission_type_status` (`mission_type`,`status`),
  KEY `idx_mission_project` (`project_id`),
  KEY `idx_mission_created` (`created_at`),
  KEY `idx_mission_tenant` (`tenant_id`),
  KEY `idx_mission_dept` (`dept_id`),
  CONSTRAINT `chk_mission_type` CHECK ((`mission_type` in (_utf8mb4'mapping',_utf8mb4'recheck',_utf8mb4'gnss_denied_nav',_utf8mb4'calibration')))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='飞行任务 SM-1(14态)';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `mission_device` (
  `mission_id` bigint unsigned NOT NULL,
  `device_id` bigint unsigned NOT NULL,
  `role` varchar(16) NOT NULL DEFAULT 'single' COMMENT 'leader/member/single',
  `status` varchar(16) NOT NULL DEFAULT 'bound' COMMENT 'bound/executing/finished/released',
  `bind_time` datetime(3) DEFAULT NULL,
  `tenant_id` bigint unsigned NOT NULL DEFAULT '1',
  PRIMARY KEY (`mission_id`,`device_id`),
  KEY `fk_md_device` (`device_id`),
  KEY `idx_mission_device_tenant` (`tenant_id`),
  CONSTRAINT `fk_md_mission` FOREIGN KEY (`mission_id`) REFERENCES `mission` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='任务终端绑定';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `mission_event` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `tenant_id` bigint unsigned NOT NULL DEFAULT '1',
  `mission_id` bigint unsigned NOT NULL,
  `event_type` varchar(32) NOT NULL,
  `payload` json DEFAULT NULL,
  `operator` varchar(64) DEFAULT NULL,
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  KEY `idx_me_mission_time` (`mission_id`,`created_at`),
  KEY `idx_mission_event_tenant` (`tenant_id`),
  CONSTRAINT `fk_me_mission` FOREIGN KEY (`mission_id`) REFERENCES `mission` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='任务事件';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `mission_plan` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `tenant_id` bigint unsigned NOT NULL DEFAULT '1',
  `plan_name` varchar(128) NOT NULL,
  `mission_type` varchar(24) NOT NULL DEFAULT 'mapping',
  `project_id` bigint unsigned DEFAULT NULL,
  `scan_pattern` varchar(24) DEFAULT NULL,
  `height_layer` varchar(24) DEFAULT NULL,
  `overlap_pct` int DEFAULT NULL,
  `sample_rate_hz` int DEFAULT NULL,
  `speed_ms` int DEFAULT NULL,
  `sensors_json` json DEFAULT NULL,
  `waypoints` int DEFAULT '0',
  `route_json` json DEFAULT NULL,
  `regions_json` json DEFAULT NULL COMMENT 'è§„åˆ’é¡µé¢ä¸´æ—¶ç©ºé—´å¯¹è±¡',
  `nfz_conflict` tinyint(1) NOT NULL DEFAULT '0',
  `route_valid` tinyint(1) NOT NULL DEFAULT '1',
  `validation_json` json DEFAULT NULL,
  `status` varchar(24) NOT NULL DEFAULT 'DRAFT',
  `mission_id` bigint unsigned DEFAULT NULL,
  `created_by` varchar(64) DEFAULT NULL,
  `created_at` datetime DEFAULT NULL,
  `updated_at` datetime DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_mp_status` (`status`),
  KEY `idx_mp_project` (`project_id`),
  KEY `idx_mp_updated` (`updated_at`),
  KEY `fk_mp_mission` (`mission_id`),
  KEY `idx_mission_plan_tenant` (`tenant_id`),
  CONSTRAINT `fk_mp_mission` FOREIGN KEY (`mission_id`) REFERENCES `mission` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='航线规划草稿';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `mission_review` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `tenant_id` bigint unsigned NOT NULL DEFAULT '1',
  `mission_id` bigint unsigned NOT NULL,
  `action` varchar(16) NOT NULL COMMENT 'submit/approve/reject/publish',
  `operator` varchar(64) DEFAULT NULL,
  `comment` text,
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  KEY `idx_mr_mission` (`mission_id`),
  KEY `idx_mission_review_tenant` (`tenant_id`),
  CONSTRAINT `fk_mr_mission` FOREIGN KEY (`mission_id`) REFERENCES `mission` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='任务审核记录';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `mission_dispatch_item` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `tenant_id` bigint unsigned NOT NULL DEFAULT '1',
  `command_id` varchar(64) NOT NULL COMMENT '幂等键 cmd-<uuid>；重试与回执对账均按此字段',
  `mission_id` bigint unsigned NOT NULL,
  `mission_code` varchar(64) NOT NULL,
  `device_sn` varchar(64) DEFAULT NULL COMMENT '下发时解析到的设备 SN（经设备查询接口；可空=fallback 演示设备）',
  `expire_at` datetime(3) NOT NULL COMMENT '超期未回执 → TIMEOUT',
  `status` varchar(24) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/GATEWAY_ACCEPTED/ACKED/FAILED/TIMEOUT/CANCELLED',
  `retry_count` int NOT NULL DEFAULT '0',
  `next_attempt_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '退避调度下一尝试时间',
  `dispatched_at` datetime(3) DEFAULT NULL COMMENT '最近一次网关 HTTP 成功时刻',
  `last_error` varchar(255) DEFAULT NULL,
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_mdi_command` (`command_id`),
  KEY `idx_mdi_due` (`status`,`next_attempt_at`),
  KEY `idx_mdi_mission` (`mission_id`),
  KEY `idx_mdi_tenant` (`tenant_id`),
  CONSTRAINT `fk_mdi_mission` FOREIGN KEY (`mission_id`) REFERENCES `mission` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='任务下发投递记录(Outbox 雏形, SM-1 DISPATCH 配套)';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `mag_waypoint_photo` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主键',
  `tenant_id` bigint unsigned DEFAULT NULL COMMENT '租户',
  `mission_id` bigint unsigned NOT NULL COMMENT '飞行任务 ID',
  `waypoint_index` int NOT NULL DEFAULT '0' COMMENT '航点序号（0 起）',
  `device_id` bigint unsigned DEFAULT NULL COMMENT '采集设备 ID',
  `file_name` varchar(255) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '原始文件名',
  `object_key` varchar(255) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '存储相对路径（missionId/文件）',
  `content_type` varchar(80) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT 'MIME 类型',
  `file_size` bigint NOT NULL DEFAULT '0' COMMENT '字节数',
  `sha256` char(64) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '文件 SHA-256',
  `captured_at` datetime DEFAULT NULL COMMENT '拍摄时间',
  `lon` decimal(11,7) DEFAULT NULL COMMENT '经度',
  `lat` decimal(10,7) DEFAULT NULL COMMENT '纬度',
  `altitude` double DEFAULT NULL COMMENT '拍摄高度（米）',
  `remark` varchar(255) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '备注',
  `created_by` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '上传人',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '上传时间',
  PRIMARY KEY (`id`),
  KEY `idx_wp_photo_mission` (`mission_id`,`waypoint_index`),
  KEY `idx_wp_photo_sha` (`sha256`),
  CONSTRAINT `fk_wp_photo_mission` FOREIGN KEY (`mission_id`) REFERENCES `mission` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='航点照片';
/*!40101 SET character_set_client = @saved_cs_client */;
