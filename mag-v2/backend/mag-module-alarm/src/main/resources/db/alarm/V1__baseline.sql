-- mag_alarm baseline. Cross-schema foreign keys are omitted.
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `alarm` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `tenant_id` bigint unsigned NOT NULL DEFAULT '1',
  `level` varchar(8) NOT NULL DEFAULT 'warning' COMMENT 'critical/warning/info',
  `alarm_type` varchar(32) DEFAULT NULL,
  `source` varchar(128) DEFAULT NULL,
  `mission_id` bigint unsigned DEFAULT NULL,
  `device_id` bigint unsigned DEFAULT NULL,
  `message` text,
  `status` varchar(16) NOT NULL DEFAULT 'open' COMMENT 'open/acknowledged/resolved',
  `handler` varchar(64) DEFAULT NULL,
  `handled_at` datetime(3) DEFAULT NULL,
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  KEY `idx_alarm_lv_st` (`level`,`status`,`created_at`),
  KEY `fk_al_mission` (`mission_id`),
  KEY `fk_al_device` (`device_id`),
  KEY `idx_alarm_tenant` (`tenant_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='告警';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `audit_log` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `tenant_id` bigint unsigned NOT NULL DEFAULT '1',
  `operator` varchar(64) DEFAULT NULL,
  `subject_type` varchar(16) DEFAULT NULL COMMENT 'user/device/system',
  `action` varchar(32) NOT NULL,
  `resource` varchar(128) DEFAULT NULL,
  `detail` json DEFAULT NULL,
  `ip` varchar(64) DEFAULT NULL,
  `user_agent` varchar(256) DEFAULT NULL,
  `ts` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `prev_hash` varchar(64) DEFAULT NULL,
  `hash` varchar(64) DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_audit_hash` (`hash`),
  KEY `idx_audit_op_ts` (`operator`,`ts`),
  KEY `idx_audit_action_ts` (`action`,`ts`),
  KEY `idx_audit_log_tenant` (`tenant_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='操作审计(哈希链)';
/*!40101 SET character_set_client = @saved_cs_client */;
