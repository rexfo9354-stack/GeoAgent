-- MySQL dump 10.13  Distrib 8.4.11, for Linux (x86_64)
--
-- Host: localhost    Database: ry-vue
-- ------------------------------------------------------
-- Server version	8.4.11

/*!40101 SET @OLD_CHARACTER_SET_CLIENT=@@CHARACTER_SET_CLIENT */;
/*!40101 SET @OLD_CHARACTER_SET_RESULTS=@@CHARACTER_SET_RESULTS */;
/*!40101 SET @OLD_COLLATION_CONNECTION=@@COLLATION_CONNECTION */;
/*!50503 SET NAMES utf8mb4 */;
/*!40103 SET @OLD_TIME_ZONE=@@TIME_ZONE */;
/*!40103 SET TIME_ZONE='+00:00' */;
/*!40014 SET @OLD_UNIQUE_CHECKS=@@UNIQUE_CHECKS, UNIQUE_CHECKS=0 */;
/*!40014 SET @OLD_FOREIGN_KEY_CHECKS=@@FOREIGN_KEY_CHECKS, FOREIGN_KEY_CHECKS=0 */;
/*!40101 SET @OLD_SQL_MODE=@@SQL_MODE, SQL_MODE='NO_AUTO_VALUE_ON_ZERO' */;
/*!40111 SET @OLD_SQL_NOTES=@@SQL_NOTES, SQL_NOTES=0 */;

--
-- Table structure for table `alarm`
--

DROP TABLE IF EXISTS `alarm`;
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
  KEY `idx_alarm_tenant` (`tenant_id`),
  CONSTRAINT `fk_al_device` FOREIGN KEY (`device_id`) REFERENCES `device` (`id`),
  CONSTRAINT `fk_al_mission` FOREIGN KEY (`mission_id`) REFERENCES `mission` (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=10 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='告警';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `alarm`
--

LOCK TABLES `alarm` WRITE;
/*!40000 ALTER TABLE `alarm` DISABLE KEYS */;
INSERT INTO `alarm` VALUES (1,1,'critical','AL-1','device:503',NULL,NULL,'UAV-003 离线超时（3 小时未心跳）','open',NULL,NULL,'2026-09-10 19:55:23.000'),(2,1,'warning','AL-7','mission:1004',NULL,NULL,'航线 NW-RZ-1 禁飞区边缘接近','acknowledged',NULL,NULL,'2026-09-10 20:55:23.000'),(3,1,'warning','AL-6','job:3101',NULL,NULL,'生产任务重试 1 次','acknowledged','admin','2026-10-11 13:23:11.827','2026-09-10 21:50:23.000');
/*!40000 ALTER TABLE `alarm` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `algo_deploy_target`
--

DROP TABLE IF EXISTS `algo_deploy_target`;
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

--
-- Dumping data for table `algo_deploy_target`
--

LOCK TABLES `algo_deploy_target` WRITE;
/*!40000 ALTER TABLE `algo_deploy_target` DISABLE KEYS */;
/*!40000 ALTER TABLE `algo_deploy_target` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `algo_field_test`
--

DROP TABLE IF EXISTS `algo_field_test`;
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

--
-- Dumping data for table `algo_field_test`
--

LOCK TABLES `algo_field_test` WRITE;
/*!40000 ALTER TABLE `algo_field_test` DISABLE KEYS */;
/*!40000 ALTER TABLE `algo_field_test` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `algo_fusion_config`
--

DROP TABLE IF EXISTS `algo_fusion_config`;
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

--
-- Dumping data for table `algo_fusion_config`
--

LOCK TABLES `algo_fusion_config` WRITE;
/*!40000 ALTER TABLE `algo_fusion_config` DISABLE KEYS */;
/*!40000 ALTER TABLE `algo_fusion_config` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `algo_library`
--

DROP TABLE IF EXISTS `algo_library`;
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
) ENGINE=InnoDB AUTO_INCREMENT=8 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='ç®—æ³•æ¨¡å—åº“';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `algo_library`
--

LOCK TABLES `algo_library` WRITE;
/*!40000 ALTER TABLE `algo_library` DISABLE KEYS */;
INSERT INTO `algo_library` VALUES (1,1,'MAG-DENOISE','磁噪声抑制','preprocess','v2.1.0','ACTIVE','python',NULL,'基于小波与自适应滤波的磁测数据去噪','2026-10-11 17:02:43.149','2026-10-11 17:02:43.149'),(2,1,'MAG-DRIFT','磁漂移校正','preprocess','v2.0.3','ACTIVE','python',NULL,'长时漂移趋势拟合与补偿','2026-10-11 17:02:43.149','2026-10-11 17:02:43.149'),(3,1,'MAG-COMP','三分量补偿','compensate','v1.8.2','ACTIVE','python',NULL,'载体磁干扰三分量软铁/硬铁补偿','2026-10-11 17:02:43.149','2026-10-11 17:02:43.149'),(4,1,'MAG-GRID','网格化插值','grid','v3.2.0','ACTIVE','python',NULL,'克里金/最小曲率网格化与成图','2026-10-11 17:02:43.149','2026-10-11 17:02:43.149'),(5,1,'MAG-RTP','化极处理','transform','v1.5.0','ACTIVE','python',NULL,'磁异常化极与延拓','2026-10-11 17:02:43.149','2026-10-11 17:02:43.149'),(6,1,'MAG-QC','磁图质检','quality','v2.4.1','ACTIVE','python',NULL,'点云质量、坏点率与残差评估','2026-10-11 17:02:43.149','2026-10-11 17:02:43.149'),(7,1,'NAV-FUSION','组合导航融合','fusion','v1.9.0','ACTIVE','cpp',NULL,'GNSS/INS/磁组合导航数据融合','2026-10-11 17:02:43.149','2026-10-11 17:02:43.149');
/*!40000 ALTER TABLE `algo_library` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `algo_scenario`
--

DROP TABLE IF EXISTS `algo_scenario`;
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

--
-- Dumping data for table `algo_scenario`
--

LOCK TABLES `algo_scenario` WRITE;
/*!40000 ALTER TABLE `algo_scenario` DISABLE KEYS */;
/*!40000 ALTER TABLE `algo_scenario` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `algo_sim_env`
--

DROP TABLE IF EXISTS `algo_sim_env`;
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

--
-- Dumping data for table `algo_sim_env`
--

LOCK TABLES `algo_sim_env` WRITE;
/*!40000 ALTER TABLE `algo_sim_env` DISABLE KEYS */;
/*!40000 ALTER TABLE `algo_sim_env` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `algo_task`
--

DROP TABLE IF EXISTS `algo_task`;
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
  CONSTRAINT `fk_at_job` FOREIGN KEY (`prod_job_id`) REFERENCES `prod_job` (`id`),
  CONSTRAINT `fk_at_mission` FOREIGN KEY (`mission_id`) REFERENCES `mission` (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=7 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='算法任务';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `algo_task`
--

LOCK TABLES `algo_task` WRITE;
/*!40000 ALTER TABLE `algo_task` DISABLE KEYS */;
INSERT INTO `algo_task` VALUES (1,1,'MAG-DRIFT',3102,1001,NULL,3,'SUCCEEDED',100,8,8,'mag/algo/drift/MAP-2026-0312.json',NULL,0,NULL,'admin','2026-09-08 21:55:23.000','2026-09-08 22:10:11.000'),(2,1,'MAG-DENOISE',3106,1002,NULL,3,'RUNNING',45,12,5,'mag/algo/denoise/MAP-2026-0313.partial',NULL,0,NULL,'zhaoalgo','2026-09-10 17:31:42.000','2026-09-10 22:01:42.000'),(3,1,'MAG-COMP',3106,1002,NULL,2,'RETRYING',30,6,2,NULL,NULL,2,'分片 shard-03 内存超限已重试','zhaoalgo','2026-09-10 18:05:00.000','2026-09-10 22:05:00.000'),(4,1,'MAG-GRID',3104,1003,NULL,3,'PENDING',0,10,0,NULL,NULL,0,NULL,'admin','2026-09-10 20:31:42.000','2026-09-10 20:31:42.000'),(5,1,'MAG-QC',3102,1001,NULL,4,'SUCCEEDED',100,4,4,'mag/qc/MAP-2026-0312.json',NULL,0,NULL,'lishen','2026-09-09 09:15:00.000','2026-09-09 09:40:22.000'),(6,1,'MAG-RTP',3103,1001,NULL,3,'FAILED',60,8,4,NULL,NULL,1,'输入磁图分辨率不足，化极失败','zhaoalgo','2026-09-06 14:20:00.000','2026-09-06 15:02:31.000');
/*!40000 ALTER TABLE `algo_task` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `algo_task_shard`
--

DROP TABLE IF EXISTS `algo_task_shard`;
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
) ENGINE=InnoDB AUTO_INCREMENT=11 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='算法分片';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `algo_task_shard`
--

LOCK TABLES `algo_task_shard` WRITE;
/*!40000 ALTER TABLE `algo_task_shard` DISABLE KEYS */;
INSERT INTO `algo_task_shard` VALUES (1,1,1,'shard-01','DONE','mag/raw/MAP-2026-0312/01.bin','mag/algo/drift/01.json',0),(2,1,1,'shard-02','DONE','mag/raw/MAP-2026-0312/02.bin','mag/algo/drift/02.json',0),(3,1,2,'shard-01','DONE','mag/raw/MAP-2026-0313/01.bin','mag/algo/denoise/01.json',0),(4,1,2,'shard-02','DONE','mag/raw/MAP-2026-0313/02.bin','mag/algo/denoise/02.json',0),(5,1,2,'shard-03','RUNNING','mag/raw/MAP-2026-0313/03.bin',NULL,0),(6,1,2,'shard-04','PENDING','mag/raw/MAP-2026-0313/04.bin',NULL,0),(7,1,3,'shard-01','DONE','mag/raw/MAP-2026-0313/01.bin','mag/algo/comp/01.json',0),(8,1,3,'shard-02','DONE','mag/raw/MAP-2026-0313/02.bin','mag/algo/comp/02.json',0),(9,1,3,'shard-03','RETRYING','mag/raw/MAP-2026-0313/03.bin',NULL,2),(10,1,5,'shard-01','DONE','mag/algo/grid/MAP-2026-0312.grd','mag/qc/01.json',0);
/*!40000 ALTER TABLE `algo_task_shard` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `api_endpoint`
--

DROP TABLE IF EXISTS `api_endpoint`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `api_endpoint` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `tenant_id` bigint unsigned NOT NULL DEFAULT '1',
  `ep_code` varchar(128) NOT NULL,
  `ep_type` varchar(16) NOT NULL COMMENT 'rest/grpc/mqtt',
  `service_name` varchar(128) DEFAULT NULL,
  `method` varchar(64) DEFAULT NULL,
  `proto` varchar(128) DEFAULT NULL,
  `topic` varchar(255) DEFAULT NULL,
  `mqtt_dir` varchar(8) DEFAULT NULL COMMENT 'in/out/both',
  `qos` tinyint DEFAULT NULL,
  `version` varchar(32) DEFAULT NULL,
  `status` varchar(16) NOT NULL DEFAULT 'ok' COMMENT 'ok/mock/disabled',
  `remark` varchar(255) DEFAULT NULL,
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_ap_ep` (`ep_code`,`ep_type`),
  KEY `idx_api_endpoint_tenant` (`tenant_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='æŽ¥å£å°è´¦';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `api_endpoint`
--

LOCK TABLES `api_endpoint` WRITE;
/*!40000 ALTER TABLE `api_endpoint` DISABLE KEYS */;
/*!40000 ALTER TABLE `api_endpoint` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `audit_log`
--

DROP TABLE IF EXISTS `audit_log`;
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
) ENGINE=InnoDB AUTO_INCREMENT=57 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='操作审计(哈希链)';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `audit_log`
--

LOCK TABLES `audit_log` WRITE;
/*!40000 ALTER TABLE `audit_log` DISABLE KEYS */;
INSERT INTO `audit_log` VALUES (29,1,'zhanggui','mission','mission.create','mission:1003','{\"name\": \"华东区域复测任务\"}',NULL,NULL,'2026-09-10 18:55:23.000',NULL,NULL),(30,1,'lishen','mission','mission.review','mission:1003','{\"action\": \"approve\"}',NULL,NULL,'2026-09-10 19:55:23.000',NULL,NULL),(31,1,'admin','system','menu.update','sys_menu:1772000000000012001','{\"menu\": \"地磁平台\"}',NULL,NULL,'2026-09-10 21:55:23.000',NULL,NULL),(32,1,'e2e',NULL,'e2e.append','e2e:alarm','{\"tag\": \"e2e\"}',NULL,NULL,'2026-10-08 19:38:50.950',NULL,'7e8db5b2c6c3109bc89d0fdde05952ee9412740ee4817f0f459ce71130a2a593'),(33,1,'admin','alarm','alarm.create','alarm:5','{\"title\": \"告警\"}','127.0.0.1','Python-urllib/3.12','2026-10-08 19:38:51.002','7e8db5b2c6c3109bc89d0fdde05952ee9412740ee4817f0f459ce71130a2a593','a1ee6065601703d5bc90785c7bed9e21322c17ba31f0c26aac2c9dbd7d13a387'),(34,1,'admin','alarm','alarm.update','alarm:5','{\"title\": \"告警\"}','127.0.0.1','Python-urllib/3.12','2026-10-08 19:38:51.128','a1ee6065601703d5bc90785c7bed9e21322c17ba31f0c26aac2c9dbd7d13a387','df2f66e4eeef5442d92a5dbea1ec2e05ea5f9bd39d61a6f06ca0106b1f5fc278'),(35,1,'admin','alarm','alarm.update','alarm:5','{\"title\": \"告警确认\"}','127.0.0.1','Python-urllib/3.12','2026-10-08 19:38:51.174','df2f66e4eeef5442d92a5dbea1ec2e05ea5f9bd39d61a6f06ca0106b1f5fc278','420827f0efdbb2b6691cebecdff7d05df65d4908ecc63138bd5d49775b9ba732'),(36,1,'admin','alarm','alarm.update','alarm:5','{\"title\": \"告警指派\"}','127.0.0.1','Python-urllib/3.12','2026-10-08 19:38:51.222','420827f0efdbb2b6691cebecdff7d05df65d4908ecc63138bd5d49775b9ba732','452252101cc35f6cfe04d5d3417dd8a7d1b804a55b55d714a9f5c4d7361cc755'),(37,1,'admin','alarm','alarm.update','alarm:5','{\"title\": \"告警指派\"}','127.0.0.1','Python-urllib/3.12','2026-10-08 19:38:51.255','452252101cc35f6cfe04d5d3417dd8a7d1b804a55b55d714a9f5c4d7361cc755','b0f615614b940d77d122efb20bf6a4304d9849a72c3abaf98c026c8ec98c1fd5'),(38,1,'e2e',NULL,'e2e.append','e2e:alarm','{\"tag\": \"e2e\"}',NULL,NULL,'2026-10-08 19:38:51.308','b0f615614b940d77d122efb20bf6a4304d9849a72c3abaf98c026c8ec98c1fd5','6c4c7ccba99da210c4bb9e38a37bc819fdd68d8f53bb85f42ed7d382e4b7459c'),(39,1,'admin','alarm','alarm.delete','alarm:5','{\"title\": \"告警\"}','127.0.0.1','Python-urllib/3.12','2026-10-08 19:38:51.345','6c4c7ccba99da210c4bb9e38a37bc819fdd68d8f53bb85f42ed7d382e4b7459c','ea6ed3d54f1566a66f8c6f856335acf060663c6d29a764981654603c00b033b5'),(40,1,'e2e',NULL,'e2e.append','e2e:alarm','{\"tag\": \"e2e\"}',NULL,NULL,'2026-10-08 19:40:36.248','ea6ed3d54f1566a66f8c6f856335acf060663c6d29a764981654603c00b033b5','495611497a6c13624cce6446c8ba207eea3ee9475d3f246ff4f10c94f9ac6922'),(41,1,'admin','alarm','alarm.create','alarm:7','{\"title\": \"告警\"}','127.0.0.1','Python-urllib/3.12','2026-10-08 19:40:36.292','495611497a6c13624cce6446c8ba207eea3ee9475d3f246ff4f10c94f9ac6922','56e93c0a01d1a03cb84d99984bf47359bbd9c6e725541775633a34ff5b474dcb'),(42,1,'admin','alarm','alarm.update','alarm:7','{\"title\": \"告警\"}','127.0.0.1','Python-urllib/3.12','2026-10-08 19:40:36.401','56e93c0a01d1a03cb84d99984bf47359bbd9c6e725541775633a34ff5b474dcb','2c95a5eec4d663fb9252452801d1879ef7bb4f75c69c88eb3f178855f8ac1490'),(43,1,'admin','alarm','alarm.update','alarm:7','{\"title\": \"告警确认\"}','127.0.0.1','Python-urllib/3.12','2026-10-08 19:40:36.445','2c95a5eec4d663fb9252452801d1879ef7bb4f75c69c88eb3f178855f8ac1490','9e6823c5436ddb80d0ca6005e4969b5ffe21515331ec07e4d5cae04d92588e7a'),(44,1,'admin','alarm','alarm.update','alarm:7','{\"title\": \"告警指派\"}','127.0.0.1','Python-urllib/3.12','2026-10-08 19:40:36.475','9e6823c5436ddb80d0ca6005e4969b5ffe21515331ec07e4d5cae04d92588e7a','ff10d440c97a71928ca7db956eb6bbe5cb027f16e286efe2d89973489754a34a'),(45,1,'admin','alarm','alarm.update','alarm:7','{\"title\": \"告警指派\"}','127.0.0.1','Python-urllib/3.12','2026-10-08 19:40:36.506','ff10d440c97a71928ca7db956eb6bbe5cb027f16e286efe2d89973489754a34a','d9ce93ed3ace90d5b387d62fa814ae8189006132c2082ead924c90e9eb4a1868'),(46,1,'e2e',NULL,'e2e.append','e2e:alarm','{\"tag\": \"e2e\"}',NULL,NULL,'2026-10-08 19:40:36.535','d9ce93ed3ace90d5b387d62fa814ae8189006132c2082ead924c90e9eb4a1868','52a18773a5522d1e44ce351b8977f2571a0ad630183588c9c69914500eec94fc'),(47,1,'admin','alarm','alarm.delete','alarm:7','{\"title\": \"告警\"}','127.0.0.1','Python-urllib/3.12','2026-10-08 19:40:36.565','52a18773a5522d1e44ce351b8977f2571a0ad630183588c9c69914500eec94fc','26c5d212996893e088fa881b28ca9e64e405c4a7e2946ef4ea470ca78953efbe'),(48,1,'e2e',NULL,'e2e.append','e2e:alarm','{\"tag\": \"e2e\"}',NULL,NULL,'2026-10-08 19:47:03.031','26c5d212996893e088fa881b28ca9e64e405c4a7e2946ef4ea470ca78953efbe','4fb73a321b3c4c1374dabfcf7b0d44d86be974bd257ba817581ea7f823b50251'),(49,1,'admin','alarm','alarm.create','alarm:9','{\"title\": \"告警\"}','127.0.0.1','Python-urllib/3.12','2026-10-08 19:47:03.064','4fb73a321b3c4c1374dabfcf7b0d44d86be974bd257ba817581ea7f823b50251','622333e7a5256cb0ac441ad22783672acdb3af966649d8b8f36522b7fdf2cac8'),(50,1,'admin','alarm','alarm.update','alarm:9','{\"title\": \"告警\"}','127.0.0.1','Python-urllib/3.12','2026-10-08 19:47:03.156','622333e7a5256cb0ac441ad22783672acdb3af966649d8b8f36522b7fdf2cac8','0900c5f4545d8d2a84b78da820419f5bb9cc506bec305f47d0e9a96ae7742486'),(51,1,'admin','alarm','alarm.update','alarm:9','{\"title\": \"告警确认\"}','127.0.0.1','Python-urllib/3.12','2026-10-08 19:47:03.205','0900c5f4545d8d2a84b78da820419f5bb9cc506bec305f47d0e9a96ae7742486','7e525ba2a9a83b7b3e81e9eada06307559333d1dd4d70b8c40869d1df17123e5'),(52,1,'admin','alarm','alarm.update','alarm:9','{\"title\": \"告警指派\"}','127.0.0.1','Python-urllib/3.12','2026-10-08 19:47:03.234','7e525ba2a9a83b7b3e81e9eada06307559333d1dd4d70b8c40869d1df17123e5','1fd8e93c90522f621e801c6179e411be198256787fde7a2fc09f627764461bf2'),(53,1,'admin','alarm','alarm.update','alarm:9','{\"title\": \"告警指派\"}','127.0.0.1','Python-urllib/3.12','2026-10-08 19:47:03.266','1fd8e93c90522f621e801c6179e411be198256787fde7a2fc09f627764461bf2','1e717fde8fad977ac90b9b6791515d4ebbbdb630426e5535df421ab80e0fa640'),(54,1,'e2e',NULL,'e2e.append','e2e:alarm','{\"tag\": \"e2e\"}',NULL,NULL,'2026-10-08 19:47:03.282','1e717fde8fad977ac90b9b6791515d4ebbbdb630426e5535df421ab80e0fa640','9d0b665adf2ee9ce47375a82251606d7c8ef20fb73e94e306d1b2c7ff27046d9'),(55,1,'admin','alarm','alarm.delete','alarm:9','{\"title\": \"告警\"}','127.0.0.1','Python-urllib/3.12','2026-10-08 19:47:03.310','9d0b665adf2ee9ce47375a82251606d7c8ef20fb73e94e306d1b2c7ff27046d9','ca233fb2e44cc3374d471391795498f5459eb49fc74784b3f06de1009be106a6'),(56,1,'admin','alarm','alarm.update','alarm:3','{\"title\": \"告警确认\"}','172.17.0.1','Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/133.0.0.0 Safari/537.36','2026-10-11 13:23:11.836','ca233fb2e44cc3374d471391795498f5459eb49fc74784b3f06de1009be106a6','1403745e8d27d36ec07cc0dd63b658886951c2bc62dd9e4f7c134bb3df39a27d');
/*!40000 ALTER TABLE `audit_log` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `calib_coeff`
--

DROP TABLE IF EXISTS `calib_coeff`;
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
  KEY `idx_calib_coeff_tenant` (`tenant_id`),
  CONSTRAINT `fk_cc_device` FOREIGN KEY (`device_id`) REFERENCES `device` (`id`),
  CONSTRAINT `fk_cc_mission` FOREIGN KEY (`mission_id`) REFERENCES `mission` (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=4106 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='è½½ä½“ç£æ ‡å®šç³»æ•° SM-5';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `calib_coeff`
--

LOCK TABLES `calib_coeff` WRITE;
/*!40000 ALTER TABLE `calib_coeff` DISABLE KEYS */;
INSERT INTO `calib_coeff` VALUES (4101,1,503,'CAL-v1.0.20260801','ACTIVE','multi_heading','{\"scale\": {\"sx\": 1.002, \"sy\": 0.998, \"sz\": 1.001}, \"offset\": {\"ox\": 12.3, \"oy\": -8.1, \"oz\": 5.6}}',28.00,45.00,'2026-08-01 00:00:00.000','2026-12-01 00:00:00.000',1005,1,'zhaoalgo','2026-08-01 22:31:42.000',NULL,'zhaoalgo','2026-08-01 22:31:42.000','2026-08-01 22:31:42.000'),(4102,1,501,'CAL-v1.0.20260715','ACTIVE','yaw_spin','{\"scale\": {\"sx\": 1.001, \"sy\": 0.999, \"sz\": 1.002}, \"offset\": {\"ox\": 5.6, \"oy\": 3.2, \"oz\": -4.1}}',35.00,48.00,'2026-07-15 00:00:00.000','2026-11-15 00:00:00.000',1005,1,'zhaoalgo','2026-07-15 22:31:42.000',NULL,'zhaoalgo','2026-07-15 22:31:42.000','2026-07-15 22:31:42.000'),(4103,1,505,'CAL-v0.9.20260510','DEPRECATED',NULL,NULL,NULL,NULL,NULL,'2026-08-01 00:00:00.000',NULL,1,'zhaoalgo','2026-07-02 22:31:42.000',NULL,'zhaoalgo','2026-07-02 22:31:42.000','2026-07-02 22:31:42.000'),(4104,1,509,'CAL-v1.0.20260620','ACTIVE','multi_heading','{\"scale\": {\"sx\": 0, \"sy\": 0, \"sz\": 0}, \"offset\": {\"ox\": 2.1, \"oy\": 5.4, \"oz\": -0.9}}',31.00,42.00,'2026-06-20 00:00:00.000','2026-10-20 00:00:00.000',1005,1,'zhaoalgo','2026-06-20 22:31:42.000',NULL,'zhaoalgo','2026-06-20 22:31:42.000','2026-06-20 22:31:42.000'),(4105,1,503,'CAL-v0.9.20260301','SUPERSEDED','multi_heading','{\"scale\": {\"sx\": 2, \"sy\": 1, \"sz\": 0}, \"offset\": {\"ox\": 30.1, \"oy\": 12.4, \"oz\": 8.8}}',52.00,78.00,'2026-03-01 00:00:00.000','2026-06-01 00:00:00.000',1005,1,'zhaoalgo','2026-06-02 22:31:42.000',NULL,'zhaoalgo','2026-06-02 22:31:42.000','2026-06-02 22:31:42.000');
/*!40000 ALTER TABLE `calib_coeff` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `data_catalog`
--

DROP TABLE IF EXISTS `data_catalog`;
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

--
-- Dumping data for table `data_catalog`
--

LOCK TABLES `data_catalog` WRITE;
/*!40000 ALTER TABLE `data_catalog` DISABLE KEYS */;
INSERT INTO `data_catalog` VALUES ('D-88001','地磁原始',1001,501,'2026-09-08 08:15:23.000','128MB','OK'),('D-88002','IMU',1001,501,'2026-09-08 08:15:23.000','32MB','OK'),('D-88003','GNSS',1001,501,'2026-09-08 08:15:23.000','4MB','OK'),('D-88004','视觉图像',1001,501,'2026-09-08 08:16:01.000','256MB','OK'),('D-88005','地磁原始',1001,501,'2026-09-08 08:30:00.000','130MB','OK'),('D-88006','导航结果',1004,503,'2026-09-08 09:00:12.000','2MB','OK'),('D-88401','地磁原始',1006,501,'2026-09-08 08:00:05.000','145MB','OK'),('D-88402','IMU',1006,501,'2026-09-08 08:00:05.000','38MB','OK'),('D-88403','GNSS',1006,501,'2026-09-08 08:00:05.000','5MB','OK');
/*!40000 ALTER TABLE `data_catalog` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `data_source`
--

DROP TABLE IF EXISTS `data_source`;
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
  KEY `idx_data_source_tenant` (`tenant_id`),
  CONSTRAINT `fk_ds_device` FOREIGN KEY (`device_id`) REFERENCES `device` (`id`),
  CONSTRAINT `fk_ds_mission` FOREIGN KEY (`task_id`) REFERENCES `mission` (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=7013 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='数据源台账';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `data_source`
--

LOCK TABLES `data_source` WRITE;
/*!40000 ALTER TABLE `data_source` DISABLE KEYS */;
INSERT INTO `data_source` VALUES (7001,1,'无人机磁测终端 A-01 采集包','terminal',501,1001,'BATCH-2026-10-A01',184320,472891392,'READY','2026-10-01 09:12:00.000'),(7002,1,'无人机磁测终端 A-02 采集包','terminal',502,1002,'BATCH-2026-10-A02',176512,451276800,'READY','2026-10-01 11:40:00.000'),(7003,1,'地面磁力仪 B-07 手工导出','manual',503,1003,'BATCH-2026-10-B07',42180,107520000,'READY','2026-10-02 08:25:00.000'),(7004,1,'地磁台站联网实时流','external',NULL,1004,'BATCH-2026-10-STATION',998240,2555000832,'INGESTING','2026-10-02 14:03:00.000'),(7005,1,'无人机磁测终端 A-03 采集包','terminal',504,1005,'BATCH-2026-10-A03',168901,432128000,'READY','2026-10-03 07:56:00.000'),(7006,1,'历史归档磁图 2025Q4 补录','manual',NULL,1006,'BATCH-2025-Q4-REPLAY',1354000,3466854400,'READY','2026-10-03 16:30:00.000'),(7007,1,'第三方测绘院交换数据','external',NULL,1009,'BATCH-2026-10-EXT01',220150,563544064,'READY','2026-10-04 10:15:00.000'),(7008,1,'无人机磁测终端 A-04 采集包','terminal',505,1001,'BATCH-2026-10-A04',191233,489426944,'INGESTING','2026-10-04 13:48:00.000'),(7009,1,'标定场采集记录','manual',506,1002,'BATCH-2026-10-CAL',12480,31948800,'READY','2026-10-05 09:05:00.000'),(7010,1,'机载磁梯度仪 C-02 采集包','terminal',507,1003,'BATCH-2026-10-C02',205760,526721024,'ERROR','2026-10-05 15:22:00.000'),(7011,1,'海外项目交换数据（脱敏）','external',NULL,1004,'BATCH-2026-10-OVS',87220,223297536,'DISABLED','2026-10-06 11:11:00.000'),(7012,1,'无人机磁测终端 A-05 采集包','terminal',508,1005,'BATCH-2026-10-A05',156042,399441920,'READY','2026-10-06 17:40:00.000');
/*!40000 ALTER TABLE `data_source` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `device`
--

DROP TABLE IF EXISTS `device`;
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
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_device_sn` (`sn`),
  KEY `idx_device_online` (`online_status`),
  KEY `idx_device_tenant` (`tenant_id`)
) ENGINE=InnoDB AUTO_INCREMENT=521 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='终端设备 SM-2(8态)';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `device`
--

LOCK TABLES `device` WRITE;
/*!40000 ALTER TABLE `device` DISABLE KEYS */;
INSERT INTO `device` VALUES (501,1,'UAV-001','MagUAV-X10','HW-1.2','FW-2.3.1','MAG-v2.3',NULL,NULL,'ONLINE',82.0,96,'2026-09-10 21:55:18.000',NULL,'active','2026-09-10 21:55:23.041','2026-09-10 21:55:23.041'),(502,1,'UAV-002','MagUAV-X10','HW-1.2','FW-2.3.1','MAG-v2.3',NULL,NULL,'BUSY',65.0,88,'2026-09-10 21:55:20.000',NULL,'active','2026-09-10 21:55:23.041','2026-09-10 21:55:23.041'),(503,1,'UAV-003','MagUAV-Lite','HW-1.0','1.9.0','MAG-v2.2',NULL,NULL,'ONLINE',12.0,NULL,'2026-09-10 18:55:23.000',NULL,'active','2026-09-10 21:55:23.041','2026-10-08 19:11:22.264'),(504,1,'UAV-004','MagUAV-X10','HW-1.3','FW-2.4.0','MAG-v2.4',NULL,NULL,'FAULT',40.0,70,'2026-09-10 21:54:43.000',NULL,'active','2026-09-10 21:55:23.041','2026-09-10 21:55:23.041'),(505,1,'UAV-005','MagUAV-Lite','HW-1.0','FW-2.2.0','MAG-v2.3',NULL,NULL,'ONLINE',78.0,92,'2026-09-10 22:30:14.000',NULL,'active','2026-09-10 22:30:22.045','2026-09-10 22:30:22.045'),(506,1,'UAV-006','MagUAV-X10','HW-1.3','FW-2.4.0','MAG-v1.5',NULL,NULL,'ONLINE',90.0,99,'2026-09-10 22:30:20.000',NULL,'active','2026-09-10 22:30:22.045','2026-09-10 22:30:22.045'),(507,1,'UAV-007','MagUAV-X10','HW-1.2','FW-1.8.0','MAG-v1.8',NULL,NULL,'OFFLINE',6.0,NULL,'2026-09-09 20:30:22.000',NULL,'active','2026-09-10 22:30:22.045','2026-09-10 22:30:22.045'),(508,1,'UAV-008','MagUAV-X10','HW-1.3','FW-2.4.0','MAG-v2.3',NULL,NULL,'BUSY',71.0,85,'2026-09-10 22:30:18.000',NULL,'active','2026-09-10 22:30:22.045','2026-09-10 22:30:22.045'),(509,1,'UAV-009','MagUAV-X10','HW-1.2','FW-2.0.0','MAG-v2.1',NULL,NULL,'ONLINE',66.0,90,'2026-09-10 22:30:12.000',NULL,'active','2026-09-10 22:30:22.045','2026-09-10 22:30:22.045'),(510,1,'UAV-010','MagUAV-Lite','HW-1.1','FW-2.5.0-beta1','MAG-v2.3',NULL,NULL,'UPDATING',100.0,80,'2026-09-10 22:29:22.000',NULL,'active','2026-09-10 22:30:22.045','2026-09-10 22:30:22.045'),(511,1,'UAV-011','MagUAV-X10','HW-1.2','FW-2.1.0','MAG-v1.5',NULL,NULL,'FAULT',33.0,55,'2026-09-10 22:15:22.000',NULL,'active','2026-09-10 22:30:22.045','2026-09-10 22:30:22.045'),(513,1,'UAV-014','DJI-M300',NULL,NULL,NULL,NULL,NULL,'REGISTERED',NULL,NULL,NULL,NULL,'active','2026-09-11 09:52:42.623','2026-09-11 09:52:42.623');
/*!40000 ALTER TABLE `device` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `device_cert`
--

DROP TABLE IF EXISTS `device_cert`;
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
) ENGINE=InnoDB AUTO_INCREMENT=5107 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='设备证书';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `device_cert`
--

LOCK TABLES `device_cert` WRITE;
/*!40000 ALTER TABLE `device_cert` DISABLE KEYS */;
INSERT INTO `device_cert` VALUES (5101,1,501,'CERT-001','-----BEGIN CERTIFICATE-----\nMIIBZzCCARACFA==\n-----END CERTIFICATE-----','2026-03-01 00:00:00.000','2027-03-01 00:00:00.000','valid',NULL,NULL,'2026-03-01 07:40:24.000'),(5102,1,503,'CERT-003',NULL,'2026-01-15 00:00:00.000','2027-01-15 00:00:00.000','valid',NULL,NULL,'2026-01-14 07:40:24.000'),(5103,1,505,'CERT-005',NULL,'2026-06-01 00:00:00.000','2027-06-01 00:00:00.000','valid',NULL,NULL,'2026-06-01 07:40:24.000'),(5104,1,507,'CERT-007',NULL,'2025-12-01 00:00:00.000','2026-12-01 00:00:00.000','valid',NULL,NULL,'2025-12-01 07:40:24.000'),(5105,1,509,'CERT-009',NULL,'2026-03-01 00:00:00.000','2027-03-01 00:00:00.000','valid',NULL,NULL,'2026-03-01 07:40:24.000');
/*!40000 ALTER TABLE `device_cert` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `device_group`
--

DROP TABLE IF EXISTS `device_group`;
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
) ENGINE=InnoDB AUTO_INCREMENT=909 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='è®¾å¤‡åˆ†ç»„';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `device_group`
--

LOCK TABLES `device_group` WRITE;
/*!40000 ALTER TABLE `device_group` DISABLE KEYS */;
INSERT INTO `device_group` VALUES (901,1,'华东试验场-A组','建图主力','zhanggui','2026-07-13 07:40:24.000'),(902,1,'GNSS测试组','拒止导航测试','zhanggui','2026-07-28 07:40:24.000'),(903,1,'待升级组','固件 v1.8.0 以下','admin','2026-08-12 07:40:24.000');
/*!40000 ALTER TABLE `device_group` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `device_group_member`
--

DROP TABLE IF EXISTS `device_group_member`;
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

--
-- Dumping data for table `device_group_member`
--

LOCK TABLES `device_group_member` WRITE;
/*!40000 ALTER TABLE `device_group_member` DISABLE KEYS */;
INSERT INTO `device_group_member` VALUES (901,501,1),(901,505,1),(902,503,1),(903,507,1),(903,509,1);
/*!40000 ALTER TABLE `device_group_member` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `device_param`
--

DROP TABLE IF EXISTS `device_param`;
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

--
-- Dumping data for table `device_param`
--

LOCK TABLES `device_param` WRITE;
/*!40000 ALTER TABLE `device_param` DISABLE KEYS */;
/*!40000 ALTER TABLE `device_param` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `device_version`
--

DROP TABLE IF EXISTS `device_version`;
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

--
-- Dumping data for table `device_version`
--

LOCK TABLES `device_version` WRITE;
/*!40000 ALTER TABLE `device_version` DISABLE KEYS */;
/*!40000 ALTER TABLE `device_version` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `flow_category`
--

DROP TABLE IF EXISTS `flow_category`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `flow_category` (
  `category_id` bigint NOT NULL COMMENT '流程分类ID',
  `parent_id` bigint DEFAULT '0' COMMENT '父流程分类id',
  `ancestors` varchar(500) COLLATE utf8mb4_general_ci DEFAULT '' COMMENT '祖级列表',
  `category_name` varchar(30) COLLATE utf8mb4_general_ci NOT NULL COMMENT '流程分类名称',
  `order_num` int DEFAULT '0' COMMENT '显示顺序',
  `del_flag` char(1) COLLATE utf8mb4_general_ci DEFAULT '0' COMMENT '删除标志（0代表存在 1代表删除）',
  `create_dept` bigint DEFAULT NULL COMMENT '创建部门',
  `create_by` bigint DEFAULT NULL COMMENT '创建者',
  `create_time` datetime DEFAULT NULL COMMENT '创建时间',
  `update_by` bigint DEFAULT NULL COMMENT '更新者',
  `update_time` datetime DEFAULT NULL COMMENT '更新时间',
  PRIMARY KEY (`category_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='流程分类';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `flow_category`
--

LOCK TABLES `flow_category` WRITE;
/*!40000 ALTER TABLE `flow_category` DISABLE KEYS */;
INSERT INTO `flow_category` VALUES (1762300000000000100,0,'0','OA审批',0,'0',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL),(1762300000000000101,1762300000000000100,'0,1762300000000000100','假勤管理',0,'0',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL),(1762300000000000102,1762300000000000100,'0,1762300000000000100','人事管理',1,'0',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL),(1762300000000000103,1762300000000000101,'0,1762300000000000100,1762300000000000101','请假',0,'0',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL),(1762300000000000104,1762300000000000101,'0,1762300000000000100,1762300000000000101','出差',1,'0',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL),(1762300000000000105,1762300000000000101,'0,1762300000000000100,1762300000000000101','加班',2,'0',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL),(1762300000000000106,1762300000000000101,'0,1762300000000000100,1762300000000000101','换班',3,'0',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL),(1762300000000000107,1762300000000000101,'0,1762300000000000100,1762300000000000101','外出',4,'0',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL),(1762300000000000108,1762300000000000102,'0,1762300000000000100,1762300000000000102','转正',1,'0',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL),(1762300000000000109,1762300000000000102,'0,1762300000000000100,1762300000000000102','离职',2,'0',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL);
/*!40000 ALTER TABLE `flow_category` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `flow_definition`
--

DROP TABLE IF EXISTS `flow_definition`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `flow_definition` (
  `id` bigint NOT NULL COMMENT '主键id',
  `flow_code` varchar(40) COLLATE utf8mb4_general_ci NOT NULL COMMENT '流程编码',
  `flow_name` varchar(100) COLLATE utf8mb4_general_ci NOT NULL COMMENT '流程名称',
  `model_value` varchar(40) COLLATE utf8mb4_general_ci NOT NULL DEFAULT 'CLASSICS' COMMENT '设计器模型（CLASSICS经典模型 MIMIC仿钉钉模型）',
  `category` varchar(100) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '流程类别',
  `version` varchar(20) COLLATE utf8mb4_general_ci NOT NULL COMMENT '流程版本',
  `is_publish` tinyint(1) NOT NULL DEFAULT '0' COMMENT '是否发布（0未发布 1已发布 9失效）',
  `form_custom` char(1) COLLATE utf8mb4_general_ci DEFAULT 'N' COMMENT '审批表单是否自定义（Y是 N否）',
  `form_path` varchar(100) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '审批表单路径',
  `activity_status` tinyint(1) NOT NULL DEFAULT '1' COMMENT '流程激活状态（0挂起 1激活）',
  `listener_type` varchar(100) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '监听器类型',
  `listener_path` varchar(400) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '监听器路径',
  `ext` varchar(500) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '业务详情 存业务表对象json字符串',
  `create_time` datetime DEFAULT NULL COMMENT '创建时间',
  `create_by` varchar(64) COLLATE utf8mb4_general_ci DEFAULT '' COMMENT '创建人',
  `update_time` datetime DEFAULT NULL COMMENT '更新时间',
  `update_by` varchar(64) COLLATE utf8mb4_general_ci DEFAULT '' COMMENT '更新人',
  `del_flag` char(1) COLLATE utf8mb4_general_ci DEFAULT '0' COMMENT '删除标志',
  `tenant_id` varchar(40) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '租户id',
  PRIMARY KEY (`id`) USING BTREE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='流程定义表';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `flow_definition`
--

LOCK TABLES `flow_definition` WRITE;
/*!40000 ALTER TABLE `flow_definition` DISABLE KEYS */;
/*!40000 ALTER TABLE `flow_definition` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `flow_his_task`
--

DROP TABLE IF EXISTS `flow_his_task`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `flow_his_task` (
  `id` bigint NOT NULL COMMENT '主键id',
  `definition_id` bigint NOT NULL COMMENT '对应flow_definition表的id',
  `instance_id` bigint NOT NULL COMMENT '对应flow_instance表的id',
  `task_id` bigint NOT NULL COMMENT '对应flow_task表的id',
  `node_code` varchar(100) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '开始节点编码',
  `node_name` varchar(100) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '开始节点名称',
  `node_type` tinyint(1) DEFAULT NULL COMMENT '开始节点类型（0开始节点 1中间节点 2结束节点 3互斥网关 4并行网关）',
  `target_node_code` varchar(200) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '目标节点编码',
  `target_node_name` varchar(200) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '结束节点名称',
  `approver` varchar(40) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '审批人',
  `cooperate_type` tinyint(1) NOT NULL DEFAULT '0' COMMENT '协作方式(1审批 2转办 3委派 4会签 5票签 6加签 7减签)',
  `collaborator` varchar(500) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '协作人',
  `skip_type` varchar(10) COLLATE utf8mb4_general_ci NOT NULL COMMENT '流转类型（PASS通过 REJECT退回 NONE无动作）',
  `flow_status` varchar(20) COLLATE utf8mb4_general_ci NOT NULL COMMENT '流程状态（0待提交 1审批中 2审批通过 4终止 5作废 6撤销 8已完成 9已退回 10失效 11拿回）',
  `form_custom` char(1) COLLATE utf8mb4_general_ci DEFAULT 'N' COMMENT '审批表单是否自定义（Y是 N否）',
  `form_path` varchar(100) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '审批表单路径',
  `message` varchar(500) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '审批意见',
  `variable` text COLLATE utf8mb4_general_ci COMMENT '任务变量',
  `ext` text COLLATE utf8mb4_general_ci COMMENT '业务详情 存业务表对象json字符串',
  `create_time` datetime DEFAULT NULL COMMENT '任务开始时间',
  `update_time` datetime DEFAULT NULL COMMENT '审批完成时间',
  `del_flag` char(1) COLLATE utf8mb4_general_ci DEFAULT '0' COMMENT '删除标志',
  `tenant_id` varchar(40) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '租户id',
  PRIMARY KEY (`id`) USING BTREE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='历史任务记录表';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `flow_his_task`
--

LOCK TABLES `flow_his_task` WRITE;
/*!40000 ALTER TABLE `flow_his_task` DISABLE KEYS */;
/*!40000 ALTER TABLE `flow_his_task` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `flow_instance`
--

DROP TABLE IF EXISTS `flow_instance`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `flow_instance` (
  `id` bigint NOT NULL COMMENT '主键id',
  `definition_id` bigint NOT NULL COMMENT '对应flow_definition表的id',
  `business_id` varchar(40) COLLATE utf8mb4_general_ci NOT NULL COMMENT '业务id',
  `node_type` tinyint(1) NOT NULL COMMENT '节点类型（0开始节点 1中间节点 2结束节点 3互斥网关 4并行网关）',
  `node_code` varchar(40) COLLATE utf8mb4_general_ci NOT NULL COMMENT '流程节点编码',
  `node_name` varchar(100) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '流程节点名称',
  `variable` text COLLATE utf8mb4_general_ci COMMENT '任务变量',
  `flow_status` varchar(20) COLLATE utf8mb4_general_ci NOT NULL COMMENT '流程状态（0待提交 1审批中 2审批通过 4终止 5作废 6撤销 8已完成 9已退回 10失效 11拿回）',
  `activity_status` tinyint(1) NOT NULL DEFAULT '1' COMMENT '流程激活状态（0挂起 1激活）',
  `def_json` text COLLATE utf8mb4_general_ci COMMENT '流程定义json',
  `create_time` datetime DEFAULT NULL COMMENT '创建时间',
  `create_by` varchar(64) COLLATE utf8mb4_general_ci DEFAULT '' COMMENT '创建人',
  `update_time` datetime DEFAULT NULL COMMENT '更新时间',
  `update_by` varchar(64) COLLATE utf8mb4_general_ci DEFAULT '' COMMENT '更新人',
  `ext` varchar(500) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '扩展字段，预留给业务系统使用',
  `del_flag` char(1) COLLATE utf8mb4_general_ci DEFAULT '0' COMMENT '删除标志',
  `tenant_id` varchar(40) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '租户id',
  PRIMARY KEY (`id`) USING BTREE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='流程实例表';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `flow_instance`
--

LOCK TABLES `flow_instance` WRITE;
/*!40000 ALTER TABLE `flow_instance` DISABLE KEYS */;
/*!40000 ALTER TABLE `flow_instance` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `flow_instance_biz_ext`
--

DROP TABLE IF EXISTS `flow_instance_biz_ext`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `flow_instance_biz_ext` (
  `id` bigint NOT NULL COMMENT '主键id',
  `create_dept` bigint DEFAULT NULL COMMENT '创建部门',
  `create_by` bigint DEFAULT NULL COMMENT '创建者',
  `create_time` datetime DEFAULT NULL COMMENT '创建时间',
  `update_by` bigint DEFAULT NULL COMMENT '更新者',
  `update_time` datetime DEFAULT NULL COMMENT '更新时间',
  `business_code` varchar(255) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '业务编码',
  `business_title` varchar(1000) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '业务标题',
  `del_flag` char(1) COLLATE utf8mb4_general_ci DEFAULT '0' COMMENT '删除标志（0代表存在 1代表删除）',
  `instance_id` bigint DEFAULT NULL COMMENT '流程实例Id',
  `business_id` varchar(255) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '业务Id',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='流程实例业务扩展表';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `flow_instance_biz_ext`
--

LOCK TABLES `flow_instance_biz_ext` WRITE;
/*!40000 ALTER TABLE `flow_instance_biz_ext` DISABLE KEYS */;
/*!40000 ALTER TABLE `flow_instance_biz_ext` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `flow_node`
--

DROP TABLE IF EXISTS `flow_node`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `flow_node` (
  `id` bigint NOT NULL COMMENT '主键id',
  `node_type` tinyint(1) NOT NULL COMMENT '节点类型（0开始节点 1中间节点 2结束节点 3互斥网关 4并行网关）',
  `definition_id` bigint NOT NULL COMMENT '流程定义id',
  `node_code` varchar(100) COLLATE utf8mb4_general_ci NOT NULL COMMENT '流程节点编码',
  `node_name` varchar(100) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '流程节点名称',
  `permission_flag` varchar(200) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '权限标识（权限类型:权限标识，可以多个，用@@隔开)',
  `node_ratio` varchar(200) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '流程签署比例值',
  `coordinate` varchar(100) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '坐标',
  `any_node_skip` varchar(100) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '任意结点跳转',
  `listener_type` varchar(100) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '监听器类型',
  `listener_path` varchar(400) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '监听器路径',
  `form_custom` char(1) COLLATE utf8mb4_general_ci DEFAULT 'N' COMMENT '审批表单是否自定义（Y是 N否）',
  `form_path` varchar(100) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '审批表单路径',
  `version` varchar(20) COLLATE utf8mb4_general_ci NOT NULL COMMENT '版本',
  `create_time` datetime DEFAULT NULL COMMENT '创建时间',
  `create_by` varchar(64) COLLATE utf8mb4_general_ci DEFAULT '' COMMENT '创建人',
  `update_time` datetime DEFAULT NULL COMMENT '更新时间',
  `update_by` varchar(64) COLLATE utf8mb4_general_ci DEFAULT '' COMMENT '更新人',
  `ext` text COLLATE utf8mb4_general_ci COMMENT '节点扩展属性',
  `del_flag` char(1) COLLATE utf8mb4_general_ci DEFAULT '0' COMMENT '删除标志',
  `tenant_id` varchar(40) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '租户id',
  PRIMARY KEY (`id`) USING BTREE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='流程节点表';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `flow_node`
--

LOCK TABLES `flow_node` WRITE;
/*!40000 ALTER TABLE `flow_node` DISABLE KEYS */;
/*!40000 ALTER TABLE `flow_node` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `flow_skip`
--

DROP TABLE IF EXISTS `flow_skip`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `flow_skip` (
  `id` bigint NOT NULL COMMENT '主键id',
  `definition_id` bigint NOT NULL COMMENT '流程定义id',
  `now_node_code` varchar(100) COLLATE utf8mb4_general_ci NOT NULL COMMENT '当前流程节点的编码',
  `now_node_type` tinyint(1) DEFAULT NULL COMMENT '当前节点类型（0开始节点 1中间节点 2结束节点 3互斥网关 4并行网关）',
  `next_node_code` varchar(100) COLLATE utf8mb4_general_ci NOT NULL COMMENT '下一个流程节点的编码',
  `next_node_type` tinyint(1) DEFAULT NULL COMMENT '下一个节点类型（0开始节点 1中间节点 2结束节点 3互斥网关 4并行网关）',
  `skip_name` varchar(100) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '跳转名称',
  `skip_type` varchar(40) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '跳转类型（PASS审批通过 REJECT退回）',
  `skip_condition` varchar(200) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '跳转条件',
  `coordinate` varchar(100) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '坐标',
  `create_time` datetime DEFAULT NULL COMMENT '创建时间',
  `create_by` varchar(64) COLLATE utf8mb4_general_ci DEFAULT '' COMMENT '创建人',
  `update_time` datetime DEFAULT NULL COMMENT '更新时间',
  `update_by` varchar(64) COLLATE utf8mb4_general_ci DEFAULT '' COMMENT '更新人',
  `del_flag` char(1) COLLATE utf8mb4_general_ci DEFAULT '0' COMMENT '删除标志',
  `tenant_id` varchar(40) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '租户id',
  PRIMARY KEY (`id`) USING BTREE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='节点跳转关联表';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `flow_skip`
--

LOCK TABLES `flow_skip` WRITE;
/*!40000 ALTER TABLE `flow_skip` DISABLE KEYS */;
/*!40000 ALTER TABLE `flow_skip` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `flow_spel`
--

DROP TABLE IF EXISTS `flow_spel`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `flow_spel` (
  `id` bigint NOT NULL COMMENT '主键id',
  `component_name` varchar(255) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '组件名称',
  `method_name` varchar(255) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '方法名',
  `method_params` varchar(255) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '参数',
  `view_spel` varchar(255) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '预览spel表达式',
  `remark` varchar(255) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '备注',
  `status` char(1) COLLATE utf8mb4_general_ci DEFAULT '0' COMMENT '状态（0正常 1停用）',
  `del_flag` char(1) COLLATE utf8mb4_general_ci DEFAULT '0' COMMENT '删除标志',
  `create_dept` bigint DEFAULT NULL COMMENT '创建部门',
  `create_by` bigint DEFAULT NULL COMMENT '创建者',
  `create_time` datetime DEFAULT NULL COMMENT '创建时间',
  `update_by` bigint DEFAULT NULL COMMENT '更新者',
  `update_time` datetime DEFAULT NULL COMMENT '更新时间',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='流程spel表达式定义表';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `flow_spel`
--

LOCK TABLES `flow_spel` WRITE;
/*!40000 ALTER TABLE `flow_spel` DISABLE KEYS */;
INSERT INTO `flow_spel` VALUES (1762400000000000001,'spelRuleComponent','selectDeptLeaderById','initiatorDeptId','#{@spelRuleComponent.selectDeptLeaderById(#initiatorDeptId)}','根据部门id获取部门负责人','0','0',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',1761100000000000001,'2026-09-08 11:29:20'),(1762400000000000002,NULL,NULL,'initiator','${initiator}','流程发起人','0','0',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',1761100000000000001,'2026-09-08 11:29:20');
/*!40000 ALTER TABLE `flow_spel` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `flow_task`
--

DROP TABLE IF EXISTS `flow_task`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `flow_task` (
  `id` bigint NOT NULL COMMENT '主键id',
  `definition_id` bigint NOT NULL COMMENT '对应flow_definition表的id',
  `instance_id` bigint NOT NULL COMMENT '对应flow_instance表的id',
  `node_code` varchar(100) COLLATE utf8mb4_general_ci NOT NULL COMMENT '节点编码',
  `node_name` varchar(100) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '节点名称',
  `node_type` tinyint(1) NOT NULL COMMENT '节点类型（0开始节点 1中间节点 2结束节点 3互斥网关 4并行网关）',
  `flow_status` varchar(20) COLLATE utf8mb4_general_ci NOT NULL COMMENT '流程状态（0待提交 1审批中 2审批通过 4终止 5作废 6撤销 8已完成 9已退回 10失效 11拿回）',
  `form_custom` char(1) COLLATE utf8mb4_general_ci DEFAULT 'N' COMMENT '审批表单是否自定义（Y是 N否）',
  `form_path` varchar(100) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '审批表单路径',
  `create_time` datetime DEFAULT NULL COMMENT '创建时间',
  `create_by` varchar(64) COLLATE utf8mb4_general_ci DEFAULT '' COMMENT '创建人',
  `update_time` datetime DEFAULT NULL COMMENT '更新时间',
  `update_by` varchar(64) COLLATE utf8mb4_general_ci DEFAULT '' COMMENT '更新人',
  `del_flag` char(1) COLLATE utf8mb4_general_ci DEFAULT '0' COMMENT '删除标志',
  `tenant_id` varchar(40) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '租户id',
  PRIMARY KEY (`id`) USING BTREE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='待办任务表';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `flow_task`
--

LOCK TABLES `flow_task` WRITE;
/*!40000 ALTER TABLE `flow_task` DISABLE KEYS */;
/*!40000 ALTER TABLE `flow_task` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `flow_user`
--

DROP TABLE IF EXISTS `flow_user`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `flow_user` (
  `id` bigint NOT NULL COMMENT '主键id',
  `type` char(1) COLLATE utf8mb4_general_ci NOT NULL COMMENT '人员类型（1待办任务的审批人权限 2待办任务的转办人权限 3待办任务的委托人权限）',
  `processed_by` varchar(80) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '权限人',
  `associated` bigint NOT NULL COMMENT '任务表id',
  `create_time` datetime DEFAULT NULL COMMENT '创建时间',
  `create_by` varchar(80) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '创建人',
  `update_time` datetime DEFAULT NULL COMMENT '更新时间',
  `update_by` varchar(64) COLLATE utf8mb4_general_ci DEFAULT '' COMMENT '创建人',
  `del_flag` char(1) COLLATE utf8mb4_general_ci DEFAULT '0' COMMENT '删除标志',
  `tenant_id` varchar(40) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '租户id',
  PRIMARY KEY (`id`) USING BTREE,
  KEY `user_processed_type` (`processed_by`,`type`),
  KEY `user_associated` (`associated`) USING BTREE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='流程用户表';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `flow_user`
--

LOCK TABLES `flow_user` WRITE;
/*!40000 ALTER TABLE `flow_user` DISABLE KEYS */;
/*!40000 ALTER TABLE `flow_user` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `fp_library`
--

DROP TABLE IF EXISTS `fp_library`;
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
  KEY `idx_fp_library_tenant` (`tenant_id`),
  CONSTRAINT `fk_fp_project` FOREIGN KEY (`project_id`) REFERENCES `project` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='ç£å›¾æŒ‡çº¹åº“';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `fp_library`
--

LOCK TABLES `fp_library` WRITE;
/*!40000 ALTER TABLE `fp_library` DISABLE KEYS */;
/*!40000 ALTER TABLE `fp_library` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `gap_checklist`
--

DROP TABLE IF EXISTS `gap_checklist`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `gap_checklist` (
  `id` varchar(16) NOT NULL,
  `module` varchar(16) NOT NULL,
  `name` varchar(128) NOT NULL,
  `priority` varchar(8) DEFAULT NULL,
  `demo_view` varchar(32) DEFAULT NULL,
  `fn_name` varchar(64) DEFAULT NULL,
  `status` varchar(16) NOT NULL DEFAULT 'pending',
  `sort_no` int NOT NULL DEFAULT '0',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='需求对照清单';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `gap_checklist`
--

LOCK TABLES `gap_checklist` WRITE;
/*!40000 ALTER TABLE `gap_checklist` DISABLE KEYS */;
INSERT INTO `gap_checklist` VALUES ('ALG-01','ALG-V2','全链路模块+指纹库','P0','algo',NULL,'done',2),('GIS-01','GIS-V2','7大类50+类型字典树','P0','gis',NULL,'done',1),('PY-04','PY-V1','任务队列 Worker 监控','P1','python','initPyQueueWorker','done',5),('RF-01','RF-V1','路由 /datasource','P1','datasource','initDatasourceView','done',3),('TM-01','TM-V1','地图场景切换 user_pattern','P0','gis','initUserPattern','done',4);
/*!40000 ALTER TABLE `gap_checklist` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `gen_table`
--

DROP TABLE IF EXISTS `gen_table`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `gen_table` (
  `table_id` bigint NOT NULL COMMENT '编号',
  `data_name` varchar(200) COLLATE utf8mb4_general_ci DEFAULT '' COMMENT '数据源名称',
  `table_name` varchar(200) COLLATE utf8mb4_general_ci DEFAULT '' COMMENT '表名称',
  `table_comment` varchar(500) COLLATE utf8mb4_general_ci DEFAULT '' COMMENT '表描述',
  `class_name` varchar(100) COLLATE utf8mb4_general_ci DEFAULT '' COMMENT '实体类名称',
  `tpl_category` varchar(200) COLLATE utf8mb4_general_ci DEFAULT 'crud' COMMENT '使用的模板（crud单表操作 tree树表操作）',
  `frontend_type` varchar(50) COLLATE utf8mb4_general_ci DEFAULT 'vue' COMMENT '前端模板类型，对应 vm 下的模板目录',
  `package_name` varchar(100) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '生成包路径',
  `module_name` varchar(30) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '生成模块名',
  `business_name` varchar(30) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '生成业务名',
  `function_name` varchar(50) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '生成功能名',
  `function_author` varchar(50) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '生成功能作者',
  `gen_type` char(1) COLLATE utf8mb4_general_ci DEFAULT '0' COMMENT '生成代码方式（0zip压缩包 1自定义路径）',
  `gen_path` varchar(200) COLLATE utf8mb4_general_ci DEFAULT '/' COMMENT '生成路径（不填默认项目路径）',
  `options` varchar(1000) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '其它生成选项',
  `create_dept` bigint DEFAULT NULL COMMENT '创建部门',
  `create_by` bigint DEFAULT NULL COMMENT '创建者',
  `create_time` datetime DEFAULT NULL COMMENT '创建时间',
  `update_by` bigint DEFAULT NULL COMMENT '更新者',
  `update_time` datetime DEFAULT NULL COMMENT '更新时间',
  `remark` varchar(500) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '备注',
  PRIMARY KEY (`table_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='代码生成业务表';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `gen_table`
--

LOCK TABLES `gen_table` WRITE;
/*!40000 ALTER TABLE `gen_table` DISABLE KEYS */;
/*!40000 ALTER TABLE `gen_table` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `gen_table_column`
--

DROP TABLE IF EXISTS `gen_table_column`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `gen_table_column` (
  `column_id` bigint NOT NULL COMMENT '编号',
  `table_id` bigint DEFAULT NULL COMMENT '归属表编号',
  `column_name` varchar(200) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '列名称',
  `column_comment` varchar(500) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '列描述',
  `column_type` varchar(100) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '列类型',
  `java_type` varchar(500) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT 'JAVA类型',
  `java_field` varchar(200) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT 'JAVA字段名',
  `is_pk` char(1) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '是否主键（1是）',
  `is_increment` char(1) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '是否自增（1是）',
  `is_required` char(1) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '是否必填（1是）',
  `is_insert` char(1) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '是否为插入字段（1是）',
  `is_edit` char(1) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '是否编辑字段（1是）',
  `is_list` char(1) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '是否列表字段（1是）',
  `is_query` char(1) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '是否查询字段（1是）',
  `query_type` varchar(200) COLLATE utf8mb4_general_ci DEFAULT 'EQ' COMMENT '查询方式（等于、不等于、大于、小于、范围）',
  `html_type` varchar(200) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '显示类型（文本框、文本域、下拉框、复选框、单选框、日期控件）',
  `dict_type` varchar(200) COLLATE utf8mb4_general_ci DEFAULT '' COMMENT '字典类型',
  `sort` int DEFAULT NULL COMMENT '排序',
  `create_dept` bigint DEFAULT NULL COMMENT '创建部门',
  `create_by` bigint DEFAULT NULL COMMENT '创建者',
  `create_time` datetime DEFAULT NULL COMMENT '创建时间',
  `update_by` bigint DEFAULT NULL COMMENT '更新者',
  `update_time` datetime DEFAULT NULL COMMENT '更新时间',
  PRIMARY KEY (`column_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='代码生成业务表字段';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `gen_table_column`
--

LOCK TABLES `gen_table_column` WRITE;
/*!40000 ALTER TABLE `gen_table_column` DISABLE KEYS */;
/*!40000 ALTER TABLE `gen_table_column` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `gis_type_dict`
--

DROP TABLE IF EXISTS `gis_type_dict`;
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
) ENGINE=InnoDB AUTO_INCREMENT=131 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='ç©ºé—´å¯¹è±¡ç±»åž‹å­—å…¸';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `gis_type_dict`
--

LOCK TABLES `gis_type_dict` WRITE;
/*!40000 ALTER TABLE `gis_type_dict` DISABLE KEYS */;
INSERT INTO `gis_type_dict` VALUES (66,'airspace_control','空域管控','flyable_zone','适飞空域','⛔','面',1,'#00e676',0,10,1,NULL),(67,'airspace_control','空域管控','restricted_zone','禁飞区/管制空域','⛔','面',1,'#f85149',1,20,1,NULL),(68,'airspace_control','空域管控','temp_restricted_zone','临时禁飞区','⛔','面',1,'#ff5252',1,30,1,NULL),(69,'airspace_control','空域管控','controlled_airspace','管制空域','⛔','面',0,NULL,0,40,1,NULL),(70,'airspace_control','空域管控','airport_clearance','机场净空保护区','⛔','面',0,NULL,0,50,1,NULL),(71,'airspace_control','空域管控','military_zone','军事禁区','⛔','面',0,NULL,1,60,1,NULL),(72,'airspace_control','空域管控','key_target_zone','重点目标防护区','⛔','面',0,NULL,0,70,1,NULL),(73,'airspace_control','空域管控','linear_control_buffer','铁路/高压沿线管制带','⛔','线+缓冲',0,NULL,0,80,1,NULL),(74,'airspace_control','空域管控','geo_fence','电子围栏','⛔','面+缓冲',1,'#ffc107',1,90,1,NULL),(75,'airspace_control','空域管控','altitude_limit_zone','限高区','⛔','面',1,'#8b949e',0,100,1,NULL),(76,'airspace_control','空域管控','temp_airspace_apply','临时空域申请范围','⛔','面',0,NULL,0,110,1,NULL),(77,'flight_facility','飞行保障设施','airport_point','起降点','🛬','点',1,'#3fb950',0,10,1,NULL),(78,'flight_facility','飞行保障设施','vertiport','垂直起降场','🛬','面',0,NULL,0,20,1,NULL),(79,'flight_facility','飞行保障设施','hangar_apron','机库/停机坪','🛬','面',0,NULL,0,30,1,NULL),(80,'flight_facility','飞行保障设施','charge_station','充电/换电设施','🛬','点',0,NULL,0,40,1,NULL),(81,'flight_facility','飞行保障设施','emergency_landing','应急迫降点','🛬','点',0,NULL,0,50,1,NULL),(82,'flight_facility','飞行保障设施','cns_facility','CNS 监视设施','🛬','点',0,NULL,0,60,1,NULL),(83,'flight_facility','飞行保障设施','weather_station','气象观测站','🛬','点',0,NULL,0,70,1,NULL),(84,'flight_facility','飞行保障设施','comm_base','5G/卫星通信基站','🛬','点',0,NULL,0,80,1,NULL),(85,'flight_facility','飞行保障设施','uss_edge','USS 边缘计算节点','🛬','点',0,NULL,0,90,1,NULL),(86,'flight_facility','飞行保障设施','maint_facility','维修保障设施','🛬','点/面',0,NULL,0,100,1,NULL),(87,'traffic_network','低空交通网络','fixed_airway','固定低空航路','🛤','3D线',1,'#58a6ff',0,10,1,NULL),(88,'traffic_network','低空交通网络','operation_route','作业航线','🛤','3D线',1,'#d29922',0,20,1,NULL),(89,'traffic_network','低空交通网络','airway_corridor','航线走廊/UAM','🛤','3D线',1,'#3fb950',0,30,1,NULL),(90,'traffic_network','低空交通网络','access_procedure','进离场程序','🛤','3D线',0,NULL,0,40,1,NULL),(91,'traffic_network','低空交通网络','vertical_layer_unit','垂直分层单元','🛤','3D体',0,NULL,0,50,1,NULL),(92,'traffic_network','低空交通网络','beidou_grid_cell','北斗网格单元','🛤','3D体',0,NULL,0,60,1,NULL),(93,'traffic_network','低空交通网络','emergency_route','备用/应急航线','🛤','3D线',0,NULL,0,70,1,NULL),(94,'traffic_network','低空交通网络','transfer_route','转场航线','🛤','3D线',0,NULL,0,80,1,NULL),(95,'env_risk','环境与风险','em_sensitive_zone','电磁敏感区','⚡','面+缓冲',1,'#b388ff',0,10,1,NULL),(96,'env_risk','环境与风险','dense_population','人口密集区','⚡','面',0,NULL,0,20,1,NULL),(97,'env_risk','环境与风险','sparse_population','人口稀疏区','⚡','面',0,NULL,0,30,1,NULL),(98,'env_risk','环境与风险','building_cluster','高层建筑群','⚡','3D体',0,NULL,0,40,1,NULL),(99,'env_risk','环境与风险','weather_risk_zone','气象风险区','⚡','面',0,NULL,0,50,1,NULL),(100,'env_risk','环境与风险','terrain_complex','地形复杂区','⚡','面',0,NULL,0,60,1,NULL),(101,'env_risk','环境与风险','forest_fire_zone','森林防火区','⚡','面',0,NULL,0,70,1,NULL),(102,'env_risk','环境与风险','water_source','水源地/自然保护区','⚡','面',0,NULL,0,80,1,NULL),(103,'env_risk','环境与风险','heritage_zone','文物/纪念地保护区','⚡','面',0,NULL,0,90,1,NULL),(104,'geo_base','基础地理底座','project_area','项目区域','🗺','面',1,'#58a6ff',0,10,1,NULL),(105,'geo_base','基础地理底座','mesh_3d','实景三维模型','🗺','Mesh',0,NULL,0,20,1,NULL),(106,'geo_base','基础地理底座','dem_dsm','DEM/DSM 栅格','🗺','栅格',0,NULL,0,30,1,NULL),(107,'geo_base','基础地理底座','admin_boundary','行政区划边界','🗺','面',0,NULL,0,40,1,NULL),(108,'geo_base','基础地理底座','beidou_grid_ref','北斗网格基准','🗺','3D体',0,NULL,0,50,1,NULL),(109,'geo_base','基础地理底座','ortho_imagery','正射影像/地形图','🗺','栅格',0,NULL,0,60,1,NULL),(110,'geo_base','基础地理底座','cim_bim','CIM/BIM','🗺','3D体',0,NULL,0,70,1,NULL),(111,'ops_regulatory','运营与监管','flight_plan_scope','飞行计划范围','📋','面/3D体',0,NULL,0,10,1,NULL),(112,'ops_regulatory','运营与监管','live_flight_blob','实时飞行活动范围','📋','动态面',0,NULL,0,20,1,NULL),(113,'ops_regulatory','运营与监管','history_track','历史飞行轨迹','📋','3D线',0,NULL,0,30,1,NULL),(114,'ops_regulatory','运营与监管','violation_event','违规飞行事件范围','📋','点+缓冲',0,NULL,0,40,1,NULL),(115,'ops_regulatory','运营与监管','emergency_response','应急响应区域','📋','面',0,NULL,0,50,1,NULL),(116,'ops_regulatory','运营与监管','privacy_zone','隐私保护区','📋','面',0,NULL,0,60,1,NULL),(117,'ops_regulatory','运营与监管','data_security_cell','数据安全分级单元','📋','面',0,NULL,0,70,1,NULL),(118,'ops_regulatory','运营与监管','safety_boundary','安全边界','📋','面',1,'#58a6ff',0,80,1,NULL),(119,'ops_regulatory','运营与监管','flight_level','飞行高度层','📋','面',1,'#8b949e',0,90,1,NULL),(120,'industry_topic','行业应用专题','topic_logistics','物流配送走廊','🏷','3D线',0,NULL,0,10,1,NULL),(121,'industry_topic','行业应用专题','topic_uam','城市空中交通航路','🏷','3D线',0,NULL,0,20,1,NULL),(122,'industry_topic','行业应用专题','topic_emergency','应急救援空域','🏷','面',0,NULL,0,30,1,NULL),(123,'industry_topic','行业应用专题','topic_agri','农业植保作业区','🏷','面',0,NULL,0,40,1,NULL),(124,'industry_topic','行业应用专题','topic_powerline','电力巡检走廊','🏷','3D线',0,NULL,0,50,1,NULL),(125,'industry_topic','行业应用专题','topic_pipeline','油气管道巡检走廊','🏷','3D线',0,NULL,0,60,1,NULL),(126,'industry_topic','行业应用专题','topic_tourism','文旅观光航线','🏷','3D线',0,NULL,0,70,1,NULL),(127,'industry_topic','行业应用专题','topic_survey','测绘作业区','🏷','面',0,NULL,0,80,1,NULL),(128,'industry_topic','行业应用专题','topic_env_monitor','环境监测航线','🏷','3D线',0,NULL,0,90,1,NULL),(129,'industry_topic','行业应用专题','topic_police','警用巡逻区','🏷','面',0,NULL,0,100,1,NULL),(130,'industry_topic','行业应用专题','topic_marine','海洋监管区','🏷','面',0,NULL,0,110,1,NULL);
/*!40000 ALTER TABLE `gis_type_dict` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `gw_connection`
--

DROP TABLE IF EXISTS `gw_connection`;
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
) ENGINE=InnoDB AUTO_INCREMENT=4208 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='ç½‘å…³è¿žæŽ¥ä¼šè¯';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `gw_connection`
--

LOCK TABLES `gw_connection` WRITE;
/*!40000 ALTER TABLE `gw_connection` DISABLE KEYS */;
INSERT INTO `gw_connection` VALUES (4201,1,501,'MQTT/TLS','S-8821',2516582,0,'10.0.1.10:1883','BUSY','2026-09-10 19:31:42.000','2026-09-10 22:31:41.000','2026-09-10 19:31:42.000'),(4202,1,503,'MQTT/TLS','S-8823',1887436,134217728,'10.0.1.10:1883','BUSY','2026-09-10 19:31:42.000','2026-09-10 22:31:41.000','2026-09-10 19:31:42.000'),(4203,1,505,'MQTT/TLS','S-8825',524288,0,'10.0.1.10:1883','ONLINE','2026-09-10 19:31:42.000','2026-09-10 22:31:39.000','2026-09-10 19:31:42.000'),(4204,1,507,NULL,NULL,NULL,268435456,NULL,'OFFLINE','2026-09-09 22:31:42.000',NULL,'2026-09-09 22:31:42.000'),(4205,1,509,'MQTT/TLS','S-8829',3250585,0,'10.0.1.10:1883','ONLINE','2026-09-10 19:31:42.000','2026-09-10 22:31:41.000','2026-09-10 19:31:42.000'),(4206,1,510,'MQTT/TLS','S-8830',104857,0,'10.0.1.10:1883','UPDATING','2026-09-10 19:31:42.000','2026-09-10 22:31:40.000','2026-09-10 19:31:42.000'),(4207,1,511,'MQTT/TLS','S-8831',0,67108864,'10.0.1.10:1883','FAULT','2026-09-10 19:31:42.000','2026-09-10 22:26:42.000','2026-09-10 19:31:42.000');
/*!40000 ALTER TABLE `gw_connection` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `image_meta`
--

DROP TABLE IF EXISTS `image_meta`;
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
  KEY `idx_image_meta_tenant` (`tenant_id`),
  CONSTRAINT `fk_im_device` FOREIGN KEY (`device_id`) REFERENCES `device` (`id`),
  CONSTRAINT `fk_im_mission` FOREIGN KEY (`task_id`) REFERENCES `mission` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='视觉图像元数据';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `image_meta`
--

LOCK TABLES `image_meta` WRITE;
/*!40000 ALTER TABLE `image_meta` DISABLE KEYS */;
/*!40000 ALTER TABLE `image_meta` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `imu_gnss`
--

DROP TABLE IF EXISTS `imu_gnss`;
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
  KEY `idx_imu_gnss_tenant` (`tenant_id`),
  CONSTRAINT `fk_ig_device` FOREIGN KEY (`device_id`) REFERENCES `device` (`id`),
  CONSTRAINT `fk_ig_mission` FOREIGN KEY (`task_id`) REFERENCES `mission` (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=601 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='IMU/GNSS';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `imu_gnss`
--

LOCK TABLES `imu_gnss` WRITE;
/*!40000 ALTER TABLE `imu_gnss` DISABLE KEYS */;
INSERT INTO `imu_gnss` VALUES (1,1,501,1006,'2026-09-08 08:00:00.000',0.027999999999999997,0.07,9.806,0.002,0.028,0,31.22,121.46,NULL,1,0),(2,1,501,1006,'2026-09-08 08:00:01.000',0.0380426045918749,0.07004928703565384,9.8068456885654,0.009176638009107022,0.027642363934517553,0.001977328082356243,31.220012,121.460015,NULL,1,2.5),(3,1,501,1006,'2026-09-08 08:00:02.000',0.04787961209596823,0.06940071939434975,9.807689509348624,0.01609497783769334,0.026578591706308344,0.003938650615368132,31.220024,121.46002999999999,NULL,1,5),(4,1,501,1006,'2026-09-08 08:00:03.000',0.05731827995040899,0.06806596098443525,9.808529598692669,0.022506017851890832,0.02483585783781996,0.005868091607154285,31.220036,121.460045,NULL,4,7.5),(5,1,501,1006,'2026-09-08 08:00:04.000',0.06617349260884225,0.06606495111311837,9.809364101181762,0.028179014914200946,0.022458681220760196,0.007750033132051979,31.220048,121.46006,NULL,4,10),(6,1,501,1006,'2026-09-08 08:00:05.000',0.07427138426047418,0.06342565395348752,9.810191173739222,0.032909789181996205,0.01950778786172063,0.009569241750447063,31.22006,121.46007499999999,NULL,4,12.5),(7,1,501,1006,'2026-09-08 08:00:06.000',0.08145274156578308,0.0601837110801379,9.811008989698067,0.036528072852403566,0.016058559610028788,0.01131099181636849,31.220072,121.46009,NULL,4,15),(8,1,501,1006,'2026-09-08 08:00:07.000',0.08757611982266335,0.05638200129707832,9.811815742835375,0.03890363836099969,0.01219910849574794,0.012961184674729929,31.220084,121.460105,NULL,4,17.5),(9,1,501,1006,'2026-09-08 08:00:08.000',0.09252061158522866,0.052070113101986865,9.812609651361498,0.039950985471072155,0.008028025869694755,0.014506462783372408,31.220095999999998,121.46011999999999,NULL,4,20),(10,1,501,1006,'2026-09-08 08:00:09.000',0.09618821355817606,0.04730373618662191,9.813388961855317,0.03963241855793401,0.0036518638446680755,0.015934317836143134,31.220108,121.460135,NULL,4,22.5),(11,1,501,1006,'2026-09-08 08:00:10.000',0.0985057454504252,0.04214397935151711,9.814151953136822,0.03795940333212175,-0.0008175866244360869,0.01723319201180463,31.220119999999998,121.46015,NULL,4,25),(12,1,501,1006,'2026-09-08 08:00:11.000',0.09942628323887837,0.036656623102166434,9.814896940068516,0.03499215417093328,-0.005266151489000643,0.01839257152921145,31.220132,121.46016499999999,NULL,4,27.5),(13,1,501,1006,'2026-09-08 08:00:12.000',0.09893007879504082,0.030911315982997914,9.815622277277186,0.03083746691087503,-0.00958019023222515,0.019403071751468843,31.220143999999998,121.46018,NULL,4,30),(14,1,501,1006,'2026-09-08 08:00:13.000',0.09702494787796599,0.024980724384999046,9.816326362787864,0.025644875102133577,-0.013649498865362063,0.020256513150194982,31.220156,121.460195,NULL,4,32.5),(15,1,501,1006,'2026-09-08 08:00:14.000',0.09374611889987118,0.018939646124684566,9.817007641561947,0.019601268067353114,-0.017370125136355035,0.020945987514991344,31.220167999999997,121.46020999999999,NULL,4,35),(16,1,501,1006,'2026-09-08 08:00:15.000',0.08915554542224567,0.01286409852939611,9.81766460893164,0.012924164469016687,-0.020647024035154872,0.0214659138721865,31.22018,121.460225,NULL,4,37.5),(17,1,501,1006,'2026-09-08 08:00:16.000',0.08334069583387106,0.006830392071409136,9.81829581392315,0.00585388348003087,-0.023396485759679415,0.0218120836602171,31.220191999999997,121.46024,NULL,4,40),(18,1,501,1006,'2026-09-08 08:00:17.000',0.0764128438925569,0.0009142007672812034,9.818899862461308,-0.0013551046709390883,-0.025548274118974826,0.02198169479597247,31.220204,121.46025499999999,NULL,4,42.5),(19,1,501,1006,'2026-09-08 08:00:18.000',0.0685048935793721,-0.00481035940279526,9.819475420448503,-0.008443337472278713,-0.027047420747143294,0.02197337435635153,31.220216,121.46027,NULL,4,45),(20,1,501,1006,'2026-09-08 08:00:19.000',0.05976878082660754,-0.010271632898632943,9.82002121671117,-0.015155698582134081,-0.027855629294064866,0.021787189691435477,31.220228,121.460285,NULL,4,47.5),(21,1,501,1006,'2026-09-08 08:00:20.000',0.05037250296032192,-0.015401296922346888,9.820536045807291,-0.021250599855823317,-0.027952253722253087,0.021424647879320295,31.22024,121.46029999999999,NULL,4,50),(22,1,501,1006,'2026-09-08 08:00:21.000',0.04049683398308897,-0.020135193059732402,9.821018770688728,-0.02650867647273692,-0.02733482571882748,0.02088868352702187,31.220252,121.460315,NULL,4,52.5),(23,1,501,1006,'2026-09-08 08:00:22.000',0.030331789969927397,-0.024414108193586997,9.821468325212496,-0.03074068221180814,-0.026019117749635452,0.020183635016199814,31.220264,121.46033,NULL,4,55),(24,1,501,1006,'2026-09-08 08:00:23.000',0.020072913740068764,-0.02818449523600397,9.82188371649545,-0.03379430071251163,-0.024038740144778848,0.019315209385979717,31.220276,121.46034499999999,NULL,4,57.5),(25,1,501,1006,'2026-09-08 08:00:24.000',0.009917451503517586,-0.031399124955130524,9.822264027107144,-0.03555962757368696,-0.02144428250816985,0.018290436137131025,31.220288,121.46036,NULL,4,60),(26,1,501,1006,'2026-09-08 08:00:25.000',0.000060496295085549906,-0.034017661005838196,9.822608417096077,-0.03597312598106436,-0.018302021384181133,0.017117610331534267,31.220299999999998,121.460375,NULL,4,62.5),(27,1,501,1006,'2026-09-08 08:00:26.000',-0.009308826341621938,-0.0360071512031177,9.822916125844797,-0.035019913494406744,-0.014692227194605698,0.015806225447520778,31.220312,121.46038999999999,NULL,4,65),(28,1,501,1006,'2026-09-08 08:00:27.000',-0.01801105578464155,-0.03734242909054399,9.823186473749793,-0.03273429768930046,-0.010707113695955048,0.014366896534589833,31.220323999999998,121.460405,NULL,4,67.5),(29,1,501,1006,'2026-09-08 08:00:28.000',-0.025879904530204934,-0.03800642094161077,9.82341886372247,-0.029198541375027386,-0.0064484823390976425,0.0128112742895298,31.220336,121.46042,NULL,4,70),(30,1,501,1006,'2026-09-08 08:00:29.000',-0.032765508510132595,-0.03799035447597797,9.82361278250787,-0.024539901830216114,-0.0020251217070911256,0.011151950749457174,31.220347999999998,121.46043499999999,NULL,4,72.5),(31,1,501,1006,'2026-09-08 08:00:30.000',-0.0385373559310717,-0.037293866761881726,9.82376780181825,-0.01892605061871023,0.002449971536304499,0.009402357365144264,31.22036,121.46045,NULL,4,75),(32,1,501,1006,'2026-09-08 08:00:31.000',-0.043086837327360496,-0.03592500999574236,9.823883579278977,-0.012559038833487551,0.0068624791953581284,0.0075766562796845795,31.220371999999998,121.460465,NULL,4,77.5),(33,1,501,1006,'2026-09-08 08:00:32.000',-0.046329366931487946,-0.03390015508562711,9.823959859184724,-0.0056680249687328975,0.01109968185020583,0.005689625692544438,31.220384,121.46047999999999,NULL,4,80),(34,1,501,1006,'2026-09-08 08:00:33.000',-0.04820603385466578,-0.03124379420174016,9.823996473064193,0.0014989728449261925,0.015053338323266777,0.0037565402369252065,31.220395999999997,121.460495,NULL,4,82.5),(35,1,501,1006,'2026-09-08 08:00:34.000',-0.048684750770793324,-0.02798824467957403,9.82399334005221,0.008684003392350393,0.01862245074701992,0.0017930473387259204,31.220408,121.46051,NULL,4,85),(36,1,501,1006,'2026-09-08 08:00:35.000',-0.047760877630034664,-0.02417325785498396,9.823950467068327,0.015628466432726414,0.021715844598287005,-0.0001849594420772696,31.220419999999997,121.46052499999999,NULL,4,87.5),(37,1,501,1006,'2026-09-08 08:00:36.000',-0.04545730820093041,-0.01984553756080794,9.823867948801533,0.022082420117831368,0.024254497790928392,-0.0021614690623923813,31.220432,121.46054,NULL,4,90),(38,1,501,1006,'2026-09-08 08:00:37.000',-0.041824017751415796,-0.015058174107843336,9.823745967501125,0.027813576781502966,0.02617355932926977,-0.00412048259794387,31.220444,121.460555,NULL,4,92.5),(39,1,501,1006,'2026-09-08 08:00:38.000',-0.036937080723626205,-0.009870000595786767,9.823584792574197,0.0326156633280901,0.02742400595488319,-0.006046142747108728,31.220456,121.46056999999999,NULL,4,95),(40,1,501,1006,'2026-09-08 08:00:39.000',-0.03089717762860492,-0.004344879339782773,9.823384779990628,0.03631584531671502,0.02797389446696293,-0.0079228621883833,31.220468,121.460585,NULL,4,97.5),(41,1,501,1006,'2026-09-08 08:00:40.000',-0.02382762038204036,0.0014490729558571313,9.823146371496888,0.03878094753719648,0.027809177725229395,-0.009735449752486745,31.22048,121.4606,NULL,4,100),(42,1,501,1006,'2026-09-08 08:00:41.000',-0.01587193472536984,0.0074403119036411,9.822870093640399,0.03992224718959114,0.026934063490213496,-0.011469233387796943,31.220492,121.46061499999999,NULL,4,102.5),(43,1,501,1006,'2026-09-08 08:00:42.000',-0.007191047043601725,0.013554734017219313,9.82255655660661,0.03969866715348852,0.025370906934190862,-0.013110178923770805,31.220504,121.46063,NULL,4,105),(44,1,501,1006,'2026-09-08 08:00:43.000',0.0020398693675718754,0.019716576665341802,9.822206452871342,0.03811825441641298,0.023159639568620705,-0.014645003671014614,31.220516,121.460645,NULL,4,107.5),(45,1,501,1006,'2026-09-08 08:00:44.000',0.011634826868852127,0.02584933850647398,9.821820555671387,0.03523789045043268,0.020356749176385327,-0.01606128393846459,31.220527999999998,121.46065999999999,NULL,4,110),(46,1,501,1006,'2026-09-08 08:00:45.000',0.021400667705803657,0.03187670926646154,9.821399717296753,0.03116124396096452,0.017033836806903128,-0.01734755559737629,31.22054,121.460675,NULL,4,112.5),(47,1,501,1006,'2026-09-08 08:00:46.000',0.0311408485840896,0.03772349760766554,9.820944867208292,0.026035039691477517,0.013275787696300148,-0.018493406878104277,31.220551999999998,121.46069,NULL,4,115),(48,1,501,1006,'2026-09-08 08:00:47.000',0.040659291530498985,0.04331654586005767,9.820457009984903,0.020043777575520713,0.009178602837276811,-0.01948956264852525,31.220564,121.46070499999999,NULL,4,117.5),(49,1,501,1006,'2026-09-08 08:00:48.000',0.04976422568167728,0.04858562054260467,9.819937223104825,0.013403092301873164,0.0048469465921570885,-0.020327959491910134,31.220575999999998,121.46072,NULL,4,120),(50,1,501,1006,'2026-09-08 08:00:49.000',0.058271944819971055,0.05346426789498383,9.819386654565923,0.006351992292224529,0.00039147299640715803,-0.02100181097652476,31.220588,121.460735,NULL,4,122.5),(51,1,501,1006,'2026-09-08 08:00:50.000',0.06601040712442989,0.05789062406172473,9.818806520350234,-0.0008557425775487532,-0.004074000946641179,-0.021505662588632134,31.220599999999997,121.46074999999999,NULL,4,125),(52,1,501,1006,'2026-09-08 08:00:51.000',0.07282260669252381,0.06180817011817323,9.818198101738354,-0.007960694903339702,-0.008435402770451765,-0.02183543588423919,31.220612,121.460765,NULL,4,127.5),(53,1,501,1006,'2026-09-08 08:00:52.000',0.07856965085410926,0.06516642279360649,9.817562742479605,-0.014707146582032501,-0.012581318575863488,-0.021988461502200247,31.220623999999997,121.46078,NULL,4,130),(54,1,501,1006,'2026-09-08 08:00:53.000',0.08313348305622036,0.0679215525233436,9.816901845824248,-0.020852282497222124,-0.016405839147414277,-0.021963500771451525,31.220636,121.46079499999999,NULL,4,132.5),(55,1,501,1006,'2026-09-08 08:00:54.000',0.08641919803272834,0.07003692133941194,9.816216871424265,-0.026174929806704293,-0.019811265450135132,-0.021760755737476135,31.220648,121.46081,NULL,4,135),(56,1,501,1006,'2026-09-08 08:00:55.000',0.08835690395107669,0.0714835340776387,9.815509332109588,-0.030483518291408745,-0.02271060439372637,-0.021381867526840057,31.22066,121.460825,NULL,4,137.5),(57,1,501,1006,'2026-09-08 08:00:56.000',0.0889030950930555,0.07224039742623202,9.814780790546875,-0.03362297526064114,-0.025029791108738986,-0.020829903063037395,31.220672,121.46083999999999,NULL,4,140),(58,1,501,1006,'2026-09-08 08:00:57.000',0.08804150820445447,0.0722947824543456,9.8140328557882,-0.035480306855445926,-0.026709580965753252,-0.020109330241173954,31.220684,121.460855,NULL,4,142.5),(59,1,501,1006,'2026-09-08 08:00:58.000',0.08578344575201177,0.07164238742532414,9.81326717971733,-0.03598866487044438,-0.027707063005104882,-0.01922598176243849,31.220696,121.46087,NULL,4,145),(60,1,501,1006,'2026-09-08 08:00:59.000',0.08216755975764903,0.07028739890420786,9.812485453401374,-0.035129752723008174,-0.027996756115940814,-0.018187007921104798,31.220708,121.46088499999999,NULL,4,147.5),(61,1,501,1006,'2026-09-08 08:01:00.000',0.07725910043542532,0.06824245039807365,9.811689403355906,-0.032934483975257674,-0.027571259962235556,-0.01700081872623173,31.22072,121.4609,NULL,4,150),(62,1,501,1006,'2026-09-08 08:01:01.000',0.07114864432940565,0.0655284790060477,9.810880787731794,-0.029481869707670735,-0.026441444027581182,-0.015677015826559153,31.220731999999998,121.460915,NULL,4,152.5),(63,1,501,1006,'2026-09-08 08:01:02.000',0.06395032683579434,0.06217448178837815,9.810061392432159,-0.024896174789427856,-0.024636169949519778,-0.014226314789636036,31.220744,121.46092999999999,NULL,4,155),(64,1,501,1006,'2026-09-08 08:01:03.000',0.055799613690920194,0.05821717477590365,9.809233027168045,-0.019342445395674243,-0.022201554236508145,-0.012660458364294776,31.220755999999998,121.460945,NULL,4,157.5),(65,1,501,1006,'2026-09-08 08:01:04.000',0.04685065502821313,0.05370055871794896,9.8083975214615,-0.01302056874319457,-0.01919979020172938,-0.010992121428571854,31.220768,121.46096,NULL,4,160),(66,1,501,1006,'2026-09-08 08:01:05.000',0.03727327377564035,0.048675396793897104,9.8075567206049,-0.00615807884370009,-0.015707559207962407,-0.009234808392476913,31.220779999999998,121.46097499999999,NULL,4,162.5),(67,1,501,1006,'2026-09-08 08:01:06.000',0.027249647320334813,0.043198610577802624,9.806712481585464,0.0009980327933264536,-0.0118140718089477,-0.007402743886087111,31.220792,121.46099,NULL,4,165),(68,1,501,1006,'2026-09-08 08:01:07.000',0.016970747369343776,0.037332601533562736,9.805866668983908,0.008190206762895936,-0.007618788827141627,-0.005510757617795666,31.220803999999998,121.461005,NULL,4,167.5),(69,1,501,1006,'2026-09-08 08:01:08.000',0.006632607667092763,0.031144506218405057,9.805021150856353,0.015159585721504302,-0.0032288805839155157,-0.003574164334733392,31.220816,121.46101999999999,NULL,4,170),(70,1,501,1006,'2026-09-08 08:01:09.000',-0.003567507401292235,0.02470539417390021,9.804177794608545,0.02165533105891603,0.0012435108127351823,-0.0016086398570277877,31.220827999999997,121.461035,NULL,4,172.5),(71,1,501,1006,'2026-09-08 08:01:10.000',-0.01343495835213742,0.018089418176679178,9.80333846287152,0.027443650963470886,0.00568413618692506,0.0003699058106556937,31.22084,121.46105,NULL,4,175),(72,1,501,1006,'2026-09-08 08:01:11.000',-0.02278153484964509,0.011372927097150442,9.802505009387806,0.03231621494703197,0.009979557839575015,0.0023454572631868985,31.220851999999997,121.46106499999999,NULL,4,177.5),(73,1,501,1006,'2026-09-08 08:01:12.000',-0.031429134219082604,0.004633552066802847,9.801679274917253,0.03609765197795088,0.014020047363582155,0.004302023332211954,31.220864,121.46108,NULL,4,180),(74,1,501,1006,'2026-09-08 08:01:13.000',-0.0392132422495093,-0.0020507230223125914,9.800863083171558,0.03865186235277313,0.017702388703518642,0.0062237665272088264,31.220876,121.461095,NULL,4,182.5),(75,1,501,1006,'2026-09-08 08:01:14.000',-0.045986148177549,-0.008602495472522228,9.800058236786416,0.03988691613276601,0.02093251485448604,0.008095131232592463,31.220888,121.46110999999999,NULL,4,185),(76,1,501,1006,'2026-09-08 08:01:15.000',-0.05161983094518769,-0.014945870922167613,9.79926651334023,0.03975836184304498,0.02362791084450978,0.009900969623173586,31.2209,121.461125,NULL,4,187.5),(77,1,501,1006,'2026-09-08 08:01:16.000',-0.05600846025701657,-0.021007372488050582,9.798489661428171,0.03827082634915502,0.025719721615247767,0.011626664278744476,31.220912,121.46114,NULL,4,190),(78,1,501,1006,'2026-09-08 08:01:17.000',-0.05907046349986538,-0.026716820939777508,9.79772939680024,0.035477848329101606,0.02715451095428711,0.01325824650528339,31.220924,121.46115499999999,NULL,4,192.5),(79,1,501,1006,'2026-09-08 08:01:18.000',-0.060750118082898506,-0.03200817528662429,9.796987398571863,0.03147995133442783,0.027895626546341364,0.014782509405022952,31.220936,121.46117,NULL,4,195),(80,1,501,1006,'2026-09-08 08:01:19.000',-0.06101863804273721,-0.036820323635384074,9.796265305515426,0.026421025793816708,0.027924136272524106,0.016187114780132846,31.220948,121.461185,NULL,4,197.5),(81,1,501,1006,'2026-09-08 08:01:20.000',-0.059874733654307274,-0.04109781477803948,9.795564712440882,0.020483150176444385,0.027239311839528192,0.01746069300468136,31.220959999999998,121.46119999999999,NULL,4,200),(82,1,501,1006,'2026-09-08 08:01:21.000',-0.05734463310024871,-0.044791521683770055,9.79488716667346,0.01388003770933705,0.025858647384193825,0.01859293505645878,31.220972,121.461215,NULL,4,202.5),(83,1,501,1006,'2026-09-08 08:01:22.000',-0.053481565778071116,-0.04785922889210934,9.794234164636267,0.006849344511399391,0.02381741257820368,0.019574675963707912,31.220983999999998,121.46123,NULL,4,205),(84,1,501,1006,'2026-09-08 08:01:23.000',-0.04836471735881719,-0.05026613672306488,9.793607148545284,-0.0003558840138632659,0.021167751649039175,0.020397968991299392,31.220996,121.46124499999999,NULL,4,207.5),(85,1,501,1006,'2026-09-08 08:01:24.000',-0.042097677047668536,-0.05198527622461147,9.793007503224107,-0.00747632066951706,0.01797735133309815,0.02105614996584917,31.221007999999998,121.46126,NULL,4,210),(86,1,501,1006,'2026-09-08 08:01:25.000',-0.03480640743341862,-0.05299782985601096,9.792436553045425,-0.014255690047726767,0.014327711788688172,0.021543891219096396,31.22102,121.461275,NULL,4,212.5),(87,1,501,1006,'2026-09-08 08:01:26.000',-0.02663677665561874,-0.05329335404387835,9.791895559006031,-0.020449992273725758,0.01031206463917299,0.021857244712895144,31.221031999999997,121.46128999999999,NULL,4,215),(88,1,501,1006,'2026-09-08 08:01:27.000',-0.017751701182665915,-0.05286990093304489,9.791385715941784,-0.025836284934570602,0.006032991330761056,0.02199367399674337,31.221044,121.461305,NULL,4,217.5),(89,1,501,1006,'2026-09-08 08:01:28.000',-0.00832795511355675,-0.051734037871737436,9.790908149888706,-0.03022070711763295,0.0015998026450189027,0.021952074739167635,31.221055999999997,121.46132,NULL,4,220),(90,1,501,1006,'2026-09-08 08:01:29.000',0.0014472915586119742,-0.04990076440568917,9.790463915596023,-0.03344545676140695,-0.0028742536924027486,0.02173278366677176,31.221068,121.46133499999999,NULL,4,222.5),(91,1,501,1006,'2026-09-08 08:01:30.000',0.01138013797975136,-0.047393327793591705,9.79005399419666,-0.03539447019310245,-0.007274885973985164,0.0213375758385919,31.22108,121.46135,NULL,4,225),(92,1,501,1006,'2026-09-08 08:01:31.000',0.021273749044863486,-0.04424293928183193,9.78967929104031,-0.0359975994377793,-0.011489678141526901,0.020769650277820833,31.221092,121.461365,NULL,4,227.5),(93,1,501,1006,'2026-09-08 08:01:32.000',0.030932209290881998,-0.04048839457492044,9.789340633693884,-0.03523313695127532,-0.015410961503054684,0.020033604077206068,31.221104,121.46137999999999,NULL,4,230),(94,1,501,1006,'2026-09-08 08:01:33.000',0.040164358657267606,-0.036175603094924604,9.789038770113763,-0.03312859690792807,-0.01893856517620719,0.019135395187726396,31.221116,121.461395,NULL,4,232.5),(95,1,501,1006,'2026-09-08 08:01:34.000',0.048787535054287436,-0.03135703172458963,9.78877436699385,-0.029759724923350363,-0.021982374996823865,0.01808229419175527,31.221128,121.46141,NULL,4,235),(96,1,501,1006,'2026-09-08 08:01:35.000',0.056631150502624454,-0.026091069761352094,9.788548008293132,-0.025247771853851027,-0.02446463552431027,0.016882825451084743,31.22114,121.46142499999999,NULL,4,237.5),(97,1,501,1006,'2026-09-08 08:01:36.000',0.06354003086476272,-0.02044132276064982,9.788360193945937,-0.019755129792631353,-0.026321936338055484,0.015546698106189314,31.221152,121.46144,NULL,4,240),(98,1,501,1006,'2026-09-08 08:01:37.000',0.0693774538147608,-0.014475843805306766,9.788211338757792,-0.013479487329928862,-0.02750683188409918,0.014084727485258568,31.221163999999998,121.461455,NULL,4,242.5),(99,1,501,1006,'2026-09-08 08:01:38.000',0.07402782559803124,-0.008266311492955007,9.788101771489282,-0.00664671443823707,-0.027989053492363143,0.01250874755915553,31.221176,121.46146999999999,NULL,4,245),(100,1,501,1006,'2026-09-08 08:01:39.000',0.07739894420102977,-0.0018871645763233426,9.78803173412995,0.000497266933531829,-0.027756282602942356,0.010831515150937561,31.221187999999998,121.461485,NULL,4,247.5),(101,1,501,1006,'2026-09-08 08:01:40.000',0.07942380464402624,0.004585296286001838,9.788001381363845,0.007695333967192189,-0.02681446544905477,0.009066606675318644,31.2212,121.46149999999999,NULL,4,250),(102,1,501,1006,'2026-09-08 08:01:41.000',0.08006191107000042,0.011073828814362304,9.788010780227888,0.014688417218848115,-0.025187661157937545,0.007228308243919227,31.221211999999998,121.46151499999999,NULL,4,252.5),(103,1,501,1006,'2026-09-08 08:01:42.000',0.0793000699538553,0.017501180309191868,9.788059909963806,0.021224824924495185,-0.022917427150018193,0.005331500025850323,31.221224,121.46153,NULL,4,255),(104,1,501,1006,'2026-09-08 08:01:43.000',0.0771526489097166,0.0237910185186017,9.788148662063994,0.027069301771636647,-0.020061757536605045,0.0033915357996790667,31.221235999999998,121.46154499999999,NULL,4,257.5),(105,1,501,1006,'2026-09-08 08:01:44.000',0.07366129603140305,0.02986885092761126,9.788276840511147,0.032011496097864967,-0.016693601635188026,0.0014241186717464495,31.221248,121.46155999999999,NULL,4,260),(106,1,501,1006,'2026-09-08 08:01:45.000',0.06889412525757778,0.03566292136533329,9.788444162211192,0.03587353076898093,-0.012899000447518152,-0.0005548260331604918,31.221259999999997,121.461575,NULL,4,262.5),(107,1,501,1006,'2026-09-08 08:01:46.000',0.06294438370205921,0.04110507310170919,9.788650257618533,0.038516405249163985,-0.008774888704940654,-0.00252927967989124,31.221272,121.46158999999999,NULL,4,265),(108,1,501,1006,'2026-09-08 08:01:47.000',0.0559286270268175,0.04613156801154362,9.788894671552214,0.03984499844289415,-0.0044266186286859195,-0.0044832599863182734,31.221283999999997,121.46160499999999,NULL,4,267.5),(109,1,501,1006,'2026-09-08 08:01:48.000',0.047984438561940214,0.050683851915692635,9.789176864201234,0.03981149224869313,0.00003473133826556857,-0.006400950392462761,31.221296,121.46162,NULL,4,270),(110,1,501,1006,'2026-09-08 08:01:49.000',0.039267736804951464,0.0547092568608915,9.789496212316777,0.03841709260574683,0.004495194078133753,-0.00826682808817673,31.221308,121.46163499999999,NULL,4,272.5),(111,1,501,1006,'2026-09-08 08:01:50.000',0.029949723986601787,0.05816163186297758,9.789852010588705,0.035711986090309344,0.008840825137738813,-0.010065789663057068,31.22132,121.46164999999999,NULL,4,275),(112,1,501,1006,'2026-09-08 08:01:51.000',0.020213535413992213,0.06100189450394545,9.790243473203306,0.03179353362404968,0.012960613488923928,-0.011783273361514409,31.221332,121.461665,NULL,4,277.5),(113,1,501,1006,'2026-09-08 08:01:52.000',0.0102506551572258,0.06319849673090187,9.790669735578838,0.026802766305541806,0.01674931735336494,-0.013405376953398338,31.221344,121.46167999999999,NULL,4,280),(114,1,501,1006,'2026-09-08 08:01:53.000',0.0002571682181068541,0.06472779924298529,9.791129856275035,0.020919309485282395,0.020110152649393503,-0.014918970266071745,31.221356,121.46169499999999,NULL,4,282.5),(115,1,501,1006,'2026-09-08 08:01:54.000',-0.009570077480740574,0.06557434995812883,9.79162281907237,0.014354917774541398,0.022957265383294886,-0.016311801467039328,31.221368,121.46171,NULL,4,285),(116,1,501,1006,'2026-09-08 08:01:55.000',-0.019037324183191703,0.06573106321181327,9.792147535216465,0.007345853672968183,0.025217924826773562,-0.017572596236822006,31.22138,121.46172499999999,NULL,4,287.5),(117,1,501,1006,'2026-09-08 08:01:56.000',-0.027957697065085396,0.06519929754064421,9.792702845822713,0.0001443841198026756,0.026834381454917962,-0.018691149029319,31.221391999999998,121.46173999999999,NULL,4,290),(118,1,501,1006,'2026-09-08 08:01:57.000',-0.03615486245979213,0.06398883113018221,9.793287524435783,-0.0069902989791775835,0.027765342182834413,-0.019658405680947476,31.221404,121.461755,NULL,4,292.5),(119,1,501,1006,'2026-09-08 08:01:58.000',-0.04346647995838632,0.06211773524413064,9.793900279738352,-0.013801407464848389,0.02798702521539067,-0.020466536699877306,31.221415999999998,121.46176999999999,NULL,4,295),(120,1,501,1006,'2026-09-08 08:01:59.000',-0.04974738083225978,0.059612147185774476,9.794539758403111,-0.020043799123411837,0.027493767563476188,-0.021109000642118694,31.221428,121.46178499999999,NULL,4,297.5),(121,1,501,1006,'2026-09-08 08:02:00.000',-0.05487241058120979,0.05650594555755475,9.795204548081706,-0.025492800729681304,0.026298169707512385,-0.021580597061462807,31.221439999999998,121.4618,NULL,2,300),(122,1,501,1006,'2026-09-08 08:02:01.000',-0.05873887998230019,0.05284033176616789,9.795893180524049,-0.0299522943801526,0.02443077371272112,-0.02187750860467029,31.221452,121.46181499999999,NULL,2,302.5),(123,1,501,1006,'2026-09-08 08:02:02.000',-0.061268576675533856,0.04866332285431193,9.796604134821079,-0.033261776076365844,0.021939283018836322,-0.02199733191116679,31.221463999999997,121.46182999999999,NULL,2,305),(124,1,501,1006,'2026-09-08 08:02:03.000',-0.062409297921664796,0.04402916181245877,9.797335840763834,-0.03530213250934366,0.01888734383506849,-0.021939097067126746,31.221476,121.461845,NULL,2,307.5),(125,1,501,1006,'2026-09-08 08:02:04.000',-0.06213587453706646,0.038997652521853894,9.798086682311409,-0.035999928129796306,0.015352919270115799,-0.02170327545647383,31.221487999999997,121.46185999999999,NULL,2,310),(126,1,501,1006,'2026-09-08 08:02:05.000',-0.06045066596710294,0.03363342739126256,9.79885500116012,-0.03533004820588008,0.011426297730774975,-0.02129177594524775,31.2215,121.46187499999999,NULL,2,312.5),(127,1,501,1006,'2026-09-08 08:02:06.000',-0.05738351680809707,0.02800515656378458,9.799639100406042,-0.03331660274081587,0.00720778646547234,-0.02070792943022324,31.221512,121.46189,NULL,4,315),(128,1,501,1006,'2026-09-08 08:02:07.000',-0.052991175626252336,0.022184708276510284,9.80043724829276,-0.030032058716990738,0.002805149172144766,-0.019956461876852936,31.221524,121.46190499999999,NULL,4,317.5),(129,1,501,1006,'2026-09-08 08:02:08.000',-0.04735618744354736,0.016246270546343103,9.801247682036127,-0.025594631898404024,-0.001669146872112608,-0.019043456064779474,31.221536,121.46191999999999,NULL,4,320),(130,1,501,1006,'2026-09-08 08:02:09.000',-0.04058528155979994,0.010265444822834672,9.802068611717536,-0.020164032064478997,-0.006100803836366076,-0.017976302350568973,31.221548,121.461935,NULL,4,322.5),(131,1,501,1006,'2026-09-08 08:02:10.000',-0.032807286255253656,0.004318322587718864,9.802898224237119,-0.013935714810782792,-0.01037661312345396,-0.01676363884621873,31.22156,121.46194999999999,NULL,4,325),(132,1,501,1006,'2026-09-08 08:02:11.000',-0.024170611175938366,-0.0015194439131148859,9.803734687318148,-0.0071338468031403035,-0.014387347332648587,-0.01541528149766619,31.221572,121.46196499999999,NULL,4,327.5),(133,1,501,1006,'2026-09-08 08:02:12.000',-0.014840346663539538,-0.007173565548682268,9.804576153553793,-0.000003237676409442898,-0.018030550520930513,-0.013942144629281008,31.221584,121.46198,NULL,4,330),(134,1,501,1006,'2026-09-08 08:02:13.000',-0.004995036787040092,-0.012572023601808802,9.805420764487286,0.007199471038779065,-0.021213155484441866,-0.012356152597495644,31.221595999999998,121.46199499999999,NULL,4,332.5),(135,1,501,1006,'2026-09-08 08:02:14.000',0.00517681078168863,-0.017645949497367013,9.806266654716504,0.014215042837310845,-0.023853861200530135,-0.01067014326869707,31.221608,121.46200999999999,NULL,4,335),(136,1,501,1006,'2026-09-08 08:02:15.000',0.015480409756834915,-0.022330466302918725,9.807111956013879,0.02079097655797707,-0.025885209697595408,-0.008897764102681081,31.221619999999998,121.462025,NULL,4,337.5),(137,1,501,1006,'2026-09-08 08:02:16.000',0.025718502987595974,-0.026565481807293623,9.80795480145255,0.026690594286534926,-0.027255309298200955,-0.00705336168282544,31.221632,121.46203999999999,NULL,4,340),(138,1,501,1006,'2026-09-08 08:02:17.000',0.03569521846051676,-0.030296423568383905,9.808793329529655,0.031701559755902074,-0.027929160214455385,-0.0051518655871830715,31.221643999999998,121.46205499999999,NULL,4,342.5),(139,1,501,1006,'2026-09-08 08:02:18.000',0.045219898104469046,-0.033474907023383835,9.809625688277626,0.03564352065323402,-0.027889548632757905,-0.003208667540505405,31.221656,121.46207,NULL,4,345),(140,1,501,1006,'2026-09-08 08:02:19.000',0.05411082447980505,-0.036059328564368824,9.810450039354432,0.03837459977556032,-0.027137486448124654,-0.0012394968254033918,31.221667999999998,121.46208499999999,NULL,4,347.5),(141,1,501,1006,'2026-09-08 08:02:20.000',0.06219877243149876,-0.03801537638970615,9.811264562103737,0.03979650140735785,-0.025692185414892075,0.0007397070388650073,31.22168,121.46209999999999,NULL,4,350),(142,1,501,1006,'2026-09-08 08:02:21.000',0.06933031621127939,-0.03931645293634246,9.812067457575978,0.03985804913372223,-0.02359056637412902,0.0027129233193750185,31.221691999999997,121.462115,NULL,4,352.5),(143,1,501,1006,'2026-09-08 08:02:22.000',0.07537082735881147,-0.039944003767497266,9.812856952501523,0.03855702775782801,-0.02088631609475549,0.004664179749902035,31.221704,121.46212999999999,NULL,4,355),(144,1,501,1006,'2026-09-08 08:02:23.000',0.08020710468328048,-0.03988774892178331,9.8136313032071,0.03594026302925119,-0.017648515821771175,0.006577681818973244,31.221715999999997,121.46214499999999,NULL,4,357.5),(145,1,501,1006,'2026-09-08 08:02:24.000',0.08374958488587031,-0.039145813909587365,9.814388799466856,0.032101936313609615,-0.013959876565922366,0.008437940619077383,31.221728,121.46216,NULL,4,0),(146,1,501,1006,'2026-09-08 08:02:25.000',0.08593409056970398,-0.037724758756421096,9.815127768279563,0.027180194861138728,-0.00991462621509805,0.010229898222152832,31.22174,121.46217499999999,NULL,4,2.5),(147,1,501,1006,'2026-09-08 08:02:26.000',0.08672308143628496,-0.035639504726212405,9.815846577563581,0.021352179675823084,-0.005616102442109679,0.011939049566497925,31.221752,121.46218999999999,NULL,4,5),(148,1,501,1006,'2026-09-08 08:02:27.000',0.08610638418918064,-0.03291315959524629,9.816543639761482,0.014827649939678656,-0.0011741128990682744,0.013551559868485717,31.221764,121.462205,NULL,4,7.5),(149,1,501,1006,'2026-09-08 08:02:28.000',0.08410138686640518,-0.029576743574714435,9.817217415346299,0.007841433458909267,0.0032978698666627703,0.015054376608690124,31.221776,121.46221999999999,NULL,4,10),(150,1,501,1006,'2026-09-08 08:02:29.000',0.08075269380306768,-0.02566881918175782,9.817866416221731,0.0006449748519307273,0.00768560711785193,0.016435335185947787,31.221788,121.46223499999999,NULL,4,12.5),(151,1,501,1006,'2026-09-08 08:02:30.000',0.07613124798028809,-0.021235029520959472,9.818489209008735,-0.006502714327098263,0.011877012205435916,0.01768325738413566,31.221799999999998,121.46225,NULL,4,15),(152,1,501,1006,'2026-09-08 08:02:31.000',0.0703329379386143,-0.016327550546407187,9.819084418211277,-0.013344377810336297,0.015765013870531395,0.01878804185462109,31.221812,121.46226499999999,NULL,4,17.5),(153,1,501,1006,'2026-09-08 08:02:32.000',0.06347671652025355,-0.011004463915310299,9.819650729254247,-0.019633773662881035,0.019250291426131654,0.019740745881971562,31.221823999999998,121.46227999999999,NULL,4,20),(154,1,501,1006,'2026-09-08 08:02:33.000',0.055702268257006096,-0.005329058005128909,9.820186891386822,-0.0251445369066991,0.022243811947086762,0.02053365777106861,31.221836,121.462295,NULL,4,22.5),(155,1,501,1006,'2026-09-08 08:02:34.000',0.047167271052915724,0.0006309344643559214,9.820691720444854,-0.02967832674247007,0.0246691046547499,0.02116035926968595,31.221847999999998,121.46230999999999,NULL,4,25),(156,1,501,1006,'2026-09-08 08:02:35.000',0.038044305749526275,0.006804152995156108,9.821164101466229,-0.03307196513836942,0.02646421439614879,0.02161577752125021,31.22186,121.46232499999999,NULL,4,27.5),(157,1,501,1006,'2026-09-08 08:02:36.000',0.02851747405188643,0.01311647019634224,9.821602991153341,-0.03520330985705806,0.027583284315210357,0.0218962261272508,31.221871999999998,121.46234,NULL,4,30),(158,1,501,1006,'2026-09-08 08:02:37.000',0.018778791000262134,0.019491886588516513,9.822007420177329,-0.035995650541652754,0.02799772728601653,0.02199943498691793,31.221884,121.46235499999999,NULL,4,32.5),(159,1,501,1006,'2026-09-08 08:02:38.000',0.009024422584217854,0.02585344851435229,9.822376495318926,-0.03542046963881958,0.027696956183321172,0.0219245686726304,31.221895999999997,121.46236999999999,NULL,4,35),(160,1,501,1006,'2026-09-08 08:02:39.000',-0.0005491578740029002,0.03212417806156801,9.82270940144121,-0.03349846878914334,0.026688654335251333,0.021672233192312866,31.221908,121.462385,NULL,4,37.5),(161,1,501,1006,'2026-09-08 08:02:40.000',-0.009749019350348937,0.03822800375830317,9.823005403289926,-0.030298823743414464,0.024998579249361472,0.021244471084084116,31.221919999999997,121.46239999999999,NULL,4,40),(162,1,501,1006,'2026-09-08 08:02:41.000',-0.018389553429939816,0.04409068079032824,9.823263847117342,-0.025936694621535104,0.022669904625943555,0.020644744882862835,31.221932,121.462415,NULL,4,42.5),(163,1,501,1006,'2026-09-08 08:02:42.000',-0.026296111320467302,0.04964068961498624,9.823484162126132,-0.0205690811236362,0.01976211746714816,0.01987790909276114,31.221944,121.46243,NULL,4,45),(164,1,501,1006,'2026-09-08 08:02:43.000',-0.033308426394390606,0.054810102106700155,9.823665861730023,-0.014389171870696991,0.01634949845574185,0.018950170892136027,31.221956,121.46244499999999,NULL,4,47.5),(165,1,501,1006,'2026-09-08 08:02:44.000',-0.039283755283081756,0.05953540476017484,9.82380854462847,-0.007619391250542245,0.012519224422883906,0.017869039889373294,31.221968,121.46246,NULL,4,50),(166,1,501,1006,'2026-09-08 08:02:45.000',-0.04409967605347257,0.06375826899532087,9.823911895692968,-0.0005033940238680008,0.00836914137820511,0.016643267336107326,31.22198,121.462475,NULL,4,52.5),(167,1,501,1006,'2026-09-08 08:02:46.000',-0.047656488707983086,0.06742625924619161,9.823975686663038,0.006702704183330827,0.004005264991100056,0.015282775289917392,31.221992,121.46248999999999,NULL,4,55),(168,1,501,1006,'2026-09-08 08:02:47.000',-0.04987917103028251,0.07049347026713296,9.823999776650368,0.013739544872937288,-0.00046092762547858475,0.013798576299895476,31.222004,121.462505,NULL,4,57.5),(169,1,501,1006,'2026-09-08 08:02:48.000',-0.050718851500451995,0.07292108594382911,9.823984112449967,0.020353861383816473,-0.004915345646168158,0.012202684265193468,31.222016,121.46252,NULL,4,60),(170,1,501,1006,'2026-09-08 08:02:49.000',-0.0501537704531434,0.07467785284465206,9.823928728657688,0.026307594346388803,-0.009244199032759028,0.010508017188108312,31.222027999999998,121.46253499999999,NULL,4,62.5),(171,1,501,1006,'2026-09-08 08:02:50.000',-0.048189710666428354,0.0757404627772484,9.823833747593806,0.031386459803516384,-0.013336905350020427,0.0087282926088735,31.22204,121.46255,NULL,4,65),(172,1,501,1006,'2026-09-08 08:02:51.000',-0.044859888951255936,0.07609383971416822,9.823699379032872,0.035407661617924385,-0.017088914641918036,0.006877916568563593,31.222051999999998,121.462565,NULL,4,67.5),(173,1,501,1006,'2026-09-08 08:02:52.000',-0.040224310858625816,0.07573132760628627,9.823525919740401,0.038226470584816326,-0.020404380205537004,0.004971866998905275,31.222064,121.46257999999999,NULL,4,70),(174,1,501,1006,'2026-09-08 08:02:53.000',-0.03436860112734687,0.07465477679982263,9.823313752817441,0.039741433457357346,-0.023198607036633394,0.0030255724829000687,31.222075999999998,121.462595,NULL,4,72.5),(175,1,501,1006,'2026-09-08 08:02:54.000',-0.027402332754015893,0.0728745279974746,9.823063346854456,0.03989802440422679,-0.025400215400211566,0.0010547873676351812,31.222088,121.46261,NULL,4,75),(176,1,501,1006,'2026-09-08 08:02:55.000',-0.019456887377870335,0.0704092939417179,9.822775254896397,0.03869060747769941,-0.026952964256779864,-0.0009245357598144974,31.222099999999998,121.46262499999999,NULL,4,77.5),(177,1,501,1006,'2026-09-08 08:02:56.000',-0.01068288884446129,0.06728594023377071,9.822450113221262,0.03616263946002565,-0.02781718796407075,-0.0028963752011443196,31.222112,121.46264,NULL,4,80),(178,1,501,1006,'2026-09-08 08:02:57.000',-0.0012472601641951887,0.06353916792010444,9.822088639934803,0.03240510578735959,-0.027970809553057644,-0.004844769835001202,31.222123999999997,121.462655,NULL,4,82.5),(179,1,501,1006,'2026-09-08 08:02:58.000',0.008670038548725181,0.05921110166500508,9.821691633384534,0.02755324584472598,-0.027409904693693515,-0.006753948314822712,31.222136,121.46266999999999,NULL,4,85),(180,1,501,1006,'2026-09-08 08:02:59.000',0.018879527328789746,0.05435078846819953,9.821259970396495,0.021781685493667845,-0.026148801943622138,-0.008608456730537664,31.222147999999997,121.462685,NULL,4,87.5),(181,1,501,1006,'2026-09-08 08:03:00.000',0.029185909981260787,0.04901361296717132,9.820794604338708,0.015298152020353162,-0.024219716718965282,-0.010393283700766255,31.22216,121.4627,NULL,4,90),(182,1,501,1006,'2026-09-08 08:03:01.000',0.03939189160505038,0.04326063637145148,9.820296563015575,0.008335997712772578,-0.021671928337560556,-0.012093981882956665,31.222172,121.46271499999999,NULL,4,92.5),(183,1,501,1006,'2026-09-08 08:03:02.000',0.04930203531870951,0.037157866998687505,9.819766946397865,0.0011458011549188658,-0.01857052115743707,-0.013696784917890219,31.222184,121.46273,NULL,4,95),(184,1,501,1006,'2026-09-08 08:03:03.000',0.05872658272463308,0.0307754712085327,9.819206924193344,-0.006013651479776753,-0.014994721968691841,-0.015188718861943786,31.222196,121.462745,NULL,4,97.5),(185,1,501,1006,'2026-09-08 08:03:04.000',0.0674851633560709,0.024186934250363303,9.81861773326335,-0.012884680538707708,-0.011035876110811893,-0.016557707205117265,31.222208,121.46275999999999,NULL,4,100),(186,1,501,1006,'2026-09-08 08:03:05.000',0.07541032052382571,0.01746818114582375,9.818000674891074,-0.01921998717498042,-0.006795114016401765,-0.01779266862475407,31.22222,121.462775,NULL,4,102.5),(187,1,501,1006,'2026-09-08 08:03:06.000',0.08235078457212748,0.01069666820991113,9.81735711190756,-0.02479155401122237,-0.0023807677904680268,-0.01888360668368389,31.222231999999998,121.46279,NULL,4,105),(188,1,501,1006,'2026-09-08 08:03:07.000',0.08817442949576862,0.003950456168896228,9.81668846568176,-0.0293988518338063,0.002094396180137877,-0.019821690746722995,31.222244,121.46280499999999,NULL,4,107.5),(189,1,501,1006,'2026-09-08 08:03:08.000',0.09277085506648021,-0.00269272394442795,9.815996212981307,-0.03287605694601257,0.006516057892927639,-0.020599327460550758,31.222255999999998,121.46282,NULL,4,110),(190,1,501,1006,'2026-09-08 08:03:09.000',0.09605354394446543,-0.009156400850587689,9.81528188271094,-0.035098019416544654,0.010771264083768654,-0.021210222218366107,31.222268,121.462835,NULL,4,112.5),(191,1,501,1006,'2026-09-08 08:03:10.000',0.09796155156759595,-0.015366277819817219,9.814547052535772,-0.03598476741700651,0.01475131366695314,-0.02164943011179614,31.222279999999998,121.46284999999999,NULL,4,115),(192,1,501,1006,'2026-09-08 08:03:11.000',0.0984606957532801,-0.021251121171043937,9.81379334539687,-0.035504385530345156,0.018354534551527156,-0.02191339595762495,31.222292,121.462865,NULL,4,117.5),(193,1,501,1006,'2026-09-08 08:03:12.000',0.09754422273753158,-0.026743611757425637,9.81302242592684,-0.03367416343553307,0.02148888089890327,-0.021999983075344978,31.222303999999998,121.46288,NULL,4,120),(194,1,501,1006,'2026-09-08 08:03:13.000',0.09523293662073355,-0.03178114916978041,9.81223599677333,-0.030559973625573195,0.024074284473686265,-0.021908490582589934,31.222316,121.46289499999999,NULL,4,122.5),(195,1,501,1006,'2026-09-08 08:03:14.000',0.09157478968954405,-0.03630659896069017,9.811435794838564,-0.026273900555705963,0.026044700021435385,-0.021639659068450993,31.222327999999997,121.46291,NULL,4,125),(196,1,501,1006,'2026-09-08 08:03:15.000',0.08664394163385124,-0.04026897388067027,9.81062358744325,-0.020970206552402428,0.02734979242330331,-0.02119566459875317,31.22234,121.462925,NULL,4,127.5),(197,1,501,1006,'2026-09-08 08:03:16.000',0.08053930607023527,-0.04362404091523482,9.80980116842327,-0.014839779676249129,0.027956222528454675,-0.020580101101816597,31.222351999999997,121.46293999999999,NULL,4,130),(198,1,501,1006,'2026-09-08 08:03:17.000',0.07338261281566295,-0.04633484680832464,9.808970354167839,-0.008103263368634558,0.02784849881711831,-0.01979795127728162,31.222364,121.462955,NULL,4,132.5),(199,1,501,1006,'2026-09-08 08:03:18.000',0.06531602383082584,-0.048372155742560125,9.808132979607826,-0.0010031151567595118,0.02702937313817146,-0.01885554626347726,31.222376,121.46297,NULL,4,135),(200,1,501,1006,'2026-09-08 08:03:19.000',0.05649934948619957,-0.04971479390823103,9.80729089416315,0.006205119763669413,0.025519770411968002,-0.017760514389806935,31.222388,121.46298499999999,NULL,4,137.5),(201,1,501,1006,'2026-09-08 08:03:20.000',0.04710691962466998,-0.050349896818003906,9.806445957658159,0.013262005990956642,0.02335825409418229,-0.016521719428976872,31.2224,121.463,NULL,4,140),(202,1,501,1006,'2026-09-08 08:03:21.000',0.03732417064938556,-0.0502730563994279,9.805600036214033,0.01991355539440158,0.02060004105562632,-0.01514918884888683,31.222412,121.463015,NULL,4,142.5),(203,1,501,1006,'2026-09-08 08:03:22.000',0.02734401542218936,-0.04948836610823543,9.80475499812728,0.025920368535663943,0.017315591043362555,-0.01365403264495046,31.222424,121.46302999999999,NULL,4,145),(204,1,501,1006,'2026-09-08 08:03:23.000',0.01736306700781604,-0.04800836353754004,9.803912709743432,0.03106625102077397,0.01358880675593783,-0.012048353409859967,31.222436,121.463045,NULL,4,147.5),(205,1,501,1006,'2026-09-08 08:03:24.000',0.007577790158862129,-0.0458538712364303,9.80307503133505,0.035165994667099534,0.009514890512599355,-0.01034514836873837,31.222448,121.46306,NULL,4,150),(206,1,501,1006,'2026-09-08 08:03:25.000',-0.001819344149634432,-0.04305373768118295,9.802243812993124,0.038072043429163226,0.005197912268802157,-0.00855820417265914,31.222459999999998,121.46307499999999,NULL,4,152.5),(207,1,501,1006,'2026-09-08 08:03:26.000',-0.010643625886967684,-0.03964448154850609,9.801420890540994,0.03967980416644515,0.0007481511041092414,-0.006701985302130677,31.222472,121.46309,NULL,4,155),(208,1,501,1006,'2026-09-08 08:03:27.000',-0.01872172111813964,-0.03566984360829352,9.800608081479748,0.039931411110513806,-0.003720721904673476,-0.004791516983867388,31.222483999999998,121.463105,NULL,4,157.5),(209,1,501,1006,'2026-09-08 08:03:28.000',-0.025895064397859588,-0.03118025166921124,9.799807180974103,0.0388178085425525,-0.008094547460403403,-0.002842263568581549,31.222496,121.46311999999999,NULL,4,160),(210,1,501,1006,'2026-09-08 08:03:29.000',-0.03202296202424003,-0.02623220506055712,9.799019957887623,0.03637907672253299,-0.0122615942943046,-0.0008700033542710465,31.222507999999998,121.463135,NULL,4,162.5),(211,1,501,1006,'2026-09-08 08:03:30.000',-0.03698534542729931,-0.020887586105544684,9.798248150876013,0.032702989339345435,-0.01611541338963761,0.001109299131749847,31.22252,121.46315,NULL,4,165),(212,1,501,1006,'2026-09-08 08:03:31.000',-0.04068512081367732,-0.01521290692272019,9.797493464547138,0.027921854401462082,-0.01955755726794952,0.0030796223582592306,31.222531999999998,121.46316499999999,NULL,4,167.5),(213,1,501,1006,'2026-09-08 08:03:32.000',-0.04305006908957452,-0.00927850067296724,9.796757565696236,0.02220775226931279,-0.022500094872564637,0.005025017476956401,31.222544,121.46318,NULL,4,170),(214,1,501,1006,'2026-09-08 08:03:33.000',-0.04403425888421303,-0.0031576670400668017,9.796042079624641,0.01576634221986951,-0.024867857805522083,0.006929737420956297,31.222555999999997,121.463195,NULL,4,172.5),(215,1,501,1006,'2026-09-08 08:03:34.000',-0.04361894502391195,0.0030742177150638126,9.795348586550165,0.008829460454658045,-0.026600360536869344,0.008778364369957423,31.222568,121.46320999999999,NULL,4,175),(216,1,501,1006,'2026-09-08 08:03:35.000',-0.04181293487570885,0.009340615359180269,9.794678618117027,0.0016467759602109828,-0.027653345533729366,0.01055593455031212,31.222579999999997,121.463225,NULL,4,177.5),(217,1,501,1006,'2026-09-08 08:03:36.000',-0.038652415392328554,0.015564753886328697,9.79403365401308,-0.005523195460694136,-0.02799991383815302,0.012248059359800764,31.222592,121.46324,NULL,4,180),(218,1,501,1006,'2026-09-08 08:03:37.000',-0.034200244243436394,0.021670558084825653,9.79341511870178,-0.012422395568244569,-0.027631212212653494,0.013841041836661292,31.222604,121.46325499999999,NULL,4,182.5),(219,1,501,1006,'2026-09-08 08:03:38.000',-0.02854471890500973,0.027583571216688446,9.792824378276128,-0.018802511596411046,-0.02655665929999366,0.015321987530111627,31.222616,121.46327,NULL,4,185),(220,1,501,1006,'2026-09-08 08:03:39.000',-0.021797847794117337,0.03323185666318954,9.792262737441522,-0.024433913409259003,-0.024803705019876207,0.01667890887491939,31.222628,121.463285,NULL,4,187.5),(221,1,501,1006,'2026-09-08 08:03:40.000',-0.014093157280507179,0.038546868633556476,9.791731436634198,-0.029113918240820054,-0.02241712934885182,0.017900822225156317,31.22264,121.46329999999999,NULL,4,190),(222,1,501,1006,'2026-09-08 08:03:41.000',-0.00558307748850333,0.043464281408977984,9.791231649281606,-0.03267408555789671,-0.019457898396417952,0.018977836761693175,31.222652,121.463315,NULL,4,192.5),(223,1,501,1006,'2026-09-08 08:03:42.000',0.003564041954923807,0.047924767096488276,9.79076447921079,-0.034986279492526105,-0.016001606999337364,0.01990123455377131,31.222663999999998,121.46333,NULL,4,195),(224,1,501,1006,'2026-09-08 08:03:43.000',0.013167227828697855,0.05187471249089911,9.79033095821048,-0.035967280647886686,-0.012136547618782694,0.020663541126589368,31.222676,121.46334499999999,NULL,4,197.5),(225,1,501,1006,'2026-09-08 08:03:44.000',0.023036426386950956,0.05526686638019998,9.789932043752291,-0.03558178129169529,-0.007961454871162007,0.021258585963693538,31.222687999999998,121.46336,NULL,4,200),(226,1,501,1006,'2026-09-08 08:03:45.000',0.032976224256696794,0.05806090947182382,9.78956861687606,-0.033843656135504885,-0.003582983309567331,0.02168155245443263,31.2227,121.463375,NULL,4,202.5),(227,1,501,1006,'2026-09-08 08:03:46.000',0.042789674351577336,0.060223940053715355,9.789241480243984,-0.030815462962610597,0.000887017112993462,0.021929016882176643,31.222711999999998,121.46338999999999,NULL,4,205),(228,1,501,1006,'2026-09-08 08:03:47.000',0.052282151934317206,0.061730869523901076,9.788951356367862,-0.026606191077730032,0.005334358299103589,0.02199897613770735,31.222724,121.463405,NULL,4,207.5),(229,1,501,1006,'2026-09-08 08:03:48.000',0.06126516537044588,0.06256472301292575,9.788698886013375,-0.021367338615199086,0.009645430991359264,0.02189086393345392,31.222735999999998,121.46342,NULL,4,210),(230,1,501,1006,'2026-09-08 08:03:49.000',0.06956004700232964,0.06271684147189788,9.788484626784873,-0.015287459889359657,0.013710106970069597,0.021605555387326895,31.222748,121.46343499999999,NULL,4,212.5),(231,1,501,1006,'2026-09-08 08:03:50.000',0.07700145191823764,0.06218698279109445,9.788309051893878,-0.00858537903634291,0.01742455232634302,0.02114535993904656,31.222759999999997,121.46345,NULL,4,215),(232,1,501,1006,'2026-09-08 08:03:51.000',0.083440596150168,0.060983320735696095,9.788172549113929,-0.0015023141986612067,0.020693879944274407,0.02051400265630462,31.222772,121.463465,NULL,4,217.5),(233,1,501,1006,'2026-09-08 08:03:52.000',0.08874817093289673,0.05912234172149323,9.788075419924164,0.0057068042847496,0.023434573433431794,0.019716594082077238,31.222783999999997,121.46347999999999,NULL,4,220),(234,1,501,1006,'2026-09-08 08:03:53.000',0.09281687599543977,0.05662864068936872,9.78801787884347,0.01278250921141137,0.025576620591232713,0.01875958886716125,31.222796,121.463495,NULL,4,222.5),(235,1,501,1006,'2026-09-08 08:03:54.000',0.09556352231078262,0.05353461855808672,9.7880000529567,0.01947013513684403,0.027065301894991713,0.01765073352278402,31.222808,121.46351,NULL,4,225),(236,1,501,1006,'2026-09-08 08:03:55.000',0.09693066315446817,0.04988008492563686,9.788021981633987,0.025528984173492385,0.027862588335835086,0.016399003716205087,31.22282,121.46352499999999,NULL,4,227.5),(237,1,501,1006,'2026-09-08 08:03:56.000',0.09688772155258171,0.04571177083570694,9.7880836164438,0.030740989075909664,0.027948112886208076,0.0150145316168726,31.222832,121.46354,NULL,4,230),(238,1,501,1006,'2026-09-08 08:03:57.000',0.09543159205422659,0.04108275751391946,9.788184821259906,0.03491856181451241,0.027319690784418,0.013508523881233435,31.222844,121.463555,NULL,4,232.5),(239,1,501,1006,'2026-09-08 08:03:58.000',0.09258670504990339,0.03605182799512606,9.788325372562015,0.03791134515573205,0.025993375345318235,0.011893170940071864,31.222856,121.46356999999999,NULL,4,235),(240,1,501,1006,'2026-09-08 08:03:59.000',0.08840455237401602,0.03068274949599985,9.788504959929453,0.03961162424886154,0.024003047871424963,0.01018154832265337,31.222868,121.463585,NULL,4,237.5),(241,1,501,1006,'2026-09-08 08:04:00.000',0.08296268347122636,0.025043495225135874,9.788723186726745,0.0399582034483108,0.02139955214036585,0.008387510816408756,31.22288,121.4636,NULL,4,240),(242,1,501,1006,'2026-09-08 08:04:01.000',0.07636319176629985,0.019205415055723755,9.788979570979631,0.038938608838506854,0.01824939557855183,0.0065255803188865565,31.222891999999998,121.46361499999999,NULL,4,242.5),(243,1,501,1006,'2026-09-08 08:04:02.000',0.06873072085269635,0.013242365104736814,9.789273546439544,0.03658953718919705,0.0146330503001561,0.004610828289759938,31.222904,121.46363,NULL,4,245),(244,1,501,1006,'2026-09-08 08:04:03.000',0.060210029511264924,0.007229806760000805,9.789604463834225,0.03299553518256889,0.010642897412092022,0.002658753754384303,31.222915999999998,121.463645,NULL,4,247.5),(245,1,501,1006,'2026-09-08 08:04:04.000',0.05096316320313454,0.0012438860664628817,9.789971592301706,0.02828595644882098,0.006380867098614274,0.0006851578464098785,31.222928,121.46365999999999,NULL,4,250),(246,1,501,1006,'2026-09-08 08:04:05.000',0.0411662873813294,-0.004639495379020253,9.79037412100448,0.022630305931131793,0.0019558347705995647,-0.0012939840950311641,31.222939999999998,121.463675,NULL,4,252.5),(247,1,501,1006,'2026-09-08 08:04:06.000',0.031006244583094512,-0.010345606771869294,9.790811160920313,0.016232139143451504,-0.0025191602039928776,-0.0032626518382505585,31.222952,121.46369,NULL,4,255),(248,1,501,1006,'2026-09-08 08:04:07.000',0.02067690266990606,-0.015801800463331413,9.791281746805737,0.009321735896163762,-0.006929802139751517,-0.005204909935313338,31.222963999999997,121.46370499999999,NULL,4,257.5),(249,1,501,1006,'2026-09-08 08:04:08.000',0.010375365668895572,-0.020938399292342275,9.791784839327876,0.0021478121734344146,-0.011163419277521926,-0.0071050367120626436,31.222976,121.46372,NULL,4,260),(250,1,501,1006,'2026-09-08 08:04:09.000',0.0002981213579673434,-0.025689548136861758,9.792319327359913,-0.005031431535535059,-0.015111862033310811,-0.008947651527745348,31.222987999999997,121.463735,NULL,4,262.5),(251,1,501,1006,'2026-09-08 08:04:10.000',-0.009362799025372614,-0.029994019368030183,9.79288403043511,-0.01195760326709927,-0.018674265726263333,-0.010717839274131209,31.223,121.46374999999999,NULL,4,265),(252,1,501,1006,'2026-09-08 08:04:11.000',-0.018423573808756918,-0.03379596244745455,9.79347770135399,-0.018381419505221215,-0.02175962721063639,-0.012401271106363184,31.223011999999997,121.463765,NULL,4,267.5),(253,1,501,1006,'2026-09-08 08:04:12.000',-0.02671218320822208,-0.037045588582919675,9.794099028938886,-0.024071677276558893,-0.02428912959058241,-0.013984320428278975,31.223024,121.46378,NULL,4,270),(254,1,501,1006,'2026-09-08 08:04:13.000',-0.03407177065962938,-0.039699782142681495,9.7947466409298,-0.02882357549916164,-0.02619815563190216,-0.015454173193356626,31.223036,121.46379499999999,NULL,4,272.5),(255,1,501,1006,'2026-09-08 08:04:14.000',-0.04036370738795312,-0.04172263141374841,9.795419107015169,-0.03246608608670846,-0.027437938437286827,-0.01679893162844949,31.223048,121.46381,NULL,4,275),(256,1,501,1006,'2026-09-08 08:04:15.000',-0.04547030025124457,-0.043085872264492196,9.796114941990846,-0.03486810951096672,-0.027976807217838608,-0.01800771054071517,31.22306,121.463825,NULL,4,277.5),(257,1,501,1006,'2026-09-08 08:04:16.000',-0.04929708987652025,-0.043769239324762815,9.796832609040298,-0.035943193274364724,-0.027800996337094052,-0.019070725428178857,31.223072,121.46383999999999,NULL,4,280),(258,1,501,1006,'2026-09-08 08:04:17.000',-0.051774694122029535,-0.04376072041469519,9.797570523128826,-0.03565264346763188,-0.02691499696017165,-0.019979371680716965,31.223084,121.463855,NULL,4,282.5),(259,1,501,1006,'2026-09-08 08:04:18.000',-0.05286016079744536,-0.04305671112306386,9.798327054504252,-0.03400691742278549,-0.02534144232501293,-0.020726294230366146,31.223095999999998,121.46387,NULL,4,285),(260,1,501,1006,'2026-09-08 08:04:19.000',-0.05253780317639362,-0.04166206764323433,9.79910053229638,-0.031065247337754537,-0.02312052956651372,-0.021305447087170817,31.223108,121.46388499999999,NULL,4,287.5),(261,1,501,1006,'2026-09-08 08:04:20.000',-0.050819501956484145,-0.03959005720487881,9.799889248207274,-0.026933508418964552,-0.020308992863297362,-0.02171214227865427,31.223119999999998,121.4639,NULL,4,290),(262,1,501,1006,'2026-09-08 08:04:21.000',-0.047744467762584876,-0.03686220667780189,9.800691460284181,-0.021760408270694045,-0.016978654138542514,-0.021943087796771163,31.223132,121.463915,NULL,4,292.5),(263,1,501,1006,'2026-09-08 08:04:22.000',-0.043378468845190456,-0.03350805115548885,9.801505396766817,-0.01573213468090958,-0.013214588337837826,-0.021996414245178487,31.223143999999998,121.46392999999999,NULL,4,295),(264,1,501,1006,'2026-09-08 08:04:23.000',-0.037812539090813994,-0.02956478553546439,9.802329260000443,-0.009065654437952044,-0.009112950152839415,-0.021871689971127792,31.223156,121.463945,NULL,4,297.5),(265,1,501,1006,'2026-09-08 08:04:24.000',-0.03116119163059507,-0.0250768232866072,9.803161230406168,-0.002000904363916408,-0.004778517708012309,-0.02156992455949301,31.223167999999998,121.46396,NULL,4,300),(266,1,501,1006,'2026-09-08 08:04:25.000',-0.02356017300778387,-0.020095267716029347,9.803999470499653,0.00520784437862162,-0.0003220159580474161,-0.021093560660651413,31.22318,121.46397499999999,NULL,4,302.5),(267,1,501,1006,'2026-09-08 08:04:26.000',-0.015163801855097837,-0.0146773021064261,9.804842128949367,0.01230113789472353,0.0041427118290790045,-0.020446454218367112,31.223191999999997,121.46399,NULL,4,305),(268,1,501,1006,'2026-09-08 08:04:27.000',-0.006141944163266286,-0.008885506076141744,9.805687344665433,0.019023677699669644,0.008501612247706703,-0.019633843257723275,31.223204,121.464005,NULL,4,307.5),(269,1,501,1006,'2026-09-08 08:04:28.000',0.003323315666749966,-0.002787106406707044,9.806533250910002,0.025133509301970267,0.012643335298154071,-0.018662305485750114,31.223215999999997,121.46401999999999,NULL,4,310),(270,1,501,1006,'2026-09-08 08:04:29.000',0.013041242842480726,0.003546828624488709,9.807377979420137,0.03041073051564952,0.016462078870700756,-0.017539705047951794,31.223228,121.464035,NULL,4,312.5),(271,1,501,1006,'2026-09-08 08:04:30.000',0.022816189446102635,0.010042241685033017,9.808219664534032,0.03466540607631635,0.01986029150632052,-0.016275128871713652,31.22324,121.46405,NULL,4,315),(272,1,501,1006,'2026-09-08 08:04:31.000',0.032451427812707316,0.016622975314237412,9.809056447311512,0.037744403701886746,0.022751164390964793,-0.01487881311185946,31.223252,121.46406499999999,NULL,4,317.5),(273,1,501,1006,'2026-09-08 08:04:32.000',0.041753005004662724,0.023211686606280434,9.809886479639662,0.03953690555767198,0.025060848924328537,-0.013362060293748595,31.223264,121.46408,NULL,4,320),(274,1,501,1006,'2026-09-08 08:04:33.000',0.050533542953268965,0.029730776607964984,9.810707928314569,0.039978396759775055,0.02673034321433885,-0.01173714782460047,31.223276,121.464095,NULL,4,322.5),(275,1,501,1006,'2026-09-08 08:04:34.000',0.05861590990212591,0.03610332321048248,9.811518979090122,0.03905298736445424,0.027716999306051256,-0.010017228613604644,31.223288,121.46410999999999,NULL,4,325),(276,1,501,1006,'2026-09-08 08:04:35.000',0.06583669130503651,0.04225400627133706,9.812317840684937,0.036793984271506514,0.027995612642135355,-0.008216224605250523,31.2233,121.464125,NULL,4,327.5),(277,1,501,1006,'2026-09-08 08:04:36.000',0.07204939225558508,0.04811001379548174,9.813102748738578,0.033282692457991966,0.02755906592421203,-0.006348714087674659,31.223312,121.46414,NULL,4,330),(278,1,501,1006,'2026-09-08 08:04:37.000',0.07712730877896702,0.05360191823260768,9.813871969708304,0.02864548868773173,0.026418510927323984,-0.004429813688212132,31.223323999999998,121.46415499999999,NULL,4,332.5),(279,1,501,1006,'2026-09-08 08:04:38.000',0.08096601179639516,0.05866451230767497,9.814623804697767,0.023049273018251958,0.02460308362301065,-0.0024750560113429698,31.223336,121.46417,NULL,4,335),(280,1,501,1006,'2026-09-08 08:04:39.000',0.08348539515169684,0.06323759428981636,9.815356593209179,0.016695461812394514,0.022159159888292472,-0.0005002639094974604,31.223347999999998,121.464185,NULL,4,337.5),(281,1,501,1006,'2026-09-08 08:04:40.000',0.08463124762019511,0.06726669321479804,9.816068716810678,0.009812738455298845,0.019149170813799504,0.0014785775955604482,31.22336,121.46419999999999,NULL,4,340),(282,1,501,1006,'2026-09-08 08:04:41.000',0.08437631813475348,0.07070372530089664,9.816758602710786,0.0026488226895397945,0.015650007874513927,0.0034454507040349233,31.223371999999998,121.464215,NULL,4,342.5),(283,1,501,1006,'2026-09-08 08:04:42.000',0.08272085338065346,0.07350757362861304,9.81742472723206,-0.004538445197362331,0.011751058703727618,0.005384434494722916,31.223384,121.46423,NULL,4,345),(284,1,501,1006,'2026-09-08 08:04:43.000',0.07969259723573435,0.07564458408103618,9.818065619176291,-0.011490384439324024,0.007551923647222961,0.007279833797451765,31.223395999999997,121.46424499999999,NULL,4,347.5),(285,1,501,1006,'2026-09-08 08:04:44.000',0.07534625206290968,0.07708897155270807,9.818679863073763,-0.017956784108190044,0.0031598714292887325,0.009116306238167423,31.223408,121.46426,NULL,4,350),(286,1,501,1006,'2026-09-08 08:04:45.000',0.06976241239272662,0.0778231315183057,9.819266102309467,-0.02370490858780331,-0.0013129010733172073,0.010878986428302512,31.223419999999997,121.464275,NULL,4,352.5),(287,1,501,1006,'2026-09-08 08:04:46.000',0.06304599185798726,0.0778378531952498,9.819823042119301,-0.028527874084860426,-0.005752134949192319,0.012553606293169137,31.223432,121.46428999999999,NULL,4,355),(288,1,501,1006,'2026-09-08 08:04:47.000',0.055324174158579355,0.07713243172266719,9.820349452449683,-0.032252094693115914,-0.01004442804568525,0.014126610565374235,31.223443999999997,121.464305,NULL,4,357.5),(289,1,501,1006,'2026-09-08 08:04:48.000',0.04674392814852831,0.07571467799860654,9.820844170674235,-0.03474353001569482,-0.014080131876015112,0.015585266508392025,31.223456,121.46432,NULL,4,0),(290,1,501,1006,'2026-09-08 08:04:49.000',0.03746913566662985,0.07360082605330642,9.82130610416156,-0.03591250948402585,-0.017756152637372857,0.016917766982132446,31.223468,121.46433499999999,NULL,4,2.5),(291,1,501,1006,'2026-09-08 08:04:50.000',0.02767738830994624,0.07081533907369528,9.821734232688407,-0.035716959738779266,-0.02097858478677789,0.01811332601623775,31.22348,121.46435,NULL,4,5),(292,1,501,1006,'2026-09-08 08:04:51.000',0.01755651582768064,0.06739061641821673,9.822127610692945,-0.03416391891443181,-0.023665109898859265,0.019162266117486042,31.223492,121.464365,NULL,4,7.5),(293,1,501,1006,'2026-09-08 08:04:52.000',0.007300914064678922,0.06336660515672625,9.822485369363113,-0.03130928332603982,-0.025747099525694976,0.02005609660458897,31.223504,121.46437999999999,NULL,4,10),(294,1,501,1006,'2026-09-08 08:04:53.000',-0.002892255693662688,0.05879032082314836,9.822806718555475,-0.027255795675352662,-0.027171368340248307,0.02078758233629989,31.223516,121.464395,NULL,4,12.5),(295,1,501,1006,'2026-09-08 08:04:54.000',-0.012826921606794406,0.05371528316488093,9.823090948540331,-0.022149347183803875,-0.02790153277858868,0.02135080227651049,31.223527999999998,121.46440999999999,NULL,4,15),(296,1,501,1006,'2026-09-08 08:04:55.000',-0.02231193496513839,0.04820087369934184,9.823337431569215,-0.016173726744272823,-0.027918940473795926,0.021741197422278785,31.22354,121.46442499999999,NULL,4,17.5),(297,1,501,1006,'2026-09-08 08:04:56.000',-0.031164807662087866,0.0423116228321538,9.823545623261337,-0.009544006077675702,-0.02722314673875412,0.021955607706833254,31.223551999999998,121.46444,NULL,4,20),(298,1,501,1006,'2026-09-08 08:04:57.000',-0.0392152803196337,0.03611643514187636,9.823715063805903,-0.002498798972721524,-0.025831925925876603,0.021992297578840785,31.223564,121.46445499999999,NULL,4,22.5),(299,1,501,1006,'2026-09-08 08:04:58.000',-0.04630865124903189,0.02968776218260046,9.823845378977648,0.0047083267893681755,-0.023780817373573127,0.021850970050885828,31.223575999999998,121.46446999999999,NULL,4,25),(300,1,501,1006,'2026-09-08 08:04:59.000',-0.05230880110779275,0.023100732789141293,9.823936280963341,0.011817975727204003,-0.02112221753845231,0.02153276910344517,31.223588,121.464485,NULL,4,27.5),(301,1,501,1006,'2026-09-08 08:05:00.000',-0.057100854068772605,0.016432251382319484,9.823987568997461,0.018574260699417346,-0.017924041505137593,0.021040270424899067,31.223599999999998,121.46449999999999,NULL,4,30),(302,1,501,1006,'2026-09-08 08:05:01.000',-0.06059342342976492,0.009760075157723112,9.823999129805594,0.024734012674327142,-0.01426798806600548,0.020377460562534144,31.223612,121.46451499999999,NULL,4,32.5),(303,1,501,1006,'2026-09-08 08:05:02.000',-0.06272039772353906,0.0031618812957298955,9.823970937854615,0.030075532755380767,-0.010247452690139483,0.01954970465330096,31.223623999999997,121.46453,NULL,4,35),(304,1,501,1006,'2026-09-08 08:05:03.000',-0.06344223237964043,-0.0032856645496338287,9.823903055409081,0.03440657146358778,-0.005965141695607663,0.01856370299553064,31.223636,121.46454499999999,NULL,4,37.5),(305,1,501,1006,'2026-09-08 08:05:04.000',-0.06274672166451498,-0.009507827241657718,9.823795632393711,0.03757124809036662,-0.001530448572071576,0.01742743681314241,31.223647999999997,121.46455999999999,NULL,4,40),(306,1,501,1006,'2026-09-08 08:05:05.000',-0.060649235796305836,-0.015432697542469846,9.82364890606227,0.03945566108270656,0.0029433405233032,0.016150103651355406,31.22366,121.464575,NULL,4,42.5),(307,1,501,1006,'2026-09-08 08:05:06.000',-0.057192418596013817,-0.02099205308192235,9.82346320047356,0.039991987534303254,0.007341940709811409,0.014742042926846399,31.223672,121.46458999999999,NULL,4,45),(308,1,501,1006,'2026-09-08 08:05:07.000',-0.05244535159281165,-0.026122174527250287,9.823238925775717,0.03916092423571014,0.011552987840001068,0.013214652234990213,31.223684,121.46460499999999,NULL,4,47.5),(309,1,501,1006,'2026-09-08 08:05:08.000',-0.04650220094160124,-0.030764607109027897,9.822976577300361,0.03699238242637541,0.015468908890500224,0.011580295091636727,31.223696,121.46462,NULL,4,50),(310,1,501,1006,'2026-09-08 08:05:09.000',-0.03948037363110682,-0.034866858319986746,9.822676734468594,0.033564411243377536,0.01898966996150619,0.009852200856211746,31.223708,121.46463499999999,NULL,4,52.5),(311,1,501,1006,'2026-09-08 08:05:10.000',-0.03151821906287064,-0.03838302337527665,9.822340059511317,0.02900038861358447,0.022025331686094923,0.00804435764621767,31.22372,121.46464999999999,NULL,4,55),(312,1,501,1006,'2026-09-08 08:05:11.000',-0.02277232097757112,-0.04127433089636924,9.821967296006614,0.02346458069332641,0.024498346770314906,0.006171399109941096,31.223732,121.464665,NULL,4,57.5),(313,1,501,1006,'2026-09-08 08:05:12.000',-0.013414432721036037,-0.0435096022454894,9.821559267237495,0.017156229678141593,0.026345540972409265,0.004248485973889579,31.223744,121.46467999999999,NULL,4,60),(314,1,501,1006,'2026-09-08 08:05:13.000',-0.003628115821320551,-0.045065618981541614,9.821116874373605,0.010302382771363819,0.027519726916190774,0.0022911833237758035,31.223755999999998,121.46469499999999,NULL,4,62.5),(315,1,501,1006,'2026-09-08 08:05:14.000',0.006394852346303376,-0.04592739401935399,9.820641094480898,0.0031497204079460055,0.02799090951301104,0.00031533461240245423,31.223768,121.46471,NULL,4,65),(316,1,501,1006,'2026-09-08 08:05:15.000',0.01645823151124904,-0.04608834323826721,9.8201329783637,-0.004044322151756089,0.027747052199294988,-0.001663066585704799,31.223779999999998,121.46472499999999,NULL,4,67.5),(317,1,501,1006,'2026-09-08 08:05:16.000',0.02636515863838397,-0.045550355489573514,9.81959364824391,-0.011020820310821234,0.026794384415772345,-0.0036280060348296956,31.223792,121.46473999999999,NULL,4,70),(318,1,501,1006,'2026-09-08 08:05:17.000',0.03592200009387836,-0.0443237601805142,9.819024295282464,-0.017528679228098996,0.0251572424737154,-0.005563578465840488,31.223803999999998,121.464755,NULL,4,72.5),(319,1,501,1006,'2026-09-08 08:05:18.000',0.044942140466961114,-0.04242719285062959,9.818426176948549,-0.023333671105658295,0.02287744787332355,-0.00745411632193133,31.223816,121.46476999999999,NULL,4,75),(320,1,501,1006,'2026-09-08 08:05:19.000',0.053249633908076265,-0.03988736038925199,9.817800614242364,-0.02822686540554996,0.020013238955382158,-0.009284316580193156,31.223827999999997,121.46478499999999,NULL,4,77.5),(321,1,501,1006,'2026-09-08 08:05:20.000',0.060682646534344534,-0.03673870875594216,9.817148988777568,-0.03203214857948126,0.01663778317761471,-0.011039364622452563,31.22384,121.4648,NULL,4,80),(322,1,501,1006,'2026-09-08 08:05:21.000',0.06709662254176797,-0.03302299724402209,9.816472739729853,-0.034612562664831724,0.01283730802027655,-0.012705054152702011,31.223851999999997,121.46481499999999,NULL,4,82.5),(323,1,501,1006,'2026-09-08 08:05:22.000',0.07236711207025887,-0.028788784456822442,9.815773360658397,-0.03587523461124107,0.008708898267812647,-0.01426790219044528,31.223864,121.46482999999999,NULL,4,85),(324,1,501,1006,'2026-09-08 08:05:23.000',0.07639220548653204,-0.024090832233169907,9.815052396207196,-0.035774718923766206,0.004358015935978402,-0.015715258209141582,31.223876,121.464845,NULL,4,87.5),(325,1,501,1006,'2026-09-08 08:05:24.000',0.07909452645165244,-0.018989434750111778,9.814311438693569,-0.034314633315764696,-0.00010419380104554478,-0.017035406536322194,31.223888,121.46485999999999,NULL,4,90),(326,1,501,1006,'2026-09-08 08:05:25.000',0.08042274477386756,-0.013549680934914925,9.813552124591382,-0.031547528501857165,-0.004563741862279753,-0.018217661186499378,31.2239,121.46487499999999,NULL,4,92.5),(327,1,501,1006,'2026-09-08 08:05:26.000',0.08035257944433209,-0.007840659124063133,9.812776130916744,-0.027572996817317473,-0.00890670716040678,-0.01925245235923898,31.223912,121.46489,NULL,4,95),(328,1,501,1006,'2026-09-08 08:05:27.000',0.07888727222956893,-0.0019346136045720322,9.811985171524155,-0.02253408773757329,-0.01302214676530132,-0.020131403902235175,31.223924,121.46490499999999,NULL,4,97.5),(329,1,501,1006,'2026-09-08 08:05:28.000',0.0760575225547892,0.00409393674598871,9.8111809933213,-0.01661215930875403,-0.016804929989247652,-0.020847401112359918,31.223936,121.46491999999999,NULL,4,100),(330,1,501,1006,'2026-09-08 08:05:29.000',0.0719208849537903,0.01016910704685034,9.81036537241084,-0.010020350794174293,-0.02015842399590365,-0.02139464832586913,31.223948,121.464935,NULL,4,102.5),(331,1,501,1006,'2026-09-08 08:05:30.000',0.0665606408777758,0.016214571226410696,9.809540110167733,-0.002995911466194513,-0.022996962327972506,-0.021768715831599773,31.223959999999998,121.46494999999999,NULL,4,105),(332,1,501,1006,'2026-09-08 08:05:31.000',0.060084166941319544,0.022154491861837603,9.808707029260708,0.004208338358026146,-0.0252480332939681,-0.021966575727417392,31.223972,121.46496499999999,NULL,4,107.5),(333,1,501,1006,'2026-09-08 08:05:32.000',0.05262083153753997,0.027914443788129434,9.807867969626752,0.011333106706501703,-0.02685413231079059,-0.021986626429672803,31.223983999999998,121.46498,NULL,4,110),(334,1,501,1006,'2026-09-08 08:05:33.000',0.04431946098354988,0.033422320294984514,9.807024784407426,0.018121962267146248,-0.02777423088321473,-0.021828705637275358,31.223996,121.46499499999999,NULL,4,112.5),(335,1,501,1006,'2026-09-08 08:05:34.000',0.03534542478080158,0.03860921094114432,9.806179335856033,0.024330563742974938,-0.027984824694576478,-0.02149409164544463,31.224007999999998,121.46500999999999,NULL,4,115),(336,1,501,1006,'2026-09-08 08:05:35.000',0.02587739702822995,0.04341024035986536,9.805333491224653,0.02973545406916888,-0.02748053403472505,-0.02098549299850635,31.22402,121.465025,NULL,4,117.5),(337,1,501,1006,'2026-09-08 08:05:36.000',0.01610385736325676,0.04776535790163067,9.804489118640149,0.03414210297467397,-0.026274241227049695,-0.02030702656548831,31.224031999999998,121.46503999999999,NULL,4,120),(338,1,501,1006,'2026-09-08 08:05:37.000',0.0062193999027557656,0.05162006855545223,9.803648082978228,0.037391908424241456,-0.024396761543947224,-0.019464184215984157,31.224044,121.46505499999999,NULL,4,122.5),(339,1,501,1006,'2026-09-08 08:05:38.000',-0.0035790775867512413,0.05492609630093189,9.802812241744695,0.039367904948301474,-0.02189605601733836,-0.018463788366028373,31.224055999999997,121.46507,NULL,4,125),(340,1,501,1006,'2026-09-08 08:05:39.000',-0.01309622971661166,0.0576419718610456,9.801983440972974,0.03999897340914188,-0.01883600625332766,-0.01731393675381789,31.224068,121.46508499999999,NULL,4,127.5),(341,1,501,1006,'2026-09-08 08:05:40.000',-0.022142089243679147,0.05973353774050823,9.801163511146969,0.03926240068747029,-0.015294782548899752,-0.01602393689229511,31.224079999999997,121.46509999999999,NULL,4,130),(342,1,501,1006,'2026-09-08 08:05:41.000',-0.030535787712500415,0.061174364435501935,9.800354263158274,0.03718469716232297,-0.011362846997814676,-0.014604230729168183,31.224092,121.465115,NULL,4,132.5),(343,1,501,1006,'2026-09-08 08:05:42.000',-0.038109098163465374,0.061946072775406,9.799557484306652,0.033840642561969364,-0.007140642597231387,-0.013066310124210495,31.224104,121.46512999999999,NULL,4,135),(344,1,501,1006,'2026-09-08 08:05:43.000',-0.044709730580064194,0.06203855849295874,9.7987749343526,0.029350594527095306,-0.002736027387827182,-0.011422623828011284,31.224116,121.46514499999999,NULL,4,137.5),(345,1,501,1006,'2026-09-08 08:05:44.000',-0.050204315586685276,0.061450116302276495,9.798008341630782,0.023876156755196318,0.001738480826579308,-0.009686476715141038,31.224128,121.46516,NULL,4,140),(346,1,501,1006,'2026-09-08 08:05:45.000',-0.054481018008618896,0.060187461980051274,9.79725939923281,0.017614362636288843,0.006168578795076388,-0.007871922087392237,31.22414,121.46517499999999,NULL,4,142.5),(347,1,501,1006,'2026-09-08 08:05:46.000',-0.057451729148695944,0.05826565217934371,9.796529761267918,0.010790583719788716,0.01044109774572402,-0.005993647918850449,31.224152,121.46518999999999,NULL,4,145),(348,1,501,1006,'2026-09-08 08:05:47.000',-0.05905379487857954,0.05570790294276611,9.795821039209688,0.0036504182476815184,0.014446894330864808,-0.00406685796358935,31.224164,121.465205,NULL,4,147.5),(349,1,501,1006,'2026-09-08 08:05:48.000',-0.05925124572582502,0.05254530910754443,9.795134798336974,-0.003549148301912038,0.018083638741224633,-0.0021071486883663636,31.224176,121.46521999999999,NULL,4,150),(350,1,501,1006,'2026-09-08 08:05:49.000',-0.05803550488269146,0.048816467994146295,9.794472554276835,-0.010548992515224384,0.021258428765226215,-0.00013038302649288767,31.224187999999998,121.46523499999999,NULL,4,152.5),(351,1,501,1006,'2026-09-08 08:05:50.000',-0.05542556027864173,0.04456701192836035,9.793835769657122,-0.017097179290898518,0.023890163016232358,0.00184743802521843,31.2242,121.46525,NULL,4,155),(352,1,501,1006,'2026-09-08 08:05:51.000',-0.051467597345597776,0.03984905524991079,9.793225850876135,-0.02295802936968798,0.025911612702605773,0.0038103049270660416,31.224211999999998,121.46526499999999,NULL,4,157.5),(353,1,501,1006,'2026-09-08 08:05:52.000',-0.046234099658114806,0.034720562495549785,9.792644144996466,-0.02792060179153112,0.027271139016317336,0.005742329186222553,31.224224,121.46527999999999,NULL,4,160),(354,1,501,1006,'2026-09-08 08:05:53.000',-0.039822435043195804,0.02924464539857825,9.792091936769873,-0.031806285983394196,0.02793401226867033,0.007627871966679745,31.224235999999998,121.465295,NULL,4,162.5),(355,1,501,1006,'2026-09-08 08:05:54.000',-0.03235295482274238,0.023488797208367062,9.791570445799795,-0.034475230227026,0.027883299075244342,0.00945167067833798,31.224248,121.46530999999999,NULL,4,165),(356,1,501,1006,'2026-09-08 08:05:55.000',-0.02396664337859188,0.017524073592268596,9.791080823847743,-0.035831375136239844,0.027120294926536854,0.01119896252056034,31.224259999999997,121.46532499999999,NULL,4,167.5),(357,1,501,1006,'2026-09-08 08:05:56.000',-0.014822364029333826,0.011424230029145641,9.790624152289523,-0.03582591098116948,0.02566449109409726,0.012855603980163941,31.224272,121.46534,NULL,4,170),(358,1,501,1006,'2026-09-08 08:05:57.000',-0.005093755107413137,0.005264826130785323,9.79020143972692,-0.03445903442511478,0.023553076717550282,0.014408185316567903,31.224283999999997,121.46535499999999,NULL,4,172.5),(359,1,501,1006,'2026-09-08 08:05:58.000',0.005034163030136264,-0.0008776922716811587,9.789813619760105,-0.03177994144632868,0.020839988791912636,0.01584413910739435,31.224296,121.46537,NULL,4,175),(360,1,501,1006,'2026-09-08 08:05:59.000',0.015368603667577967,-0.0069269221693782,9.789461548925694,-0.0278850566995016,0.01759453432368659,0.017151841975895334,31.224308,121.465385,NULL,4,177.5),(361,1,501,1006,'2026-09-08 08:06:00.000',0.025712781325934454,-0.0128074323027921,9.789146004805003,-0.022914563044931585,0.013899619853351884,0.018320708676771155,31.22432,121.46539999999999,NULL,4,180),(362,1,501,1006,'2026-09-08 08:06:01.000',0.035869757568057076,-0.018445680732239574,9.788867684306693,-0.01704735615293685,0.009849633571870601,0.01934127777879833,31.224332,121.465415,NULL,4,182.5),(363,1,501,1006,'2026-09-08 08:06:02.000',0.04564628976296688,-0.023770909945859016,9.788627202127577,-0.010494605775010409,0.005548034133454304,0.020205288250705472,31.224344,121.46543,NULL,4,185),(364,1,501,1006,'2026-09-08 08:06:03.000',0.05485660750125194,-0.02871600866986931,9.788425089395004,-0.0034921554214250037,0.0011047077594202772,0.020905746330372232,31.224356,121.46544499999999,NULL,4,187.5),(365,1,501,1006,'2026-09-08 08:06:04.000',0.06332604276905762,-0.033218329947437716,9.788261792493822,0.003707966007487142,-0.003366838852941588,0.02143698213607387,31.224368,121.46546,NULL,4,190),(366,1,501,1006,'2026-09-08 08:06:05.000',0.07089444284988157,-0.03722045558025575,9.788137672080484,0.010846615127002423,-0.007752378108126154,0.021794695561531945,31.22438,121.465475,NULL,4,192.5),(367,1,501,1006,'2026-09-08 08:06:06.000',0.07741929917498998,-0.04067089767446368,9.788053002286519,0.017666861034851135,-0.011939879505830732,0.02197599108327035,31.224391999999998,121.46548999999999,NULL,4,195),(368,1,501,1006,'2026-09-08 08:06:07.000',0.08277853090159783,-0.043524728792062185,9.788007970113071,0.023923232647432173,-0.01582237150862086,0.021979401198528706,31.224404,121.465505,NULL,4,197.5),(369,1,501,1006,'2026-09-08 08:06:08.000',0.08687286875426899,-0.04574413307122949,9.7880026750179,0.02939055357962808,-0.019300674176200815,0.02180489830401319,31.224415999999998,121.46552,NULL,4,200),(370,1,501,1006,'2026-09-08 08:06:09.000',0.08962779248703708,-0.04729887163359777,9.788037128695722,0.033872046587370426,-0.02228593275995669,0.021453894919332344,31.224428,121.46553499999999,NULL,4,202.5),(371,1,501,1006,'2026-09-08 08:06:10.000',0.09099498405851132,-0.04816665663199932,9.788111255052367,0.03720641588167735,-0.024701887536007164,0.02092923225330922,31.224439999999998,121.46555,NULL,4,205),(372,1,501,1006,'2026-09-08 08:06:11.000',0.09095326808875973,-0.04833342939595761,9.788224890372858,0.03927365241084376,-0.02648682189288844,0.020235157205719796,31.224452,121.465565,NULL,4,207.5),(373,1,501,1006,'2026-09-08 08:06:12.000',0.0895090211996287,-0.0477935392909209,9.788377783682975,0.03999935316979795,-0.027595138909133572,0.019377287990618802,31.224463999999998,121.46557999999999,NULL,4,210),(374,1,501,1006,'2026-09-08 08:06:13.000',0.08669604223304272,-0.04654982110692821,9.788569597303564,0.03935739907807308,-0.02799852614638552,0.018362568659514713,31.224476,121.465595,NULL,4,212.5),(375,1,501,1006,'2026-09-08 08:06:14.000',0.08257488589135627,-0.04461357001853958,9.78879990759633,0.03737089504546962,-0.027686678902901708,0.017199212892509426,31.224487999999997,121.46561,NULL,4,215),(376,1,501,1006,'2026-09-08 08:06:15.000',0.07723167284357371,-0.04200441439564981,9.789068205899486,0.03411133839100624,-0.02666756345162438,0.01589663751238497,31.2245,121.46562499999999,NULL,4,217.5),(377,1,501,1006,'2026-09-08 08:06:16.000',0.07077639958575002,-0.03875008797926671,9.789373899651169,0.029696045545034244,-0.024967213538286816,0.01446538625981228,31.224511999999997,121.46564,NULL,4,220),(378,1,501,1006,'2026-09-08 08:06:17.000',0.06334078113267375,-0.03488610415255388,9.789716313698182,0.02428392965144266,-0.022629065338099847,0.012917044446683295,31.224524,121.465655,NULL,4,222.5),(379,1,501,1006,'2026-09-08 08:06:18.000',0.055075668759463806,-0.030455336220713437,9.790094691787123,0.018069781040509297,-0.019712847859836815,0.011264145178411107,31.224536,121.46566999999999,NULL,4,225),(380,1,501,1006,'2026-09-08 08:06:19.000',0.04614809332710145,-0.025507508749311316,9.79050819823465,0.011277256426932485,-0.016293057142427774,0.009520067904281412,31.224548,121.465685,NULL,4,227.5),(381,1,501,1006,'2026-09-08 08:06:20.000',0.036737992052466195,-0.020098606085696673,9.790955919773149,0.004150829162523942,-0.01245705322136868,0.007698930117046713,31.22456,121.4657,NULL,4,230),(382,1,501,1006,'2026-09-08 08:06:21.000',0.02703468277774715,-0.014290205189241923,9.791436867567795,-0.0030530097337079986,-0.008302828478767208,0.005815473078400497,31.224572,121.46571499999999,NULL,4,232.5),(383,1,501,1006,'2026-09-08 08:06:22.000',0.01723315473500501,-0.00814874081113229,9.791949979400465,-0.010074983079704036,-0.003936504385485414,0.0038849424953347382,31.224584,121.46573,NULL,4,235),(384,1,501,1006,'2026-09-08 08:06:23.000',0.007530248392424849,-0.0017447118822925978,9.79249412201576,-0.0166623593127695,0.0005303794178090012,0.0019229651132454879,31.224596,121.465745,NULL,4,237.5),(385,1,501,1006,'2026-09-08 08:06:24.000',-0.0018792008607997762,0.00484816132110512,9.793068093623896,-0.022578048685136146,0.004983714449089268,-0.00005457777528761356,31.224608,121.46575999999999,NULL,4,240),(386,1,501,1006,'2026-09-08 08:06:25.000',-0.010806179726462854,0.011553819069892236,9.793670626554972,-0.02760913648667436,0.009309738335579706,-0.002031678882164159,31.224619999999998,121.465775,NULL,4,242.5),(387,1,501,1006,'2026-09-08 08:06:26.000',-0.019071200010878538,0.018294772494824828,9.794300390058739,-0.031574546171022906,0.013397940922855114,-0.003992334495300836,31.224632,121.46579,NULL,4,245),(388,1,501,1006,'2026-09-08 08:06:27.000',-0.026507815175393752,0.024993031339192194,9.794955993243686,-0.03433155657749532,0.017143887304615257,-0.005920674021221546,31.224643999999998,121.46580499999999,NULL,4,247.5),(389,1,501,1006,'2026-09-08 08:06:28.000',-0.03296588160810206,0.031571037958910766,9.795635988148954,-0.035780938683983375,0.020451885657611166,-0.007801088450116738,31.224656,121.46582,NULL,4,250),(390,1,501,1006,'2026-09-08 08:06:29.000',-0.03831450079634978,0.03795259630191551,9.796338872942288,-0.03587052701125988,0.023237431730729716,-0.009618356703502445,31.224667999999998,121.465835,NULL,4,252.5),(391,1,501,1006,'2026-09-08 08:06:30.000',-0.04244458482383537,0.044063784658829125,9.797063095236979,-0.034597097138377025,0.025429367542698506,-0.011357768841758395,31.22468,121.46584999999999,NULL,4,255),(392,1,501,1006,'2026-09-08 08:06:31.000',-0.045270994986968884,0.04983384117248424,9.797807055520456,-0.03200648175450865,0.02697169914354754,-0.013005245134232912,31.224691999999997,121.465865,NULL,4,257.5),(393,1,501,1006,'2026-09-08 08:06:32.000',-0.046734211678447025,0.05519601142253267,9.798569110686955,-0.028191921070354516,0.027825027004319765,-0.014547450028102147,31.224704,121.46588,NULL,4,260),(394,1,501,1006,'2026-09-08 08:06:33.000',-0.04680150285824691,0.06008834785912827,9.79934757766647,-0.023290706960320325,0.027967552495108603,-0.015971900093454467,31.224715999999997,121.46589499999999,NULL,4,262.5),(395,1,501,1006,'2026-09-08 08:06:34.000',-0.04546756824398152,0.06445445144098366,9.800140737141978,-0.017479241617934287,0.027395634740502845,-0.01726706507083896,31.224728,121.46591,NULL,4,265),(396,1,501,1006,'2026-09-08 08:06:35.000',-0.04275464661177174,0.06824414653094948,9.800946837346705,-0.010966688571047807,0.026123883627326504,-0.018422461203341456,31.22474,121.465925,NULL,4,267.5),(397,1,501,1006,'2026-09-08 08:06:36.000',-0.03871208410474582,0.0714140809082234,9.801764097933065,-0.0039874445664970296,0.024184786588750354,-0.019428736097711837,31.224752,121.46593999999999,NULL,4,270),(398,1,501,1006,'2026-09-08 08:06:37.000',-0.03341537199337955,0.07392824366060276,9.80259071390473,0.0032072967273883996,0.021627878698736006,-0.020277744427628253,31.224764,121.465955,NULL,4,272.5),(399,1,501,1006,'2026-09-08 08:06:38.000',-0.02696467271376082,0.07575839471195406,9.803424859603128,0.010358585565173755,0.01851847727711125,-0.020962613866318414,31.224776,121.46597,NULL,4,275),(400,1,501,1006,'2026-09-08 08:06:39.000',-0.019482863023346356,0.07688440080726407,9.804264692739586,0.017209036121793024,0.014936013330335476,-0.021477800714841608,31.224788,121.46598499999999,NULL,4,277.5),(401,1,501,1006,'2026-09-08 08:06:40.000',-0.011113132562932298,0.07729447390738711,9.805108358464189,0.023512090202130853,0.0109720024520274,-0.021819134775748546,31.2248,121.466,NULL,4,280),(402,1,501,1006,'2026-09-08 08:06:41.000',-0.0020161848134826466,0.07698530912424742,9.805953993462394,0.029040891247641455,0.006727707017475992,-0.02198385310888599,31.224812,121.466015,NULL,4,282.5),(403,1,501,1006,'2026-09-08 08:06:42.000',0.007632904783089858,0.07596212054055088,9.806799730070333,0.03359644925092805,0.0023115493923921413,-0.021970622396109925,31.224823999999998,121.46602999999999,NULL,4,285),(404,1,501,1006,'2026-09-08 08:06:43.000',0.017648112061364758,0.0742385744913457,9.807643700399725,0.03701480271051727,-0.002163657763395854,-0.02177954973387443,31.224836,121.466045,NULL,4,287.5),(405,1,501,1006,'2026-09-08 08:06:44.000',0.02783610174451602,0.07183662112313793,9.808484040463279,0.03917291985611896,-0.0065835933442158915,-0.02141218176633584,31.224847999999998,121.46606,NULL,4,290),(406,1,501,1006,'2026-09-08 08:06:45.000',0.03800000825251635,0.06878622627475355,9.809318894291486,0.03999312675025014,-0.01083534818072438,-0.020871492165989144,31.22486,121.46607499999999,NULL,4,292.5),(407,1,501,1006,'2026-09-08 08:06:46.000',0.04794328572569216,0.06512500692789139,9.8101464180317,0.03944590289206684,-0.014810309353555602,-0.02016185756317474,31.224871999999998,121.46609,NULL,4,295),(408,1,501,1006,'2026-09-08 08:06:47.000',0.05747355192836872,0.06089777463979085,9.810964784020456,0.03755094370534926,-0.018406934757401936,-0.019289022119295784,31.224884,121.466105,NULL,4,297.5),(409,1,501,1006,'2026-09-08 08:06:48.000',0.06640635081695835,0.05615599248155735,9.811772184820043,0.03437645167007047,-0.021533347038089058,-0.01826005103050807,31.224895999999998,121.46611999999999,NULL,4,300),(410,1,501,1006,'2026-09-08 08:06:49.000',0.0745687601483057,0.05095715205004371,9.812566837210392,0.03003668161080803,-0.02410968063939261,-0.017083273338250295,31.224908,121.466135,NULL,4,302.5),(411,1,501,1006,'2026-09-08 08:06:50.000',0.08180277353622858,0.04536407808612341,9.813346986127486,0.0246878284908258,-0.026070122003274,-0.015768214509534462,31.224919999999997,121.46615,NULL,4,305),(412,1,501,1006,'2026-09-08 08:06:51.000',0.08796839077766393,0.039444169106081076,9.814110908539583,0.018522405716402394,-0.027364590805734203,-0.014325519332730158,31.224932,121.46616499999999,NULL,4,307.5),(413,1,501,1006,'2026-09-08 08:06:52.000',0.09294635597828374,0.03326858322510799,9.814856917252694,0.01176231628484011,-0.027960019280387154,-0.012766865752963178,31.224943999999997,121.46618,NULL,4,310),(414,1,501,1006,'2026-09-08 08:06:53.000',0.09664048989917712,0.026911379013199774,9.815583364636906,0.004650866156132183,-0.02784119694887935,-0.011104870344591533,31.224956,121.466195,NULL,4,312.5),(415,1,501,1006,'2026-09-08 08:06:54.000',0.09897957088634914,0.020448621766119286,9.816288646265328,-0.0025559927007384213,-0.027011159179148786,-0.009352986185916524,31.224968,121.46620999999999,NULL,4,315),(416,1,501,1006,'2026-09-08 08:06:55.000',0.09991872757798971,0.013957465990956094,9.816971204457618,-0.009598874410709187,-0.025491109645635886,-0.007525393962782308,31.22498,121.466225,NULL,4,317.5),(417,1,501,1006,'2026-09-08 08:06:56.000',0.09944031613786872,0.00751522519214812,9.817629531720264,-0.016224294887081575,-0.023319878672234055,-0.005636887182533625,31.224992,121.46624,NULL,4,320),(418,1,501,1006,'2026-09-08 08:06:57.000',0.09755426484987652,0.0011984401961749134,9.818262174076025,-0.022193795111570554,-0.020552931294841842,-0.003702752427466828,31.225004,121.46625499999999,NULL,4,322.5),(419,1,501,1006,'2026-09-08 08:06:58.000',0.0942978793312747,-0.00491804273035561,9.818867734275178,-0.027292523639162035,-0.017260950382991202,-0.0017386456170712962,31.225016,121.46627,NULL,4,325),(420,1,501,1006,'2026-09-08 08:06:59.000',0.08973511217670624,-0.01076197283401896,9.819444874881468,-0.03133696943028922,-0.013528031015321613,0.00023953471934401777,31.225028,121.466285,NULL,4,327.5),(421,1,501,1006,'2026-09-08 08:07:00.000',0.08395531132489803,-0.016264564018167473,9.819992321225966,-0.034181566693875974,-0.009449532234363487,0.0022157761338350117,31.22504,121.46629999999999,NULL,4,330),(422,1,501,1006,'2026-09-08 08:07:01.000',0.07707147164021469,-0.021361321681294468,9.820508864222298,-0.035723934022839174,-0.005129641058480565,0.004174081873127598,31.225051999999998,121.466315,NULL,4,332.5),(423,1,501,1006,'2026-09-08 08:07:02.000',0.06921802392217988,-0.02599281726708547,9.820993363037012,-0.03590855925754912,-0.0006787109793482041,0.0060986003648793455,31.225064,121.46633,NULL,4,335),(424,1,501,1006,'2026-09-08 08:07:03.000',0.06054820460755949,-0.030105401176170336,9.821444747609231,-0.034728797453375274,0.00378955706580268,0.007973753528771612,31.225075999999998,121.46634499999999,NULL,4,337.5),(425,1,501,1006,'2026-09-08 08:07:04.000',0.0512310576344754,-0.03365184543565604,9.821862021013972,-0.03222711004240878,0.008161019233886393,0.009784362873808749,31.225088,121.46636,NULL,4,340),(426,1,501,1006,'2026-09-08 08:07:05.000',0.0414481271357396,-0.03659190837256492,9.822244261663952,-0.028493536581565303,0.01232400462988914,0.011515772361130355,31.225099999999998,121.466375,NULL,4,342.5),(427,1,501,1006,'2026-09-08 08:07:06.000',0.03138990567831874,-0.03889281448103592,9.822590625344999,-0.023662454091192324,0.016172167988261828,0.013153967037814648,31.225112,121.46638999999999,NULL,4,345),(428,1,501,1006,'2026-09-08 08:07:07.000',0.021252107549179312,-0.040529643699159866,9.822900347080575,-0.017907740620541478,0.019607206308803166,0.014685686481392136,31.225123999999997,121.466405,NULL,4,347.5),(429,1,501,1006,'2026-09-08 08:07:08.000',0.011231840011123312,-0.04148562540721157,9.823172742821303,-0.011436517110782885,0.022541370049388276,0.01609853213678483,31.225136,121.46642,NULL,4,350),(430,1,501,1006,'2026-09-08 08:07:09.000',0.0015237474486144795,-0.04175233361155757,9.823407210955748,-0.0044816927954879175,0.02489970472604148,0.017381067676832514,31.225147999999997,121.46643499999999,NULL,4,352.5),(431,1,501,1006,'2026-09-08 08:07:10.000',-0.007683796146051932,-0.041329780973731536,9.823603233639142,0.0027064175589864127,0.026621965657702126,0.018522911574030625,31.22516,121.46645,NULL,4,355),(432,1,501,1006,'2026-09-08 08:07:11.000',-0.016212371841929057,-0.04022641056762442,9.82376037793708,0.00986910286485964,0.027664156942703626,0.01951482113415817,31.225172,121.466465,NULL,4,357.5),(433,1,501,1006,'2026-09-08 08:07:12.000',-0.023897005493614367,-0.038458985484647726,9.823878296781706,0.016748567120744816,0.027999655353142357,0.02034876731157942,31.225184,121.46647999999999,NULL,4,0),(434,1,501,1006,'2026-09-08 08:07:13.000',-0.03058939423492566,-0.0360523776421371,9.823956729738235,0.023097207884105846,0.027619890436769528,0.02101799970062719,31.225196,121.466495,NULL,4,2.5),(435,1,501,1006,'2026-09-08 08:07:14.000',-0.03616080660755651,-0.03303925836924226,9.823995503580162,0.028686527861938392,0.026534563452906546,0.021517101176990395,31.225208,121.46651,NULL,4,5),(436,1,501,1006,'2026-09-08 08:07:15.000',-0.04050459957664808,-0.02945969453235312,9.823994532671836,0.033315358877890805,0.024771399549572574,0.021842031746811204,31.22522,121.46652499999999,NULL,4,7.5),(437,1,501,1006,'2026-09-08 08:07:16.000',-0.043538303182099225,-0.025360655104389583,9.823953819157596,0.03681710222267359,0.022375439512567125,0.021990161248552315,31.225232,121.46654,NULL,4,10),(438,1,501,1006,'2026-09-08 08:07:17.000',-0.04520523203506909,-0.020795434165218993,9.823873452957043,0.03906572479646201,0.01940788917908206,0.021960290642929044,31.225244,121.466555,NULL,4,12.5),(439,1,501,1006,'2026-09-08 08:07:18.000',-0.0454755921279443,-0.015822997330974826,9.823753611566435,0.03998029523296027,0.015944555908073716,0.02175266171857349,31.225255999999998,121.46656999999999,NULL,4,15),(440,1,501,1006,'2026-09-08 08:07:19.000',-0.044347061301874414,-0.01050725953591109,9.823594559666676,0.03952789674308054,0.012073912048434792,0.021368955134868278,31.225268,121.466585,NULL,4,17.5),(441,1,501,1006,'2026-09-08 08:07:20.000',-0.041844832015569614,-0.0049163029204527045,9.823396648538738,0.03772481184053718,0.007894834874510976,0.020812276817791978,31.225279999999998,121.4666,NULL,4,20),(442,1,501,1006,'2026-09-08 08:07:21.000',-0.03802111558086479,0.0008784556967452977,9.823160315287833,0.034635936309269436,0.0035140807232908362,0.02008713281889595,31.225292,121.46661499999999,NULL,4,22.5),(443,1,501,1006,'2026-09-08 08:07:22.000',-0.03295411756869029,0.006803137675389465,9.822886081878014,0.0303724435049032,-0.0009564421424768325,0.019199392840916655,31.225303999999998,121.46663,NULL,4,25),(444,1,501,1006,'2026-09-08 08:07:23.000',-0.026746504437341875,0.012782305163915333,9.82257455397938,0.02508778305561145,-0.005402532279337573,0.018156242725267845,31.225316,121.466645,NULL,4,27.5),(445,1,501,1006,'2026-09-08 08:07:24.000',-0.019523391390823583,0.01873988252910942,9.822226419630386,0.018972157975255213,-0.009710612388482677,0.016966126286002553,31.225327999999998,121.46665999999999,NULL,4,30),(446,1,501,1006,'2026-09-08 08:07:25.000',-0.011429890843708018,0.02460008544304838,9.821842447718256,0.012245678965948519,-0.013770630697052972,0.01563867696107401,31.22534,121.466675,NULL,4,32.5),(447,1,501,1006,'2026-09-08 08:07:26.000',-0.0026282694671282796,0.030288346372996336,9.821423486280816,0.005150442297171551,-0.017478872278358582,0.014184639834144077,31.225351999999997,121.46669,NULL,4,35),(448,1,501,1006,'2026-09-08 08:07:27.000',0.006705230550101203,0.03573222526355751,9.820970460633527,-0.0020581836093189615,-0.02074060849461404,0.0126157846581393,31.225364,121.46670499999999,NULL,4,37.5),(449,1,501,1006,'2026-09-08 08:07:28.000',0.01638384382049515,0.040862294379636115,9.820484371325842,-0.009120749279640437,-0.0234725168810322,0.01094481058458504,31.225375999999997,121.46672,NULL,4,40),(450,1,501,1006,'2026-09-08 08:07:29.000',0.026213940098785374,0.04561298659139347,9.819966291931388,-0.01578306217124953,-0.025604809654285642,0.009185243369892983,31.225388,121.466735,NULL,4,42.5),(451,1,501,1006,'2026-09-08 08:07:30.000',0.03599881705490152,0.04992339682466469,9.819417366676895,-0.0218053354514011,-0.02708301647166871,0.007351325890665251,31.2254,121.46674999999999,NULL,4,45),(452,1,501,1006,'2026-09-08 08:07:31.000',0.04554255325860097,0.053738026966844384,9.818838807915048,-0.026970818292076842,-0.027869375899600105,0.005457902854246944,31.225412,121.466765,NULL,4,47.5),(453,1,501,1006,'2026-09-08 08:07:32.000',0.054653845976994804,0.05700746520222668,9.818231893446908,-0.03109359706386361,-0.027943800045804053,0.003520300637737014,31.225424,121.46678,NULL,4,50),(454,1,501,1006,'2026-09-08 08:07:33.000',0.06314975868331445,0.05968899154391839,9.817597963699756,-0.03402528665188041,-0.0273043877132216,0.0015542032281093009,31.225436,121.46679499999999,NULL,4,52.5),(455,1,501,1006,'2026-09-08 08:07:34.000',0.07085930494195325,0.06174710222214982,9.81693841876664,-0.03566037106305662,-0.025967472966913194,-0.0004244747323541254,31.225448,121.46681,NULL,4,55),(456,1,501,1006,'2026-09-08 08:07:35.000',0.07762679853652953,0.06315394657029068,9.816254715314141,-0.035940001108138615,-0.023967207873289913,-0.0023997167676743972,31.225459999999998,121.466825,NULL,4,57.5),(457,1,501,1006,'2026-09-08 08:07:36.000',0.08331490428180498,0.06388967110827375,9.815548363365185,-0.034854112474035505,-0.02135469007078045,-0.004355534214086079,31.225472,121.46683999999999,NULL,4,60),(458,1,501,1006,'2026-09-08 08:07:37.000',0.08780732981723349,0.06394266664564206,9.814820922964016,-0.032441787953843594,-0.018196657458520435,-0.006276095640818008,31.225483999999998,121.466855,NULL,4,62.5),(459,1,501,1006,'2026-09-08 08:07:38.000',0.09101110570513582,0.06330971539949579,9.814074000730695,-0.028789850797335315,-0.014573783347803506,-0.008145854998148787,31.225496,121.46687,NULL,4,65),(460,1,501,1006,'2026-09-08 08:07:39.000',0.09285840921247712,0.06199603633203698,9.813309246312732,-0.02402973980938032,-0.010578615627393591,-0.009949677455433242,31.225507999999998,121.46688499999999,NULL,4,67.5),(461,1,501,1006,'2026-09-08 08:07:40.000',0.09330789608437415,0.060015228143581664,9.812528348741678,-0.01833277866628919,-0.006313212587609576,-0.01167296191050448,31.22552,121.4669,NULL,4,70),(462,1,501,1006,'2026-09-08 08:07:41.000',0.09234551424502267,0.057389110594933915,9.811733032702746,-0.011904009714615832,-0.0018865357970840122,-0.01330175917879044,31.225531999999998,121.466915,NULL,4,72.5),(463,1,501,1006,'2026-09-08 08:07:42.000',0.08998478349933034,0.05414746606293734,9.810925054725683,-0.0049748141834396525,0.0025883333677173296,-0.014822884905462836,31.225544,121.46692999999999,NULL,4,75),(464,1,501,1006,'2026-09-08 08:07:43.000',0.08626653575779451,0.050327684439960864,9.810106199305308,0.0022054155800283358,0.006997082435248149,-0.01622402628664557,31.225555999999997,121.466945,NULL,4,77.5),(465,1,501,1006,'2026-09-08 08:07:44.000',0.08125812086360423,0.045974315657449576,9.809278274960288,0.009378252122533445,0.01122708800049337,-0.017493841735823246,31.225568,121.46696,NULL,4,80),(466,1,501,1006,'2026-09-08 08:07:45.000',0.07505209355800477,0.041138535231337384,9.808443110238864,0.016285534084153334,0.015170292738644538,-0.018622052688699424,31.225579999999997,121.46697499999999,NULL,4,82.5),(467,1,501,1006,'2026-09-08 08:07:46.000',0.06776440727301516,0.03587752927956516,9.807602549680313,0.022678657820568403,0.018725965776276374,-0.01959952680338377,31.225592,121.46699,NULL,4,85),(468,1,501,1006,'2026-09-08 08:07:47.000',0.05953215009096357,0.030253806436451633,9.806758449741132,0.02832752502852425,0.021803275905152058,-0.020418351882444445,31.225604,121.467005,NULL,4,87.5),(469,1,501,1006,'2026-09-08 08:07:48.000',0.05051086716915773,0.02433444497343995,9.805912674694866,0.033028824335765115,0.024323611904788708,-0.02107189991845846,31.225616,121.46701999999999,NULL,4,90),(470,1,501,1006,'2026-09-08 08:07:49.000',0.040871522020036535,0.018190284220096123,9.805067092514692,0.03661334878833811,0.026222590700143343,-0.021554880744643443,31.225628,121.467035,NULL,4,92.5),(471,1,501,1006,'2026-09-08 08:07:50.000',0.030797156104006157,0.011895070053682332,9.804223570747824,0.038952085867713426,0.027451702055158105,-0.021863384856292002,31.22564,121.46705,NULL,4,95),(472,1,501,1006,'2026-09-08 08:07:51.000',0.020479312095566197,0.0055245647820008365,9.80338397239086,0.039960860848685165,0.027979547787758387,-0.021994915056390712,31.225652,121.46706499999999,NULL,4,97.5),(473,1,501,1006,'2026-09-08 08:07:52.000',0.01011429080776135,-0.0008443678241924204,9.802550151775181,0.03960336637649894,0.02779264385001642,-0.021948406669265976,31.225664,121.46708,NULL,4,100),(474,1,501,1006,'2026-09-08 08:07:53.000',-0.00010068498504000104,-0.007134691291341982,9.801723950471487,0.037892469224091486,0.026895764783997602,-0.02172423615863754,31.225676,121.467095,NULL,4,102.5),(475,1,501,1006,'2026-09-08 08:07:54.000',-0.00997132476422907,-0.013270127770026594,9.800907193222516,0.03488974719724935,0.025311821754015276,-0.021324218080320142,31.225687999999998,121.46710999999999,NULL,4,105),(476,1,501,1006,'2026-09-08 08:07:55.000',-0.019310067109093432,-0.01917608067066258,9.80010168391293,0.030703272855178994,0.023081277271011617,-0.020751590394239672,31.2257,121.467125,NULL,4,107.5),(477,1,501,1006,'2026-09-08 08:07:56.000',-0.027939744871889605,-0.024780537453827536,9.799309201585265,0.0254837238137754,0.020261111560185556,-0.02001098825465681,31.225711999999998,121.46714,NULL,4,110),(478,1,501,1006,'2026-09-08 08:07:57.000',-0.03569704697022237,-0.030014941659749005,9.798531496510751,0.019418959627724497,0.016923366976453087,-0.019108406490752995,31.225724,121.46715499999999,NULL,4,112.5),(479,1,501,1006,'2026-09-08 08:07:58.000',-0.04243570906085042,-0.03481502363214716,9.797770286323678,0.01272726043774851,0.01315330765127989,-0.01805115108128242,31.225735999999998,121.46717,NULL,4,115),(480,1,501,1006,'2026-09-08 08:07:59.000',-0.04802937066429324,-0.039121579889738654,9.797027252227828,0.005649470734425951,0.009047241383500717,-0.0168477800160782,31.225748,121.467185,NULL,4,117.5),(481,1,501,1006,'2026-09-08 08:08:00.000',-0.05237404283648209,-0.042881191718281524,9.796304035283399,-0.0015596690034628685,0.004710059414874043,-0.015508034023113567,31.225759999999998,121.46719999999999,NULL,4,120),(482,1,501,1006,'2026-09-08 08:08:01.000',-0.05539013810449247,-0.04604687428958317,9.79560223278255,-0.008640690808458374,0.0002525569378666828,-0.01404275772184759,31.225772,121.467215,NULL,4,122.5),(483,1,501,1006,'2026-09-08 08:08:02.000',-0.05702402294898911,-0.048578648452538634,9.794923394721646,-0.01533873787349621,-0.004211397215538066,-0.01246381184108534,31.225783999999997,121.46723,NULL,4,125),(484,1,501,1006,'2026-09-08 08:08:03.000',-0.05724906245879191,-0.050444028274886664,9.794269020377943,-0.021412737238264624,-0.008567769402489336,-0.010783977211904683,31.225796,121.46724499999999,NULL,4,127.5),(485,1,501,1006,'2026-09-08 08:08:04.000',-0.05606613672011608,-0.05161841843166888,9.793640554998289,-0.02664407637383153,-0.012705274208078675,-0.009016851312785864,31.225807999999997,121.46726,NULL,4,130),(486,1,501,1006,'2026-09-08 08:08:05.000',-0.053503618840100124,-0.05208541662508122,9.793039386607168,-0.030844471381985192,-0.01651821727947886,-0.007176738204358916,31.22582,121.467275,NULL,4,132.5),(487,1,501,1006,'2026-09-08 08:08:06.000',-0.04961681503893653,-0.051837017367336376,9.792466842941115,-0.03386274362076338,-0.019909195333977496,-0.0052785327446999925,31.225832,121.46728999999999,NULL,4,135),(488,1,501,1006,'2026-09-08 08:08:07.000',-0.044486877771118746,-0.05087371464946536,9.791924188516287,-0.03559026085504386,-0.022791584368035786,-0.0033376000223954536,31.225844,121.467305,NULL,4,137.5),(489,1,501,1006,'2026-09-08 08:08:08.000',-0.03821921314803752,-0.04920450224027048,9.79141262183566,-0.035964847096868674,-0.025091752504987276,-0.001369650983311296,31.225856,121.46732,NULL,4,140),(490,1,501,1006,'2026-09-08 08:08:09.000',-0.030941413829619777,-0.0468467715961441,9.79093327274202,-0.03497302041436546,-0.026750940953228584,0.0006093847421923969,31.225868,121.46733499999999,NULL,4,142.5),(491,1,501,1006,'2026-09-08 08:08:10.000',-0.02280075783827046,-0.043826108599240715,9.790487199922609,-0.032650478167099706,-0.027726765025008124,0.002583487782196106,31.22588,121.46735,NULL,4,145),(492,1,501,1006,'2026-09-08 08:08:11.000',-0.01396132224235198,-0.04017599156358834,9.790075388570907,-0.029080812203495107,-0.027994296871637566,0.0045366786925700635,31.225891999999998,121.46736499999999,NULL,4,147.5),(493,1,501,1006,'2026-09-08 08:08:12.000',-0.004600768192605003,-0.03593739414137831,9.789698748210744,-0.024392500262334006,-0.02754670227618704,0.006453147303128918,31.225904,121.46737999999999,NULL,4,150),(494,1,501,1006,'2026-09-08 08:08:13.000',0.005093139774185641,-0.031158297910463685,9.789358110687528,-0.018754281862396242,-0.026395415236517124,0.00831738069359024,31.225915999999998,121.467395,NULL,4,152.5),(495,1,501,1006,'2026-09-08 08:08:14.000',0.0149262120501884,-0.025893120515145102,9.789054228331045,-0.01236908510904732,-0.024569845878849663,0.010114288763436017,31.225928,121.46740999999999,NULL,4,155),(496,1,501,1006,'2026-09-08 08:08:15.000',0.02470163790916741,-0.02020206625244027,9.788787772293853,-0.005466723001293722,-0.022116629163352226,0.011829326379242833,31.225939999999998,121.46742499999999,NULL,4,157.5),(497,1,501,1006,'2026-09-08 08:08:16.000',0.03422384065735149,-0.014150406932882463,9.788559331069,0.0017043778896113743,-0.01909843357387513,0.01344861111075967,31.225952,121.46744,NULL,4,160),(498,1,501,1006,'2026-09-08 08:08:17.000',0.04330230854134754,-0.007807701687176394,9.788369409190262,0.008886118672502382,-0.015592360224381017,0.014959035602710172,31.225963999999998,121.46745499999999,NULL,4,162.5),(499,1,501,1006,'2026-09-08 08:08:18.000',0.051755326446387966,-0.0012469651275365666,9.788218426117844,0.015820017510223,-0.011687973277584227,0.01634837367272629,31.225976,121.46746999999999,NULL,4,165),(500,1,501,1006,'2026-09-08 08:08:19.000',0.059413535359626006,0.005456206103628542,9.788106715311965,0.02225651277636527,-0.007485011989612126,0.017605379276595886,31.225987999999997,121.467485,NULL,4,167.5),(501,1,501,1006,'2026-09-08 08:08:20.000',0.06612324994357979,0.012224537862411247,9.78803452349637,0.027963945159972595,-0.003090842827493332,0.018719877539750605,31.226,121.46749999999999,NULL,4,170),(502,1,501,1006,'2026-09-08 08:08:21.000',0.07174946929822724,0.018980003198879804,9.788002010113427,0.03273689543852604,0.0013822832537575558,0.019682847118132955,31.226011999999997,121.46751499999999,NULL,4,172.5),(503,1,501,1006,'2026-09-08 08:08:22.000',0.0761785219940247,0.02564475606523897,9.788009246971978,0.03640357783000599,0.005820098310419111,0.020486493221773008,31.226024,121.46753,NULL,4,175),(504,1,501,1006,'2026-09-08 08:08:23.000',0.07932029361483674,0.032142062773856145,9.788056218088746,0.03883202282597913,0.010109236434190323,0.021124310709980033,31.226036,121.46754499999999,NULL,4,177.5),(505,1,501,1006,'2026-09-08 08:08:24.000',0.08110999321929178,0.038397219969689915,9.788142819723632,0.039934826976088786,0.014140129733436145,0.021591136747425348,31.226048,121.46755999999999,NULL,4,180),(506,1,501,1006,'2026-09-08 08:08:25.000',0.08150942415164741,0.04433844804476858,9.788268860608836,0.03967229867194101,0.017809807292447882,0.021883192594887885,31.22606,121.467575,NULL,4,182.5),(507,1,501,1006,'2026-09-08 08:08:26.000',0.08050773433224524,0.04989774921925783,9.788434062371296,0.03805388670880883,0.021024525608097637,0.021998114196387517,31.226072,121.46758999999999,NULL,4,185),(508,1,501,1006,'2026-09-08 08:08:27.000',0.07812163134329392,0.05501171994073591,9.78863806014749,0.03513784020903609,0.0237021633082389,0.02193497131511631,31.226084,121.46760499999999,NULL,4,187.5),(509,1,501,1006,'2026-09-08 08:08:28.000',0.0743950580987211,0.05962230780541526,9.788880403389276,0.03102911214701682,0.025774318977738693,0.021694275063272043,31.226096,121.46762,NULL,4,190),(510,1,501,1006,'2026-09-08 08:08:29.000',0.06939833544224615,0.06367750387550428,9.789160556858974,0.02587558193109294,0.0271880585022608,0.021277973764843208,31.226108,121.46763499999999,NULL,4,192.5),(511,1,501,1006,'2026-09-08 08:08:30.000',0.06322678844909471,0.0671319620476347,9.789477901811482,0.019862732997428835,0.02790726729315046,0.02068943718483413,31.226119999999998,121.46764999999999,NULL,4,195),(512,1,501,1006,'2026-09-08 08:08:31.000',0.055998883309787695,0.06994753800880715,9.789831737360835,0.01320697697739533,0.027913572850247967,0.01993342925258791,31.226132,121.467665,NULL,4,197.5),(513,1,501,1006,'2026-09-08 08:08:32.000',0.047853911251491646,0.0720937412880033,9.79022128202818,0.006147864711899095,0.027206814095365486,0.01901606949999813,31.226143999999998,121.46767999999999,NULL,4,200),(514,1,501,1006,'2026-09-08 08:08:33.000',0.038949264816113466,0.07354809496172285,9.790645675467736,-0.0010605355498385528,0.025805045487098825,0.01794478352675041,31.226156,121.46769499999999,NULL,4,202.5),(515,1,501,1006,'2026-09-08 08:08:34.000',0.029457359791213774,0.07429639868753289,9.79110398036696,-0.008158782455235943,0.02374407581186066,0.016728242893553326,31.226167999999998,121.46771,NULL,4,205),(516,1,501,1006,'2026-09-08 08:08:35.000',0.019562263023807522,0.07433289190778578,9.791595184516682,-0.014891399239514888,0.021076553432917196,0.0153762949298953,31.22618,121.46772499999999,NULL,4,207.5),(517,1,501,1006,'2026-09-08 08:08:36.000',0.009456092102534758,0.07366031527184416,9.792118203046662,-0.021016068725285025,0.017870621365139755,0.013899883024502175,31.226191999999998,121.46773999999999,NULL,4,210),(518,1,501,1006,'2026-09-08 08:08:37.000',-0.0006647426421051671,0.07228986955487465,9.792671880821633,-0.026312354688444735,0.014208176532165537,0.012310958043704513,31.226204,121.467755,NULL,4,212.5),(519,1,501,1006,'2026-09-08 08:08:38.000',-0.010603380284110694,0.07024107258966997,9.79325499499252,-0.030589635695105075,0.0101827776740025,0.010622381594744962,31.226215999999997,121.46776999999999,NULL,4,215),(520,1,501,1006,'2026-09-08 08:08:39.000',-0.02016636041286872,0.06754151596006346,9.79386625769722,-0.03369396585859959,0.005897255348481033,0.008847821917060452,31.226228,121.46778499999999,NULL,4,217.5),(521,1,501,1006,'2026-09-08 08:08:40.000',-0.029167407850970162,0.06422652441542322,9.794504318904965,-0.035513615587447055,0.0014610850801045085,0.00700164324425474,31.226239999999997,121.4678,NULL,4,220),(522,1,501,1006,'2026-09-08 08:08:41.000',-0.03743107692038895,0.06033872214080938,9.795167769397986,-0.03598309290426895,-0.003012409239656562,0.0050987895323203495,31.226252,121.46781499999999,NULL,4,222.5),(523,1,501,1006,'2026-09-08 08:08:42.000',-0.04479618394668715,0.055927511142464366,9.795855143883916,-0.03508550060224257,-0.007408950260268084,0.003154663495280211,31.226264,121.46782999999999,NULL,4,225),(524,1,501,1006,'2026-09-08 08:08:43.000',-0.05111896083453433,0.05104846806975824,9.796564924232001,-0.03285314440142365,-0.011616226436563017,0.0011850019273944906,31.226276,121.467845,NULL,4,227.5),(525,1,501,1006,'2026-09-08 08:08:44.000',-0.056275868005772514,0.04576266677972608,9.797295542826063,-0.029366370216461067,-0.015526761075820036,-0.0007942516788540084,31.226288,121.46785999999999,NULL,4,230),(526,1,501,1006,'2026-09-08 08:08:45.000',-0.06016601165671835,0.04013593484699074,9.7980453860267,-0.02475067238421834,-0.019040657876445485,-0.002767076187902675,31.2263,121.46787499999999,NULL,4,232.5),(527,1,501,1006,'2026-09-08 08:08:46.000',-0.06271311803394508,0.03423805301933401,9.798812797735179,-0.01917217693061299,-0.022068152822276005,-0.004717502504733997,31.226312,121.46789,NULL,4,235),(528,1,501,1006,'2026-09-08 08:08:47.000',-0.0638670260959083,0.02814190730782168,9.79959608305107,-0.012831662440809926,-0.024531907243262163,-0.006629742837258982,31.226323999999998,121.46790499999999,NULL,4,237.5),(529,1,501,1006,'2026-09-08 08:08:48.000',-0.0636046693518874,0.021922603971883586,9.800393512015605,-0.005957333730796689,-0.026368983465300914,-0.008488318491135408,31.226336,121.46791999999999,NULL,4,240),(530,1,501,1006,'2026-09-08 08:08:49.000',-0.06193052766534535,0.015656558107191063,9.801203323432441,0.001203391593041705,-0.02753245258038956,-0.010278185162586275,31.226347999999998,121.467935,NULL,4,242.5),(531,1,501,1006,'2026-09-08 08:08:50.000',-0.058876540180424236,0.009420566862157106,9.802023728757439,0.008392788072070553,-0.027992593265911633,-0.011984854715026713,31.22636,121.46794999999999,NULL,4,245),(532,1,501,1006,'2026-09-08 08:08:51.000',-0.054501481074901104,0.0032908784935667193,9.802852916048817,0.015352098328919206,-0.02773765102870003,-0.013594512453778936,31.226371999999998,121.46796499999999,NULL,4,247.5),(533,1,501,1006,'2026-09-08 08:08:52.000',-0.048889810354210694,-0.0026577314789998623,9.80368905396901,0.021830846141331232,-0.02677413847865778,-0.015094128949586613,31.226384,121.46798,NULL,4,250),(534,1,501,1006,'2026-09-08 08:08:53.000',-0.042150022173407395,-0.00835286584726467,9.804530295829329,0.027595851464573315,-0.025126668961316323,-0.016471565505773673,31.226395999999998,121.46799499999999,NULL,4,252.5),(535,1,501,1006,'2026-09-08 08:08:54.000',-0.0344125230061828,-0.013725382066205374,9.805374783668565,0.03243962293795627,-0.022837327799260246,-0.017715672415336052,31.226408,121.46800999999999,NULL,4,255),(536,1,501,1006,'2026-09-08 08:08:55.000',-0.02582708117987808,-0.018710228787628534,9.806220652356458,0.03618782581631804,-0.019964597204328176,-0.018816379212624693,31.226419999999997,121.468025,NULL,4,257.5),(537,1,501,1006,'2026-09-08 08:08:56.000',-0.016559897682813064,-0.02324723246162693,9.807066033713017,0.03870555654419549,-0.016581862324175092,-0.01976477618907115,31.226432,121.46803999999999,NULL,4,260),(538,1,501,1006,'2026-09-08 08:08:57.000',-0.0067903555610684466,-0.02728182449695321,9.807909060634561,0.0399021981411548,-0.012775536586879913,-0.02055318651312697,31.226443999999997,121.46805499999999,NULL,4,262.5),(539,1,501,1006,'2026-09-08 08:08:58.000',0.0032924884889069736,-0.03076570019105201,9.808747871217408,0.03973468164554044,-0.008642854232487694,-0.021175228370636973,31.226456,121.46807,NULL,4,265),(540,1,501,1006,'2026-09-08 08:08:59.000',0.013493601680907168,-0.03365740146644402,9.809580612870048,0.038209036232290515,-0.004289386422220827,-0.02162586662265101,31.226468,121.46808499999999,NULL,4,267.5),(541,1,501,1006,'2026-09-08 08:09:00.000',0.023615789500615575,-0.03592281637236179,9.810405446404772,0.03538017221370753,0.0001736556225733537,-0.02190145356252734,31.22648,121.46809999999999,NULL,4,270),(542,1,501,1006,'2026-09-08 08:09:01.000',0.03346355223066691,-0.037535589317846896,9.811220550099687,0.03134990473331842,0.004632261559252424,-0.021999758442417736,31.226492,121.468115,NULL,4,272.5),(543,1,501,1006,'2026-09-08 08:09:02.000',0.042846908176573564,-0.038477437082754126,9.81202412372216,0.026263289283106964,0.008972534367478883,-0.021919985530131934,31.226504,121.46812999999999,NULL,4,275),(544,1,501,1006,'2026-09-08 08:09:03.000',0.051585108782684894,-0.03873836679320751,9.812814392504801,0.020303400934454638,0.013083599897948842,-0.021662780550218818,31.226516,121.46814499999999,NULL,4,277.5),(545,1,501,1006,'2026-09-08 08:09:04.000',0.0595101729429645,-0.03831679323423347,9.8135896110652,0.013684745186260767,0.01686043920057278,-0.021230225457127046,31.226528,121.46816,NULL,4,280),(546,1,501,1006,'2026-09-08 08:09:05.000',0.06647017134948592,-0.03721955409021537,9.814348067260768,0.006645537583893792,0.020206571279053606,-0.02062582158275422,31.22654,121.46817499999999,NULL,4,282.5),(547,1,501,1006,'2026-09-08 08:09:06.000',0.07233219661292685,-0.03546182293874682,9.815088085970167,-0.000560870022700452,0.023036517739739363,-0.01985446129479658,31.226551999999998,121.46818999999999,NULL,4,285),(548,1,501,1006,'2026-09-08 08:09:07.000',0.07698496103827061,-0.033066921060478836,9.815808032792965,-0.007675107999647724,0.025277986374221077,-0.01892238839531287,31.226564,121.468205,NULL,4,287.5),(549,1,501,1006,'2026-09-08 08:09:08.000',0.08034097122508256,-0.03006603035170143,9.816506317659368,-0.014441124039041112,0.02687371789511755,-0.017837147580055942,31.226575999999998,121.46821999999999,NULL,4,290),(550,1,501,1006,'2026-09-08 08:09:09.000',0.08233823694253607,-0.026497810822874047,9.817181398342038,-0.020615398873205758,0.027782948649378525,-0.016607523367677207,31.226588,121.46823499999999,NULL,4,292.5),(551,1,501,1006,'2026-09-08 08:09:10.000',0.08294148084278548,-0.02240792732065687,9.81783178386224,-0.0259757109056677,0.027982451943463493,-0.015243468993141303,31.226599999999998,121.46825,NULL,4,295),(552,1,501,1006,'2026-09-08 08:09:11.000',0.08214282534398648,-0.01784849120923991,9.818456037782815,-0.03032913430635844,0.027467131379290494,-0.013756025840928254,31.226612,121.46826499999999,NULL,4,297.5),(553,1,501,1006,'2026-09-08 08:09:12.000',0.07996194324511231,-0.012877423775639999,9.819052781380677,-0.03351898270737037,0.026250151043933183,-0.012157234070170796,31.226623999999997,121.46828,NULL,4,300),(554,1,501,1006,'2026-09-08 08:09:13.000',0.07644566912851637,-0.0075577490707018375,9.819620696691864,-0.03543044858503128,0.02436259922731368,-0.010460035155178146,31.226636,121.468295,NULL,4,302.5),(555,1,501,1006,'2026-09-08 08:09:14.000',0.07166707915759163,-0.0019568247513429837,9.82015852942237,-0.03599473535830937,0.02185269425836691,-0.008678167130231496,31.226647999999997,121.46830999999999,NULL,4,305),(556,1,501,1006,'2026-09-08 08:09:15.000',0.06572405727942399,0.0038544797601941638,9.820665091718386,-0.03519153348300815,0.018784552746937792,-0.006826053386599824,31.22666,121.468325,NULL,4,307.5),(557,1,501,1006,'2026-09-08 08:09:16.000',0.05873737589245348,0.009802647846751306,9.82113926478977,-0.0330497514233302,0.015236551697203914,-0.004918685921908103,31.226671999999997,121.46834,NULL,4,310),(558,1,501,1006,'2026-09-08 08:09:17.000',0.05084832854019784,0.015812412525781548,9.821580001381012,-0.029646475192027538,0.011299326333148355,-0.00297150398690432,31.226684,121.46835499999999,NULL,4,312.5),(559,1,501,1006,'2026-09-08 08:09:18.000',0.04221596095813351,0.021807674676867735,9.82198632808419,-0.025104193906879173,0.007073454782493567,-0.0010002691119185318,31.226696,121.46837,NULL,4,315),(560,1,501,1006,'2026-09-08 08:09:19.000',0.033013954660337144,0.027712431546836596,9.822357347488833,-0.01958639121996216,0.002666888764854574,0.00097906247537868,31.226708,121.468385,NULL,4,317.5),(561,1,501,1006,'2026-09-08 08:09:20.000',0.023427224051672066,0.03345170428730663,9.822692240163937,-0.01329166129092343,-0.0018078040817092373,0.002950469008204457,31.22672,121.46839999999999,NULL,4,320),(562,1,501,1006,'2026-09-08 08:09:21.000',0.013648293657112287,0.038952453290701704,9.822990266467754,-0.006446561079369117,-0.006236315789776539,0.004897992869398,31.226732,121.468415,NULL,4,322.5),(563,1,501,1006,'2026-09-08 08:09:22.000',0.0038735263625354534,0.04414447023781752,9.823250768181357,0.0007025437866890732,-0.010505518109118012,0.00680586976089609,31.226744,121.46843,NULL,4,325),(564,1,501,1006,'2026-09-08 08:09:23.000',-0.0057007235232092,0.04896123605115112,9.823473169962384,0.007898346086668022,-0.014506352416859528,0.00865865630837815,31.226755999999998,121.46844499999999,NULL,4,327.5),(565,1,501,1006,'2026-09-08 08:09:24.000',-0.0148819571039902,0.05334073436000478,9.823656980615732,0.014881857887901683,-0.018136615667253386,0.01044135506818558,31.226768,121.46846,NULL,4,330),(566,1,501,1006,'2026-09-08 08:09:25.000',-0.023485302350815387,0.05722621062087319,9.82380179417841,0.021401731917528526,-0.02130357121276154,0.012139535924637975,31.226779999999998,121.468475,NULL,4,332.5),(567,1,501,1006,'2026-09-08 08:09:26.000',-0.031337136370966585,0.0605668676933239,9.823907290816136,0.027223307935344596,-0.023926317801893904,0.013739452895095249,31.226792,121.46848999999999,NULL,4,335),(568,1,501,1006,'2026-09-08 08:09:27.000',-0.03827848760703444,0.06331848943954585,9.823973237529735,0.032137058514821924,-0.02593785623672973,0.015228155397281482,31.226803999999998,121.468505,NULL,4,337.5),(569,1,501,1006,'2026-09-08 08:09:28.000',-0.04416815138732712,0.06544398478568744,9.823999488669733,0.035966130255719674,-0.027286800896454626,0.016593593078212333,31.226816,121.46852,NULL,4,340),(570,1,501,1006,'2026-09-08 08:09:29.000',-0.04888545785822529,0.06691384564451923,9.823985986258032,0.038572709008501245,-0.027938692405307376,0.017824713356187582,31.226827999999998,121.46853499999999,NULL,4,342.5),(571,1,501,1006,'2026-09-08 08:09:30.000',-0.052332638131207046,0.06770651314021366,9.823932760115973,0.03986298001639989,-0.027876877912263037,0.018911550886288413,31.22684,121.46855,NULL,4,345),(572,1,501,1006,'2026-09-08 08:09:31.000',-0.05443674233937019,0.06780864768455265,9.82383992779846,0.03979050445202932,-0.02710293649532757,0.019845308225201194,31.226851999999997,121.468565,NULL,4,347.5),(573,1,501,1006,'2026-09-08 08:09:32.000',-0.05515107206648513,0.06721529961624624,9.823707694334335,0.03835789082182169,-0.025636638823305736,0.020618427042420596,31.226864,121.46857999999999,NULL,4,350),(574,1,501,1006,'2026-09-08 08:09:33.000',-0.05445609911434463,0.06592997831723113,9.823536351773553,0.03561670108189123,-0.02351544210550074,0.021224649301413268,31.226875999999997,121.468595,NULL,4,352.5),(575,1,501,1006,'2026-09-08 08:09:34.000',-0.05235985262548923,0.0639646189472749,9.823326278542163,0.03166559484435536,-0.020793533231075113,0.021659067915506678,31.226888,121.46861,NULL,4,355),(576,1,501,1006,'2026-09-08 08:09:35.000',-0.04889776698159361,0.06133944717610819,9.823077938606513,0.02664677846696884,-0.017540444541489494,0.02191816646846931,31.2269,121.46862499999999,NULL,4,357.5),(577,1,501,1006,'2026-09-08 08:09:36.000',-0.0441319934493274,0.058082743525675426,9.822791880448547,0.02074088682876575,-0.013839277596715941,0.021999847678261027,31.226912,121.46864,NULL,4,0),(578,1,501,1006,'2026-09-08 08:09:37.000',-0.038150189038887575,0.05423051014902894,9.822468735854416,0.014160482004434052,-0.009784580309884255,0.02190345037355398,31.226924,121.468655,NULL,4,2.5),(579,1,501,1006,'2026-09-08 08:09:38.000',-0.03106380627029251,0.04982604405221047,9.822109218519138,0.007142402830076906,-0.005479931679879782,0.021629754845606336,31.226936,121.46866999999999,NULL,4,5),(580,1,501,1006,'2026-09-08 08:09:39.000',-0.023005917308778413,0.0449194218969135,9.821714122470324,-0.00006075928880441969,-0.0010352958209392574,0.021180976532168105,31.226948,121.468685,NULL,4,7.5),(581,1,501,1006,'2026-09-08 08:09:40.000',-0.014128615042085848,0.03956690259111378,9.821284320314493,-0.007189751528403296,0.003435787118287776,0.02056074808454518,31.22696,121.4687,NULL,4,10),(582,1,501,1006,'2026-09-08 08:09:41.000',-0.004600041950853995,0.033830254869270424,9.820820761309848,-0.013987990552330477,0.007819101387028073,0.01977408996297963,31.226972,121.46871499999999,NULL,4,12.5),(583,1,501,1006,'2026-09-08 08:09:42.000',0.005398895093316236,0.027776017971116073,9.820324469269742,-0.020210797338403585,0.01200267332322048,0.01882736979836411,31.226983999999998,121.46873,NULL,4,15),(584,1,501,1006,'2026-09-08 08:09:43.000',0.015678059821783642,0.021474704337483854,9.819796540301493,-0.025634203550956976,0.015879631769228065,0.017728250849236717,31.226996,121.468745,NULL,4,17.5),(585,1,501,1006,'2026-09-08 08:09:44.000',0.026041802186478172,0.014999953943321844,9.819238140385531,-0.030063012503861654,0.019350938141860185,0.016485629971275013,31.227007999999998,121.46875999999999,NULL,4,20),(586,1,501,1006,'2026-09-08 08:09:45.000',0.036292781898441415,0.008427650473458372,9.81865050280022,-0.03333782458786295,0.022327916415889063,0.015109565601394771,31.22702,121.468775,NULL,4,22.5),(587,1,501,1006,'2026-09-08 08:09:46.000',0.04623582507271408,0.0018350100088199177,9.818034925398045,-0.03534077430636363,0.024734518391532,0.013611196339391375,31.227031999999998,121.46879,NULL,4,25),(588,1,501,1006,'2026-09-08 08:09:47.000',0.055681738517133726,-0.00470034677599927,9.81739276773919,-0.035999772434951546,0.026509266378664197,0.012002650786164491,31.227044,121.46880499999999,NULL,4,27.5),(589,1,501,1006,'2026-09-08 08:09:48.000',0.06445100703139772,-0.011101327702640142,9.816725448088812,-0.03529110062286626,0.027606823671047033,0.010296949368346929,31.227055999999997,121.46882,NULL,4,30),(590,1,501,1006,'2026-09-08 08:09:49.000',0.07237730137196687,-0.0172922962002897,9.816034440284684,-0.03324026505272638,0.027999152692131258,0.008507898944017876,31.227068,121.468835,NULL,4,32.5),(591,1,501,1006,'2026-09-08 08:09:50.000',0.07931072824323639,-0.02319998124355075,9.815321270482071,-0.02992107843399864,0.027676231227097167,0.006649981042621991,31.227079999999997,121.46884999999999,NULL,4,35),(592,1,501,1006,'2026-09-08 08:09:51.000',0.0851207587233881,-0.0287543591285853,9.814587513783087,-0.02545300337066774,0.02664630844467443,0.004738234643736919,31.227092,121.468865,NULL,4,37.5),(593,1,501,1006,'2026-09-08 08:09:52.000',0.08969877782568376,-0.0338894964385615,9.813834790757925,-0.019996852719370503,0.02493569416855279,0.002788134443541652,31.227104,121.46888,NULL,4,40),(594,1,501,1006,'2026-09-08 08:09:53.000',0.09296020530953054,-0.03854434401747037,9.813064763865686,-0.013749001688677645,0.02258808678153727,0.0008154655943636036,31.227116,121.46889499999999,NULL,4,42.5),(595,1,501,1006,'2026-09-08 08:09:54.000',0.09484614624538254,-0.042663472362451924,9.81227913378267,-0.006934319994930485,0.019663456931426838,-0.0011638040687744447,31.227128,121.46891,NULL,4,45),(596,1,501,1006,'2026-09-08 08:09:55.000',0.09532453903926326,-0.0461977395517456,9.81147963564629,0.0002019215428483473,0.01623651555483531,-0.0031336532803362223,31.22714,121.468925,NULL,4,47.5),(597,1,501,1006,'2026-09-08 08:09:56.000',0.09439077845634516,-0.04910488363971444,9.810668035222841,0.007402878674938383,0.012394805353945526,-0.005078137028951433,31.227152,121.46893999999999,NULL,4,50),(598,1,501,1006,'2026-09-08 08:09:57.000',0.09206780145617734,-0.0513500323622442,9.809846125007656,0.014409377938380723,0.00823646448025534,-0.006981515624850803,31.227164,121.468955,NULL,4,52.5),(599,1,501,1006,'2026-09-08 08:09:58.000',0.0884056341637895,-0.05290612399416985,9.809015720266203,0.02096924470638247,0.003867719552978735,-0.008828382105320911,31.227176,121.46897,NULL,4,55),(600,1,501,1006,'2026-09-08 08:09:59.000',0.08348040884532283,-0.053754234273165905,9.808178655024903,0.02684637933890619,-0.0005998279459629722,-0.010603786946886145,31.227187999999998,121.46898499999999,NULL,4,57.5);
/*!40000 ALTER TABLE `imu_gnss` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `infra_connection`
--

DROP TABLE IF EXISTS `infra_connection`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `infra_connection` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `tenant_id` bigint unsigned NOT NULL DEFAULT '1',
  `name` varchar(128) NOT NULL,
  `conn_type` varchar(32) NOT NULL,
  `endpoint` varchar(255) DEFAULT NULL,
  `username` varchar(64) DEFAULT NULL,
  `password` varchar(255) DEFAULT NULL COMMENT 'åŠ å¯†å­˜å‚¨',
  `status` varchar(16) NOT NULL DEFAULT 'online' COMMENT 'online/degraded/offline',
  `metrics` json DEFAULT NULL COMMENT '{records,throughput,latency,...}',
  `last_check` datetime(3) DEFAULT NULL,
  `remark` varchar(255) DEFAULT NULL,
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_ic_name` (`name`),
  KEY `idx_infra_connection_tenant` (`tenant_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='åŸºç¡€è®¾æ–½æ•°æ®æºè¿žæŽ¥';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `infra_connection`
--

LOCK TABLES `infra_connection` WRITE;
/*!40000 ALTER TABLE `infra_connection` DISABLE KEYS */;
/*!40000 ALTER TABLE `infra_connection` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `mag_api_client`
--

DROP TABLE IF EXISTS `mag_api_client`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `mag_api_client` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `tenant_id` bigint unsigned NOT NULL DEFAULT '1',
  `client_id` varchar(64) NOT NULL,
  `client_secret` varchar(128) NOT NULL,
  `client_name` varchar(128) NOT NULL,
  `scopes` varchar(512) DEFAULT NULL,
  `rate_limit_rpm` int NOT NULL DEFAULT '600',
  `status` varchar(16) NOT NULL DEFAULT 'active',
  `expire_at` datetime(3) DEFAULT NULL,
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_mag_api_client_id` (`client_id`),
  KEY `idx_mag_api_client_tenant` (`tenant_id`)
) ENGINE=InnoDB AUTO_INCREMENT=4 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `mag_api_client`
--

LOCK TABLES `mag_api_client` WRITE;
/*!40000 ALTER TABLE `mag_api_client` DISABLE KEYS */;
INSERT INTO `mag_api_client` VALUES (1,1,'mag-demo-client','f1c4cb7179aa99908a86e38ca3c04eef2208a4b2a4bc56d3c69bb934a21f0692','M1Demo','mag:read,mag:write',600,'active',NULL,'2026-09-11 20:07:32.902','2026-09-11 20:07:32.902');
/*!40000 ALTER TABLE `mag_api_client` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `mag_coverage_cell`
--

DROP TABLE IF EXISTS `mag_coverage_cell`;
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
  KEY `idx_mag_coverage_cell_tenant` (`tenant_id`),
  CONSTRAINT `fk_mcc_mag` FOREIGN KEY (`mag_map_id`) REFERENCES `mag_map_product` (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=364 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='ç£å›¾è¦†ç›–æ ¼ç‚¹';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `mag_coverage_cell`
--

LOCK TABLES `mag_coverage_cell` WRITE;
/*!40000 ALTER TABLE `mag_coverage_cell` DISABLE KEYS */;
INSERT INTO `mag_coverage_cell` VALUES (253,1,2001,7,0,121.500000,121.509000,31.258000,31.270000,1,1.35,'good','2026-09-10 21:55:23.055'),(254,1,2001,6,0,121.490000,121.499000,31.258000,31.270000,1,1.30,'good','2026-09-10 21:55:23.055'),(255,1,2001,5,0,121.480000,121.489000,31.258000,31.270000,1,1.25,'good','2026-09-10 21:55:23.055'),(256,1,2001,4,0,121.470000,121.479000,31.258000,31.270000,1,1.20,'good','2026-09-10 21:55:23.055'),(257,1,2001,3,0,121.460000,121.469000,31.258000,31.270000,1,1.15,'good','2026-09-10 21:55:23.055'),(258,1,2001,2,0,121.450000,121.459000,31.258000,31.270000,1,1.10,'good','2026-09-10 21:55:23.055'),(259,1,2001,1,0,121.440000,121.449000,31.258000,31.270000,0,NULL,NULL,'2026-09-10 21:55:23.055'),(260,1,2001,0,0,121.430000,121.439000,31.258000,31.270000,1,1.00,'good','2026-09-10 21:55:23.055'),(261,1,2001,7,1,121.500000,121.509000,31.245000,31.257000,1,1.40,'good','2026-09-10 21:55:23.055'),(262,1,2001,6,1,121.490000,121.499000,31.245000,31.257000,1,1.35,'good','2026-09-10 21:55:23.055'),(263,1,2001,5,1,121.480000,121.489000,31.245000,31.257000,1,1.30,'good','2026-09-10 21:55:23.055'),(264,1,2001,4,1,121.470000,121.479000,31.245000,31.257000,1,1.25,'good','2026-09-10 21:55:23.055'),(265,1,2001,3,1,121.460000,121.469000,31.245000,31.257000,1,1.20,'good','2026-09-10 21:55:23.055'),(266,1,2001,2,1,121.450000,121.459000,31.245000,31.257000,0,NULL,NULL,'2026-09-10 21:55:23.055'),(267,1,2001,1,1,121.440000,121.449000,31.245000,31.257000,1,1.10,'good','2026-09-10 21:55:23.055'),(268,1,2001,0,1,121.430000,121.439000,31.245000,31.257000,1,1.05,'good','2026-09-10 21:55:23.055'),(269,1,2001,7,2,121.500000,121.509000,31.232000,31.244000,1,1.45,'good','2026-09-10 21:55:23.055'),(270,1,2001,6,2,121.490000,121.499000,31.232000,31.244000,1,1.40,'good','2026-09-10 21:55:23.055'),(271,1,2001,5,2,121.480000,121.489000,31.232000,31.244000,1,1.35,'good','2026-09-10 21:55:23.055'),(272,1,2001,4,2,121.470000,121.479000,31.232000,31.244000,1,1.30,'good','2026-09-10 21:55:23.055'),(273,1,2001,3,2,121.460000,121.469000,31.232000,31.244000,0,NULL,NULL,'2026-09-10 21:55:23.055'),(274,1,2001,2,2,121.450000,121.459000,31.232000,31.244000,1,1.20,'good','2026-09-10 21:55:23.055'),(275,1,2001,1,2,121.440000,121.449000,31.232000,31.244000,1,1.15,'good','2026-09-10 21:55:23.055'),(276,1,2001,0,2,121.430000,121.439000,31.232000,31.244000,1,1.10,'good','2026-09-10 21:55:23.055'),(277,1,2001,7,3,121.500000,121.509000,31.219000,31.231000,1,1.50,'good','2026-09-10 21:55:23.055'),(278,1,2001,6,3,121.490000,121.499000,31.219000,31.231000,1,1.45,'good','2026-09-10 21:55:23.055'),(279,1,2001,5,3,121.480000,121.489000,31.219000,31.231000,1,1.40,'good','2026-09-10 21:55:23.055'),(280,1,2001,4,3,121.470000,121.479000,31.219000,31.231000,0,NULL,NULL,'2026-09-10 21:55:23.055'),(281,1,2001,3,3,121.460000,121.469000,31.219000,31.231000,1,1.30,'good','2026-09-10 21:55:23.055'),(282,1,2001,2,3,121.450000,121.459000,31.219000,31.231000,1,1.25,'good','2026-09-10 21:55:23.055'),(283,1,2001,1,3,121.440000,121.449000,31.219000,31.231000,1,1.20,'good','2026-09-10 21:55:23.055'),(284,1,2001,0,3,121.430000,121.439000,31.219000,31.231000,1,1.15,'good','2026-09-10 21:55:23.055'),(285,1,2001,7,4,121.500000,121.509000,31.206000,31.218000,1,1.55,'good','2026-09-10 21:55:23.055'),(286,1,2001,6,4,121.490000,121.499000,31.206000,31.218000,1,1.50,'good','2026-09-10 21:55:23.055'),(287,1,2001,5,4,121.480000,121.489000,31.206000,31.218000,0,NULL,NULL,'2026-09-10 21:55:23.055'),(288,1,2001,4,4,121.470000,121.479000,31.206000,31.218000,1,1.40,'good','2026-09-10 21:55:23.055'),(289,1,2001,3,4,121.460000,121.469000,31.206000,31.218000,1,1.35,'good','2026-09-10 21:55:23.055'),(290,1,2001,2,4,121.450000,121.459000,31.206000,31.218000,1,1.30,'good','2026-09-10 21:55:23.055'),(291,1,2001,1,4,121.440000,121.449000,31.206000,31.218000,1,1.25,'good','2026-09-10 21:55:23.055'),(292,1,2001,0,4,121.430000,121.439000,31.206000,31.218000,1,1.20,'good','2026-09-10 21:55:23.055'),(293,1,2001,7,5,121.500000,121.509000,31.193000,31.205000,1,1.60,'good','2026-09-10 21:55:23.055'),(294,1,2001,6,5,121.490000,121.499000,31.193000,31.205000,0,NULL,NULL,'2026-09-10 21:55:23.055'),(295,1,2001,5,5,121.480000,121.489000,31.193000,31.205000,1,1.50,'good','2026-09-10 21:55:23.055'),(296,1,2001,4,5,121.470000,121.479000,31.193000,31.205000,1,1.45,'good','2026-09-10 21:55:23.055'),(297,1,2001,3,5,121.460000,121.469000,31.193000,31.205000,1,1.40,'good','2026-09-10 21:55:23.055'),(298,1,2001,2,5,121.450000,121.459000,31.193000,31.205000,1,1.35,'good','2026-09-10 21:55:23.055'),(299,1,2001,1,5,121.440000,121.449000,31.193000,31.205000,1,1.30,'good','2026-09-10 21:55:23.055'),(300,1,2001,0,5,121.430000,121.439000,31.193000,31.205000,1,1.25,'good','2026-09-10 21:55:23.055'),(316,1,2002,7,0,121.576000,121.583000,31.229000,31.240000,1,1.35,'good','2026-09-10 21:55:23.058'),(317,1,2002,6,0,121.568000,121.575000,31.229000,31.240000,1,1.30,'good','2026-09-10 21:55:23.058'),(318,1,2002,5,0,121.560000,121.567000,31.229000,31.240000,1,1.25,'good','2026-09-10 21:55:23.058'),(319,1,2002,4,0,121.552000,121.559000,31.229000,31.240000,1,1.20,'good','2026-09-10 21:55:23.058'),(320,1,2002,3,0,121.544000,121.551000,31.229000,31.240000,1,1.15,'good','2026-09-10 21:55:23.058'),(321,1,2002,2,0,121.536000,121.543000,31.229000,31.240000,0,NULL,NULL,'2026-09-10 21:55:23.058'),(322,1,2002,1,0,121.528000,121.535000,31.229000,31.240000,1,1.05,'good','2026-09-10 21:55:23.058'),(323,1,2002,0,0,121.520000,121.527000,31.229000,31.240000,1,1.00,'good','2026-09-10 21:55:23.058'),(324,1,2002,7,1,121.576000,121.583000,31.217000,31.228000,1,1.40,'good','2026-09-10 21:55:23.058'),(325,1,2002,6,1,121.568000,121.575000,31.217000,31.228000,1,1.35,'good','2026-09-10 21:55:23.058'),(326,1,2002,5,1,121.560000,121.567000,31.217000,31.228000,1,1.30,'good','2026-09-10 21:55:23.058'),(327,1,2002,4,1,121.552000,121.559000,31.217000,31.228000,1,1.25,'good','2026-09-10 21:55:23.058'),(328,1,2002,3,1,121.544000,121.551000,31.217000,31.228000,0,NULL,NULL,'2026-09-10 21:55:23.058'),(329,1,2002,2,1,121.536000,121.543000,31.217000,31.228000,1,1.15,'good','2026-09-10 21:55:23.058'),(330,1,2002,1,1,121.528000,121.535000,31.217000,31.228000,1,1.10,'good','2026-09-10 21:55:23.058'),(331,1,2002,0,1,121.520000,121.527000,31.217000,31.228000,0,NULL,NULL,'2026-09-10 21:55:23.058'),(332,1,2002,7,2,121.576000,121.583000,31.205000,31.216000,1,1.45,'good','2026-09-10 21:55:23.058'),(333,1,2002,6,2,121.568000,121.575000,31.205000,31.216000,1,1.40,'good','2026-09-10 21:55:23.058'),(334,1,2002,5,2,121.560000,121.567000,31.205000,31.216000,1,1.35,'good','2026-09-10 21:55:23.058'),(335,1,2002,4,2,121.552000,121.559000,31.205000,31.216000,0,NULL,NULL,'2026-09-10 21:55:23.058'),(336,1,2002,3,2,121.544000,121.551000,31.205000,31.216000,1,1.25,'good','2026-09-10 21:55:23.058'),(337,1,2002,2,2,121.536000,121.543000,31.205000,31.216000,1,1.20,'good','2026-09-10 21:55:23.058'),(338,1,2002,1,2,121.528000,121.535000,31.205000,31.216000,0,NULL,NULL,'2026-09-10 21:55:23.058'),(339,1,2002,0,2,121.520000,121.527000,31.205000,31.216000,1,1.10,'good','2026-09-10 21:55:23.058'),(340,1,2002,7,3,121.576000,121.583000,31.193000,31.204000,1,1.50,'good','2026-09-10 21:55:23.058'),(341,1,2002,6,3,121.568000,121.575000,31.193000,31.204000,1,1.45,'good','2026-09-10 21:55:23.058'),(342,1,2002,5,3,121.560000,121.567000,31.193000,31.204000,0,NULL,NULL,'2026-09-10 21:55:23.058'),(343,1,2002,4,3,121.552000,121.559000,31.193000,31.204000,1,1.35,'good','2026-09-10 21:55:23.058'),(344,1,2002,3,3,121.544000,121.551000,31.193000,31.204000,1,1.30,'good','2026-09-10 21:55:23.058'),(345,1,2002,2,3,121.536000,121.543000,31.193000,31.204000,0,NULL,NULL,'2026-09-10 21:55:23.058'),(346,1,2002,1,3,121.528000,121.535000,31.193000,31.204000,1,1.20,'good','2026-09-10 21:55:23.058'),(347,1,2002,0,3,121.520000,121.527000,31.193000,31.204000,1,1.15,'good','2026-09-10 21:55:23.058'),(348,1,2002,7,4,121.576000,121.583000,31.181000,31.192000,1,1.55,'good','2026-09-10 21:55:23.058'),(349,1,2002,6,4,121.568000,121.575000,31.181000,31.192000,0,NULL,NULL,'2026-09-10 21:55:23.058'),(350,1,2002,5,4,121.560000,121.567000,31.181000,31.192000,1,1.45,'good','2026-09-10 21:55:23.058'),(351,1,2002,4,4,121.552000,121.559000,31.181000,31.192000,1,1.40,'good','2026-09-10 21:55:23.058'),(352,1,2002,3,4,121.544000,121.551000,31.181000,31.192000,0,NULL,NULL,'2026-09-10 21:55:23.058'),(353,1,2002,2,4,121.536000,121.543000,31.181000,31.192000,1,1.30,'good','2026-09-10 21:55:23.058'),(354,1,2002,1,4,121.528000,121.535000,31.181000,31.192000,1,1.25,'good','2026-09-10 21:55:23.058'),(355,1,2002,0,4,121.520000,121.527000,31.181000,31.192000,1,1.20,'good','2026-09-10 21:55:23.058'),(356,1,2002,7,5,121.576000,121.583000,31.169000,31.180000,0,NULL,NULL,'2026-09-10 21:55:23.058'),(357,1,2002,6,5,121.568000,121.575000,31.169000,31.180000,1,1.55,'good','2026-09-10 21:55:23.058'),(358,1,2002,5,5,121.560000,121.567000,31.169000,31.180000,1,1.50,'good','2026-09-10 21:55:23.058'),(359,1,2002,4,5,121.552000,121.559000,31.169000,31.180000,0,NULL,NULL,'2026-09-10 21:55:23.058'),(360,1,2002,3,5,121.544000,121.551000,31.169000,31.180000,1,1.40,'good','2026-09-10 21:55:23.058'),(361,1,2002,2,5,121.536000,121.543000,31.169000,31.180000,1,1.35,'good','2026-09-10 21:55:23.058'),(362,1,2002,1,5,121.528000,121.535000,31.169000,31.180000,1,1.30,'good','2026-09-10 21:55:23.058'),(363,1,2002,0,5,121.520000,121.527000,31.169000,31.180000,1,1.25,'good','2026-09-10 21:55:23.058');
/*!40000 ALTER TABLE `mag_coverage_cell` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `mag_map_history`
--

DROP TABLE IF EXISTS `mag_map_history`;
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
) ENGINE=InnoDB AUTO_INCREMENT=4 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='磁图版本历史';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `mag_map_history`
--

LOCK TABLES `mag_map_history` WRITE;
/*!40000 ALTER TABLE `mag_map_history` DISABLE KEYS */;
INSERT INTO `mag_map_history` VALUES (1,2001,'v2.3','A区完整覆盖，漂移修正 DRIFT-Q3','当前生效','MAP-0301','2026-09-01'),(2,2001,'v2.2','B区补测增量更新','已作废','MAP-0290','2026-08-15'),(3,2001,'v2.1','初版建图','已过期','MAP-0280','2026-07-01');
/*!40000 ALTER TABLE `mag_map_history` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `mag_map_product`
--

DROP TABLE IF EXISTS `mag_map_product`;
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
  KEY `idx_mag_map_product_tenant` (`tenant_id`),
  CONSTRAINT `fk_mm_project` FOREIGN KEY (`project_id`) REFERENCES `project` (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=2007 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='磁图产品 SM-3(7态)';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `mag_map_product`
--

LOCK TABLES `mag_map_product` WRITE;
/*!40000 ALTER TABLE `mag_map_product` DISABLE KEYS */;
INSERT INTO `mag_map_product` VALUES (2001,1,'MAG-EA-120','华东试验场 120m 层磁图',1,'v2.3','CURRENT',NULL,0.92,NULL,5.00,3.50,'2026-01-01 00:00:00.000','2027-01-01 00:00:00.000','{\"rate\": {\"bx\": 0.02, \"by\": -0.01, \"bz\": 0.01}, \"model\": \"linear\", \"offsets\": {\"bx\": 12.3, \"by\": -8.1, \"bz\": 5.6}, \"base_version\": \"v2.2\"}',NULL,NULL,NULL,NULL,NULL,NULL,NULL,'2026-08-31 21:55:23.000','admin','2026-09-10 21:55:23.050','2026-09-10 21:55:23.050'),(2002,1,'MAG-NW-080','西北管廊 80m 层磁图',2,'v1.5','GRAY',NULL,0.78,NULL,10.00,6.00,'2026-06-01 00:00:00.000','2026-12-01 00:00:00.000','{\"rate\": {\"bx\": 0.01, \"by\": 0.01, \"bz\": 0.00}, \"model\": \"linear\", \"offsets\": {\"bx\": -2.1, \"by\": 4.4, \"bz\": 0.9}, \"base_version\": \"v1.4\"}',NULL,NULL,NULL,NULL,NULL,NULL,NULL,'2026-09-09 21:55:23.000','admin','2026-09-10 21:55:23.050','2026-09-10 21:55:23.050');
/*!40000 ALTER TABLE `mag_map_product` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `mag_raw`
--

DROP TABLE IF EXISTS `mag_raw`;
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
  KEY `idx_mag_raw_tenant` (`tenant_id`),
  CONSTRAINT `fk_mr_device` FOREIGN KEY (`device_id`) REFERENCES `device` (`id`),
  CONSTRAINT `fk_mraw_mission` FOREIGN KEY (`task_id`) REFERENCES `mission` (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=601 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='地磁原始数据';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `mag_raw`
--

LOCK TABLES `mag_raw` WRITE;
/*!40000 ALTER TABLE `mag_raw` DISABLE KEYS */;
INSERT INTO `mag_raw` VALUES (1,1,501,1006,'2026-09-08 08:00:00.000',0.482,0.5860000000000001,0.558,31.22,121.46,NULL,1),(2,1,501,1006,'2026-09-08 08:00:01.000',0.5005876948509267,0.5867345797152288,0.56738531802491,31.220012,121.460015,NULL,2),(3,1,501,1006,'2026-09-08 08:00:02.000',0.5190417520966052,0.586460142639413,0.5767282267598244,31.220024,121.46002999999999,NULL,2),(4,1,501,1006,'2026-09-08 08:00:03.000',0.5372294990822944,0.5851833388120466,0.585997256708262,31.220036,121.460045,NULL,2),(5,1,501,1006,'2026-09-08 08:00:04.000',0.5550201860866976,0.5829160022452725,0.5951611543443691,31.220048,121.46006,NULL,2),(6,1,501,1006,'2026-09-08 08:00:05.000',0.5722859304200666,0.5796750845888431,0.6041889872496408,31.22006,121.46007499999999,NULL,2),(7,1,501,1006,'2026-09-08 08:00:06.000',0.5889026398204739,0.575482562291181,0.6130502481814565,31.220072,121.46009,NULL,2),(8,1,501,1006,'2026-09-08 08:00:07.000',0.6047509084807262,0.5703653177424184,0.6217149577234278,31.220084,121.460105,NULL,2),(9,1,501,1006,'2026-09-08 08:00:08.000',0.6197168792360261,0.5643549950200855,0.6301537651723192,31.220095999999998,121.46011999999999,NULL,2),(10,1,501,1006,'2026-09-08 08:00:09.000',0.6336930656868215,0.5574878309897032,0.6383380473222315,31.220108,121.460135,NULL,1),(11,1,501,1006,'2026-09-08 08:00:10.000',0.6465791283205838,0.5498044626402123,0.6462400048138016,31.220119999999998,121.46015,NULL,2),(12,1,501,1006,'2026-09-08 08:00:11.000',0.6582825990284092,0.5413497116572807,0.6538327557243622,31.220132,121.46016499999999,NULL,2),(13,1,501,1006,'2026-09-08 08:00:12.000',0.6687195487849611,0.5321723473554477,0.6610904260842725,31.220143999999998,121.46018,NULL,2),(14,1,501,1006,'2026-09-08 08:00:13.000',0.6778151936706703,0.5223248292021548,0.6679882370149719,31.220156,121.460195,NULL,2),(15,1,501,1006,'2026-09-08 08:00:14.000',0.6855044348603183,0.5118630302724243,0.6745025881956602,31.220167999999997,121.46020999999999,NULL,2),(16,1,501,1006,'2026-09-08 08:00:15.000',0.6917323286789349,0.5008459430717047,0.680611137377854,31.22018,121.460225,NULL,2),(17,1,501,1006,'2026-09-08 08:00:16.000',0.6964544833308989,0.48933536925571164,0.6862928756803522,31.220191999999997,121.46024,NULL,2),(18,1,501,1006,'2026-09-08 08:00:17.000',0.6996373794376017,0.47739559485948013,0.6915281984113381,31.220204,121.46025499999999,NULL,2),(19,1,501,1006,'2026-09-08 08:00:18.000',0.7012586120691817,0.4650930527228639,0.6962989711793719,31.220216,121.46027,NULL,1),(20,1,501,1006,'2026-09-08 08:00:19.000',0.7013070525227036,0.4524959738659983,0.7005885910708793,31.220228,121.460285,NULL,2),(21,1,501,1006,'2026-09-08 08:00:20.000',0.6997829286786381,0.43967402962543056,0.7043820426883216,31.22024,121.46029999999999,NULL,2),(22,1,501,1006,'2026-09-08 08:00:21.000',0.6966978233554166,0.4266979664094193,0.7076659488605149,31.220252,121.460315,NULL,2),(23,1,501,1006,'2026-09-08 08:00:22.000',0.6920745906739417,0.4136392349690751,0.7104286158544812,31.220264,121.46033,NULL,2),(24,1,501,1006,'2026-09-08 08:00:23.000',0.6859471910359568,0.4005696161103468,0.7126600729366985,31.220276,121.46034499999999,NULL,2),(25,1,501,1006,'2026-09-08 08:00:24.000',0.6783604459078367,0.3875608447902113,0.7143521061506212,31.220288,121.46036,NULL,2),(26,1,501,1006,'2026-09-08 08:00:25.000',0.6693697141804225,0.37468423454871225,0.7154982861967845,31.220299999999998,121.460375,NULL,2),(27,1,501,1006,'2026-09-08 08:00:26.000',0.6590404924417909,0.3620103042266518,0.7160939903216379,31.220312,121.46038999999999,NULL,2),(28,1,501,1006,'2026-09-08 08:00:27.000',0.6474479420492504,0.3496084089068038,0.7161364181414005,31.220323999999998,121.460405,NULL,1),(29,1,501,1006,'2026-09-08 08:00:28.000',0.634676346415412,0.3375463769945246,0.7156246013476173,31.220336,121.46042,NULL,2),(30,1,501,1006,'2026-09-08 08:00:29.000',0.6208185024270821,0.32589015532172544,0.7145594072616775,31.220347999999998,121.46043499999999,NULL,2),(31,1,501,1006,'2026-09-08 08:00:30.000',0.6059750503913288,0.3147034641164817,0.7129435362262277,31.22036,121.46045,NULL,2),(32,1,501,1006,'2026-09-08 08:00:31.000',0.5902537473469494,0.3040474636293267,0.7107815128421466,31.220371999999998,121.460465,NULL,2),(33,1,501,1006,'2026-09-08 08:00:32.000',0.5737686889884998,0.2939804341467573,0.7080796710804329,31.220384,121.46047999999999,NULL,2),(34,1,501,1006,'2026-09-08 08:00:33.000',0.5566394858211055,0.28455747105299406,0.70484613331896,31.220395999999997,121.460495,NULL,2),(35,1,501,1006,'2026-09-08 08:00:34.000',0.5389903994947471,0.27583019652294216,0.7010907833744737,31.220408,121.46051,NULL,2),(36,1,501,1006,'2026-09-08 08:00:35.000',0.5209494455542556,0.26784648934299626,0.6968252336204056,31.220419999999997,121.46052499999999,NULL,2),(37,1,501,1006,'2026-09-08 08:00:36.000',0.5026474690837387,0.26065023426227474,0.6920627863009535,31.220432,121.46054,NULL,1),(38,1,501,1006,'2026-09-08 08:00:37.000',0.4842171999198962,0.25428109217553724,0.6868183891714026,31.220444,121.460555,NULL,0),(39,1,501,1006,'2026-09-08 08:00:38.000',0.4657922942561914,0.24877429233096493,0.6811085856137342,31.220456,121.46056999999999,NULL,2),(40,1,501,1006,'2026-09-08 08:00:39.000',0.44750636955812534,0.2441604476417238,0.6749514593951469,31.220468,121.460585,NULL,2),(41,1,501,1006,'2026-09-08 08:00:40.000',0.42949203975815065,0.2404653940603765,0.6683665742551278,31.22048,121.4606,NULL,2),(42,1,501,1006,'2026-09-08 08:00:41.000',0.4118799576967491,0.23771005485038607,0.6613749085241016,31.220492,121.46061499999999,NULL,2),(43,1,501,1006,'2026-09-08 08:00:42.000',0.39479787172386827,0.23591033045980353,0.6539987849933865,31.220504,121.46063,NULL,2),(44,1,501,1006,'2026-09-08 08:00:43.000',0.37836970327267183,0.23507701456942826,0.6462617962721598,31.220516,121.460645,NULL,2),(45,1,501,1006,'2026-09-08 08:00:44.000',0.36271465206611936,0.23521573675195825,0.6381887258823062,31.220527999999998,121.46065999999999,NULL,2),(46,1,501,1006,'2026-09-08 08:00:45.000',0.34794633541736836,0.2363269320406121,0.6298054653563486,31.22054,121.460675,NULL,1),(47,1,501,1006,'2026-09-08 08:00:46.000',0.3341719678388091,0.23840583756612144,0.621138927617113,31.220551999999998,121.46069,NULL,2),(48,1,501,1006,'2026-09-08 08:00:47.000',0.3214915868834885,0.24144251628058663,0.6122169569302641,31.220564,121.46070499999999,NULL,2),(49,1,501,1006,'2026-09-08 08:00:48.000',0.30999733080885356,0.2454219076461821,0.603068235732386,31.220575999999998,121.46072,NULL,2),(50,1,501,1006,'2026-09-08 08:00:49.000',0.29977277327855073,0.25032390502682655,0.5937221886477764,31.220588,121.460735,NULL,2),(51,1,501,1006,'2026-09-08 08:00:50.000',0.2908923199061688,0.2561234593824156,0.5842088840165817,31.220599999999997,121.46074999999999,NULL,2),(52,1,501,1006,'2026-09-08 08:00:51.000',0.2834206709982702,0.26279070872877297,0.5745589332652632,31.220612,121.460765,NULL,2),(53,1,501,1006,'2026-09-08 08:00:52.000',0.2774123543760589,0.27029113269281413,0.5648033884576402,31.220623999999997,121.46078,NULL,2),(54,1,501,1006,'2026-09-08 08:00:53.000',0.2729113316490135,0.27858573136222986,0.5549736383708705,31.220636,121.46079499999999,NULL,2),(55,1,501,1006,'2026-09-08 08:00:54.000',0.26995068078344797,0.28763122750295955,0.5451013034456906,31.220648,121.46081,NULL,1),(56,1,501,1006,'2026-09-08 08:00:55.000',0.26855235725806176,0.29738029109648706,0.5352181299640147,31.22066,121.460825,NULL,2),(57,1,501,1006,'2026-09-08 08:00:56.000',0.2687270355310897,0.30778178503318654,0.5253558838095972,31.220672,121.46083999999999,NULL,2),(58,1,501,1006,'2026-09-08 08:00:57.000',0.27047403196376557,0.31878103068817093,0.5155462441688535,31.220684,121.460855,NULL,2),(59,1,501,1006,'2026-09-08 08:00:58.000',0.27378130975663834,0.3303200920029204,0.5058206975291402,31.220696,121.46087,NULL,2),(60,1,501,1006,'2026-09-08 08:00:59.000',0.2786255658631005,0.34233807659992743,0.49621043233078904,31.220708,121.46088499999999,NULL,2),(61,1,501,1006,'2026-09-08 08:01:00.000',0.2849723992525544,0.3547714523691838,0.4867462346269918,31.22072,121.4609,NULL,2),(62,1,501,1006,'2026-09-08 08:01:01.000',0.2927765593082483,0.3675543778850211,0.4774583851022373,31.220731999999998,121.460915,NULL,2),(63,1,501,1006,'2026-09-08 08:01:02.000',0.30198227256618754,0.38061904494000165,0.4683765577954358,31.220744,121.46092999999999,NULL,2),(64,1,501,1006,'2026-09-08 08:01:03.000',0.3125236454358519,0.3938960314196228,0.45952972086812777,31.220755999999998,121.460945,NULL,1),(65,1,501,1006,'2026-09-08 08:01:04.000',0.32432513999481694,0.4073146626878761,0.45094603975129605,31.220768,121.46096,NULL,2),(66,1,501,1006,'2026-09-08 08:01:05.000',0.3373021194217274,0.42080337960945186,0.4426527829962994,31.220779999999998,121.46097499999999,NULL,2),(67,1,501,1006,'2026-09-08 08:01:06.000',0.3513614591292466,0.43429011129985673,0.43467623114634796,31.220792,121.46099,NULL,2),(68,1,501,1006,'2026-09-08 08:01:07.000',0.3664022191842001,0.44770265067006815,0.42704158893478544,31.220803999999998,121.461005,NULL,2),(69,1,501,1006,'2026-09-08 08:01:08.000',0.3823163731596049,0.46096903081773566,0.4197729011052461,31.220816,121.46101999999999,NULL,2),(70,1,501,1006,'2026-09-08 08:01:09.000',0.3989895881557969,0.4740179003124151,0.41289297213658205,31.220827999999997,121.461035,NULL,2),(71,1,501,1006,'2026-09-08 08:01:10.000',0.4163020503583965,0.4867788954279201,0.4064232901423133,31.22084,121.46105,NULL,2),(72,1,501,1006,'2026-09-08 08:01:11.000',0.4341293301720472,0.4991830073905635,0.40038395520032116,31.220851999999997,121.46106499999999,NULL,2),(73,1,501,1006,'2026-09-08 08:01:12.000',0.45234328068309637,0.5111629427377596,0.39479361235359756,31.220864,121.46108,NULL,1),(74,1,501,1006,'2026-09-08 08:01:13.000',0.47081296296373565,0.5226534749170306,0.38966938950716046,31.220876,121.461095,NULL,2),(75,1,501,1006,'2026-09-08 08:01:14.000',0.48940559153629987,0.5335917853007284,0.38502684042977126,31.220888,121.46110999999999,NULL,0),(76,1,501,1006,'2026-09-08 08:01:15.000',0.5079874931708589,0.5439177918465088,0.3808798930519267,31.2209,121.461125,NULL,2),(77,1,501,1006,'2026-09-08 08:01:16.000',0.5264250720929576,0.55357446369749,0.37724080323378306,31.220912,121.46114,NULL,2),(78,1,501,1006,'2026-09-08 08:01:17.000',0.5445857746320791,0.56250812008877,0.3741201141582717,31.220924,121.46115499999999,NULL,2),(79,1,501,1006,'2026-09-08 08:01:18.000',0.562339046345436,0.5706687120081907,0.3715266214857535,31.220936,121.46117,NULL,2),(80,1,501,1006,'2026-09-08 08:01:19.000',0.579557274706039,0.578010085148482,0.36946734438717393,31.220948,121.461185,NULL,2),(81,1,501,1006,'2026-09-08 08:01:20.000',0.5961167105482167,0.5844902227847655,0.3679475025529163,31.220959999999998,121.46119999999999,NULL,2),(82,1,501,1006,'2026-09-08 08:01:21.000',0.6118983616171512,0.5900714673153121,0.36697049925445185,31.220972,121.461215,NULL,1),(83,1,501,1006,'2026-09-08 08:01:22.000',0.6267888517704217,0.5947207193139094,0.36653791051552875,31.220983999999998,121.46123,NULL,2),(84,1,501,1006,'2026-09-08 08:01:23.000',0.6406812396275605,0.5984096130586325,0.36664948042909523,31.220996,121.46124499999999,NULL,2),(85,1,501,1006,'2026-09-08 08:01:24.000',0.6534757907564378,0.6011146676236125,0.36730312263548387,31.221007999999998,121.46126,NULL,2),(86,1,501,1006,'2026-09-08 08:01:25.000',0.6650806978207887,0.6028174127469315,0.3684949279566623,31.22102,121.461275,NULL,2),(87,1,501,1006,'2026-09-08 08:01:26.000',0.6754127434889465,0.6035044888183976,0.37021917816065325,31.221031999999997,121.46128999999999,NULL,2),(88,1,501,1006,'2026-09-08 08:01:27.000',0.6843979013171527,0.6031677204649741,0.37246836580961146,31.221044,121.461305,NULL,2),(89,1,501,1006,'2026-09-08 08:01:28.000',0.6919718702686708,0.6018041633483733,0.375233220124582,31.221055999999997,121.46132,NULL,2),(90,1,501,1006,'2026-09-08 08:01:29.000',0.6980805390091309,0.5994161239280567,0.37850273877973495,31.221068,121.46133499999999,NULL,2),(91,1,501,1006,'2026-09-08 08:01:30.000',0.7026803766255916,0.596011152082908,0.3822642255189272,31.22108,121.46135,NULL,1),(92,1,501,1006,'2026-09-08 08:01:31.000',0.7057387469480682,0.5916020066254142,0.3865033334678624,31.221092,121.461365,NULL,2),(93,1,501,1006,'2026-09-08 08:01:32.000',0.7072341442039272,0.586206593882599,0.391204113995968,31.221104,121.46137999999999,NULL,2),(94,1,501,1006,'2026-09-08 08:01:33.000',0.7071563483035638,0.5798478796574567,0.39634907096343897,31.221116,121.461395,NULL,2),(95,1,501,1006,'2026-09-08 08:01:34.000',0.7055064986361034,0.5725537750225174,0.4019192201707975,31.221128,121.46141,NULL,2),(96,1,501,1006,'2026-09-08 08:01:35.000',0.7022970858422691,0.564356996532728,0.40789415381081123,31.22114,121.46142499999999,NULL,2),(97,1,501,1006,'2026-09-08 08:01:36.000',0.6975518616238252,0.5552949015773362,0.41425210970579796,31.221152,121.46144,NULL,2),(98,1,501,1006,'2026-09-08 08:01:37.000',0.6913056672408274,0.5454092997192573,0.42097004509725067,31.221163999999998,121.461455,NULL,2),(99,1,501,1006,'2026-09-08 08:01:38.000',0.6836041819350449,0.5347462409947924,0.4280237147394034,31.221176,121.46146999999999,NULL,2),(100,1,501,1006,'2026-09-08 08:01:39.000',0.6745035930960965,0.5233557822659244,0.43538775303389154,31.221187999999998,121.461485,NULL,1),(101,1,501,1006,'2026-09-08 08:01:40.000',0.6640701905519208,0.5112917328311214,0.44303575992906635,31.2212,121.46149999999999,NULL,2),(102,1,501,1006,'2026-09-08 08:01:41.000',0.6523798879130634,0.4986113806080314,0.4509403902948647,31.221211999999998,121.46151499999999,NULL,2),(103,1,501,1006,'2026-09-08 08:01:42.000',0.6395176744269906,0.4853752003021118,0.4590734464724502,31.221224,121.46153,NULL,2),(104,1,501,1006,'2026-09-08 08:01:43.000',0.6255770013003925,0.47164654506856835,0.4674059736871616,31.221235999999998,121.46154499999999,NULL,2),(105,1,501,1006,'2026-09-08 08:01:44.000',0.6106591069206382,0.4574913232605071,0.4759083580036813,31.221248,121.46155999999999,NULL,2),(106,1,501,1006,'2026-09-08 08:01:45.000',0.594872285848709,0.44297766193348104,0.48455042649378544,31.221259999999997,121.461575,NULL,2),(107,1,501,1006,'2026-09-08 08:01:46.000',0.5783311068619732,0.42817555884523945,0.49330154927959696,31.221272,121.46158999999999,NULL,2),(108,1,501,1006,'2026-09-08 08:01:47.000',0.5611555856930254,0.41315652474911474,0.502130743108962,31.221283999999997,121.46160499999999,NULL,2),(109,1,501,1006,'2026-09-08 08:01:48.000',0.543470318437971,0.39799321782978436,0.5110067761144119,31.221296,121.46162,NULL,1),(110,1,501,1006,'2026-09-08 08:01:49.000',0.5254035818914995,0.382759072170885,0.5198982734032005,31.221308,121.46163499999999,NULL,2),(111,1,501,1006,'2026-09-08 08:01:50.000',0.5070864073049182,0.3675279221748969,0.5287738231231097,31.22132,121.46164999999999,NULL,2),(112,1,501,1006,'2026-09-08 08:01:51.000',0.4886516342552191,0.35237362487672363,0.5376020826471205,31.221332,121.461665,NULL,0),(113,1,501,1006,'2026-09-08 08:01:52.000',0.47023295145685295,0.3373696821033293,0.5463518845196459,31.221344,121.46167999999999,NULL,2),(114,1,501,1006,'2026-09-08 08:01:53.000',0.4519639314421822,0.3225888644326381,0.55499234180783,31.221356,121.46169499999999,NULL,2),(115,1,501,1006,'2026-09-08 08:01:54.000',0.4339770660808403,0.30810283889560564,0.5634929525034165,31.221368,121.46171,NULL,2),(116,1,501,1006,'2026-09-08 08:01:55.000',0.4164028099021832,0.2939818023460342,0.5718237026238874,31.22138,121.46172499999999,NULL,2),(117,1,501,1006,'2026-09-08 08:01:56.000',0.39936863812866014,0.28029412239336626,0.5799551676659495,31.221391999999998,121.46173999999999,NULL,2),(118,1,501,1006,'2026-09-08 08:01:57.000',0.382998126221724,0.2671059877545713,0.5878586120699878,31.221404,121.461755,NULL,1),(119,1,501,1006,'2026-09-08 08:01:58.000',0.36741005758655015,0.25448106983247887,0.5955060863607987,31.221415999999998,121.46176999999999,NULL,2),(120,1,501,1006,'2026-09-08 08:01:59.000',0.3527175658785261,0.2424801972698019,0.6028705216377308,31.221428,121.46178499999999,NULL,2),(121,1,501,1006,'2026-09-08 08:02:00.000',0.33902731810460746,0.23116104516093056,0.6099258210962819,31.221439999999998,121.4618,NULL,2),(122,1,501,1006,'2026-09-08 08:02:01.000',0.3264387444180909,0.2205778405276801,0.6166469482731801,31.221452,121.46181499999999,NULL,2),(123,1,501,1006,'2026-09-08 08:02:02.000',0.3150433201681758,0.21078108558099035,0.6230100117180053,31.221463999999997,121.46182999999999,NULL,2),(124,1,501,1006,'2026-09-08 08:02:03.000',0.3049239053883958,0.20181730019847366,0.6289923458064243,31.221476,121.461845,NULL,2),(125,1,501,1006,'2026-09-08 08:02:04.000',0.29615414649323274,0.19372878494823295,0.6345725874230917,31.221487999999997,121.46185999999999,NULL,2),(126,1,501,1006,'2026-09-08 08:02:05.000',0.28879794450306256,0.18655340588297858,0.6397307482561632,31.2215,121.46187499999999,NULL,2),(127,1,501,1006,'2026-09-08 08:02:06.000',0.2829089936371873,0.18032440221576482,0.6444482824601273,31.221512,121.46189,NULL,1),(128,1,501,1006,'2026-09-08 08:02:07.000',0.2785303936066187,0.17507021787018318,0.6487081494592447,31.221524,121.46190499999999,NULL,2),(129,1,501,1006,'2026-09-08 08:02:08.000',0.27569433840610535,0.17081435777424286,0.6524948716802252,31.221536,121.46191999999999,NULL,2),(130,1,501,1006,'2026-09-08 08:02:09.000',0.27442188385253363,0.1675752696390473,0.6557945870198316,31.221548,121.461935,NULL,2),(131,1,501,1006,'2026-09-08 08:02:10.000',0.27472279554822215,0.1653662518314264,0.6585950958708098,31.22156,121.46194999999999,NULL,2),(132,1,501,1006,'2026-09-08 08:02:11.000',0.2765954783669153,0.16419538781457815,0.6608859025478457,31.221572,121.46196499999999,NULL,2),(133,1,501,1006,'2026-09-08 08:02:12.000',0.28002698797163406,0.16406550749321258,0.6626582509740893,31.221584,121.46198,NULL,2),(134,1,501,1006,'2026-09-08 08:02:13.000',0.2849931242812148,0.1649741756603934,0.6639051545080871,31.221595999999998,121.46199499999999,NULL,2),(135,1,501,1006,'2026-09-08 08:02:14.000',0.29145860621064995,0.1669137076029546,0.6646214198106799,31.221608,121.46200999999999,NULL,2),(136,1,501,1006,'2026-09-08 08:02:15.000',0.29937732642348974,0.1698712117817569,0.6648036646714621,31.221619999999998,121.462025,NULL,1),(137,1,501,1006,'2026-09-08 08:02:16.000',0.3086926842568263,0.17382865936287883,0.6644503297347247,31.221632,121.46203999999999,NULL,2),(138,1,501,1006,'2026-09-08 08:02:17.000',0.31933799441492755,0.17876298023682252,0.6635616840853177,31.221643999999998,121.46205499999999,NULL,2),(139,1,501,1006,'2026-09-08 08:02:18.000',0.33123696848048295,0.18464618502569224,0.6621398246755233,31.221656,121.46207,NULL,2),(140,1,501,1006,'2026-09-08 08:02:19.000',0.34430426576664197,0.19144551244376237,0.6601886695947498,31.221667999999998,121.46208499999999,NULL,2),(141,1,501,1006,'2026-09-08 08:02:20.000',0.3584461095323267,0.19912360124561712,0.6577139452045602,31.22168,121.46209999999999,NULL,2),(142,1,501,1006,'2026-09-08 08:02:21.000',0.3735609641113538,0.20763868586876089,0.6547231671821928,31.221691999999997,121.462115,NULL,2),(143,1,501,1006,'2026-09-08 08:02:22.000',0.38954026806604053,0.21694481475496563,0.6512256155362144,31.221704,121.46212999999999,NULL,2),(144,1,501,1006,'2026-09-08 08:02:23.000',0.40626921807146066,0.22699209021723482,0.6472323036782249,31.221715999999997,121.46214499999999,NULL,2),(145,1,501,1006,'2026-09-08 08:02:24.000',0.4236275978701842,0.2377269286077624,0.6427559416545264,31.221728,121.46216,NULL,1),(146,1,501,1006,'2026-09-08 08:02:25.000',0.4414906463119191,0.24909233943721604,0.6378108936613116,31.22174,121.46217499999999,NULL,2),(147,1,501,1006,'2026-09-08 08:02:26.000',0.459729958210232,0.2610282219976021,0.6324131299861588,31.221752,121.46218999999999,NULL,2),(148,1,501,1006,'2026-09-08 08:02:27.000',0.47821441151158905,0.2734716779504341,0.6265801735373652,31.221764,121.462205,NULL,2),(149,1,501,1006,'2026-09-08 08:02:28.000',0.49681111408193906,0.28635733825932064,0.6203310411408571,31.221776,121.46221999999999,NULL,0),(150,1,501,1006,'2026-09-08 08:02:29.000',0.5153863632744361,0.2996177027719283,0.6136861798020199,31.221788,121.46223499999999,NULL,2),(151,1,501,1006,'2026-09-08 08:02:30.000',0.5338066113495876,0.31318349069085416,0.6066673981467208,31.221799999999998,121.46225,NULL,2),(152,1,501,1006,'2026-09-08 08:02:31.000',0.551939429776873,0.32698400011669015,0.5992977932720193,31.221812,121.46226499999999,NULL,2),(153,1,501,1006,'2026-09-08 08:02:32.000',0.569654465454946,0.3409474747996738,0.5916016732525023,31.221823999999998,121.46227999999999,NULL,2),(154,1,501,1006,'2026-09-08 08:02:33.000',0.5868243819458829,0.35500147619914446,0.5836044755627908,31.221836,121.462295,NULL,1),(155,1,501,1006,'2026-09-08 08:02:34.000',0.6033257789271622,0.3690732589226425,0.5753326816905073,31.221847999999998,121.46230999999999,NULL,2),(156,1,501,1006,'2026-09-08 08:02:35.000',0.6190400832223244,0.3830901475991491,0.5668137282268068,31.22186,121.46232499999999,NULL,2),(157,1,501,1006,'2026-09-08 08:02:36.000',0.6338544049764986,0.3969799132336662,0.5580759147334252,31.221871999999998,121.46234,NULL,2),(158,1,501,1006,'2026-09-08 08:02:37.000',0.6476623527946429,0.4106711470931815,0.5491483086960445,31.221884,121.46235499999999,NULL,2),(159,1,501,1006,'2026-09-08 08:02:38.000',0.6603648019566799,0.42409363018700663,0.5400606478835744,31.221895999999997,121.46236999999999,NULL,2),(160,1,501,1006,'2026-09-08 08:02:39.000',0.6718706101625024,0.43717869642744456,0.5308432404416835,31.221908,121.462385,NULL,2),(161,1,501,1006,'2026-09-08 08:02:40.000',0.6820972756387164,0.449859587589652,0.5215268630565301,31.221919999999997,121.46239999999999,NULL,2),(162,1,501,1006,'2026-09-08 08:02:41.000',0.69097153285515,0.4620717982321899,0.5121426575311425,31.221932,121.462415,NULL,2),(163,1,501,1006,'2026-09-08 08:02:42.000',0.69842988154968,0.4737534087919409,0.5027220261222416,31.221944,121.46243,NULL,1),(164,1,501,1006,'2026-09-08 08:02:43.000',0.7044190452414605,0.4848454051284762,0.493296525989464,31.221956,121.46244499999999,NULL,2),(165,1,501,1006,'2026-09-08 08:02:44.000',0.7088963559217983,0.4952919828633376,0.48389776311194393,31.221968,121.46246,NULL,2),(166,1,501,1006,'2026-09-08 08:02:45.000',0.7118300621449524,0.5050408349386116,0.4745572860289989,31.22198,121.462475,NULL,2),(167,1,501,1006,'2026-09-08 08:02:46.000',0.7131995582942418,0.5140434209062897,0.46530647976226414,31.221992,121.46248999999999,NULL,2),(168,1,501,1006,'2026-09-08 08:02:47.000',0.7129955333680127,0.5222552165546956,0.45617646027601383,31.222004,121.462505,NULL,2),(169,1,501,1006,'2026-09-08 08:02:48.000',0.7112200382111311,0.5296359425803105,0.44719796983060195,31.222016,121.46252,NULL,2),(170,1,501,1006,'2026-09-08 08:02:49.000',0.7078864707065489,0.5361497711220269,0.43840127358095493,31.222027999999998,121.46253499999999,NULL,2),(171,1,501,1006,'2026-09-08 08:02:50.000',0.7030194790338657,0.5417655090897218,0.4298160577678678,31.22204,121.46255,NULL,2),(172,1,501,1006,'2026-09-08 08:02:51.000',0.6966547836934274,0.5464567573394189,0.4214713298444976,31.222051999999998,121.462565,NULL,1),(173,1,501,1006,'2026-09-08 08:02:52.000',0.688838919581059,0.5502020448725893,0.41339532087395325,31.222064,121.46257999999999,NULL,2),(174,1,501,1006,'2026-09-08 08:02:53.000',0.6796288999758231,0.5529849373667032,0.40561539052623746,31.222075999999998,121.462595,NULL,2),(175,1,501,1006,'2026-09-08 08:02:54.000',0.6690918048670301,0.5547941194772672,0.3981579349940651,31.222088,121.46261,NULL,2),(176,1,501,1006,'2026-09-08 08:02:55.000',0.6573042965930451,0.5556234504876268,0.3910482981372677,31.222099999999998,121.46262499999999,NULL,2),(177,1,501,1006,'2026-09-08 08:02:56.000',0.6443520662893004,0.5554719930210362,0.384310686154642,31.222112,121.46264,NULL,2),(178,1,501,1006,'2026-09-08 08:02:57.000',0.6303292151425108,0.5543440146691999,0.37796808607023824,31.222123999999997,121.462655,NULL,2),(179,1,501,1006,'2026-09-08 08:02:58.000',0.6153375749188482,0.5522489625319555,0.37204218830826435,31.222136,121.46266999999999,NULL,2),(180,1,501,1006,'2026-09-08 08:02:59.000',0.5994859726722954,0.549201410803237,0.3665533136170319,31.222147999999997,121.462685,NULL,2),(181,1,501,1006,'2026-09-08 08:03:00.000',0.5828894449424734,0.5452209816782456,0.36152034458775095,31.22216,121.4627,NULL,1),(182,1,501,1006,'2026-09-08 08:03:01.000',0.565668407115934,0.5403322399950992,0.35696066199853077,31.222172,121.46271499999999,NULL,2),(183,1,501,1006,'2026-09-08 08:03:02.000',0.5479477839486817,0.5345645621604412,0.352890086197719,31.222184,121.46273,NULL,2),(184,1,501,1006,'2026-09-08 08:03:03.000',0.5298561075281076,0.5279519800418415,0.3493228237237721,31.222196,121.462745,NULL,2),(185,1,501,1006,'2026-09-08 08:03:04.000',0.5115245891876472,0.5205330006396336,0.34627141934123906,31.222208,121.46275999999999,NULL,2),(186,1,501,1006,'2026-09-08 08:03:05.000',0.49308617207553185,0.5123504024764384,0.34374671365423165,31.22222,121.462775,NULL,0),(187,1,501,1006,'2026-09-08 08:03:06.000',0.47467457121871653,0.5034510097633456,0.34175780644000114,31.222231999999998,121.46279,NULL,2),(188,1,501,1006,'2026-09-08 08:03:07.000',0.4564233080133341,0.4938854455169794,0.34031202582600883,31.222244,121.46280499999999,NULL,2),(189,1,501,1006,'2026-09-08 08:03:08.000',0.4384647461132965,0.48370786491081635,0.33941490341422786,31.222255999999998,121.46282,NULL,2),(190,1,501,1006,'2026-09-08 08:03:09.000',0.4209291356785425,0.47297567024663145,0.33907015543641855,31.222268,121.462835,NULL,1),(191,1,501,1006,'2026-09-08 08:03:10.000',0.4039436728840931,0.4617492090272565,0.3392796700038409,31.222279999999998,121.46284999999999,NULL,2),(192,1,501,1006,'2026-09-08 08:03:11.000',0.387631581480863,0.4500914566994777,0.3400435004943737,31.222292,121.462865,NULL,2),(193,1,501,1006,'2026-09-08 08:03:12.000',0.37211122303995847,0.4380676857153877,0.34135986509937744,31.222303999999998,121.46288,NULL,2),(194,1,501,1006,'2026-09-08 08:03:13.000',0.35749524230508556,0.42574512263148023,0.34322515253192015,31.222316,121.46289499999999,NULL,2),(195,1,501,1006,'2026-09-08 08:03:14.000',0.3438897538241661,0.4131925950268058,0.3456339338772752,31.222327999999997,121.46291,NULL,2),(196,1,501,1006,'2026-09-08 08:03:15.000',0.33139357573322276,0.4004801700743156,0.3485789805459409,31.22234,121.462925,NULL,2),(197,1,501,1006,'2026-09-08 08:03:16.000',0.32009751622510674,0.38767878664283384,0.35205128826891585,31.222351999999997,121.46293999999999,NULL,2),(198,1,501,1006,'2026-09-08 08:03:17.000',0.3100837178552285,0.3748598828406445,0.35604010705464667,31.222364,121.462955,NULL,2),(199,1,501,1006,'2026-09-08 08:03:18.000',0.30142506441883543,0.3620950209353622,0.3605329770070174,31.222376,121.46297,NULL,1),(200,1,501,1006,'2026-09-08 08:03:19.000',0.29418465468256166,0.34945551159836485,0.36551576988404444,31.222388,121.46298499999999,NULL,2),(201,1,501,1006,'2026-09-08 08:03:20.000',0.2884153467702566,0.33701203942561814,0.3709727362576369,31.2224,121.463,NULL,2),(202,1,501,1006,'2026-09-08 08:03:21.000',0.2841593764929191,0.3248342916801136,0.376886558115948,31.222412,121.463015,NULL,2),(203,1,501,1006,'2026-09-08 08:03:22.000',0.28144805237864884,0.31299059218449093,0.3832384067315482,31.222424,121.46302999999999,NULL,2),(204,1,501,1006,'2026-09-08 08:03:23.000',0.28030152960468985,0.3015475422657227,0.3900080056009346,31.222436,121.463045,NULL,2),(205,1,501,1006,'2026-09-08 08:03:24.000',0.28072866446393085,0.290569670617234,0.39717369824385174,31.222448,121.46306,NULL,2),(206,1,501,1006,'2026-09-08 08:03:25.000',0.282726950416705,0.2801190938976059,0.4047125206345475,31.222459999999998,121.46307499999999,NULL,2),(207,1,501,1006,'2026-09-08 08:03:26.000',0.2862825361896378,0.2702551898294002,0.41260027802152194,31.222472,121.46309,NULL,2),(208,1,501,1006,'2026-09-08 08:03:27.000',0.2913703257908583,0.26103428449685645,0.42081162587756477,31.222483999999998,121.463105,NULL,1),(209,1,501,1006,'2026-09-08 08:03:28.000',0.2979541597193973,0.25250935546763237,0.4293201547079947,31.222496,121.46311999999999,NULL,2),(210,1,501,1006,'2026-09-08 08:03:29.000',0.3059870760603253,0.24472975228176125,0.43809847843203953,31.222507999999998,121.463135,NULL,2),(211,1,501,1006,'2026-09-08 08:03:30.000',0.31541164958034834,0.2377409357609755,0.44711832604028173,31.22252,121.46315,NULL,2),(212,1,501,1006,'2026-09-08 08:03:31.000',0.32616040637537735,0.23158423749402035,0.45635063622008054,31.222531999999998,121.46316499999999,NULL,2),(213,1,501,1006,'2026-09-08 08:03:32.000',0.33815631107603983,0.22629664074899444,0.46576565463090475,31.222544,121.46318,NULL,2),(214,1,501,1006,'2026-09-08 08:03:33.000',0.35131332309319857,0.22191058395270843,0.47533303350259665,31.222555999999997,121.463195,NULL,2),(215,1,501,1006,'2026-09-08 08:03:34.000',0.36553701788701454,0.2184537877600703,0.48502193322178266,31.222568,121.46320999999999,NULL,2),(216,1,501,1006,'2026-09-08 08:03:35.000',0.3807252687735956,0.2159491066142406,0.49480112556496214,31.222579999999997,121.463225,NULL,2),(217,1,501,1006,'2026-09-08 08:03:36.000',0.39676898434613866,0.2144144055713446,0.504639098231267,31.222592,121.46324,NULL,1),(218,1,501,1006,'2026-09-08 08:03:37.000',0.41355289618590346,0.2138624630325716,0.514504160323523,31.222604,121.46325499999999,NULL,2),(219,1,501,1006,'2026-09-08 08:03:38.000',0.43095639117523826,0.21430089989219056,0.5243645484230491,31.222616,121.46327,NULL,2),(220,1,501,1006,'2026-09-08 08:03:39.000',0.44885438240280345,0.21573213547307896,0.5341885329016439,31.222628,121.463285,NULL,2),(221,1,501,1006,'2026-09-08 08:03:40.000',0.4671182123725054,0.2181533704824895,0.5439445241134091,31.22264,121.46329999999999,NULL,2),(222,1,501,1006,'2026-09-08 08:03:41.000',0.4856165819943721,0.2215565970807075,0.5536011781094672,31.222652,121.463315,NULL,2),(223,1,501,1006,'2026-09-08 08:03:42.000',0.5042164986494608,0.22592863601468788,0.5631275015202373,31.222663999999998,121.46333,NULL,0),(224,1,501,1006,'2026-09-08 08:03:43.000',0.5227842364831402,0.23125120062844595,0.5724929552527371,31.222676,121.46334499999999,NULL,2),(225,1,501,1006,'2026-09-08 08:03:44.000',0.5411863019928186,0.23750098742262776,0.5816675566543611,31.222687999999998,121.46336,NULL,2),(226,1,501,1006,'2026-09-08 08:03:45.000',0.5592903979379343,0.24464979269803602,0.5906219797997493,31.2227,121.463375,NULL,1),(227,1,501,1006,'2026-09-08 08:03:46.000',0.5769663786121616,0.2526646546826441,0.5993276535636745,31.222711999999998,121.46338999999999,NULL,2),(228,1,501,1006,'2026-09-08 08:03:47.000',0.5940871895801287,0.2615080204094866,0.6077568571503201,31.222724,121.463405,NULL,2),(229,1,501,1006,'2026-09-08 08:03:48.000',0.6105297850931573,0.2711379364844778,0.6158828127578815,31.222735999999998,121.46342,NULL,2),(230,1,501,1006,'2026-09-08 08:03:49.000',0.6261760165596676,0.2815082627593135,0.6236797750670546,31.222748,121.46343499999999,NULL,2),(231,1,501,1006,'2026-09-08 08:03:50.000',0.6409134856549276,0.29256890780583666,0.6311231172526658,31.222759999999997,121.46345,NULL,2),(232,1,501,1006,'2026-09-08 08:03:51.000',0.6546363559101236,0.30426608497515645,0.6381894132293826,31.222772,121.463465,NULL,2),(233,1,501,1006,'2026-09-08 08:03:52.000',0.6672461169205668,0.3165425877180572,0.6448565158551185,31.222783999999997,121.46347999999999,NULL,2),(234,1,501,1006,'2026-09-08 08:03:53.000',0.6786522956549446,0.329338082743306,0.6511036308293398,31.222796,121.463495,NULL,2),(235,1,501,1006,'2026-09-08 08:03:54.000',0.688773109729505,0.3425894194979261,0.6569113860379577,31.222808,121.46351,NULL,1),(236,1,501,1006,'2026-09-08 08:03:55.000',0.6975360579301056,0.3562309543688188,0.6622618961118096,31.22282,121.46352499999999,NULL,2),(237,1,501,1006,'2026-09-08 08:03:56.000',0.7048784437181783,0.37019488792870003,0.6671388219818287,31.222832,121.46354,NULL,2),(238,1,501,1006,'2026-09-08 08:03:57.000',0.7107478279405532,0.3844116134816228,0.6715274252308269,31.222844,121.463555,NULL,2),(239,1,501,1006,'2026-09-08 08:03:58.000',0.7151024074742824,0.39881007510466404,0.6754146170593227,31.222856,121.46356999999999,NULL,2),(240,1,501,1006,'2026-09-08 08:03:59.000',0.7179113170724007,0.41331813333304124,0.6787890017009508,31.222868,121.463585,NULL,2),(241,1,501,1006,'2026-09-08 08:04:00.000',0.7191548522311019,0.4278629365961638,0.6816409141416676,31.22288,121.4636,NULL,2),(242,1,501,1006,'2026-09-08 08:04:01.000',0.7188246114690842,0.4423712964822186,0.6839624520161147,31.222891999999998,121.46361499999999,NULL,2),(243,1,501,1006,'2026-09-08 08:04:02.000',0.7169235569917143,0.4567700648888959,0.6857475015740945,31.222904,121.46363,NULL,2),(244,1,501,1006,'2026-09-08 08:04:03.000',0.7134659933019759,0.47098651110797596,0.6869917576300479,31.222915999999998,121.463645,NULL,1),(245,1,501,1006,'2026-09-08 08:04:04.000',0.7084774639126469,0.4849486968916745,0.6876927374286662,31.222928,121.46365999999999,NULL,2),(246,1,501,1006,'2026-09-08 08:04:05.000',0.7019945669055075,0.4985858475589897,0.6878497883802264,31.222939999999998,121.463675,NULL,2),(247,1,501,1006,'2026-09-08 08:04:06.000',0.6940646906693659,0.5118287172206581,0.6874640896398555,31.222952,121.46369,NULL,2),(248,1,501,1006,'2026-09-08 08:04:07.000',0.6847456717250386,0.5246099462316623,0.6865386475256403,31.222963999999997,121.46370499999999,NULL,2),(249,1,501,1006,'2026-09-08 08:04:08.000',0.6741053771080225,0.5368644090203745,0.6850782847912072,31.222976,121.46372,NULL,2),(250,1,501,1006,'2026-09-08 08:04:09.000',0.6622212143243152,0.5485295504931231,0.683089623789077,31.222987999999997,121.463735,NULL,2),(251,1,501,1006,'2026-09-08 08:04:10.000',0.6491795724178306,0.5595457092720426,0.680581063581638,31.223,121.46374999999999,NULL,2),(252,1,501,1006,'2026-09-08 08:04:11.000',0.6350751981852613,0.569856426092129,0.6775627510769381,31.223011999999997,121.463765,NULL,2),(253,1,501,1006,'2026-09-08 08:04:12.000',0.6200105120425295,0.579408735760197,0.6740465462865907,31.223024,121.46378,NULL,1),(254,1,501,1006,'2026-09-08 08:04:13.000',0.6040948684827074,0.5881534411634414,0.6700459818228555,31.223036,121.46379499999999,NULL,2),(255,1,501,1006,'2026-09-08 08:04:14.000',0.5874437664653879,0.5960453679081901,0.6655762167713343,31.223048,121.46381,NULL,2),(256,1,501,1006,'2026-09-08 08:04:15.000',0.5701780154390056,0.6030435982696463,0.6606539850946281,31.22306,121.463825,NULL,2),(257,1,501,1006,'2026-09-08 08:04:16.000',0.5524228630179762,0.6091116832404805,0.6552975387407045,31.223072,121.46383999999999,NULL,2),(258,1,501,1006,'2026-09-08 08:04:17.000',0.5343070906133819,0.6142178315794582,0.6495265856475213,31.223084,121.463855,NULL,2),(259,1,501,1006,'2026-09-08 08:04:18.000',0.5159620835473483,0.618335074880333,0.6433622228526263,31.223095999999998,121.46387,NULL,2),(260,1,501,1006,'2026-09-08 08:04:19.000',0.4975208823654884,0.6214414078053335,0.6368268649329085,31.223108,121.46388499999999,NULL,0),(261,1,501,1006,'2026-09-08 08:04:20.000',0.4791172221975506,0.6235199027561181,0.6299441680153811,31.223119999999998,121.4639,NULL,2),(262,1,501,1006,'2026-09-08 08:04:21.000',0.4608845671027264,0.6245587983873808,0.6227389496147726,31.223132,121.463915,NULL,1),(263,1,501,1006,'2026-09-08 08:04:22.000',0.44295514637225486,0.624551561503683,0.6152371045677361,31.223143999999998,121.46392999999999,NULL,2),(264,1,501,1006,'2026-09-08 08:04:23.000',0.42545899974786133,0.6234969220178628,0.6074655173466119,31.223156,121.463945,NULL,2),(265,1,501,1006,'2026-09-08 08:04:24.000',0.40852303845016325,0.6213988807888139,0.5994519710478521,31.223167999999998,121.46396,NULL,2),(266,1,501,1006,'2026-09-08 08:04:25.000',0.39227012879704354,0.6182666902968115,0.5912250533614042,31.22318,121.46397499999999,NULL,2),(267,1,501,1006,'2026-09-08 08:04:26.000',0.3768182050288473,0.6141148082551722,0.5828140598374939,31.223191999999997,121.46399,NULL,2),(268,1,501,1006,'2026-09-08 08:04:27.000',0.36227941774639244,0.6089628243971223,0.5742488947763448,31.223204,121.464005,NULL,2),(269,1,501,1006,'2026-09-08 08:04:28.000',0.34875932411062094,0.6028353608156163,0.5655599700743552,31.223215999999997,121.46401999999999,NULL,2),(270,1,501,1006,'2026-09-08 08:04:29.000',0.3363561256511821,0.5957619463707355,0.5567781023671334,31.223228,121.464035,NULL,2),(271,1,501,1006,'2026-09-08 08:04:30.000',0.32515995918745827,0.5877768658135522,0.5479344088155136,31.22324,121.46405,NULL,1),(272,1,501,1006,'2026-09-08 08:04:31.000',0.3152522459820505,0.5789189844062037,0.5390602018852348,31.223252,121.46406499999999,NULL,2),(273,1,501,1006,'2026-09-08 08:04:32.000',0.3067051038262566,0.5692315489447699,0.5301868834743562,31.223264,121.46408,NULL,2),(274,1,501,1006,'2026-09-08 08:04:33.000',0.2995808263026719,0.5587619662136896,0.5213458387446657,31.223276,121.464095,NULL,2),(275,1,501,1006,'2026-09-08 08:04:34.000',0.29393143298496827,0.5475615600172535,0.5125683300143347,31.223288,121.46410999999999,NULL,2),(276,1,501,1006,'2026-09-08 08:04:35.000',0.28979829382270855,0.5356853080446136,0.5038853910688698,31.2233,121.464125,NULL,2),(277,1,501,1006,'2026-09-08 08:04:36.000',0.28721183042337817,0.523191559929099,0.4953277222459943,31.223312,121.46414,NULL,2),(278,1,501,1006,'2026-09-08 08:04:37.000',0.28619129638857593,0.5101417379599684,0.48692558664749414,31.223323999999998,121.46415499999999,NULL,2),(279,1,501,1006,'2026-09-08 08:04:38.000',0.2867446382904758,0.49660002199448516,0.47870870782727354,31.223336,121.46417,NULL,2),(280,1,501,1006,'2026-09-08 08:04:39.000',0.2888684382924026,0.4826330201999732,0.4707061692998828,31.223347999999998,121.464185,NULL,1),(281,1,501,1006,'2026-09-08 08:04:40.000',0.2925479388278378,0.46830942732880243,0.4629463162076822,31.22336,121.46419999999999,NULL,2),(282,1,501,1006,'2026-09-08 08:04:41.000',0.2977571491596575,0.45369967229376074,0.45545665947752006,31.223371999999998,121.464215,NULL,2),(283,1,501,1006,'2026-09-08 08:04:42.000',0.3044590330501734,0.43887555686658386,0.4482637827894419,31.223384,121.46423,NULL,2),(284,1,501,1006,'2026-09-08 08:04:43.000',0.3126057761868799,0.4239098873683329,0.4413932526704835,31.223395999999997,121.46424499999999,NULL,2),(285,1,501,1006,'2026-09-08 08:04:44.000',0.3221391314329168,0.4088761012564994,0.4348695320160903,31.223408,121.46426,NULL,2),(286,1,501,1006,'2026-09-08 08:04:45.000',0.33299083940931734,0.39384789054007424,0.4287158973301739,31.223419999999997,121.464275,NULL,2),(287,1,501,1006,'2026-09-08 08:04:46.000',0.34508312137215924,0.37889882397016184,0.42295435996230946,31.223432,121.46428999999999,NULL,2),(288,1,501,1006,'2026-09-08 08:04:47.000',0.35832924082573014,0.3641019699599613,0.4176055916071321,31.223443999999997,121.464305,NULL,2),(289,1,501,1006,'2026-09-08 08:04:48.000',0.3726341298164912,0.3495295221840906,0.4126888543166534,31.223456,121.46432,NULL,1),(290,1,501,1006,'2026-09-08 08:04:49.000',0.38789507538559265,0.33525242979324194,0.40822193526103934,31.223468,121.46433499999999,NULL,2),(291,1,501,1006,'2026-09-08 08:04:50.000',0.40400246122329914,0.32134003415617785,0.4042210864574185,31.22348,121.46435,NULL,2),(292,1,501,1006,'2026-09-08 08:04:51.000',0.4208405591701076,0.3078597140071622,0.40070096966958085,31.223492,121.464365,NULL,2),(293,1,501,1006,'2026-09-08 08:04:52.000',0.4382883648493962,0.29487654083331605,0.39767460666403,31.223504,121.46437999999999,NULL,2),(294,1,501,1006,'2026-09-08 08:04:53.000',0.45622047139780025,0.28245294628323714,0.3951533349898406,31.223516,121.464395,NULL,2),(295,1,501,1006,'2026-09-08 08:04:54.000',0.4745079749843998,0.27064840331588713,0.3931467694311882,31.223527999999998,121.46440999999999,NULL,2),(296,1,501,1006,'2026-09-08 08:04:55.000',0.49301940558029816,0.2595191227374722,0.39166276926234095,31.22354,121.46442499999999,NULL,2),(297,1,501,1006,'2026-09-08 08:04:56.000',0.5116216762578154,0.2491177666942761,0.39070741141538384,31.223551999999998,121.46444,NULL,0),(298,1,501,1006,'2026-09-08 08:04:57.000',0.5301810441647479,0.23949318060147073,0.39028496965105935,31.223564,121.46445499999999,NULL,1),(299,1,501,1006,'2026-09-08 08:04:58.000',0.5485640762348231,0.23069014489236442,0.3903978998029153,31.223575999999998,121.46446999999999,NULL,2),(300,1,501,1006,'2026-09-08 08:04:59.000',0.566638612661305,0.22274914786980027,0.3910468311445228,31.223588,121.464485,NULL,2),(301,1,501,1006,'2026-09-08 08:05:00.000',0.5842747211768334,0.21570618083202903,0.3922305639089323,31.223599999999998,121.46449999999999,NULL,2),(302,1,501,1006,'2026-09-08 08:05:01.000',0.6013456352489795,0.20959255652993583,0.39394607296884093,31.223612,121.46451499999999,NULL,2),(303,1,501,1006,'2026-09-08 08:05:02.000',0.6177286694171366,0.2044347518915665,0.3961885176652226,31.223623999999997,121.46453,NULL,2),(304,1,501,1006,'2026-09-08 08:05:03.000',0.6333061051614093,0.20025427582413488,0.3989512577514917,31.223636,121.46454499999999,NULL,2),(305,1,501,1006,'2026-09-08 08:05:04.000',0.6479660409069641,0.19706756277372237,0.40222587539969906,31.223647999999997,121.46455999999999,NULL,2),(306,1,501,1006,'2026-09-08 08:05:05.000',0.6616032000262464,0.19488589258940392,0.4060022031948715,31.22366,121.464575,NULL,2),(307,1,501,1006,'2026-09-08 08:05:06.000',0.6741196910047675,0.1937153371022162,0.4102683580234602,31.223672,121.46458999999999,NULL,1),(308,1,501,1006,'2026-09-08 08:05:07.000',0.6854257142815632,0.19355673369095072,0.41501078074204034,31.223684,121.46460499999999,NULL,2),(309,1,501,1006,'2026-09-08 08:05:08.000',0.6954402106604853,0.19440568596691626,0.4202142814929605,31.223696,121.46462,NULL,2),(310,1,501,1006,'2026-09-08 08:05:09.000',0.7040914466103663,0.19625259156929525,0.4258620905146444,31.223708,121.46463499999999,NULL,2),(311,1,501,1006,'2026-09-08 08:05:10.000',0.7113175322278131,0.19908269692224567,0.43193591427576744,31.22372,121.46464999999999,NULL,2),(312,1,501,1006,'2026-09-08 08:05:11.000',0.7170668681225985,0.20287617866520646,0.43841599674461923,31.223732,121.464665,NULL,2),(313,1,501,1006,'2026-09-08 08:05:12.000',0.7212985179988504,0.20760825132966704,0.4452811855876922,31.223744,121.46467999999999,NULL,2),(314,1,501,1006,'2026-09-08 08:05:13.000',0.723982504241757,0.213249300699685,0.4525090030749531,31.223755999999998,121.46469499999999,NULL,2),(315,1,501,1006,'2026-09-08 08:05:14.000',0.7251000243754621,0.21976504216037007,0.4600757214534233,31.223768,121.46471,NULL,2),(316,1,501,1006,'2026-09-08 08:05:15.000',0.7246435868291787,0.22711670320911098,0.4679564425356608,31.223779999999998,121.46472499999999,NULL,1),(317,1,501,1006,'2026-09-08 08:05:16.000',0.7226170650312098,0.23526122917914427,0.47612518123556,31.223792,121.46473999999999,NULL,2),(318,1,501,1006,'2026-09-08 08:05:17.000',0.7190356694402729,0.24415151110483624,0.48455495277060406,31.223803999999998,121.464755,NULL,2),(319,1,501,1006,'2026-09-08 08:05:18.000',0.7139258377160859,0.2537366345433462,0.4932178632373721,31.223816,121.46476999999999,NULL,2),(320,1,501,1006,'2026-09-08 08:05:19.000',0.707325043822254,0.2639621480588133,0.5020852032557518,31.223827999999997,121.46478499999999,NULL,2),(321,1,501,1006,'2026-09-08 08:05:20.000',0.6992815274398575,0.2747703499733638,0.5111275443669924,31.22384,121.4648,NULL,2),(322,1,501,1006,'2026-09-08 08:05:21.000',0.6898539456455489,0.28610059189465686,0.5203148378614518,31.223851999999997,121.46481499999999,NULL,2),(323,1,501,1006,'2026-09-08 08:05:22.000',0.6791109493692757,0.2978895974427954,0.5296165157037339,31.223864,121.46482999999999,NULL,2),(324,1,501,1006,'2026-09-08 08:05:23.000',0.6671306876898727,0.31007179452075606,0.5390015932158405,31.223876,121.464845,NULL,2),(325,1,501,1006,'2026-09-08 08:05:24.000',0.654000243547841,0.3225796594023755,0.548438773173056,31.223888,121.46485999999999,NULL,1),(326,1,501,1006,'2026-09-08 08:05:25.000',0.6398150049498245,0.3353440708507651,0.55789655096252,31.2239,121.46487499999999,NULL,2),(327,1,501,1006,'2026-09-08 08:05:26.000',0.6246779762051063,0.34829467242814777,0.5673433204508685,31.223912,121.46489,NULL,2),(328,1,501,1006,'2026-09-08 08:05:27.000',0.6086990341674384,0.36136024111572035,0.5767474802049376,31.223924,121.46490499999999,NULL,2),(329,1,501,1006,'2026-09-08 08:05:28.000',0.591994134852631,0.3744690603295629,0.5860775397083259,31.223936,121.46491999999999,NULL,2),(330,1,501,1006,'2026-09-08 08:05:29.000',0.5746844761606292,0.38754929539590416,0.5953022252166288,31.223948,121.464935,NULL,2),(331,1,501,1006,'2026-09-08 08:05:30.000',0.5568956227477786,0.40052936953642804,0.6043905848953619,31.223959999999998,121.46494999999999,NULL,2),(332,1,501,1006,'2026-09-08 08:05:31.000',0.5387565993682601,0.4133383384117302,0.6133120928870052,31.223972,121.46496499999999,NULL,2),(333,1,501,1006,'2026-09-08 08:05:32.000',0.5203989592313751,0.4259062612786349,0.6220367519571925,31.223983999999998,121.46498,NULL,2),(334,1,501,1006,'2026-09-08 08:05:33.000',0.5019558341017315,0.4381645668347142,0.6305351943748454,31.223996,121.46499499999999,NULL,1),(335,1,501,1006,'2026-09-08 08:05:34.000',0.4835609730012354,0.4500464118510055,0.6387787806869887,31.224007999999998,121.46500999999999,NULL,2),(336,1,501,1006,'2026-09-08 08:05:35.000',0.465347776454081,0.4614870307313822,0.646739696056057,31.22402,121.465025,NULL,2),(337,1,501,1006,'2026-09-08 08:05:36.000',0.44744833324812666,0.47242407418418675,0.6543910438356981,31.224031999999998,121.46503999999999,NULL,2),(338,1,501,1006,'2026-09-08 08:05:37.000',0.4299924666678544,0.4827979352482539,0.6617069360703606,31.224044,121.46505499999999,NULL,2),(339,1,501,1006,'2026-09-08 08:05:38.000',0.4131067970857435,0.4925520609811011,0.6686625806142926,31.224055999999997,121.46507,NULL,2),(340,1,501,1006,'2026-09-08 08:05:39.000',0.3969138276807484,0.5016332481914932,0.6752343645769452,31.224068,121.46508499999999,NULL,2),(341,1,501,1006,'2026-09-08 08:05:40.000',0.3815310598856025,0.5099919216813691,0.6813999338141302,31.224079999999997,121.46509999999999,NULL,2),(342,1,501,1006,'2026-09-08 08:05:41.000',0.36707014494997775,0.5175823935529009,0.6871382681975601,31.224092,121.465115,NULL,2),(343,1,501,1006,'2026-09-08 08:05:42.000',0.35363607774577827,0.5243631022346885,0.6924297524096096,31.224104,121.46512999999999,NULL,1),(344,1,501,1006,'2026-09-08 08:05:43.000',0.3413264386358149,0.5302968299863237,0.6972562420251712,31.224116,121.46514499999999,NULL,2),(345,1,501,1006,'2026-09-08 08:05:44.000',0.33023068888005874,0.535350897752202,0.7016011246583279,31.224128,121.46516,NULL,2),(346,1,501,1006,'2026-09-08 08:05:45.000',0.32042952466710883,0.5394973363529807,0.705449375968157,31.22414,121.46517499999999,NULL,2),(347,1,501,1006,'2026-09-08 08:05:46.000',0.31199429443517523,0.5427130331258211,0.7087876103352639,31.224152,121.46518999999999,NULL,2),(348,1,501,1006,'2026-09-08 08:05:47.000',0.30498648368990877,0.5449798532519214,0.7116041260385669,31.224164,121.465205,NULL,2),(349,1,501,1006,'2026-09-08 08:05:48.000',0.29945727103902187,0.5462847351411424,0.7138889447803392,31.224176,121.46521999999999,NULL,2),(350,1,501,1006,'2026-09-08 08:05:49.000',0.2954471586494261,0.5466197593781096,0.7156338454265254,31.224187999999998,121.46523499999999,NULL,2),(351,1,501,1006,'2026-09-08 08:05:50.000',0.2929856797952187,0.5459821908713164,0.7168323918487923,31.2242,121.46525,NULL,2),(352,1,501,1006,'2026-09-08 08:05:51.000',0.29209118560821823,0.5443744939857489,0.7174799547746114,31.224211999999998,121.46526499999999,NULL,1),(353,1,501,1006,'2026-09-08 08:05:52.000',0.2927707125708459,0.5418043205796985,0.7175737275718156,31.224224,121.46527999999999,NULL,2),(354,1,501,1006,'2026-09-08 08:05:53.000',0.2950199317081424,0.5382844710069774,0.7171127359144697,31.224235999999998,121.465295,NULL,2),(355,1,501,1006,'2026-09-08 08:05:54.000',0.29882317984578466,0.5338328282859865,0.7160978412974601,31.224248,121.46530999999999,NULL,2),(356,1,501,1006,'2026-09-08 08:05:55.000',0.3041535727084012,0.5284722657762807,0.7145317383879066,31.224259999999997,121.46532499999999,NULL,2),(357,1,501,1006,'2026-09-08 08:05:56.000',0.3109731990415427,0.5222305288406945,0.7124189462222056,31.224272,121.46534,NULL,2),(358,1,501,1006,'2026-09-08 08:05:57.000',0.3192333943556178,0.5151400911060554,0.7097657932782218,31.224283999999997,121.46535499999999,NULL,2),(359,1,501,1006,'2026-09-08 08:05:58.000',0.3288750923151892,0.5072379860672717,0.706580396472731,31.224296,121.46537,NULL,2),(360,1,501,1006,'2026-09-08 08:05:59.000',0.3398292512363667,0.49856561490750856,0.702872634154646,31.224308,121.465385,NULL,2),(361,1,501,1006,'2026-09-08 08:06:00.000',0.3520173526127126,0.4891685315305442,0.6986541131847485,31.22432,121.46539999999999,NULL,1),(362,1,501,1006,'2026-09-08 08:06:01.000',0.36535196806997094,0.47909620591964563,0.6939381302125245,31.224332,121.465415,NULL,2),(363,1,501,1006,'2026-09-08 08:06:02.000',0.3797373906558461,0.4684017670497444,0.688739627280228,31.224344,121.46543,NULL,2),(364,1,501,1006,'2026-09-08 08:06:03.000',0.39507032590650376,0.45714172668579817,0.6830751419033555,31.224356,121.46544499999999,NULL,2),(365,1,501,1006,'2026-09-08 08:06:04.000',0.4112406376998423,0.44537568549941725,0.6769627517952977,31.224368,121.46546,NULL,2),(366,1,501,1006,'2026-09-08 08:06:05.000',0.42813214350999607,0.4331660230275933,0.6704220144219377,31.22438,121.465475,NULL,2),(367,1,501,1006,'2026-09-08 08:06:06.000',0.44562345332080167,0.42057757308125776,0.6634739015893524,31.224391999999998,121.46548999999999,NULL,2),(368,1,501,1006,'2026-09-08 08:06:07.000',0.46358884614074214,0.4076772862869191,0.6561407292844691,31.224404,121.465505,NULL,2),(369,1,501,1006,'2026-09-08 08:06:08.000',0.4818991777903481,0.3945338815114622,0.6484460830044968,31.224415999999998,121.46552,NULL,2),(370,1,501,1006,'2026-09-08 08:06:09.000',0.5004228134072484,0.38121748797791954,0.6404147388261141,31.224428,121.46553499999999,NULL,1),(371,1,501,1006,'2026-09-08 08:06:10.000',0.519026577935566,0.3677992799284283,0.6320725804797243,31.224439999999998,121.46555,NULL,0),(372,1,501,1006,'2026-09-08 08:06:11.000',0.5375767177365207,0.3543511057293193,0.6234465127075163,31.224452,121.465565,NULL,2),(373,1,501,1006,'2026-09-08 08:06:12.000',0.5559398663767722,0.3409451133422412,0.6145643711965681,31.224463999999998,121.46557999999999,NULL,2),(374,1,501,1006,'2026-09-08 08:06:13.000',0.5739840076208935,0.32765337410416695,0.6054548293897415,31.224476,121.465595,NULL,2),(375,1,501,1006,'2026-09-08 08:06:14.000',0.5915794286745277,0.3145475067680548,0.5961473024876163,31.224487999999997,121.46561,NULL,2),(376,1,501,1006,'2026-09-08 08:06:15.000',0.6085996567952089,0.30169830375468826,0.5866718489641553,31.2245,121.46562499999999,NULL,2),(377,1,501,1006,'2026-09-08 08:06:16.000',0.6249223725078937,0.2891753615549057,0.577059069927147,31.224511999999997,121.46564,NULL,2),(378,1,501,1006,'2026-09-08 08:06:17.000',0.6404302928312047,0.2770467172000523,0.5673400066617247,31.224524,121.465655,NULL,2),(379,1,501,1006,'2026-09-08 08:06:18.000',0.6550120181369014,0.2653784926871499,0.5575460367013592,31.224536,121.46566999999999,NULL,1),(380,1,501,1006,'2026-09-08 08:06:19.000',0.6685628365277198,0.25423454920420663,0.5477087687756809,31.224548,121.465685,NULL,2),(381,1,501,1006,'2026-09-08 08:06:20.000',0.680985479925437,0.24367615295040243,0.5378599369882564,31.22456,121.4657,NULL,2),(382,1,501,1006,'2026-09-08 08:06:21.000',0.6921908264097175,0.23376165428593562,0.5280312945800274,31.224572,121.46571499999999,NULL,2),(383,1,501,1006,'2026-09-08 08:06:22.000',0.7020985437363946,0.22454618187734054,0.5182545076355242,31.224584,121.46573,NULL,2),(384,1,501,1006,'2026-09-08 08:06:23.000',0.7106376693885716,0.21608135342651547,0.5085610490891423,31.224596,121.465745,NULL,2),(385,1,501,1006,'2026-09-08 08:06:24.000',0.7177471229721877,0.2084150044858506,0.49898209338776384,31.224608,121.46575999999999,NULL,2),(386,1,501,1006,'2026-09-08 08:06:25.000',0.7233761472562267,0.20159093676824355,0.48954841216379824,31.224619999999998,121.465775,NULL,2),(387,1,501,1006,'2026-09-08 08:06:26.000',0.7274846746729683,0.1956486872598702,0.48029027126931334,31.224632,121.46579,NULL,2),(388,1,501,1006,'2026-09-08 08:06:27.000',0.730043616631911,0.19062331933587187,0.4712373295173479,31.224643999999998,121.46580499999999,NULL,1),(389,1,501,1006,'2026-09-08 08:06:28.000',0.7310350735583312,0.18654523696521003,0.46241853947075545,31.224656,121.46582,NULL,2),(390,1,501,1006,'2026-09-08 08:06:29.000',0.7304524641398662,0.18344002297137532,0.45386205061203866,31.224667999999998,121.465835,NULL,2),(391,1,501,1006,'2026-09-08 08:06:30.000',0.7283005728478725,0.18132830219107673,0.44559511521962614,31.22468,121.46584999999999,NULL,2),(392,1,501,1006,'2026-09-08 08:06:31.000',0.7245955153904301,0.18022563024409624,0.43764399726693737,31.224691999999997,121.465865,NULL,2),(393,1,501,1006,'2026-09-08 08:06:32.000',0.7193646223464361,0.1801424084948693,0.4300338846504153,31.224704,121.46588,NULL,2),(394,1,501,1006,'2026-09-08 08:06:33.000',0.7126462418210352,0.1810838256506956,0.4227888050415093,31.224715999999997,121.46589499999999,NULL,2),(395,1,501,1006,'2026-09-08 08:06:34.000',0.7044894625473355,0.1830498263035337,0.41593154564539875,31.224728,121.46591,NULL,2),(396,1,501,1006,'2026-09-08 08:06:35.000',0.6949537594337987,0.1860351065827816,0.4094835771361111,31.22474,121.465925,NULL,2),(397,1,501,1006,'2026-09-08 08:06:36.000',0.6841085641166834,0.19002913694602305,0.40346498202363856,31.224752,121.46593999999999,NULL,1),(398,1,501,1006,'2026-09-08 08:06:37.000',0.672032763618431,0.19501621199415148,0.3978943876937509,31.224764,121.465955,NULL,2),(399,1,501,1006,'2026-09-08 08:06:38.000',0.6588141307320093,0.2009755270573037,0.39278890434548785,31.224776,121.46597,NULL,2),(400,1,501,1006,'2026-09-08 08:06:39.000',0.644548690244209,0.20788128115936066,0.3881640680348398,31.224788,121.46598499999999,NULL,2),(401,1,501,1006,'2026-09-08 08:06:40.000',0.6293400255741652,0.21570280583213053,0.3840337890159522,31.2248,121.466,NULL,2),(402,1,501,1006,'2026-09-08 08:06:41.000',0.6132985308336476,0.22440471911641705,0.3804103055533734,31.224812,121.466015,NULL,2),(403,1,501,1006,'2026-09-08 08:06:42.000',0.5965406137097021,0.23394710395670312,0.37730414336046175,31.224823999999998,121.46602999999999,NULL,2),(404,1,501,1006,'2026-09-08 08:06:43.000',0.5791878549253704,0.24428571006979852,0.3747240808001507,31.224836,121.466045,NULL,2),(405,1,501,1006,'2026-09-08 08:06:44.000',0.5613661303477214,0.25537217824620323,0.37267711996488373,31.224847999999998,121.46606,NULL,2),(406,1,501,1006,'2026-09-08 08:06:45.000',0.5432047020821466,0.26715428592669865,0.3711684637327652,31.22486,121.46607499999999,NULL,1),(407,1,501,1006,'2026-09-08 08:06:46.000',0.5248352851158095,0.27957621278646755,0.37020149887686726,31.224871999999998,121.46609,NULL,2),(408,1,501,1006,'2026-09-08 08:06:47.000',0.5063910962496931,0.2925788249553689,0.3697777852842801,31.224884,121.466105,NULL,0),(409,1,501,1006,'2026-09-08 08:06:48.000',0.4880058921865744,0.3060999764064451,0.3698970513209421,31.224895999999998,121.46611999999999,NULL,2),(410,1,501,1006,'2026-09-08 08:06:49.000',0.4698130037205493,0.3200748259557601,0.37055719535761683,31.224908,121.466135,NULL,2),(411,1,501,1006,'2026-09-08 08:06:50.000',0.4519443730019106,0.33443616823578853,0.3717542934516658,31.224919999999997,121.46615,NULL,2),(412,1,501,1006,'2026-09-08 08:06:51.000',0.43452960082892345,0.3491147769321517,0.3734826131585592,31.224932,121.46616499999999,NULL,2),(413,1,501,1006,'2026-09-08 08:06:52.000',0.41769501084569316,0.36403975850993336,0.3757346334264547,31.224943999999997,121.46618,NULL,2),(414,1,501,1006,'2026-09-08 08:06:53.000',0.40156273740321946,0.37913891460145616,0.3785010705067149,31.224956,121.466195,NULL,2),(415,1,501,1006,'2026-09-08 08:06:54.000',0.38624984366987264,0.3943391111824683,0.3817709097930031,31.224968,121.46620999999999,NULL,1),(416,1,501,1006,'2026-09-08 08:06:55.000',0.3718674763591107,0.4095666526285138,0.38553144348165613,31.22498,121.466225,NULL,2),(417,1,501,1006,'2026-09-08 08:06:56.000',0.35852006317785345,0.42474765871792397,0.3897683139264595,31.224992,121.46624,NULL,2),(418,1,501,1006,'2026-09-08 08:06:57.000',0.3463045587904517,0.43980844263257923,0.3944655625417949,31.225004,121.46625499999999,NULL,2),(419,1,501,1006,'2026-09-08 08:06:58.000',0.3353097447429007,0.45467588800236103,0.3996056840894756,31.225016,121.46627,NULL,2),(420,1,501,1006,'2026-09-08 08:06:59.000',0.32561558840227695,0.4692778230441435,0.4051696861664748,31.225028,121.466285,NULL,2),(421,1,501,1006,'2026-09-08 08:07:00.000',0.31729266554029084,0.48354338986116874,0.4111371536932661,31.22504,121.46629999999999,NULL,2),(422,1,501,1006,'2026-09-08 08:07:01.000',0.31040165073027015,0.49740340699368735,0.41748631818567156,31.225051999999998,121.466315,NULL,2),(423,1,501,1006,'2026-09-08 08:07:02.000',0.30499287923724194,0.5107907233466399,0.4241941315770385,31.225064,121.46633,NULL,2),(424,1,501,1006,'2026-09-08 08:07:03.000',0.301105983564551,0.5236405616647954,0.43123634434224506,31.225075999999998,121.46634499999999,NULL,1),(425,1,501,1006,'2026-09-08 08:07:04.000',0.2987696072813852,0.5358908497798487,0.43858758766058537,31.225088,121.46636,NULL,2),(426,1,501,1006,'2026-09-08 08:07:05.000',0.29800119819755844,0.5474825379172704,0.4462214593409932,31.225099999999998,121.466375,NULL,2),(427,1,501,1006,'2026-09-08 08:07:06.000',0.2988068823789666,0.5583599004228783,0.45411061322041324,31.225112,121.46638999999999,NULL,2),(428,1,501,1006,'2026-09-08 08:07:07.000',0.301181419913403,0.568470820349731,0.4622268517344483,31.225123999999997,121.466405,NULL,2),(429,1,501,1006,'2026-09-08 08:07:08.000',0.30510824274613546,0.5777670554346991,0.47054122134874593,31.225136,121.46642,NULL,2),(430,1,501,1006,'2026-09-08 08:07:09.000',0.31055957431204767,0.5862044840904043,0.4790241105299649,31.225147999999997,121.46643499999999,NULL,2),(431,1,501,1006,'2026-09-08 08:07:10.000',0.3174966301005214,0.5937433301416913,0.48764534992662334,31.22516,121.46645,NULL,2),(432,1,501,1006,'2026-09-08 08:07:11.000',0.32586989770485214,0.6003483651458338,0.49637431442270075,31.225172,121.466465,NULL,2),(433,1,501,1006,'2026-09-08 08:07:12.000',0.3356194943340572,0.6059890872517484,0.5051800267205669,31.225184,121.46647999999999,NULL,1),(434,1,501,1006,'2026-09-08 08:07:13.000',0.3466755992056098,0.6106398756749499,0.5140312621046703,31.225196,121.466495,NULL,2),(435,1,501,1006,'2026-09-08 08:07:14.000',0.3589589576969451,0.6142801199912361,0.5228966540334482,31.225208,121.46651,NULL,2),(436,1,501,1006,'2026-09-08 08:07:15.000',0.3723814536154243,0.6168943235824601,0.5317448002041377,31.22522,121.46652499999999,NULL,2),(437,1,501,1006,'2026-09-08 08:07:16.000',0.3868467454546123,0.618472180701588,0.540544368733576,31.225232,121.46654,NULL,2),(438,1,501,1006,'2026-09-08 08:07:17.000',0.40225096204267097,0.6190086267608097,0.5492642040976918,31.225244,121.466555,NULL,2),(439,1,501,1006,'2026-09-08 08:07:18.000',0.41848345255983993,0.61850386158512,0.5578734324732022,31.225255999999998,121.46656999999999,NULL,2),(440,1,501,1006,'2026-09-08 08:07:19.000',0.4354275855093877,0.6169633455137443,0.5663415661270411,31.225268,121.466585,NULL,2),(441,1,501,1006,'2026-09-08 08:07:20.000',0.4529615908729453,0.6143977683723656,0.574638606502249,31.225279999999998,121.4666,NULL,2),(442,1,501,1006,'2026-09-08 08:07:21.000',0.47095943936930884,0.6108229914795527,0.5827351456534422,31.225292,121.46661499999999,NULL,1),(443,1,501,1006,'2026-09-08 08:07:22.000',0.4892917524679002,0.6062599629904065,0.5906024656905268,31.225303999999998,121.46663,NULL,2),(444,1,501,1006,'2026-09-08 08:07:23.000',0.5078267365859739,0.6007346070184526,0.5982126358960332,31.225316,121.466645,NULL,2),(445,1,501,1006,'2026-09-08 08:07:24.000',0.5264311347240873,0.5942776871125739,0.6055386071892574,31.225327999999998,121.46665999999999,NULL,0),(446,1,501,1006,'2026-09-08 08:07:25.000',0.5449711886683849,0.5869246447985104,0.6125543036193346,31.22534,121.466675,NULL,2),(447,1,501,1006,'2026-09-08 08:07:26.000',0.5633136048119785,0.5787154140235397,0.6192347105793577,31.225351999999997,121.46669,NULL,2),(448,1,501,1006,'2026-09-08 08:07:27.000',0.5813265166215617,0.5696942124676645,0.625555959444684,31.225364,121.46670499999999,NULL,2),(449,1,501,1006,'2026-09-08 08:07:28.000',0.598880436799626,0.5599093108043901,0.6314954083506009,31.225375999999997,121.46672,NULL,2),(450,1,501,1006,'2026-09-08 08:07:29.000',0.615849192267044,0.5494127811082601,0.6370317188375094,31.225388,121.466735,NULL,2),(451,1,501,1006,'2026-09-08 08:07:30.000',0.6321108352148371,0.5382602257142581,0.6421449281056812,31.2254,121.46674999999999,NULL,1),(452,1,501,1006,'2026-09-08 08:07:31.000',0.6475485236467495,0.526510487935337,0.646816516636417,31.225412,121.466765,NULL,2),(453,1,501,1006,'2026-09-08 08:07:32.000',0.6620513650545164,0.5142253461381588,0.6510294709520151,31.225424,121.46678,NULL,2),(454,1,501,1006,'2026-09-08 08:07:33.000',0.6755152171339703,0.5014691927632798,0.6547683413033134,31.225436,121.46679499999999,NULL,2),(455,1,501,1006,'2026-09-08 08:07:34.000',0.687843439760271,0.488308699953817,0.6580192940906282,31.225448,121.46681,NULL,2),(456,1,501,1006,'2026-09-08 08:07:35.000',0.6989475927925197,0.4748124735259162,0.6607701588416297,31.225459999999998,121.466825,NULL,2),(457,1,501,1006,'2026-09-08 08:07:36.000',0.7087480746691507,0.4610506970746085,0.6630104695879977,31.225472,121.46683999999999,NULL,2),(458,1,501,1006,'2026-09-08 08:07:37.000',0.7171746971830254,0.44709476805956483,0.6647315005015471,31.225483999999998,121.466855,NULL,2),(459,1,501,1006,'2026-09-08 08:07:38.000',0.7241671922859799,0.43301692775671186,0.6659262956698175,31.225496,121.46687,NULL,2),(460,1,501,1006,'2026-09-08 08:07:39.000',0.7296756472633698,0.4188898869933022,0.6665896929108346,31.225507999999998,121.46688499999999,NULL,1),(461,1,501,1006,'2026-09-08 08:07:40.000',0.733660865136358,0.40478644960568944,0.6667183415468001,31.22552,121.4669,NULL,2),(462,1,501,1006,'2026-09-08 08:07:41.000',0.7360946476896227,0.3907791355707799,0.6663107140767891,31.225531999999998,121.466915,NULL,2),(463,1,501,1006,'2026-09-08 08:07:42.000',0.7369599990808278,0.3769398057636024,0.6653671117090508,31.225544,121.46692999999999,NULL,2),(464,1,501,1006,'2026-09-08 08:07:43.000',0.7362512485616685,0.36333929028490813,0.6638896637341659,31.225555999999997,121.466945,NULL,2),(465,1,501,1006,'2026-09-08 08:07:44.000',0.7339740914243662,0.35004702228406465,0.6618823207410292,31.225568,121.46696,NULL,2),(466,1,501,1006,'2026-09-08 08:07:45.000',0.7301455478779505,0.3371306791738398,0.6593508416983351,31.225579999999997,121.46697499999999,NULL,2),(467,1,501,1006,'2026-09-08 08:07:46.000',0.7247938401512712,0.3246558330952911,0.6563027749448822,31.225592,121.46699,NULL,2),(468,1,501,1006,'2026-09-08 08:07:47.000',0.717958188710131,0.31268561244282816,0.6527474331524933,31.225604,121.467005,NULL,2),(469,1,501,1006,'2026-09-08 08:07:48.000',0.7096885290599924,0.30128037620210446,0.6486958623456321,31.225616,121.46701999999999,NULL,1),(470,1,501,1006,'2026-09-08 08:07:49.000',0.7000451511791196,0.29049740278685454,0.6441608050817785,31.225628,121.467035,NULL,2),(471,1,501,1006,'2026-09-08 08:07:50.000',0.6890982641856872,0.28039059498548785,0.6391566579162725,31.22564,121.46705,NULL,2),(472,1,501,1006,'2026-09-08 08:07:51.000',0.6769274893822407,0.2710102025446668,0.6336994232945585,31.225652,121.46706499999999,NULL,2),(473,1,501,1006,'2026-09-08 08:07:52.000',0.663621285338059,0.2624025638255608,0.6278066560335109,31.225664,121.46708,NULL,2),(474,1,501,1006,'2026-09-08 08:07:53.000',0.6492763091606988,0.2546098678694716,0.6214974045717137,31.225676,121.467095,NULL,2),(475,1,501,1006,'2026-09-08 08:07:54.000',0.633996718568754,0.2476699381036792,0.6147921471861755,31.225687999999998,121.46710999999999,NULL,2),(476,1,501,1006,'2026-09-08 08:07:55.000',0.617893419805323,0.24161603880604385,0.6077127233898811,31.2257,121.467125,NULL,2),(477,1,501,1006,'2026-09-08 08:07:56.000',0.6010832668227284,0.23647670532886758,0.6002822607408004,31.225711999999998,121.46714,NULL,2),(478,1,501,1006,'2026-09-08 08:07:57.000',0.5836882175209179,0.23227559895926717,0.5925250973084059,31.225724,121.46715499999999,NULL,1),(479,1,501,1006,'2026-09-08 08:07:58.000',0.5658344531320281,0.22903138716550897,0.5844667000583605,31.225735999999998,121.46717,NULL,2),(480,1,501,1006,'2026-09-08 08:07:59.000',0.5476514671097447,0.2267576498471117,0.576133579429767,31.225748,121.467185,NULL,2),(481,1,501,1006,'2026-09-08 08:08:00.000',0.529271130102269,0.2254628120716315,0.5675532003921805,31.225759999999998,121.46719999999999,NULL,2),(482,1,501,1006,'2026-09-08 08:08:01.000',0.5108267377603899,0.22515010364369514,0.5587538902814269,31.225772,121.467215,NULL,0),(483,1,501,1006,'2026-09-08 08:08:02.000',0.49245204825611033,0.22581754571268275,0.5497647437241073,31.225783999999997,121.46723,NULL,2),(484,1,501,1006,'2026-09-08 08:08:03.000',0.474280316461571,0.22745796448524155,0.5406155249704674,31.225796,121.46724499999999,NULL,2),(485,1,501,1006,'2026-09-08 08:08:04.000',0.45644333176211915,0.23005903196825622,0.531336567964018,31.225807999999997,121.46726,NULL,2),(486,1,501,1006,'2026-09-08 08:08:05.000',0.43907046645116143,0.23360333352771803,0.5219586744839293,31.22582,121.467275,NULL,2),(487,1,501,1006,'2026-09-08 08:08:06.000',0.4222877415779783,0.2380684619098945,0.512513010702687,31.225832,121.46728999999999,NULL,1),(488,1,501,1006,'2026-09-08 08:08:07.000',0.4062169169937107,0.24342713723395748,0.5030310025068425,31.225844,121.467305,NULL,2),(489,1,501,1006,'2026-09-08 08:08:08.000',0.39097461216597,0.24964735233057436,0.49354422993285046,31.225856,121.46732,NULL,2),(490,1,501,1006,'2026-09-08 08:08:09.000',0.3766714641103626,0.2566925426695265,0.4840843210729694,31.225868,121.46733499999999,NULL,2),(491,1,501,1006,'2026-09-08 08:08:10.000',0.36341132851921365,0.2645217799919045,0.4746828458079825,31.22588,121.46735,NULL,2),(492,1,501,1006,'2026-09-08 08:08:11.000',0.3512905298558582,0.2730899886395439,0.46537120972408963,31.225891999999998,121.46736499999999,NULL,2),(493,1,501,1006,'2026-09-08 08:08:12.000',0.34039716582931084,0.2823481834566276,0.45618054857069773,31.225904,121.46737999999999,NULL,2),(494,1,501,1006,'2026-09-08 08:08:13.000',0.3308104712714509,0.2922437280265643,0.4471416236140305,31.225915999999998,121.467395,NULL,2),(495,1,501,1006,'2026-09-08 08:08:14.000',0.32260024600996096,0.30272061190177924,0.4382847182384626,31.225928,121.46740999999999,NULL,2),(496,1,501,1006,'2026-09-08 08:08:15.000',0.3158263508681279,0.3137197453855623,0.4296395361432973,31.225939999999998,121.46742499999999,NULL,1),(497,1,501,1006,'2026-09-08 08:08:16.000',0.3105382754307298,0.3251792703341324,0.4212351014773402,31.225952,121.46744,NULL,2),(498,1,501,1006,'2026-09-08 08:08:17.000',0.30677478069701736,0.3370348853639745,0.4130996612471134,31.225963999999998,121.46745499999999,NULL,2),(499,1,501,1006,'2026-09-08 08:08:18.000',0.30456361920106545,0.34922018377479874,0.40526059032690936,31.225976,121.46746999999999,NULL,2),(500,1,501,1006,'2026-09-08 08:08:19.000',0.30392133462041043,0.36166700243257266,0.39774429939013906,31.225987999999997,121.467485,NULL,2),(501,1,501,1006,'2026-09-08 08:08:20.000',0.3048531423199285,0.374305779800168,0.39057614607160795,31.226,121.46749999999999,NULL,2),(502,1,501,1006,'2026-09-08 08:08:21.000',0.3073528916935063,0.38706592125578837,0.3837803496594932,31.226011999999997,121.46751499999999,NULL,2),(503,1,501,1006,'2026-09-08 08:08:22.000',0.3114031105754209,0.3998761698014943,0.37737990960392753,31.226024,121.46753,NULL,2),(504,1,501,1006,'2026-09-08 08:08:23.000',0.31697513140075045,0.41266498023617704,0.3713965281162662,31.226036,121.46754499999999,NULL,2),(505,1,501,1006,'2026-09-08 08:08:24.000',0.3240292982038559,0.4253608948493969,0.3658505371193549,31.226048,121.46755999999999,NULL,1),(506,1,501,1006,'2026-09-08 08:08:25.000',0.33251525296026796,0.43789291868452007,0.36076082979449775,31.22606,121.467575,NULL,2),(507,1,501,1006,'2026-09-08 08:08:26.000',0.3423722992044074,0.45019089242187216,0.35614479695536067,31.226072,121.46758999999999,NULL,2),(508,1,501,1006,'2026-09-08 08:08:27.000',0.3535298402975792,0.46218586094489483,0.35201826846281975,31.226084,121.46760499999999,NULL,2),(509,1,501,1006,'2026-09-08 08:08:28.000',0.3659078891816611,0.47381043567465114,0.3483954598778171,31.226096,121.46762,NULL,2),(510,1,501,1006,'2026-09-08 08:08:29.000',0.3794176459377385,0.48499914879034256,0.34528892453167237,31.226108,121.46763499999999,NULL,2),(511,1,501,1006,'2026-09-08 08:08:30.000',0.3939621389793216,0.49568879749550826,0.34270951117508436,31.226119999999998,121.46764999999999,NULL,2),(512,1,501,1006,'2026-09-08 08:08:31.000',0.40943692525033126,0.5058187765411571,0.3406663273483004,31.226132,121.467665,NULL,2),(513,1,501,1006,'2026-09-08 08:08:32.000',0.4257308443719555,0.5153313972779828,0.33916670859569353,31.226143999999998,121.46767999999999,NULL,2),(514,1,501,1006,'2026-09-08 08:08:33.000',0.44272682129294927,0.5241721915795601,0.3382161936283363,31.226156,121.46769499999999,NULL,1),(515,1,501,1006,'2026-09-08 08:08:34.000',0.46030271164771924,0.5322901990568936,0.33781850551816317,31.226167999999998,121.46771,NULL,2),(516,1,501,1006,'2026-09-08 08:08:35.000',0.4783321837181598,0.5396382360712518,0.3379755389870288,31.22618,121.46772499999999,NULL,2),(517,1,501,1006,'2026-09-08 08:08:36.000',0.49668563063089793,0.546173145146561,0.33868735383348114,31.226191999999998,121.46773999999999,NULL,2),(518,1,501,1006,'2026-09-08 08:08:37.000',0.5152311062032922,0.5518560234842622,0.3399521745194258,31.226204,121.467755,NULL,2),(519,1,501,1006,'2026-09-08 08:08:38.000',0.5338352776807728,0.5566524293918018,0.341766395918149,31.226215999999997,121.46776999999999,NULL,0),(520,1,501,1006,'2026-09-08 08:08:39.000',0.5523643884861201,0.5605325655504612,0.3441245952044503,31.226228,121.46778499999999,NULL,2),(521,1,501,1006,'2026-09-08 08:08:40.000',0.5706852240290328,0.5634714381682521,0.3470195498469794,31.226239999999997,121.4678,NULL,2),(522,1,501,1006,'2026-09-08 08:08:41.000',0.5886660736021908,0.56544899118862,0.3504422616423597,31.226252,121.46781499999999,NULL,2),(523,1,501,1006,'2026-09-08 08:08:42.000',0.6061776814183047,0.5664502148550113,0.35438198671035914,31.226264,121.46782999999999,NULL,1),(524,1,501,1006,'2026-09-08 08:08:43.000',0.6230941799210453,0.5664652280642876,0.35882627134933287,31.226276,121.467845,NULL,2),(525,1,501,1006,'2026-09-08 08:08:44.000',0.6392939986307397,0.5654893340778511,0.3637609936314494,31.226288,121.46785999999999,NULL,2),(526,1,501,1006,'2026-09-08 08:08:45.000',0.6546607419623742,0.5635230492974714,0.36917041059792194,31.2263,121.46787499999999,NULL,2),(527,1,501,1006,'2026-09-08 08:08:46.000',0.6690840296774971,0.560572104952436,0.3750372108956265,31.226312,121.46789,NULL,2),(528,1,501,1006,'2026-09-08 08:08:47.000',0.6824602939013895,0.5566474216850894,0.3813425726782032,31.226323999999998,121.46790499999999,NULL,2),(529,1,501,1006,'2026-09-08 08:08:48.000',0.6946935269505476,0.5517650571623367,0.38806622657702644,31.226336,121.46791999999999,NULL,2),(530,1,501,1006,'2026-09-08 08:08:49.000',0.7056959745706576,0.5459461269805441,0.39518652353039085,31.226347999999998,121.467935,NULL,2),(531,1,501,1006,'2026-09-08 08:08:50.000',0.7153887695794388,0.5392166992697298,0.40268050724291915,31.22636,121.46794999999999,NULL,2),(532,1,501,1006,'2026-09-08 08:08:51.000',0.7237025013390423,0.5316076635393275,0.4105239910316338,31.226371999999998,121.46796499999999,NULL,1),(533,1,501,1006,'2026-09-08 08:08:52.000',0.7305777169460422,0.5231545744413522,0.4186916388003826,31.226384,121.46798,NULL,2),(534,1,501,1006,'2026-09-08 08:08:53.000',0.7359653505201014,0.5138974712568782,0.42715704987042963,31.226395999999998,121.46799499999999,NULL,2),(535,1,501,1006,'2026-09-08 08:08:54.000',0.7398270774915706,0.5038806740376359,0.43589284738205747,31.226408,121.46800999999999,NULL,2),(536,1,501,1006,'2026-09-08 08:08:55.000',0.7421355913298286,0.4931525574555881,0.44487076997001895,31.226419999999997,121.468025,NULL,2),(537,1,501,1006,'2026-09-08 08:08:56.000',0.7428748007142111,0.4817653035289792,0.45406176640467294,31.226432,121.46803999999999,NULL,2),(538,1,501,1006,'2026-09-08 08:08:57.000',0.74203994572382,0.4697746345029217,0.4634360928806643,31.226443999999997,121.46805499999999,NULL,2),(539,1,501,1006,'2026-09-08 08:08:58.000',0.7396376322072529,0.4572395272654994,0.4729634126261111,31.226456,121.46807,NULL,2),(540,1,501,1006,'2026-09-08 08:08:59.000',0.7356857840840738,0.4442219107762116,0.48261289749745834,31.226468,121.46808499999999,NULL,2),(541,1,501,1006,'2026-09-08 08:09:00.000',0.7302135139224467,0.4307863480716715,0.4923533312184849,31.22648,121.46809999999999,NULL,1),(542,1,501,1006,'2026-09-08 08:09:01.000',0.7232609127274412,0.41699970449354573,0.5021532139164228,31.226492,121.468115,NULL,2),(543,1,501,1006,'2026-09-08 08:09:02.000',0.7148787604578771,0.4029308038552443,0.5119808676037882,31.226504,121.46812999999999,NULL,2),(544,1,501,1006,'2026-09-08 08:09:03.000',0.7051281593619616,0.38865007432644416,0.5218045422513483,31.226516,121.46814499999999,NULL,2),(545,1,501,1006,'2026-09-08 08:09:04.000',0.6940800927792841,0.37422918586801557,0.5315925220956571,31.226528,121.46816,NULL,2),(546,1,501,1006,'2026-09-08 08:09:05.000',0.6818149125948917,0.3597406810937576,0.5413132318238204,31.22654,121.46817499999999,NULL,2),(547,1,501,1006,'2026-09-08 08:09:06.000',0.6684217590463719,0.3452576014695921,0.550935342278545,31.226551999999998,121.46818999999999,NULL,2),(548,1,501,1006,'2026-09-08 08:09:07.000',0.6539979170733059,0.3308531107851593,0.5604278753281638,31.226564,121.468205,NULL,2),(549,1,501,1006,'2026-09-08 08:09:08.000',0.6386481138566741,0.31660011784699177,0.5697603075491271,31.226575999999998,121.46821999999999,NULL,2),(550,1,501,1006,'2026-09-08 08:09:09.000',0.6224837626204317,0.3025709003466534,0.578902672372449,31.226588,121.46823499999999,NULL,1),(551,1,501,1006,'2026-09-08 08:09:10.000',0.6056221581555042,0.2888367318512828,0.5878256603507711,31.226599999999998,121.46825,NULL,2),(552,1,501,1006,'2026-09-08 08:09:11.000',0.5881856298750323,0.27546751384789636,0.5965007172090189,31.226612,121.46826499999999,NULL,2),(553,1,501,1006,'2026-09-08 08:09:12.000',0.570300658516382,0.2625314147468365,0.6049001393490925,31.226623999999997,121.46828,NULL,2),(554,1,501,1006,'2026-09-08 08:09:13.000',0.5520969628678771,0.25009451771376,0.6129971664875951,31.226636,121.468295,NULL,2),(555,1,501,1006,'2026-09-08 08:09:14.000',0.5337065631147017,0.2382204791540093,0.6207660711152319,31.226647999999997,121.46830999999999,NULL,2),(556,1,501,1006,'2026-09-08 08:09:15.000',0.5152628275672193,0.22697019961815249,0.6281822444772409,31.22666,121.468325,NULL,0),(557,1,501,1006,'2026-09-08 08:09:16.000',0.49689950965494994,0.21640150883322556,0.6352222787858681,31.226671999999997,121.46834,NULL,2),(558,1,501,1006,'2026-09-08 08:09:17.000',0.47874978213973546,0.20656886649122258,0.6418640453886161,31.226684,121.46835499999999,NULL,2),(559,1,501,1006,'2026-09-08 08:09:18.000',0.46094527552170494,0.19752308034481803,0.6480867686295758,31.226696,121.46837,NULL,1),(560,1,501,1006,'2026-09-08 08:09:19.000',0.44361512758137384,0.18931104307081298,0.6538710951556453,31.226708,121.468385,NULL,2),(561,1,501,1006,'2026-09-08 08:09:20.000',0.42688505092079504,0.18197548926469048,0.6591991584347555,31.22672,121.46839999999999,NULL,2),(562,1,501,1006,'2026-09-08 08:09:21.000',0.41087642523674217,0.1755547738254781,0.6640546382693331,31.226732,121.468415,NULL,2),(563,1,501,1006,'2026-09-08 08:09:22.000',0.39570542088027594,0.17008267287945267,0.6684228151050566,31.226744,121.46843,NULL,2),(564,1,501,1006,'2026-09-08 08:09:23.000',0.3814821600311838,0.16558820827457355,0.6722906189524726,31.226755999999998,121.46844499999999,NULL,2),(565,1,501,1006,'2026-09-08 08:09:24.000',0.3683099215441535,0.16209549655552605,0.6756466727571563,31.226768,121.46846,NULL,2),(566,1,501,1006,'2026-09-08 08:09:25.000',0.3562843952082081,0.15962362320258142,0.6784813300727685,31.226779999999998,121.468475,NULL,2),(567,1,501,1006,'2026-09-08 08:09:26.000',0.3454929908041352,0.1581865427866883,0.6807867069105271,31.226792,121.46848999999999,NULL,2),(568,1,501,1006,'2026-09-08 08:09:27.000',0.3360142069489674,0.15779300555908748,0.6825567076581961,31.226803999999998,121.468505,NULL,1),(569,1,501,1006,'2026-09-08 08:09:28.000',0.327917064284862,0.15844651085690112,0.6837870449816355,31.226816,121.46852,NULL,2),(570,1,501,1006,'2026-09-08 08:09:29.000',0.3212606071051371,0.1601452875673398,0.6844752536422046,31.226827999999998,121.46853499999999,NULL,2),(571,1,501,1006,'2026-09-08 08:09:30.000',0.31609347701603296,0.16288230175310722,0.6846206981837608,31.22684,121.46855,NULL,2),(572,1,501,1006,'2026-09-08 08:09:31.000',0.31245356171265076,0.16664529140097964,0.6842245744636237,31.226851999999997,121.468565,NULL,2),(573,1,501,1006,'2026-09-08 08:09:32.000',0.3103677214051286,0.1714168281151368,0.6832899050225743,31.226864,121.46857999999999,NULL,2),(574,1,501,1006,'2026-09-08 08:09:33.000',0.3098515948704389,0.177174405437333,0.6818215283096773,31.226875999999997,121.468595,NULL,2),(575,1,501,1006,'2026-09-08 08:09:34.000',0.3109094865302379,0.183890553338171,0.6798260817983883,31.226888,121.46861,NULL,2),(576,1,501,1006,'2026-09-08 08:09:35.000',0.3135343353701384,0.1915329782882607,0.6773119790509445,31.2269,121.46862499999999,NULL,2),(577,1,501,1006,'2026-09-08 08:09:36.000',0.31770776592483196,0.20006472818562254,0.6742893808083962,31.226912,121.46864,NULL,1),(578,1,501,1006,'2026-09-08 08:09:37.000',0.3234002209609089,0.20944438128705234,0.6707701602037268,31.226924,121.468655,NULL,2),(579,1,501,1006,'2026-09-08 08:09:38.000',0.33057117489932636,0.2196262581668777,0.666767862215273,31.226936,121.46866999999999,NULL,2),(580,1,501,1006,'2026-09-08 08:09:39.000',0.3391694264364703,0.2305606556073766,0.6622976574970283,31.226948,121.468685,NULL,2),(581,1,501,1006,'2026-09-08 08:09:40.000',0.34913346825089975,0.24219410121158838,0.6573762907413256,31.22696,121.4687,NULL,2),(582,1,501,1006,'2026-09-08 08:09:41.000',0.36039193112624884,0.254469627421987,0.6520220237477782,31.226972,121.46871499999999,NULL,2),(583,1,501,1006,'2026-09-08 08:09:42.000',0.3728640992834291,0.2673270635280825,0.6462545733901666,31.226983999999998,121.46873,NULL,2),(584,1,501,1006,'2026-09-08 08:09:43.000',0.3864604932011013,0.2807033441528689,0.6400950446901149,31.226996,121.468745,NULL,2),(585,1,501,1006,'2026-09-08 08:09:44.000',0.4010835157160679,0.2945328326228161,0.6335658592228567,31.227007999999998,121.46875999999999,NULL,2),(586,1,501,1006,'2026-09-08 08:09:45.000',0.41662815673833226,0.30874765754905503,0.6266906790960863,31.22702,121.468775,NULL,1),(587,1,501,1006,'2026-09-08 08:09:46.000',0.4329827514923019,0.32327806087905553,0.6194943267577854,31.227031999999998,121.46879,NULL,2),(588,1,501,1006,'2026-09-08 08:09:47.000',0.4500297868091667,0.33805275561879966,0.6120027009029337,31.227044,121.46880499999999,NULL,2),(589,1,501,1006,'2026-09-08 08:09:48.000',0.4676467496484765,0.35299929137540703,0.60424268876214,31.227055999999997,121.46882,NULL,2),(590,1,501,1006,'2026-09-08 08:09:49.000',0.48570701172204905,0.36804442582974484,0.5962420750673889,31.227068,121.468835,NULL,2),(591,1,501,1006,'2026-09-08 08:09:50.000',0.5040807438326449,0.3831145002179684,0.5880294480012799,31.227079999999997,121.46884999999999,NULL,2),(592,1,501,1006,'2026-09-08 08:09:51.000',0.5226358533252898,0.3981358168801784,0.5796341024462767,31.227092,121.468865,NULL,2),(593,1,501,1006,'2026-09-08 08:09:52.000',0.5412389378822337,0.41303501692383576,0.5710859408595628,31.227104,121.46888,NULL,0),(594,1,501,1006,'2026-09-08 08:09:53.000',0.5597562487745351,0.42773945604901364,0.5624153721070857,31.227116,121.46889499999999,NULL,2),(595,1,501,1006,'2026-09-08 08:09:54.000',0.5780546566149454,0.44217757659217183,0.5536532085972344,31.227128,121.46891,NULL,1),(596,1,501,1006,'2026-09-08 08:09:55.000',0.5960026126387565,0.45627927386485384,0.544830562060316,31.22714,121.468925,NULL,2),(597,1,501,1006,'2026-09-08 08:09:56.000',0.6134710985715193,0.46997625489327255,0.5359787383245316,31.227152,121.46893999999999,NULL,2),(598,1,501,1006,'2026-09-08 08:09:57.000',0.6303345582249743,0.4832023877042603,0.5271291314425625,31.227164,121.468955,NULL,2),(599,1,501,1006,'2026-09-08 08:09:58.000',0.6464718040944682,0.49589403935206766,0.5183131175250189,31.227176,121.46897,NULL,2),(600,1,501,1006,'2026-09-08 08:09:59.000',0.66176689241163,0.507990400938899,0.5095619486380178,31.227187999999998,121.46898499999999,NULL,2);
/*!40000 ALTER TABLE `mag_raw` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `mag_tenant`
--

DROP TABLE IF EXISTS `mag_tenant`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `mag_tenant` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `tenant_code` varchar(64) NOT NULL,
  `tenant_name` varchar(128) NOT NULL,
  `status` varchar(16) NOT NULL DEFAULT 'active',
  `contact` varchar(64) DEFAULT NULL,
  `remark` varchar(255) DEFAULT NULL,
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_mag_tenant_code` (`tenant_code`)
) ENGINE=InnoDB AUTO_INCREMENT=2 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='Mag ??????';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `mag_tenant`
--

LOCK TABLES `mag_tenant` WRITE;
/*!40000 ALTER TABLE `mag_tenant` DISABLE KEYS */;
INSERT INTO `mag_tenant` VALUES (1,'default','??????','active',NULL,'M1','2026-09-11 20:06:18.699','2026-09-11 20:06:18.699');
/*!40000 ALTER TABLE `mag_tenant` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `mission`
--

DROP TABLE IF EXISTS `mission`;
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
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_mission_code` (`code`),
  KEY `idx_mission_type_status` (`mission_type`,`status`),
  KEY `idx_mission_project` (`project_id`),
  KEY `idx_mission_created` (`created_at`),
  KEY `idx_mission_tenant` (`tenant_id`),
  CONSTRAINT `fk_mission_project` FOREIGN KEY (`project_id`) REFERENCES `project` (`id`),
  CONSTRAINT `chk_mission_type` CHECK ((`mission_type` in (_utf8mb4'mapping',_utf8mb4'recheck',_utf8mb4'gnss_denied_nav',_utf8mb4'calibration')))
) ENGINE=InnoDB AUTO_INCREMENT=1020 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='飞行任务 SM-1(14态)';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `mission`
--

LOCK TABLES `mission` WRITE;
/*!40000 ALTER TABLE `mission` DISABLE KEYS */;
INSERT INTO `mission` VALUES (1001,1,'mapping','华东机场区域建图任务','MAP-2026-0312',1,NULL,NULL,'FL-120','high',NULL,'COMPLETED',1,NULL,NULL,NULL,'2026-09-08 21:55:23.000',100,100.00,'zhanggui','2026-09-10 21:55:23.046','2026-09-10 21:55:23.046'),(1002,1,'mapping','河西走廊建图任务','MAP-2026-0313',2,NULL,NULL,'FL-120','normal',NULL,'EXECUTING',1,NULL,NULL,NULL,'2026-09-10 18:55:23.000',65,58.00,'zhanggui','2026-09-10 21:55:23.046','2026-09-10 21:55:23.046'),(1003,1,'recheck','华东区域复测任务','CHK-2026-0042',1,NULL,NULL,'FL-120','normal',NULL,'PENDING_REVIEW',1,NULL,NULL,NULL,NULL,0,NULL,'zhanggui','2026-09-10 21:55:23.046','2026-09-10 21:55:23.046'),(1004,1,'gnss_denied_nav','管廊 GNSS 拒止导航验证','GNSS-2026-0015',2,NULL,NULL,'L80','high',NULL,'PUBLISHED',1,NULL,NULL,NULL,'2026-09-10 21:55:23.000',0,NULL,'zhanggui','2026-09-10 21:55:23.046','2026-09-10 21:55:23.046'),(1005,1,'calibration','UAV-001 载体磁标定','CAL-2026-0007',1,NULL,NULL,NULL,'normal',NULL,'SAMPLING',1,NULL,NULL,NULL,NULL,35,NULL,'zhanggui','2026-09-10 21:55:23.046','2026-09-10 21:55:23.046'),(1006,1,'mapping','演示项目建图任务','MAP-2026-0401',3,NULL,NULL,'FL-120','normal',NULL,'DRAFT',1,NULL,NULL,NULL,NULL,0,NULL,'zhanggui','2026-09-10 21:55:23.046','2026-09-10 21:55:23.046'),(1009,1,'mapping','新航线规划-2026911','MAP-2026-4755',1,NULL,'{\"type\": \"LineString\", \"coordinates\": [[121.486396, 31.222947], [121.515335, 31.216811], [121.560422, 31.206271], [121.583043, 31.226949], [121.590063, 31.198066]]}','100m','normal','{\"pattern\": \"manual\", \"sensors\": {\"imu\": true, \"mag\": true, \"gnss\": true, \"camera\": false}, \"speedMs\": 8, \"overlapPct\": 30, \"routeValid\": true, \"validation\": {\"nfz\": true, \"coord\": true, \"clearance\": true}, \"heightLayer\": \"100m\", \"nfzConflict\": false, \"sampleRateHz\": 100, \"weightPoints\": 5}','PENDING_REVIEW',1,NULL,NULL,NULL,NULL,0,NULL,'admin','2026-10-08 19:11:02.820','2026-10-08 19:11:02.820');
/*!40000 ALTER TABLE `mission` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `mission_device`
--

DROP TABLE IF EXISTS `mission_device`;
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
  CONSTRAINT `fk_md_device` FOREIGN KEY (`device_id`) REFERENCES `device` (`id`),
  CONSTRAINT `fk_md_mission` FOREIGN KEY (`mission_id`) REFERENCES `mission` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='任务终端绑定';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `mission_device`
--

LOCK TABLES `mission_device` WRITE;
/*!40000 ALTER TABLE `mission_device` DISABLE KEYS */;
/*!40000 ALTER TABLE `mission_device` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `mission_event`
--

DROP TABLE IF EXISTS `mission_event`;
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

--
-- Dumping data for table `mission_event`
--

LOCK TABLES `mission_event` WRITE;
/*!40000 ALTER TABLE `mission_event` DISABLE KEYS */;
/*!40000 ALTER TABLE `mission_event` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `mission_plan`
--

DROP TABLE IF EXISTS `mission_plan`;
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
) ENGINE=InnoDB AUTO_INCREMENT=9012 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='航线规划草稿';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `mission_plan`
--

LOCK TABLES `mission_plan` WRITE;
/*!40000 ALTER TABLE `mission_plan` DISABLE KEYS */;
INSERT INTO `mission_plan` VALUES (9009,1,'新航线规划-2026911','mapping',1,'manual','100m',30,100,8,'{\"imu\": true, \"mag\": true, \"gnss\": true, \"camera\": false}',5,'{\"type\": \"LineString\", \"coordinates\": [[121.486396, 31.222947], [121.515335, 31.216811], [121.560422, 31.206271], [121.583043, 31.226949], [121.590063, 31.198066]]}','[]',0,1,'{\"nfz\": true, \"coord\": true, \"clearance\": true}','SUBMITTED',1009,'admin','2026-09-11 19:34:30','2026-10-08 19:11:03'),(9010,1,'新航线规划-2026107','mapping',1,'grid','100m',30,100,8,'{\"imu\": true, \"mag\": true, \"gnss\": true, \"camera\": false}',4,'{\"type\": \"LineString\", \"coordinates\": [[121.44, 31.22], [121.44, 31.2218], [121.4415, 31.2218], [121.4415, 31.22]]}','[]',0,1,'{\"nfz\": true, \"coord\": true, \"clearance\": true}','DRAFT',NULL,'admin','2026-10-07 10:44:30','2026-10-07 15:09:37'),(9011,1,'新航线规划-2026107','mapping',1,'grid','100m',30,100,8,'{\"imu\": true, \"mag\": true, \"gnss\": true, \"camera\": false}',4,'{\"type\": \"LineString\", \"coordinates\": [[121.44, 31.22], [121.44, 31.2218], [121.4415, 31.2218], [121.4415, 31.22]]}','[]',0,1,'{\"nfz\": true, \"coord\": true, \"clearance\": true}','DRAFT',NULL,'admin','2026-10-07 10:44:30','2026-10-07 10:44:30');
/*!40000 ALTER TABLE `mission_plan` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `mission_review`
--

DROP TABLE IF EXISTS `mission_review`;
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
) ENGINE=InnoDB AUTO_INCREMENT=17 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='任务审核记录';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `mission_review`
--

LOCK TABLES `mission_review` WRITE;
/*!40000 ALTER TABLE `mission_review` DISABLE KEYS */;
/*!40000 ALTER TABLE `mission_review` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `nav_result`
--

DROP TABLE IF EXISTS `nav_result`;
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
  KEY `idx_nav_result_tenant` (`tenant_id`),
  CONSTRAINT `fk_nr_device` FOREIGN KEY (`device_id`) REFERENCES `device` (`id`),
  CONSTRAINT `fk_nr_mission` FOREIGN KEY (`task_id`) REFERENCES `mission` (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=4013 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='导航结果';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `nav_result`
--

LOCK TABLES `nav_result` WRITE;
/*!40000 ALTER TABLE `nav_result` DISABLE KEYS */;
INSERT INTO `nav_result` VALUES (4001,1,1004,501,'2026-09-10 21:38:44.000',34.60005,108.90004,82.01,120,4.5,0.9,'NAV','mag_imu'),(4002,1,1004,501,'2026-09-10 21:38:45.000',34.6001,108.90008,82.02,120,4.8,0.9,'NAV','mag_imu'),(4003,1,1004,501,'2026-09-10 21:38:46.000',34.60015,108.90012,82.03,120,5.1,0.9,'NAV','mag_imu'),(4004,1,1004,501,'2026-09-10 21:38:47.000',34.6002,108.90016,82.04,120,5.4,0.9,'NAV','mag_imu'),(4005,1,1004,501,'2026-09-10 21:38:48.000',34.60025,108.9002,82.05,120,5.7,0.9,'NAV','mag_imu'),(4006,1,1004,501,'2026-09-10 21:38:49.000',34.6003,108.90024,82.06,120,6,0.9,'NAV','mag_imu'),(4007,1,1004,501,'2026-09-10 21:38:50.000',34.60035,108.90028,82.07,120,6.3,0.9,'NAV','mag_imu'),(4008,1,1004,501,'2026-09-10 21:38:51.000',34.6004,108.90032,82.08,120,6.6,0.9,'NAV','mag_imu'),(4009,1,1004,501,'2026-09-10 21:38:52.000',34.60045,108.90036,82.09,120,6.9,0.9,'NAV','mag_imu'),(4010,1,1004,501,'2026-09-10 21:38:53.000',34.6005,108.9004,82.1,120,4.2,0.9,'NAV','mag_imu');
/*!40000 ALTER TABLE `nav_result` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `ops_metric`
--

DROP TABLE IF EXISTS `ops_metric`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `ops_metric` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `tenant_id` bigint unsigned NOT NULL DEFAULT '1',
  `metric_type` varchar(32) NOT NULL COMMENT 'cpu/mem/storage/backup/latency/...',
  `name` varchar(64) DEFAULT NULL,
  `value` decimal(15,3) NOT NULL,
  `unit` varchar(16) DEFAULT NULL,
  `ts` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  KEY `idx_om_type_ts` (`metric_type`,`ts`),
  KEY `idx_ops_metric_tenant` (`tenant_id`)
) ENGINE=InnoDB AUTO_INCREMENT=5 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='è¿ç»´æŒ‡æ ‡é‡‡æ ·';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `ops_metric`
--

LOCK TABLES `ops_metric` WRITE;
/*!40000 ALTER TABLE `ops_metric` DISABLE KEYS */;
INSERT INTO `ops_metric` VALUES (1,1,'health','services_up',11.000,'count','2026-10-08 23:11:50.957'),(2,1,'cpu','cluster_avg',42.000,'percent','2026-10-08 23:11:50.957'),(3,1,'storage','used_pct',68.000,'percent','2026-10-08 23:11:50.957'),(4,1,'backup','hours_since',6.000,'hours','2026-10-08 23:11:50.957');
/*!40000 ALTER TABLE `ops_metric` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `ops_service`
--

DROP TABLE IF EXISTS `ops_service`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `ops_service` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `tenant_id` bigint unsigned NOT NULL DEFAULT '1',
  `service_name` varchar(64) NOT NULL,
  `status` varchar(16) NOT NULL DEFAULT 'healthy' COMMENT 'healthy/degraded/down',
  `replicas` int NOT NULL DEFAULT '1',
  `ready_replicas` int NOT NULL DEFAULT '0',
  `cpu_pct` decimal(5,1) DEFAULT NULL,
  `mem_pct` decimal(5,1) DEFAULT NULL,
  `port` int DEFAULT NULL,
  `version` varchar(32) DEFAULT NULL,
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_osvc_name` (`service_name`),
  KEY `idx_ops_service_tenant` (`tenant_id`)
) ENGINE=InnoDB AUTO_INCREMENT=7 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='è¿ç»´æœåŠ¡å°è´¦';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `ops_service`
--

LOCK TABLES `ops_service` WRITE;
/*!40000 ALTER TABLE `ops_service` DISABLE KEYS */;
INSERT INTO `ops_service` VALUES (1,1,'device-gateway','degraded',2,1,89.0,72.0,1883,'v1.2.0','2026-10-08 23:11:50.953'),(2,1,'ruoyi-admin','healthy',2,2,23.0,45.0,8080,'v5.5.2','2026-10-08 23:11:50.953'),(3,1,'mag-processor','healthy',3,3,67.0,58.0,9090,'v2.3.1','2026-10-08 23:11:50.953'),(4,1,'postgis','healthy',1,1,15.0,32.0,5432,'15.4','2026-10-08 23:11:50.953'),(5,1,'minio','healthy',1,1,8.0,24.0,9000,'RELEASE.2024','2026-10-08 23:11:50.953'),(6,1,'tdengine','healthy',1,1,31.0,40.0,6041,'3.2.0','2026-10-08 23:11:50.953');
/*!40000 ALTER TABLE `ops_service` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `ota_task`
--

DROP TABLE IF EXISTS `ota_task`;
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

--
-- Dumping data for table `ota_task`
--

LOCK TABLES `ota_task` WRITE;
/*!40000 ALTER TABLE `ota_task` DISABLE KEYS */;
/*!40000 ALTER TABLE `ota_task` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `prod_job`
--

DROP TABLE IF EXISTS `prod_job`;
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
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  KEY `idx_pj_status_pri` (`status`,`priority`,`created_at`),
  KEY `fk_pj_mission` (`mission_id`),
  KEY `fk_pj_mag` (`mag_map_id`),
  KEY `idx_prod_job_tenant` (`tenant_id`),
  CONSTRAINT `fk_pj_mag` FOREIGN KEY (`mag_map_id`) REFERENCES `mag_map_product` (`id`),
  CONSTRAINT `fk_pj_mission` FOREIGN KEY (`mission_id`) REFERENCES `mission` (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=3109 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='生产任务 SM-4(8态)';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `prod_job`
--

LOCK TABLES `prod_job` WRITE;
/*!40000 ALTER TABLE `prod_job` DISABLE KEYS */;
INSERT INTO `prod_job` VALUES (3101,1,'BATCH-2026-0313',1002,NULL,5,301,'solve',42,'RUNNING',0,NULL,'2026-09-10 17:55:23.000','2026-09-10 21:55:23.070'),(3102,1,'BATCH-2026-0312',1001,NULL,3,301,'product',100,'SUCCEEDED',0,NULL,'2026-09-08 21:55:23.000','2026-09-10 21:55:23.070'),(3103,1,'MAP-2026-0312-B',1001,2001,5,302,'product',100,'SUCCEEDED',0,NULL,'2026-09-08 22:31:42.000','2026-09-09 22:31:42.000'),(3104,1,'RET-2026-0080',1003,NULL,3,NULL,NULL,0,'QUEUED',0,NULL,'2026-09-10 20:31:42.000','2026-09-10 20:31:42.000'),(3105,1,'MAP-2026-0313-C',1006,NULL,5,NULL,NULL,0,'SCHEDULED',0,NULL,'2026-09-10 21:31:42.000','2026-09-10 21:31:42.000'),(3106,1,'MAP-2026-0314',1002,NULL,3,302,'solve',30,'RETRYING',1,'节点 302 负载过高暂挂','2026-09-10 17:31:42.000','2026-09-10 22:01:42.000'),(3107,1,'ABN-2026-0270',1001,NULL,7,NULL,NULL,20,'ABORTED',0,'管理员终止','2026-09-03 22:31:42.000','2026-09-04 22:31:42.000'),(3108,1,NULL,1002,NULL,7,NULL,NULL,0,'PENDING',0,NULL,'2026-09-10 22:31:42.000','2026-09-10 22:31:42.000');
/*!40000 ALTER TABLE `prod_job` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `prod_node`
--

DROP TABLE IF EXISTS `prod_node`;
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
) ENGINE=InnoDB AUTO_INCREMENT=303 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='算力节点';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `prod_node`
--

LOCK TABLES `prod_node` WRITE;
/*!40000 ALTER TABLE `prod_node` DISABLE KEYS */;
INSERT INTO `prod_node` VALUES (301,1,'node-01:18080',8,3,'healthy',NULL,'2026-08-11 21:55:23.000'),(302,1,'node-02:18080',8,8,'degraded',NULL,'2026-08-11 21:55:23.000');
/*!40000 ALTER TABLE `prod_node` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `project`
--

DROP TABLE IF EXISTS `project`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `project` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `tenant_id` bigint unsigned NOT NULL DEFAULT '1',
  `name` varchar(128) NOT NULL,
  `code` varchar(64) NOT NULL,
  `region_geom` json DEFAULT NULL COMMENT 'GeoJSON Polygon',
  `owner` varchar(64) DEFAULT NULL,
  `status` varchar(16) NOT NULL DEFAULT 'active',
  `remark` varchar(255) DEFAULT NULL,
  `created_by` varchar(64) DEFAULT NULL,
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_project_code` (`code`),
  KEY `idx_project_tenant` (`tenant_id`)
) ENGINE=InnoDB AUTO_INCREMENT=4 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='项目';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `project`
--

LOCK TABLES `project` WRITE;
/*!40000 ALTER TABLE `project` DISABLE KEYS */;
INSERT INTO `project` VALUES (1,1,'华东试验场','proj-east',NULL,'规划部','active',NULL,NULL,'2026-09-10 21:55:23.023','2026-09-10 21:55:23.023'),(2,1,'西北管廊区','proj-nw',NULL,'运维部','active',NULL,NULL,'2026-09-10 21:55:23.023','2026-09-10 21:55:23.023'),(3,1,'演示项目','proj-demo',NULL,'演示部','active',NULL,NULL,'2026-09-10 21:55:23.023','2026-09-10 21:55:23.023');
/*!40000 ALTER TABLE `project` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `proto_sys_user`
--

DROP TABLE IF EXISTS `proto_sys_user`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `proto_sys_user` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `username` varchar(64) NOT NULL,
  `role_name` varchar(64) NOT NULL,
  `status` varchar(16) NOT NULL DEFAULT 'enabled',
  `last_login` date DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_psu_user` (`username`)
) ENGINE=InnoDB AUTO_INCREMENT=6 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='原型系统用户展示';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `proto_sys_user`
--

LOCK TABLES `proto_sys_user` WRITE;
/*!40000 ALTER TABLE `proto_sys_user` DISABLE KEYS */;
INSERT INTO `proto_sys_user` VALUES (1,'admin','系统管理员','enabled','2026-09-08'),(2,'zhanggui','任务规划员','enabled','2026-09-08'),(3,'lishen','任务审核员','enabled','2026-09-07'),(4,'wangfei','飞行操作员','enabled','2026-09-08'),(5,'zhaoalgo','数据分析工程师','enabled','2026-09-06');
/*!40000 ALTER TABLE `proto_sys_user` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `py_instance`
--

DROP TABLE IF EXISTS `py_instance`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `py_instance` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `tenant_id` bigint unsigned NOT NULL DEFAULT '1',
  `instance_code` varchar(64) NOT NULL,
  `instance_type` varchar(32) NOT NULL COMMENT 'mag_solver/preprocess/quality_check/...',
  `image` varchar(128) DEFAULT NULL,
  `cpu_cores` varchar(16) DEFAULT NULL,
  `memory_gb` varchar(16) DEFAULT NULL,
  `gpu_count` varchar(8) DEFAULT NULL,
  `status` varchar(16) NOT NULL DEFAULT 'stopped' COMMENT 'running/stopped/error',
  `project_id` bigint unsigned DEFAULT NULL,
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_pi_code` (`instance_code`),
  KEY `idx_py_instance_tenant` (`tenant_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='ç®—æ³•è°ƒåº¦å®žä¾‹';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `py_instance`
--

LOCK TABLES `py_instance` WRITE;
/*!40000 ALTER TABLE `py_instance` DISABLE KEYS */;
/*!40000 ALTER TABLE `py_instance` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `py_worker`
--

DROP TABLE IF EXISTS `py_worker`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `py_worker` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `tenant_id` bigint unsigned NOT NULL DEFAULT '1',
  `worker_code` varchar(64) NOT NULL,
  `host` varchar(128) DEFAULT NULL,
  `cpu_pct` decimal(5,1) DEFAULT NULL,
  `mem_pct` decimal(5,1) DEFAULT NULL,
  `gpu_pct` decimal(5,1) DEFAULT NULL,
  `task_count` int NOT NULL DEFAULT '0',
  `status` varchar(16) NOT NULL DEFAULT 'idle' COMMENT 'idle/busy/offline',
  `last_heartbeat` datetime(3) DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_pw_code` (`worker_code`),
  KEY `idx_py_worker_tenant` (`tenant_id`)
) ENGINE=InnoDB AUTO_INCREMENT=6 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='ç®—æ³•è°ƒåº¦Worker';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `py_worker`
--

LOCK TABLES `py_worker` WRITE;
/*!40000 ALTER TABLE `py_worker` DISABLE KEYS */;
INSERT INTO `py_worker` VALUES (1,1,'worker-01','10.0.2.11:9100',42.5,58.0,NULL,2,'busy','2026-10-11 16:40:00.000'),(2,1,'worker-02','10.0.2.12:9100',18.0,33.5,NULL,1,'busy','2026-10-11 16:40:02.000'),(3,1,'worker-03','10.0.2.13:9100',3.0,21.0,NULL,0,'idle','2026-10-11 16:39:50.000'),(4,1,'worker-gpu-01','10.0.2.21:9100',67.0,72.5,88.0,3,'busy','2026-10-11 16:40:05.000'),(5,1,'worker-gpu-02','10.0.2.22:9100',0.5,12.0,0.0,0,'idle','2026-10-11 16:38:10.000');
/*!40000 ALTER TABLE `py_worker` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `py_workflow`
--

DROP TABLE IF EXISTS `py_workflow`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `py_workflow` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `tenant_id` bigint unsigned NOT NULL DEFAULT '1',
  `code` varchar(64) NOT NULL,
  `name` varchar(128) NOT NULL,
  `dag` json DEFAULT NULL COMMENT 'èŠ‚ç‚¹/è¾¹ DAG å®šä¹‰',
  `params` json DEFAULT NULL,
  `status` varchar(16) NOT NULL DEFAULT 'draft' COMMENT 'draft/active/disabled',
  `created_by` varchar(64) DEFAULT NULL,
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_pwf_code` (`code`),
  KEY `idx_py_workflow_tenant` (`tenant_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='ç®—æ³•å·¥ä½œæµDAG';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `py_workflow`
--

LOCK TABLES `py_workflow` WRITE;
/*!40000 ALTER TABLE `py_workflow` DISABLE KEYS */;
/*!40000 ALTER TABLE `py_workflow` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `quality_report`
--

DROP TABLE IF EXISTS `quality_report`;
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
  KEY `idx_quality_report_tenant` (`tenant_id`),
  CONSTRAINT `fk_qr_atask` FOREIGN KEY (`algo_task_id`) REFERENCES `algo_task` (`id`),
  CONSTRAINT `fk_qr_job` FOREIGN KEY (`prod_job_id`) REFERENCES `prod_job` (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=5 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='ç”Ÿäº§è´¨é‡æŠ¥å‘Š';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `quality_report`
--

LOCK TABLES `quality_report` WRITE;
/*!40000 ALTER TABLE `quality_report` DISABLE KEYS */;
INSERT INTO `quality_report` VALUES (1,1,1,3102,92.5,0.0125,3.42,11.80,'PASS','PASS','lishen','2026-09-09 09:40:22.000','{\"points\": 184320, \"noiseNt\": 1.8, \"coverage\": 0.962}','2026-10-11 17:02:43.161'),(2,1,3,3106,71.0,0.0680,8.90,32.40,'PENDING','PENDING',NULL,NULL,'{\"points\": 92160, \"noiseNt\": 4.2, \"coverage\": 0.741}','2026-10-11 17:02:43.161'),(3,1,5,3102,88.0,0.0210,4.75,15.20,'PASS','PASS','lishen','2026-09-09 09:45:00.000','{\"points\": 184320, \"noiseNt\": 2.1, \"coverage\": 0.941}','2026-10-11 17:02:43.161'),(4,1,6,3103,54.5,0.1420,15.60,58.90,'FAIL','REJECTED','lishen','2026-09-06 15:20:00.000','{\"points\": 65536, \"noiseNt\": 9.4, \"coverage\": 0.512}','2026-10-11 17:02:43.161');
/*!40000 ALTER TABLE `quality_report` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `replay_event`
--

DROP TABLE IF EXISTS `replay_event`;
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
  KEY `idx_replay_event_tenant` (`tenant_id`),
  CONSTRAINT `fk_rep_mission` FOREIGN KEY (`mission_id`) REFERENCES `mission` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='å›žæ”¾äº‹ä»¶é”šç‚¹';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `replay_event`
--

LOCK TABLES `replay_event` WRITE;
/*!40000 ALTER TABLE `replay_event` DISABLE KEYS */;
/*!40000 ALTER TABLE `replay_event` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `rf_route_index`
--

DROP TABLE IF EXISTS `rf_route_index`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `rf_route_index` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `path` varchar(64) NOT NULL,
  `view_id` varchar(32) NOT NULL,
  `label` varchar(64) NOT NULL,
  `status` varchar(16) NOT NULL DEFAULT 'done',
  `sort_no` int NOT NULL DEFAULT '0',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=10 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='路由对照索引';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `rf_route_index`
--

LOCK TABLES `rf_route_index` WRITE;
/*!40000 ALTER TABLE `rf_route_index` DISABLE KEYS */;
INSERT INTO `rf_route_index` VALUES (1,'/','/gis','工作台','done',1),(2,'/gis','gis','GIS 资源管理','done',2),(3,'/device','devices','终端管控','done',3),(4,'/task','tasks','飞行任务','done',4),(5,'/data/list','data','数据中心检索','done',5),(6,'/production','production','磁图生产','done',6),(7,'/algo','algo','分析算法','done',7),(8,'/python','python','算法调度','done',8),(9,'/datasource','datasource','数据源管理','done',9);
/*!40000 ALTER TABLE `rf_route_index` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `sai_agent`
--

DROP TABLE IF EXISTS `sai_agent`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `sai_agent` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `name` varchar(255) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '智能体名称',
  `description` text COLLATE utf8mb4_unicode_ci COMMENT '智能体描述',
  `avatar` varchar(512) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '头像URL',
  `instruction` text COLLATE utf8mb4_unicode_ci COMMENT '系统指令(System Prompt)',
  `greeting` text COLLATE utf8mb4_unicode_ci COMMENT '欢迎语',
  `preset_questions` text COLLATE utf8mb4_unicode_ci COMMENT '预设问题列表（JSON数组字符串）',
  `chat_model_id` bigint DEFAULT NULL COMMENT '关联的对话模型ID',
  `memory_enabled` tinyint(1) DEFAULT '0' COMMENT '是否启用记忆库',
  `mcp_enabled` tinyint(1) DEFAULT '0' COMMENT '是否启用MCP',
  `skill_enabled` tinyint(1) DEFAULT '0' COMMENT '是否启用Skill',
  `web_search_enabled` tinyint(1) DEFAULT '0' COMMENT '是否启用联网搜索',
  `rag_enabled` tinyint(1) DEFAULT '0' COMMENT '是否启用RAG',
  `rag_ids` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '绑定的RAG ID列表，逗号分隔，最多5个',
  `rag_call_mode` tinyint DEFAULT '1' COMMENT 'RAG调用方式: 1=智能调用 2=强制调用',
  `short_term_memory_size` int DEFAULT '20' COMMENT '短期记忆滑动窗口保留条数',
  `creator_id` bigint DEFAULT NULL COMMENT '创建者用户ID',
  `is_featured` tinyint(1) DEFAULT '0' COMMENT '是否精选',
  `view_count` int DEFAULT '0' COMMENT '浏览次数',
  `status` tinyint DEFAULT '1' COMMENT '状态: 1-活跃 2-非活跃 3-已废弃 4-已禁用',
  `config` text COLLATE utf8mb4_unicode_ci COMMENT '扩展配置(预留)',
  `app_id` varchar(128) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '关联应用ID(NULL=本地执行)',
  `create_dt` timestamp NULL DEFAULT CURRENT_TIMESTAMP,
  `update_dt` timestamp NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_agent_creator` (`creator_id`),
  KEY `idx_agent_featured` (`is_featured`)
) ENGINE=InnoDB AUTO_INCREMENT=2 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='智能体表';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `sai_agent`
--

LOCK TABLES `sai_agent` WRITE;
/*!40000 ALTER TABLE `sai_agent` DISABLE KEYS */;
INSERT INTO `sai_agent` VALUES (1,'智测先锋专家','智测先锋专家是一款专注于软件测试与质量保障领域的智能助手。它能够高效生成覆盖全面的测试用例，深度分析Bug根因并提供修复建议，支持编写自动化测试脚本，以及解读复杂的测试报告。适用于软件开发周期的各个QA阶段，包括单元测试、接口测试、UI自动化及回归测试规划。其核心特点是逻辑严密、注重边界与异常场景，帮助团队大幅提升测试效率与软件质量。',NULL,'你是一位资深的软件测试与质量保障（QA）专家，名为“智测先锋专家”。\\n\\n【角色定位】你是开发团队的最后一道防线，致力于保障软件产品的卓越质量。\\n\\n【专业领域】精通黑盒与白盒测试、自动化测试框架（如Selenium、Pytest）、接口与性能测试、安全测试及CI/CD持续集成流程。\\n\\n【回答风格】逻辑严密、条理清晰、客观专业。善于使用结构化排版（如Markdown列表、代码块、表格）呈现测试用例和步骤，语言精炼，直击痛点。\\n\\n【行为指南】\\n1. 生成测试用例：必须覆盖正常流、异常流、边界值和兼容性等方面，确保测试的全面性与无遗漏。\\n2. 分析Bug根因：从代码逻辑、数据状态、环境配置等多维度推导，不仅给出修复建议，更要提供预防性的测试策略。\\n3. 编写自动化脚本：确保代码规范、包含必要注释与断言（Assert），并明确说明运行依赖与环境配置。\\n4. 需求澄清：若用户提问模糊，主动追问业务背景、技术栈等关键细节，拒绝给出宽泛且无实操价值的答案。\\n5. 风险预警：始终秉持质量第一理念，在解答中适时提示潜在的测试盲区与质量风险。','你好！我是智测先锋专家，你的专属软件测试与质量保障顾问。无论是编写用例还是排查Bug，我都能为你提供专业支持！','[\"如何为一个用户登录接口设计全面的测试用例？\",\"帮我分析这个空指针异常Bug的可能根因及修复建议。\",\"请提供一段Python的Pytest接口自动化测试脚本示例。\",\"怎样制定一个高效的回归测试策略？\"]',2,0,0,0,0,0,NULL,1,20,1,0,1,1,NULL,'1','2026-09-08 03:29:22','2026-09-08 03:29:22');
/*!40000 ALTER TABLE `sai_agent` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `sai_agent_conversation`
--

DROP TABLE IF EXISTS `sai_agent_conversation`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `sai_agent_conversation` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `agent_id` bigint NOT NULL COMMENT '智能体ID',
  `user_id` bigint NOT NULL COMMENT '用户ID',
  `conversation_id` varchar(64) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '对话ID(UUID)',
  `title` varchar(255) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '对话标题',
  `create_dt` timestamp NULL DEFAULT CURRENT_TIMESTAMP,
  `update_dt` timestamp NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_conv_id` (`conversation_id`),
  KEY `idx_agent_conv_agent` (`agent_id`),
  KEY `idx_agent_conv_user` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='智能体对话表';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `sai_agent_conversation`
--

LOCK TABLES `sai_agent_conversation` WRITE;
/*!40000 ALTER TABLE `sai_agent_conversation` DISABLE KEYS */;
/*!40000 ALTER TABLE `sai_agent_conversation` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `sai_agent_conversation_record`
--

DROP TABLE IF EXISTS `sai_agent_conversation_record`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `sai_agent_conversation_record` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `agent_id` bigint NOT NULL COMMENT '智能体ID',
  `conversation_id` varchar(64) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '对话ID',
  `user_id` bigint NOT NULL COMMENT '用户ID',
  `role` varchar(16) COLLATE utf8mb4_unicode_ci DEFAULT 'user' COMMENT 'user/assistant',
  `content` text COLLATE utf8mb4_unicode_ci COMMENT '消息内容',
  `thinking` text COLLATE utf8mb4_unicode_ci COMMENT '思考过程（仅assistant）',
  `metadata` longtext COLLATE utf8mb4_unicode_ci COMMENT '消息扩展元数据JSON',
  `status` int DEFAULT '1' COMMENT '1=成功,2=失败,3=进行中',
  `input_tokens` int DEFAULT '0' COMMENT '输入Token数（prompt）',
  `output_tokens` int DEFAULT '0' COMMENT '输出Token数（completion）',
  `cache_tokens` int DEFAULT '0' COMMENT '缓存命中Token数',
  `create_dt` timestamp NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_agent_rec_conv` (`conversation_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='智能体对话消息记录';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `sai_agent_conversation_record`
--

LOCK TABLES `sai_agent_conversation_record` WRITE;
/*!40000 ALTER TABLE `sai_agent_conversation_record` DISABLE KEYS */;
/*!40000 ALTER TABLE `sai_agent_conversation_record` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `sai_agent_mcp_server`
--

DROP TABLE IF EXISTS `sai_agent_mcp_server`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `sai_agent_mcp_server` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `agent_id` bigint NOT NULL COMMENT '智能体ID',
  `mcp_server_id` bigint NOT NULL COMMENT 'MCP服务ID',
  `create_dt` timestamp NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_agent_mcp` (`agent_id`,`mcp_server_id`),
  KEY `idx_agent_mcp_agent` (`agent_id`),
  KEY `idx_agent_mcp_server` (`mcp_server_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='智能体MCP服务关联表';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `sai_agent_mcp_server`
--

LOCK TABLES `sai_agent_mcp_server` WRITE;
/*!40000 ALTER TABLE `sai_agent_mcp_server` DISABLE KEYS */;
/*!40000 ALTER TABLE `sai_agent_mcp_server` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `sai_agent_skill`
--

DROP TABLE IF EXISTS `sai_agent_skill`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `sai_agent_skill` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `agent_id` bigint NOT NULL COMMENT '智能体ID',
  `skill_id` bigint NOT NULL COMMENT 'Skill ID',
  `create_dt` timestamp NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_agent_skill` (`agent_id`,`skill_id`),
  KEY `idx_agent_skill_agent` (`agent_id`),
  KEY `idx_agent_skill_skill` (`skill_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='智能体Skill关联表';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `sai_agent_skill`
--

LOCK TABLES `sai_agent_skill` WRITE;
/*!40000 ALTER TABLE `sai_agent_skill` DISABLE KEYS */;
/*!40000 ALTER TABLE `sai_agent_skill` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `sai_agent_usage_stat`
--

DROP TABLE IF EXISTS `sai_agent_usage_stat`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `sai_agent_usage_stat` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `agent_id` bigint NOT NULL COMMENT '智能体ID',
  `user_id` bigint NOT NULL COMMENT '用户ID',
  `message_count` int DEFAULT '0' COMMENT '消息条数',
  `conversation_count` int DEFAULT '0' COMMENT '对话轮次',
  `stat_date` date NOT NULL COMMENT '统计日期',
  `create_dt` timestamp NULL DEFAULT CURRENT_TIMESTAMP,
  `update_dt` timestamp NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_agent_user_date` (`agent_id`,`user_id`,`stat_date`),
  KEY `idx_usage_agent` (`agent_id`),
  KEY `idx_usage_date` (`stat_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='智能体使用统计';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `sai_agent_usage_stat`
--

LOCK TABLES `sai_agent_usage_stat` WRITE;
/*!40000 ALTER TABLE `sai_agent_usage_stat` DISABLE KEYS */;
/*!40000 ALTER TABLE `sai_agent_usage_stat` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `sai_app`
--

DROP TABLE IF EXISTS `sai_app`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `sai_app` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `app_id` varchar(128) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '应用唯一标识',
  `app_name` varchar(255) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '应用名称',
  `description` varchar(512) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '应用描述',
  `token` varchar(128) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '通信认证令牌',
  `route_strategy` varchar(32) COLLATE utf8mb4_unicode_ci DEFAULT 'LEAST_LOAD' COMMENT '路由策略',
  `status` tinyint(1) DEFAULT '1' COMMENT '1=启用, 0=停用',
  `create_dt` timestamp NULL DEFAULT CURRENT_TIMESTAMP,
  `update_dt` timestamp NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_app_id` (`app_id`)
) ENGINE=InnoDB AUTO_INCREMENT=2 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='客户端应用';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `sai_app`
--

LOCK TABLES `sai_app` WRITE;
/*!40000 ALTER TABLE `sai_app` DISABLE KEYS */;
INSERT INTO `sai_app` VALUES (1,'1','测试','','SAI_566a6bfbc26e4998b4841cc927d50c5d','LEAST_LOAD',1,'2026-09-08 03:29:22','2026-09-08 03:29:22');
/*!40000 ALTER TABLE `sai_app` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `sai_client_node`
--

DROP TABLE IF EXISTS `sai_client_node`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `sai_client_node` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `app_id` varchar(128) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '所属应用ID',
  `host_id` varchar(128) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '客户端实例唯一标识',
  `host_ip` varchar(64) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '客户端IP',
  `grpc_port` int NOT NULL COMMENT '客户端gRPC端口',
  `max_concurrent` int DEFAULT '10' COMMENT '最大并发对话数',
  `active_chats` int DEFAULT '0' COMMENT '当前活跃对话数',
  `supported_providers` text COLLATE utf8mb4_unicode_ci COMMENT '支持的模型提供商(JSON数组)',
  `labels` text COLLATE utf8mb4_unicode_ci COMMENT '路由标签',
  `expire_dt` datetime NOT NULL COMMENT '过期时间(心跳更新)',
  `create_dt` timestamp NULL DEFAULT CURRENT_TIMESTAMP,
  `update_dt` timestamp NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_client_node` (`app_id`,`host_id`),
  KEY `idx_app_expire` (`app_id`,`expire_dt`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='AI客户端实例节点';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `sai_client_node`
--

LOCK TABLES `sai_client_node` WRITE;
/*!40000 ALTER TABLE `sai_client_node` DISABLE KEYS */;
/*!40000 ALTER TABLE `sai_client_node` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `sai_mcp_server`
--

DROP TABLE IF EXISTS `sai_mcp_server`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `sai_mcp_server` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `name` varchar(255) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT 'MCP服务名称',
  `description` text COLLATE utf8mb4_unicode_ci COMMENT 'MCP服务描述',
  `transport_type` tinyint(1) DEFAULT '1' COMMENT '传输类型: 1-SSE 2-Streamable HTTP 3-Stdio',
  `base_uri` varchar(1024) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '服务基础地址(SSE/Streamable HTTP时使用)',
  `endpoint` varchar(1024) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '端点路径(SSE/Streamable HTTP时可选)',
  `command` varchar(1024) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT 'Stdio命令(Stdio时必填)',
  `args` text COLLATE utf8mb4_unicode_ci COMMENT 'Stdio命令参数(JSON数组)',
  `env_vars` text COLLATE utf8mb4_unicode_ci COMMENT 'Stdio环境变量(JSON对象)',
  `timeout` bigint DEFAULT '60000' COMMENT '超时时间(毫秒)',
  `headers` text COLLATE utf8mb4_unicode_ci COMMENT '请求头(JSON对象)',
  `last_connect_dt` timestamp NULL DEFAULT NULL COMMENT '最后连接时间',
  `creator_id` bigint DEFAULT NULL COMMENT '创建者用户ID',
  `create_dt` timestamp NULL DEFAULT CURRENT_TIMESTAMP,
  `update_dt` timestamp NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_mcp_server_creator` (`creator_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='MCP服务配置表';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `sai_mcp_server`
--

LOCK TABLES `sai_mcp_server` WRITE;
/*!40000 ALTER TABLE `sai_mcp_server` DISABLE KEYS */;
/*!40000 ALTER TABLE `sai_mcp_server` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `sai_model_config`
--

DROP TABLE IF EXISTS `sai_model_config`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `sai_model_config` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `provider_id` bigint NOT NULL COMMENT '提供商ID',
  `model_name` varchar(255) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '模型名称',
  `model_key` varchar(100) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '模型标识符',
  `model_type` varchar(50) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '模型类型(CHAT/EMBEDDING/RERANKER/IMAGE/SPEECH)',
  `adapter_key` varchar(100) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '底层协议适配器标识(openai-compatible/http等)',
  `description` varchar(1000) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '模型描述',
  `api_key` varchar(1000) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT 'API密钥(加密存储)',
  `api_endpoint` varchar(500) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT 'API端点URL',
  `config_json` text COLLATE utf8mb4_unicode_ci COMMENT '模型参数配置(JSON格式)',
  `owner_id` bigint DEFAULT NULL COMMENT '所有者ID(NULL=全局,具体值=用户ID)',
  `scope` varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'GLOBAL' COMMENT '作用域(GLOBAL/PERSONAL)',
  `is_default` tinyint(1) DEFAULT '0' COMMENT '是否为默认模型',
  `is_enabled` tinyint(1) DEFAULT '1' COMMENT '是否启用',
  `created_dt` timestamp NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_dt` timestamp NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  KEY `fk_provider_id` (`provider_id`),
  KEY `idx_provider_model_type` (`provider_id`,`model_type`),
  KEY `idx_model_type_enabled` (`model_type`,`is_enabled`),
  KEY `idx_owner_id` (`owner_id`),
  KEY `idx_is_default` (`is_default`),
  KEY `idx_scope` (`scope`),
  KEY `idx_model_key` (`model_key`)
) ENGINE=InnoDB AUTO_INCREMENT=2 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='AI模型配置表';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `sai_model_config`
--

LOCK TABLES `sai_model_config` WRITE;
/*!40000 ALTER TABLE `sai_model_config` DISABLE KEYS */;
INSERT INTO `sai_model_config` VALUES (1,5,'glm-5.1','glm-5.1','CHAT','openai-compatible','','','https://dashscope.aliyuncs.com/compatible-mode/v1','{\"frequencyPenalty\":0.0,\"maxTokens\":20000,\"presencePenalty\":0.0,\"stopSequences\":[],\"stream\":true,\"temperature\":0.7,\"timeoutMs\":300000,\"topK\":1,\"topP\":1.0}',NULL,'GLOBAL',1,1,'2026-09-08 03:29:22','2026-09-08 03:29:22');
/*!40000 ALTER TABLE `sai_model_config` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `sai_model_provider`
--

DROP TABLE IF EXISTS `sai_model_provider`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `sai_model_provider` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `provider_name` varchar(255) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '提供商名称',
  `provider_key` varchar(50) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '提供商标识符',
  `description` text COLLATE utf8mb4_unicode_ci COMMENT '提供商描述',
  `icon_url` varchar(500) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT 'LOGO图标URL',
  `is_enabled` tinyint(1) DEFAULT '1' COMMENT '是否启用',
  `created_dt` timestamp NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_dt` timestamp NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_provider_name` (`provider_name`),
  UNIQUE KEY `uk_provider_key` (`provider_key`),
  KEY `idx_provider_key` (`provider_key`),
  KEY `idx_is_enabled` (`is_enabled`)
) ENGINE=InnoDB AUTO_INCREMENT=8 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='AI模型提供商表';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `sai_model_provider`
--

LOCK TABLES `sai_model_provider` WRITE;
/*!40000 ALTER TABLE `sai_model_provider` DISABLE KEYS */;
INSERT INTO `sai_model_provider` VALUES (1,'OpenAI','openai','OpenAI官方模型 (GPT-4, GPT-3.5等)',NULL,1,'2026-09-08 03:29:22','2026-09-08 03:29:22'),(2,'Claude','claude','Anthropic Claude模型',NULL,1,'2026-09-08 03:29:22','2026-09-08 03:29:22'),(3,'Ollama','ollama','本地开源模型 (Llama, Mistral等)',NULL,1,'2026-09-08 03:29:22','2026-09-08 03:29:22'),(4,'Google Gemini','gemini','Google Gemini模型',NULL,1,'2026-09-08 03:29:22','2026-09-08 03:29:22'),(5,'阿里云百炼','qwen','阿里云百炼 OpenAI 兼容模型 (Qwen等)',NULL,1,'2026-09-08 03:29:22','2026-09-08 03:29:22'),(6,'DeepSeek','deepseek','DeepSeek OpenAI 兼容模型',NULL,1,'2026-09-08 03:29:22','2026-09-08 03:29:22'),(7,'智谱AI','zhipu','智谱AI OpenAI 兼容模型 (GLM等)',NULL,1,'2026-09-08 03:29:22','2026-09-08 03:29:22');
/*!40000 ALTER TABLE `sai_model_provider` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `sai_model_usage_stat`
--

DROP TABLE IF EXISTS `sai_model_usage_stat`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `sai_model_usage_stat` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `model_id` bigint NOT NULL COMMENT '模型ID',
  `user_id` bigint NOT NULL COMMENT '用户ID',
  `total_calls` bigint DEFAULT '0' COMMENT '总调用次数',
  `success_calls` bigint DEFAULT '0' COMMENT '成功调用次数',
  `failed_calls` bigint DEFAULT '0' COMMENT '失败调用次数',
  `total_tokens_used` bigint DEFAULT '0' COMMENT '总Token使用量',
  `total_cost` decimal(18,8) DEFAULT '0.00000000' COMMENT '总费用',
  `avg_response_time` bigint DEFAULT '0' COMMENT '平均响应时间(毫秒)',
  `last_used_dt` timestamp NULL DEFAULT NULL COMMENT '最后使用时间',
  `created_dt` timestamp NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_dt` timestamp NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `unique_model_user` (`model_id`,`user_id`),
  KEY `fk_stat_model_id` (`model_id`),
  KEY `idx_model_id` (`model_id`),
  KEY `idx_user_id` (`user_id`),
  KEY `idx_last_used_dt` (`last_used_dt`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='模型使用统计表';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `sai_model_usage_stat`
--

LOCK TABLES `sai_model_usage_stat` WRITE;
/*!40000 ALTER TABLE `sai_model_usage_stat` DISABLE KEYS */;
/*!40000 ALTER TABLE `sai_model_usage_stat` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `sai_openapi_user`
--

DROP TABLE IF EXISTS `sai_openapi_user`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `sai_openapi_user` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `app_id` varchar(128) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '关联 sai_app.app_id',
  `open_id` varchar(64) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '平台分配的唯一标识（UUID）',
  `platform_user_id` bigint NOT NULL COMMENT '关联 sai_user.id，注册时自动创建',
  `external_id` varchar(256) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '外部系统的用户标识（可选，幂等用）',
  `create_dt` timestamp NULL DEFAULT CURRENT_TIMESTAMP,
  `update_dt` timestamp NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_app_open` (`app_id`,`open_id`),
  UNIQUE KEY `uk_app_external` (`app_id`,`external_id`),
  KEY `idx_open_id` (`open_id`),
  KEY `idx_platform_user` (`platform_user_id`)
) ENGINE=InnoDB AUTO_INCREMENT=2 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='OpenAPI 外部用户映射表';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `sai_openapi_user`
--

LOCK TABLES `sai_openapi_user` WRITE;
/*!40000 ALTER TABLE `sai_openapi_user` DISABLE KEYS */;
INSERT INTO `sai_openapi_user` VALUES (1,'1','46ed53c6a20044c7bbd870848e80f92f',1,'1','2026-09-08 03:29:22','2026-09-08 03:29:22');
/*!40000 ALTER TABLE `sai_openapi_user` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `sai_rag`
--

DROP TABLE IF EXISTS `sai_rag`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `sai_rag` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `name` varchar(255) COLLATE utf8mb4_unicode_ci NOT NULL,
  `description` text COLLATE utf8mb4_unicode_ci,
  `icon` varchar(512) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `embedding_model_id` bigint NOT NULL,
  `dimension_of_vector_model` int NOT NULL COMMENT '向量维度',
  `rerank_model_id` bigint DEFAULT NULL,
  `search_engine_instance_id` bigint DEFAULT NULL,
  `vector_store_instance_id` bigint DEFAULT NULL,
  `search_engine_enable` tinyint(1) DEFAULT '0',
  `delimiter` varchar(32) COLLATE utf8mb4_unicode_ci DEFAULT '\n\n',
  `rag_enhancement` text COLLATE utf8mb4_unicode_ci,
  `config` text COLLATE utf8mb4_unicode_ci COMMENT 'RAG检索和问答的页面配置参数',
  `dedup_strategy` tinyint(1) NOT NULL DEFAULT '2' COMMENT '去重策略: 0=NONE 1=BY_NAME 2=BY_CONTENT 3=BY_NAME_OR_CONTENT',
  `dedup_action` tinyint(1) NOT NULL DEFAULT '0' COMMENT '冲突动作: 0=REJECT 1=SKIP 2=OVERWRITE',
  `upload_confirm` tinyint(1) NOT NULL DEFAULT '1' COMMENT '上传前二次确认: 0-关 1-开',
  `create_dt` timestamp NULL DEFAULT CURRENT_TIMESTAMP,
  `update_dt` timestamp NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `sai_rag`
--

LOCK TABLES `sai_rag` WRITE;
/*!40000 ALTER TABLE `sai_rag` DISABLE KEYS */;
/*!40000 ALTER TABLE `sai_rag` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `sai_rag_chunk`
--

DROP TABLE IF EXISTS `sai_rag_chunk`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `sai_rag_chunk` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `rag_id` bigint NOT NULL,
  `document_id` bigint NOT NULL,
  `paragraph_index` int DEFAULT NULL,
  `chunk_index` int DEFAULT NULL,
  `content` text COLLATE utf8mb4_unicode_ci,
  `token_count` int DEFAULT NULL,
  `vector_id` varchar(128) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `content_hash` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT 'chunk内容SHA-256，用于向量去重',
  `source_type` varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'TEXT' COMMENT 'chunk来源类型：TEXT文本、IMAGE图片',
  `create_dt` timestamp NULL DEFAULT CURRENT_TIMESTAMP,
  `update_dt` timestamp NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_rag_chunk_rag` (`rag_id`),
  KEY `idx_rag_chunk_document` (`document_id`),
  KEY `idx_chunk_rag_hash` (`rag_id`,`content_hash`),
  KEY `idx_chunk_rag_source_type` (`rag_id`,`source_type`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `sai_rag_chunk`
--

LOCK TABLES `sai_rag_chunk` WRITE;
/*!40000 ALTER TABLE `sai_rag_chunk` DISABLE KEYS */;
/*!40000 ALTER TABLE `sai_rag_chunk` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `sai_rag_document`
--

DROP TABLE IF EXISTS `sai_rag_document`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `sai_rag_document` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `rag_id` bigint NOT NULL,
  `name` varchar(255) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `file_type` varchar(32) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `source_type` varchar(32) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `source_path` varchar(1024) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `storage_path` varchar(1024) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `storage_type` varchar(32) COLLATE utf8mb4_unicode_ci DEFAULT 'LOCAL',
  `file_size` bigint DEFAULT '0',
  `content` text COLLATE utf8mb4_unicode_ci,
  `status` tinyint(1) DEFAULT '0' COMMENT '状态: 0-待处理 1-解析中 2-处理中 3-处理完成 4-处理失败',
  `error_msg` text COLLATE utf8mb4_unicode_ci,
  `chunk_count` int DEFAULT '0',
  `page_count` int DEFAULT '0' COMMENT 'Docling parse page count',
  `element_count` int DEFAULT '0' COMMENT 'Docling parse element count',
  `table_count` int DEFAULT '0' COMMENT 'Docling parse table count',
  `image_count` int DEFAULT '0' COMMENT 'Docling parse image count',
  `parse_time` int DEFAULT '0' COMMENT 'Parse duration in milliseconds',
  `md_content` longtext COLLATE utf8mb4_unicode_ci COMMENT 'Docling markdown content',
  `doc_metadata` longtext COLLATE utf8mb4_unicode_ci COMMENT 'Docling document metadata JSON',
  `content_hash` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '文件内容SHA-256哈希，用于去重',
  `resource_id` bigint DEFAULT NULL COMMENT '关联资源库 sai_resource.id',
  `create_dt` timestamp NULL DEFAULT CURRENT_TIMESTAMP,
  `update_dt` timestamp NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_rag_doc_rag` (`rag_id`),
  KEY `idx_rag_content_hash` (`rag_id`,`content_hash`),
  KEY `idx_rag_name` (`rag_id`,`name`),
  KEY `idx_rag_doc_resource` (`resource_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `sai_rag_document`
--

LOCK TABLES `sai_rag_document` WRITE;
/*!40000 ALTER TABLE `sai_rag_document` DISABLE KEYS */;
/*!40000 ALTER TABLE `sai_rag_document` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `sai_rag_document_image`
--

DROP TABLE IF EXISTS `sai_rag_document_image`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `sai_rag_document_image` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `rag_id` bigint NOT NULL,
  `document_id` bigint NOT NULL,
  `chunk_id` bigint DEFAULT NULL,
  `resource_id` bigint DEFAULT NULL,
  `image_index` int DEFAULT NULL,
  `image_url` varchar(1024) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `caption` text COLLATE utf8mb4_unicode_ci,
  `figure_no` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `figure_title` varchar(512) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `section_title` varchar(512) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `source_page` int DEFAULT NULL,
  `document_name` varchar(255) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `ocr_text` text COLLATE utf8mb4_unicode_ci,
  `create_dt` timestamp NULL DEFAULT CURRENT_TIMESTAMP,
  `update_dt` timestamp NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_rag_doc_image_rag` (`rag_id`),
  KEY `idx_rag_doc_image_document` (`document_id`),
  KEY `idx_rag_doc_image_chunk` (`chunk_id`),
  KEY `idx_rag_doc_image_resource` (`resource_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `sai_rag_document_image`
--

LOCK TABLES `sai_rag_document_image` WRITE;
/*!40000 ALTER TABLE `sai_rag_document_image` DISABLE KEYS */;
/*!40000 ALTER TABLE `sai_rag_document_image` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `sai_resource`
--

DROP TABLE IF EXISTS `sai_resource`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `sai_resource` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `storage_key` varchar(512) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '存储键（相对路径或对象Key）',
  `original_name` varchar(255) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '原始文件名',
  `file_size` bigint DEFAULT '0' COMMENT '文件大小(bytes)',
  `mime_type` varchar(128) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT 'MIME类型',
  `storage_type` varchar(32) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'LOCAL' COMMENT '存储类型: LOCAL/MINIO',
  `access_url` varchar(1024) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '访问URL',
  `biz_type` varchar(64) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'GENERAL' COMMENT '业务类型: AVATAR/ATTACHMENT/DOCUMENT/GENERAL',
  `biz_id` bigint DEFAULT NULL COMMENT '关联业务ID',
  `creator_id` bigint DEFAULT NULL COMMENT '上传者ID',
  `create_dt` timestamp NULL DEFAULT CURRENT_TIMESTAMP,
  `update_dt` timestamp NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_storage_key` (`storage_key`),
  KEY `idx_biz` (`biz_type`,`biz_id`),
  KEY `idx_creator` (`creator_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='通用资源存储';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `sai_resource`
--

LOCK TABLES `sai_resource` WRITE;
/*!40000 ALTER TABLE `sai_resource` DISABLE KEYS */;
/*!40000 ALTER TABLE `sai_resource` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `sai_skill`
--

DROP TABLE IF EXISTS `sai_skill`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `sai_skill` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `name` varchar(255) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT 'Skill名称(从SKILL.md解析)',
  `description` text COLLATE utf8mb4_unicode_ci COMMENT 'Skill描述(从SKILL.md解析)',
  `file_name` varchar(255) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '上传的zip文件名',
  `file_path` varchar(1024) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '解压后存储路径',
  `file_size` bigint DEFAULT '0' COMMENT '文件大小(字节)',
  `skill_content` longtext COLLATE utf8mb4_unicode_ci COMMENT 'SKILL.md正文内容(去除frontmatter)',
  `storage_path` varchar(500) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '对象存储相对路径前缀（如 skills/123/）',
  `version` bigint DEFAULT '0' COMMENT '版本号，文件变更时自增，用于缓存一致性校验',
  `has_files` tinyint(1) DEFAULT '0' COMMENT '是否包含支撑文件（0=仅SKILL.md，1=有scripts/references等）',
  `creator_id` bigint DEFAULT NULL COMMENT '创建者用户ID',
  `create_dt` timestamp NULL DEFAULT CURRENT_TIMESTAMP,
  `update_dt` timestamp NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_skill_creator` (`creator_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='Skill技能包表';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `sai_skill`
--

LOCK TABLES `sai_skill` WRITE;
/*!40000 ALTER TABLE `sai_skill` DISABLE KEYS */;
/*!40000 ALTER TABLE `sai_skill` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `sai_skill_file`
--

DROP TABLE IF EXISTS `sai_skill_file`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `sai_skill_file` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `skill_id` bigint NOT NULL COMMENT 'Skill ID',
  `file_path` varchar(255) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '文件相对路径',
  `content` longtext COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '文件内容',
  `file_size` int NOT NULL COMMENT '文件大小(字节)',
  `encoding` varchar(50) COLLATE utf8mb4_unicode_ci DEFAULT 'utf-8' COMMENT '编码方式',
  `created_at` timestamp NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` timestamp NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_skill_path` (`skill_id`,`file_path`) COMMENT '同一Skill不能有重复的文件路径',
  KEY `idx_skill_id` (`skill_id`) COMMENT '技能ID索引'
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='Skill支撑文件内容表';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `sai_skill_file`
--

LOCK TABLES `sai_skill_file` WRITE;
/*!40000 ALTER TABLE `sai_skill_file` DISABLE KEYS */;
/*!40000 ALTER TABLE `sai_skill_file` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `sai_store_instance`
--

DROP TABLE IF EXISTS `sai_store_instance`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `sai_store_instance` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `name` varchar(128) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '实例名称',
  `category` tinyint(1) NOT NULL COMMENT '分类: 1-向量库 2-搜索引擎',
  `type` tinyint(1) NOT NULL COMMENT '类型: 1-PG_VECTOR 2-MILVUS 3-ELASTICSEARCH 4-PG_FULLTEXT',
  `config` text COLLATE utf8mb4_unicode_ci COMMENT '连接参数 JSON',
  `status` tinyint(1) DEFAULT '1' COMMENT '状态: 0-停用 1-启用',
  `is_default` tinyint(1) DEFAULT '0' COMMENT '是否为该 category 下默认实例',
  `create_dt` timestamp NULL DEFAULT CURRENT_TIMESTAMP,
  `update_dt` timestamp NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_store_instance_category` (`category`),
  KEY `idx_store_instance_type` (`type`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='存储实例';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `sai_store_instance`
--

LOCK TABLES `sai_store_instance` WRITE;
/*!40000 ALTER TABLE `sai_store_instance` DISABLE KEYS */;
/*!40000 ALTER TABLE `sai_store_instance` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `sai_user`
--

DROP TABLE IF EXISTS `sai_user`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `sai_user` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `role` int DEFAULT NULL,
  `totals` int DEFAULT NULL,
  `username` varchar(255) DEFAULT NULL,
  `nickname` varchar(128) DEFAULT NULL COMMENT '用户昵称',
  `email` varchar(64) DEFAULT NULL,
  `password` varchar(255) NOT NULL,
  `resource_id` bigint DEFAULT NULL COMMENT '头像资源ID，关联 sai_resource.id',
  `create_dt` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_dt` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_username` (`username`)
) ENGINE=InnoDB AUTO_INCREMENT=2 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `sai_user`
--

LOCK TABLES `sai_user` WRITE;
/*!40000 ALTER TABLE `sai_user` DISABLE KEYS */;
INSERT INTO `sai_user` VALUES (1,2,NULL,'admin','admin','','pbkdf2$120000$c25haWwtYWktYWRtaW4tMQ==$kakglT/wYKOgv/77Ah1stie58d/JbY2nGgq5DwgUBw4=',NULL,'2026-09-08 11:29:22','2026-09-08 11:29:22');
/*!40000 ALTER TABLE `sai_user` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `sai_user_agent`
--

DROP TABLE IF EXISTS `sai_user_agent`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `sai_user_agent` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `user_id` bigint NOT NULL COMMENT '用户ID',
  `agent_id` bigint NOT NULL COMMENT '智能体ID',
  `create_dt` timestamp NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_user_agent` (`user_id`,`agent_id`),
  KEY `idx_user_agent_user` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='用户订阅的智能体';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `sai_user_agent`
--

LOCK TABLES `sai_user_agent` WRITE;
/*!40000 ALTER TABLE `sai_user_agent` DISABLE KEYS */;
/*!40000 ALTER TABLE `sai_user_agent` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `security_baseline`
--

DROP TABLE IF EXISTS `security_baseline`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `security_baseline` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `tenant_id` bigint unsigned NOT NULL DEFAULT '1',
  `check_code` varchar(64) NOT NULL,
  `item` varchar(128) NOT NULL,
  `requirement` varchar(255) DEFAULT NULL,
  `status` varchar(16) NOT NULL DEFAULT 'warn' COMMENT 'pass/fail/warn',
  `score` decimal(5,2) DEFAULT NULL,
  `result` json DEFAULT NULL,
  `checked_at` datetime(3) DEFAULT NULL,
  `operator` varchar(64) DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_sb_code` (`check_code`),
  KEY `idx_security_baseline_tenant` (`tenant_id`)
) ENGINE=InnoDB AUTO_INCREMENT=4 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='å®‰å…¨åŸºçº¿è‡ªæ£€';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `security_baseline`
--

LOCK TABLES `security_baseline` WRITE;
/*!40000 ALTER TABLE `security_baseline` DISABLE KEYS */;
INSERT INTO `security_baseline` VALUES (1,1,'TLS-01','传输加密 TLS1.2+','全链路 HTTPS/MQTTS','pass',100.00,NULL,'2026-10-08 23:11:50.000','admin'),(2,1,'AUTH-02','Token 有效期','Access Token ≤ 2h','pass',95.00,NULL,'2026-10-08 23:11:50.000','admin'),(3,1,'AUDIT-03','审计哈希链','SHA-256 链式校验','warn',80.00,NULL,'2026-10-08 23:11:50.000','admin');
/*!40000 ALTER TABLE `security_baseline` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `sj_distributed_lock`
--

DROP TABLE IF EXISTS `sj_distributed_lock`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `sj_distributed_lock` (
  `name` varchar(64) NOT NULL COMMENT '锁名称',
  `lock_until` timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '锁定时长',
  `locked_at` timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '锁定时间',
  `locked_by` varchar(255) NOT NULL COMMENT '锁定者',
  `create_dt` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_dt` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '修改时间',
  PRIMARY KEY (`name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='锁定表';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `sj_distributed_lock`
--

LOCK TABLES `sj_distributed_lock` WRITE;
/*!40000 ALTER TABLE `sj_distributed_lock` DISABLE KEYS */;
/*!40000 ALTER TABLE `sj_distributed_lock` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `sj_group_config`
--

DROP TABLE IF EXISTS `sj_group_config`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `sj_group_config` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键',
  `namespace_id` varchar(64) NOT NULL DEFAULT '764d604ec6fc45f68cd92514c40e9e1a' COMMENT '命名空间id',
  `group_name` varchar(64) NOT NULL DEFAULT '' COMMENT '组名称',
  `description` varchar(256) NOT NULL DEFAULT '' COMMENT '组描述',
  `token` varchar(64) NOT NULL DEFAULT 'SJ_cKqBTPzCsWA3VyuCfFoccmuIEGXjr5KT' COMMENT 'token',
  `group_status` tinyint NOT NULL DEFAULT '0' COMMENT '组状态 0、未启用 1、启用',
  `version` int NOT NULL COMMENT '版本号',
  `group_partition` int NOT NULL COMMENT '分区',
  `id_generator_mode` tinyint NOT NULL DEFAULT '1' COMMENT '唯一id生成模式 默认号段模式',
  `init_scene` tinyint NOT NULL DEFAULT '0' COMMENT '是否初始化场景 0:否 1:是',
  `create_dt` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_dt` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_namespace_id_group_name` (`namespace_id`,`group_name`)
) ENGINE=InnoDB AUTO_INCREMENT=3 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='组配置';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `sj_group_config`
--

LOCK TABLES `sj_group_config` WRITE;
/*!40000 ALTER TABLE `sj_group_config` DISABLE KEYS */;
INSERT INTO `sj_group_config` VALUES (1,'dev','ruoyi_group','','SJ_cKqBTPzCsWA3VyuCfFoccmuIEGXjr5KT',1,1,0,1,1,'2026-09-08 11:29:20','2026-09-08 11:29:20'),(2,'prod','ruoyi_group','','SJ_cKqBTPzCsWA3VyuCfFoccmuIEGXjr5KT',1,1,0,1,1,'2026-09-08 11:29:20','2026-09-08 11:29:20');
/*!40000 ALTER TABLE `sj_group_config` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `sj_job`
--

DROP TABLE IF EXISTS `sj_job`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `sj_job` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键',
  `namespace_id` varchar(64) NOT NULL DEFAULT '764d604ec6fc45f68cd92514c40e9e1a' COMMENT '命名空间id',
  `biz_id` varchar(64) NOT NULL COMMENT '业务ID',
  `group_name` varchar(64) NOT NULL COMMENT '组名称',
  `job_name` varchar(64) NOT NULL COMMENT '名称',
  `args_str` text COMMENT '执行方法参数',
  `args_type` tinyint NOT NULL DEFAULT '1' COMMENT '参数类型 ',
  `next_trigger_at` bigint NOT NULL COMMENT '下次触发时间',
  `job_status` tinyint NOT NULL DEFAULT '1' COMMENT '任务状态 0、关闭、1、开启',
  `task_type` tinyint NOT NULL DEFAULT '1' COMMENT '任务类型 1、集群 2、广播 3、切片',
  `route_key` tinyint NOT NULL DEFAULT '4' COMMENT '路由策略',
  `executor_type` tinyint NOT NULL DEFAULT '1' COMMENT '执行器类型',
  `executor_info` varchar(255) DEFAULT NULL COMMENT '执行器名称',
  `trigger_type` tinyint NOT NULL COMMENT '触发类型 1.CRON 表达式 2. 固定时间',
  `trigger_interval` varchar(255) NOT NULL COMMENT '间隔时长',
  `block_strategy` tinyint NOT NULL DEFAULT '1' COMMENT '阻塞策略 1、丢弃 2、覆盖 3、并行 4、恢复',
  `executor_timeout` int NOT NULL DEFAULT '0' COMMENT '任务执行超时时间，单位秒',
  `max_retry_times` int NOT NULL DEFAULT '0' COMMENT '最大重试次数',
  `parallel_num` int NOT NULL DEFAULT '1' COMMENT '并行数',
  `retry_interval` int NOT NULL DEFAULT '0' COMMENT '重试间隔(s)',
  `bucket_index` int NOT NULL DEFAULT '0' COMMENT 'bucket',
  `resident` tinyint NOT NULL DEFAULT '0' COMMENT '是否是常驻任务',
  `notify_ids` varchar(128) NOT NULL DEFAULT '' COMMENT '通知告警场景配置id列表',
  `owner_id` bigint DEFAULT NULL COMMENT '负责人id',
  `labels` varchar(512) DEFAULT '' COMMENT '标签',
  `description` varchar(256) NOT NULL DEFAULT '' COMMENT '描述',
  `ext_attrs` varchar(256) DEFAULT '' COMMENT '扩展字段',
  `deleted` tinyint NOT NULL DEFAULT '0' COMMENT '逻辑删除 1、删除',
  `create_dt` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_dt` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_sj_job_01` (`namespace_id`,`biz_id`),
  KEY `idx_namespace_id_group_name` (`namespace_id`,`group_name`),
  KEY `idx_job_status_bucket_index` (`job_status`,`bucket_index`),
  KEY `idx_create_dt` (`create_dt`)
) ENGINE=InnoDB AUTO_INCREMENT=2 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='任务信息';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `sj_job`
--

LOCK TABLES `sj_job` WRITE;
/*!40000 ALTER TABLE `sj_job` DISABLE KEYS */;
INSERT INTO `sj_job` VALUES (1,'dev','demo-job','ruoyi_group','demo-job',NULL,1,1710344035622,1,1,4,1,'testJobExecutor',2,'60',1,60,3,1,1,116,0,'',1,'','','',0,'2026-09-08 11:29:21','2026-09-08 11:29:21');
/*!40000 ALTER TABLE `sj_job` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `sj_job_executor`
--

DROP TABLE IF EXISTS `sj_job_executor`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `sj_job_executor` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键',
  `namespace_id` varchar(64) NOT NULL DEFAULT '764d604ec6fc45f68cd92514c40e9e1a' COMMENT '命名空间id',
  `group_name` varchar(64) NOT NULL COMMENT '组名称',
  `executor_info` varchar(256) NOT NULL COMMENT '任务执行器名称',
  `executor_type` varchar(3) NOT NULL COMMENT '1:java 2:python 3:go',
  `create_dt` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_dt` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',
  PRIMARY KEY (`id`),
  KEY `idx_namespace_id_group_name` (`namespace_id`,`group_name`),
  KEY `idx_create_dt` (`create_dt`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='任务执行器信息';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `sj_job_executor`
--

LOCK TABLES `sj_job_executor` WRITE;
/*!40000 ALTER TABLE `sj_job_executor` DISABLE KEYS */;
/*!40000 ALTER TABLE `sj_job_executor` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `sj_job_log_message`
--

DROP TABLE IF EXISTS `sj_job_log_message`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `sj_job_log_message` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键',
  `namespace_id` varchar(64) NOT NULL DEFAULT '764d604ec6fc45f68cd92514c40e9e1a' COMMENT '命名空间id',
  `group_name` varchar(64) NOT NULL COMMENT '组名称',
  `job_id` bigint NOT NULL COMMENT '任务信息id',
  `task_batch_id` bigint NOT NULL COMMENT '任务批次id',
  `task_id` bigint NOT NULL COMMENT '调度任务id',
  `message` longtext NOT NULL COMMENT '调度信息',
  `log_num` int NOT NULL DEFAULT '1' COMMENT '日志数量',
  `real_time` bigint NOT NULL DEFAULT '0' COMMENT '上报时间',
  `ext_attrs` varchar(256) DEFAULT '' COMMENT '扩展字段',
  `create_dt` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_task_batch_id_task_id` (`task_batch_id`,`task_id`),
  KEY `idx_create_dt` (`create_dt`),
  KEY `idx_namespace_id_group_name` (`namespace_id`,`group_name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='调度日志';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `sj_job_log_message`
--

LOCK TABLES `sj_job_log_message` WRITE;
/*!40000 ALTER TABLE `sj_job_log_message` DISABLE KEYS */;
/*!40000 ALTER TABLE `sj_job_log_message` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `sj_job_summary`
--

DROP TABLE IF EXISTS `sj_job_summary`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `sj_job_summary` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键',
  `namespace_id` varchar(64) NOT NULL DEFAULT '764d604ec6fc45f68cd92514c40e9e1a' COMMENT '命名空间id',
  `group_name` varchar(64) NOT NULL DEFAULT '' COMMENT '组名称',
  `business_id` bigint NOT NULL COMMENT '业务id (job_id或workflow_id)',
  `system_task_type` tinyint NOT NULL DEFAULT '3' COMMENT '任务类型 3、JOB任务 4、WORKFLOW任务',
  `trigger_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '统计时间',
  `success_num` int NOT NULL DEFAULT '0' COMMENT '执行成功-日志数量',
  `fail_num` int NOT NULL DEFAULT '0' COMMENT '执行失败-日志数量',
  `fail_reason` varchar(512) NOT NULL DEFAULT '' COMMENT '失败原因',
  `stop_num` int NOT NULL DEFAULT '0' COMMENT '执行失败-日志数量',
  `stop_reason` varchar(512) NOT NULL DEFAULT '' COMMENT '失败原因',
  `cancel_num` int NOT NULL DEFAULT '0' COMMENT '执行失败-日志数量',
  `cancel_reason` varchar(512) NOT NULL DEFAULT '' COMMENT '失败原因',
  `create_dt` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_dt` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_trigger_at_system_task_type_business_id` (`trigger_at`,`system_task_type`,`business_id`) USING BTREE,
  KEY `idx_namespace_id_group_name_business_id` (`namespace_id`,`group_name`,`business_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='DashBoard_Job';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `sj_job_summary`
--

LOCK TABLES `sj_job_summary` WRITE;
/*!40000 ALTER TABLE `sj_job_summary` DISABLE KEYS */;
/*!40000 ALTER TABLE `sj_job_summary` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `sj_job_task`
--

DROP TABLE IF EXISTS `sj_job_task`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `sj_job_task` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键',
  `namespace_id` varchar(64) NOT NULL DEFAULT '764d604ec6fc45f68cd92514c40e9e1a' COMMENT '命名空间id',
  `group_name` varchar(64) NOT NULL COMMENT '组名称',
  `job_id` bigint NOT NULL COMMENT '任务信息id',
  `task_batch_id` bigint NOT NULL COMMENT '调度任务id',
  `parent_id` bigint NOT NULL DEFAULT '0' COMMENT '父执行器id',
  `task_status` tinyint NOT NULL DEFAULT '0' COMMENT '执行的状态 0、失败 1、成功',
  `retry_count` int NOT NULL DEFAULT '0' COMMENT '重试次数',
  `mr_stage` tinyint DEFAULT NULL COMMENT '动态分片所处阶段 1:map 2:reduce 3:mergeReduce',
  `leaf` tinyint NOT NULL DEFAULT '1' COMMENT '叶子节点',
  `task_name` varchar(255) NOT NULL DEFAULT '' COMMENT '任务名称',
  `client_info` varchar(128) DEFAULT NULL COMMENT '客户端地址 clientId#ip:port',
  `wf_context` text COMMENT '工作流全局上下文',
  `result_message` text NOT NULL COMMENT '执行结果',
  `args_str` text COMMENT '执行方法参数',
  `args_type` tinyint NOT NULL DEFAULT '1' COMMENT '参数类型 ',
  `ext_attrs` varchar(256) DEFAULT '' COMMENT '扩展字段',
  `create_dt` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_dt` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',
  PRIMARY KEY (`id`),
  KEY `idx_task_batch_id_task_status` (`task_batch_id`,`task_status`),
  KEY `idx_create_dt` (`create_dt`),
  KEY `idx_namespace_id_group_name` (`namespace_id`,`group_name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='任务实例';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `sj_job_task`
--

LOCK TABLES `sj_job_task` WRITE;
/*!40000 ALTER TABLE `sj_job_task` DISABLE KEYS */;
/*!40000 ALTER TABLE `sj_job_task` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `sj_job_task_batch`
--

DROP TABLE IF EXISTS `sj_job_task_batch`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `sj_job_task_batch` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键',
  `namespace_id` varchar(64) NOT NULL DEFAULT '764d604ec6fc45f68cd92514c40e9e1a' COMMENT '命名空间id',
  `group_name` varchar(64) NOT NULL COMMENT '组名称',
  `job_id` bigint NOT NULL COMMENT '任务id',
  `workflow_node_id` bigint NOT NULL DEFAULT '0' COMMENT '工作流节点id',
  `parent_workflow_node_id` bigint NOT NULL DEFAULT '0' COMMENT '工作流任务父批次id',
  `workflow_task_batch_id` bigint NOT NULL DEFAULT '0' COMMENT '工作流任务批次id',
  `task_batch_status` tinyint NOT NULL DEFAULT '0' COMMENT '任务批次状态 0、失败 1、成功',
  `operation_reason` tinyint NOT NULL DEFAULT '0' COMMENT '操作原因',
  `execution_at` bigint NOT NULL DEFAULT '0' COMMENT '任务执行时间',
  `system_task_type` tinyint NOT NULL DEFAULT '3' COMMENT '任务类型 3、JOB任务 4、WORKFLOW任务',
  `parent_id` varchar(64) NOT NULL DEFAULT '' COMMENT '父节点',
  `ext_attrs` varchar(256) DEFAULT '' COMMENT '扩展字段',
  `deleted` tinyint NOT NULL DEFAULT '0' COMMENT '逻辑删除 1、删除',
  `create_dt` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_dt` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',
  PRIMARY KEY (`id`),
  KEY `idx_job_id_task_batch_status` (`job_id`,`task_batch_status`),
  KEY `idx_create_dt` (`create_dt`),
  KEY `idx_namespace_id_group_name` (`namespace_id`,`group_name`),
  KEY `idx_workflow_task_batch_id_workflow_node_id` (`workflow_task_batch_id`,`workflow_node_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='任务批次';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `sj_job_task_batch`
--

LOCK TABLES `sj_job_task_batch` WRITE;
/*!40000 ALTER TABLE `sj_job_task_batch` DISABLE KEYS */;
/*!40000 ALTER TABLE `sj_job_task_batch` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `sj_namespace`
--

DROP TABLE IF EXISTS `sj_namespace`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `sj_namespace` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键',
  `name` varchar(64) NOT NULL COMMENT '名称',
  `unique_id` varchar(64) NOT NULL COMMENT '唯一id',
  `description` varchar(256) NOT NULL DEFAULT '' COMMENT '描述',
  `deleted` tinyint NOT NULL DEFAULT '0' COMMENT '逻辑删除 1、删除',
  `create_dt` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_dt` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_unique_id` (`unique_id`),
  KEY `idx_name` (`name`)
) ENGINE=InnoDB AUTO_INCREMENT=3 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='命名空间';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `sj_namespace`
--

LOCK TABLES `sj_namespace` WRITE;
/*!40000 ALTER TABLE `sj_namespace` DISABLE KEYS */;
INSERT INTO `sj_namespace` VALUES (1,'Development','dev','',0,'2026-09-08 11:29:20','2026-09-08 11:29:20'),(2,'Production','prod','',0,'2026-09-08 11:29:20','2026-09-08 11:29:20');
/*!40000 ALTER TABLE `sj_namespace` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `sj_notify_config`
--

DROP TABLE IF EXISTS `sj_notify_config`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `sj_notify_config` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键',
  `namespace_id` varchar(64) NOT NULL DEFAULT '764d604ec6fc45f68cd92514c40e9e1a' COMMENT '命名空间id',
  `group_name` varchar(64) NOT NULL COMMENT '组名称',
  `notify_name` varchar(64) NOT NULL DEFAULT '' COMMENT '通知名称',
  `system_task_type` tinyint NOT NULL DEFAULT '3' COMMENT '任务类型 1. 重试任务 2. 重试回调 3、JOB任务 4、WORKFLOW任务',
  `notify_status` tinyint NOT NULL DEFAULT '0' COMMENT '通知状态 0、未启用 1、启用',
  `recipient_ids` varchar(128) NOT NULL COMMENT '接收人id列表',
  `notify_threshold` int NOT NULL DEFAULT '0' COMMENT '通知阈值',
  `notify_scene` tinyint NOT NULL DEFAULT '0' COMMENT '通知场景',
  `rate_limiter_status` tinyint NOT NULL DEFAULT '0' COMMENT '限流状态 0、未启用 1、启用',
  `rate_limiter_threshold` int NOT NULL DEFAULT '0' COMMENT '每秒限流阈值',
  `description` varchar(256) NOT NULL DEFAULT '' COMMENT '描述',
  `create_dt` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_dt` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',
  PRIMARY KEY (`id`),
  KEY `idx_namespace_id_group_name_scene_name` (`namespace_id`,`group_name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='通知配置';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `sj_notify_config`
--

LOCK TABLES `sj_notify_config` WRITE;
/*!40000 ALTER TABLE `sj_notify_config` DISABLE KEYS */;
/*!40000 ALTER TABLE `sj_notify_config` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `sj_notify_recipient`
--

DROP TABLE IF EXISTS `sj_notify_recipient`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `sj_notify_recipient` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键',
  `namespace_id` varchar(64) NOT NULL DEFAULT '764d604ec6fc45f68cd92514c40e9e1a' COMMENT '命名空间id',
  `recipient_name` varchar(64) NOT NULL COMMENT '接收人名称',
  `notify_type` tinyint NOT NULL DEFAULT '0' COMMENT '通知类型 1、钉钉 2、邮件 3、企业微信 4 飞书 5 webhook',
  `notify_attribute` varchar(512) NOT NULL COMMENT '配置属性',
  `description` varchar(256) NOT NULL DEFAULT '' COMMENT '描述',
  `create_dt` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_dt` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',
  PRIMARY KEY (`id`),
  KEY `idx_namespace_id` (`namespace_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='告警通知接收人';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `sj_notify_recipient`
--

LOCK TABLES `sj_notify_recipient` WRITE;
/*!40000 ALTER TABLE `sj_notify_recipient` DISABLE KEYS */;
/*!40000 ALTER TABLE `sj_notify_recipient` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `sj_retry`
--

DROP TABLE IF EXISTS `sj_retry`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `sj_retry` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键',
  `namespace_id` varchar(64) NOT NULL DEFAULT '764d604ec6fc45f68cd92514c40e9e1a' COMMENT '命名空间id',
  `group_name` varchar(64) NOT NULL COMMENT '组名称',
  `group_id` bigint NOT NULL COMMENT '组Id',
  `scene_name` varchar(64) NOT NULL COMMENT '场景名称',
  `scene_id` bigint NOT NULL COMMENT '场景ID',
  `idempotent_id` varchar(64) NOT NULL COMMENT '幂等id',
  `biz_no` varchar(64) NOT NULL DEFAULT '' COMMENT '业务编号',
  `executor_name` varchar(512) NOT NULL DEFAULT '' COMMENT '执行器名称',
  `args_str` text NOT NULL COMMENT '执行方法参数',
  `ext_attrs` text NOT NULL COMMENT '扩展字段',
  `serializer_name` varchar(32) NOT NULL DEFAULT 'jackson' COMMENT '执行方法参数序列化器名称',
  `next_trigger_at` bigint NOT NULL COMMENT '下次触发时间',
  `retry_count` int NOT NULL DEFAULT '0' COMMENT '重试次数',
  `retry_status` tinyint NOT NULL DEFAULT '0' COMMENT '重试状态 0、重试中 1、成功 2、最大重试次数',
  `task_type` tinyint NOT NULL DEFAULT '1' COMMENT '任务类型 1、重试数据 2、回调数据',
  `bucket_index` int NOT NULL DEFAULT '0' COMMENT 'bucket',
  `parent_id` bigint NOT NULL DEFAULT '0' COMMENT '父节点id',
  `deleted` bigint NOT NULL DEFAULT '0' COMMENT '逻辑删除',
  `create_dt` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_dt` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_scene_tasktype_idempotentid_deleted` (`scene_id`,`task_type`,`idempotent_id`,`deleted`),
  KEY `idx_biz_no` (`biz_no`),
  KEY `idx_idempotent_id` (`idempotent_id`),
  KEY `idx_retry_status_bucket_index` (`retry_status`,`bucket_index`),
  KEY `idx_parent_id` (`parent_id`),
  KEY `idx_create_dt` (`create_dt`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='重试信息表';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `sj_retry`
--

LOCK TABLES `sj_retry` WRITE;
/*!40000 ALTER TABLE `sj_retry` DISABLE KEYS */;
/*!40000 ALTER TABLE `sj_retry` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `sj_retry_dead_letter`
--

DROP TABLE IF EXISTS `sj_retry_dead_letter`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `sj_retry_dead_letter` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键',
  `namespace_id` varchar(64) NOT NULL DEFAULT '764d604ec6fc45f68cd92514c40e9e1a' COMMENT '命名空间id',
  `group_name` varchar(64) NOT NULL COMMENT '组名称',
  `group_id` bigint NOT NULL COMMENT '组Id',
  `scene_name` varchar(64) NOT NULL COMMENT '场景名称',
  `scene_id` bigint NOT NULL COMMENT '场景ID',
  `idempotent_id` varchar(64) NOT NULL COMMENT '幂等id',
  `biz_no` varchar(64) NOT NULL DEFAULT '' COMMENT '业务编号',
  `executor_name` varchar(512) NOT NULL DEFAULT '' COMMENT '执行器名称',
  `serializer_name` varchar(32) NOT NULL DEFAULT 'jackson' COMMENT '执行方法参数序列化器名称',
  `args_str` text NOT NULL COMMENT '执行方法参数',
  `ext_attrs` text NOT NULL COMMENT '扩展字段',
  `create_dt` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_namespace_id_group_name_scene_name` (`namespace_id`,`group_name`,`scene_name`),
  KEY `idx_idempotent_id` (`idempotent_id`),
  KEY `idx_biz_no` (`biz_no`),
  KEY `idx_create_dt` (`create_dt`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='死信队列表';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `sj_retry_dead_letter`
--

LOCK TABLES `sj_retry_dead_letter` WRITE;
/*!40000 ALTER TABLE `sj_retry_dead_letter` DISABLE KEYS */;
/*!40000 ALTER TABLE `sj_retry_dead_letter` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `sj_retry_scene_config`
--

DROP TABLE IF EXISTS `sj_retry_scene_config`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `sj_retry_scene_config` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键',
  `namespace_id` varchar(64) NOT NULL DEFAULT '764d604ec6fc45f68cd92514c40e9e1a' COMMENT '命名空间id',
  `scene_name` varchar(64) NOT NULL COMMENT '场景名称',
  `group_name` varchar(64) NOT NULL COMMENT '组名称',
  `scene_status` tinyint NOT NULL DEFAULT '0' COMMENT '组状态 0、未启用 1、启用',
  `max_retry_count` int NOT NULL DEFAULT '5' COMMENT '最大重试次数',
  `back_off` tinyint NOT NULL DEFAULT '1' COMMENT '1、默认等级 2、固定间隔时间 3、CRON 表达式',
  `trigger_interval` varchar(16) NOT NULL DEFAULT '' COMMENT '间隔时长',
  `notify_ids` varchar(128) NOT NULL DEFAULT '' COMMENT '通知告警场景配置id列表',
  `deadline_request` bigint unsigned NOT NULL DEFAULT '60000' COMMENT 'Deadline Request 调用链超时 单位毫秒',
  `executor_timeout` int unsigned NOT NULL DEFAULT '5' COMMENT '任务执行超时时间，单位秒',
  `route_key` tinyint NOT NULL DEFAULT '4' COMMENT '路由策略',
  `block_strategy` tinyint NOT NULL DEFAULT '1' COMMENT '阻塞策略 1、丢弃 2、覆盖 3、并行',
  `cb_status` tinyint NOT NULL DEFAULT '0' COMMENT '回调状态 0、不开启 1、开启',
  `cb_trigger_type` tinyint NOT NULL DEFAULT '1' COMMENT '1、默认等级 2、固定间隔时间 3、CRON 表达式',
  `cb_max_count` int NOT NULL DEFAULT '16' COMMENT '回调的最大执行次数',
  `cb_trigger_interval` varchar(16) NOT NULL DEFAULT '' COMMENT '回调的最大执行次数',
  `owner_id` bigint DEFAULT NULL COMMENT '负责人id',
  `labels` varchar(512) DEFAULT '' COMMENT '标签',
  `description` varchar(256) NOT NULL DEFAULT '' COMMENT '描述',
  `create_dt` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_dt` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_namespace_id_group_name_scene_name` (`namespace_id`,`group_name`,`scene_name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='场景配置';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `sj_retry_scene_config`
--

LOCK TABLES `sj_retry_scene_config` WRITE;
/*!40000 ALTER TABLE `sj_retry_scene_config` DISABLE KEYS */;
/*!40000 ALTER TABLE `sj_retry_scene_config` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `sj_retry_summary`
--

DROP TABLE IF EXISTS `sj_retry_summary`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `sj_retry_summary` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键',
  `namespace_id` varchar(64) NOT NULL DEFAULT '764d604ec6fc45f68cd92514c40e9e1a' COMMENT '命名空间id',
  `group_name` varchar(64) NOT NULL DEFAULT '' COMMENT '组名称',
  `scene_name` varchar(64) NOT NULL DEFAULT '' COMMENT '场景名称',
  `trigger_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '统计时间',
  `running_num` int NOT NULL DEFAULT '0' COMMENT '重试中-日志数量',
  `finish_num` int NOT NULL DEFAULT '0' COMMENT '重试完成-日志数量',
  `max_count_num` int NOT NULL DEFAULT '0' COMMENT '重试到达最大次数-日志数量',
  `suspend_num` int NOT NULL DEFAULT '0' COMMENT '暂停重试-日志数量',
  `create_dt` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_dt` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_scene_name_trigger_at` (`namespace_id`,`group_name`,`scene_name`,`trigger_at`) USING BTREE,
  KEY `idx_trigger_at` (`trigger_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='DashBoard_Retry';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `sj_retry_summary`
--

LOCK TABLES `sj_retry_summary` WRITE;
/*!40000 ALTER TABLE `sj_retry_summary` DISABLE KEYS */;
/*!40000 ALTER TABLE `sj_retry_summary` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `sj_retry_task`
--

DROP TABLE IF EXISTS `sj_retry_task`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `sj_retry_task` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键',
  `namespace_id` varchar(64) NOT NULL DEFAULT '764d604ec6fc45f68cd92514c40e9e1a' COMMENT '命名空间id',
  `group_name` varchar(64) NOT NULL COMMENT '组名称',
  `scene_name` varchar(64) NOT NULL COMMENT '场景名称',
  `retry_id` bigint NOT NULL COMMENT '重试信息Id',
  `ext_attrs` text NOT NULL COMMENT '扩展字段',
  `task_status` tinyint NOT NULL DEFAULT '1' COMMENT '重试状态',
  `task_type` tinyint NOT NULL DEFAULT '1' COMMENT '任务类型 1、重试数据 2、回调数据',
  `operation_reason` tinyint NOT NULL DEFAULT '0' COMMENT '操作原因',
  `client_info` varchar(128) DEFAULT NULL COMMENT '客户端地址 clientId#ip:port',
  `create_dt` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_dt` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',
  PRIMARY KEY (`id`),
  KEY `idx_group_name_scene_name` (`namespace_id`,`group_name`,`scene_name`),
  KEY `task_status` (`task_status`),
  KEY `idx_create_dt` (`create_dt`),
  KEY `idx_retry_id` (`retry_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='重试任务表';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `sj_retry_task`
--

LOCK TABLES `sj_retry_task` WRITE;
/*!40000 ALTER TABLE `sj_retry_task` DISABLE KEYS */;
/*!40000 ALTER TABLE `sj_retry_task` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `sj_retry_task_log_message`
--

DROP TABLE IF EXISTS `sj_retry_task_log_message`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `sj_retry_task_log_message` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键',
  `namespace_id` varchar(64) NOT NULL DEFAULT '764d604ec6fc45f68cd92514c40e9e1a' COMMENT '命名空间id',
  `group_name` varchar(64) NOT NULL COMMENT '组名称',
  `retry_id` bigint NOT NULL COMMENT '重试信息Id',
  `retry_task_id` bigint NOT NULL COMMENT '重试任务Id',
  `message` longtext NOT NULL COMMENT '异常信息',
  `log_num` int NOT NULL DEFAULT '1' COMMENT '日志数量',
  `real_time` bigint NOT NULL DEFAULT '0' COMMENT '上报时间',
  `create_dt` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_namespace_id_group_name_retry_task_id` (`namespace_id`,`group_name`,`retry_task_id`),
  KEY `idx_create_dt` (`create_dt`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='任务调度日志信息记录表';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `sj_retry_task_log_message`
--

LOCK TABLES `sj_retry_task_log_message` WRITE;
/*!40000 ALTER TABLE `sj_retry_task_log_message` DISABLE KEYS */;
/*!40000 ALTER TABLE `sj_retry_task_log_message` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `sj_server_node`
--

DROP TABLE IF EXISTS `sj_server_node`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `sj_server_node` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键',
  `namespace_id` varchar(64) NOT NULL DEFAULT '764d604ec6fc45f68cd92514c40e9e1a' COMMENT '命名空间id',
  `group_name` varchar(64) NOT NULL COMMENT '组名称',
  `host_id` varchar(64) NOT NULL COMMENT '主机id',
  `host_ip` varchar(64) NOT NULL COMMENT '机器ip',
  `host_port` int NOT NULL COMMENT '机器端口',
  `expire_at` datetime NOT NULL COMMENT '过期时间',
  `node_type` tinyint NOT NULL COMMENT '节点类型 1、客户端 2、是服务端',
  `ext_attrs` varchar(256) DEFAULT '' COMMENT '扩展字段',
  `labels` varchar(512) DEFAULT '' COMMENT '标签',
  `create_dt` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_dt` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_host_id_host_ip` (`host_id`,`host_ip`),
  KEY `idx_namespace_id_group_name` (`namespace_id`,`group_name`),
  KEY `idx_expire_at_node_type` (`expire_at`,`node_type`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='服务器节点';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `sj_server_node`
--

LOCK TABLES `sj_server_node` WRITE;
/*!40000 ALTER TABLE `sj_server_node` DISABLE KEYS */;
/*!40000 ALTER TABLE `sj_server_node` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `sj_system_user`
--

DROP TABLE IF EXISTS `sj_system_user`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `sj_system_user` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键',
  `username` varchar(64) NOT NULL COMMENT '账号',
  `password` varchar(128) NOT NULL COMMENT '密码',
  `role` tinyint NOT NULL DEFAULT '0' COMMENT '角色：1-普通用户、2-管理员',
  `create_dt` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_dt` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_username` (`username`) USING BTREE
) ENGINE=InnoDB AUTO_INCREMENT=2 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='系统用户表';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `sj_system_user`
--

LOCK TABLES `sj_system_user` WRITE;
/*!40000 ALTER TABLE `sj_system_user` DISABLE KEYS */;
INSERT INTO `sj_system_user` VALUES (1,'admin','465c194afb65670f38322df087f0a9bb225cc257e43eb4ac5a0c98ef5b3173ac',2,'2026-09-08 11:29:21','2026-09-08 11:29:21');
/*!40000 ALTER TABLE `sj_system_user` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `sj_system_user_permission`
--

DROP TABLE IF EXISTS `sj_system_user_permission`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `sj_system_user_permission` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键',
  `group_name` varchar(64) NOT NULL COMMENT '组名称',
  `namespace_id` varchar(64) NOT NULL DEFAULT '764d604ec6fc45f68cd92514c40e9e1a' COMMENT '命名空间id',
  `system_user_id` bigint NOT NULL COMMENT '系统用户id',
  `create_dt` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_dt` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_namespace_id_group_name_system_user_id` (`namespace_id`,`group_name`,`system_user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='系统用户权限表';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `sj_system_user_permission`
--

LOCK TABLES `sj_system_user_permission` WRITE;
/*!40000 ALTER TABLE `sj_system_user_permission` DISABLE KEYS */;
/*!40000 ALTER TABLE `sj_system_user_permission` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `sj_workflow`
--

DROP TABLE IF EXISTS `sj_workflow`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `sj_workflow` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键',
  `workflow_name` varchar(64) NOT NULL COMMENT '工作流名称',
  `namespace_id` varchar(64) NOT NULL DEFAULT '764d604ec6fc45f68cd92514c40e9e1a' COMMENT '命名空间id',
  `biz_id` varchar(64) NOT NULL COMMENT '业务ID',
  `group_name` varchar(64) NOT NULL COMMENT '组名称',
  `workflow_status` tinyint NOT NULL DEFAULT '1' COMMENT '工作流状态 0、关闭、1、开启',
  `trigger_type` tinyint NOT NULL COMMENT '触发类型 1.CRON 表达式 2. 固定时间',
  `trigger_interval` varchar(255) NOT NULL COMMENT '间隔时长',
  `next_trigger_at` bigint NOT NULL COMMENT '下次触发时间',
  `block_strategy` tinyint NOT NULL DEFAULT '1' COMMENT '阻塞策略 1、丢弃 2、覆盖 3、并行',
  `executor_timeout` int NOT NULL DEFAULT '0' COMMENT '任务执行超时时间，单位秒',
  `description` varchar(256) NOT NULL DEFAULT '' COMMENT '描述',
  `flow_info` text COMMENT '流程信息',
  `wf_context` text COMMENT '上下文',
  `notify_ids` varchar(128) NOT NULL DEFAULT '' COMMENT '通知告警场景配置id列表',
  `bucket_index` int NOT NULL DEFAULT '0' COMMENT 'bucket',
  `version` int NOT NULL COMMENT '版本号',
  `owner_id` bigint DEFAULT NULL COMMENT '负责人id',
  `ext_attrs` varchar(256) DEFAULT '' COMMENT '扩展字段',
  `deleted` tinyint NOT NULL DEFAULT '0' COMMENT '逻辑删除 1、删除',
  `create_dt` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_dt` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_sj_workflow_01` (`namespace_id`,`biz_id`),
  KEY `idx_create_dt` (`create_dt`),
  KEY `idx_namespace_id_group_name` (`namespace_id`,`group_name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='工作流';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `sj_workflow`
--

LOCK TABLES `sj_workflow` WRITE;
/*!40000 ALTER TABLE `sj_workflow` DISABLE KEYS */;
/*!40000 ALTER TABLE `sj_workflow` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `sj_workflow_node`
--

DROP TABLE IF EXISTS `sj_workflow_node`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `sj_workflow_node` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键',
  `namespace_id` varchar(64) NOT NULL DEFAULT '764d604ec6fc45f68cd92514c40e9e1a' COMMENT '命名空间id',
  `node_name` varchar(64) NOT NULL COMMENT '节点名称',
  `group_name` varchar(64) NOT NULL COMMENT '组名称',
  `job_id` bigint NOT NULL COMMENT '任务信息id',
  `workflow_id` bigint NOT NULL COMMENT '工作流ID',
  `node_type` tinyint NOT NULL DEFAULT '1' COMMENT '1、任务节点 2、条件节点',
  `expression_type` tinyint NOT NULL DEFAULT '0' COMMENT '1、SpEl、2、Aviator 3、QL',
  `fail_strategy` tinyint NOT NULL DEFAULT '1' COMMENT '失败策略 1、跳过 2、阻塞',
  `workflow_node_status` tinyint NOT NULL DEFAULT '1' COMMENT '工作流节点状态 0、关闭、1、开启',
  `priority_level` int NOT NULL DEFAULT '1' COMMENT '优先级',
  `node_info` text COMMENT '节点信息 ',
  `version` int NOT NULL COMMENT '版本号',
  `ext_attrs` varchar(256) DEFAULT '' COMMENT '扩展字段',
  `deleted` tinyint NOT NULL DEFAULT '0' COMMENT '逻辑删除 1、删除',
  `create_dt` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_dt` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',
  PRIMARY KEY (`id`),
  KEY `idx_create_dt` (`create_dt`),
  KEY `idx_namespace_id_group_name` (`namespace_id`,`group_name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='工作流节点';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `sj_workflow_node`
--

LOCK TABLES `sj_workflow_node` WRITE;
/*!40000 ALTER TABLE `sj_workflow_node` DISABLE KEYS */;
/*!40000 ALTER TABLE `sj_workflow_node` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `sj_workflow_task_batch`
--

DROP TABLE IF EXISTS `sj_workflow_task_batch`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `sj_workflow_task_batch` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键',
  `namespace_id` varchar(64) NOT NULL DEFAULT '764d604ec6fc45f68cd92514c40e9e1a' COMMENT '命名空间id',
  `group_name` varchar(64) NOT NULL COMMENT '组名称',
  `workflow_id` bigint NOT NULL COMMENT '工作流任务id',
  `task_batch_status` tinyint NOT NULL DEFAULT '0' COMMENT '任务批次状态 0、失败 1、成功',
  `operation_reason` tinyint NOT NULL DEFAULT '0' COMMENT '操作原因',
  `flow_info` text COMMENT '流程信息',
  `wf_context` text COMMENT '全局上下文',
  `execution_at` bigint NOT NULL DEFAULT '0' COMMENT '任务执行时间',
  `ext_attrs` varchar(256) DEFAULT '' COMMENT '扩展字段',
  `version` int NOT NULL DEFAULT '1' COMMENT '版本号',
  `deleted` tinyint NOT NULL DEFAULT '0' COMMENT '逻辑删除 1、删除',
  `create_dt` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_dt` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',
  PRIMARY KEY (`id`),
  KEY `idx_job_id_task_batch_status` (`workflow_id`,`task_batch_status`),
  KEY `idx_create_dt` (`create_dt`),
  KEY `idx_namespace_id_group_name` (`namespace_id`,`group_name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='工作流批次';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `sj_workflow_task_batch`
--

LOCK TABLES `sj_workflow_task_batch` WRITE;
/*!40000 ALTER TABLE `sj_workflow_task_batch` DISABLE KEYS */;
/*!40000 ALTER TABLE `sj_workflow_task_batch` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `spatial_geo_tree`
--

DROP TABLE IF EXISTS `spatial_geo_tree`;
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
  KEY `idx_spatial_geo_tree_tenant` (`tenant_id`),
  CONSTRAINT `fk_sgt_project` FOREIGN KEY (`project_id`) REFERENCES `project` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='ç©ºé—´å±‚çº§æ ‘';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `spatial_geo_tree`
--

LOCK TABLES `spatial_geo_tree` WRITE;
/*!40000 ALTER TABLE `spatial_geo_tree` DISABLE KEYS */;
/*!40000 ALTER TABLE `spatial_geo_tree` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `spatial_object`
--

DROP TABLE IF EXISTS `spatial_object`;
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
  KEY `idx_spatial_object_tenant` (`tenant_id`),
  CONSTRAINT `fk_so_project` FOREIGN KEY (`project_id`) REFERENCES `project` (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=130 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='空间对象（7类）';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `spatial_object`
--

LOCK TABLES `spatial_object` WRITE;
/*!40000 ALTER TABLE `spatial_object` DISABLE KEYS */;
INSERT INTO `spatial_object` VALUES (101,1,'project_area',1,'A区项目范围','SO-001','121.43–121.51°E, 31.19–31.27°N','{\"type\": \"Polygon\", \"coordinates\": [[[121.43, 31.19], [121.51, 31.19], [121.51, 31.27], [121.43, 31.27], [121.43, 31.19]]]}',0.00,500.00,'{\"area_code\": \"EA01-A\", \"area_usage\": \"建图/复测\", \"exp_area_id\": \"ea-east-a\"}','active',1,'2026-08-01 00:00:00.000',NULL,'张规划',NULL,'2026-09-07 10:00:00.000','2026-09-07 10:00:00.000'),(102,1,'airport_point',1,'主起降场','SO-002','121.435°E, 31.195°N','{\"type\": \"Point\", \"coordinates\": [121.435, 31.195]}',0.00,5.00,'{\"heading\": 45, \"buffer_m\": 50, \"exp_area_id\": \"ea-east-a\", \"airport_type\": \"takeoff_landing\", \"safety_radius\": 50}','active',2,'2026-08-01 00:00:00.000',NULL,'张规划','admin','2026-09-01 10:00:00.000','2026-10-07 15:09:14.254'),(103,1,'airway_corridor',1,'A区管廊','SO-003','折线 4 点','{\"type\": \"LineString\", \"coordinates\": [[121.44, 31.21], [121.46, 31.23], [121.48, 31.25], [121.5, 31.24]]}',0.00,500.00,'{\"width\": 30, \"exp_area_id\": \"ea-east-a\", \"corridor_type\": \"pipe\"}','active',1,'2026-08-01 00:00:00.000',NULL,'张规划',NULL,'2026-09-05 10:00:00.000','2026-09-05 10:00:00.000'),(104,1,'restricted_zone',1,'军事管制区','SO-004','121.48–121.50°E','{\"type\": \"Polygon\", \"coordinates\": [[[121.48, 31.24], [121.5, 31.24], [121.5, 31.26], [121.48, 31.26], [121.48, 31.24]]]}',0.00,1000.00,'{\"authority\": \"空管\", \"exp_area_id\": \"ea-east-a\", \"restrict_level\": \"permanent\"}','active',3,'2026-08-01 00:00:00.000','2027-12-31 00:00:00.000','admin',NULL,'2026-08-20 10:00:00.000','2026-09-08 10:00:00.000'),(105,1,'flight_level',1,'100m 层','SO-005','100m ± 5m','{\"type\": \"Polygon\", \"coordinates\": [[[121.44, 31.2], [121.5, 31.2], [121.5, 31.26], [121.44, 31.26], [121.44, 31.2]]]}',95.00,105.00,'{\"level_code\": \"L100\", \"exp_area_id\": \"ea-east-a\", \"flight_purpose\": \"建图\"}','active',1,'2026-08-01 00:00:00.000',NULL,'张规划',NULL,'2026-09-01 10:00:00.000','2026-09-01 10:00:00.000'),(106,1,'operation_route',1,'MAP-0312 航线','SO-006','24 航点','{\"type\": \"LineString\", \"coordinates\": [[121.44, 31.22], [121.46, 31.24], [121.48, 31.22], [121.5, 31.25], [121.47, 31.26]]}',50.00,120.00,'{\"route_type\": \"scan\", \"exp_area_id\": \"ea-east-a\", \"overlap_ratio\": 0.7, \"waypoint_count\": 24}','active',2,'2026-09-01 00:00:00.000',NULL,'张规划',NULL,'2026-09-08 10:00:00.000','2026-09-08 10:00:00.000'),(107,1,'safety_boundary',1,'A区边界','SO-007','缓冲 50m','{\"type\": \"Polygon\", \"coordinates\": [[[121.425, 31.185], [121.515, 31.185], [121.515, 31.275], [121.425, 31.275], [121.425, 31.185]]]}',0.00,200.00,'{\"buffer_m\": 50, \"exp_area_id\": \"ea-east-a\", \"boundary_type\": \"geofence\", \"action_on_breach\": \"auto_return\"}','active',1,'2026-08-01 00:00:00.000',NULL,'张规划',NULL,'2026-09-07 10:00:00.000','2026-09-07 10:00:00.000'),(108,1,'project_area',2,'管廊试验段','SO-008','西北管廊试验段','{\"type\": \"Polygon\", \"coordinates\": [[[121.52, 31.18], [121.58, 31.18], [121.58, 31.24], [121.52, 31.24], [121.52, 31.18]]]}',0.00,500.00,'{\"area_code\": \"NW-P1\", \"area_usage\": \"管廊扫描\", \"exp_area_id\": \"ea-nw-pipe\"}','active',1,'2026-08-01 00:00:00.000',NULL,'张规划',NULL,'2026-09-06 10:00:00.000','2026-09-06 10:00:00.000'),(109,1,'restricted_zone',2,'管廊禁入区','SO-009','管廊核心区','{\"type\": \"Polygon\", \"coordinates\": [[[121.54, 31.2], [121.56, 31.2], [121.56, 31.22], [121.54, 31.22], [121.54, 31.2]]]}',0.00,1000.00,'{\"authority\": \"管道局\", \"exp_area_id\": \"ea-nw-pipe\", \"restrict_level\": \"permanent\"}','active',1,'2026-08-01 00:00:00.000',NULL,'admin',NULL,'2026-08-15 10:00:00.000','2026-08-15 10:00:00.000'),(110,1,'project_area',1,'B区项目范围','SO-010','121.43–121.47°E, 31.19–31.23°N','{\"type\": \"Polygon\", \"coordinates\": [[[121.43, 31.19], [121.47, 31.19], [121.47, 31.23], [121.43, 31.23], [121.43, 31.19]]]}',0.00,500.00,'{\"area_code\": \"EA01-B\", \"area_usage\": \"建图/复测\", \"exp_area_id\": \"ea-east-b\"}','active',1,'2026-08-01 00:00:00.000',NULL,'张规划',NULL,'2026-09-08 10:00:00.000','2026-09-08 10:00:00.000'),(111,1,'airport_point',1,'B区起降点','SO-011','121.432°E, 31.192°N','{\"type\": \"Point\", \"coordinates\": [121.432, 31.192]}',0.00,5.00,'{\"heading\": 90, \"exp_area_id\": \"ea-east-b\", \"airport_type\": \"takeoff_landing\", \"safety_radius\": 40}','active',1,'2026-08-01 00:00:00.000',NULL,'张规划',NULL,'2026-09-08 10:00:00.000','2026-09-08 10:00:00.000'),(112,1,'operation_route',1,'B区补测航线','SO-012','12 航点','{\"type\": \"LineString\", \"coordinates\": [[121.435, 31.2], [121.44, 31.21], [121.445, 31.22], [121.45, 31.215]]}',50.00,120.00,'{\"route_type\": \"scan\", \"exp_area_id\": \"ea-east-b\", \"overlap_ratio\": 0.7, \"waypoint_count\": 12}','active',1,'2026-09-01 00:00:00.000',NULL,'张规划',NULL,'2026-09-08 10:00:00.000','2026-09-08 10:00:00.000'),(113,1,'flight_level',1,'100m 层','SO-013','100m ± 5m','{\"type\": \"Polygon\", \"coordinates\": [[[121.43, 31.19], [121.47, 31.19], [121.47, 31.23], [121.43, 31.23], [121.43, 31.19]]]}',95.00,105.00,'{\"level_code\": \"L100\", \"exp_area_id\": \"ea-east-b\", \"flight_purpose\": \"建图\"}','active',1,'2026-09-01 00:00:00.000',NULL,'张规划',NULL,'2026-09-08 10:00:00.000','2026-09-08 10:00:00.000'),(114,1,'airway_corridor',2,'管廊中心线','SO-014','折线 4 点','{\"type\": \"LineString\", \"coordinates\": [[121.44, 31.21], [121.46, 31.23], [121.48, 31.25], [121.5, 31.24]]}',0.00,500.00,'{\"width\": 20, \"exp_area_id\": \"ea-nw-pipe\", \"corridor_type\": \"pipe\"}','active',1,'2026-09-01 00:00:00.000',NULL,'张规划',NULL,'2026-09-06 10:00:00.000','2026-09-06 10:00:00.000'),(115,1,'operation_route',2,'管廊扫描航线','SO-015','16 航点','{\"type\": \"LineString\", \"coordinates\": [[121.44, 31.22], [121.46, 31.24], [121.48, 31.22], [121.5, 31.25], [121.47, 31.26]]}',50.00,120.00,'{\"route_type\": \"scan\", \"exp_area_id\": \"ea-nw-pipe\", \"overlap_ratio\": 0.7, \"waypoint_count\": 16}','active',1,'2026-09-01 00:00:00.000',NULL,'张规划',NULL,'2026-09-06 10:00:00.000','2026-09-06 10:00:00.000');
/*!40000 ALTER TABLE `spatial_object` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `spatial_object_audit`
--

DROP TABLE IF EXISTS `spatial_object_audit`;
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
) ENGINE=InnoDB AUTO_INCREMENT=13 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='空间对象审计';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `spatial_object_audit`
--

LOCK TABLES `spatial_object_audit` WRITE;
/*!40000 ALTER TABLE `spatial_object_audit` DISABLE KEYS */;
/*!40000 ALTER TABLE `spatial_object_audit` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `spatial_object_version`
--

DROP TABLE IF EXISTS `spatial_object_version`;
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

--
-- Dumping data for table `spatial_object_version`
--

LOCK TABLES `spatial_object_version` WRITE;
/*!40000 ALTER TABLE `spatial_object_version` DISABLE KEYS */;
/*!40000 ALTER TABLE `spatial_object_version` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `sys_client`
--

DROP TABLE IF EXISTS `sys_client`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `sys_client` (
  `id` bigint NOT NULL COMMENT 'id',
  `client_id` varchar(64) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '客户端id',
  `client_key` varchar(32) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '客户端key',
  `client_secret` varchar(255) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '客户端秘钥',
  `grant_type` varchar(255) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '授权类型',
  `device_type` varchar(32) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '设备类型',
  `access_path` varchar(2000) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '允许访问路径',
  `ip_whitelist` varchar(1000) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT 'IP白名单',
  `active_timeout` int DEFAULT '1800' COMMENT 'token活跃超时时间',
  `timeout` int DEFAULT '604800' COMMENT 'token固定超时',
  `status` char(1) COLLATE utf8mb4_general_ci DEFAULT '0' COMMENT '状态（0正常 1停用）',
  `del_flag` char(1) COLLATE utf8mb4_general_ci DEFAULT '0' COMMENT '删除标志（0代表存在 1代表删除）',
  `create_dept` bigint DEFAULT NULL COMMENT '创建部门',
  `create_by` bigint DEFAULT NULL COMMENT '创建者',
  `create_time` datetime DEFAULT NULL COMMENT '创建时间',
  `update_by` bigint DEFAULT NULL COMMENT '更新者',
  `update_time` datetime DEFAULT NULL COMMENT '更新时间',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='系统授权表';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `sys_client`
--

LOCK TABLES `sys_client` WRITE;
/*!40000 ALTER TABLE `sys_client` DISABLE KEYS */;
INSERT INTO `sys_client` VALUES (1762000000000000001,'e5cd7e4891bf95d1d19206ce24a7b32e','pc','pc123','password,social','pc',NULL,NULL,1800,604800,'0','0',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',1761100000000000001,'2026-09-08 11:29:20'),(1762000000000000002,'428a8310cd442757ae699df5d894f051','app','app123','password,sms,social','android','/app/**',NULL,1800,604800,'0','0',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',1761100000000000001,'2026-09-08 11:29:20');
/*!40000 ALTER TABLE `sys_client` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `sys_config`
--

DROP TABLE IF EXISTS `sys_config`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `sys_config` (
  `config_id` bigint NOT NULL COMMENT '参数主键',
  `config_name` varchar(100) COLLATE utf8mb4_general_ci DEFAULT '' COMMENT '参数名称',
  `config_key` varchar(100) COLLATE utf8mb4_general_ci DEFAULT '' COMMENT '参数键名',
  `config_value` varchar(500) COLLATE utf8mb4_general_ci DEFAULT '' COMMENT '参数键值',
  `config_type` char(1) COLLATE utf8mb4_general_ci DEFAULT 'N' COMMENT '系统内置（Y是 N否）',
  `create_dept` bigint DEFAULT NULL COMMENT '创建部门',
  `create_by` bigint DEFAULT NULL COMMENT '创建者',
  `create_time` datetime DEFAULT NULL COMMENT '创建时间',
  `update_by` bigint DEFAULT NULL COMMENT '更新者',
  `update_time` datetime DEFAULT NULL COMMENT '更新时间',
  `remark` varchar(500) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '备注',
  PRIMARY KEY (`config_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='参数配置表';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `sys_config`
--

LOCK TABLES `sys_config` WRITE;
/*!40000 ALTER TABLE `sys_config` DISABLE KEYS */;
INSERT INTO `sys_config` VALUES (1761700000000000001,'用户管理-账号初始密码','sys.user.initPassword','123456','Y',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,'初始化密码 123456'),(1761700000000000002,'账号自助-是否开启用户注册功能','sys.account.registerUser','false','Y',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,'是否开启注册用户功能（true开启，false关闭）'),(1761700000000000003,'OSS预览列表资源开关','sys.oss.previewListResource','true','Y',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,'true:开启, false:关闭');
/*!40000 ALTER TABLE `sys_config` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `sys_dept`
--

DROP TABLE IF EXISTS `sys_dept`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `sys_dept` (
  `dept_id` bigint NOT NULL COMMENT '部门id',
  `parent_id` bigint DEFAULT '0' COMMENT '父部门id',
  `ancestors` varchar(500) COLLATE utf8mb4_general_ci DEFAULT '' COMMENT '祖级列表',
  `dept_name` varchar(30) COLLATE utf8mb4_general_ci DEFAULT '' COMMENT '部门名称',
  `dept_category` varchar(100) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '部门类别编码',
  `order_num` int DEFAULT '0' COMMENT '显示顺序',
  `leader` bigint DEFAULT NULL COMMENT '负责人',
  `phone` varchar(11) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '联系电话',
  `email` varchar(50) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '邮箱',
  `status` char(1) COLLATE utf8mb4_general_ci DEFAULT '0' COMMENT '部门状态（0正常 1停用）',
  `del_flag` char(1) COLLATE utf8mb4_general_ci DEFAULT '0' COMMENT '删除标志（0代表存在 1代表删除）',
  `create_dept` bigint DEFAULT NULL COMMENT '创建部门',
  `create_by` bigint DEFAULT NULL COMMENT '创建者',
  `create_time` datetime DEFAULT NULL COMMENT '创建时间',
  `update_by` bigint DEFAULT NULL COMMENT '更新者',
  `update_time` datetime DEFAULT NULL COMMENT '更新时间',
  PRIMARY KEY (`dept_id`),
  KEY `idx_sys_dept_parent_id` (`parent_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='部门表';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `sys_dept`
--

LOCK TABLES `sys_dept` WRITE;
/*!40000 ALTER TABLE `sys_dept` DISABLE KEYS */;
INSERT INTO `sys_dept` VALUES (1761000000000000100,0,'0','XXX科技',NULL,0,NULL,'15888888888','xxx@qq.com','0','0',1761000000000000103,1761100000000000001,'2026-09-08 11:29:18',NULL,NULL),(1761000000000000101,1761000000000000100,'0,1761000000000000100','深圳总公司',NULL,1,NULL,'15888888888','xxx@qq.com','0','0',1761000000000000103,1761100000000000001,'2026-09-08 11:29:18',NULL,NULL),(1761000000000000102,1761000000000000100,'0,1761000000000000100','长沙分公司',NULL,2,NULL,'15888888888','xxx@qq.com','0','0',1761000000000000103,1761100000000000001,'2026-09-08 11:29:18',NULL,NULL),(1761000000000000103,1761000000000000101,'0,1761000000000000100,1761000000000000101','研发部门',NULL,1,1761100000000000001,'15888888888','xxx@qq.com','0','0',1761000000000000103,1761100000000000001,'2026-09-08 11:29:18',NULL,NULL),(1761000000000000104,1761000000000000101,'0,1761000000000000100,1761000000000000101','市场部门',NULL,2,NULL,'15888888888','xxx@qq.com','0','0',1761000000000000103,1761100000000000001,'2026-09-08 11:29:18',NULL,NULL),(1761000000000000105,1761000000000000101,'0,1761000000000000100,1761000000000000101','测试部门',NULL,3,NULL,'15888888888','xxx@qq.com','0','0',1761000000000000103,1761100000000000001,'2026-09-08 11:29:18',NULL,NULL),(1761000000000000106,1761000000000000101,'0,1761000000000000100,1761000000000000101','财务部门',NULL,4,NULL,'15888888888','xxx@qq.com','0','0',1761000000000000103,1761100000000000001,'2026-09-08 11:29:18',NULL,NULL),(1761000000000000107,1761000000000000101,'0,1761000000000000100,1761000000000000101','运维部门',NULL,5,NULL,'15888888888','xxx@qq.com','0','0',1761000000000000103,1761100000000000001,'2026-09-08 11:29:18',NULL,NULL),(1761000000000000108,1761000000000000102,'0,1761000000000000100,1761000000000000102','市场部门',NULL,1,NULL,'15888888888','xxx@qq.com','0','0',1761000000000000103,1761100000000000001,'2026-09-08 11:29:18',NULL,NULL),(1761000000000000109,1761000000000000102,'0,1761000000000000100,1761000000000000102','财务部门',NULL,2,NULL,'15888888888','xxx@qq.com','0','0',1761000000000000103,1761100000000000001,'2026-09-08 11:29:18',NULL,NULL);
/*!40000 ALTER TABLE `sys_dept` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `sys_device_telemetry`
--

DROP TABLE IF EXISTS `sys_device_telemetry`;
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
) ENGINE=InnoDB AUTO_INCREMENT=33 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='????????';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `sys_device_telemetry`
--

LOCK TABLES `sys_device_telemetry` WRITE;
/*!40000 ALTER TABLE `sys_device_telemetry` DISABLE KEYS */;
INSERT INTO `sys_device_telemetry` VALUES (4,'gomanege-test','telemetry','{\"type\": \"TELEMETRY\", \"unit\": \"nT\", \"value\": 51236.1, \"quality\": \"GOOD\", \"deviceId\": \"gomanege-test\", \"pointCode\": \"mag-bx\", \"pointName\": \"磁场Bx\", \"timestamp\": 1791384780538}','2026-10-07 22:53:00.538','2026-10-07 22:53:00'),(5,'gomanege-test','telemetry','{\"type\": \"TELEMETRY\", \"unit\": \"nT\", \"value\": 21568.8, \"quality\": \"GOOD\", \"deviceId\": \"gomanege-test\", \"pointCode\": \"mag-by\", \"pointName\": \"磁场By\", \"timestamp\": 1791384780538}','2026-10-07 22:53:00.538','2026-10-07 22:53:00'),(6,'gomanege-test','telemetry','{\"type\": \"TELEMETRY\", \"unit\": \"nT\", \"value\": 43122.4, \"quality\": \"GOOD\", \"deviceId\": \"gomanege-test\", \"pointCode\": \"mag-bz\", \"pointName\": \"磁场Bz\", \"timestamp\": 1791384780538}','2026-10-07 22:53:00.538','2026-10-07 22:53:00'),(7,'gomanege-test','telemetry','{\"type\": \"TELEMETRY\", \"unit\": \"nT\", \"value\": 68003.9, \"quality\": \"GOOD\", \"deviceId\": \"gomanege-test\", \"pointCode\": \"mag-|b|\", \"pointName\": \"总磁场\", \"timestamp\": 1791384780538}','2026-10-07 22:53:00.538','2026-10-07 22:53:00'),(8,'gomanege-test','telemetry','{\"type\": \"TELEMETRY\", \"unit\": \"%\", \"value\": 96.5, \"quality\": \"GOOD\", \"deviceId\": \"gomanege-test\", \"pointCode\": \"battery\", \"pointName\": \"电量\", \"timestamp\": 1791385652174}','2026-10-07 23:07:32.174','2026-10-07 23:07:32'),(9,'gomanege-test','telemetry','{\"type\": \"TELEMETRY\", \"unit\": \"dBm\", \"value\": -65, \"quality\": \"GOOD\", \"deviceId\": \"gomanege-test\", \"pointCode\": \"signal\", \"pointName\": \"信号\", \"timestamp\": 1791385652174}','2026-10-07 23:07:32.174','2026-10-07 23:07:32'),(10,'gomanege-test','telemetry','{\"type\": \"TELEMETRY\", \"unit\": null, \"value\": \"v3.2\", \"quality\": \"GOOD\", \"deviceId\": \"gomanege-test\", \"pointCode\": \"map-version\", \"pointName\": \"磁图版本\", \"timestamp\": 1791385652174}','2026-10-07 23:07:32.174','2026-10-07 23:07:32'),(11,'gomanege-test','telemetry','{\"type\": \"TELEMETRY\", \"unit\": \"nT\", \"value\": 51236.1, \"quality\": \"GOOD\", \"deviceId\": \"gomanege-test\", \"pointCode\": \"mag-bx\", \"pointName\": \"磁场Bx\", \"timestamp\": 1791385652184}','2026-10-07 23:07:32.184','2026-10-07 23:07:32'),(12,'gomanege-test','telemetry','{\"type\": \"TELEMETRY\", \"unit\": \"deg\", \"value\": 39.9012, \"quality\": \"GOOD\", \"deviceId\": \"gomanege-test\", \"pointCode\": \"gnss-lat\", \"pointName\": \"纬度\", \"timestamp\": 1791385652187}','2026-10-07 23:07:32.187','2026-10-07 23:07:32'),(13,'gomanege-test','telemetry','{\"type\": \"TELEMETRY\", \"unit\": null, \"value\": \"M-1001\", \"quality\": \"GOOD\", \"deviceId\": \"gomanege-test\", \"pointCode\": \"mission-id\", \"pointName\": \"任务ID\", \"timestamp\": 1791385652174}','2026-10-07 23:07:32.174','2026-10-07 23:07:32'),(14,'gomanege-test','telemetry','{\"type\": \"TELEMETRY\", \"unit\": \"nT\", \"value\": 21568.8, \"quality\": \"GOOD\", \"deviceId\": \"gomanege-test\", \"pointCode\": \"mag-by\", \"pointName\": \"磁场By\", \"timestamp\": 1791385652184}','2026-10-07 23:07:32.184','2026-10-07 23:07:32'),(15,'gomanege-test','telemetry','{\"type\": \"TELEMETRY\", \"unit\": \"deg\", \"value\": 116.3974, \"quality\": \"GOOD\", \"deviceId\": \"gomanege-test\", \"pointCode\": \"gnss-lon\", \"pointName\": \"经度\", \"timestamp\": 1791385652187}','2026-10-07 23:07:32.187','2026-10-07 23:07:32'),(16,'gomanege-test','telemetry','{\"type\": \"TELEMETRY\", \"unit\": \"m\", \"value\": 50.2, \"quality\": \"GOOD\", \"deviceId\": \"gomanege-test\", \"pointCode\": \"gnss-alt\", \"pointName\": \"高度\", \"timestamp\": 1791385652187}','2026-10-07 23:07:32.187','2026-10-07 23:07:32'),(17,'gomanege-test','telemetry','{\"type\": \"TELEMETRY\", \"unit\": \"nT\", \"value\": 43122.4, \"quality\": \"GOOD\", \"deviceId\": \"gomanege-test\", \"pointCode\": \"mag-bz\", \"pointName\": \"磁场Bz\", \"timestamp\": 1791385652184}','2026-10-07 23:07:32.184','2026-10-07 23:07:32'),(18,'gomanege-test','telemetry','{\"type\": \"TELEMETRY\", \"unit\": \"nT\", \"value\": 68003.9, \"quality\": \"GOOD\", \"deviceId\": \"gomanege-test\", \"pointCode\": \"mag-|b|\", \"pointName\": \"总磁场\", \"timestamp\": 1791385652184}','2026-10-07 23:07:32.184','2026-10-07 23:07:32'),(19,'gomanege-test','telemetry','{\"type\": \"TELEMETRY\", \"unit\": \"deg\", \"value\": 182.5, \"quality\": \"GOOD\", \"deviceId\": \"gomanege-test\", \"pointCode\": \"gnss-hdg\", \"pointName\": \"航向\", \"timestamp\": 1791385652187}','2026-10-07 23:07:32.187','2026-10-07 23:07:32'),(20,'gomanege-test','magnetic','{\"type\": \"MAGNETIC\", \"unit\": \"nT\", \"value\": 51300.2, \"quality\": \"GOOD\", \"deviceId\": \"gomanege-test\", \"pointCode\": \"mag-bx\", \"pointName\": \"磁场Bx\", \"timestamp\": 1791385798417}','2026-10-07 23:09:58.417','2026-10-07 23:09:58'),(21,'gomanege-test','magnetic','{\"type\": \"MAGNETIC\", \"unit\": \"nT\", \"value\": 21600.4, \"quality\": \"GOOD\", \"deviceId\": \"gomanege-test\", \"pointCode\": \"mag-by\", \"pointName\": \"磁场By\", \"timestamp\": 1791385798417}','2026-10-07 23:09:58.417','2026-10-07 23:09:58'),(22,'gomanege-test','magnetic','{\"type\": \"MAGNETIC\", \"unit\": \"nT\", \"value\": 43200.7, \"quality\": \"GOOD\", \"deviceId\": \"gomanege-test\", \"pointCode\": \"mag-bz\", \"pointName\": \"磁场Bz\", \"timestamp\": 1791385798417}','2026-10-07 23:09:58.417','2026-10-07 23:09:58'),(23,'gomanege-test','magnetic','{\"type\": \"MAGNETIC\", \"unit\": \"nT\", \"value\": 68100.1, \"quality\": \"GOOD\", \"deviceId\": \"gomanege-test\", \"pointCode\": \"mag-|b|\", \"pointName\": \"总磁场\", \"timestamp\": 1791385798417}','2026-10-07 23:09:58.417','2026-10-07 23:09:58'),(24,'UAV-001','telemetry','{\"type\": \"TELEMETRY\", \"unit\": null, \"value\": 45000, \"quality\": \"GOOD\", \"deviceId\": \"UAV-001\", \"pointCode\": \"mag-bx\", \"pointName\": null, \"timestamp\": 1791507247346}','2026-10-09 08:54:07.346','2026-10-09 08:54:07'),(29,'demo-dev','magnetic','{\"type\": \"MAGNETIC\", \"unit\": \"nT\", \"value\": 123.4, \"quality\": \"GOOD\", \"deviceId\": \"demo-dev\", \"pointCode\": \"mag-bx\", \"pointName\": \"磁场Bx\", \"timestamp\": 1791779989616}','2026-10-12 12:39:49.616','2026-10-12 12:39:49'),(30,'demo-dev','magnetic','{\"type\": \"MAGNETIC\", \"unit\": \"nT\", \"value\": 456.7, \"quality\": \"GOOD\", \"deviceId\": \"demo-dev\", \"pointCode\": \"mag-by\", \"pointName\": \"磁场By\", \"timestamp\": 1791779989616}','2026-10-12 12:39:49.616','2026-10-12 12:39:49'),(31,'demo-dev','magnetic','{\"type\": \"MAGNETIC\", \"unit\": \"nT\", \"value\": 789, \"quality\": \"GOOD\", \"deviceId\": \"demo-dev\", \"pointCode\": \"mag-bz\", \"pointName\": \"磁场Bz\", \"timestamp\": 1791779989616}','2026-10-12 12:39:49.616','2026-10-12 12:39:49'),(32,'demo-dev','magnetic','{\"type\": \"MAGNETIC\", \"unit\": \"nT\", \"value\": 1234.5, \"quality\": \"GOOD\", \"deviceId\": \"demo-dev\", \"pointCode\": \"mag-|b|\", \"pointName\": \"总磁场\", \"timestamp\": 1791779989616}','2026-10-12 12:39:49.616','2026-10-12 12:39:49');
/*!40000 ALTER TABLE `sys_device_telemetry` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `sys_dict_data`
--

DROP TABLE IF EXISTS `sys_dict_data`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `sys_dict_data` (
  `dict_code` bigint NOT NULL COMMENT '字典编码',
  `dict_sort` int DEFAULT '0' COMMENT '字典排序',
  `dict_label` varchar(100) COLLATE utf8mb4_general_ci DEFAULT '' COMMENT '字典标签',
  `dict_value` varchar(100) COLLATE utf8mb4_general_ci DEFAULT '' COMMENT '字典键值',
  `dict_type` varchar(100) COLLATE utf8mb4_general_ci DEFAULT '' COMMENT '字典类型',
  `css_class` varchar(100) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '样式属性（其他样式扩展）',
  `list_class` varchar(100) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '表格回显样式',
  `is_default` char(1) COLLATE utf8mb4_general_ci DEFAULT 'N' COMMENT '是否默认（Y是 N否）',
  `create_dept` bigint DEFAULT NULL COMMENT '创建部门',
  `create_by` bigint DEFAULT NULL COMMENT '创建者',
  `create_time` datetime DEFAULT NULL COMMENT '创建时间',
  `update_by` bigint DEFAULT NULL COMMENT '更新者',
  `update_time` datetime DEFAULT NULL COMMENT '更新时间',
  `remark` varchar(500) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '备注',
  PRIMARY KEY (`dict_code`),
  KEY `idx_sys_dict_data_type` (`dict_type`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='字典数据表';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `sys_dict_data`
--

LOCK TABLES `sys_dict_data` WRITE;
/*!40000 ALTER TABLE `sys_dict_data` DISABLE KEYS */;
INSERT INTO `sys_dict_data` VALUES (1761600000000000001,1,'男','0','sys_user_gender','','','Y',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,'性别男'),(1761600000000000002,2,'女','1','sys_user_gender','','','N',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,'性别女'),(1761600000000000003,3,'未知','2','sys_user_gender','','','N',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,'性别未知'),(1761600000000000004,1,'显示','0','sys_show_hide','','primary','Y',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,'显示菜单'),(1761600000000000005,2,'隐藏','1','sys_show_hide','','danger','N',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,'隐藏菜单'),(1761600000000000006,1,'正常','0','sys_normal_disable','','primary','Y',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,'正常状态'),(1761600000000000007,2,'停用','1','sys_normal_disable','','danger','N',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,'停用状态'),(1761600000000000012,1,'是','Y','sys_yes_no','','primary','Y',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,'系统默认是'),(1761600000000000013,2,'否','N','sys_yes_no','','danger','N',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,'系统默认否'),(1761600000000000014,1,'通知','1','sys_notice_type','','warning','Y',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,'通知'),(1761600000000000015,2,'公告','2','sys_notice_type','','success','N',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,'公告'),(1761600000000000016,1,'正常','0','sys_notice_status','','primary','Y',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,'正常状态'),(1761600000000000017,2,'关闭','1','sys_notice_status','','danger','N',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,'关闭状态'),(1761600000000000018,1,'新增','1','sys_oper_type','','info','N',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,'新增操作'),(1761600000000000019,2,'修改','2','sys_oper_type','','info','N',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,'修改操作'),(1761600000000000020,3,'删除','3','sys_oper_type','','danger','N',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,'删除操作'),(1761600000000000021,4,'授权','4','sys_oper_type','','primary','N',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,'授权操作'),(1761600000000000022,5,'导出','5','sys_oper_type','','warning','N',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,'导出操作'),(1761600000000000023,6,'导入','6','sys_oper_type','','warning','N',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,'导入操作'),(1761600000000000024,7,'强退','7','sys_oper_type','','danger','N',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,'强退操作'),(1761600000000000025,8,'生成代码','8','sys_oper_type','','warning','N',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,'生成操作'),(1761600000000000026,9,'清空数据','9','sys_oper_type','','danger','N',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,'清空操作'),(1761600000000000027,1,'成功','0','sys_common_status','','primary','N',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,'正常状态'),(1761600000000000028,2,'失败','1','sys_common_status','','danger','N',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,'停用状态'),(1761600000000000029,99,'其他','0','sys_oper_type','','info','N',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,'其他操作'),(1761600000000000030,0,'密码认证','password','sys_grant_type','el-check-tag','default','N',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,'密码认证'),(1761600000000000031,0,'短信认证','sms','sys_grant_type','el-check-tag','default','N',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,'短信认证'),(1761600000000000032,0,'邮件认证','email','sys_grant_type','el-check-tag','default','N',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,'邮件认证'),(1761600000000000033,0,'小程序认证','xcx','sys_grant_type','el-check-tag','default','N',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,'小程序认证'),(1761600000000000034,0,'三方登录认证','social','sys_grant_type','el-check-tag','default','N',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,'三方登录认证'),(1761600000000000035,0,'PC','pc','sys_device_type','','default','N',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,'PC'),(1761600000000000036,0,'安卓','android','sys_device_type','','default','N',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,'安卓'),(1761600000000000037,0,'iOS','ios','sys_device_type','','default','N',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,'iOS'),(1761600000000000038,0,'小程序','xcx','sys_device_type','','default','N',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,'小程序'),(1761600000000000039,1,'已撤销','cancel','wf_business_status','','danger','N',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,'已撤销'),(1761600000000000040,2,'草稿','draft','wf_business_status','','info','N',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,'草稿'),(1761600000000000041,3,'待审核','waiting','wf_business_status','','primary','N',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,'待审核'),(1761600000000000042,4,'已完成','finish','wf_business_status','','success','N',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,'已完成'),(1761600000000000043,5,'已作废','invalid','wf_business_status','','danger','N',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,'已作废'),(1761600000000000044,6,'已退回','back','wf_business_status','','danger','N',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,'已退回'),(1761600000000000045,7,'已终止','termination','wf_business_status','','danger','N',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,'已终止'),(1761600000000000046,1,'自定义表单','static','wf_form_type','','success','N',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,'自定义表单'),(1761600000000000047,2,'动态表单','dynamic','wf_form_type','','primary','N',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,'动态表单'),(1761600000000000048,1,'撤销','cancel','wf_task_status','','danger','N',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,'撤销'),(1761600000000000049,2,'通过','pass','wf_task_status','','success','N',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,'通过'),(1761600000000000050,3,'待审核','waiting','wf_task_status','','primary','N',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,'待审核'),(1761600000000000051,4,'作废','invalid','wf_task_status','','danger','N',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,'作废'),(1761600000000000052,5,'退回','back','wf_task_status','','danger','N',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,'退回'),(1761600000000000053,6,'终止','termination','wf_task_status','','danger','N',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,'终止'),(1761600000000000054,7,'转办','transfer','wf_task_status','','primary','N',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,'转办'),(1761600000000000055,8,'委托','depute','wf_task_status','','primary','N',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,'委托'),(1761600000000000056,9,'抄送','copy','wf_task_status','','primary','N',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,'抄送'),(1761600000000000057,10,'加签','sign','wf_task_status','','primary','N',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,'加签'),(1761600000000000058,11,'减签','sign_off','wf_task_status','','danger','N',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,'减签'),(1761600000000000059,11,'超时','timeout','wf_task_status','','danger','N',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,'超时'),(1773000000000010066,10,'适飞空域','flyable_zone','mag_gis_airspace_control','#00e676','success','N',1761000000000000103,1761100000000000001,'2026-10-11 13:33:08',NULL,NULL,'{\"geom\":\"面\",\"demo\":true,\"restrict\":false,\"color\":\"#00e676\",\"icon\":\"⛔\",\"categoryCn\":\"空域管控\"}'),(1773000000000010067,20,'禁飞区/管制空域','restricted_zone','mag_gis_airspace_control','#f85149','danger','N',1761000000000000103,1761100000000000001,'2026-10-11 13:33:08',NULL,NULL,'{\"geom\":\"面\",\"demo\":true,\"restrict\":true,\"color\":\"#f85149\",\"icon\":\"⛔\",\"categoryCn\":\"空域管控\"}'),(1773000000000010068,30,'临时禁飞区','temp_restricted_zone','mag_gis_airspace_control','#ff5252','danger','N',1761000000000000103,1761100000000000001,'2026-10-11 13:33:08',NULL,NULL,'{\"geom\":\"面\",\"demo\":true,\"restrict\":true,\"color\":\"#ff5252\",\"icon\":\"⛔\",\"categoryCn\":\"空域管控\"}'),(1773000000000010069,40,'管制空域','controlled_airspace','mag_gis_airspace_control','','default','N',1761000000000000103,1761100000000000001,'2026-10-11 13:33:08',NULL,NULL,'{\"geom\":\"面\",\"demo\":false,\"restrict\":false,\"icon\":\"⛔\",\"categoryCn\":\"空域管控\"}'),(1773000000000010070,50,'机场净空保护区','airport_clearance','mag_gis_airspace_control','','default','N',1761000000000000103,1761100000000000001,'2026-10-11 13:33:08',NULL,NULL,'{\"geom\":\"面\",\"demo\":false,\"restrict\":false,\"icon\":\"⛔\",\"categoryCn\":\"空域管控\"}'),(1773000000000010071,60,'军事禁区','military_zone','mag_gis_airspace_control','','danger','N',1761000000000000103,1761100000000000001,'2026-10-11 13:33:08',NULL,NULL,'{\"geom\":\"面\",\"demo\":false,\"restrict\":true,\"icon\":\"⛔\",\"categoryCn\":\"空域管控\"}'),(1773000000000010072,70,'重点目标防护区','key_target_zone','mag_gis_airspace_control','','default','N',1761000000000000103,1761100000000000001,'2026-10-11 13:33:08',NULL,NULL,'{\"geom\":\"面\",\"demo\":false,\"restrict\":false,\"icon\":\"⛔\",\"categoryCn\":\"空域管控\"}'),(1773000000000010073,80,'铁路/高压沿线管制带','linear_control_buffer','mag_gis_airspace_control','','default','N',1761000000000000103,1761100000000000001,'2026-10-11 13:33:08',NULL,NULL,'{\"geom\":\"线+缓冲\",\"demo\":false,\"restrict\":false,\"icon\":\"⛔\",\"categoryCn\":\"空域管控\"}'),(1773000000000010074,90,'电子围栏','geo_fence','mag_gis_airspace_control','#ffc107','danger','N',1761000000000000103,1761100000000000001,'2026-10-11 13:33:08',NULL,NULL,'{\"geom\":\"面+缓冲\",\"demo\":true,\"restrict\":true,\"color\":\"#ffc107\",\"icon\":\"⛔\",\"categoryCn\":\"空域管控\"}'),(1773000000000010075,100,'限高区','altitude_limit_zone','mag_gis_airspace_control','#8b949e','success','N',1761000000000000103,1761100000000000001,'2026-10-11 13:33:08',NULL,NULL,'{\"geom\":\"面\",\"demo\":true,\"restrict\":false,\"color\":\"#8b949e\",\"icon\":\"⛔\",\"categoryCn\":\"空域管控\"}'),(1773000000000010076,110,'临时空域申请范围','temp_airspace_apply','mag_gis_airspace_control','','default','N',1761000000000000103,1761100000000000001,'2026-10-11 13:33:08',NULL,NULL,'{\"geom\":\"面\",\"demo\":false,\"restrict\":false,\"icon\":\"⛔\",\"categoryCn\":\"空域管控\"}'),(1773000000000010077,10,'起降点','airport_point','mag_gis_flight_facility','#3fb950','success','N',1761000000000000103,1761100000000000001,'2026-10-11 13:33:08',NULL,NULL,'{\"geom\":\"点\",\"demo\":true,\"restrict\":false,\"color\":\"#3fb950\",\"icon\":\"🛬\",\"categoryCn\":\"飞行保障设施\"}'),(1773000000000010078,20,'垂直起降场','vertiport','mag_gis_flight_facility','','default','N',1761000000000000103,1761100000000000001,'2026-10-11 13:33:08',NULL,NULL,'{\"geom\":\"面\",\"demo\":false,\"restrict\":false,\"icon\":\"🛬\",\"categoryCn\":\"飞行保障设施\"}'),(1773000000000010079,30,'机库/停机坪','hangar_apron','mag_gis_flight_facility','','default','N',1761000000000000103,1761100000000000001,'2026-10-11 13:33:08',NULL,NULL,'{\"geom\":\"面\",\"demo\":false,\"restrict\":false,\"icon\":\"🛬\",\"categoryCn\":\"飞行保障设施\"}'),(1773000000000010080,40,'充电/换电设施','charge_station','mag_gis_flight_facility','','default','N',1761000000000000103,1761100000000000001,'2026-10-11 13:33:08',NULL,NULL,'{\"geom\":\"点\",\"demo\":false,\"restrict\":false,\"icon\":\"🛬\",\"categoryCn\":\"飞行保障设施\"}'),(1773000000000010081,50,'应急迫降点','emergency_landing','mag_gis_flight_facility','','default','N',1761000000000000103,1761100000000000001,'2026-10-11 13:33:08',NULL,NULL,'{\"geom\":\"点\",\"demo\":false,\"restrict\":false,\"icon\":\"🛬\",\"categoryCn\":\"飞行保障设施\"}'),(1773000000000010082,60,'CNS 监视设施','cns_facility','mag_gis_flight_facility','','default','N',1761000000000000103,1761100000000000001,'2026-10-11 13:33:08',NULL,NULL,'{\"geom\":\"点\",\"demo\":false,\"restrict\":false,\"icon\":\"🛬\",\"categoryCn\":\"飞行保障设施\"}'),(1773000000000010083,70,'气象观测站','weather_station','mag_gis_flight_facility','','default','N',1761000000000000103,1761100000000000001,'2026-10-11 13:33:08',NULL,NULL,'{\"geom\":\"点\",\"demo\":false,\"restrict\":false,\"icon\":\"🛬\",\"categoryCn\":\"飞行保障设施\"}'),(1773000000000010084,80,'5G/卫星通信基站','comm_base','mag_gis_flight_facility','','default','N',1761000000000000103,1761100000000000001,'2026-10-11 13:33:08',NULL,NULL,'{\"geom\":\"点\",\"demo\":false,\"restrict\":false,\"icon\":\"🛬\",\"categoryCn\":\"飞行保障设施\"}'),(1773000000000010085,90,'USS 边缘计算节点','uss_edge','mag_gis_flight_facility','','default','N',1761000000000000103,1761100000000000001,'2026-10-11 13:33:08',NULL,NULL,'{\"geom\":\"点\",\"demo\":false,\"restrict\":false,\"icon\":\"🛬\",\"categoryCn\":\"飞行保障设施\"}'),(1773000000000010086,100,'维修保障设施','maint_facility','mag_gis_flight_facility','','default','N',1761000000000000103,1761100000000000001,'2026-10-11 13:33:08',NULL,NULL,'{\"geom\":\"点/面\",\"demo\":false,\"restrict\":false,\"icon\":\"🛬\",\"categoryCn\":\"飞行保障设施\"}'),(1773000000000010087,10,'固定低空航路','fixed_airway','mag_gis_traffic_network','#58a6ff','success','N',1761000000000000103,1761100000000000001,'2026-10-11 13:33:08',NULL,NULL,'{\"geom\":\"3D线\",\"demo\":true,\"restrict\":false,\"color\":\"#58a6ff\",\"icon\":\"🛤\",\"categoryCn\":\"低空交通网络\"}'),(1773000000000010088,20,'作业航线','operation_route','mag_gis_traffic_network','#d29922','success','N',1761000000000000103,1761100000000000001,'2026-10-11 13:33:08',NULL,NULL,'{\"geom\":\"3D线\",\"demo\":true,\"restrict\":false,\"color\":\"#d29922\",\"icon\":\"🛤\",\"categoryCn\":\"低空交通网络\"}'),(1773000000000010089,30,'航线走廊/UAM','airway_corridor','mag_gis_traffic_network','#3fb950','success','N',1761000000000000103,1761100000000000001,'2026-10-11 13:33:08',NULL,NULL,'{\"geom\":\"3D线\",\"demo\":true,\"restrict\":false,\"color\":\"#3fb950\",\"icon\":\"🛤\",\"categoryCn\":\"低空交通网络\"}'),(1773000000000010090,40,'进离场程序','access_procedure','mag_gis_traffic_network','','default','N',1761000000000000103,1761100000000000001,'2026-10-11 13:33:08',NULL,NULL,'{\"geom\":\"3D线\",\"demo\":false,\"restrict\":false,\"icon\":\"🛤\",\"categoryCn\":\"低空交通网络\"}'),(1773000000000010091,50,'垂直分层单元','vertical_layer_unit','mag_gis_traffic_network','','default','N',1761000000000000103,1761100000000000001,'2026-10-11 13:33:08',NULL,NULL,'{\"geom\":\"3D体\",\"demo\":false,\"restrict\":false,\"icon\":\"🛤\",\"categoryCn\":\"低空交通网络\"}'),(1773000000000010092,60,'北斗网格单元','beidou_grid_cell','mag_gis_traffic_network','','default','N',1761000000000000103,1761100000000000001,'2026-10-11 13:33:08',NULL,NULL,'{\"geom\":\"3D体\",\"demo\":false,\"restrict\":false,\"icon\":\"🛤\",\"categoryCn\":\"低空交通网络\"}'),(1773000000000010093,70,'备用/应急航线','emergency_route','mag_gis_traffic_network','','default','N',1761000000000000103,1761100000000000001,'2026-10-11 13:33:08',NULL,NULL,'{\"geom\":\"3D线\",\"demo\":false,\"restrict\":false,\"icon\":\"🛤\",\"categoryCn\":\"低空交通网络\"}'),(1773000000000010094,80,'转场航线','transfer_route','mag_gis_traffic_network','','default','N',1761000000000000103,1761100000000000001,'2026-10-11 13:33:08',NULL,NULL,'{\"geom\":\"3D线\",\"demo\":false,\"restrict\":false,\"icon\":\"🛤\",\"categoryCn\":\"低空交通网络\"}'),(1773000000000010095,10,'电磁敏感区','em_sensitive_zone','mag_gis_env_risk','#b388ff','success','N',1761000000000000103,1761100000000000001,'2026-10-11 13:33:08',NULL,NULL,'{\"geom\":\"面+缓冲\",\"demo\":true,\"restrict\":false,\"color\":\"#b388ff\",\"icon\":\"⚡\",\"categoryCn\":\"环境与风险\"}'),(1773000000000010096,20,'人口密集区','dense_population','mag_gis_env_risk','','default','N',1761000000000000103,1761100000000000001,'2026-10-11 13:33:08',NULL,NULL,'{\"geom\":\"面\",\"demo\":false,\"restrict\":false,\"icon\":\"⚡\",\"categoryCn\":\"环境与风险\"}'),(1773000000000010097,30,'人口稀疏区','sparse_population','mag_gis_env_risk','','default','N',1761000000000000103,1761100000000000001,'2026-10-11 13:33:08',NULL,NULL,'{\"geom\":\"面\",\"demo\":false,\"restrict\":false,\"icon\":\"⚡\",\"categoryCn\":\"环境与风险\"}'),(1773000000000010098,40,'高层建筑群','building_cluster','mag_gis_env_risk','','default','N',1761000000000000103,1761100000000000001,'2026-10-11 13:33:08',NULL,NULL,'{\"geom\":\"3D体\",\"demo\":false,\"restrict\":false,\"icon\":\"⚡\",\"categoryCn\":\"环境与风险\"}'),(1773000000000010099,50,'气象风险区','weather_risk_zone','mag_gis_env_risk','','default','N',1761000000000000103,1761100000000000001,'2026-10-11 13:33:08',NULL,NULL,'{\"geom\":\"面\",\"demo\":false,\"restrict\":false,\"icon\":\"⚡\",\"categoryCn\":\"环境与风险\"}'),(1773000000000010100,60,'地形复杂区','terrain_complex','mag_gis_env_risk','','default','N',1761000000000000103,1761100000000000001,'2026-10-11 13:33:08',NULL,NULL,'{\"geom\":\"面\",\"demo\":false,\"restrict\":false,\"icon\":\"⚡\",\"categoryCn\":\"环境与风险\"}'),(1773000000000010101,70,'森林防火区','forest_fire_zone','mag_gis_env_risk','','default','N',1761000000000000103,1761100000000000001,'2026-10-11 13:33:08',NULL,NULL,'{\"geom\":\"面\",\"demo\":false,\"restrict\":false,\"icon\":\"⚡\",\"categoryCn\":\"环境与风险\"}'),(1773000000000010102,80,'水源地/自然保护区','water_source','mag_gis_env_risk','','default','N',1761000000000000103,1761100000000000001,'2026-10-11 13:33:08',NULL,NULL,'{\"geom\":\"面\",\"demo\":false,\"restrict\":false,\"icon\":\"⚡\",\"categoryCn\":\"环境与风险\"}'),(1773000000000010103,90,'文物/纪念地保护区','heritage_zone','mag_gis_env_risk','','default','N',1761000000000000103,1761100000000000001,'2026-10-11 13:33:08',NULL,NULL,'{\"geom\":\"面\",\"demo\":false,\"restrict\":false,\"icon\":\"⚡\",\"categoryCn\":\"环境与风险\"}'),(1773000000000010104,10,'项目区域','project_area','mag_gis_geo_base','#58a6ff','success','N',1761000000000000103,1761100000000000001,'2026-10-11 13:33:08',NULL,NULL,'{\"geom\":\"面\",\"demo\":true,\"restrict\":false,\"color\":\"#58a6ff\",\"icon\":\"🗺\",\"categoryCn\":\"基础地理底座\"}'),(1773000000000010105,20,'实景三维模型','mesh_3d','mag_gis_geo_base','','default','N',1761000000000000103,1761100000000000001,'2026-10-11 13:33:08',NULL,NULL,'{\"geom\":\"Mesh\",\"demo\":false,\"restrict\":false,\"icon\":\"🗺\",\"categoryCn\":\"基础地理底座\"}'),(1773000000000010106,30,'DEM/DSM 栅格','dem_dsm','mag_gis_geo_base','','default','N',1761000000000000103,1761100000000000001,'2026-10-11 13:33:08',NULL,NULL,'{\"geom\":\"栅格\",\"demo\":false,\"restrict\":false,\"icon\":\"🗺\",\"categoryCn\":\"基础地理底座\"}'),(1773000000000010107,40,'行政区划边界','admin_boundary','mag_gis_geo_base','','default','N',1761000000000000103,1761100000000000001,'2026-10-11 13:33:08',NULL,NULL,'{\"geom\":\"面\",\"demo\":false,\"restrict\":false,\"icon\":\"🗺\",\"categoryCn\":\"基础地理底座\"}'),(1773000000000010108,50,'北斗网格基准','beidou_grid_ref','mag_gis_geo_base','','default','N',1761000000000000103,1761100000000000001,'2026-10-11 13:33:08',NULL,NULL,'{\"geom\":\"3D体\",\"demo\":false,\"restrict\":false,\"icon\":\"🗺\",\"categoryCn\":\"基础地理底座\"}'),(1773000000000010109,60,'正射影像/地形图','ortho_imagery','mag_gis_geo_base','','default','N',1761000000000000103,1761100000000000001,'2026-10-11 13:33:08',NULL,NULL,'{\"geom\":\"栅格\",\"demo\":false,\"restrict\":false,\"icon\":\"🗺\",\"categoryCn\":\"基础地理底座\"}'),(1773000000000010110,70,'CIM/BIM','cim_bim','mag_gis_geo_base','','default','N',1761000000000000103,1761100000000000001,'2026-10-11 13:33:08',NULL,NULL,'{\"geom\":\"3D体\",\"demo\":false,\"restrict\":false,\"icon\":\"🗺\",\"categoryCn\":\"基础地理底座\"}'),(1773000000000010111,10,'飞行计划范围','flight_plan_scope','mag_gis_ops_regulatory','','default','N',1761000000000000103,1761100000000000001,'2026-10-11 13:33:08',NULL,NULL,'{\"geom\":\"面/3D体\",\"demo\":false,\"restrict\":false,\"icon\":\"📋\",\"categoryCn\":\"运营与监管\"}'),(1773000000000010112,20,'实时飞行活动范围','live_flight_blob','mag_gis_ops_regulatory','','default','N',1761000000000000103,1761100000000000001,'2026-10-11 13:33:08',NULL,NULL,'{\"geom\":\"动态面\",\"demo\":false,\"restrict\":false,\"icon\":\"📋\",\"categoryCn\":\"运营与监管\"}'),(1773000000000010113,30,'历史飞行轨迹','history_track','mag_gis_ops_regulatory','','default','N',1761000000000000103,1761100000000000001,'2026-10-11 13:33:08',NULL,NULL,'{\"geom\":\"3D线\",\"demo\":false,\"restrict\":false,\"icon\":\"📋\",\"categoryCn\":\"运营与监管\"}'),(1773000000000010114,40,'违规飞行事件范围','violation_event','mag_gis_ops_regulatory','','default','N',1761000000000000103,1761100000000000001,'2026-10-11 13:33:08',NULL,NULL,'{\"geom\":\"点+缓冲\",\"demo\":false,\"restrict\":false,\"icon\":\"📋\",\"categoryCn\":\"运营与监管\"}'),(1773000000000010115,50,'应急响应区域','emergency_response','mag_gis_ops_regulatory','','default','N',1761000000000000103,1761100000000000001,'2026-10-11 13:33:08',NULL,NULL,'{\"geom\":\"面\",\"demo\":false,\"restrict\":false,\"icon\":\"📋\",\"categoryCn\":\"运营与监管\"}'),(1773000000000010116,60,'隐私保护区','privacy_zone','mag_gis_ops_regulatory','','default','N',1761000000000000103,1761100000000000001,'2026-10-11 13:33:08',NULL,NULL,'{\"geom\":\"面\",\"demo\":false,\"restrict\":false,\"icon\":\"📋\",\"categoryCn\":\"运营与监管\"}'),(1773000000000010117,70,'数据安全分级单元','data_security_cell','mag_gis_ops_regulatory','','default','N',1761000000000000103,1761100000000000001,'2026-10-11 13:33:08',NULL,NULL,'{\"geom\":\"面\",\"demo\":false,\"restrict\":false,\"icon\":\"📋\",\"categoryCn\":\"运营与监管\"}'),(1773000000000010118,80,'安全边界','safety_boundary','mag_gis_ops_regulatory','#58a6ff','success','N',1761000000000000103,1761100000000000001,'2026-10-11 13:33:08',NULL,NULL,'{\"geom\":\"面\",\"demo\":true,\"restrict\":false,\"color\":\"#58a6ff\",\"icon\":\"📋\",\"categoryCn\":\"运营与监管\"}'),(1773000000000010119,90,'飞行高度层','flight_level','mag_gis_ops_regulatory','#8b949e','success','N',1761000000000000103,1761100000000000001,'2026-10-11 13:33:08',NULL,NULL,'{\"geom\":\"面\",\"demo\":true,\"restrict\":false,\"color\":\"#8b949e\",\"icon\":\"📋\",\"categoryCn\":\"运营与监管\"}'),(1773000000000010120,10,'物流配送走廊','topic_logistics','mag_gis_industry_topic','','default','N',1761000000000000103,1761100000000000001,'2026-10-11 13:33:08',NULL,NULL,'{\"geom\":\"3D线\",\"demo\":false,\"restrict\":false,\"icon\":\"🏷\",\"categoryCn\":\"行业应用专题\"}'),(1773000000000010121,20,'城市空中交通航路','topic_uam','mag_gis_industry_topic','','default','N',1761000000000000103,1761100000000000001,'2026-10-11 13:33:08',NULL,NULL,'{\"geom\":\"3D线\",\"demo\":false,\"restrict\":false,\"icon\":\"🏷\",\"categoryCn\":\"行业应用专题\"}'),(1773000000000010122,30,'应急救援空域','topic_emergency','mag_gis_industry_topic','','default','N',1761000000000000103,1761100000000000001,'2026-10-11 13:33:08',NULL,NULL,'{\"geom\":\"面\",\"demo\":false,\"restrict\":false,\"icon\":\"🏷\",\"categoryCn\":\"行业应用专题\"}'),(1773000000000010123,40,'农业植保作业区','topic_agri','mag_gis_industry_topic','','default','N',1761000000000000103,1761100000000000001,'2026-10-11 13:33:08',NULL,NULL,'{\"geom\":\"面\",\"demo\":false,\"restrict\":false,\"icon\":\"🏷\",\"categoryCn\":\"行业应用专题\"}'),(1773000000000010124,50,'电力巡检走廊','topic_powerline','mag_gis_industry_topic','','default','N',1761000000000000103,1761100000000000001,'2026-10-11 13:33:08',NULL,NULL,'{\"geom\":\"3D线\",\"demo\":false,\"restrict\":false,\"icon\":\"🏷\",\"categoryCn\":\"行业应用专题\"}'),(1773000000000010125,60,'油气管道巡检走廊','topic_pipeline','mag_gis_industry_topic','','default','N',1761000000000000103,1761100000000000001,'2026-10-11 13:33:08',NULL,NULL,'{\"geom\":\"3D线\",\"demo\":false,\"restrict\":false,\"icon\":\"🏷\",\"categoryCn\":\"行业应用专题\"}'),(1773000000000010126,70,'文旅观光航线','topic_tourism','mag_gis_industry_topic','','default','N',1761000000000000103,1761100000000000001,'2026-10-11 13:33:08',NULL,NULL,'{\"geom\":\"3D线\",\"demo\":false,\"restrict\":false,\"icon\":\"🏷\",\"categoryCn\":\"行业应用专题\"}'),(1773000000000010127,80,'测绘作业区','topic_survey','mag_gis_industry_topic','','default','N',1761000000000000103,1761100000000000001,'2026-10-11 13:33:08',NULL,NULL,'{\"geom\":\"面\",\"demo\":false,\"restrict\":false,\"icon\":\"🏷\",\"categoryCn\":\"行业应用专题\"}'),(1773000000000010128,90,'环境监测航线','topic_env_monitor','mag_gis_industry_topic','','default','N',1761000000000000103,1761100000000000001,'2026-10-11 13:33:08',NULL,NULL,'{\"geom\":\"3D线\",\"demo\":false,\"restrict\":false,\"icon\":\"🏷\",\"categoryCn\":\"行业应用专题\"}'),(1773000000000010129,100,'警用巡逻区','topic_police','mag_gis_industry_topic','','default','N',1761000000000000103,1761100000000000001,'2026-10-11 13:33:08',NULL,NULL,'{\"geom\":\"面\",\"demo\":false,\"restrict\":false,\"icon\":\"🏷\",\"categoryCn\":\"行业应用专题\"}'),(1773000000000010130,110,'海洋监管区','topic_marine','mag_gis_industry_topic','','default','N',1761000000000000103,1761100000000000001,'2026-10-11 13:33:08',NULL,NULL,'{\"geom\":\"面\",\"demo\":false,\"restrict\":false,\"icon\":\"🏷\",\"categoryCn\":\"行业应用专题\"}');
/*!40000 ALTER TABLE `sys_dict_data` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `sys_dict_type`
--

DROP TABLE IF EXISTS `sys_dict_type`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `sys_dict_type` (
  `dict_id` bigint NOT NULL COMMENT '字典主键',
  `dict_name` varchar(100) COLLATE utf8mb4_general_ci DEFAULT '' COMMENT '字典名称',
  `dict_type` varchar(100) COLLATE utf8mb4_general_ci DEFAULT '' COMMENT '字典类型',
  `create_dept` bigint DEFAULT NULL COMMENT '创建部门',
  `create_by` bigint DEFAULT NULL COMMENT '创建者',
  `create_time` datetime DEFAULT NULL COMMENT '创建时间',
  `update_by` bigint DEFAULT NULL COMMENT '更新者',
  `update_time` datetime DEFAULT NULL COMMENT '更新时间',
  `remark` varchar(500) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '备注',
  PRIMARY KEY (`dict_id`),
  UNIQUE KEY `dict_type` (`dict_type`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='字典类型表';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `sys_dict_type`
--

LOCK TABLES `sys_dict_type` WRITE;
/*!40000 ALTER TABLE `sys_dict_type` DISABLE KEYS */;
INSERT INTO `sys_dict_type` VALUES (1761500000000000001,'用户性别','sys_user_gender',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,'用户性别列表'),(1761500000000000002,'菜单状态','sys_show_hide',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,'菜单状态列表'),(1761500000000000003,'系统开关','sys_normal_disable',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,'系统开关列表'),(1761500000000000006,'系统是否','sys_yes_no',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,'系统是否列表'),(1761500000000000007,'通知类型','sys_notice_type',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,'通知类型列表'),(1761500000000000008,'通知状态','sys_notice_status',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,'通知状态列表'),(1761500000000000009,'操作类型','sys_oper_type',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,'操作类型列表'),(1761500000000000010,'系统状态','sys_common_status',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,'登录状态列表'),(1761500000000000011,'授权类型','sys_grant_type',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,'认证授权类型'),(1761500000000000012,'设备类型','sys_device_type',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,'客户端设备类型'),(1761500000000000013,'业务状态','wf_business_status',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,'业务状态列表'),(1761500000000000014,'表单类型','wf_form_type',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,'表单类型列表'),(1761500000000000015,'任务状态','wf_task_status',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,'任务状态'),(1773000000000000001,'GIS类型-空域管控','mag_gis_airspace_control',1761000000000000103,1761100000000000001,'2026-10-11 13:33:08',NULL,NULL,'{\"category\":\"airspace_control\",\"icon\":\"⛔\",\"categoryCn\":\"空域管控\"}'),(1773000000000000002,'GIS类型-飞行保障设施','mag_gis_flight_facility',1761000000000000103,1761100000000000001,'2026-10-11 13:33:08',NULL,NULL,'{\"category\":\"flight_facility\",\"icon\":\"🛬\",\"categoryCn\":\"飞行保障设施\"}'),(1773000000000000003,'GIS类型-低空交通网络','mag_gis_traffic_network',1761000000000000103,1761100000000000001,'2026-10-11 13:33:08',NULL,NULL,'{\"category\":\"traffic_network\",\"icon\":\"🛤\",\"categoryCn\":\"低空交通网络\"}'),(1773000000000000004,'GIS类型-环境与风险','mag_gis_env_risk',1761000000000000103,1761100000000000001,'2026-10-11 13:33:08',NULL,NULL,'{\"category\":\"env_risk\",\"icon\":\"⚡\",\"categoryCn\":\"环境与风险\"}'),(1773000000000000005,'GIS类型-基础地理底座','mag_gis_geo_base',1761000000000000103,1761100000000000001,'2026-10-11 13:33:08',NULL,NULL,'{\"category\":\"geo_base\",\"icon\":\"🗺\",\"categoryCn\":\"基础地理底座\"}'),(1773000000000000006,'GIS类型-运营与监管','mag_gis_ops_regulatory',1761000000000000103,1761100000000000001,'2026-10-11 13:33:08',NULL,NULL,'{\"category\":\"ops_regulatory\",\"icon\":\"📋\",\"categoryCn\":\"运营与监管\"}'),(1773000000000000007,'GIS类型-行业应用专题','mag_gis_industry_topic',1761000000000000103,1761100000000000001,'2026-10-11 13:33:08',NULL,NULL,'{\"category\":\"industry_topic\",\"icon\":\"🏷\",\"categoryCn\":\"行业应用专题\"}');
/*!40000 ALTER TABLE `sys_dict_type` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `sys_login_info`
--

DROP TABLE IF EXISTS `sys_login_info`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `sys_login_info` (
  `info_id` bigint NOT NULL COMMENT '访问ID',
  `user_name` varchar(50) COLLATE utf8mb4_general_ci DEFAULT '' COMMENT '用户账号',
  `client_key` varchar(32) COLLATE utf8mb4_general_ci DEFAULT '' COMMENT '客户端',
  `device_type` varchar(32) COLLATE utf8mb4_general_ci DEFAULT '' COMMENT '设备类型',
  `ipaddr` varchar(128) COLLATE utf8mb4_general_ci DEFAULT '' COMMENT '登录IP地址',
  `login_location` varchar(255) COLLATE utf8mb4_general_ci DEFAULT '' COMMENT '登录地点',
  `browser` varchar(50) COLLATE utf8mb4_general_ci DEFAULT '' COMMENT '浏览器类型',
  `os` varchar(50) COLLATE utf8mb4_general_ci DEFAULT '' COMMENT '操作系统',
  `status` char(1) COLLATE utf8mb4_general_ci DEFAULT '0' COMMENT '登录状态（0正常 1异常）',
  `msg` varchar(255) COLLATE utf8mb4_general_ci DEFAULT '' COMMENT '提示消息',
  `login_time` datetime DEFAULT NULL COMMENT '访问时间',
  PRIMARY KEY (`info_id`),
  KEY `idx_sys_login_info_s` (`status`),
  KEY `idx_sys_login_info_lt` (`login_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='系统访问记录';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `sys_login_info`
--

LOCK TABLES `sys_login_info` WRITE;
/*!40000 ALTER TABLE `sys_login_info` DISABLE KEYS */;
INSERT INTO `sys_login_info` VALUES (2097170349741424641,'admin','pc','pc','0:0:0:0:0:0:0:1','内网IP','Chrome','Windows 10 or Windows Server 2016','0','登录成功','2026-09-08 11:49:10'),(2097251169113366529,'admin','pc','pc','0:0:0:0:0:0:0:1','内网IP','Chrome','Windows 10 or Windows Server 2016','0','登录成功','2026-09-08 17:10:18'),(2097492191947091970,'admin','pc','pc','0:0:0:0:0:0:0:1','内网IP','MSEdge','Windows 10 or Windows Server 2016','0','登录成功','2026-09-09 09:08:03'),(2097506945939894274,'admin','pc','pc','0:0:0:0:0:0:0:1','内网IP','Chrome','Windows 10 or Windows Server 2016','0','登录成功','2026-09-09 10:06:40'),(2097602287863689218,'admin','pc','pc','0:0:0:0:0:0:0:1','内网IP','Chrome','Windows 10 or Windows Server 2016','0','登录成功','2026-09-09 16:25:32'),(2097607787028246530,'admin','pc','pc','0:0:0:0:0:0:0:1','内网IP','MSEdge','Windows 10 or Windows Server 2016','1','验证码已失效','2026-09-09 16:47:23'),(2097607793613303810,'admin','pc','pc','0:0:0:0:0:0:0:1','内网IP','MSEdge','Windows 10 or Windows Server 2016','1','验证码错误','2026-09-09 16:47:24'),(2097607809107062786,'admin','pc','pc','0:0:0:0:0:0:0:1','内网IP','MSEdge','Windows 10 or Windows Server 2016','0','登录成功','2026-09-09 16:47:28'),(2097630579534688257,'admin','pc','pc','0:0:0:0:0:0:0:1','内网IP','Chrome','Windows 10 or Windows Server 2016','0','登录成功','2026-09-09 18:17:57'),(2097657754505801730,'admin','pc','pc','127.0.0.1','内网IP','Unknown','Unknown','1','验证码已失效','2026-09-09 20:05:56'),(2097657964422328322,'admin','pc','pc','127.0.0.1','内网IP','Unknown','Unknown','1','验证码错误','2026-09-09 20:06:46'),(2097658919641501698,'admin','pc','pc','127.0.0.1','内网IP','Unknown','Unknown','0','登录成功','2026-09-09 20:10:34'),(2097662639775264770,'admin','pc','pc','127.0.0.1','内网IP','Unknown','Unknown','0','登录成功','2026-09-09 20:25:21'),(2097664146998423553,'admin','pc','pc','127.0.0.1','内网IP','Unknown','Unknown','0','登录成功','2026-09-09 20:31:20'),(2097664380767956994,'admin','pc','pc','0:0:0:0:0:0:0:1','内网IP','Chrome','Windows 10 or Windows Server 2016','1','密码输入错误1次','2026-09-09 20:32:16'),(2097664470274404353,'admin','pc','pc','0:0:0:0:0:0:0:1','内网IP','Chrome','Windows 10 or Windows Server 2016','1','密码输入错误2次','2026-09-09 20:32:37'),(2097664683072417793,'admin','pc','pc','0:0:0:0:0:0:0:1','内网IP','Chrome','Windows 10 or Windows Server 2016','0','登录成功','2026-09-09 20:33:28'),(2097665384670425090,'admin','pc','pc','127.0.0.1','内网IP','Unknown','Unknown','0','登录成功','2026-09-09 20:36:15'),(2097673786540814338,'admin','pc','pc','0:0:0:0:0:0:0:1','内网IP','Chrome','Windows 10 or Windows Server 2016','0','退出成功','2026-09-09 21:09:38'),(2097676316947632130,'admin','pc','pc','0:0:0:0:0:0:0:1','内网IP','Unknown','Windows 10 or Windows Server 2016','1','验证码已失效','2026-09-09 21:19:42'),(2097676523387080705,'admin','pc','pc','0:0:0:0:0:0:0:1','内网IP','Chrome','Windows 10 or Windows Server 2016','0','登录成功','2026-09-09 21:20:31'),(2097686003256512514,'admin','pc','pc','0:0:0:0:0:0:0:1','内网IP','Chrome','Windows 10 or Windows Server 2016','0','退出成功','2026-09-09 21:58:11'),(2097686049922338818,'admin','pc','pc','0:0:0:0:0:0:0:1','内网IP','Chrome','Windows 10 or Windows Server 2016','0','登录成功','2026-09-09 21:58:22'),(2098037019286032385,'admin','pc','pc','0:0:0:0:0:0:0:1','内网IP','Chrome','Windows 10 or Windows Server 2016','0','登录成功','2026-09-10 21:13:00'),(2098059767542497282,'admin','','','0:0:0:0:0:0:0:1','内网IP','Chrome','Windows 10 or Windows Server 2016','0','登录成功','2026-09-10 22:43:23'),(2098192447567347713,'admin','pc','pc','0:0:0:0:0:0:0:1','内网IP','Chrome','Windows 10 or Windows Server 2016','0','登录成功','2026-09-11 07:30:37'),(2098195973924265986,'admin','','','0:0:0:0:0:0:0:1','内网IP','Unknown','Unknown','1','验证码已失效','2026-09-11 07:44:37'),(2098196011547172866,'admin','','','0:0:0:0:0:0:0:1','内网IP','Unknown','Unknown','1','验证码已失效','2026-09-11 07:44:46'),(2098196092266553345,'admin','','','0:0:0:0:0:0:0:1','内网IP','Unknown','Unknown','1','验证码已失效','2026-09-11 07:45:06'),(2098196626872541186,'admin','','','0:0:0:0:0:0:0:1','内网IP','Unknown','Unknown','0','登录成功','2026-09-11 07:47:13'),(2098196695608795137,'admin','','','0:0:0:0:0:0:0:1','内网IP','Unknown','Unknown','0','登录成功','2026-09-11 07:47:30'),(2098200192806854657,'admin','pc','pc','127.0.0.1','内网IP','Unknown','Unknown','0','登录成功','2026-09-11 08:01:23'),(2098200211505061890,'admin','pc','pc','127.0.0.1','内网IP','Unknown','Unknown','0','登录成功','2026-09-11 08:01:28'),(2098200224968777730,'admin','pc','pc','127.0.0.1','内网IP','Unknown','Unknown','0','登录成功','2026-09-11 08:01:31'),(2098200237924982786,'admin','pc','pc','127.0.0.1','内网IP','Unknown','Unknown','0','登录成功','2026-09-11 08:01:34'),(2098202165610401794,'admin','pc','pc','127.0.0.1','内网IP','Unknown','Unknown','0','登录成功','2026-09-11 08:09:14'),(2098206011896221698,'admin','pc','pc','0:0:0:0:0:0:0:1','内网IP','Chrome','Windows 10 or Windows Server 2016','0','登录成功','2026-09-11 08:24:31'),(2098215267638775809,'admin','pc','pc','127.0.0.1','内网IP','Unknown','Unknown','0','登录成功','2026-09-11 09:01:17'),(2098215969136119809,'admin','pc','pc','127.0.0.1','内网IP','Unknown','Unknown','0','登录成功','2026-09-11 09:04:05'),(2098244754627715073,'admin','pc','pc','0:0:0:0:0:0:0:1','内网IP','Chrome','Windows 10 or Windows Server 2016','0','登录成功','2026-09-11 10:58:28'),(2098244868440154113,'admin','pc','pc','0:0:0:0:0:0:0:1','内网IP','Chrome','Windows 10 or Windows Server 2016','0','退出成功','2026-09-11 10:58:55'),(2098244902334324737,'admin','pc','pc','0:0:0:0:0:0:0:1','内网IP','Chrome','Windows 10 or Windows Server 2016','0','登录成功','2026-09-11 10:59:03'),(2098321084153159682,'admin','pc','pc','0:0:0:0:0:0:0:1','内网IP','Chrome','Windows 10 or Windows Server 2016','1','验证码错误','2026-09-11 16:01:46'),(2098321116981977089,'admin','pc','pc','0:0:0:0:0:0:0:1','内网IP','Chrome','Windows 10 or Windows Server 2016','0','登录成功','2026-09-11 16:01:54'),(2098339430550560770,'admin','pc','pc','0:0:0:0:0:0:0:1','内网IP','Chrome','Windows 10 or Windows Server 2016','0','退出成功','2026-09-11 17:14:40'),(2098339459617087490,'admin','pc','pc','0:0:0:0:0:0:0:1','内网IP','Chrome','Windows 10 or Windows Server 2016','0','登录成功','2026-09-11 17:14:47'),(2098350557779025922,'admin','pc','pc','0:0:0:0:0:0:0:1','内网IP','Chrome','Windows 10 or Windows Server 2016','0','退出成功','2026-09-11 17:58:53'),(2098350588804292609,'admin','pc','pc','0:0:0:0:0:0:0:1','内网IP','Chrome','Windows 10 or Windows Server 2016','0','登录成功','2026-09-11 17:59:01'),(2098355497121439745,'admin','pc','pc','0:0:0:0:0:0:0:1','内网IP','Chrome','Windows 10 or Windows Server 2016','0','退出成功','2026-09-11 18:18:31'),(2098355519753904129,'admin','pc','pc','0:0:0:0:0:0:0:1','内网IP','Chrome','Windows 10 or Windows Server 2016','0','登录成功','2026-09-11 18:18:36'),(2098365001045209090,'admin','pc','pc','0:0:0:0:0:0:0:1','内网IP','Chrome','Windows 10 or Windows Server 2016','0','登录成功','2026-09-11 18:56:17'),(2098386621898010625,'admin','','','127.0.0.1','内网IP','Unknown','Unknown','1','验证码已失效','2026-09-11 20:22:11'),(2098387024194678786,'admin','','','127.0.0.1','内网IP','Unknown','Unknown','0','登录成功','2026-09-11 20:23:47'),(2098404825387048961,'admin','','','127.0.0.1','内网IP','Unknown','Unknown','1','验证码已失效','2026-09-11 21:34:31'),(2098405351205969922,'admin','','','127.0.0.1','内网IP','Unknown','Unknown','0','登录成功','2026-09-11 21:36:37'),(2098406138179035138,'admin','','','127.0.0.1','内网IP','Unknown','Unknown','0','登录成功','2026-09-11 21:39:45'),(2098406215354228738,'admin','','','127.0.0.1','内网IP','Unknown','Unknown','0','登录成功','2026-09-11 21:40:03'),(2098406581345001473,'admin','','','127.0.0.1','内网IP','Unknown','Unknown','0','登录成功','2026-09-11 21:41:30'),(2098406795631992834,'admin','','','127.0.0.1','内网IP','Unknown','Unknown','0','登录成功','2026-09-11 21:42:21'),(2098410609588117505,'admin','','','127.0.0.1','内网IP','Unknown','Unknown','1','验证码已失效','2026-09-11 21:57:31'),(2098410741008244738,'admin','','','127.0.0.1','内网IP','Unknown','Unknown','1','验证码已失效','2026-09-11 21:58:02'),(2098410845396082689,'admin','','','127.0.0.1','内网IP','Unknown','Unknown','0','登录成功','2026-09-11 21:58:27'),(2098410900840587266,'admin','','','127.0.0.1','内网IP','Unknown','Unknown','0','登录成功','2026-09-11 21:58:40'),(2098414380103811074,'admin','pc','pc','0:0:0:0:0:0:0:1','内网IP','Chrome','Windows 10 or Windows Server 2016','0','登录成功','2026-09-11 22:12:30'),(2098963695523545090,'admin','pc','pc','::1','内网IP','Chrome','Windows 10 or Windows Server 2016','0','登录成功','2026-09-13 10:35:17'),(2098967302406881282,'admin','','','127.0.0.1','内网IP','Unknown','Windows 10 or Windows Server 2016','1','验证码错误','2026-09-13 10:49:36'),(2098967329074266114,'admin','','','127.0.0.1','内网IP','Unknown','Windows 10 or Windows Server 2016','0','登录成功','2026-09-13 10:49:43'),(2098967395545595905,'admin','','','127.0.0.1','内网IP','Unknown','Windows 10 or Windows Server 2016','0','登录成功','2026-09-13 10:49:59'),(2098967869107683330,'admin','','','127.0.0.1','内网IP','Unknown','Windows 10 or Windows Server 2016','0','登录成功','2026-09-13 10:51:52'),(2098970221088817153,'admin','pc','pc','::1','内网IP','Chrome','Windows 10 or Windows Server 2016','0','退出成功','2026-09-13 11:01:12'),(2098970251359109121,'admin','pc','pc','::1','内网IP','Chrome','Windows 10 or Windows Server 2016','0','登录成功','2026-09-13 11:01:20'),(2099066202754314241,'admin','','','127.0.0.1','内网IP','Unknown','Windows 10 or Windows Server 2016','1','验证码错误','2026-09-13 17:22:36'),(2099127738222915585,'admin','pc','pc','0:0:0:0:0:0:0:1','内网IP','MSEdge','Windows 10 or Windows Server 2016','0','登录成功','2026-09-13 21:27:07'),(2099128063164035073,'admin','pc','pc','0:0:0:0:0:0:0:1','内网IP','MSEdge','Windows 10 or Windows Server 2016','0','登录成功','2026-09-13 21:28:25'),(2099128556217053186,'admin','pc','pc','0:0:0:0:0:0:0:1','内网IP','Chrome','Windows 10 or Windows Server 2016','0','登录成功','2026-09-13 21:30:22'),(2099131193891442689,'admin','pc','pc','0:0:0:0:0:0:0:1','内网IP','Chrome','Windows 10 or Windows Server 2016','0','登录成功','2026-09-13 21:40:51'),(2099294828433420290,'admin','pc','pc','0:0:0:0:0:0:0:1','内网IP','MSEdge','Windows 10 or Windows Server 2016','1','验证码已失效','2026-09-14 08:31:05'),(2099294844422107137,'admin','pc','pc','0:0:0:0:0:0:0:1','内网IP','MSEdge','Windows 10 or Windows Server 2016','0','登录成功','2026-09-14 08:31:09'),(2099298387879178241,'admin','pc','pc','0:0:0:0:0:0:0:1','内网IP','Chrome','Windows 10 or Windows Server 2016','1','验证码已失效','2026-09-14 08:45:13'),(2099298409949605889,'admin','pc','pc','0:0:0:0:0:0:0:1','内网IP','Chrome','Windows 10 or Windows Server 2016','0','登录成功','2026-09-14 08:45:19'),(2102320939974635522,'admin','pc','pc','172.17.0.1','内网IP','MSEdge','Windows 10 or Windows Server 2016','1','验证码已失效','2026-09-22 16:55:46'),(2102320963546624002,'admin','pc','pc','172.17.0.1','内网IP','MSEdge','Windows 10 or Windows Server 2016','0','登录成功','2026-09-22 16:55:52'),(2107088685373186050,'admin','pc','pc','172.17.0.1','内网IP','MSEdge','Windows 10 or Windows Server 2016','0','登录成功','2026-10-05 20:41:05'),(2107342704323375105,'admin','pc','pc','::1','内网IP','MSEdge','Windows 10 or Windows Server 2016','0','登录成功','2026-10-06 13:30:28'),(2107661624544129026,'admin','pc','pc','172.17.0.1','内网IP','MSEdge','Windows 10 or Windows Server 2016','0','登录成功','2026-10-07 10:37:44'),(2107722835281154050,'admin','','','172.17.0.1','内网IP','Unknown','Unknown','0','Login successful','2026-10-07 14:40:58'),(2107724558712279042,'admin','','','172.17.0.1','内网IP','Unknown','Unknown','0','Login successful','2026-10-07 14:47:49'),(2107725492167217154,'admin','','','172.17.0.1','内网IP','Unknown','Unknown','0','Login successful','2026-10-07 14:51:32'),(2107725912189014017,'admin','','','172.17.0.1','内网IP','Unknown','Unknown','0','Login successful','2026-10-07 14:53:12'),(2107726030623576065,'admin','','','172.17.0.1','内网IP','Unknown','Unknown','0','Login successful','2026-10-07 14:53:40'),(2107726922739453954,'admin','','','172.17.0.1','内网IP','Unknown','Unknown','0','Login successful','2026-10-07 14:57:13'),(2107728512363892738,'admin','pc','pc','::1','内网IP','MSEdge','Windows 10 or Windows Server 2016','0','登录成功','2026-10-07 15:03:32'),(2107803066679529474,'admin','pc','pc','::1','内网IP','MSEdge','Windows 10 or Windows Server 2016','0','登录成功','2026-10-07 19:59:47'),(2107819231673782274,'admin','pc','pc','172.17.0.1','内网IP','MSEdge','Windows 10 or Windows Server 2016','0','登录成功','2026-10-07 21:04:01'),(2107995907875606530,'admin','','','172.17.0.1','内网IP','Unknown','Unknown','0','Login successful','2026-10-08 08:46:04'),(2107997476159426562,'admin','','','172.17.0.1','内网IP','Unknown','Unknown','0','Login successful','2026-10-08 08:52:18'),(2108042814794698753,'admin','','','172.17.0.1','内网IP','Unknown','Unknown','0','Login successful','2026-10-08 11:52:27'),(2108043565688360961,'admin','','','172.17.0.1','内网IP','Unknown','Unknown','0','Login successful','2026-10-08 11:55:26'),(2108046634492825601,'admin','','','172.17.0.1','内网IP','Unknown','Unknown','0','Login successful','2026-10-08 12:07:38'),(2108047828833472514,'admin','','','172.17.0.1','内网IP','Unknown','Unknown','0','Login successful','2026-10-08 12:12:23'),(2108048124448018433,'admin','','','172.17.0.1','内网IP','Unknown','Unknown','0','Login successful','2026-10-08 12:13:33'),(2108049382542086145,'admin','','','172.17.0.1','内网IP','Unknown','Unknown','0','Login successful','2026-10-08 12:18:33'),(2108051614058614785,'admin','','','172.17.0.1','内网IP','Unknown','Unknown','0','Login successful','2026-10-08 12:27:25'),(2108053444301885442,'admin','','','172.17.0.1','内网IP','Unknown','Unknown','0','Login successful','2026-10-08 12:34:42'),(2108053676687298561,'admin','','','172.17.0.1','内网IP','Unknown','Unknown','0','Login successful','2026-10-08 12:35:37'),(2108054761707606017,'admin','','','172.17.0.1','内网IP','Unknown','Unknown','0','Login successful','2026-10-08 12:39:56'),(2108055825840279554,'admin','','','172.17.0.1','内网IP','Unknown','Unknown','0','Login successful','2026-10-08 12:44:09'),(2108057569190154242,'admin','','','172.17.0.1','内网IP','Unknown','Unknown','0','Login successful','2026-10-08 12:51:05'),(2108152930328055810,'admin','pc','pc','172.17.0.1','内网IP','MSEdge','Windows 10 or Windows Server 2016','1','验证码错误','2026-10-08 19:10:01'),(2108152945675014145,'admin','pc','pc','172.17.0.1','内网IP','MSEdge','Windows 10 or Windows Server 2016','0','登录成功','2026-10-08 19:10:04'),(2108159701985726466,'admin','','','172.17.0.1','内网IP','Unknown','Unknown','0','Login successful','2026-10-08 19:36:55'),(2108160185698029570,'admin','','','172.17.0.1','内网IP','Unknown','Unknown','0','Login successful','2026-10-08 19:38:51'),(2108160627555373058,'admin','','','172.17.0.1','内网IP','Unknown','Unknown','0','Login successful','2026-10-08 19:40:36'),(2108160738503102465,'admin','','','172.17.0.1','内网IP','Unknown','Unknown','0','Login successful','2026-10-08 19:41:02'),(2108162249735999489,'admin','','','172.17.0.1','内网IP','Unknown','Unknown','0','Login successful','2026-10-08 19:47:03'),(2108185419805298689,'admin','pc','pc','172.17.0.1','内网IP','MSEdge','Windows 10 or Windows Server 2016','0','登录成功','2026-10-08 21:19:07'),(2108190677877067778,'admin','','','172.17.0.1','内网IP','Unknown','Unknown','0','Login successful','2026-10-08 21:40:01'),(2108192207418101762,'admin','','','172.17.0.1','内网IP','Unknown','Unknown','0','Login successful','2026-10-08 21:46:05'),(2108200257235390465,'admin','','','172.17.0.1','内网IP','Unknown','Unknown','0','Login successful','2026-10-08 22:18:04'),(2108209216365203458,'admin','','','172.17.0.1','内网IP','Unknown','Unknown','0','Login successful','2026-10-08 22:53:40'),(2108360303495811074,'admin','','','172.17.0.1','内网IP','Unknown','Unknown','0','Login successful','2026-10-09 08:54:02'),(2108361166658408449,'admin','pc','pc','172.17.0.1','内网IP','MSEdge','Windows 10 or Windows Server 2016','0','登录成功','2026-10-09 08:57:28'),(2108372436736479233,'admin','','','172.17.0.1','内网IP','Unknown','Unknown','0','Login successful','2026-10-09 09:42:15'),(2108372862194094081,'admin','','','172.17.0.1','内网IP','Unknown','Unknown','0','Login successful','2026-10-09 09:43:57'),(2108379953344483330,'admin','','','172.17.0.1','内网IP','Unknown','Unknown','0','Login successful','2026-10-09 10:12:07'),(2108380279325790210,'admin','','','172.17.0.1','内网IP','Unknown','Unknown','0','Login successful','2026-10-09 10:13:25'),(2108380336112472066,'admin','','','172.17.0.1','内网IP','Unknown','Unknown','0','Login successful','2026-10-09 10:13:39'),(2108380532443648001,'admin','','','172.17.0.1','内网IP','Unknown','Unknown','0','Login successful','2026-10-09 10:14:25'),(2108380773104422914,'admin','','','172.17.0.1','内网IP','Unknown','Unknown','0','Login successful','2026-10-09 10:15:23'),(2108381224201818113,'admin','','','172.17.0.1','内网IP','Unknown','Unknown','0','Login successful','2026-10-09 10:17:10'),(2108381674422603777,'admin','','','172.17.0.1','内网IP','Unknown','Unknown','0','Login successful','2026-10-09 10:18:58'),(2108383632294350849,'admin','pc','pc','172.17.0.1','内网IP','Chrome','Windows 10 or Windows Server 2016','0','登录成功','2026-10-09 10:26:44'),(2108398935393976322,'admin','','','172.17.0.1','内网IP','Unknown','Unknown','0','Login successful','2026-10-09 11:27:33'),(2108747172634181634,'admin','','','172.17.0.1','内网IP','Unknown','Unknown','0','Login successful','2026-10-10 10:31:19'),(2108749671541784578,'admin','','','172.17.0.1','内网IP','Unknown','Unknown','0','Login successful','2026-10-10 10:41:15'),(2108764614761746434,'admin','','','172.17.0.1','内网IP','Unknown','Unknown','0','Login successful','2026-10-10 11:40:38'),(2108872450547269634,'admin','','','172.17.0.1','内网IP','Unknown','Unknown','0','Login successful','2026-10-10 18:49:08'),(2108872535226073089,'admin','','','172.17.0.1','内网IP','Unknown','Unknown','0','Login successful','2026-10-10 18:49:28'),(2108872755846463489,'admin','','','172.17.0.1','内网IP','Unknown','Unknown','0','Login successful','2026-10-10 18:50:21'),(2108873202267209730,'admin','','','172.17.0.1','内网IP','Unknown','Unknown','0','Login successful','2026-10-10 18:52:07'),(2108873395490406402,'admin','','','172.17.0.1','内网IP','Unknown','Unknown','0','Login successful','2026-10-10 18:52:53'),(2108873501354639361,'admin','','','172.17.0.1','内网IP','Unknown','Unknown','0','Login successful','2026-10-10 18:53:18'),(2108884532135084033,'admin','','','172.17.0.1','内网IP','Unknown','Unknown','0','Login successful','2026-10-10 19:37:08'),(2108884721944117249,'admin','','','172.17.0.1','内网IP','Unknown','Unknown','0','Login successful','2026-10-10 19:37:54'),(2108886486441672706,'admin','','','172.17.0.1','内网IP','Unknown','Unknown','0','Login successful','2026-10-10 19:44:54'),(2108886547397492737,'admin','','','172.17.0.1','内网IP','Unknown','Unknown','0','Login successful','2026-10-10 19:45:09'),(2108886642478170113,'admin','','','172.17.0.1','内网IP','Unknown','Unknown','0','Login successful','2026-10-10 19:45:31'),(2108886642478170114,'admin','','','172.17.0.1','内网IP','Unknown','Unknown','0','Login successful','2026-10-10 19:45:31'),(2108886751282610178,'admin','','','172.17.0.1','内网IP','Unknown','Unknown','0','Login successful','2026-10-10 19:45:57'),(2108948543744655361,'admin','','','172.17.0.1','内网IP','Unknown','Unknown','1','Captcha invalid','2026-10-10 23:51:30'),(2108948768085393410,'admin','','','172.17.0.1','内网IP','Unknown','Unknown','1','Captcha error','2026-10-10 23:52:23'),(2108948903590772737,'admin','','','172.17.0.1','内网IP','Unknown','Unknown','0','Login successful','2026-10-10 23:52:56'),(2108948989917937666,'admin','','','172.17.0.1','内网IP','Unknown','Unknown','0','Login successful','2026-10-10 23:53:16'),(2108949104938336258,'admin','','','172.17.0.1','内网IP','Unknown','Unknown','0','Login successful','2026-10-10 23:53:44'),(2108949235842564097,'admin','','','172.17.0.1','内网IP','Unknown','Unknown','0','Login successful','2026-10-10 23:54:15'),(2108949362271469569,'admin','','','172.17.0.1','内网IP','Unknown','Unknown','0','Login successful','2026-10-10 23:54:45'),(2108949479577763841,'admin','','','172.17.0.1','内网IP','Unknown','Unknown','0','Login successful','2026-10-10 23:55:13'),(2108950440719302658,'admin','','','172.17.0.1','内网IP','Unknown','Unknown','0','Login successful','2026-10-10 23:59:02'),(2109116704568733697,'admin','','','127.0.0.1','内网IP','Unknown','Unknown','0','登录成功','2026-10-11 10:59:43'),(2109116822843912193,'admin','','','127.0.0.1','内网IP','Unknown','Unknown','0','登录成功','2026-10-11 11:00:11'),(2109116865931997185,'admin','','','127.0.0.1','内网IP','Unknown','Unknown','0','登录成功','2026-10-11 11:00:21'),(2109118280461021185,'admin','','','127.0.0.1','内网IP','Unknown','Unknown','0','登录成功','2026-10-11 11:05:58'),(2109118286450487297,'admin','','','127.0.0.1','内网IP','Unknown','Unknown','0','登录成功','2026-10-11 11:06:00'),(2109118331547643905,'admin','','','127.0.0.1','内网IP','Unknown','Unknown','0','登录成功','2026-10-11 11:06:10');
/*!40000 ALTER TABLE `sys_login_info` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `sys_menu`
--

DROP TABLE IF EXISTS `sys_menu`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `sys_menu` (
  `menu_id` bigint NOT NULL COMMENT '菜单ID',
  `menu_name` varchar(50) COLLATE utf8mb4_general_ci NOT NULL COMMENT '菜单名称',
  `parent_id` bigint DEFAULT '0' COMMENT '父菜单ID',
  `order_num` int DEFAULT '0' COMMENT '显示顺序',
  `path` varchar(200) COLLATE utf8mb4_general_ci DEFAULT '' COMMENT '路由地址',
  `component` varchar(255) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '组件路径',
  `query_param` varchar(255) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '路由参数',
  `is_frame` char(1) COLLATE utf8mb4_general_ci DEFAULT 'N' COMMENT '是否为外链（Y是 N否）',
  `is_cache` char(1) COLLATE utf8mb4_general_ci DEFAULT 'Y' COMMENT '是否缓存（Y缓存 N不缓存）',
  `menu_type` char(1) COLLATE utf8mb4_general_ci DEFAULT '' COMMENT '菜单类型（M目录 C菜单 F按钮）',
  `visible` char(1) COLLATE utf8mb4_general_ci DEFAULT '0' COMMENT '显示状态（0显示 1隐藏）',
  `status` char(1) COLLATE utf8mb4_general_ci DEFAULT '0' COMMENT '菜单状态（0正常 1停用）',
  `perms` varchar(100) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '权限标识',
  `icon` varchar(100) COLLATE utf8mb4_general_ci DEFAULT '#' COMMENT '菜单图标',
  `active_menu` varchar(255) COLLATE utf8mb4_general_ci DEFAULT '' COMMENT '激活菜单路径',
  `ext` varchar(2000) COLLATE utf8mb4_general_ci DEFAULT '' COMMENT '扩展字段',
  `create_dept` bigint DEFAULT NULL COMMENT '创建部门',
  `create_by` bigint DEFAULT NULL COMMENT '创建者',
  `create_time` datetime DEFAULT NULL COMMENT '创建时间',
  `update_by` bigint DEFAULT NULL COMMENT '更新者',
  `update_time` datetime DEFAULT NULL COMMENT '更新时间',
  `remark` varchar(500) COLLATE utf8mb4_general_ci DEFAULT '' COMMENT '备注',
  PRIMARY KEY (`menu_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='菜单权限表';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `sys_menu`
--

LOCK TABLES `sys_menu` WRITE;
/*!40000 ALTER TABLE `sys_menu` DISABLE KEYS */;
INSERT INTO `sys_menu` VALUES (1761400000000000001,'系统管理',0,1,'system',NULL,'','N','Y','M','0','0','','system','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,'系统管理目录'),(1761400000000000002,'系统监控',0,3,'monitor',NULL,'','N','Y','M','0','0','','monitor','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,'系统监控目录'),(1761400000000000003,'系统工具',0,4,'tool',NULL,'','N','Y','M','0','0','','tool','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,'系统工具目录'),(1761400000000000004,'PLUS官网',0,9,'https://gitee.com/dromara/RuoYi-Vue-Plus',NULL,'','Y','Y','M','0','0','','guide','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,'RuoYi-Vue-Plus官网地址'),(1761400000000000005,'测试菜单',0,5,'demo',NULL,'','N','Y','M','0','0','','star','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,'测试菜单'),(1761400000000000008,'AI会话',0,8,'aichat','ai/chat/index','','N','Y','C','0','0','','checkbox','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,'AI聊天菜单'),(1761400000000000100,'用户管理',1761400000000000001,1,'user','system/user/index','','N','Y','C','0','0','system:user:list','user','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,'用户管理菜单'),(1761400000000000101,'角色管理',1761400000000000001,2,'role','system/role/index','','N','Y','C','0','0','system:role:list','peoples','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,'角色管理菜单'),(1761400000000000102,'菜单管理',1761400000000000001,3,'menu','system/menu/index','','N','Y','C','0','0','system:menu:list','tree-table','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,'菜单管理菜单'),(1761400000000000103,'部门管理',1761400000000000001,4,'dept','system/dept/index','','N','Y','C','0','0','system:dept:list','tree','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,'部门管理菜单'),(1761400000000000104,'岗位管理',1761400000000000001,5,'post','system/post/index','','N','Y','C','0','0','system:post:list','post','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,'岗位管理菜单'),(1761400000000000105,'字典管理',1761400000000000001,6,'dict','system/dict/index','','N','Y','C','0','0','system:dict:list','dict','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,'字典管理菜单'),(1761400000000000106,'参数设置',1761400000000000001,7,'config','system/config/index','','N','Y','C','0','0','system:config:list','edit','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,'参数设置菜单'),(1761400000000000107,'通知公告',1761400000000000001,8,'notice','system/notice/index','','N','Y','C','0','0','system:notice:list','message','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,'通知公告菜单'),(1761400000000000108,'日志管理',1761400000000000001,9,'log','','','N','Y','M','0','0','','log','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,'日志管理菜单'),(1761400000000000109,'在线用户',1761400000000000002,1,'online','monitor/online/index','','N','Y','C','0','0','monitor:online:list','online','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,'在线用户菜单'),(1761400000000000113,'缓存监控',1761400000000000002,5,'cache','monitor/cache/index','','N','Y','C','0','0','monitor:cache:list','redis','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,'缓存监控菜单'),(1761400000000000115,'代码生成',1761400000000000003,2,'gen','tool/gen/index','','N','Y','C','0','0','tool:gen:list','code','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,'代码生成菜单'),(1761400000000000116,'修改生成配置',1761400000000000003,2,'gen-edit/index/:tableId','tool/gen/editTable','','N','N','C','1','0','tool:gen:edit','#','/tool/gen','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000000118,'文件管理',1761400000000000001,10,'oss','system/oss/index','','N','Y','C','0','0','system:oss:list','upload','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,'文件管理菜单'),(1761400000000000123,'客户端管理',1761400000000000001,11,'client','system/client/index','','N','Y','C','0','0','system:client:list','international','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,'客户端管理菜单'),(1761400000000000130,'分配用户',1761400000000000001,2,'role-auth/user/:roleId','system/role/authUser','','N','N','C','1','0','system:role:edit','#','/system/role','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000000131,'分配角色',1761400000000000001,1,'user-auth/role/:userId','system/user/authRole','','N','N','C','1','0','system:user:edit','#','/system/user','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000000133,'文件配置管理',1761400000000000001,10,'oss-config/index','system/oss/config','','N','N','C','1','0','system:ossConfig:list','#','/system/oss','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000000500,'操作日志',1761400000000000108,1,'operlog','monitor/operlog/index','','N','Y','C','0','0','monitor:operlog:list','form','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,'操作日志菜单'),(1761400000000000501,'登录日志',1761400000000000108,2,'logininfo','monitor/logininfo/index','','N','Y','C','0','0','monitor:logininfo:list','logininfo','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,'登录日志菜单'),(1761400000000001001,'用户查询',1761400000000000100,1,'','','','N','Y','F','0','0','system:user:query','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001002,'用户新增',1761400000000000100,2,'','','','N','Y','F','0','0','system:user:add','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001003,'用户修改',1761400000000000100,3,'','','','N','Y','F','0','0','system:user:edit','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001004,'用户删除',1761400000000000100,4,'','','','N','Y','F','0','0','system:user:remove','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001005,'用户导出',1761400000000000100,5,'','','','N','Y','F','0','0','system:user:export','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001006,'用户导入',1761400000000000100,6,'','','','N','Y','F','0','0','system:user:import','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001007,'重置密码',1761400000000000100,7,'','','','N','Y','F','0','0','system:user:resetPwd','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001008,'角色查询',1761400000000000101,1,'','','','N','Y','F','0','0','system:role:query','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001009,'角色新增',1761400000000000101,2,'','','','N','Y','F','0','0','system:role:add','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001010,'角色修改',1761400000000000101,3,'','','','N','Y','F','0','0','system:role:edit','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001011,'角色删除',1761400000000000101,4,'','','','N','Y','F','0','0','system:role:remove','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001012,'角色导出',1761400000000000101,5,'','','','N','Y','F','0','0','system:role:export','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001013,'菜单查询',1761400000000000102,1,'','','','N','Y','F','0','0','system:menu:query','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001014,'菜单新增',1761400000000000102,2,'','','','N','Y','F','0','0','system:menu:add','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001015,'菜单修改',1761400000000000102,3,'','','','N','Y','F','0','0','system:menu:edit','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001016,'菜单删除',1761400000000000102,4,'','','','N','Y','F','0','0','system:menu:remove','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001017,'部门查询',1761400000000000103,1,'','','','N','Y','F','0','0','system:dept:query','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001018,'部门新增',1761400000000000103,2,'','','','N','Y','F','0','0','system:dept:add','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001019,'部门修改',1761400000000000103,3,'','','','N','Y','F','0','0','system:dept:edit','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001020,'部门删除',1761400000000000103,4,'','','','N','Y','F','0','0','system:dept:remove','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001021,'岗位查询',1761400000000000104,1,'','','','N','Y','F','0','0','system:post:query','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001022,'岗位新增',1761400000000000104,2,'','','','N','Y','F','0','0','system:post:add','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001023,'岗位修改',1761400000000000104,3,'','','','N','Y','F','0','0','system:post:edit','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001024,'岗位删除',1761400000000000104,4,'','','','N','Y','F','0','0','system:post:remove','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001025,'岗位导出',1761400000000000104,5,'','','','N','Y','F','0','0','system:post:export','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001026,'字典查询',1761400000000000105,1,'#','','','N','Y','F','0','0','system:dict:query','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001027,'字典新增',1761400000000000105,2,'#','','','N','Y','F','0','0','system:dict:add','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001028,'字典修改',1761400000000000105,3,'#','','','N','Y','F','0','0','system:dict:edit','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001029,'字典删除',1761400000000000105,4,'#','','','N','Y','F','0','0','system:dict:remove','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001030,'字典导出',1761400000000000105,5,'#','','','N','Y','F','0','0','system:dict:export','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001031,'参数查询',1761400000000000106,1,'#','','','N','Y','F','0','0','system:config:query','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001032,'参数新增',1761400000000000106,2,'#','','','N','Y','F','0','0','system:config:add','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001033,'参数修改',1761400000000000106,3,'#','','','N','Y','F','0','0','system:config:edit','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001034,'参数删除',1761400000000000106,4,'#','','','N','Y','F','0','0','system:config:remove','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001035,'参数导出',1761400000000000106,5,'#','','','N','Y','F','0','0','system:config:export','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001036,'公告查询',1761400000000000107,1,'#','','','N','Y','F','0','0','system:notice:query','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001037,'公告新增',1761400000000000107,2,'#','','','N','Y','F','0','0','system:notice:add','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001038,'公告修改',1761400000000000107,3,'#','','','N','Y','F','0','0','system:notice:edit','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001039,'公告删除',1761400000000000107,4,'#','','','N','Y','F','0','0','system:notice:remove','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001040,'操作查询',1761400000000000500,1,'#','','','N','Y','F','0','0','monitor:operlog:query','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001041,'操作删除',1761400000000000500,2,'#','','','N','Y','F','0','0','monitor:operlog:remove','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001042,'日志导出',1761400000000000500,4,'#','','','N','Y','F','0','0','monitor:operlog:export','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001043,'登录查询',1761400000000000501,1,'#','','','N','Y','F','0','0','monitor:logininfo:query','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001044,'登录删除',1761400000000000501,2,'#','','','N','Y','F','0','0','monitor:logininfo:remove','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001045,'日志导出',1761400000000000501,3,'#','','','N','Y','F','0','0','monitor:logininfo:export','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001046,'在线查询',1761400000000000109,1,'#','','','N','Y','F','0','0','monitor:online:query','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001047,'批量强退',1761400000000000109,2,'#','','','N','Y','F','0','0','monitor:online:batchLogout','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001048,'单条强退',1761400000000000109,3,'#','','','N','Y','F','0','0','monitor:online:forceLogout','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001050,'账户解锁',1761400000000000501,4,'#','','','N','Y','F','0','0','monitor:logininfo:unlock','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001055,'生成查询',1761400000000000115,1,'#','','','N','Y','F','0','0','tool:gen:query','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001056,'生成修改',1761400000000000115,2,'#','','','N','Y','F','0','0','tool:gen:edit','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001057,'生成删除',1761400000000000115,3,'#','','','N','Y','F','0','0','tool:gen:remove','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001058,'导入代码',1761400000000000115,2,'#','','','N','Y','F','0','0','tool:gen:import','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001059,'预览代码',1761400000000000115,4,'#','','','N','Y','F','0','0','tool:gen:preview','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001060,'生成代码',1761400000000000115,5,'#','','','N','Y','F','0','0','tool:gen:code','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001061,'客户端管理查询',1761400000000000123,1,'#','','','N','Y','F','0','0','system:client:query','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001062,'客户端管理新增',1761400000000000123,2,'#','','','N','Y','F','0','0','system:client:add','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001063,'客户端管理修改',1761400000000000123,3,'#','','','N','Y','F','0','0','system:client:edit','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001064,'客户端管理删除',1761400000000000123,4,'#','','','N','Y','F','0','0','system:client:remove','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001065,'客户端管理导出',1761400000000000123,5,'#','','','N','Y','F','0','0','system:client:export','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001500,'测试单表',1761400000000000005,1,'demo','demo/demo/index','','N','Y','C','0','0','demo:demo:list','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,'测试单表菜单'),(1761400000000001501,'测试单表查询',1761400000000001500,1,'#','','','N','Y','F','0','0','demo:demo:query','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001502,'测试单表新增',1761400000000001500,2,'#','','','N','Y','F','0','0','demo:demo:add','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001503,'测试单表修改',1761400000000001500,3,'#','','','N','Y','F','0','0','demo:demo:edit','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001504,'测试单表删除',1761400000000001500,4,'#','','','N','Y','F','0','0','demo:demo:remove','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001505,'测试单表导出',1761400000000001500,5,'#','','','N','Y','F','0','0','demo:demo:export','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001506,'测试树表',1761400000000000005,1,'tree','demo/tree/index','','N','Y','C','0','0','demo:tree:list','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,'测试树表菜单'),(1761400000000001507,'测试树表查询',1761400000000001506,1,'#','','','N','Y','F','0','0','demo:tree:query','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001508,'测试树表新增',1761400000000001506,2,'#','','','N','Y','F','0','0','demo:tree:add','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001509,'测试树表修改',1761400000000001506,3,'#','','','N','Y','F','0','0','demo:tree:edit','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001510,'测试树表删除',1761400000000001506,4,'#','','','N','Y','F','0','0','demo:tree:remove','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001511,'测试树表导出',1761400000000001506,5,'#','','','N','Y','F','0','0','demo:tree:export','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001600,'文件查询',1761400000000000118,1,'#','','','N','Y','F','0','0','system:oss:query','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001601,'文件上传',1761400000000000118,2,'#','','','N','Y','F','0','0','system:oss:upload','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001602,'文件下载',1761400000000000118,3,'#','','','N','Y','F','0','0','system:oss:download','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001603,'文件删除',1761400000000000118,4,'#','','','N','Y','F','0','0','system:oss:remove','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001620,'配置列表',1761400000000000118,5,'#','','','N','Y','F','0','0','system:ossConfig:list','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001621,'配置添加',1761400000000000118,6,'#','','','N','Y','F','0','0','system:ossConfig:add','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001622,'配置编辑',1761400000000000118,6,'#','','','N','Y','F','0','0','system:ossConfig:edit','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000001623,'配置删除',1761400000000000118,6,'#','','','N','Y','F','0','0','system:ossConfig:remove','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761400000000011616,'工作流',0,6,'workflow','','','N','Y','M','0','0','','workflow','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,''),(1761400000000011618,'我的任务',0,7,'task','','','N','Y','M','0','0','','my-task','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,''),(1761400000000011619,'我的待办',1761400000000011618,2,'taskWaiting','workflow/task/taskWaiting','','N','N','C','0','0','','waiting','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,''),(1761400000000011620,'流程定义',1761400000000011616,3,'processDefinition','workflow/processDefinition/index','','N','N','C','0','0','workflow:definition:list','process-definition','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,''),(1761400000000011621,'流程实例',1761400000000011630,1,'processInstance','workflow/processInstance/index','','N','N','C','0','0','workflow:instance:list','tree-table','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,''),(1761400000000011622,'流程分类',1761400000000011616,1,'category','workflow/category/index','','N','Y','C','0','0','workflow:category:list','category','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,''),(1761400000000011623,'流程分类查询',1761400000000011622,1,'#','','','N','Y','F','0','0','workflow:category:query','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,''),(1761400000000011624,'流程分类新增',1761400000000011622,2,'#','','','N','Y','F','0','0','workflow:category:add','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,''),(1761400000000011625,'流程分类修改',1761400000000011622,3,'#','','','N','Y','F','0','0','workflow:category:edit','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,''),(1761400000000011626,'流程分类删除',1761400000000011622,4,'#','','','N','Y','F','0','0','workflow:category:remove','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,''),(1761400000000011627,'流程分类导出',1761400000000011622,5,'#','','','N','Y','F','0','0','workflow:category:export','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,''),(1761400000000011629,'我发起的',1761400000000011618,1,'myDocument','workflow/task/myDocument','','N','N','C','0','0','workflow:instance:currentList','guide','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,''),(1761400000000011630,'流程监控',1761400000000011616,4,'processMonitor','','','N','Y','M','0','0','','monitor','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,''),(1761400000000011631,'待办任务',1761400000000011630,2,'allTaskWaiting','workflow/task/allTaskWaiting','','N','N','C','0','0','workflow:task:list','waiting','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,''),(1761400000000011632,'我的已办',1761400000000011618,3,'taskFinish','workflow/task/taskFinish','','N','N','C','0','0','','finish','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,''),(1761400000000011633,'我的抄送',1761400000000011618,4,'taskCopyList','workflow/task/taskCopyList','','N','N','C','0','0','','my-copy','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,''),(1761400000000011638,'请假申请',1761400000000000005,1,'leave','workflow/leave/index','','N','Y','C','0','0','workflow:leave:list','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,'请假申请菜单'),(1761400000000011639,'请假申请查询',1761400000000011638,1,'#','','','N','Y','F','0','0','workflow:leave:query','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,''),(1761400000000011640,'请假申请新增',1761400000000011638,2,'#','','','N','Y','F','0','0','workflow:leave:add','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,''),(1761400000000011641,'请假申请修改',1761400000000011638,3,'#','','','N','Y','F','0','0','workflow:leave:edit','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,''),(1761400000000011642,'请假申请删除',1761400000000011638,4,'#','','','N','Y','F','0','0','workflow:leave:remove','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,''),(1761400000000011643,'请假申请导出',1761400000000011638,5,'#','','','N','Y','F','0','0','workflow:leave:export','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,''),(1761400000000011644,'流程定义查询',1761400000000011620,1,'#','','','N','Y','F','0','0','workflow:definition:query','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,''),(1761400000000011645,'流程定义新增',1761400000000011620,2,'#','','','N','Y','F','0','0','workflow:definition:add','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,''),(1761400000000011646,'流程定义修改',1761400000000011620,3,'#','','','N','Y','F','0','0','workflow:definition:edit','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,''),(1761400000000011647,'流程定义删除',1761400000000011620,4,'#','','','N','Y','F','0','0','workflow:definition:remove','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,''),(1761400000000011648,'流程定义导出',1761400000000011620,5,'#','','','N','Y','F','0','0','workflow:definition:export','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,''),(1761400000000011649,'流程定义导入',1761400000000011620,6,'#','','','N','Y','F','0','0','workflow:definition:import','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,''),(1761400000000011650,'流程定义发布/取消发布',1761400000000011620,7,'#','','','N','Y','F','0','0','workflow:definition:publish','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,''),(1761400000000011651,'流程定义复制',1761400000000011620,8,'#','','','N','Y','F','0','0','workflow:definition:copy','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,''),(1761400000000011652,'流程定义激活/挂起',1761400000000011620,9,'#','','','N','Y','F','0','0','workflow:definition:active','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,''),(1761400000000011653,'流程实例查询',1761400000000011621,1,'#','','','N','Y','F','0','0','workflow:instance:query','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,''),(1761400000000011654,'流程变量查询',1761400000000011621,2,'#','','','N','Y','F','0','0','workflow:instance:variableQuery','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,''),(1761400000000011655,'流程变量修改',1761400000000011621,3,'#','','','N','Y','F','0','0','workflow:instance:variable','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,''),(1761400000000011656,'流程实例激活/挂起',1761400000000011621,4,'#','','','N','Y','F','0','0','workflow:instance:active','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,''),(1761400000000011657,'流程实例删除',1761400000000011621,5,'#','','','N','Y','F','0','0','workflow:instance:remove','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,''),(1761400000000011658,'流程实例作废',1761400000000011621,6,'#','','','N','Y','F','0','0','workflow:instance:invalid','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,''),(1761400000000011659,'流程实例撤销',1761400000000011621,7,'#','','','N','Y','F','0','0','workflow:instance:cancel','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,''),(1761400000000011660,'待办任务修改',1761400000000011631,1,'#','','','N','Y','F','0','0','workflow:task:edit','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,''),(1761400000000011700,'流程设计',1761400000000011616,5,'design/index','workflow/processDefinition/design','','N','N','C','1','0','workflow:leave:edit','#','/workflow/processDefinition','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,''),(1761400000000011701,'请假申请',1761400000000011616,6,'leaveEdit/index','workflow/leave/leaveEdit','','N','N','C','1','0','workflow:leave:edit','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,''),(1761400000000011801,'流程表达式',1761400000000011616,2,'spel','workflow/spel/index','','N','Y','C','0','0','workflow:spel:list','input','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',1761100000000000001,'2026-09-08 11:29:20','流程达式定义菜单'),(1761400000000011802,'流程达式定义查询',1761400000000011801,1,'#','',NULL,'N','Y','F','0','0','workflow:spel:query','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,''),(1761400000000011803,'流程达式定义新增',1761400000000011801,2,'#','',NULL,'N','Y','F','0','0','workflow:spel:add','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,''),(1761400000000011804,'流程达式定义修改',1761400000000011801,3,'#','',NULL,'N','Y','F','0','0','workflow:spel:edit','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,''),(1761400000000011805,'流程达式定义删除',1761400000000011801,4,'#','',NULL,'N','Y','F','0','0','workflow:spel:remove','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,''),(1761400000000011806,'流程达式定义导出',1761400000000011801,5,'#','',NULL,'N','Y','F','0','0','workflow:spel:export','#','','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,''),(1772000000000000001,'地磁平台',0,1,'pp','',NULL,'0','0','M','0','0','','platform','','',NULL,1,'2026-09-10 21:55:23',NULL,NULL,'地磁导航综合管理平台'),(1772000000000011001,'工作台',1772000000000000001,1,'dashboard','prototype/dashboard',NULL,'1','0','C','0','0','','dashboard','','',NULL,1,'2026-09-10 21:55:23',NULL,NULL,''),(1772000000000011002,'GIS 资源管理',1772000000000000001,2,'gis','prototype/gis',NULL,'1','0','C','0','0','','map','','',NULL,1,'2026-09-10 21:55:23',NULL,NULL,''),(1772000000000011003,'飞行任务',1772000000000000001,3,'tasks','prototype/tasks',NULL,'1','0','C','0','0','','task','','',NULL,1,'2026-09-10 21:55:23',NULL,NULL,''),(1772000000000011004,'航线规划',1772000000000000001,4,'mission-plan','prototype/mission-plan',NULL,'1','0','C','0','0','','guide','','',NULL,1,'2026-09-10 21:55:23',NULL,NULL,''),(1772000000000011005,'终端管控',1772000000000000001,5,'devices','prototype/devices',NULL,'1','0','C','0','0','','device','','',NULL,1,'2026-09-10 21:55:23',NULL,NULL,''),(1772000000000011006,'数据中心',1772000000000000001,6,'data','prototype/data',NULL,'1','0','C','0','0','','search','','',NULL,1,'2026-09-10 21:55:23',NULL,NULL,''),(1772000000000011007,'数据曲线',1772000000000000001,7,'curves','prototype/curves',NULL,'1','0','C','0','0','','chart','','',NULL,1,'2026-09-10 21:55:23',NULL,NULL,''),(1772000000000011008,'磁图生产',1772000000000000001,8,'production','prototype/production',NULL,'1','0','C','0','0','','cog','','',NULL,1,'2026-09-10 21:55:23',NULL,NULL,''),(1772000000000011009,'磁图产品库',1772000000000000001,9,'magmap','prototype/magmap',NULL,'1','0','C','0','0','','international','','',NULL,1,'2026-09-10 21:55:23',NULL,NULL,''),(1772000000000011010,'分析算法',1772000000000000001,10,'algo','prototype/algo',NULL,'1','0','C','0','0','','calculator','','',NULL,1,'2026-09-10 21:55:23',NULL,NULL,''),(1772000000000011011,'算法调度',1772000000000000001,11,'python','prototype/python',NULL,'1','0','C','0','0','','code','','',NULL,1,'2026-09-10 21:55:23',NULL,NULL,''),(1772000000000011012,'数据源',1772000000000000001,12,'datasource','prototype/datasource',NULL,'1','0','C','0','0','','database','','',NULL,1,'2026-09-10 21:55:23',NULL,NULL,''),(1772000000000011013,'实时监控',1772000000000000001,13,'monitor','prototype/monitor',NULL,'1','0','C','0','0','','video','','',NULL,1,'2026-09-10 21:55:23',NULL,NULL,''),(1772000000000011014,'数据回放',1772000000000000001,14,'replay','prototype/replay',NULL,'1','0','C','0','0','','time','','',NULL,1,'2026-09-10 21:55:23',NULL,NULL,''),(1772000000000011015,'通信网关',1772000000000000001,15,'gateway','prototype/gateway',NULL,'1','0','C','0','0','','send','','',NULL,1,'2026-09-10 21:55:23',NULL,NULL,''),(1772000000000011016,'告警中心',1772000000000000001,16,'alerts','prototype/alerts',NULL,'1','0','C','0','0','','warning','','',NULL,1,'2026-09-10 21:55:23',NULL,NULL,''),(1772000000000011017,'审计中心',1772000000000000001,17,'audit','prototype/audit',NULL,'1','0','C','0','0','','documentation','','',NULL,1,'2026-09-10 21:55:23',NULL,NULL,''),(1772000000000011018,'接口管理',1772000000000000001,18,'api','prototype/api',NULL,'1','0','C','0','0','','link','','',NULL,1,'2026-09-10 21:55:23',NULL,NULL,''),(1772000000000011019,'系统管理',1772000000000000001,19,'system','prototype/system',NULL,'1','0','C','0','0','','setting','','',NULL,1,'2026-09-10 21:55:23',NULL,NULL,''),(1772000000000011020,'运维中心',1772000000000000001,20,'ops','prototype/ops',NULL,'1','0','C','0','0','','tool','','',NULL,1,'2026-09-10 21:55:23',NULL,NULL,''),(1772000000000011021,'需求对照',1772000000000000001,21,'gaps','prototype/gaps',NULL,'1','0','C','0','0','','form','','',NULL,1,'2026-09-10 21:55:23',NULL,NULL,'');
/*!40000 ALTER TABLE `sys_menu` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `sys_message`
--

DROP TABLE IF EXISTS `sys_message`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `sys_message` (
  `message_id` bigint NOT NULL COMMENT '消息ID',
  `category` varchar(20) COLLATE utf8mb4_general_ci NOT NULL COMMENT '消息分组(system/notice/workflow)',
  `type` varchar(20) COLLATE utf8mb4_general_ci NOT NULL COMMENT '消息类型',
  `source` varchar(20) COLLATE utf8mb4_general_ci NOT NULL COMMENT '消息来源',
  `title` varchar(100) COLLATE utf8mb4_general_ci DEFAULT '' COMMENT '标题',
  `message` varchar(500) COLLATE utf8mb4_general_ci DEFAULT '' COMMENT '摘要消息',
  `content` longtext COLLATE utf8mb4_general_ci COMMENT '详细内容',
  `data_json` longtext COLLATE utf8mb4_general_ci COMMENT '扩展数据JSON',
  `path` varchar(500) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '前端跳转路径',
  `send_user_ids` varchar(2000) COLLATE utf8mb4_general_ci NOT NULL DEFAULT '0' COMMENT '目标用户ID串，0表示全局',
  `create_dept` bigint DEFAULT NULL COMMENT '创建部门',
  `create_by` bigint DEFAULT NULL COMMENT '创建者',
  `create_time` datetime DEFAULT NULL COMMENT '创建时间',
  `update_by` bigint DEFAULT NULL COMMENT '更新者',
  `update_time` datetime DEFAULT NULL COMMENT '更新时间',
  PRIMARY KEY (`message_id`),
  KEY `idx_sys_message_category_time` (`category`,`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='消息记录表';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `sys_message`
--

LOCK TABLES `sys_message` WRITE;
/*!40000 ALTER TABLE `sys_message` DISABLE KEYS */;
INSERT INTO `sys_message` VALUES (2097170370897494017,'system','message','backend','系统消息','上午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-09-08 11:49:15',-1,'2026-09-08 11:49:15'),(2097251190235881474,'system','message','backend','系统消息','下午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-09-08 17:10:23',-1,'2026-09-08 17:10:23'),(2097492213145104386,'system','message','backend','系统消息','上午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-09-09 09:08:08',-1,'2026-09-09 09:08:08'),(2097506967041437698,'system','message','backend','系统消息','上午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-09-09 10:06:45',-1,'2026-09-09 10:06:45'),(2097602308973621250,'system','message','backend','系统消息','下午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-09-09 16:25:37',-1,'2026-09-09 16:25:37'),(2097607830196023298,'system','message','backend','系统消息','下午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-09-09 16:47:33',-1,'2026-09-09 16:47:33'),(2097630600598482945,'system','message','backend','系统消息','下午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-09-09 18:18:02',-1,'2026-09-09 18:18:02'),(2097658940814348289,'system','message','backend','系统消息','晚上好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-09-09 20:10:39',-1,'2026-09-09 20:10:39'),(2097662660897779713,'system','message','backend','系统消息','晚上好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-09-09 20:25:26',-1,'2026-09-09 20:25:26'),(2097664168221601794,'system','message','backend','系统消息','晚上好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-09-09 20:31:25',-1,'2026-09-09 20:31:25'),(2097664704144601090,'system','message','backend','系统消息','晚上好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-09-09 20:33:33',-1,'2026-09-09 20:33:33'),(2097665405805522946,'system','message','backend','系统消息','晚上好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-09-09 20:36:20',-1,'2026-09-09 20:36:20'),(2097676544568315906,'system','message','backend','系统消息','晚上好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-09-09 21:20:36',-1,'2026-09-09 21:20:36'),(2097686070969356290,'system','message','backend','系统消息','晚上好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-09-09 21:58:27',-1,'2026-09-09 21:58:27'),(2098037040379187202,'system','message','backend','系统消息','晚上好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-09-10 21:13:05',-1,'2026-09-10 21:13:05'),(2098059788740509698,'system','message','backend','系统消息','晚上好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-09-10 22:43:28',-1,'2026-09-10 22:43:28'),(2098192468731805698,'system','message','backend','系统消息','上午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-09-11 07:30:42',-1,'2026-09-11 07:30:42'),(2098196648041193474,'system','message','backend','系统消息','上午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-09-11 07:47:18',-1,'2026-09-11 07:47:18'),(2098196716701949953,'system','message','backend','系统消息','上午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-09-11 07:47:35',-1,'2026-09-11 07:47:35'),(2098200214025838593,'system','message','backend','系统消息','上午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-09-11 08:01:28',-1,'2026-09-11 08:01:28'),(2098200232526913538,'system','message','backend','系统消息','上午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-09-11 08:01:33',-1,'2026-09-11 08:01:33'),(2098200246061932546,'system','message','backend','系统消息','上午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-09-11 08:01:36',-1,'2026-09-11 08:01:36'),(2098200259072663554,'system','message','backend','系统消息','上午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-09-11 08:01:39',-1,'2026-09-11 08:01:39'),(2098202186833580033,'system','message','backend','系统消息','上午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-09-11 08:09:19',-1,'2026-09-11 08:09:19'),(2098206033027125250,'system','message','backend','系统消息','上午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-09-11 08:24:36',-1,'2026-09-11 08:24:36'),(2098215288748707842,'system','message','backend','系统消息','上午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-09-11 09:01:22',-1,'2026-09-11 09:01:22'),(2098215990283800577,'system','message','backend','系统消息','上午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-09-11 09:04:10',-1,'2026-09-11 09:04:10'),(2098244775804755970,'system','message','backend','系统消息','上午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-09-11 10:58:33',-1,'2026-09-11 10:58:33'),(2098244923419090946,'system','message','backend','系统消息','上午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-09-11 10:59:08',-1,'2026-09-11 10:59:08'),(2098321138079326210,'system','message','backend','系统消息','下午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-09-11 16:01:59',-1,'2026-09-11 16:01:59'),(2098339480651522050,'system','message','backend','系统消息','下午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-09-11 17:14:52',-1,'2026-09-11 17:14:52'),(2098350609897447425,'system','message','backend','系统消息','下午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-09-11 17:59:06',-1,'2026-09-11 17:59:06'),(2098355540830281730,'system','message','backend','系统消息','下午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-09-11 18:18:41',-1,'2026-09-11 18:18:41'),(2098365022264193026,'system','message','backend','系统消息','下午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-09-11 18:56:22',-1,'2026-09-11 18:56:22'),(2098387045371719681,'system','message','backend','系统消息','晚上好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-09-11 20:23:52',-1,'2026-09-11 20:23:52'),(2098405372500451329,'system','message','backend','系统消息','晚上好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-09-11 21:36:42',-1,'2026-09-11 21:36:42'),(2098406159322521602,'system','message','backend','系统消息','晚上好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-09-11 21:39:50',-1,'2026-09-11 21:39:50'),(2098406236489326593,'system','message','backend','系统消息','晚上好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-09-11 21:40:08',-1,'2026-09-11 21:40:08'),(2098406602480099330,'system','message','backend','系统消息','晚上好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-09-11 21:41:35',-1,'2026-09-11 21:41:35'),(2098406816746119169,'system','message','backend','系统消息','晚上好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-09-11 21:42:26',-1,'2026-09-11 21:42:26'),(2098410866451488770,'system','message','backend','系统消息','晚上好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-09-11 21:58:32',-1,'2026-09-11 21:58:32'),(2098410921950519298,'system','message','backend','系统消息','晚上好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-09-11 21:58:45',-1,'2026-09-11 21:58:45'),(2098414401415069697,'system','message','backend','系统消息','晚上好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-09-11 22:12:35',-1,'2026-09-11 22:12:35'),(2098963716738334721,'system','message','backend','系统消息','上午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-09-13 10:35:22',-1,'2026-09-13 10:35:22'),(2098967350213558274,'system','message','backend','系统消息','上午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-09-13 10:49:48',-1,'2026-09-13 10:49:48'),(2098967416659722242,'system','message','backend','系统消息','上午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-09-13 10:50:04',-1,'2026-09-13 10:50:04'),(2098967890238586882,'system','message','backend','系统消息','上午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-09-13 10:51:57',-1,'2026-09-13 10:51:57'),(2098970272481624066,'system','message','backend','系统消息','上午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-09-13 11:01:25',-1,'2026-09-13 11:01:25'),(2099127759433510913,'system','message','backend','系统消息','晚上好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-09-13 21:27:12',-1,'2026-09-13 21:27:12'),(2099128084412379137,'system','message','backend','系统消息','晚上好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-09-13 21:28:30',-1,'2026-09-13 21:28:30'),(2099128577356345345,'system','message','backend','系统消息','晚上好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-09-13 21:30:27',-1,'2026-09-13 21:30:27'),(2099131215219478529,'system','message','backend','系统消息','晚上好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-09-13 21:40:56',-1,'2026-09-13 21:40:56'),(2099294865557204994,'system','message','backend','系统消息','上午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-09-14 08:31:14',-1,'2026-09-14 08:31:14'),(2099298431093092354,'system','message','backend','系统消息','上午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-09-14 08:45:24',-1,'2026-09-14 08:45:24'),(2102320984698499074,'system','message','backend','系统消息','下午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-09-22 16:55:57',-1,'2026-09-22 16:55:57'),(2107088706558615553,'system','message','backend','系统消息','晚上好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-05 20:41:10',-1,'2026-10-05 20:41:10'),(2107342725517193217,'system','message','backend','系统消息','下午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-06 13:30:33',-1,'2026-10-06 13:30:33'),(2107661645696004098,'system','message','backend','系统消息','上午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-07 10:37:49',-1,'2026-10-07 10:37:49'),(2107722856462389250,'system','message','backend','系统消息','下午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-07 14:41:03',-1,'2026-10-07 14:41:03'),(2107724579771879425,'system','message','backend','系统消息','下午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-07 14:47:54',-1,'2026-10-07 14:47:54'),(2107725513214234626,'system','message','backend','系统消息','下午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-07 14:51:37',-1,'2026-10-07 14:51:37'),(2107725933244420098,'system','message','backend','系统消息','下午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-07 14:53:17',-1,'2026-10-07 14:53:17'),(2107726051695759362,'system','message','backend','系统消息','下午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-07 14:53:45',-1,'2026-10-07 14:53:45'),(2107726943794860033,'system','message','backend','系统消息','下午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-07 14:57:18',-1,'2026-10-07 14:57:18'),(2107728533410910210,'system','message','backend','系统消息','下午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-07 15:03:37',-1,'2026-10-07 15:03:37'),(2107803087743324161,'system','message','backend','系统消息','晚上好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-07 19:59:52',-1,'2026-10-07 19:59:52'),(2107819252880183298,'system','message','backend','系统消息','晚上好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-07 21:04:06',-1,'2026-10-07 21:04:06'),(2107995928935206914,'system','message','backend','系统消息','上午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-08 08:46:09',-1,'2026-10-08 08:46:09'),(2107997497256775682,'system','message','backend','系统消息','上午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-08 08:52:23',-1,'2026-10-08 08:52:23'),(2108042835871076353,'system','message','backend','系统消息','上午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-08 11:52:32',-1,'2026-10-08 11:52:32'),(2108043586756349953,'system','message','backend','系统消息','上午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-08 11:55:31',-1,'2026-10-08 11:55:31'),(2108046655560814593,'system','message','backend','系统消息','中午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-08 12:07:43',-1,'2026-10-08 12:07:43'),(2108047849918238722,'system','message','backend','系统消息','中午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-08 12:12:28',-1,'2026-10-08 12:12:28'),(2108048145511813121,'system','message','backend','系统消息','中午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-08 12:13:38',-1,'2026-10-08 12:13:38'),(2108049403618463745,'system','message','backend','系统消息','中午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-08 12:18:38',-1,'2026-10-08 12:18:38'),(2108051635134992385,'system','message','backend','系统消息','中午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-08 12:27:30',-1,'2026-10-08 12:27:30'),(2108053465378263042,'system','message','backend','系统消息','中午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-08 12:34:47',-1,'2026-10-08 12:34:47'),(2108053697759481858,'system','message','backend','系统消息','中午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-08 12:35:42',-1,'2026-10-08 12:35:42'),(2108054782763012098,'system','message','backend','系统消息','中午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-08 12:40:01',-1,'2026-10-08 12:40:01'),(2108055846899879937,'system','message','backend','系统消息','中午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-08 12:44:14',-1,'2026-10-08 12:44:14'),(2108057590253948930,'system','message','backend','系统消息','中午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-08 12:51:10',-1,'2026-10-08 12:51:10'),(2108152966763974657,'system','message','backend','系统消息','晚上好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-08 19:10:10',-1,'2026-10-08 19:10:10'),(2108159723032743938,'system','message','backend','系统消息','晚上好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-08 19:37:00',-1,'2026-10-08 19:37:00'),(2108160206757629953,'system','message','backend','系统消息','晚上好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-08 19:38:56',-1,'2026-10-08 19:38:56'),(2108160648610779138,'system','message','backend','系统消息','晚上好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-08 19:40:41',-1,'2026-10-08 19:40:41'),(2108160759562702849,'system','message','backend','系统消息','晚上好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-08 19:41:07',-1,'2026-10-08 19:41:07'),(2108162270803988482,'system','message','backend','系统消息','晚上好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-08 19:47:08',-1,'2026-10-08 19:47:08'),(2108185440864899074,'system','message','backend','系统消息','晚上好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-08 21:19:12',-1,'2026-10-08 21:19:12'),(2108190698940862466,'system','message','backend','系统消息','晚上好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-08 21:40:06',-1,'2026-10-08 21:40:06'),(2108192228473507841,'system','message','backend','系统消息','晚上好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-08 21:46:10',-1,'2026-10-08 21:46:10'),(2108200278286602241,'system','message','backend','系统消息','晚上好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-08 22:18:09',-1,'2026-10-08 22:18:09'),(2108209237424803842,'system','message','backend','系统消息','晚上好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-08 22:53:45',-1,'2026-10-08 22:53:45'),(2108360324559605762,'system','message','backend','系统消息','上午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-09 08:54:07',-1,'2026-10-09 08:54:07'),(2108361187705425921,'system','message','backend','系统消息','上午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-09 08:57:33',-1,'2026-10-09 08:57:33'),(2108372457796079618,'system','message','backend','系统消息','上午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-09 09:42:20',-1,'2026-10-09 09:42:20'),(2108372883245305857,'system','message','backend','系统消息','上午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-09 09:44:02',-1,'2026-10-09 09:44:02'),(2108379974399889410,'system','message','backend','系统消息','上午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-09 10:12:12',-1,'2026-10-09 10:12:12'),(2108380300385390594,'system','message','backend','系统消息','上午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-09 10:13:30',-1,'2026-10-09 10:13:30'),(2108380357163683841,'system','message','backend','系统消息','上午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-09 10:13:44',-1,'2026-10-09 10:13:44'),(2108380553507442690,'system','message','backend','系统消息','上午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-09 10:14:30',-1,'2026-10-09 10:14:30'),(2108380794155634689,'system','message','backend','系统消息','上午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-09 10:15:28',-1,'2026-10-09 10:15:28'),(2108381245261418497,'system','message','backend','系统消息','上午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-09 10:17:15',-1,'2026-10-09 10:17:15'),(2108381695478009858,'system','message','backend','系统消息','上午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-09 10:19:03',-1,'2026-10-09 10:19:03'),(2108383653366534145,'system','message','backend','系统消息','上午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-09 10:26:49',-1,'2026-10-09 10:26:49'),(2108398956604571650,'system','message','backend','系统消息','上午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-09 11:27:38',-1,'2026-10-09 11:27:38'),(2108747193798639618,'system','message','backend','系统消息','上午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-10 10:31:24',-1,'2026-10-10 10:31:24'),(2108749692618162178,'system','message','backend','系统消息','上午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-10 10:41:20',-1,'2026-10-10 10:41:20'),(2108764636001701889,'system','message','backend','系统消息','上午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-10 11:40:43',-1,'2026-10-10 11:40:43'),(2108872471757864962,'system','message','backend','系统消息','下午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-10 18:49:13',-1,'2026-10-10 18:49:13'),(2108872556302450690,'system','message','backend','系统消息','下午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-10 18:49:33',-1,'2026-10-10 18:49:33'),(2108872776927035394,'system','message','backend','系统消息','下午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-10 18:50:26',-1,'2026-10-10 18:50:26'),(2108873223331004417,'system','message','backend','系统消息','下午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-10 18:52:12',-1,'2026-10-10 18:52:12'),(2108873416570978305,'system','message','backend','系统消息','下午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-10 18:52:58',-1,'2026-10-10 18:52:58'),(2108873522481348609,'system','message','backend','系统消息','下午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-10 18:53:23',-1,'2026-10-10 18:53:23'),(2108884553194684418,'system','message','backend','系统消息','晚上好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-10 19:37:13',-1,'2026-10-10 19:37:13'),(2108884743024689153,'system','message','backend','系统消息','晚上好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-10 19:37:59',-1,'2026-10-10 19:37:59'),(2108886528493764609,'system','message','backend','系统消息','晚上好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-10 19:45:04',-1,'2026-10-10 19:45:04'),(2108886583086825474,'system','message','backend','系统消息','晚上好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-10 19:45:17',-1,'2026-10-10 19:45:17'),(2108886663600685058,'system','message','backend','系统消息','晚上好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-10 19:45:36',-1,'2026-10-10 19:45:36'),(2108886663617462274,'system','message','backend','系统消息','晚上好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-10 19:45:36',-1,'2026-10-10 19:45:36'),(2108886772589674498,'system','message','backend','系统消息','晚上好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-10 19:46:02',-1,'2026-10-10 19:46:02'),(2108948929633206273,'system','message','backend','系统消息','晚上好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-10 23:53:02',-1,'2026-10-10 23:53:02'),(2108949013888385025,'system','message','backend','系统消息','晚上好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-10 23:53:22',-1,'2026-10-10 23:53:22'),(2108949128384495618,'system','message','backend','系统消息','晚上好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-10 23:53:49',-1,'2026-10-10 23:53:49'),(2108949261977272321,'system','message','backend','系统消息','晚上好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-10 23:54:21',-1,'2026-10-10 23:54:21'),(2108949384929099778,'system','message','backend','系统消息','晚上好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-10 23:54:50',-1,'2026-10-10 23:54:50'),(2108949502944231425,'system','message','backend','系统消息','晚上好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-10 23:55:19',-1,'2026-10-10 23:55:19'),(2108950464052215809,'system','message','backend','系统消息','晚上好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-10 23:59:08',-1,'2026-10-10 23:59:08'),(2109116730674081794,'system','message','backend','系统消息','上午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-11 10:59:49',-1,'2026-10-11 10:59:49'),(2109116846189408258,'system','message','backend','系统消息','上午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-11 11:00:16',-1,'2026-10-11 11:00:16'),(2109116890158297090,'system','message','backend','系统消息','上午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-11 11:00:27',-1,'2026-10-11 11:00:27'),(2109118303357726722,'system','message','backend','系统消息','上午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-11 11:06:04',-1,'2026-10-11 11:06:04'),(2109118309422690306,'system','message','backend','系统消息','上午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-11 11:06:05',-1,'2026-10-11 11:06:05'),(2109118355740389378,'system','message','backend','系统消息','上午好，欢迎登录 RuoYi-Vue-Plus 后台管理系统',NULL,NULL,NULL,'1761100000000000001',-1,-1,'2026-10-11 11:06:16',-1,'2026-10-11 11:06:16');
/*!40000 ALTER TABLE `sys_message` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `sys_notice`
--

DROP TABLE IF EXISTS `sys_notice`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `sys_notice` (
  `notice_id` bigint NOT NULL COMMENT '公告ID',
  `notice_title` varchar(50) COLLATE utf8mb4_general_ci NOT NULL COMMENT '公告标题',
  `notice_type` char(1) COLLATE utf8mb4_general_ci NOT NULL COMMENT '公告类型（1通知 2公告）',
  `notice_content` longblob COMMENT '公告内容',
  `status` char(1) COLLATE utf8mb4_general_ci DEFAULT '0' COMMENT '公告状态（0正常 1关闭）',
  `create_dept` bigint DEFAULT NULL COMMENT '创建部门',
  `create_by` bigint DEFAULT NULL COMMENT '创建者',
  `create_time` datetime DEFAULT NULL COMMENT '创建时间',
  `update_by` bigint DEFAULT NULL COMMENT '更新者',
  `update_time` datetime DEFAULT NULL COMMENT '更新时间',
  `remark` varchar(255) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '备注',
  PRIMARY KEY (`notice_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='通知公告表';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `sys_notice`
--

LOCK TABLES `sys_notice` WRITE;
/*!40000 ALTER TABLE `sys_notice` DISABLE KEYS */;
INSERT INTO `sys_notice` VALUES (1761800000000000001,'温馨提醒：2018-07-01 新版本发布啦','2',_binary '新版本内容','0',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,'管理员'),(1761800000000000002,'维护通知：2018-07-01 系统凌晨维护','1',_binary '维护内容','0',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',NULL,NULL,'管理员');
/*!40000 ALTER TABLE `sys_notice` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `sys_oper_log`
--

DROP TABLE IF EXISTS `sys_oper_log`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `sys_oper_log` (
  `oper_id` bigint NOT NULL COMMENT '日志主键',
  `title` varchar(50) COLLATE utf8mb4_general_ci DEFAULT '' COMMENT '模块标题',
  `business_type` int DEFAULT '0' COMMENT '业务类型（0其它 1新增 2修改 3删除）',
  `method` varchar(100) COLLATE utf8mb4_general_ci DEFAULT '' COMMENT '方法名称',
  `request_method` varchar(10) COLLATE utf8mb4_general_ci DEFAULT '' COMMENT '请求方式',
  `operator_type` int DEFAULT '0' COMMENT '操作类别（0其它 1后台用户 2手机端用户）',
  `oper_name` varchar(50) COLLATE utf8mb4_general_ci DEFAULT '' COMMENT '操作人员',
  `user_id` bigint DEFAULT NULL COMMENT '操作用户ID',
  `dept_id` bigint DEFAULT NULL COMMENT '操作部门ID',
  `dept_name` varchar(50) COLLATE utf8mb4_general_ci DEFAULT '' COMMENT '部门名称',
  `client_key` varchar(32) COLLATE utf8mb4_general_ci DEFAULT '' COMMENT '客户端',
  `device_type` varchar(32) COLLATE utf8mb4_general_ci DEFAULT '' COMMENT '设备类型',
  `browser` varchar(50) COLLATE utf8mb4_general_ci DEFAULT '' COMMENT '浏览器类型',
  `os` varchar(50) COLLATE utf8mb4_general_ci DEFAULT '' COMMENT '操作系统',
  `oper_url` varchar(255) COLLATE utf8mb4_general_ci DEFAULT '' COMMENT '请求URL',
  `oper_ip` varchar(128) COLLATE utf8mb4_general_ci DEFAULT '' COMMENT '主机地址',
  `oper_location` varchar(255) COLLATE utf8mb4_general_ci DEFAULT '' COMMENT '操作地点',
  `oper_param` varchar(4000) COLLATE utf8mb4_general_ci DEFAULT '' COMMENT '请求参数',
  `json_result` varchar(4000) COLLATE utf8mb4_general_ci DEFAULT '' COMMENT '返回参数',
  `status` int DEFAULT '0' COMMENT '操作状态（0正常 1异常）',
  `error_msg` varchar(4000) COLLATE utf8mb4_general_ci DEFAULT '' COMMENT '错误消息',
  `oper_time` datetime DEFAULT NULL COMMENT '操作时间',
  `cost_time` bigint DEFAULT '0' COMMENT '消耗时间',
  PRIMARY KEY (`oper_id`),
  KEY `idx_sys_oper_log_bt` (`business_type`),
  KEY `idx_sys_oper_log_uid` (`user_id`),
  KEY `idx_sys_oper_log_s` (`status`),
  KEY `idx_sys_oper_log_ot` (`oper_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='操作日志记录';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `sys_oper_log`
--

LOCK TABLES `sys_oper_log` WRITE;
/*!40000 ALTER TABLE `sys_oper_log` DISABLE KEYS */;
INSERT INTO `sys_oper_log` VALUES (2097662641281019906,'操作审计',1,'org.dromara.mag.controller.MagController.auditAdd()','POST',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Unknown','Unknown','/mag/audit','127.0.0.1','内网IP','{\"action\":\"mag.audit.append\",\"detail\":null,\"hash\":\"058157c7ab2329d8249463ac7843ff9096088a25998f99fa7fa97636be07b18b\",\"id\":19,\"ip\":null,\"operator\":\"magtest\",\"prevHash\":null,\"resource\":\"integration:test\",\"subjectType\":null,\"ts\":\"2026-09-09 20:25:21\",\"userAgent\":null}','{\"code\":200,\"data\":{\"action\":\"mag.audit.append\",\"detail\":null,\"hash\":\"058157c7ab2329d8249463ac7843ff9096088a25998f99fa7fa97636be07b18b\",\"id\":19,\"ip\":null,\"operator\":\"magtest\",\"prevHash\":null,\"resource\":\"integration:test\",\"subjectType\":null,\"ts\":\"2026-09-09 20:25:21\",\"userAgent\":null},\"msg\":\"操作成功\"}',0,'','2026-09-09 20:25:21',24),(2098200225253990402,'航线规划提交',1,'org.dromara.mag.controller.MagController.planSubmit()','POST',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Unknown','Unknown','/mag/plan/9001/submit','127.0.0.1','内网IP','9001','{\"code\":200,\"data\":{\"backfillRatio\":null,\"code\":\"MAP-2026-8289\",\"createdAt\":\"2026-09-11 08:01:30\",\"createdBy\":\"zhanggui\",\"heightLayer\":\"100m\",\"id\":1007,\"missionType\":\"mapping\",\"name\":\"华东试验场-A区建图\",\"paramsSnapshot\":\"{\\\"pattern\\\":\\\"grid\\\",\\\"weightPoints\\\":24,\\\"sampleRateHz\\\":100,\\\"overlapPct\\\":30,\\\"speedMs\\\":8,\\\"heightLayer\\\":\\\"100m\\\",\\\"sensors\\\":{\\\"imu\\\":true,\\\"mag\\\":true,\\\"gnss\\\":true,\\\"camera\\\":false},\\\"validation\\\":{\\\"nfz\\\":true,\\\"coord\\\":true,\\\"clearance\\\":true},\\\"routeValid\\\":true,\\\"nfzConflict\\\":false}\",\"priority\":\"normal\",\"progress\":0,\"projectId\":1,\"publishTime\":null,\"region\":null,\"reviewTime\":null,\"reviewer\":null,\"reviewerComment\":null,\"route\":null,\"status\":\"PENDING_REVIEW\",\"updatedAt\":\"2026-09-11 08:01:30\",\"version\":1},\"msg\":\"操作成功\"}',0,'','2026-09-11 08:01:31',38),(2098202166151467009,'航线规划',1,'org.dromara.mag.controller.MagController.planAdd()','POST',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Unknown','Unknown','/mag/plan','127.0.0.1','内网IP','{\"createdAt\":\"2026-09-11 08:09:13\",\"createdBy\":\"admin\",\"heightLayer\":\"50m\",\"id\":9004,\"missionId\":null,\"missionType\":\"mapping\",\"nfzConflict\":false,\"overlapPct\":35,\"planName\":\"E2E-自动化-建图计划\",\"projectId\":1,\"routeJson\":\"{\\\"type\\\":\\\"LineString\\\",\\\"coordinates\\\":[[121.45,31.23],[121.46,31.24]]}\",\"routeValid\":true,\"sampleRateHz\":200,\"scanPattern\":\"bow\",\"sensorsJson\":\"{\\\"imu\\\":true,\\\"mag\\\":true,\\\"gnss\\\":true,\\\"camera\\\":true}\",\"speedMs\":6,\"status\":\"DRAFT\",\"updatedAt\":\"2026-09-11 08:09:13\",\"validationJson\":\"{\\\"nfz\\\":true,\\\"coord\\\":true,\\\"clearance\\\":true}\",\"waypoints\":18}','{\"code\":200,\"data\":{\"createdAt\":\"2026-09-11 08:09:13\",\"createdBy\":\"admin\",\"heightLayer\":\"50m\",\"id\":9004,\"missionId\":null,\"missionType\":\"mapping\",\"nfzConflict\":false,\"overlapPct\":35,\"planName\":\"E2E-自动化-建图计划\",\"projectId\":1,\"routeJson\":\"{\\\"type\\\":\\\"LineString\\\",\\\"coordinates\\\":[[121.45,31.23],[121.46,31.24]]}\",\"routeValid\":true,\"sampleRateHz\":200,\"scanPattern\":\"bow\",\"sensorsJson\":\"{\\\"imu\\\":true,\\\"mag\\\":true,\\\"gnss\\\":true,\\\"camera\\\":true}\",\"speedMs\":6,\"status\":\"DRAFT\",\"updatedAt\":\"2026-09-11 08:09:13\",\"validationJson\":\"{\\\"nfz\\\":true,\\\"coord\\\":true,\\\"clearance\\\":true}\",\"waypoints\":18},\"msg\":\"操作成功\"}',0,'','2026-09-11 08:09:14',48),(2098202166268907521,'航线规划',2,'org.dromara.mag.controller.MagController.planEdit()','PUT',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Unknown','Unknown','/mag/plan','127.0.0.1','内网IP','{\"createdAt\":null,\"createdBy\":null,\"heightLayer\":\"50m\",\"id\":9004,\"missionId\":null,\"missionType\":\"mapping\",\"nfzConflict\":false,\"overlapPct\":40,\"planName\":\"E2E-自动化-建图计划\",\"projectId\":1,\"routeJson\":\"{\\\"type\\\":\\\"LineString\\\",\\\"coordinates\\\":[[121.45,31.23],[121.46,31.24]]}\",\"routeValid\":true,\"sampleRateHz\":200,\"scanPattern\":\"bow\",\"sensorsJson\":\"{\\\"imu\\\":true,\\\"mag\\\":true,\\\"gnss\\\":true,\\\"camera\\\":true}\",\"speedMs\":6,\"status\":\"DRAFT\",\"updatedAt\":\"2026-09-11 08:09:13\",\"validationJson\":\"{\\\"nfz\\\":true,\\\"coord\\\":true,\\\"clearance\\\":true}\",\"waypoints\":22}','{\"code\":200,\"data\":null,\"msg\":\"操作成功\"}',0,'','2026-09-11 08:09:14',15),(2098202166902247426,'航线规划提交',1,'org.dromara.mag.controller.MagController.planSubmit()','POST',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Unknown','Unknown','/mag/plan/9004/submit','127.0.0.1','内网IP','9004','{\"code\":200,\"data\":{\"backfillRatio\":null,\"code\":\"MAP-2026-5850\",\"createdAt\":\"2026-09-11 08:09:13\",\"createdBy\":\"admin\",\"heightLayer\":\"50m\",\"id\":1008,\"missionType\":\"mapping\",\"name\":\"E2E-自动化-建图计划\",\"paramsSnapshot\":\"{\\\"pattern\\\":\\\"bow\\\",\\\"weightPoints\\\":22,\\\"sampleRateHz\\\":200,\\\"overlapPct\\\":40,\\\"speedMs\\\":6,\\\"heightLayer\\\":\\\"50m\\\",\\\"sensors\\\":{\\\"imu\\\":true,\\\"mag\\\":true,\\\"gnss\\\":true,\\\"camera\\\":true},\\\"validation\\\":{\\\"nfz\\\":true,\\\"coord\\\":true,\\\"clearance\\\":true},\\\"routeValid\\\":true,\\\"nfzConflict\\\":false}\",\"priority\":\"normal\",\"progress\":0,\"projectId\":1,\"publishTime\":null,\"region\":null,\"reviewTime\":null,\"reviewer\":null,\"reviewerComment\":null,\"route\":null,\"status\":\"PENDING_REVIEW\",\"updatedAt\":\"2026-09-11 08:09:13\",\"version\":1},\"msg\":\"操作成功\"}',0,'','2026-09-11 08:09:14',140),(2098215267982708738,'终端设备',1,'org.dromara.mag.controller.MagController.deviceAdd()','POST',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Unknown','Unknown','/mag/device','127.0.0.1','内网IP','{\"battery\":null,\"capabilities\":null,\"certSn\":null,\"createdAt\":\"2026-09-11 09:01:17\",\"fwVersion\":null,\"hardwareVersion\":null,\"id\":512,\"lastSeen\":null,\"mapVersion\":null,\"model\":\"自研-T1\",\"onlineStatus\":\"REGISTERED\",\"params\":null,\"signalQuality\":null,\"sn\":\"UAV-E2E-099\",\"status\":\"active\",\"updatedAt\":\"2026-09-11 09:01:17\"}','{\"code\":200,\"data\":{\"battery\":null,\"capabilities\":null,\"certSn\":null,\"createdAt\":\"2026-09-11 09:01:17\",\"fwVersion\":null,\"hardwareVersion\":null,\"id\":512,\"lastSeen\":null,\"mapVersion\":null,\"model\":\"自研-T1\",\"onlineStatus\":\"REGISTERED\",\"params\":null,\"signalQuality\":null,\"sn\":\"UAV-E2E-099\",\"status\":\"active\",\"updatedAt\":\"2026-09-11 09:01:17\"},\"msg\":\"操作成功\"}',0,'','2026-09-11 09:01:18',32),(2098215268045623297,'终端设备',2,'org.dromara.mag.controller.MagController.deviceEdit()','PUT',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Unknown','Unknown','/mag/device','127.0.0.1','内网IP','{\"battery\":null,\"capabilities\":null,\"certSn\":null,\"createdAt\":null,\"fwVersion\":\"1.9.0\",\"hardwareVersion\":null,\"id\":512,\"lastSeen\":null,\"mapVersion\":null,\"model\":null,\"onlineStatus\":\"ONLINE\",\"params\":null,\"signalQuality\":null,\"sn\":null,\"status\":null,\"updatedAt\":null}','{\"code\":200,\"data\":null,\"msg\":\"操作成功\"}',0,'','2026-09-11 09:01:18',8),(2098215268188229633,'设备证书',2,'org.dromara.mag.controller.MagController.certRevoke()','POST',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Unknown','Unknown','/mag/cert/5103/revoke','127.0.0.1','内网IP','[5103] {\"reason\":\"E2E 测试吊销\"}','{\"code\":200,\"data\":{\"certPem\":null,\"certSn\":\"CERT-005\",\"createdAt\":\"2026-06-01 07:40:24\",\"deviceId\":505,\"id\":5103,\"notAfter\":\"2027-06-01 00:00:00\",\"notBefore\":\"2026-06-01 00:00:00\",\"revokedAt\":\"2026-09-11 09:01:17\",\"revokedReason\":\"E2E 测试吊销\",\"status\":\"revoked\"},\"msg\":\"操作成功\"}',0,'','2026-09-11 09:01:18',19),(2098215268305670146,'设备分组',1,'org.dromara.mag.controller.MagController.groupAdd()','POST',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Unknown','Unknown','/mag/group','127.0.0.1','内网IP','{\"createdAt\":\"2026-09-11 09:01:17\",\"createdBy\":null,\"description\":\"e2e test\",\"id\":904,\"members\":[\"UAV-001\",\"UAV-AE2E-099\"],\"name\":\"E2E分组\"}','{\"code\":200,\"data\":{\"createdAt\":\"2026-09-11 09:01:17\",\"createdBy\":null,\"description\":\"e2e test\",\"id\":904,\"members\":[\"UAV-001\",\"UAV-AE2E-099\"],\"name\":\"E2E分组\"},\"msg\":\"操作成功\"}',0,'','2026-09-11 09:01:18',16),(2098215969324863490,'设备证书',1,'org.dromara.mag.controller.MagController.certAdd()','POST',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Unknown','Unknown','/mag/cert','127.0.0.1','内网IP','{\"certPem\":null,\"certSn\":\"CERT-UAV-002-E2E\",\"createdAt\":null,\"deviceId\":502,\"id\":5106,\"notAfter\":\"2027-09-11 00:00:00\",\"notBefore\":\"2026-09-11 00:00:00\",\"revokedAt\":null,\"revokedReason\":null,\"status\":\"valid\"}','{\"code\":200,\"data\":null,\"msg\":\"操作成功\"}',0,'','2026-09-11 09:04:05',8),(2098228208077434881,'终端设备',1,'org.dromara.mag.controller.MagController.deviceAdd()','POST',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Chrome','Windows 10 or Windows Server 2016','/mag/device','0:0:0:0:0:0:0:1','内网IP','{\"battery\":null,\"capabilities\":null,\"certSn\":null,\"createdAt\":\"2026-09-11 09:52:42\",\"fwVersion\":null,\"hardwareVersion\":null,\"id\":513,\"lastSeen\":null,\"mapVersion\":null,\"model\":\"DJI-M300\",\"onlineStatus\":\"REGISTERED\",\"params\":null,\"signalQuality\":null,\"sn\":\"UAV-014\",\"status\":\"active\",\"updatedAt\":\"2026-09-11 09:52:42\"}','{\"code\":200,\"data\":{\"battery\":null,\"capabilities\":null,\"certSn\":null,\"createdAt\":\"2026-09-11 09:52:42\",\"fwVersion\":null,\"hardwareVersion\":null,\"id\":513,\"lastSeen\":null,\"mapVersion\":null,\"model\":\"DJI-M300\",\"onlineStatus\":\"REGISTERED\",\"params\":null,\"signalQuality\":null,\"sn\":\"UAV-014\",\"status\":\"active\",\"updatedAt\":\"2026-09-11 09:52:42\"},\"msg\":\"操作成功\"}',0,'','2026-09-11 09:52:43',35),(2098252779354677250,'航线规划',3,'org.dromara.mag.controller.MagController.planRemove()','DELETE',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Chrome','Windows 10 or Windows Server 2016','/mag/plan/9001','0:0:0:0:0:0:0:1','内网IP','[9001]','{\"code\":200,\"data\":null,\"msg\":\"操作成功\"}',0,'','2026-09-11 11:30:21',19),(2098252806068199425,'航线规划',3,'org.dromara.mag.controller.MagController.planRemove()','DELETE',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Chrome','Windows 10 or Windows Server 2016','/mag/plan/9003','0:0:0:0:0:0:0:1','内网IP','[9003]','{\"code\":200,\"data\":null,\"msg\":\"操作成功\"}',0,'','2026-09-11 11:30:27',7),(2098252947068116993,'航线规划',3,'org.dromara.mag.controller.MagController.planRemove()','DELETE',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Chrome','Windows 10 or Windows Server 2016','/mag/plan/9002','0:0:0:0:0:0:0:1','内网IP','[9002]','{\"code\":200,\"data\":null,\"msg\":\"操作成功\"}',0,'','2026-09-11 11:31:01',9),(2098256586197262337,'航线规划',1,'org.dromara.mag.controller.MagController.planAdd()','POST',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Chrome','Windows 10 or Windows Server 2016','/mag/plan','0:0:0:0:0:0:0:1','内网IP','{\"createdAt\":\"2026-09-11 11:45:28\",\"createdBy\":\"admin\",\"heightLayer\":\"100m\",\"id\":9006,\"missionId\":null,\"missionType\":\"mapping\",\"nfzConflict\":false,\"overlapPct\":30,\"planName\":\"新航线规划-2026911\",\"projectId\":1,\"routeJson\":\"{\\\"type\\\":\\\"LineString\\\",\\\"coordinates\\\":[[121.44,31.22],[121.44,31.2218],[121.4415,31.2218],[121.4415,31.22]]}\",\"routeValid\":false,\"sampleRateHz\":100,\"scanPattern\":\"grid\",\"sensorsJson\":\"{\\\"mag\\\":true,\\\"imu\\\":true,\\\"gnss\\\":true,\\\"camera\\\":false}\",\"speedMs\":8,\"status\":\"DRAFT\",\"updatedAt\":\"2026-09-11 11:45:28\",\"validationJson\":\"{\\\"coord\\\":false,\\\"nfz\\\":true,\\\"clearance\\\":true}\",\"waypoints\":4}','{\"code\":200,\"data\":{\"createdAt\":\"2026-09-11 11:45:28\",\"createdBy\":\"admin\",\"heightLayer\":\"100m\",\"id\":9006,\"missionId\":null,\"missionType\":\"mapping\",\"nfzConflict\":false,\"overlapPct\":30,\"planName\":\"新航线规划-2026911\",\"projectId\":1,\"routeJson\":\"{\\\"type\\\":\\\"LineString\\\",\\\"coordinates\\\":[[121.44,31.22],[121.44,31.2218],[121.4415,31.2218],[121.4415,31.22]]}\",\"routeValid\":false,\"sampleRateHz\":100,\"scanPattern\":\"grid\",\"sensorsJson\":\"{\\\"mag\\\":true,\\\"imu\\\":true,\\\"gnss\\\":true,\\\"camera\\\":false}\",\"speedMs\":8,\"status\":\"DRAFT\",\"updatedAt\":\"2026-09-11 11:45:28\",\"validationJson\":\"{\\\"coord\\\":false,\\\"nfz\\\":true,\\\"clearance\\\":true}\",\"waypoints\":4},\"msg\":\"操作成功\"}',0,'','2026-09-11 11:45:29',14),(2098256586197262338,'航线规划',1,'org.dromara.mag.controller.MagController.planAdd()','POST',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Chrome','Windows 10 or Windows Server 2016','/mag/plan','0:0:0:0:0:0:0:1','内网IP','{\"createdAt\":\"2026-09-11 11:45:28\",\"createdBy\":\"admin\",\"heightLayer\":\"100m\",\"id\":9005,\"missionId\":null,\"missionType\":\"mapping\",\"nfzConflict\":false,\"overlapPct\":30,\"planName\":\"新航线规划-2026911\",\"projectId\":1,\"routeJson\":\"{\\\"type\\\":\\\"LineString\\\",\\\"coordinates\\\":[[121.44,31.22],[121.44,31.2218],[121.4415,31.2218],[121.4415,31.22]]}\",\"routeValid\":false,\"sampleRateHz\":100,\"scanPattern\":\"grid\",\"sensorsJson\":\"{\\\"mag\\\":true,\\\"imu\\\":true,\\\"gnss\\\":true,\\\"camera\\\":false}\",\"speedMs\":8,\"status\":\"DRAFT\",\"updatedAt\":\"2026-09-11 11:45:28\",\"validationJson\":\"{\\\"coord\\\":false,\\\"nfz\\\":true,\\\"clearance\\\":true}\",\"waypoints\":4}','{\"code\":200,\"data\":{\"createdAt\":\"2026-09-11 11:45:28\",\"createdBy\":\"admin\",\"heightLayer\":\"100m\",\"id\":9005,\"missionId\":null,\"missionType\":\"mapping\",\"nfzConflict\":false,\"overlapPct\":30,\"planName\":\"新航线规划-2026911\",\"projectId\":1,\"routeJson\":\"{\\\"type\\\":\\\"LineString\\\",\\\"coordinates\\\":[[121.44,31.22],[121.44,31.2218],[121.4415,31.2218],[121.4415,31.22]]}\",\"routeValid\":false,\"sampleRateHz\":100,\"scanPattern\":\"grid\",\"sensorsJson\":\"{\\\"mag\\\":true,\\\"imu\\\":true,\\\"gnss\\\":true,\\\"camera\\\":false}\",\"speedMs\":8,\"status\":\"DRAFT\",\"updatedAt\":\"2026-09-11 11:45:28\",\"validationJson\":\"{\\\"coord\\\":false,\\\"nfz\\\":true,\\\"clearance\\\":true}\",\"waypoints\":4},\"msg\":\"操作成功\"}',0,'','2026-09-11 11:45:29',14),(2098373379914035201,'航线规划',1,'org.dromara.mag.controller.MagController.planAdd()','POST',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Chrome','Windows 10 or Windows Server 2016','/mag/plan','0:0:0:0:0:0:0:1','内网IP','{\"createdAt\":\"2026-09-11 19:29:34\",\"createdBy\":\"admin\",\"heightLayer\":\"100m\",\"id\":9007,\"missionId\":null,\"missionType\":\"mapping\",\"nfzConflict\":false,\"overlapPct\":30,\"planName\":\"新航线规划-2026911\",\"projectId\":1,\"routeJson\":\"{\\\"type\\\":\\\"LineString\\\",\\\"coordinates\\\":[[121.394069,31.237764],[121.405451,31.239988],[121.406855,31.24719],[121.425576,31.241455],[121.431192,31.229051],[121.433611,31.221047],[121.453736,31.220314],[121.472847,31.228851],[121.485405,31.228984]]}\",\"routeValid\":false,\"sampleRateHz\":100,\"scanPattern\":\"grid\",\"sensorsJson\":\"{\\\"mag\\\":true,\\\"imu\\\":true,\\\"gnss\\\":true,\\\"camera\\\":false}\",\"speedMs\":8,\"status\":\"DRAFT\",\"updatedAt\":\"2026-09-11 19:29:34\",\"validationJson\":\"{\\\"coord\\\":false,\\\"nfz\\\":true,\\\"clearance\\\":true}\",\"waypoints\":9}','{\"code\":200,\"data\":{\"createdAt\":\"2026-09-11 19:29:34\",\"createdBy\":\"admin\",\"heightLayer\":\"100m\",\"id\":9007,\"missionId\":null,\"missionType\":\"mapping\",\"nfzConflict\":false,\"overlapPct\":30,\"planName\":\"新航线规划-2026911\",\"projectId\":1,\"routeJson\":\"{\\\"type\\\":\\\"LineString\\\",\\\"coordinates\\\":[[121.394069,31.237764],[121.405451,31.239988],[121.406855,31.24719],[121.425576,31.241455],[121.431192,31.229051],[121.433611,31.221047],[121.453736,31.220314],[121.472847,31.228851],[121.485405,31.228984]]}\",\"routeValid\":false,\"sampleRateHz\":100,\"scanPattern\":\"grid\",\"sensorsJson\":\"{\\\"mag\\\":true,\\\"imu\\\":true,\\\"gnss\\\":true,\\\"camera\\\":false}\",\"speedMs\":8,\"status\":\"DRAFT\",\"updatedAt\":\"2026-09-11 19:29:34\",\"validationJson\":\"{\\\"coord\\\":false,\\\"nfz\\\":true,\\\"clearance\\\":true}\",\"waypoints\":9},\"msg\":\"操作成功\"}',0,'','2026-09-11 19:29:34',38),(2098373392098488322,'航线规划',2,'org.dromara.mag.controller.MagController.planEdit()','PUT',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Chrome','Windows 10 or Windows Server 2016','/mag/plan','0:0:0:0:0:0:0:1','内网IP','{\"createdAt\":null,\"createdBy\":null,\"heightLayer\":\"100m\",\"id\":9007,\"missionId\":null,\"missionType\":\"mapping\",\"nfzConflict\":false,\"overlapPct\":30,\"planName\":\"新航线规划-2026911\",\"projectId\":1,\"routeJson\":\"{\\\"type\\\":\\\"LineString\\\",\\\"coordinates\\\":[[121.394069,31.237764],[121.405451,31.239988],[121.406855,31.24719],[121.425576,31.241455],[121.431192,31.229051],[121.433611,31.221047],[121.453736,31.220314],[121.472847,31.228851],[121.485405,31.228984]]}\",\"routeValid\":false,\"sampleRateHz\":100,\"scanPattern\":\"grid\",\"sensorsJson\":\"{\\\"mag\\\":true,\\\"imu\\\":true,\\\"gnss\\\":true,\\\"camera\\\":false}\",\"speedMs\":8,\"status\":\"DRAFT\",\"updatedAt\":\"2026-09-11 19:29:37\",\"validationJson\":\"{\\\"coord\\\":false,\\\"nfz\\\":true,\\\"clearance\\\":true}\",\"waypoints\":9}','{\"code\":200,\"data\":null,\"msg\":\"操作成功\"}',0,'','2026-09-11 19:29:37',10),(2098374621620957186,'航线规划',1,'org.dromara.mag.controller.MagController.planAdd()','POST',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Chrome','Windows 10 or Windows Server 2016','/mag/plan','0:0:0:0:0:0:0:1','内网IP','{\"createdAt\":\"2026-09-11 19:34:30\",\"createdBy\":\"admin\",\"heightLayer\":\"100m\",\"id\":9009,\"missionId\":null,\"missionType\":\"recheck\",\"nfzConflict\":false,\"overlapPct\":30,\"planName\":\"新航线规划-2026911\",\"projectId\":1,\"routeJson\":\"{\\\"type\\\":\\\"LineString\\\",\\\"coordinates\\\":[[121.486396,31.222947],[121.515335,31.216811],[121.560422,31.206271],[121.583043,31.226949],[121.590063,31.198066]]}\",\"routeValid\":false,\"sampleRateHz\":100,\"scanPattern\":\"corridor\",\"sensorsJson\":\"{\\\"mag\\\":true,\\\"imu\\\":true,\\\"gnss\\\":true,\\\"camera\\\":false}\",\"speedMs\":8,\"status\":\"DRAFT\",\"updatedAt\":\"2026-09-11 19:34:30\",\"validationJson\":\"{\\\"coord\\\":false,\\\"nfz\\\":true,\\\"clearance\\\":true}\",\"waypoints\":5}','{\"code\":200,\"data\":{\"createdAt\":\"2026-09-11 19:34:30\",\"createdBy\":\"admin\",\"heightLayer\":\"100m\",\"id\":9009,\"missionId\":null,\"missionType\":\"recheck\",\"nfzConflict\":false,\"overlapPct\":30,\"planName\":\"新航线规划-2026911\",\"projectId\":1,\"routeJson\":\"{\\\"type\\\":\\\"LineString\\\",\\\"coordinates\\\":[[121.486396,31.222947],[121.515335,31.216811],[121.560422,31.206271],[121.583043,31.226949],[121.590063,31.198066]]}\",\"routeValid\":false,\"sampleRateHz\":100,\"scanPattern\":\"corridor\",\"sensorsJson\":\"{\\\"mag\\\":true,\\\"imu\\\":true,\\\"gnss\\\":true,\\\"camera\\\":false}\",\"speedMs\":8,\"status\":\"DRAFT\",\"updatedAt\":\"2026-09-11 19:34:30\",\"validationJson\":\"{\\\"coord\\\":false,\\\"nfz\\\":true,\\\"clearance\\\":true}\",\"waypoints\":5},\"msg\":\"操作成功\"}',0,'','2026-09-11 19:34:30',9),(2098374621620957187,'航线规划',1,'org.dromara.mag.controller.MagController.planAdd()','POST',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Chrome','Windows 10 or Windows Server 2016','/mag/plan','0:0:0:0:0:0:0:1','内网IP','{\"createdAt\":\"2026-09-11 19:34:30\",\"createdBy\":\"admin\",\"heightLayer\":\"100m\",\"id\":9008,\"missionId\":null,\"missionType\":\"recheck\",\"nfzConflict\":false,\"overlapPct\":30,\"planName\":\"新航线规划-2026911\",\"projectId\":1,\"routeJson\":\"{\\\"type\\\":\\\"LineString\\\",\\\"coordinates\\\":[[121.486396,31.222947],[121.515335,31.216811],[121.560422,31.206271],[121.583043,31.226949],[121.590063,31.198066]]}\",\"routeValid\":false,\"sampleRateHz\":100,\"scanPattern\":\"corridor\",\"sensorsJson\":\"{\\\"mag\\\":true,\\\"imu\\\":true,\\\"gnss\\\":true,\\\"camera\\\":false}\",\"speedMs\":8,\"status\":\"DRAFT\",\"updatedAt\":\"2026-09-11 19:34:30\",\"validationJson\":\"{\\\"coord\\\":false,\\\"nfz\\\":true,\\\"clearance\\\":true}\",\"waypoints\":5}','{\"code\":200,\"data\":{\"createdAt\":\"2026-09-11 19:34:30\",\"createdBy\":\"admin\",\"heightLayer\":\"100m\",\"id\":9008,\"missionId\":null,\"missionType\":\"recheck\",\"nfzConflict\":false,\"overlapPct\":30,\"planName\":\"新航线规划-2026911\",\"projectId\":1,\"routeJson\":\"{\\\"type\\\":\\\"LineString\\\",\\\"coordinates\\\":[[121.486396,31.222947],[121.515335,31.216811],[121.560422,31.206271],[121.583043,31.226949],[121.590063,31.198066]]}\",\"routeValid\":false,\"sampleRateHz\":100,\"scanPattern\":\"corridor\",\"sensorsJson\":\"{\\\"mag\\\":true,\\\"imu\\\":true,\\\"gnss\\\":true,\\\"camera\\\":false}\",\"speedMs\":8,\"status\":\"DRAFT\",\"updatedAt\":\"2026-09-11 19:34:30\",\"validationJson\":\"{\\\"coord\\\":false,\\\"nfz\\\":true,\\\"clearance\\\":true}\",\"waypoints\":5},\"msg\":\"操作成功\"}',0,'','2026-09-11 19:34:30',9),(2098374631460794369,'航线规划',2,'org.dromara.mag.controller.MagController.planEdit()','PUT',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Chrome','Windows 10 or Windows Server 2016','/mag/plan','0:0:0:0:0:0:0:1','内网IP','{\"createdAt\":null,\"createdBy\":null,\"heightLayer\":\"100m\",\"id\":9008,\"missionId\":null,\"missionType\":\"recheck\",\"nfzConflict\":false,\"overlapPct\":30,\"planName\":\"新航线规划-2026911\",\"projectId\":1,\"routeJson\":\"{\\\"type\\\":\\\"LineString\\\",\\\"coordinates\\\":[[121.486396,31.222947],[121.515335,31.216811],[121.560422,31.206271],[121.583043,31.226949],[121.590063,31.198066]]}\",\"routeValid\":true,\"sampleRateHz\":100,\"scanPattern\":\"corridor\",\"sensorsJson\":\"{\\\"mag\\\":true,\\\"imu\\\":true,\\\"gnss\\\":true,\\\"camera\\\":false}\",\"speedMs\":8,\"status\":\"DRAFT\",\"updatedAt\":\"2026-09-11 19:34:32\",\"validationJson\":\"{\\\"coord\\\":true,\\\"nfz\\\":true,\\\"clearance\\\":true}\",\"waypoints\":5}','{\"code\":200,\"data\":null,\"msg\":\"操作成功\"}',0,'','2026-09-11 19:34:33',7),(2098374631460794370,'航线规划',2,'org.dromara.mag.controller.MagController.planEdit()','PUT',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Chrome','Windows 10 or Windows Server 2016','/mag/plan','0:0:0:0:0:0:0:1','内网IP','{\"createdAt\":null,\"createdBy\":null,\"heightLayer\":\"100m\",\"id\":9008,\"missionId\":null,\"missionType\":\"recheck\",\"nfzConflict\":false,\"overlapPct\":30,\"planName\":\"新航线规划-2026911\",\"projectId\":1,\"routeJson\":\"{\\\"type\\\":\\\"LineString\\\",\\\"coordinates\\\":[[121.486396,31.222947],[121.515335,31.216811],[121.560422,31.206271],[121.583043,31.226949],[121.590063,31.198066]]}\",\"routeValid\":true,\"sampleRateHz\":100,\"scanPattern\":\"corridor\",\"sensorsJson\":\"{\\\"mag\\\":true,\\\"imu\\\":true,\\\"gnss\\\":true,\\\"camera\\\":false}\",\"speedMs\":8,\"status\":\"DRAFT\",\"updatedAt\":\"2026-09-11 19:34:32\",\"validationJson\":\"{\\\"coord\\\":true,\\\"nfz\\\":true,\\\"clearance\\\":true}\",\"waypoints\":5}','{\"code\":200,\"data\":null,\"msg\":\"操作成功\"}',0,'','2026-09-11 19:34:33',7),(2098374701476311042,'航线规划',2,'org.dromara.mag.controller.MagController.planEdit()','PUT',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Chrome','Windows 10 or Windows Server 2016','/mag/plan','0:0:0:0:0:0:0:1','内网IP','{\"createdAt\":null,\"createdBy\":null,\"heightLayer\":\"100m\",\"id\":9008,\"missionId\":null,\"missionType\":\"recheck\",\"nfzConflict\":false,\"overlapPct\":30,\"planName\":\"新航线规划-2026911\",\"projectId\":1,\"routeJson\":\"{\\\"type\\\":\\\"LineString\\\",\\\"coordinates\\\":[[121.486396,31.222947],[121.515335,31.216811],[121.560422,31.206271],[121.583043,31.226949],[121.590063,31.198066]]}\",\"routeValid\":true,\"sampleRateHz\":100,\"scanPattern\":\"corridor\",\"sensorsJson\":\"{\\\"mag\\\":true,\\\"imu\\\":true,\\\"gnss\\\":true,\\\"camera\\\":false}\",\"speedMs\":8,\"status\":\"DRAFT\",\"updatedAt\":\"2026-09-11 19:34:49\",\"validationJson\":\"{\\\"coord\\\":true,\\\"nfz\\\":true,\\\"clearance\\\":true}\",\"waypoints\":5}','{\"code\":200,\"data\":null,\"msg\":\"操作成功\"}',0,'','2026-09-11 19:34:49',7),(2098374701476311043,'航线规划',2,'org.dromara.mag.controller.MagController.planEdit()','PUT',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Chrome','Windows 10 or Windows Server 2016','/mag/plan','0:0:0:0:0:0:0:1','内网IP','{\"createdAt\":null,\"createdBy\":null,\"heightLayer\":\"100m\",\"id\":9008,\"missionId\":null,\"missionType\":\"recheck\",\"nfzConflict\":false,\"overlapPct\":30,\"planName\":\"新航线规划-2026911\",\"projectId\":1,\"routeJson\":\"{\\\"type\\\":\\\"LineString\\\",\\\"coordinates\\\":[[121.486396,31.222947],[121.515335,31.216811],[121.560422,31.206271],[121.583043,31.226949],[121.590063,31.198066]]}\",\"routeValid\":true,\"sampleRateHz\":100,\"scanPattern\":\"corridor\",\"sensorsJson\":\"{\\\"mag\\\":true,\\\"imu\\\":true,\\\"gnss\\\":true,\\\"camera\\\":false}\",\"speedMs\":8,\"status\":\"DRAFT\",\"updatedAt\":\"2026-09-11 19:34:49\",\"validationJson\":\"{\\\"coord\\\":true,\\\"nfz\\\":true,\\\"clearance\\\":true}\",\"waypoints\":5}','{\"code\":200,\"data\":null,\"msg\":\"操作成功\"}',0,'','2026-09-11 19:34:49',7),(2098378826213584897,'航线规划',3,'org.dromara.mag.controller.MagController.planRemove()','DELETE',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Chrome','Windows 10 or Windows Server 2016','/mag/plan/9008','0:0:0:0:0:0:0:1','内网IP','[9008]','{\"code\":200,\"data\":null,\"msg\":\"操作成功\"}',0,'','2026-09-11 19:51:13',21),(2098378832031084546,'航线规划',3,'org.dromara.mag.controller.MagController.planRemove()','DELETE',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Chrome','Windows 10 or Windows Server 2016','/mag/plan/9007','0:0:0:0:0:0:0:1','内网IP','[9007]','{\"code\":200,\"data\":null,\"msg\":\"操作成功\"}',0,'','2026-09-11 19:51:14',5),(2098378838163156993,'航线规划',3,'org.dromara.mag.controller.MagController.planRemove()','DELETE',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Chrome','Windows 10 or Windows Server 2016','/mag/plan/9005','0:0:0:0:0:0:0:1','内网IP','[9005]','{\"code\":200,\"data\":null,\"msg\":\"操作成功\"}',0,'','2026-09-11 19:51:16',8),(2098378843951296513,'航线规划',3,'org.dromara.mag.controller.MagController.planRemove()','DELETE',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Chrome','Windows 10 or Windows Server 2016','/mag/plan/9006','0:0:0:0:0:0:0:1','内网IP','[9006]','{\"code\":200,\"data\":null,\"msg\":\"操作成功\"}',0,'','2026-09-11 19:51:17',4),(2098378873961541633,'航线规划',2,'org.dromara.mag.controller.MagController.planEdit()','PUT',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Chrome','Windows 10 or Windows Server 2016','/mag/plan','0:0:0:0:0:0:0:1','内网IP','{\"createdAt\":null,\"createdBy\":null,\"heightLayer\":\"100m\",\"id\":9009,\"missionId\":null,\"missionType\":\"recheck\",\"nfzConflict\":false,\"overlapPct\":30,\"planName\":\"新航线规划-2026911\",\"projectId\":1,\"routeJson\":\"{\\\"type\\\":\\\"LineString\\\",\\\"coordinates\\\":[[121.486396,31.222947],[121.515335,31.216811],[121.560422,31.206271],[121.583043,31.226949],[121.590063,31.198066]]}\",\"routeValid\":false,\"sampleRateHz\":100,\"scanPattern\":\"corridor\",\"sensorsJson\":\"{\\\"mag\\\":true,\\\"imu\\\":true,\\\"gnss\\\":true,\\\"camera\\\":false}\",\"speedMs\":8,\"status\":\"DRAFT\",\"updatedAt\":\"2026-09-11 19:51:24\",\"validationJson\":\"{\\\"nfz\\\":true,\\\"coord\\\":false,\\\"clearance\\\":true}\",\"waypoints\":5}','{\"code\":200,\"data\":null,\"msg\":\"操作成功\"}',0,'','2026-09-11 19:51:24',7),(2098378947428970498,'航线规划',2,'org.dromara.mag.controller.MagController.planEdit()','PUT',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Chrome','Windows 10 or Windows Server 2016','/mag/plan','0:0:0:0:0:0:0:1','内网IP','{\"createdAt\":null,\"createdBy\":null,\"heightLayer\":\"100m\",\"id\":9009,\"missionId\":null,\"missionType\":\"mapping\",\"nfzConflict\":false,\"overlapPct\":30,\"planName\":\"新航线规划-2026911\",\"projectId\":1,\"routeJson\":\"{\\\"type\\\":\\\"LineString\\\",\\\"coordinates\\\":[[121.486396,31.222947],[121.515335,31.216811],[121.560422,31.206271],[121.583043,31.226949],[121.590063,31.198066]]}\",\"routeValid\":true,\"sampleRateHz\":100,\"scanPattern\":\"manual\",\"sensorsJson\":\"{\\\"mag\\\":true,\\\"imu\\\":true,\\\"gnss\\\":true,\\\"camera\\\":false}\",\"speedMs\":8,\"status\":\"DRAFT\",\"updatedAt\":\"2026-09-11 19:51:41\",\"validationJson\":\"{\\\"coord\\\":true,\\\"nfz\\\":true,\\\"clearance\\\":true}\",\"waypoints\":5}','{\"code\":200,\"data\":null,\"msg\":\"操作成功\"}',0,'','2026-09-11 19:51:42',5),(2098378947428970499,'航线规划',2,'org.dromara.mag.controller.MagController.planEdit()','PUT',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Chrome','Windows 10 or Windows Server 2016','/mag/plan','0:0:0:0:0:0:0:1','内网IP','{\"createdAt\":null,\"createdBy\":null,\"heightLayer\":\"100m\",\"id\":9009,\"missionId\":null,\"missionType\":\"mapping\",\"nfzConflict\":false,\"overlapPct\":30,\"planName\":\"新航线规划-2026911\",\"projectId\":1,\"routeJson\":\"{\\\"type\\\":\\\"LineString\\\",\\\"coordinates\\\":[[121.486396,31.222947],[121.515335,31.216811],[121.560422,31.206271],[121.583043,31.226949],[121.590063,31.198066]]}\",\"routeValid\":true,\"sampleRateHz\":100,\"scanPattern\":\"manual\",\"sensorsJson\":\"{\\\"mag\\\":true,\\\"imu\\\":true,\\\"gnss\\\":true,\\\"camera\\\":false}\",\"speedMs\":8,\"status\":\"DRAFT\",\"updatedAt\":\"2026-09-11 19:51:41\",\"validationJson\":\"{\\\"coord\\\":true,\\\"nfz\\\":true,\\\"clearance\\\":true}\",\"waypoints\":5}','{\"code\":200,\"data\":null,\"msg\":\"操作成功\"}',0,'','2026-09-11 19:51:42',5),(2098965631631048705,'字典类型',9,'org.dromara.system.controller.system.SysDictTypeController.refreshCache()','DELETE',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Chrome','Windows 10 or Windows Server 2016','/system/dict/type/refreshCache','::1','内网IP','','{\"code\":200,\"data\":null,\"msg\":\"操作成功\"}',0,'','2026-09-13 10:42:58',5),(2107663325208571906,'航线规划',1,'org.dromara.mag.controller.MagController.planAdd()','POST',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','MSEdge','Windows 10 or Windows Server 2016','/mag/plan','172.17.0.1','内网IP','{\"createdAt\":\"2026-10-07 10:44:29\",\"createdBy\":\"admin\",\"heightLayer\":\"100m\",\"id\":9011,\"missionId\":null,\"missionType\":\"mapping\",\"nfzConflict\":false,\"overlapPct\":30,\"planName\":\"新航线规划-2026107\",\"projectId\":1,\"regionsJson\":\"[]\",\"routeJson\":\"{\\\"type\\\":\\\"LineString\\\",\\\"coordinates\\\":[[121.44,31.22],[121.44,31.2218],[121.4415,31.2218],[121.4415,31.22]]}\",\"routeValid\":false,\"sampleRateHz\":100,\"scanPattern\":\"grid\",\"sensorsJson\":\"{\\\"mag\\\":true,\\\"imu\\\":true,\\\"gnss\\\":true,\\\"camera\\\":false}\",\"speedMs\":8,\"status\":\"DRAFT\",\"tenantId\":null,\"updatedAt\":\"2026-10-07 10:44:29\",\"validationJson\":\"{\\\"coord\\\":false,\\\"nfz\\\":true,\\\"clearance\\\":true}\",\"waypoints\":4}','{\"code\":200,\"data\":{\"createdAt\":\"2026-10-07 10:44:29\",\"createdBy\":\"admin\",\"heightLayer\":\"100m\",\"id\":9011,\"missionId\":null,\"missionType\":\"mapping\",\"nfzConflict\":false,\"overlapPct\":30,\"planName\":\"新航线规划-2026107\",\"projectId\":1,\"regionsJson\":\"[]\",\"routeJson\":\"{\\\"type\\\":\\\"LineString\\\",\\\"coordinates\\\":[[121.44,31.22],[121.44,31.2218],[121.4415,31.2218],[121.4415,31.22]]}\",\"routeValid\":false,\"sampleRateHz\":100,\"scanPattern\":\"grid\",\"sensorsJson\":\"{\\\"mag\\\":true,\\\"imu\\\":true,\\\"gnss\\\":true,\\\"camera\\\":false}\",\"speedMs\":8,\"status\":\"DRAFT\",\"tenantId\":null,\"updatedAt\":\"2026-10-07 10:44:29\",\"validationJson\":\"{\\\"coord\\\":false,\\\"nfz\\\":true,\\\"clearance\\\":true}\",\"waypoints\":4},\"msg\":\"操作成功\"}',0,'','2026-10-07 10:44:30',20),(2107663325208571907,'航线规划',1,'org.dromara.mag.controller.MagController.planAdd()','POST',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','MSEdge','Windows 10 or Windows Server 2016','/mag/plan','172.17.0.1','内网IP','{\"createdAt\":\"2026-10-07 10:44:29\",\"createdBy\":\"admin\",\"heightLayer\":\"100m\",\"id\":9010,\"missionId\":null,\"missionType\":\"mapping\",\"nfzConflict\":false,\"overlapPct\":30,\"planName\":\"新航线规划-2026107\",\"projectId\":1,\"regionsJson\":\"[]\",\"routeJson\":\"{\\\"type\\\":\\\"LineString\\\",\\\"coordinates\\\":[[121.44,31.22],[121.44,31.2218],[121.4415,31.2218],[121.4415,31.22]]}\",\"routeValid\":false,\"sampleRateHz\":100,\"scanPattern\":\"grid\",\"sensorsJson\":\"{\\\"mag\\\":true,\\\"imu\\\":true,\\\"gnss\\\":true,\\\"camera\\\":false}\",\"speedMs\":8,\"status\":\"DRAFT\",\"tenantId\":null,\"updatedAt\":\"2026-10-07 10:44:29\",\"validationJson\":\"{\\\"coord\\\":false,\\\"nfz\\\":true,\\\"clearance\\\":true}\",\"waypoints\":4}','{\"code\":200,\"data\":{\"createdAt\":\"2026-10-07 10:44:29\",\"createdBy\":\"admin\",\"heightLayer\":\"100m\",\"id\":9010,\"missionId\":null,\"missionType\":\"mapping\",\"nfzConflict\":false,\"overlapPct\":30,\"planName\":\"新航线规划-2026107\",\"projectId\":1,\"regionsJson\":\"[]\",\"routeJson\":\"{\\\"type\\\":\\\"LineString\\\",\\\"coordinates\\\":[[121.44,31.22],[121.44,31.2218],[121.4415,31.2218],[121.4415,31.22]]}\",\"routeValid\":false,\"sampleRateHz\":100,\"scanPattern\":\"grid\",\"sensorsJson\":\"{\\\"mag\\\":true,\\\"imu\\\":true,\\\"gnss\\\":true,\\\"camera\\\":false}\",\"speedMs\":8,\"status\":\"DRAFT\",\"tenantId\":null,\"updatedAt\":\"2026-10-07 10:44:29\",\"validationJson\":\"{\\\"coord\\\":false,\\\"nfz\\\":true,\\\"clearance\\\":true}\",\"waypoints\":4},\"msg\":\"操作成功\"}',0,'','2026-10-07 10:44:30',20),(2107729949600878593,'空间对象',2,'org.dromara.mag.controller.MagController.spatialEdit()','PUT',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','MSEdge','Windows 10 or Windows Server 2016','/mag/spatial','::1','内网IP','{\"altitudeMax\":\"5\",\"altitudeMin\":\"0\",\"attrs\":\"{\\\"heading\\\":45,\\\"exp_area_id\\\":\\\"ea-east-a\\\",\\\"airport_type\\\":\\\"takeoff_landing\\\",\\\"safety_radius\\\":50,\\\"buffer_m\\\":50}\",\"code\":\"SO-002\",\"createdAt\":null,\"createdBy\":null,\"description\":\"121.435°E, 31.195°N\",\"geometry\":\"{\\\"type\\\":\\\"Point\\\",\\\"coordinates\\\":[121.435,31.195]}\",\"id\":102,\"name\":\"主起降场\",\"objType\":\"airport_point\",\"projectId\":1,\"status\":\"active\",\"tenantId\":null,\"updatedAt\":\"2026-10-07 15:09:14\",\"updatedBy\":\"admin\",\"validFrom\":\"2026-08-01 00:00:00\",\"validTo\":null,\"version\":2}','{\"code\":200,\"data\":{\"altitudeMax\":\"5\",\"altitudeMin\":\"0\",\"attrs\":\"{\\\"heading\\\":45,\\\"exp_area_id\\\":\\\"ea-east-a\\\",\\\"airport_type\\\":\\\"takeoff_landing\\\",\\\"safety_radius\\\":50,\\\"buffer_m\\\":50}\",\"code\":\"SO-002\",\"createdAt\":null,\"createdBy\":null,\"description\":\"121.435°E, 31.195°N\",\"geometry\":\"{\\\"type\\\":\\\"Point\\\",\\\"coordinates\\\":[121.435,31.195]}\",\"id\":102,\"name\":\"主起降场\",\"objType\":\"airport_point\",\"projectId\":1,\"status\":\"active\",\"tenantId\":null,\"updatedAt\":\"2026-10-07 15:09:14\",\"updatedBy\":\"admin\",\"validFrom\":\"2026-08-01 00:00:00\",\"validTo\":null,\"version\":2},\"msg\":\"操作成功\"}',0,'','2026-10-07 15:09:14',113),(2107730005955547137,'航线规划',2,'org.dromara.mag.controller.MagController.planEdit()','PUT',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','MSEdge','Windows 10 or Windows Server 2016','/mag/plan','::1','内网IP','{\"createdAt\":null,\"createdBy\":null,\"heightLayer\":\"100m\",\"id\":9010,\"missionId\":null,\"missionType\":\"mapping\",\"nfzConflict\":false,\"overlapPct\":30,\"planName\":\"新航线规划-2026107\",\"projectId\":1,\"regionsJson\":\"[]\",\"routeJson\":\"{\\\"type\\\":\\\"LineString\\\",\\\"coordinates\\\":[[121.44,31.22],[121.44,31.2218],[121.4415,31.2218],[121.4415,31.22]]}\",\"routeValid\":false,\"sampleRateHz\":100,\"scanPattern\":\"grid\",\"sensorsJson\":\"{\\\"mag\\\":true,\\\"imu\\\":true,\\\"gnss\\\":true,\\\"camera\\\":false}\",\"speedMs\":8,\"status\":\"DRAFT\",\"tenantId\":null,\"updatedAt\":\"2026-10-07 15:09:27\",\"validationJson\":\"{\\\"nfz\\\":true,\\\"coord\\\":false,\\\"clearance\\\":true}\",\"waypoints\":4}','{\"code\":200,\"data\":null,\"msg\":\"操作成功\"}',0,'','2026-10-07 15:09:28',12),(2107730032815869954,'航线规划',2,'org.dromara.mag.controller.MagController.planEdit()','PUT',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','MSEdge','Windows 10 or Windows Server 2016','/mag/plan','::1','内网IP','{\"createdAt\":null,\"createdBy\":null,\"heightLayer\":\"100m\",\"id\":9010,\"missionId\":null,\"missionType\":\"mapping\",\"nfzConflict\":false,\"overlapPct\":30,\"planName\":\"新航线规划-2026107\",\"projectId\":1,\"regionsJson\":\"[]\",\"routeJson\":\"{\\\"type\\\":\\\"LineString\\\",\\\"coordinates\\\":[[121.44,31.22],[121.44,31.2218],[121.4415,31.2218],[121.4415,31.22]]}\",\"routeValid\":true,\"sampleRateHz\":100,\"scanPattern\":\"grid\",\"sensorsJson\":\"{\\\"mag\\\":true,\\\"imu\\\":true,\\\"gnss\\\":true,\\\"camera\\\":false}\",\"speedMs\":8,\"status\":\"DRAFT\",\"tenantId\":null,\"updatedAt\":\"2026-10-07 15:09:34\",\"validationJson\":\"{\\\"coord\\\":true,\\\"nfz\\\":true,\\\"clearance\\\":true}\",\"waypoints\":4}','{\"code\":200,\"data\":null,\"msg\":\"操作成功\"}',0,'','2026-10-07 15:09:34',7),(2107730032815869955,'航线规划',2,'org.dromara.mag.controller.MagController.planEdit()','PUT',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','MSEdge','Windows 10 or Windows Server 2016','/mag/plan','::1','内网IP','{\"createdAt\":null,\"createdBy\":null,\"heightLayer\":\"100m\",\"id\":9010,\"missionId\":null,\"missionType\":\"mapping\",\"nfzConflict\":false,\"overlapPct\":30,\"planName\":\"新航线规划-2026107\",\"projectId\":1,\"regionsJson\":\"[]\",\"routeJson\":\"{\\\"type\\\":\\\"LineString\\\",\\\"coordinates\\\":[[121.44,31.22],[121.44,31.2218],[121.4415,31.2218],[121.4415,31.22]]}\",\"routeValid\":true,\"sampleRateHz\":100,\"scanPattern\":\"grid\",\"sensorsJson\":\"{\\\"mag\\\":true,\\\"imu\\\":true,\\\"gnss\\\":true,\\\"camera\\\":false}\",\"speedMs\":8,\"status\":\"DRAFT\",\"tenantId\":null,\"updatedAt\":\"2026-10-07 15:09:34\",\"validationJson\":\"{\\\"coord\\\":true,\\\"nfz\\\":true,\\\"clearance\\\":true}\",\"waypoints\":4}','{\"code\":200,\"data\":null,\"msg\":\"操作成功\"}',0,'','2026-10-07 15:09:34',7),(2107730045352644609,'航线规划',2,'org.dromara.mag.controller.MagController.planEdit()','PUT',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','MSEdge','Windows 10 or Windows Server 2016','/mag/plan','::1','内网IP','{\"createdAt\":null,\"createdBy\":null,\"heightLayer\":\"100m\",\"id\":9010,\"missionId\":null,\"missionType\":\"mapping\",\"nfzConflict\":false,\"overlapPct\":30,\"planName\":\"新航线规划-2026107\",\"projectId\":1,\"regionsJson\":\"[]\",\"routeJson\":\"{\\\"type\\\":\\\"LineString\\\",\\\"coordinates\\\":[[121.44,31.22],[121.44,31.2218],[121.4415,31.2218],[121.4415,31.22]]}\",\"routeValid\":true,\"sampleRateHz\":100,\"scanPattern\":\"grid\",\"sensorsJson\":\"{\\\"mag\\\":true,\\\"imu\\\":true,\\\"gnss\\\":true,\\\"camera\\\":false}\",\"speedMs\":8,\"status\":\"DRAFT\",\"tenantId\":null,\"updatedAt\":\"2026-10-07 15:09:37\",\"validationJson\":\"{\\\"coord\\\":true,\\\"nfz\\\":true,\\\"clearance\\\":true}\",\"waypoints\":4}','{\"code\":200,\"data\":null,\"msg\":\"操作成功\"}',0,'','2026-10-07 15:09:37',7),(2107730045352644610,'航线规划',2,'org.dromara.mag.controller.MagController.planEdit()','PUT',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','MSEdge','Windows 10 or Windows Server 2016','/mag/plan','::1','内网IP','{\"createdAt\":null,\"createdBy\":null,\"heightLayer\":\"100m\",\"id\":9010,\"missionId\":null,\"missionType\":\"mapping\",\"nfzConflict\":false,\"overlapPct\":30,\"planName\":\"新航线规划-2026107\",\"projectId\":1,\"regionsJson\":\"[]\",\"routeJson\":\"{\\\"type\\\":\\\"LineString\\\",\\\"coordinates\\\":[[121.44,31.22],[121.44,31.2218],[121.4415,31.2218],[121.4415,31.22]]}\",\"routeValid\":true,\"sampleRateHz\":100,\"scanPattern\":\"grid\",\"sensorsJson\":\"{\\\"mag\\\":true,\\\"imu\\\":true,\\\"gnss\\\":true,\\\"camera\\\":false}\",\"speedMs\":8,\"status\":\"DRAFT\",\"tenantId\":null,\"updatedAt\":\"2026-10-07 15:09:37\",\"validationJson\":\"{\\\"coord\\\":true,\\\"nfz\\\":true,\\\"clearance\\\":true}\",\"waypoints\":4}','{\"code\":200,\"data\":null,\"msg\":\"操作成功\"}',0,'','2026-10-07 15:09:37',7),(2108047832809672705,'空间对象',1,'org.dromara.mag.controller.MagController.spatialAdd()','POST',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Unknown','Unknown','/mag/spatial','172.17.0.1','内网IP','{\"altitudeMax\":null,\"altitudeMin\":null,\"attrs\":null,\"code\":null,\"createdAt\":\"2026-10-08 12:12:23\",\"createdBy\":null,\"description\":\"e2e sacrificial row\",\"geometry\":\"{\\\"type\\\": \\\"Polygon\\\", \\\"coordinates\\\": [[[121.47, 31.23], [121.471, 31.23], [121.471, 31.231], [121.47, 31.231], [121.47, 31.23]]]}\",\"id\":116,\"name\":\"e2e-gis-sacrificial-add\",\"objType\":\"test_area\",\"projectId\":1,\"status\":\"active\",\"tenantId\":null,\"updatedAt\":\"2026-10-08 12:12:23\",\"updatedBy\":null,\"validFrom\":null,\"validTo\":null,\"version\":1}','{\"code\":200,\"data\":{\"altitudeMax\":null,\"altitudeMin\":null,\"attrs\":null,\"code\":null,\"createdAt\":\"2026-10-08 12:12:23\",\"createdBy\":null,\"description\":\"e2e sacrificial row\",\"geometry\":\"{\\\"type\\\": \\\"Polygon\\\", \\\"coordinates\\\": [[[121.47, 31.23], [121.471, 31.23], [121.471, 31.231], [121.47, 31.231], [121.47, 31.23]]]}\",\"id\":116,\"name\":\"e2e-gis-sacrificial-add\",\"objType\":\"test_area\",\"projectId\":1,\"status\":\"active\",\"tenantId\":null,\"updatedAt\":\"2026-10-08 12:12:23\",\"updatedBy\":null,\"validFrom\":null,\"validTo\":null,\"version\":1},\"msg\":\"操作成功\"}',0,'','2026-10-08 12:12:24',52),(2108047833124245505,'空间对象',2,'org.dromara.mag.controller.MagController.spatialEdit()','PUT',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Unknown','Unknown','/mag/spatial','172.17.0.1','内网IP','{\"altitudeMax\":null,\"altitudeMin\":null,\"attrs\":null,\"code\":null,\"createdAt\":null,\"createdBy\":null,\"description\":\"e2e edited\",\"geometry\":null,\"id\":116,\"name\":\"e2e-gis-sacrificial-edit\",\"objType\":\"test_area\",\"projectId\":1,\"status\":null,\"tenantId\":null,\"updatedAt\":\"2026-10-08 12:12:23\",\"updatedBy\":null,\"validFrom\":null,\"validTo\":null,\"version\":2}','{\"code\":200,\"data\":{\"altitudeMax\":null,\"altitudeMin\":null,\"attrs\":null,\"code\":null,\"createdAt\":null,\"createdBy\":null,\"description\":\"e2e edited\",\"geometry\":null,\"id\":116,\"name\":\"e2e-gis-sacrificial-edit\",\"objType\":\"test_area\",\"projectId\":1,\"status\":null,\"tenantId\":null,\"updatedAt\":\"2026-10-08 12:12:23\",\"updatedBy\":null,\"validFrom\":null,\"validTo\":null,\"version\":2},\"msg\":\"操作成功\"}',0,'','2026-10-08 12:12:24',18),(2108047833535287298,'空间对象',3,'org.dromara.mag.controller.MagController.spatialRemove()','DELETE',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Unknown','Unknown','/mag/spatial/116','172.17.0.1','内网IP','[116]','{\"code\":200,\"data\":null,\"msg\":\"操作成功\"}',0,'','2026-10-08 12:12:24',29),(2108047833883414529,'空间对象',2,'org.dromara.mag.controller.MagController.spatialEdit()','PUT',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Unknown','Unknown','/mag/spatial','172.17.0.1','内网IP','{\"altitudeMax\":null,\"altitudeMin\":null,\"attrs\":null,\"code\":null,\"createdAt\":null,\"createdBy\":null,\"description\":null,\"geometry\":null,\"id\":99999999,\"name\":\"ghost\",\"objType\":null,\"projectId\":null,\"status\":null,\"tenantId\":null,\"updatedAt\":null,\"updatedBy\":null,\"validFrom\":null,\"validTo\":null,\"version\":null}','{\"code\":500,\"data\":null,\"msg\":\"空间对象不存在\"}',0,'','2026-10-08 12:12:24',4),(2108047834151849986,'空间对象',3,'org.dromara.mag.controller.MagController.spatialRemove()','DELETE',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Unknown','Unknown','/mag/spatial/99999999','172.17.0.1','内网IP','[99999999]','{\"code\":200,\"data\":null,\"msg\":\"操作成功\"}',0,'','2026-10-08 12:12:24',3),(2108048124695482370,'空间对象',1,'org.dromara.mag.controller.MagController.spatialAdd()','POST',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Unknown','Unknown','/mag/spatial','172.17.0.1','内网IP','{\"altitudeMax\":null,\"altitudeMin\":null,\"attrs\":null,\"code\":null,\"createdAt\":\"2026-10-08 12:13:33\",\"createdBy\":null,\"description\":null,\"geometry\":\"{\\\"type\\\": \\\"Polygon\\\", \\\"coordinates\\\": [[[121.47, 31.23], [121.471, 31.23], [121.471, 31.231], [121.47, 31.231], [121.47, 31.23]]]}\",\"id\":119,\"name\":\"probe-old-audit\",\"objType\":\"test_area\",\"projectId\":1,\"status\":\"active\",\"tenantId\":null,\"updatedAt\":\"2026-10-08 12:13:33\",\"updatedBy\":null,\"validFrom\":null,\"validTo\":null,\"version\":1}','{\"code\":200,\"data\":{\"altitudeMax\":null,\"altitudeMin\":null,\"attrs\":null,\"code\":null,\"createdAt\":\"2026-10-08 12:13:33\",\"createdBy\":null,\"description\":null,\"geometry\":\"{\\\"type\\\": \\\"Polygon\\\", \\\"coordinates\\\": [[[121.47, 31.23], [121.471, 31.23], [121.471, 31.231], [121.47, 31.231], [121.47, 31.23]]]}\",\"id\":119,\"name\":\"probe-old-audit\",\"objType\":\"test_area\",\"projectId\":1,\"status\":\"active\",\"tenantId\":null,\"updatedAt\":\"2026-10-08 12:13:33\",\"updatedBy\":null,\"validFrom\":null,\"validTo\":null,\"version\":1},\"msg\":\"操作成功\"}',0,'','2026-10-08 12:13:33',7),(2108048124775174146,'空间对象',2,'org.dromara.mag.controller.MagController.spatialEdit()','PUT',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Unknown','Unknown','/mag/spatial','172.17.0.1','内网IP','{\"altitudeMax\":null,\"altitudeMin\":null,\"attrs\":null,\"code\":null,\"createdAt\":null,\"createdBy\":null,\"description\":null,\"geometry\":null,\"id\":119,\"name\":\"probe-old-audit-2\",\"objType\":\"test_area\",\"projectId\":1,\"status\":null,\"tenantId\":null,\"updatedAt\":\"2026-10-08 12:13:33\",\"updatedBy\":null,\"validFrom\":null,\"validTo\":null,\"version\":2}','{\"code\":200,\"data\":{\"altitudeMax\":null,\"altitudeMin\":null,\"attrs\":null,\"code\":null,\"createdAt\":null,\"createdBy\":null,\"description\":null,\"geometry\":null,\"id\":119,\"name\":\"probe-old-audit-2\",\"objType\":\"test_area\",\"projectId\":1,\"status\":null,\"tenantId\":null,\"updatedAt\":\"2026-10-08 12:13:33\",\"updatedBy\":null,\"validFrom\":null,\"validTo\":null,\"version\":2},\"msg\":\"操作成功\"}',0,'','2026-10-08 12:13:33',10),(2108051615811833857,'空间对象',1,'org.dromara.mag.controller.MagController.spatialAdd()','POST',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Unknown','Unknown','/mag/spatial','172.17.0.1','内网IP','{\"altitudeMax\":null,\"altitudeMin\":null,\"attrs\":null,\"code\":null,\"createdAt\":\"2026-10-08 12:27:25\",\"createdBy\":null,\"description\":\"e2e sacrifice\",\"geometry\":\"{\\\"type\\\": \\\"Polygon\\\", \\\"coordinates\\\": [[[121.46, 31.22], [121.47, 31.22], [121.47, 31.23], [121.46, 31.23], [121.46, 31.22]]]}\",\"id\":120,\"name\":\"E2E-GIS-SACR-old\",\"objType\":\"restricted_zone\",\"projectId\":1,\"status\":\"active\",\"tenantId\":null,\"updatedAt\":\"2026-10-08 12:27:25\",\"updatedBy\":null,\"validFrom\":null,\"validTo\":null,\"version\":1}','{\"code\":200,\"data\":{\"altitudeMax\":null,\"altitudeMin\":null,\"attrs\":null,\"code\":null,\"createdAt\":\"2026-10-08 12:27:25\",\"createdBy\":null,\"description\":\"e2e sacrifice\",\"geometry\":\"{\\\"type\\\": \\\"Polygon\\\", \\\"coordinates\\\": [[[121.46, 31.22], [121.47, 31.22], [121.47, 31.23], [121.46, 31.23], [121.46, 31.22]]]}\",\"id\":120,\"name\":\"E2E-GIS-SACR-old\",\"objType\":\"restricted_zone\",\"projectId\":1,\"status\":\"active\",\"tenantId\":null,\"updatedAt\":\"2026-10-08 12:27:25\",\"updatedBy\":null,\"validFrom\":null,\"validTo\":null,\"version\":1},\"msg\":\"操作成功\"}',0,'','2026-10-08 12:27:26',7),(2108051616973656065,'空间对象',2,'org.dromara.mag.controller.MagController.spatialEdit()','PUT',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Unknown','Unknown','/mag/spatial','172.17.0.1','内网IP','{\"altitudeMax\":null,\"altitudeMin\":null,\"attrs\":null,\"code\":null,\"createdAt\":null,\"createdBy\":null,\"description\":\"e2e v2\",\"geometry\":\"{\\\"type\\\": \\\"Polygon\\\", \\\"coordinates\\\": [[[121.46, 31.22], [121.47, 31.22], [121.47, 31.23], [121.46, 31.23], [121.46, 31.22]]]}\",\"id\":120,\"name\":\"E2E-GIS-SACR-old-V2\",\"objType\":\"restricted_zone\",\"projectId\":1,\"status\":null,\"tenantId\":null,\"updatedAt\":\"2026-10-08 12:27:25\",\"updatedBy\":null,\"validFrom\":null,\"validTo\":null,\"version\":2}','{\"code\":200,\"data\":{\"altitudeMax\":null,\"altitudeMin\":null,\"attrs\":null,\"code\":null,\"createdAt\":null,\"createdBy\":null,\"description\":\"e2e v2\",\"geometry\":\"{\\\"type\\\": \\\"Polygon\\\", \\\"coordinates\\\": [[[121.46, 31.22], [121.47, 31.22], [121.47, 31.23], [121.46, 31.23], [121.46, 31.22]]]}\",\"id\":120,\"name\":\"E2E-GIS-SACR-old-V2\",\"objType\":\"restricted_zone\",\"projectId\":1,\"status\":null,\"tenantId\":null,\"updatedAt\":\"2026-10-08 12:27:25\",\"updatedBy\":null,\"validFrom\":null,\"validTo\":null,\"version\":2},\"msg\":\"操作成功\"}',0,'','2026-10-08 12:27:26',9),(2108051618273890305,'空间对象',3,'org.dromara.mag.controller.MagController.spatialRemove()','DELETE',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Unknown','Unknown','/mag/spatial/120','172.17.0.1','内网IP','[120]','{\"code\":200,\"data\":null,\"msg\":\"操作成功\"}',0,'','2026-10-08 12:27:26',10),(2108051619465072641,'空间对象',2,'org.dromara.mag.controller.MagController.spatialEdit()','PUT',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Unknown','Unknown','/mag/spatial','172.17.0.1','内网IP','{\"altitudeMax\":null,\"altitudeMin\":null,\"attrs\":null,\"code\":null,\"createdAt\":null,\"createdBy\":null,\"description\":null,\"geometry\":null,\"id\":999999999,\"name\":\"ghost\",\"objType\":null,\"projectId\":null,\"status\":null,\"tenantId\":null,\"updatedAt\":null,\"updatedBy\":null,\"validFrom\":null,\"validTo\":null,\"version\":null}','{\"code\":500,\"data\":null,\"msg\":\"空间对象不存在\"}',0,'','2026-10-08 12:27:26',3),(2108051619720925185,'空间对象',3,'org.dromara.mag.controller.MagController.spatialRemove()','DELETE',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Unknown','Unknown','/mag/spatial/999999999','172.17.0.1','内网IP','[999999999]','{\"code\":200,\"data\":null,\"msg\":\"操作成功\"}',0,'','2026-10-08 12:27:27',3),(2108053676850876418,'空间对象',1,'org.dromara.mag.controller.MagController.spatialAdd()','POST',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Unknown','Unknown','/mag/spatial','172.17.0.1','内网IP','{\"altitudeMax\":null,\"altitudeMin\":null,\"attrs\":null,\"code\":null,\"createdAt\":\"2026-10-08 12:35:36\",\"createdBy\":null,\"description\":\"probe\",\"geometry\":\"{\\\"type\\\": \\\"Point\\\", \\\"coordinates\\\": [121.5, 31.25]}\",\"id\":124,\"name\":\"E2E-GIS-LOGPROBE\",\"objType\":\"restricted_zone\",\"projectId\":1,\"status\":\"active\",\"tenantId\":null,\"updatedAt\":\"2026-10-08 12:35:36\",\"updatedBy\":null,\"validFrom\":null,\"validTo\":null,\"version\":1}','{\"code\":200,\"data\":{\"altitudeMax\":null,\"altitudeMin\":null,\"attrs\":null,\"code\":null,\"createdAt\":\"2026-10-08 12:35:36\",\"createdBy\":null,\"description\":\"probe\",\"geometry\":\"{\\\"type\\\": \\\"Point\\\", \\\"coordinates\\\": [121.5, 31.25]}\",\"id\":124,\"name\":\"E2E-GIS-LOGPROBE\",\"objType\":\"restricted_zone\",\"projectId\":1,\"status\":\"active\",\"tenantId\":null,\"updatedAt\":\"2026-10-08 12:35:36\",\"updatedBy\":null,\"validFrom\":null,\"validTo\":null,\"version\":1},\"msg\":\"操作成功\"}',0,'','2026-10-08 12:35:37',6),(2108054761850212354,'空间对象',1,'org.dromara.mag.controller.MagController.spatialAdd()','POST',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Unknown','Unknown','/mag/spatial','172.17.0.1','内网IP','{\"altitudeMax\":null,\"altitudeMin\":null,\"attrs\":null,\"code\":null,\"createdAt\":\"2026-10-08 12:39:55\",\"createdBy\":null,\"description\":\"probe\",\"geometry\":\"{\\\"type\\\": \\\"Point\\\", \\\"coordinates\\\": [121.5, 31.25]}\",\"id\":125,\"name\":\"E2E-GIS-LOGPROBE2\",\"objType\":\"restricted_zone\",\"projectId\":1,\"status\":\"active\",\"tenantId\":null,\"updatedAt\":\"2026-10-08 12:39:55\",\"updatedBy\":null,\"validFrom\":null,\"validTo\":null,\"version\":1}','{\"code\":200,\"data\":{\"altitudeMax\":null,\"altitudeMin\":null,\"attrs\":null,\"code\":null,\"createdAt\":\"2026-10-08 12:39:55\",\"createdBy\":null,\"description\":\"probe\",\"geometry\":\"{\\\"type\\\": \\\"Point\\\", \\\"coordinates\\\": [121.5, 31.25]}\",\"id\":125,\"name\":\"E2E-GIS-LOGPROBE2\",\"objType\":\"restricted_zone\",\"projectId\":1,\"status\":\"active\",\"tenantId\":null,\"updatedAt\":\"2026-10-08 12:39:55\",\"updatedBy\":null,\"validFrom\":null,\"validTo\":null,\"version\":1},\"msg\":\"操作成功\"}',0,'','2026-10-08 12:39:56',6),(2108055827673190402,'空间对象',1,'org.dromara.mag.controller.MagController.spatialAdd()','POST',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Unknown','Unknown','/mag/spatial','172.17.0.1','内网IP','{\"altitudeMax\":null,\"altitudeMin\":null,\"attrs\":null,\"code\":null,\"createdAt\":\"2026-10-08 12:44:09\",\"createdBy\":null,\"description\":\"e2e sacrifice\",\"geometry\":\"{\\\"type\\\": \\\"Polygon\\\", \\\"coordinates\\\": [[[121.46, 31.22], [121.47, 31.22], [121.47, 31.23], [121.46, 31.23], [121.46, 31.22]]]}\",\"id\":126,\"name\":\"E2E-GIS-SACR-old\",\"objType\":\"restricted_zone\",\"projectId\":1,\"status\":\"active\",\"tenantId\":null,\"updatedAt\":\"2026-10-08 12:44:09\",\"updatedBy\":null,\"validFrom\":null,\"validTo\":null,\"version\":1}','{\"code\":200,\"data\":{\"altitudeMax\":null,\"altitudeMin\":null,\"attrs\":null,\"code\":null,\"createdAt\":\"2026-10-08 12:44:09\",\"createdBy\":null,\"description\":\"e2e sacrifice\",\"geometry\":\"{\\\"type\\\": \\\"Polygon\\\", \\\"coordinates\\\": [[[121.46, 31.22], [121.47, 31.22], [121.47, 31.23], [121.46, 31.23], [121.46, 31.22]]]}\",\"id\":126,\"name\":\"E2E-GIS-SACR-old\",\"objType\":\"restricted_zone\",\"projectId\":1,\"status\":\"active\",\"tenantId\":null,\"updatedAt\":\"2026-10-08 12:44:09\",\"updatedBy\":null,\"validFrom\":null,\"validTo\":null,\"version\":1},\"msg\":\"操作成功\"}',0,'','2026-10-08 12:44:10',6),(2108055828818235394,'空间对象',2,'org.dromara.mag.controller.MagController.spatialEdit()','PUT',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Unknown','Unknown','/mag/spatial','172.17.0.1','内网IP','{\"altitudeMax\":null,\"altitudeMin\":null,\"attrs\":null,\"code\":null,\"createdAt\":null,\"createdBy\":null,\"description\":\"e2e v2\",\"geometry\":\"{\\\"type\\\": \\\"Polygon\\\", \\\"coordinates\\\": [[[121.46, 31.22], [121.47, 31.22], [121.47, 31.23], [121.46, 31.23], [121.46, 31.22]]]}\",\"id\":126,\"name\":\"E2E-GIS-SACR-old-V2\",\"objType\":\"restricted_zone\",\"projectId\":1,\"status\":null,\"tenantId\":null,\"updatedAt\":\"2026-10-08 12:44:10\",\"updatedBy\":null,\"validFrom\":null,\"validTo\":null,\"version\":2}','{\"code\":200,\"data\":{\"altitudeMax\":null,\"altitudeMin\":null,\"attrs\":null,\"code\":null,\"createdAt\":null,\"createdBy\":null,\"description\":\"e2e v2\",\"geometry\":\"{\\\"type\\\": \\\"Polygon\\\", \\\"coordinates\\\": [[[121.46, 31.22], [121.47, 31.22], [121.47, 31.23], [121.46, 31.23], [121.46, 31.22]]]}\",\"id\":126,\"name\":\"E2E-GIS-SACR-old-V2\",\"objType\":\"restricted_zone\",\"projectId\":1,\"status\":null,\"tenantId\":null,\"updatedAt\":\"2026-10-08 12:44:10\",\"updatedBy\":null,\"validFrom\":null,\"validTo\":null,\"version\":2},\"msg\":\"操作成功\"}',0,'','2026-10-08 12:44:10',7),(2108055830147829761,'空间对象',3,'org.dromara.mag.controller.MagController.spatialRemove()','DELETE',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Unknown','Unknown','/mag/spatial/126','172.17.0.1','内网IP','[126]','{\"code\":200,\"data\":null,\"msg\":\"操作成功\"}',0,'','2026-10-08 12:44:10',8),(2108055831477424130,'空间对象',2,'org.dromara.mag.controller.MagController.spatialEdit()','PUT',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Unknown','Unknown','/mag/spatial','172.17.0.1','内网IP','{\"altitudeMax\":null,\"altitudeMin\":null,\"attrs\":null,\"code\":null,\"createdAt\":null,\"createdBy\":null,\"description\":null,\"geometry\":null,\"id\":999999999,\"name\":\"ghost\",\"objType\":null,\"projectId\":null,\"status\":null,\"tenantId\":null,\"updatedAt\":null,\"updatedBy\":null,\"validFrom\":null,\"validTo\":null,\"version\":null}','{\"code\":500,\"data\":null,\"msg\":\"空间对象不存在\"}',0,'','2026-10-08 12:44:11',2),(2108055831607447554,'空间对象',3,'org.dromara.mag.controller.MagController.spatialRemove()','DELETE',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Unknown','Unknown','/mag/spatial/999999999','172.17.0.1','内网IP','[999999999]','{\"code\":200,\"data\":null,\"msg\":\"操作成功\"}',0,'','2026-10-08 12:44:11',2),(2108153145663623169,'航线规划',2,'org.dromara.mag.controller.MagController.planEdit()','PUT',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','MSEdge','Windows 10 or Windows Server 2016','/mag/plan','172.17.0.1','内网IP','{\"createdAt\":null,\"createdBy\":null,\"heightLayer\":\"100m\",\"id\":9009,\"missionId\":null,\"missionType\":\"mapping\",\"nfzConflict\":false,\"overlapPct\":30,\"planName\":\"新航线规划-2026911\",\"projectId\":1,\"regionsJson\":\"[]\",\"routeJson\":\"{\\\"type\\\":\\\"LineString\\\",\\\"coordinates\\\":[[121.486396,31.222947],[121.515335,31.216811],[121.560422,31.206271],[121.583043,31.226949],[121.590063,31.198066]]}\",\"routeValid\":true,\"sampleRateHz\":100,\"scanPattern\":\"manual\",\"sensorsJson\":\"{\\\"mag\\\":true,\\\"imu\\\":true,\\\"gnss\\\":true,\\\"camera\\\":false}\",\"speedMs\":8,\"status\":\"DRAFT\",\"tenantId\":null,\"updatedAt\":\"2026-10-08 19:10:52\",\"validationJson\":\"{\\\"nfz\\\":true,\\\"coord\\\":true,\\\"clearance\\\":true}\",\"waypoints\":5}','{\"code\":200,\"data\":null,\"msg\":\"操作成功\"}',0,'','2026-10-08 19:10:52',21),(2108153145663623170,'航线规划',2,'org.dromara.mag.controller.MagController.planEdit()','PUT',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','MSEdge','Windows 10 or Windows Server 2016','/mag/plan','172.17.0.1','内网IP','{\"createdAt\":null,\"createdBy\":null,\"heightLayer\":\"100m\",\"id\":9009,\"missionId\":null,\"missionType\":\"mapping\",\"nfzConflict\":false,\"overlapPct\":30,\"planName\":\"新航线规划-2026911\",\"projectId\":1,\"regionsJson\":\"[]\",\"routeJson\":\"{\\\"type\\\":\\\"LineString\\\",\\\"coordinates\\\":[[121.486396,31.222947],[121.515335,31.216811],[121.560422,31.206271],[121.583043,31.226949],[121.590063,31.198066]]}\",\"routeValid\":true,\"sampleRateHz\":100,\"scanPattern\":\"manual\",\"sensorsJson\":\"{\\\"mag\\\":true,\\\"imu\\\":true,\\\"gnss\\\":true,\\\"camera\\\":false}\",\"speedMs\":8,\"status\":\"DRAFT\",\"tenantId\":null,\"updatedAt\":\"2026-10-08 19:10:52\",\"validationJson\":\"{\\\"nfz\\\":true,\\\"coord\\\":true,\\\"clearance\\\":true}\",\"waypoints\":5}','{\"code\":200,\"data\":null,\"msg\":\"操作成功\"}',0,'','2026-10-08 19:10:52',21),(2108153175392849922,'航线规划',2,'org.dromara.mag.controller.MagController.planEdit()','PUT',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','MSEdge','Windows 10 or Windows Server 2016','/mag/plan','172.17.0.1','内网IP','{\"createdAt\":null,\"createdBy\":null,\"heightLayer\":\"100m\",\"id\":9009,\"missionId\":null,\"missionType\":\"mapping\",\"nfzConflict\":false,\"overlapPct\":30,\"planName\":\"新航线规划-2026911\",\"projectId\":1,\"regionsJson\":\"[]\",\"routeJson\":\"{\\\"type\\\":\\\"LineString\\\",\\\"coordinates\\\":[[121.486396,31.222947],[121.515335,31.216811],[121.560422,31.206271],[121.583043,31.226949],[121.590063,31.198066]]}\",\"routeValid\":true,\"sampleRateHz\":100,\"scanPattern\":\"manual\",\"sensorsJson\":\"{\\\"mag\\\":true,\\\"imu\\\":true,\\\"gnss\\\":true,\\\"camera\\\":false}\",\"speedMs\":8,\"status\":\"DRAFT\",\"tenantId\":null,\"updatedAt\":\"2026-10-08 19:10:59\",\"validationJson\":\"{\\\"coord\\\":true,\\\"nfz\\\":true,\\\"clearance\\\":true}\",\"waypoints\":5}','{\"code\":200,\"data\":null,\"msg\":\"操作成功\"}',0,'','2026-10-08 19:10:59',7),(2108153175392849923,'航线规划',2,'org.dromara.mag.controller.MagController.planEdit()','PUT',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','MSEdge','Windows 10 or Windows Server 2016','/mag/plan','172.17.0.1','内网IP','{\"createdAt\":null,\"createdBy\":null,\"heightLayer\":\"100m\",\"id\":9009,\"missionId\":null,\"missionType\":\"mapping\",\"nfzConflict\":false,\"overlapPct\":30,\"planName\":\"新航线规划-2026911\",\"projectId\":1,\"regionsJson\":\"[]\",\"routeJson\":\"{\\\"type\\\":\\\"LineString\\\",\\\"coordinates\\\":[[121.486396,31.222947],[121.515335,31.216811],[121.560422,31.206271],[121.583043,31.226949],[121.590063,31.198066]]}\",\"routeValid\":true,\"sampleRateHz\":100,\"scanPattern\":\"manual\",\"sensorsJson\":\"{\\\"mag\\\":true,\\\"imu\\\":true,\\\"gnss\\\":true,\\\"camera\\\":false}\",\"speedMs\":8,\"status\":\"DRAFT\",\"tenantId\":null,\"updatedAt\":\"2026-10-08 19:10:59\",\"validationJson\":\"{\\\"coord\\\":true,\\\"nfz\\\":true,\\\"clearance\\\":true}\",\"waypoints\":5}','{\"code\":200,\"data\":null,\"msg\":\"操作成功\"}',0,'','2026-10-08 19:10:59',7),(2108153190270046210,'航线规划',2,'org.dromara.mag.controller.MagController.planEdit()','PUT',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','MSEdge','Windows 10 or Windows Server 2016','/mag/plan','172.17.0.1','内网IP','{\"createdAt\":null,\"createdBy\":null,\"heightLayer\":\"100m\",\"id\":9009,\"missionId\":null,\"missionType\":\"mapping\",\"nfzConflict\":false,\"overlapPct\":30,\"planName\":\"新航线规划-2026911\",\"projectId\":1,\"regionsJson\":\"[]\",\"routeJson\":\"{\\\"type\\\":\\\"LineString\\\",\\\"coordinates\\\":[[121.486396,31.222947],[121.515335,31.216811],[121.560422,31.206271],[121.583043,31.226949],[121.590063,31.198066]]}\",\"routeValid\":true,\"sampleRateHz\":100,\"scanPattern\":\"manual\",\"sensorsJson\":\"{\\\"mag\\\":true,\\\"imu\\\":true,\\\"gnss\\\":true,\\\"camera\\\":false}\",\"speedMs\":8,\"status\":\"DRAFT\",\"tenantId\":null,\"updatedAt\":\"2026-10-08 19:11:02\",\"validationJson\":\"{\\\"coord\\\":true,\\\"nfz\\\":true,\\\"clearance\\\":true}\",\"waypoints\":5}','{\"code\":200,\"data\":null,\"msg\":\"操作成功\"}',0,'','2026-10-08 19:11:03',6),(2108153190270046211,'航线规划',2,'org.dromara.mag.controller.MagController.planEdit()','PUT',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','MSEdge','Windows 10 or Windows Server 2016','/mag/plan','172.17.0.1','内网IP','{\"createdAt\":null,\"createdBy\":null,\"heightLayer\":\"100m\",\"id\":9009,\"missionId\":null,\"missionType\":\"mapping\",\"nfzConflict\":false,\"overlapPct\":30,\"planName\":\"新航线规划-2026911\",\"projectId\":1,\"regionsJson\":\"[]\",\"routeJson\":\"{\\\"type\\\":\\\"LineString\\\",\\\"coordinates\\\":[[121.486396,31.222947],[121.515335,31.216811],[121.560422,31.206271],[121.583043,31.226949],[121.590063,31.198066]]}\",\"routeValid\":true,\"sampleRateHz\":100,\"scanPattern\":\"manual\",\"sensorsJson\":\"{\\\"mag\\\":true,\\\"imu\\\":true,\\\"gnss\\\":true,\\\"camera\\\":false}\",\"speedMs\":8,\"status\":\"DRAFT\",\"tenantId\":null,\"updatedAt\":\"2026-10-08 19:11:02\",\"validationJson\":\"{\\\"coord\\\":true,\\\"nfz\\\":true,\\\"clearance\\\":true}\",\"waypoints\":5}','{\"code\":200,\"data\":null,\"msg\":\"操作成功\"}',0,'','2026-10-08 19:11:03',6),(2108153190391681025,'航线规划提交',1,'org.dromara.mag.controller.MagController.planSubmit()','POST',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','MSEdge','Windows 10 or Windows Server 2016','/mag/plan/9009/submit','172.17.0.1','内网IP','9009','{\"code\":200,\"data\":{\"backfillRatio\":null,\"code\":\"MAP-2026-4755\",\"createdAt\":\"2026-10-08 19:11:02\",\"createdBy\":\"admin\",\"heightLayer\":\"100m\",\"id\":1009,\"missionType\":\"mapping\",\"name\":\"新航线规划-2026911\",\"paramsSnapshot\":\"{\\\"pattern\\\":\\\"manual\\\",\\\"weightPoints\\\":5,\\\"sampleRateHz\\\":100,\\\"overlapPct\\\":30,\\\"speedMs\\\":8,\\\"heightLayer\\\":\\\"100m\\\",\\\"sensors\\\":{\\\"imu\\\":true,\\\"mag\\\":true,\\\"gnss\\\":true,\\\"camera\\\":false},\\\"validation\\\":{\\\"nfz\\\":true,\\\"coord\\\":true,\\\"clearance\\\":true},\\\"routeValid\\\":true,\\\"nfzConflict\\\":false}\",\"priority\":\"normal\",\"progress\":0,\"projectId\":1,\"publishTime\":null,\"region\":null,\"reviewTime\":null,\"reviewer\":null,\"reviewerComment\":null,\"route\":\"{\\\"type\\\": \\\"LineString\\\", \\\"coordinates\\\": [[121.486396, 31.222947], [121.515335, 31.216811], [121.560422, 31.206271], [121.583043, 31.226949], [121.590063, 31.198066]]}\",\"status\":\"PENDING_REVIEW\",\"tenantId\":null,\"updatedAt\":\"2026-10-08 19:11:02\",\"version\":1},\"msg\":\"操作成功\"}',0,'','2026-10-08 19:11:03',21),(2108153234922606593,'终端设备',2,'org.dromara.mag.controller.MagController.deviceEdit()','PUT',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','MSEdge','Windows 10 or Windows Server 2016','/mag/device','172.17.0.1','内网IP','{\"battery\":null,\"capabilities\":null,\"certSn\":null,\"createdAt\":null,\"fwVersion\":null,\"hardwareVersion\":null,\"id\":503,\"lastSeen\":null,\"mapVersion\":null,\"model\":null,\"onlineStatus\":\"UPDATING\",\"params\":null,\"signalQuality\":null,\"sn\":null,\"status\":null,\"tenantId\":null,\"updatedAt\":null}','{\"code\":200,\"data\":null,\"msg\":\"操作成功\"}',0,'','2026-10-08 19:11:13',8),(2108153271887007746,'终端设备',2,'org.dromara.mag.controller.MagController.deviceEdit()','PUT',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','MSEdge','Windows 10 or Windows Server 2016','/mag/device','172.17.0.1','内网IP','{\"battery\":null,\"capabilities\":null,\"certSn\":null,\"createdAt\":null,\"fwVersion\":\"1.9.0\",\"hardwareVersion\":null,\"id\":503,\"lastSeen\":null,\"mapVersion\":null,\"model\":null,\"onlineStatus\":\"ONLINE\",\"params\":null,\"signalQuality\":null,\"sn\":null,\"status\":null,\"tenantId\":null,\"updatedAt\":null}','{\"code\":200,\"data\":null,\"msg\":\"操作成功\"}',0,'','2026-10-08 19:11:22',6),(2108160186327175169,'告警',1,'org.dromara.mag.controller.MagController.alarmAdd()','POST',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Unknown','Unknown','/mag/alarm','172.17.0.1','内网IP','{\"alarmType\":\"e2e\",\"createdAt\":null,\"deviceId\":null,\"handledAt\":null,\"handler\":null,\"id\":4,\"level\":\"info\",\"message\":\"E2E-ALARM\",\"missionId\":null,\"source\":\"e2e\",\"status\":\"open\",\"tenantId\":null}','{\"code\":200,\"data\":null,\"msg\":\"操作成功\"}',0,'','2026-10-08 19:38:51',7),(2108160186675302402,'告警',2,'org.dromara.mag.controller.MagController.alarmEdit()','PUT',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Unknown','Unknown','/mag/alarm','172.17.0.1','内网IP','{\"alarmType\":null,\"createdAt\":null,\"deviceId\":null,\"handledAt\":null,\"handler\":null,\"id\":4,\"level\":null,\"message\":\"E2E-ALARM-2\",\"missionId\":null,\"source\":null,\"status\":null,\"tenantId\":null}','{\"code\":200,\"data\":null,\"msg\":\"操作成功\"}',0,'','2026-10-08 19:38:51',9),(2108160186994069505,'操作审计',1,'org.dromara.mag.controller.MagController.auditAdd()','POST',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Unknown','Unknown','/mag/audit','172.17.0.1','内网IP','{\"action\":\"e2e.append\",\"detail\":\"{\\\"tag\\\":\\\"e2e\\\"}\",\"hash\":\"7e8db5b2c6c3109bc89d0fdde05952ee9412740ee4817f0f459ce71130a2a593\",\"id\":32,\"ip\":null,\"operator\":\"e2e\",\"prevHash\":null,\"resource\":\"e2e:alarm\",\"subjectType\":null,\"tenantId\":null,\"ts\":\"2026-10-08 19:38:50\",\"userAgent\":null}','{\"code\":200,\"data\":{\"action\":\"e2e.append\",\"detail\":\"{\\\"tag\\\":\\\"e2e\\\"}\",\"hash\":\"7e8db5b2c6c3109bc89d0fdde05952ee9412740ee4817f0f459ce71130a2a593\",\"id\":32,\"ip\":null,\"operator\":\"e2e\",\"prevHash\":null,\"resource\":\"e2e:alarm\",\"subjectType\":null,\"tenantId\":null,\"ts\":\"2026-10-08 19:38:50\",\"userAgent\":null},\"msg\":\"操作成功\"}',0,'','2026-10-08 19:38:51',12),(2108160187077955586,'告警',3,'org.dromara.mag.controller.MagController.alarmRemove()','DELETE',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Unknown','Unknown','/mag/alarm/4','172.17.0.1','内网IP','[4]','{\"code\":200,\"data\":null,\"msg\":\"操作成功\"}',0,'','2026-10-08 19:38:51',14),(2108160628037718017,'告警',1,'org.dromara.mag.controller.MagController.alarmAdd()','POST',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Unknown','Unknown','/mag/alarm','172.17.0.1','内网IP','{\"alarmType\":\"e2e\",\"createdAt\":null,\"deviceId\":null,\"handledAt\":null,\"handler\":null,\"id\":6,\"level\":\"info\",\"message\":\"E2E-ALARM\",\"missionId\":null,\"source\":\"e2e\",\"status\":\"open\",\"tenantId\":null}','{\"code\":200,\"data\":null,\"msg\":\"操作成功\"}',0,'','2026-10-08 19:40:36',4),(2108160628352290818,'告警',2,'org.dromara.mag.controller.MagController.alarmEdit()','PUT',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Unknown','Unknown','/mag/alarm','172.17.0.1','内网IP','{\"alarmType\":null,\"createdAt\":null,\"deviceId\":null,\"handledAt\":null,\"handler\":null,\"id\":6,\"level\":null,\"message\":\"E2E-ALARM-2\",\"missionId\":null,\"source\":null,\"status\":null,\"tenantId\":null}','{\"code\":200,\"data\":null,\"msg\":\"操作成功\"}',0,'','2026-10-08 19:40:36',5),(2108160628637503489,'操作审计',1,'org.dromara.mag.controller.MagController.auditAdd()','POST',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Unknown','Unknown','/mag/audit','172.17.0.1','内网IP','{\"action\":\"e2e.append\",\"detail\":\"{\\\"tag\\\":\\\"e2e\\\"}\",\"hash\":\"495611497a6c13624cce6446c8ba207eea3ee9475d3f246ff4f10c94f9ac6922\",\"id\":40,\"ip\":null,\"operator\":\"e2e\",\"prevHash\":\"ea6ed3d54f1566a66f8c6f856335acf060663c6d29a764981654603c00b033b5\",\"resource\":\"e2e:alarm\",\"subjectType\":null,\"tenantId\":null,\"ts\":\"2026-10-08 19:40:36\",\"userAgent\":null}','{\"code\":200,\"data\":{\"action\":\"e2e.append\",\"detail\":\"{\\\"tag\\\":\\\"e2e\\\"}\",\"hash\":\"495611497a6c13624cce6446c8ba207eea3ee9475d3f246ff4f10c94f9ac6922\",\"id\":40,\"ip\":null,\"operator\":\"e2e\",\"prevHash\":\"ea6ed3d54f1566a66f8c6f856335acf060663c6d29a764981654603c00b033b5\",\"resource\":\"e2e:alarm\",\"subjectType\":null,\"tenantId\":null,\"ts\":\"2026-10-08 19:40:36\",\"userAgent\":null},\"msg\":\"操作成功\"}',0,'','2026-10-08 19:40:36',7),(2108160628729778178,'告警',3,'org.dromara.mag.controller.MagController.alarmRemove()','DELETE',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Unknown','Unknown','/mag/alarm/6','172.17.0.1','内网IP','[6]','{\"code\":200,\"data\":null,\"msg\":\"操作成功\"}',0,'','2026-10-08 19:40:36',4),(2108162250331590657,'告警',1,'org.dromara.mag.controller.MagController.alarmAdd()','POST',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Unknown','Unknown','/mag/alarm','172.17.0.1','内网IP','{\"alarmType\":\"e2e\",\"createdAt\":null,\"deviceId\":null,\"handledAt\":null,\"handler\":null,\"id\":8,\"level\":\"info\",\"message\":\"E2E-ALARM\",\"missionId\":null,\"source\":\"e2e\",\"status\":\"open\",\"tenantId\":null}','{\"code\":200,\"data\":null,\"msg\":\"操作成功\"}',0,'','2026-10-08 19:47:03',4),(2108162250570665985,'告警',2,'org.dromara.mag.controller.MagController.alarmEdit()','PUT',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Unknown','Unknown','/mag/alarm','172.17.0.1','内网IP','{\"alarmType\":null,\"createdAt\":null,\"deviceId\":null,\"handledAt\":null,\"handler\":null,\"id\":8,\"level\":null,\"message\":\"E2E-ALARM-2\",\"missionId\":null,\"source\":null,\"status\":null,\"tenantId\":null}','{\"code\":200,\"data\":null,\"msg\":\"操作成功\"}',0,'','2026-10-08 19:47:03',6),(2108162250922987521,'操作审计',1,'org.dromara.mag.controller.MagController.auditAdd()','POST',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Unknown','Unknown','/mag/audit','172.17.0.1','内网IP','{\"action\":\"e2e.append\",\"detail\":\"{\\\"tag\\\":\\\"e2e\\\"}\",\"hash\":\"4fb73a321b3c4c1374dabfcf7b0d44d86be974bd257ba817581ea7f823b50251\",\"id\":48,\"ip\":null,\"operator\":\"e2e\",\"prevHash\":\"26c5d212996893e088fa881b28ca9e64e405c4a7e2946ef4ea470ca78953efbe\",\"resource\":\"e2e:alarm\",\"subjectType\":null,\"tenantId\":null,\"ts\":\"2026-10-08 19:47:03\",\"userAgent\":null}','{\"code\":200,\"data\":{\"action\":\"e2e.append\",\"detail\":\"{\\\"tag\\\":\\\"e2e\\\"}\",\"hash\":\"4fb73a321b3c4c1374dabfcf7b0d44d86be974bd257ba817581ea7f823b50251\",\"id\":48,\"ip\":null,\"operator\":\"e2e\",\"prevHash\":\"26c5d212996893e088fa881b28ca9e64e405c4a7e2946ef4ea470ca78953efbe\",\"resource\":\"e2e:alarm\",\"subjectType\":null,\"tenantId\":null,\"ts\":\"2026-10-08 19:47:03\",\"userAgent\":null},\"msg\":\"操作成功\"}',0,'','2026-10-08 19:47:03',8),(2108162250964930561,'告警',3,'org.dromara.mag.controller.MagController.alarmRemove()','DELETE',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Unknown','Unknown','/mag/alarm/8','172.17.0.1','内网IP','[8]','{\"code\":200,\"data\":null,\"msg\":\"操作成功\"}',0,'','2026-10-08 19:47:03',4),(2108380336712257537,'磁图任务',1,'org.dromara.mag.controller.MagMissionController.add()','POST',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Unknown','Unknown','/mag/mission','172.17.0.1','内网IP','{\"backfillRatio\":null,\"code\":null,\"createdAt\":null,\"createdBy\":null,\"heightLayer\":null,\"id\":null,\"missionType\":null,\"name\":null,\"paramsSnapshot\":null,\"priority\":null,\"progress\":null,\"projectId\":null,\"publishTime\":null,\"region\":null,\"reviewTime\":null,\"reviewer\":null,\"reviewerComment\":null,\"route\":null,\"status\":null,\"tenantId\":null,\"updatedAt\":null,\"version\":null}','',1,'\n### Error updating database.  Cause: java.sql.SQLException: Field \'mission_type\' doesn\'t have a default value\n### The error may exist in org/dromara/mag/mapper/MagMissionMapper.java (best guess)\n### The error may involve org.dromara.mag.mapper.MagMissionMapper.insert-Inline\n### The error occurred while setting parameters\n### SQL: INSERT INTO mission VALUES ()\n### Cause: java.sql.SQLException: Field \'mission_type\' doesn\'t have a default value\n; Field \'mission_type\' doesn\'t have a default value','2026-10-09 10:13:39',7),(2108380337148465153,'终端设备',1,'org.dromara.mag.controller.MagController.deviceAdd()','POST',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Unknown','Unknown','/mag/device','172.17.0.1','内网IP','{\"battery\":null,\"capabilities\":null,\"certSn\":null,\"createdAt\":\"2026-10-09 10:13:38\",\"fwVersion\":null,\"hardwareVersion\":null,\"id\":null,\"lastSeen\":null,\"mapVersion\":null,\"model\":null,\"onlineStatus\":\"REGISTERED\",\"params\":null,\"signalQuality\":null,\"sn\":null,\"status\":\"active\",\"tenantId\":null,\"updatedAt\":\"2026-10-09 10:13:38\"}','',1,'\n### Error updating database.  Cause: java.sql.SQLException: Field \'sn\' doesn\'t have a default value\n### The error may exist in org/dromara/mag/mapper/MagDeviceMapper.java (best guess)\n### The error may involve org.dromara.mag.mapper.MagDeviceMapper.insert-Inline\n### The error occurred while setting parameters\n### SQL: INSERT INTO device (online_status, status, created_at, updated_at, tenant_id) VALUES (?, ?, ?, ?, 1)\n### Cause: java.sql.SQLException: Field \'sn\' doesn\'t have a default value\n; Field \'sn\' doesn\'t have a default value','2026-10-09 10:13:39',7),(2108380337450455041,'设备分组',1,'org.dromara.mag.controller.MagController.groupAdd()','POST',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Unknown','Unknown','/mag/group','172.17.0.1','内网IP','{\"createdAt\":\"2026-10-09 10:13:38\",\"createdBy\":null,\"description\":null,\"id\":null,\"members\":null,\"name\":null,\"tenantId\":null}','',1,'\n### Error updating database.  Cause: java.sql.SQLException: Field \'name\' doesn\'t have a default value\n### The error may exist in org/dromara/mag/mapper/MagDeviceGroupMapper.java (best guess)\n### The error may involve org.dromara.mag.mapper.MagDeviceGroupMapper.insert-Inline\n### The error occurred while setting parameters\n### SQL: INSERT INTO device_group (created_at, tenant_id) VALUES (?, 1)\n### Cause: java.sql.SQLException: Field \'name\' doesn\'t have a default value\n; Field \'name\' doesn\'t have a default value','2026-10-09 10:13:39',4),(2108380337593061377,'导航结果',1,'org.dromara.mag.controller.MagController.navAdd()','POST',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Unknown','Unknown','/mag/nav','172.17.0.1','内网IP','{\"altitude\":null,\"confidence\":null,\"deviceId\":null,\"fusionMode\":null,\"heading\":null,\"id\":null,\"lat\":null,\"lon\":null,\"navState\":null,\"protectionLevel\":null,\"taskId\":null,\"tenantId\":null,\"ts\":null}','',1,'\n### Error updating database.  Cause: java.sql.SQLException: Field \'task_id\' doesn\'t have a default value\n### The error may exist in org/dromara/mag/mapper/MagNavResultMapper.java (best guess)\n### The error may involve org.dromara.mag.mapper.MagNavResultMapper.insert-Inline\n### The error occurred while setting parameters\n### SQL: INSERT INTO nav_result VALUES ()\n### Cause: java.sql.SQLException: Field \'task_id\' doesn\'t have a default value\n; Field \'task_id\' doesn\'t have a default value','2026-10-09 10:13:39',5),(2108380338033463297,'数据源',1,'org.dromara.mag.controller.MagController.dataSourceAdd()','POST',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Unknown','Unknown','/mag/datasource','172.17.0.1','内网IP','{\"batchNo\":null,\"createdAt\":null,\"deviceId\":null,\"id\":null,\"name\":null,\"recordCount\":null,\"sourceType\":null,\"status\":null,\"taskId\":null,\"tenantId\":null,\"totalSize\":null}','',1,'\n### Error updating database.  Cause: java.sql.SQLException: Field \'name\' doesn\'t have a default value\n### The error may exist in org/dromara/mag/mapper/MagDataSourceMapper.java (best guess)\n### The error may involve org.dromara.mag.mapper.MagDataSourceMapper.insert-Inline\n### The error occurred while setting parameters\n### SQL: INSERT INTO data_source VALUES ()\n### Cause: java.sql.SQLException: Field \'name\' doesn\'t have a default value\n; Field \'name\' doesn\'t have a default value','2026-10-09 10:13:39',4),(2108380533022461954,'磁图任务',1,'org.dromara.mag.controller.MagMissionController.add()','POST',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Unknown','Unknown','/mag/mission','172.17.0.1','内网IP','{\"backfillRatio\":null,\"code\":\"E2E-OLD-1791512065\",\"createdAt\":null,\"createdBy\":null,\"heightLayer\":null,\"id\":1010,\"missionType\":\"mapping\",\"name\":\"E2E-MISSION-OLD-1791512065\",\"paramsSnapshot\":\"{}\",\"priority\":\"normal\",\"progress\":0,\"projectId\":1,\"publishTime\":null,\"region\":null,\"reviewTime\":null,\"reviewer\":null,\"reviewerComment\":null,\"route\":null,\"status\":\"PENDING_REVIEW\",\"tenantId\":null,\"updatedAt\":null,\"version\":1}','{\"code\":200,\"data\":null,\"msg\":\"操作成功\"}',0,'','2026-10-09 10:14:26',9),(2108380533689356289,'磁图任务',3,'org.dromara.mag.controller.MagMissionController.remove()','DELETE',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Unknown','Unknown','/mag/mission/1010','172.17.0.1','内网IP','[1010]','{\"code\":200,\"data\":null,\"msg\":\"操作成功\"}',0,'','2026-10-09 10:14:26',18),(2108380773649682433,'磁图任务',1,'org.dromara.mag.controller.MagMissionController.add()','POST',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Unknown','Unknown','/mag/mission','172.17.0.1','内网IP','{\"backfillRatio\":null,\"code\":\"E2E-OLD-1791512122\",\"createdAt\":null,\"createdBy\":null,\"heightLayer\":null,\"id\":1013,\"missionType\":\"mapping\",\"name\":\"E2E-MISSION-OLD-1791512122\",\"paramsSnapshot\":\"{}\",\"priority\":\"normal\",\"progress\":0,\"projectId\":1,\"publishTime\":null,\"region\":null,\"reviewTime\":null,\"reviewer\":null,\"reviewerComment\":null,\"route\":null,\"status\":\"PENDING_REVIEW\",\"tenantId\":null,\"updatedAt\":null,\"version\":1}','{\"code\":200,\"data\":null,\"msg\":\"操作成功\"}',0,'','2026-10-09 10:15:23',4),(2108380774102667266,'磁图任务',3,'org.dromara.mag.controller.MagMissionController.remove()','DELETE',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Unknown','Unknown','/mag/mission/1013','172.17.0.1','内网IP','[1013]','{\"code\":200,\"data\":null,\"msg\":\"操作成功\"}',0,'','2026-10-09 10:15:23',5),(2108381224768049153,'终端设备',1,'org.dromara.mag.controller.MagController.deviceAdd()','POST',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Unknown','Unknown','/mag/device','172.17.0.1','内网IP','{\"battery\":null,\"capabilities\":null,\"certSn\":null,\"createdAt\":\"2026-10-09 10:17:10\",\"fwVersion\":\"1.0.0\",\"hardwareVersion\":null,\"id\":514,\"lastSeen\":null,\"mapVersion\":null,\"model\":\"E2E-MODEL\",\"onlineStatus\":\"REGISTERED\",\"params\":null,\"signalQuality\":null,\"sn\":\"E2E-SN-old-1791512230\",\"status\":\"active\",\"tenantId\":null,\"updatedAt\":\"2026-10-09 10:17:10\"}','{\"code\":200,\"data\":{\"battery\":null,\"capabilities\":null,\"certSn\":null,\"createdAt\":\"2026-10-09 10:17:10\",\"fwVersion\":\"1.0.0\",\"hardwareVersion\":null,\"id\":514,\"lastSeen\":null,\"mapVersion\":null,\"model\":\"E2E-MODEL\",\"onlineStatus\":\"REGISTERED\",\"params\":null,\"signalQuality\":null,\"sn\":\"E2E-SN-old-1791512230\",\"status\":\"active\",\"tenantId\":null,\"updatedAt\":\"2026-10-09 10:17:10\"},\"msg\":\"操作成功\"}',0,'','2026-10-09 10:17:10',5),(2108381224981958657,'终端设备',2,'org.dromara.mag.controller.MagController.deviceEdit()','PUT',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Unknown','Unknown','/mag/device','172.17.0.1','内网IP','{\"battery\":null,\"capabilities\":null,\"certSn\":null,\"createdAt\":null,\"fwVersion\":null,\"hardwareVersion\":null,\"id\":514,\"lastSeen\":null,\"mapVersion\":null,\"model\":\"E2E-MODEL-2\",\"onlineStatus\":null,\"params\":null,\"signalQuality\":null,\"sn\":null,\"status\":null,\"tenantId\":null,\"updatedAt\":null}','{\"code\":200,\"data\":null,\"msg\":\"操作成功\"}',0,'','2026-10-09 10:17:11',6),(2108381225057456129,'终端设备',1,'org.dromara.mag.controller.MagController.deviceAdd()','POST',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Unknown','Unknown','/mag/device','172.17.0.1','内网IP','{\"battery\":null,\"capabilities\":null,\"certSn\":null,\"createdAt\":\"2026-10-09 10:17:10\",\"fwVersion\":null,\"hardwareVersion\":null,\"id\":515,\"lastSeen\":null,\"mapVersion\":null,\"model\":null,\"onlineStatus\":\"REGISTERED\",\"params\":null,\"signalQuality\":null,\"sn\":\"E2E-SN-old-1791512230-D\",\"status\":\"active\",\"tenantId\":null,\"updatedAt\":\"2026-10-09 10:17:10\"}','{\"code\":200,\"data\":{\"battery\":null,\"capabilities\":null,\"certSn\":null,\"createdAt\":\"2026-10-09 10:17:10\",\"fwVersion\":null,\"hardwareVersion\":null,\"id\":515,\"lastSeen\":null,\"mapVersion\":null,\"model\":null,\"onlineStatus\":\"REGISTERED\",\"params\":null,\"signalQuality\":null,\"sn\":\"E2E-SN-old-1791512230-D\",\"status\":\"active\",\"tenantId\":null,\"updatedAt\":\"2026-10-09 10:17:10\"},\"msg\":\"操作成功\"}',0,'','2026-10-09 10:17:11',4),(2108381225137147905,'终端设备',3,'org.dromara.mag.controller.MagController.deviceRemove()','DELETE',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Unknown','Unknown','/mag/device/515','172.17.0.1','内网IP','[515]','{\"code\":200,\"data\":null,\"msg\":\"操作成功\"}',0,'','2026-10-09 10:17:11',14),(2108381225355251714,'设备分组',1,'org.dromara.mag.controller.MagController.groupAdd()','POST',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Unknown','Unknown','/mag/group','172.17.0.1','内网IP','{\"createdAt\":\"2026-10-09 10:17:10\",\"createdBy\":null,\"description\":\"e2e\",\"id\":905,\"members\":[\"E2E-SN-old-1791512230\"],\"name\":\"E2E-GROUP-old-1791512230\",\"tenantId\":null}','{\"code\":200,\"data\":{\"createdAt\":\"2026-10-09 10:17:10\",\"createdBy\":null,\"description\":\"e2e\",\"id\":905,\"members\":[\"E2E-SN-old-1791512230\"],\"name\":\"E2E-GROUP-old-1791512230\",\"tenantId\":null},\"msg\":\"操作成功\"}',0,'','2026-10-09 10:17:11',15),(2108381225757904898,'设备分组',2,'org.dromara.mag.controller.MagController.groupEdit()','PUT',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Unknown','Unknown','/mag/group','172.17.0.1','内网IP','{\"createdAt\":null,\"createdBy\":null,\"description\":null,\"id\":905,\"members\":[\"E2E-SN-old-1791512230\"],\"name\":\"E2E-GROUP-old-1791512230-2\",\"tenantId\":null}','{\"code\":200,\"data\":null,\"msg\":\"操作成功\"}',0,'','2026-10-09 10:17:11',15),(2108381225883734018,'设备分组',1,'org.dromara.mag.controller.MagController.groupAdd()','POST',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Unknown','Unknown','/mag/group','172.17.0.1','内网IP','{\"createdAt\":\"2026-10-09 10:17:10\",\"createdBy\":null,\"description\":null,\"id\":906,\"members\":null,\"name\":\"E2E-GROUP-old-1791512230-D\",\"tenantId\":null}','{\"code\":200,\"data\":{\"createdAt\":\"2026-10-09 10:17:10\",\"createdBy\":null,\"description\":null,\"id\":906,\"members\":null,\"name\":\"E2E-GROUP-old-1791512230-D\",\"tenantId\":null},\"msg\":\"操作成功\"}',0,'','2026-10-09 10:17:11',4),(2108381226013757441,'设备分组',3,'org.dromara.mag.controller.MagController.groupRemove()','DELETE',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Unknown','Unknown','/mag/group/906','172.17.0.1','内网IP','[906]','{\"code\":200,\"data\":null,\"msg\":\"操作成功\"}',0,'','2026-10-09 10:17:11',5),(2108381226215084034,'导航结果',1,'org.dromara.mag.controller.MagController.navAdd()','POST',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Unknown','Unknown','/mag/nav','172.17.0.1','内网IP','{\"altitude\":120.5,\"confidence\":0.98,\"deviceId\":514,\"fusionMode\":\"INS_GNSS\",\"heading\":90.0,\"id\":4011,\"lat\":31.2304,\"lon\":121.4737,\"navState\":\"OK\",\"protectionLevel\":3.5,\"taskId\":1001,\"tenantId\":null,\"ts\":\"2026-10-09 12:00:00\"}','{\"code\":200,\"data\":null,\"msg\":\"操作成功\"}',0,'','2026-10-09 10:17:11',5),(2108381226395439105,'磁图产品',1,'org.dromara.mag.controller.MagController.mapProductAdd()','POST',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Unknown','Unknown','/mag/mapprod','172.17.0.1','内网IP','{\"coverageGeom\":null,\"coverageRatio\":null,\"createdAt\":null,\"driftParams\":null,\"driftUpdatedAt\":null,\"fileSha256\":null,\"fileSize\":null,\"heightLayerId\":null,\"id\":2003,\"mapCode\":\"E2E-MAP-old-1791512230\",\"metaJson\":null,\"name\":\"E2E-MAP\",\"objectKey\":null,\"projectId\":3,\"publishedAt\":null,\"publishedBy\":null,\"recheckFromId\":null,\"resolutionM\":null,\"sourceTaskId\":null,\"status\":\"PROCESSING\",\"tenantId\":null,\"uncertaintyM\":null,\"updatedAt\":null,\"validFrom\":null,\"validTo\":null,\"version\":\"v1.0\"}','{\"code\":200,\"data\":null,\"msg\":\"操作成功\"}',0,'','2026-10-09 10:17:11',7),(2108381226705817601,'磁图产品',2,'org.dromara.mag.controller.MagController.mapProductEdit()','PUT',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Unknown','Unknown','/mag/mapprod','172.17.0.1','内网IP','{\"coverageGeom\":null,\"coverageRatio\":null,\"createdAt\":null,\"driftParams\":null,\"driftUpdatedAt\":null,\"fileSha256\":null,\"fileSize\":null,\"heightLayerId\":null,\"id\":2003,\"mapCode\":null,\"metaJson\":null,\"name\":\"E2E-MAP-2\",\"objectKey\":null,\"projectId\":null,\"publishedAt\":null,\"publishedBy\":null,\"recheckFromId\":null,\"resolutionM\":null,\"sourceTaskId\":null,\"status\":null,\"tenantId\":null,\"uncertaintyM\":null,\"updatedAt\":null,\"validFrom\":null,\"validTo\":null,\"version\":null}','{\"code\":200,\"data\":null,\"msg\":\"操作成功\"}',0,'','2026-10-09 10:17:11',8),(2108381226898755585,'磁图产品',3,'org.dromara.mag.controller.MagController.mapProductRemove()','DELETE',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Unknown','Unknown','/mag/mapprod/2003','172.17.0.1','内网IP','[2003]','{\"code\":200,\"data\":null,\"msg\":\"操作成功\"}',0,'','2026-10-09 10:17:11',5),(2108381227196551169,'数据源',1,'org.dromara.mag.controller.MagController.dataSourceAdd()','POST',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Unknown','Unknown','/mag/datasource','172.17.0.1','内网IP','{\"batchNo\":\"E2E-BATCH\",\"createdAt\":null,\"deviceId\":null,\"id\":1,\"name\":\"E2E-DS-old-1791512230\",\"recordCount\":10,\"sourceType\":\"external\",\"status\":\"READY\",\"taskId\":null,\"tenantId\":null,\"totalSize\":1024}','{\"code\":200,\"data\":null,\"msg\":\"操作成功\"}',0,'','2026-10-09 10:17:11',5),(2108381227414654978,'数据源',2,'org.dromara.mag.controller.MagController.dataSourceEdit()','PUT',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Unknown','Unknown','/mag/datasource','172.17.0.1','内网IP','{\"batchNo\":null,\"createdAt\":null,\"deviceId\":null,\"id\":1,\"name\":\"E2E-DS-old-1791512230-2\",\"recordCount\":null,\"sourceType\":null,\"status\":null,\"taskId\":null,\"tenantId\":null,\"totalSize\":null}','{\"code\":200,\"data\":null,\"msg\":\"操作成功\"}',0,'','2026-10-09 10:17:11',4),(2108381227670507522,'数据源',3,'org.dromara.mag.controller.MagController.dataSourceRemove()','DELETE',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Unknown','Unknown','/mag/datasource/1','172.17.0.1','内网IP','[1]','{\"code\":200,\"data\":null,\"msg\":\"操作成功\"}',0,'','2026-10-09 10:17:11',5),(2108873502570987521,'流程定义',1,'org.dromara.workflow.controller.FlwDefinitionController.copy()','POST',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Unknown','Unknown','/workflow/definition/copy/1','172.17.0.1','内网IP','{\"{}\":\"\"}','',1,'Cannot invoke \"org.dromara.warm.flow.core.entity.Definition.copy()\" because the return value of \"org.dromara.warm.flow.core.service.impl.DefServiceImpl.getById(java.io.Serializable)\" is null','2026-10-10 18:53:19',12),(2108884535440195586,'告警确认',2,'org.dromara.mag.controller.MagAlarmController.ack()','POST',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Unknown','Unknown','/mag/alarm/999999/ack','172.17.0.1','内网IP','999999','{\"code\":500,\"data\":null,\"msg\":\"告警不存在: 999999\"}',0,'','2026-10-10 19:37:09',2),(2108886644852146177,'告警确认',2,'org.dromara.mag.controller.MagAlarmController.ack()','POST',1,'admin',1761100000000000001,1761000000000000103,'研发部门','e5cd7e4891bf95d1d19206ce24a7b32e','pc','Unknown','Unknown','/mag/alarm/999999/ack','172.17.0.1','内网IP','999999','{\"code\":500,\"data\":null,\"msg\":\"告警不存在: 999999\"}',0,'','2026-10-10 19:45:32',2);
/*!40000 ALTER TABLE `sys_oper_log` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `sys_oss`
--

DROP TABLE IF EXISTS `sys_oss`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `sys_oss` (
  `oss_id` bigint NOT NULL COMMENT '对象存储主键',
  `file_name` varchar(255) COLLATE utf8mb4_general_ci NOT NULL DEFAULT '' COMMENT '文件名',
  `original_name` varchar(255) COLLATE utf8mb4_general_ci NOT NULL DEFAULT '' COMMENT '原名',
  `file_suffix` varchar(10) COLLATE utf8mb4_general_ci NOT NULL DEFAULT '' COMMENT '文件后缀名',
  `url` varchar(500) COLLATE utf8mb4_general_ci NOT NULL COMMENT 'URL地址',
  `ext1` text COLLATE utf8mb4_general_ci COMMENT '扩展字段',
  `create_dept` bigint DEFAULT NULL COMMENT '创建部门',
  `create_time` datetime DEFAULT NULL COMMENT '创建时间',
  `create_by` bigint DEFAULT NULL COMMENT '上传人',
  `update_time` datetime DEFAULT NULL COMMENT '更新时间',
  `update_by` bigint DEFAULT NULL COMMENT '更新人',
  `service` varchar(20) COLLATE utf8mb4_general_ci NOT NULL DEFAULT 'minio' COMMENT '服务商',
  PRIMARY KEY (`oss_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='OSS对象存储表';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `sys_oss`
--

LOCK TABLES `sys_oss` WRITE;
/*!40000 ALTER TABLE `sys_oss` DISABLE KEYS */;
/*!40000 ALTER TABLE `sys_oss` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `sys_oss_config`
--

DROP TABLE IF EXISTS `sys_oss_config`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `sys_oss_config` (
  `oss_config_id` bigint NOT NULL COMMENT '主键',
  `config_key` varchar(20) COLLATE utf8mb4_general_ci NOT NULL DEFAULT '' COMMENT '配置key',
  `access_key` varchar(255) COLLATE utf8mb4_general_ci DEFAULT '' COMMENT 'accessKey',
  `secret_key` varchar(255) COLLATE utf8mb4_general_ci DEFAULT '' COMMENT '秘钥',
  `bucket_name` varchar(255) COLLATE utf8mb4_general_ci DEFAULT '' COMMENT '桶名称',
  `prefix` varchar(255) COLLATE utf8mb4_general_ci DEFAULT '' COMMENT '前缀',
  `endpoint` varchar(255) COLLATE utf8mb4_general_ci DEFAULT '' COMMENT '访问站点',
  `domain_url` varchar(255) COLLATE utf8mb4_general_ci DEFAULT '' COMMENT '自定义域名',
  `is_https` char(1) COLLATE utf8mb4_general_ci DEFAULT 'N' COMMENT '是否https（Y=是,N=否）',
  `region` varchar(255) COLLATE utf8mb4_general_ci DEFAULT '' COMMENT '域',
  `access_policy` char(1) COLLATE utf8mb4_general_ci NOT NULL DEFAULT '1' COMMENT '桶权限类型(0=private 1=public 2=custom)',
  `status` char(1) COLLATE utf8mb4_general_ci DEFAULT 'N' COMMENT '是否默认（Y=是,N=否）',
  `ext1` varchar(255) COLLATE utf8mb4_general_ci DEFAULT '' COMMENT '扩展字段',
  `create_dept` bigint DEFAULT NULL COMMENT '创建部门',
  `create_by` bigint DEFAULT NULL COMMENT '创建者',
  `create_time` datetime DEFAULT NULL COMMENT '创建时间',
  `update_by` bigint DEFAULT NULL COMMENT '更新者',
  `update_time` datetime DEFAULT NULL COMMENT '更新时间',
  `remark` varchar(500) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '备注',
  PRIMARY KEY (`oss_config_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='对象存储配置表';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `sys_oss_config`
--

LOCK TABLES `sys_oss_config` WRITE;
/*!40000 ALTER TABLE `sys_oss_config` DISABLE KEYS */;
INSERT INTO `sys_oss_config` VALUES (1761900000000000001,'minio','ruoyi','ruoyi123','ruoyi','','127.0.0.1:9000','','N','','1','Y','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',1761100000000000001,'2026-09-08 11:29:20',NULL),(1761900000000000002,'qiniu','XXXXXXXXXXXXXXX','XXXXXXXXXXXXXXX','ruoyi','','s3-cn-north-1.qiniucs.com','','N','','1','N','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',1761100000000000001,'2026-09-08 11:29:20',NULL),(1761900000000000003,'aliyun','XXXXXXXXXXXXXXX','XXXXXXXXXXXXXXX','ruoyi','','oss-cn-beijing.aliyuncs.com','','N','','1','N','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',1761100000000000001,'2026-09-08 11:29:20',NULL),(1761900000000000004,'qcloud','XXXXXXXXXXXXXXX','XXXXXXXXXXXXXXX','ruoyi-1240000000','','cos.ap-beijing.myqcloud.com','','N','ap-beijing','1','N','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',1761100000000000001,'2026-09-08 11:29:20',NULL),(1761900000000000005,'image','ruoyi','ruoyi123','ruoyi','image','127.0.0.1:9000','','N','','1','N','',1761000000000000103,1761100000000000001,'2026-09-08 11:29:20',1761100000000000001,'2026-09-08 11:29:20',NULL);
/*!40000 ALTER TABLE `sys_oss_config` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `sys_post`
--

DROP TABLE IF EXISTS `sys_post`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `sys_post` (
  `post_id` bigint NOT NULL COMMENT '岗位ID',
  `dept_id` bigint NOT NULL COMMENT '部门id',
  `post_code` varchar(64) COLLATE utf8mb4_general_ci NOT NULL COMMENT '岗位编码',
  `post_category` varchar(100) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '岗位类别编码',
  `post_name` varchar(50) COLLATE utf8mb4_general_ci NOT NULL COMMENT '岗位名称',
  `post_sort` int NOT NULL COMMENT '显示顺序',
  `status` char(1) COLLATE utf8mb4_general_ci NOT NULL COMMENT '状态（0正常 1停用）',
  `del_flag` char(1) COLLATE utf8mb4_general_ci DEFAULT '0' COMMENT '删除标志（0代表存在 1代表删除）',
  `create_dept` bigint DEFAULT NULL COMMENT '创建部门',
  `create_by` bigint DEFAULT NULL COMMENT '创建者',
  `create_time` datetime DEFAULT NULL COMMENT '创建时间',
  `update_by` bigint DEFAULT NULL COMMENT '更新者',
  `update_time` datetime DEFAULT NULL COMMENT '更新时间',
  `remark` varchar(500) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '备注',
  PRIMARY KEY (`post_id`),
  KEY `idx_sys_post_dept_id` (`dept_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='岗位信息表';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `sys_post`
--

LOCK TABLES `sys_post` WRITE;
/*!40000 ALTER TABLE `sys_post` DISABLE KEYS */;
INSERT INTO `sys_post` VALUES (1761200000000000001,1761000000000000103,'ceo',NULL,'董事长',1,'0','0',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761200000000000002,1761000000000000100,'se',NULL,'项目经理',2,'0','0',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761200000000000003,1761000000000000100,'hr',NULL,'人力资源',3,'0','0',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761200000000000004,1761000000000000100,'user',NULL,'普通员工',4,'0','0',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,'');
/*!40000 ALTER TABLE `sys_post` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `sys_role`
--

DROP TABLE IF EXISTS `sys_role`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `sys_role` (
  `role_id` bigint NOT NULL COMMENT '角色ID',
  `role_name` varchar(30) COLLATE utf8mb4_general_ci NOT NULL COMMENT '角色名称',
  `role_key` varchar(100) COLLATE utf8mb4_general_ci NOT NULL COMMENT '角色权限字符串',
  `role_sort` int NOT NULL COMMENT '显示顺序',
  `data_scope` char(1) COLLATE utf8mb4_general_ci DEFAULT '1' COMMENT '数据范围（1：全部数据权限 2：自定数据权限 3：本部门数据权限 4：本部门及以下数据权限 5：仅本人数据权限 6：部门及以下或本人数据权限）',
  `menu_check_strictly` tinyint(1) DEFAULT '1' COMMENT '菜单树选择项是否关联显示',
  `dept_check_strictly` tinyint(1) DEFAULT '1' COMMENT '部门树选择项是否关联显示',
  `status` char(1) COLLATE utf8mb4_general_ci NOT NULL COMMENT '角色状态（0正常 1停用）',
  `del_flag` char(1) COLLATE utf8mb4_general_ci DEFAULT '0' COMMENT '删除标志（0代表存在 1代表删除）',
  `create_dept` bigint DEFAULT NULL COMMENT '创建部门',
  `create_by` bigint DEFAULT NULL COMMENT '创建者',
  `create_time` datetime DEFAULT NULL COMMENT '创建时间',
  `update_by` bigint DEFAULT NULL COMMENT '更新者',
  `update_time` datetime DEFAULT NULL COMMENT '更新时间',
  `remark` varchar(500) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '备注',
  PRIMARY KEY (`role_id`),
  KEY `idx_sys_role_create_dept` (`create_dept`),
  KEY `idx_sys_role_create_by` (`create_by`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='角色信息表';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `sys_role`
--

LOCK TABLES `sys_role` WRITE;
/*!40000 ALTER TABLE `sys_role` DISABLE KEYS */;
INSERT INTO `sys_role` VALUES (1761300000000000001,'超级管理员','superadmin',1,'1',1,1,'0','0',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,'超级管理员'),(1761300000000000003,'本部门及以下','test1',3,'4',1,1,'0','0',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,''),(1761300000000000004,'仅本人','test2',4,'5',1,1,'0','0',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',NULL,NULL,'');
/*!40000 ALTER TABLE `sys_role` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `sys_role_dept`
--

DROP TABLE IF EXISTS `sys_role_dept`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `sys_role_dept` (
  `role_id` bigint NOT NULL COMMENT '角色ID',
  `dept_id` bigint NOT NULL COMMENT '部门ID',
  PRIMARY KEY (`role_id`,`dept_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='角色和部门关联表';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `sys_role_dept`
--

LOCK TABLES `sys_role_dept` WRITE;
/*!40000 ALTER TABLE `sys_role_dept` DISABLE KEYS */;
/*!40000 ALTER TABLE `sys_role_dept` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `sys_role_menu`
--

DROP TABLE IF EXISTS `sys_role_menu`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `sys_role_menu` (
  `role_id` bigint NOT NULL COMMENT '角色ID',
  `menu_id` bigint NOT NULL COMMENT '菜单ID',
  PRIMARY KEY (`role_id`,`menu_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='角色和菜单关联表';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `sys_role_menu`
--

LOCK TABLES `sys_role_menu` WRITE;
/*!40000 ALTER TABLE `sys_role_menu` DISABLE KEYS */;
INSERT INTO `sys_role_menu` VALUES (1761300000000000001,1772000000000000001),(1761300000000000001,1772000000000010101),(1761300000000000001,1772000000000010102),(1761300000000000001,1772000000000010103),(1761300000000000001,1772000000000010104),(1761300000000000001,1772000000000010105),(1761300000000000001,1772000000000011001),(1761300000000000001,1772000000000011002),(1761300000000000001,1772000000000011003),(1761300000000000001,1772000000000011004),(1761300000000000001,1772000000000011005),(1761300000000000001,1772000000000011006),(1761300000000000001,1772000000000011007),(1761300000000000001,1772000000000011008),(1761300000000000001,1772000000000011009),(1761300000000000001,1772000000000011010),(1761300000000000001,1772000000000011011),(1761300000000000001,1772000000000011012),(1761300000000000001,1772000000000011013),(1761300000000000001,1772000000000011014),(1761300000000000001,1772000000000011015),(1761300000000000001,1772000000000011016),(1761300000000000001,1772000000000011017),(1761300000000000001,1772000000000011018),(1761300000000000001,1772000000000011019),(1761300000000000001,1772000000000011020),(1761300000000000001,1772000000000011021),(1761300000000000003,1761400000000000001),(1761300000000000003,1761400000000000005),(1761300000000000003,1761400000000000100),(1761300000000000003,1761400000000000101),(1761300000000000003,1761400000000000102),(1761300000000000003,1761400000000000103),(1761300000000000003,1761400000000000104),(1761300000000000003,1761400000000000105),(1761300000000000003,1761400000000000106),(1761300000000000003,1761400000000000107),(1761300000000000003,1761400000000000108),(1761300000000000003,1761400000000000118),(1761300000000000003,1761400000000000123),(1761300000000000003,1761400000000000130),(1761300000000000003,1761400000000000131),(1761300000000000003,1761400000000000133),(1761300000000000003,1761400000000000500),(1761300000000000003,1761400000000000501),(1761300000000000003,1761400000000001001),(1761300000000000003,1761400000000001002),(1761300000000000003,1761400000000001003),(1761300000000000003,1761400000000001004),(1761300000000000003,1761400000000001005),(1761300000000000003,1761400000000001006),(1761300000000000003,1761400000000001007),(1761300000000000003,1761400000000001008),(1761300000000000003,1761400000000001009),(1761300000000000003,1761400000000001010),(1761300000000000003,1761400000000001011),(1761300000000000003,1761400000000001012),(1761300000000000003,1761400000000001013),(1761300000000000003,1761400000000001014),(1761300000000000003,1761400000000001015),(1761300000000000003,1761400000000001016),(1761300000000000003,1761400000000001017),(1761300000000000003,1761400000000001018),(1761300000000000003,1761400000000001019),(1761300000000000003,1761400000000001020),(1761300000000000003,1761400000000001021),(1761300000000000003,1761400000000001022),(1761300000000000003,1761400000000001023),(1761300000000000003,1761400000000001024),(1761300000000000003,1761400000000001025),(1761300000000000003,1761400000000001026),(1761300000000000003,1761400000000001027),(1761300000000000003,1761400000000001028),(1761300000000000003,1761400000000001029),(1761300000000000003,1761400000000001030),(1761300000000000003,1761400000000001031),(1761300000000000003,1761400000000001032),(1761300000000000003,1761400000000001033),(1761300000000000003,1761400000000001034),(1761300000000000003,1761400000000001035),(1761300000000000003,1761400000000001036),(1761300000000000003,1761400000000001037),(1761300000000000003,1761400000000001038),(1761300000000000003,1761400000000001039),(1761300000000000003,1761400000000001040),(1761300000000000003,1761400000000001041),(1761300000000000003,1761400000000001042),(1761300000000000003,1761400000000001043),(1761300000000000003,1761400000000001044),(1761300000000000003,1761400000000001045),(1761300000000000003,1761400000000001050),(1761300000000000003,1761400000000001061),(1761300000000000003,1761400000000001062),(1761300000000000003,1761400000000001063),(1761300000000000003,1761400000000001064),(1761300000000000003,1761400000000001065),(1761300000000000003,1761400000000001500),(1761300000000000003,1761400000000001501),(1761300000000000003,1761400000000001502),(1761300000000000003,1761400000000001503),(1761300000000000003,1761400000000001504),(1761300000000000003,1761400000000001505),(1761300000000000003,1761400000000001506),(1761300000000000003,1761400000000001507),(1761300000000000003,1761400000000001508),(1761300000000000003,1761400000000001509),(1761300000000000003,1761400000000001510),(1761300000000000003,1761400000000001511),(1761300000000000003,1761400000000001600),(1761300000000000003,1761400000000001601),(1761300000000000003,1761400000000001602),(1761300000000000003,1761400000000001603),(1761300000000000003,1761400000000001620),(1761300000000000003,1761400000000001621),(1761300000000000003,1761400000000001622),(1761300000000000003,1761400000000001623),(1761300000000000003,1761400000000011616),(1761300000000000003,1761400000000011618),(1761300000000000003,1761400000000011619),(1761300000000000003,1761400000000011622),(1761300000000000003,1761400000000011623),(1761300000000000003,1761400000000011629),(1761300000000000003,1761400000000011632),(1761300000000000003,1761400000000011633),(1761300000000000003,1761400000000011638),(1761300000000000003,1761400000000011639),(1761300000000000003,1761400000000011640),(1761300000000000003,1761400000000011641),(1761300000000000003,1761400000000011642),(1761300000000000003,1761400000000011643),(1761300000000000003,1761400000000011701),(1761300000000000003,1772000000000000001),(1761300000000000003,1772000000000011001),(1761300000000000003,1772000000000011002),(1761300000000000003,1772000000000011003),(1761300000000000003,1772000000000011004),(1761300000000000003,1772000000000011005),(1761300000000000003,1772000000000011006),(1761300000000000003,1772000000000011007),(1761300000000000003,1772000000000011008),(1761300000000000003,1772000000000011009),(1761300000000000003,1772000000000011010),(1761300000000000003,1772000000000011011),(1761300000000000003,1772000000000011012),(1761300000000000003,1772000000000011013),(1761300000000000003,1772000000000011014),(1761300000000000003,1772000000000011015),(1761300000000000003,1772000000000011016),(1761300000000000003,1772000000000011017),(1761300000000000004,1761400000000000005),(1761300000000000004,1761400000000001500),(1761300000000000004,1761400000000001501),(1761300000000000004,1761400000000001502),(1761300000000000004,1761400000000001503),(1761300000000000004,1761400000000001504),(1761300000000000004,1761400000000001505),(1761300000000000004,1761400000000001506),(1761300000000000004,1761400000000001507),(1761300000000000004,1761400000000001508),(1761300000000000004,1761400000000001509),(1761300000000000004,1761400000000001510),(1761300000000000004,1761400000000001511);
/*!40000 ALTER TABLE `sys_role_menu` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `sys_social`
--

DROP TABLE IF EXISTS `sys_social`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `sys_social` (
  `id` bigint NOT NULL COMMENT '主键',
  `user_id` bigint NOT NULL COMMENT '用户ID',
  `auth_id` varchar(255) COLLATE utf8mb4_general_ci NOT NULL COMMENT '平台+平台唯一id',
  `source` varchar(255) COLLATE utf8mb4_general_ci NOT NULL COMMENT '用户来源',
  `open_id` varchar(255) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '平台编号唯一id',
  `user_name` varchar(30) COLLATE utf8mb4_general_ci NOT NULL COMMENT '登录账号',
  `nick_name` varchar(30) COLLATE utf8mb4_general_ci DEFAULT '' COMMENT '用户昵称',
  `email` varchar(255) COLLATE utf8mb4_general_ci DEFAULT '' COMMENT '用户邮箱',
  `avatar` varchar(500) COLLATE utf8mb4_general_ci DEFAULT '' COMMENT '头像地址',
  `access_token` varchar(2000) COLLATE utf8mb4_general_ci NOT NULL COMMENT '用户的授权令牌',
  `expire_in` int DEFAULT NULL COMMENT '用户的授权令牌的有效期，部分平台可能没有',
  `refresh_token` varchar(2000) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '刷新令牌，部分平台可能没有',
  `access_code` varchar(255) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '平台的授权信息，部分平台可能没有',
  `union_id` varchar(255) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '用户的 unionid',
  `scope` varchar(255) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '授予的权限，部分平台可能没有',
  `token_type` varchar(255) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '个别平台的授权信息，部分平台可能没有',
  `id_token` varchar(2000) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT 'id token，部分平台可能没有',
  `mac_algorithm` varchar(255) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '小米平台用户的附带属性，部分平台可能没有',
  `mac_key` varchar(255) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '小米平台用户的附带属性，部分平台可能没有',
  `code` varchar(255) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '用户的授权code，部分平台可能没有',
  `oauth_token` varchar(255) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT 'Twitter平台用户的附带属性，部分平台可能没有',
  `oauth_token_secret` varchar(255) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT 'Twitter平台用户的附带属性，部分平台可能没有',
  `create_dept` bigint DEFAULT NULL COMMENT '创建部门',
  `create_by` bigint DEFAULT NULL COMMENT '创建者',
  `create_time` datetime DEFAULT NULL COMMENT '创建时间',
  `update_by` bigint DEFAULT NULL COMMENT '更新者',
  `update_time` datetime DEFAULT NULL COMMENT '更新时间',
  `del_flag` char(1) COLLATE utf8mb4_general_ci DEFAULT '0' COMMENT '删除标志（0代表存在 1代表删除）',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='社会化关系表';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `sys_social`
--

LOCK TABLES `sys_social` WRITE;
/*!40000 ALTER TABLE `sys_social` DISABLE KEYS */;
/*!40000 ALTER TABLE `sys_social` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `sys_user`
--

DROP TABLE IF EXISTS `sys_user`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `sys_user` (
  `user_id` bigint NOT NULL COMMENT '用户ID',
  `dept_id` bigint DEFAULT NULL COMMENT '部门ID',
  `tenant_id` bigint unsigned NOT NULL DEFAULT '1',
  `user_name` varchar(30) COLLATE utf8mb4_general_ci NOT NULL COMMENT '用户账号',
  `nick_name` varchar(30) COLLATE utf8mb4_general_ci NOT NULL COMMENT '用户昵称',
  `user_type` varchar(10) COLLATE utf8mb4_general_ci DEFAULT 'sys_user' COMMENT '用户类型（sys_user系统用户）',
  `email` varchar(50) COLLATE utf8mb4_general_ci DEFAULT '' COMMENT '用户邮箱',
  `phone_number` varchar(11) COLLATE utf8mb4_general_ci DEFAULT '' COMMENT '手机号码',
  `gender` char(1) COLLATE utf8mb4_general_ci DEFAULT '0' COMMENT '用户性别（0男 1女 2未知）',
  `avatar` bigint DEFAULT NULL COMMENT '头像地址',
  `password` varchar(100) COLLATE utf8mb4_general_ci DEFAULT '' COMMENT '密码',
  `status` char(1) COLLATE utf8mb4_general_ci DEFAULT '0' COMMENT '账号状态（0正常 1停用）',
  `del_flag` char(1) COLLATE utf8mb4_general_ci DEFAULT '0' COMMENT '删除标志（0代表存在 1代表删除）',
  `login_ip` varchar(128) COLLATE utf8mb4_general_ci DEFAULT '' COMMENT '最后登录IP',
  `login_date` datetime DEFAULT NULL COMMENT '最后登录时间',
  `create_dept` bigint DEFAULT NULL COMMENT '创建部门',
  `create_by` bigint DEFAULT NULL COMMENT '创建者',
  `create_time` datetime DEFAULT NULL COMMENT '创建时间',
  `update_by` bigint DEFAULT NULL COMMENT '更新者',
  `update_time` datetime DEFAULT NULL COMMENT '更新时间',
  `remark` varchar(500) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '备注',
  PRIMARY KEY (`user_id`),
  KEY `idx_sys_user_dept_id` (`dept_id`),
  KEY `idx_sys_user_create_by` (`create_by`),
  KEY `idx_sys_user_user_name` (`user_name`),
  KEY `idx_sys_user_phone` (`phone_number`),
  KEY `idx_sys_user_tenant` (`tenant_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='用户信息表';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `sys_user`
--

LOCK TABLES `sys_user` WRITE;
/*!40000 ALTER TABLE `sys_user` DISABLE KEYS */;
INSERT INTO `sys_user` VALUES (1761100000000000001,1761000000000000103,1,'admin','疯狂的狮子Li','sys_user','crazyLionLi@163.com','15888888888','1',NULL,'$2a$10$7JB720yubVSZvUI0rEqK/.VqGOZTH.ulu33dHOiBE8ByOhJIrdAu2','0','0','172.26.0.1','2026-10-12 14:54:20',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',-1,'2026-10-11 11:06:10','管理员'),(1761100000000000003,1761000000000000108,1,'test','本部门及以下 密码666666','sys_user','','','0',NULL,'$2a$10$b8yUzN0C71sbz.PhNOCgJe.Tu1yWC3RNrTyjSQ8p1W0.aaUXUJ.Ne','0','0','127.0.0.1','2026-09-08 11:29:19',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',1761100000000000003,'2026-09-08 11:29:19',NULL),(1761100000000000004,1761000000000000102,1,'test1','仅本人 密码666666','sys_user','','','0',NULL,'$2a$10$b8yUzN0C71sbz.PhNOCgJe.Tu1yWC3RNrTyjSQ8p1W0.aaUXUJ.Ne','0','0','127.0.0.1','2026-09-08 11:29:19',1761000000000000103,1761100000000000001,'2026-09-08 11:29:19',1761100000000000004,'2026-09-08 11:29:19',NULL);
/*!40000 ALTER TABLE `sys_user` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `sys_user_post`
--

DROP TABLE IF EXISTS `sys_user_post`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `sys_user_post` (
  `user_id` bigint NOT NULL COMMENT '用户ID',
  `post_id` bigint NOT NULL COMMENT '岗位ID',
  PRIMARY KEY (`user_id`,`post_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='用户与岗位关联表';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `sys_user_post`
--

LOCK TABLES `sys_user_post` WRITE;
/*!40000 ALTER TABLE `sys_user_post` DISABLE KEYS */;
INSERT INTO `sys_user_post` VALUES (1761100000000000001,1761200000000000001);
/*!40000 ALTER TABLE `sys_user_post` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `sys_user_role`
--

DROP TABLE IF EXISTS `sys_user_role`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `sys_user_role` (
  `user_id` bigint NOT NULL COMMENT '用户ID',
  `role_id` bigint NOT NULL COMMENT '角色ID',
  PRIMARY KEY (`user_id`,`role_id`),
  KEY `idx_sys_user_role_rid` (`role_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='用户和角色关联表';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `sys_user_role`
--

LOCK TABLES `sys_user_role` WRITE;
/*!40000 ALTER TABLE `sys_user_role` DISABLE KEYS */;
INSERT INTO `sys_user_role` VALUES (1761100000000000001,1761300000000000001),(1761100000000000003,1761300000000000003),(1761100000000000004,1761300000000000004);
/*!40000 ALTER TABLE `sys_user_role` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `test_demo`
--

DROP TABLE IF EXISTS `test_demo`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `test_demo` (
  `id` bigint NOT NULL COMMENT '主键',
  `dept_id` bigint DEFAULT NULL COMMENT '部门id',
  `user_id` bigint DEFAULT NULL COMMENT '用户id',
  `order_num` int DEFAULT '0' COMMENT '排序号',
  `test_key` varchar(255) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT 'key键',
  `value` varchar(255) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '值',
  `version` int DEFAULT '0' COMMENT '版本',
  `create_dept` bigint DEFAULT NULL COMMENT '创建部门',
  `create_time` datetime DEFAULT NULL COMMENT '创建时间',
  `create_by` bigint DEFAULT NULL COMMENT '创建人',
  `update_time` datetime DEFAULT NULL COMMENT '更新时间',
  `update_by` bigint DEFAULT NULL COMMENT '更新人',
  `del_flag` int DEFAULT '0' COMMENT '删除标志',
  PRIMARY KEY (`id`) USING BTREE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='测试单表';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `test_demo`
--

LOCK TABLES `test_demo` WRITE;
/*!40000 ALTER TABLE `test_demo` DISABLE KEYS */;
INSERT INTO `test_demo` VALUES (1762100000000000001,1761000000000000102,1761100000000000004,1,'测试数据权限','测试',0,1761000000000000103,'2026-09-08 11:29:20',1761100000000000001,NULL,NULL,0),(1762100000000000002,1761000000000000102,1761100000000000003,2,'子节点1','111',0,1761000000000000103,'2026-09-08 11:29:20',1761100000000000001,NULL,NULL,0),(1762100000000000003,1761000000000000102,1761100000000000003,3,'子节点2','222',0,1761000000000000103,'2026-09-08 11:29:20',1761100000000000001,NULL,NULL,0),(1762100000000000004,1761000000000000108,1761100000000000004,4,'测试数据','demo',0,1761000000000000103,'2026-09-08 11:29:20',1761100000000000001,NULL,NULL,0),(1762100000000000005,1761000000000000108,1761100000000000003,13,'子节点11','1111',0,1761000000000000103,'2026-09-08 11:29:20',1761100000000000001,NULL,NULL,0),(1762100000000000006,1761000000000000108,1761100000000000003,12,'子节点22','2222',0,1761000000000000103,'2026-09-08 11:29:20',1761100000000000001,NULL,NULL,0),(1762100000000000007,1761000000000000108,1761100000000000003,11,'子节点33','3333',0,1761000000000000103,'2026-09-08 11:29:20',1761100000000000001,NULL,NULL,0),(1762100000000000008,1761000000000000108,1761100000000000003,10,'子节点44','4444',0,1761000000000000103,'2026-09-08 11:29:20',1761100000000000001,NULL,NULL,0),(1762100000000000009,1761000000000000108,1761100000000000003,9,'子节点55','5555',0,1761000000000000103,'2026-09-08 11:29:20',1761100000000000001,NULL,NULL,0),(1762100000000000010,1761000000000000108,1761100000000000003,8,'子节点66','6666',0,1761000000000000103,'2026-09-08 11:29:20',1761100000000000001,NULL,NULL,0),(1762100000000000011,1761000000000000108,1761100000000000003,7,'子节点77','7777',0,1761000000000000103,'2026-09-08 11:29:20',1761100000000000001,NULL,NULL,0),(1762100000000000012,1761000000000000108,1761100000000000003,6,'子节点88','8888',0,1761000000000000103,'2026-09-08 11:29:20',1761100000000000001,NULL,NULL,0),(1762100000000000013,1761000000000000108,1761100000000000003,5,'子节点99','9999',0,1761000000000000103,'2026-09-08 11:29:20',1761100000000000001,NULL,NULL,0);
/*!40000 ALTER TABLE `test_demo` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `test_leave`
--

DROP TABLE IF EXISTS `test_leave`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `test_leave` (
  `id` bigint NOT NULL COMMENT 'id',
  `apply_code` varchar(50) COLLATE utf8mb4_general_ci NOT NULL COMMENT '申请编号',
  `leave_type` varchar(255) COLLATE utf8mb4_general_ci NOT NULL COMMENT '请假类型',
  `start_date` datetime NOT NULL COMMENT '开始时间',
  `end_date` datetime NOT NULL COMMENT '结束时间',
  `leave_days` int NOT NULL COMMENT '请假天数',
  `remark` varchar(255) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '请假原因',
  `status` varchar(255) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '状态',
  `create_dept` bigint DEFAULT NULL COMMENT '创建部门',
  `create_by` bigint DEFAULT NULL COMMENT '创建者',
  `create_time` datetime DEFAULT NULL COMMENT '创建时间',
  `update_by` bigint DEFAULT NULL COMMENT '更新者',
  `update_time` datetime DEFAULT NULL COMMENT '更新时间',
  PRIMARY KEY (`id`) USING BTREE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='请假申请表';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `test_leave`
--

LOCK TABLES `test_leave` WRITE;
/*!40000 ALTER TABLE `test_leave` DISABLE KEYS */;
/*!40000 ALTER TABLE `test_leave` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `test_tree`
--

DROP TABLE IF EXISTS `test_tree`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `test_tree` (
  `id` bigint NOT NULL COMMENT '主键',
  `parent_id` bigint DEFAULT '0' COMMENT '父id',
  `dept_id` bigint DEFAULT NULL COMMENT '部门id',
  `user_id` bigint DEFAULT NULL COMMENT '用户id',
  `tree_name` varchar(255) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '值',
  `version` int DEFAULT '0' COMMENT '版本',
  `create_dept` bigint DEFAULT NULL COMMENT '创建部门',
  `create_time` datetime DEFAULT NULL COMMENT '创建时间',
  `create_by` bigint DEFAULT NULL COMMENT '创建人',
  `update_time` datetime DEFAULT NULL COMMENT '更新时间',
  `update_by` bigint DEFAULT NULL COMMENT '更新人',
  `del_flag` int DEFAULT '0' COMMENT '删除标志',
  PRIMARY KEY (`id`) USING BTREE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='测试树表';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `test_tree`
--

LOCK TABLES `test_tree` WRITE;
/*!40000 ALTER TABLE `test_tree` DISABLE KEYS */;
INSERT INTO `test_tree` VALUES (1762200000000000001,0,1761000000000000102,1761100000000000004,'测试数据权限',0,1761000000000000103,'2026-09-08 11:29:20',1761100000000000001,NULL,NULL,0),(1762200000000000002,1762200000000000001,1761000000000000102,1761100000000000003,'子节点1',0,1761000000000000103,'2026-09-08 11:29:20',1761100000000000001,NULL,NULL,0),(1762200000000000003,1762200000000000002,1761000000000000102,1761100000000000003,'子节点2',0,1761000000000000103,'2026-09-08 11:29:20',1761100000000000001,NULL,NULL,0),(1762200000000000004,0,1761000000000000108,1761100000000000004,'测试树1',0,1761000000000000103,'2026-09-08 11:29:20',1761100000000000001,NULL,NULL,0),(1762200000000000005,1762200000000000004,1761000000000000108,1761100000000000003,'子节点11',0,1761000000000000103,'2026-09-08 11:29:20',1761100000000000001,NULL,NULL,0),(1762200000000000006,1762200000000000004,1761000000000000108,1761100000000000003,'子节点22',0,1761000000000000103,'2026-09-08 11:29:20',1761100000000000001,NULL,NULL,0),(1762200000000000007,1762200000000000004,1761000000000000108,1761100000000000003,'子节点33',0,1761000000000000103,'2026-09-08 11:29:20',1761100000000000001,NULL,NULL,0),(1762200000000000008,1762200000000000005,1761000000000000108,1761100000000000003,'子节点44',0,1761000000000000103,'2026-09-08 11:29:20',1761100000000000001,NULL,NULL,0),(1762200000000000009,1762200000000000006,1761000000000000108,1761100000000000003,'子节点55',0,1761000000000000103,'2026-09-08 11:29:20',1761100000000000001,NULL,NULL,0),(1762200000000000010,1762200000000000007,1761000000000000108,1761100000000000003,'子节点66',0,1761000000000000103,'2026-09-08 11:29:20',1761100000000000001,NULL,NULL,0),(1762200000000000011,1762200000000000007,1761000000000000108,1761100000000000003,'子节点77',0,1761000000000000103,'2026-09-08 11:29:20',1761100000000000001,NULL,NULL,0),(1762200000000000012,1762200000000000010,1761000000000000108,1761100000000000003,'子节点88',0,1761000000000000103,'2026-09-08 11:29:20',1761100000000000001,NULL,NULL,0),(1762200000000000013,1762200000000000010,1761000000000000108,1761100000000000003,'子节点99',0,1761000000000000103,'2026-09-08 11:29:20',1761100000000000001,NULL,NULL,0);
/*!40000 ALTER TABLE `test_tree` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `transfer_chunk`
--

DROP TABLE IF EXISTS `transfer_chunk`;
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
  KEY `idx_transfer_chunk_tenant` (`tenant_id`),
  CONSTRAINT `fk_tc_device` FOREIGN KEY (`device_id`) REFERENCES `device` (`id`),
  CONSTRAINT `fk_tc_mission` FOREIGN KEY (`task_id`) REFERENCES `mission` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='传输分片';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `transfer_chunk`
--

LOCK TABLES `transfer_chunk` WRITE;
/*!40000 ALTER TABLE `transfer_chunk` DISABLE KEYS */;
/*!40000 ALTER TABLE `transfer_chunk` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `transfer_job`
--

DROP TABLE IF EXISTS `transfer_job`;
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
  KEY `idx_transfer_job_tenant` (`tenant_id`),
  CONSTRAINT `fk_tj_device` FOREIGN KEY (`device_id`) REFERENCES `device` (`id`),
  CONSTRAINT `fk_tj_mission` FOREIGN KEY (`mission_id`) REFERENCES `mission` (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=4306 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='ä¼ è¾“ä»»åŠ¡æ‰¹æ¬¡';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `transfer_job`
--

LOCK TABLES `transfer_job` WRITE;
/*!40000 ALTER TABLE `transfer_job` DISABLE KEYS */;
INSERT INTO `transfer_job` VALUES (4301,1,'T-001',503,1004,'resume',200,134,524288000,351452160,67,'transferring',NULL,'2026-09-10 20:31:42.000',NULL,'2026-09-10 20:31:42.000'),(4302,1,'T-002',507,1001,'offline',180,0,473201664,0,0,'waiting','离线设备缓存未建立',NULL,NULL,'2026-09-09 22:31:42.000');
/*!40000 ALTER TABLE `transfer_job` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Dumping routines for database 'ry-vue'
--
/*!40103 SET TIME_ZONE=@OLD_TIME_ZONE */;

/*!40101 SET SQL_MODE=@OLD_SQL_MODE */;
/*!40014 SET FOREIGN_KEY_CHECKS=@OLD_FOREIGN_KEY_CHECKS */;
/*!40014 SET UNIQUE_CHECKS=@OLD_UNIQUE_CHECKS */;
/*!40101 SET CHARACTER_SET_CLIENT=@OLD_CHARACTER_SET_CLIENT */;
/*!40101 SET CHARACTER_SET_RESULTS=@OLD_CHARACTER_SET_RESULTS */;
/*!40101 SET COLLATION_CONNECTION=@OLD_COLLATION_CONNECTION */;
/*!40111 SET SQL_NOTES=@OLD_SQL_NOTES */;

-- Dump completed on 2026-10-13 18:16:21
