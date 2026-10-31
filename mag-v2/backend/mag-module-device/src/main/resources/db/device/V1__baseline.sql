-- mag_device baseline. Cross-schema foreign keys are omitted.
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `device` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `tenant_id` bigint unsigned NOT NULL DEFAULT '1',
  `sn` varchar(64) NOT NULL,
  `model` varchar(64) DEFAULT NULL,
  `hardware_version` varchar(32) DEFAULT NULL,
  `fw_version` varchar(32) DEFAULT NULL,
  `map_version` varchar(32) DEFAULT NULL,
  `capabilities` json DEFAULT NULL COMMENT '{sensors[],protocols[],max_alt,payload}',
  `cert_sn` varchar(128) DEFAULT NULL,
  `online_status` varchar(16) NOT NULL DEFAULT 'REGISTERED',
  `battery` decimal(5,1) DEFAULT NULL,
  `signal_quality` tinyint DEFAULT NULL,
  `last_seen` datetime(3) DEFAULT NULL,
  `params` json DEFAULT NULL,
  `status` varchar(16) NOT NULL DEFAULT 'active' COMMENT 'active/retired',
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  `dept_id` bigint unsigned DEFAULT NULL COMMENT '归属部门',
  `created_by` varchar(64) DEFAULT NULL COMMENT '创建人用户名',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_device_sn` (`sn`),
  KEY `idx_device_online` (`online_status`),
  KEY `idx_device_tenant` (`tenant_id`),
  KEY `idx_device_dept` (`dept_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='终端设备 SM-2(8态)';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `device_cert` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `tenant_id` bigint unsigned NOT NULL DEFAULT '1',
  `device_id` bigint unsigned NOT NULL,
  `cert_sn` varchar(128) NOT NULL,
  `cert_pem` text,
  `not_before` datetime(3) DEFAULT NULL,
  `not_after` datetime(3) DEFAULT NULL,
  `status` varchar(16) NOT NULL DEFAULT 'valid' COMMENT 'valid/revoked/expired',
  `revoked_at` datetime(3) DEFAULT NULL,
  `revoked_reason` varchar(64) DEFAULT NULL,
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_cert_sn` (`cert_sn`),
  KEY `idx_cert_dev_status` (`device_id`,`status`),
  KEY `idx_device_cert_tenant` (`tenant_id`),
  CONSTRAINT `fk_cert_device` FOREIGN KEY (`device_id`) REFERENCES `device` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='设备证书';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `device_group` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `tenant_id` bigint unsigned NOT NULL DEFAULT '1',
  `name` varchar(64) NOT NULL,
  `description` varchar(255) DEFAULT NULL,
  `created_by` varchar(64) DEFAULT NULL,
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_dg_name` (`name`),
  KEY `idx_device_group_tenant` (`tenant_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='è®¾å¤‡åˆ†ç»„';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `device_group_member` (
  `group_id` bigint unsigned NOT NULL,
  `device_id` bigint unsigned NOT NULL,
  `tenant_id` bigint unsigned NOT NULL DEFAULT '1',
  PRIMARY KEY (`group_id`,`device_id`),
  KEY `fk_dgm_device` (`device_id`),
  KEY `idx_device_group_member_tenant` (`tenant_id`),
  CONSTRAINT `fk_dgm_device` FOREIGN KEY (`device_id`) REFERENCES `device` (`id`),
  CONSTRAINT `fk_dgm_group` FOREIGN KEY (`group_id`) REFERENCES `device_group` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='è®¾å¤‡åˆ†ç»„-æˆå‘˜';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `device_param` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `tenant_id` bigint unsigned NOT NULL DEFAULT '1',
  `device_id` bigint unsigned NOT NULL,
  `template_type` varchar(16) NOT NULL COMMENT 'collect/comm/security',
  `params` json DEFAULT NULL,
  `param_version` varchar(32) DEFAULT NULL,
  `status` varchar(16) NOT NULL DEFAULT 'sent' COMMENT 'sent/applied/readback_mismatch',
  `sent_at` datetime(3) DEFAULT NULL,
  `applied_at` datetime(3) DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `fk_dp_device` (`device_id`),
  KEY `idx_device_param_tenant` (`tenant_id`),
  CONSTRAINT `fk_dp_device` FOREIGN KEY (`device_id`) REFERENCES `device` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='设备参数';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `device_version` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `tenant_id` bigint unsigned NOT NULL DEFAULT '1',
  `device_id` bigint unsigned NOT NULL,
  `component` varchar(16) NOT NULL COMMENT 'map/software',
  `version` varchar(32) NOT NULL,
  `status` varchar(16) NOT NULL DEFAULT 'active' COMMENT 'active/rolling/failed',
  `sign` varchar(512) DEFAULT NULL,
  `checksum` varchar(64) DEFAULT NULL,
  `deploy_time` datetime(3) DEFAULT NULL,
  `source` varchar(32) DEFAULT NULL COMMENT 'initial/ota/rollback',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_dv_dev_comp` (`device_id`,`component`,`version`),
  KEY `idx_device_version_tenant` (`tenant_id`),
  CONSTRAINT `fk_dv_device` FOREIGN KEY (`device_id`) REFERENCES `device` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='设备版本';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `gw_connection` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `tenant_id` bigint unsigned NOT NULL DEFAULT '1',
  `device_id` bigint unsigned NOT NULL,
  `proto` varchar(16) DEFAULT NULL COMMENT 'MQTT/TLS/gRPC/...',
  `session_id` varchar(64) DEFAULT NULL,
  `rate_bps` bigint DEFAULT NULL,
  `cache_bytes` bigint DEFAULT NULL,
  `server_host` varchar(128) DEFAULT NULL,
  `status` varchar(16) NOT NULL DEFAULT 'ONLINE',
  `connected_at` datetime(3) DEFAULT NULL,
  `last_heartbeat` datetime(3) DEFAULT NULL,
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  KEY `idx_gw_dev` (`device_id`,`status`),
  KEY `idx_gw_connection_tenant` (`tenant_id`),
  CONSTRAINT `fk_gw_device` FOREIGN KEY (`device_id`) REFERENCES `device` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='ç½‘å…³è¿žæŽ¥ä¼šè¯';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `ota_task` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `tenant_id` bigint unsigned NOT NULL DEFAULT '1',
  `device_id` bigint unsigned NOT NULL,
  `package_type` varchar(16) DEFAULT NULL,
  `target_version` varchar(32) DEFAULT NULL,
  `strategy` varchar(16) DEFAULT NULL COMMENT 'full/gray',
  `status` varchar(16) DEFAULT NULL,
  `result_msg` text,
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  KEY `fk_ota_device` (`device_id`),
  KEY `idx_ota_task_tenant` (`tenant_id`),
  CONSTRAINT `fk_ota_device` FOREIGN KEY (`device_id`) REFERENCES `device` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='OTA任务';
/*!40101 SET character_set_client = @saved_cs_client */;
