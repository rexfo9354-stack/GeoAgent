-- 修复业务表/字段 COMMENT 中文乱码（schema 导入时 charset 错误导致）
SET NAMES utf8mb4;
USE ry-vue;

ALTER TABLE project COMMENT='项目';
ALTER TABLE spatial_object COMMENT='空间对象（7类）';
ALTER TABLE spatial_object_audit COMMENT='空间对象审计';
ALTER TABLE device COMMENT='终端设备 SM-2(8态)';
ALTER TABLE device_cert COMMENT='设备证书';
ALTER TABLE device_param COMMENT='设备参数';
ALTER TABLE device_version COMMENT='设备版本';
ALTER TABLE ota_task COMMENT='OTA任务';
ALTER TABLE mission COMMENT='飞行任务 SM-1(14态)';
ALTER TABLE mission_review COMMENT='任务审核记录';
ALTER TABLE mission_event COMMENT='任务事件';
ALTER TABLE mission_device COMMENT='任务终端绑定';
ALTER TABLE transfer_chunk COMMENT='传输分片';
ALTER TABLE mag_raw COMMENT='地磁原始数据';
ALTER TABLE imu_gnss COMMENT='IMU/GNSS';
ALTER TABLE image_meta COMMENT='视觉图像元数据';
ALTER TABLE nav_result COMMENT='导航结果';
ALTER TABLE mag_map_product COMMENT='磁图产品 SM-3(7态)';
ALTER TABLE prod_job COMMENT='生产任务 SM-4(8态)';
ALTER TABLE prod_node COMMENT='算力节点';
ALTER TABLE algo_task COMMENT='算法任务';
ALTER TABLE algo_task_shard COMMENT='算法分片';
ALTER TABLE alarm COMMENT='告警';
ALTER TABLE audit_log COMMENT='操作审计(哈希链)';
ALTER TABLE data_source COMMENT='数据源台账';

ALTER TABLE mission MODIFY COLUMN params_snapshot JSON NULL COMMENT '三类任务特有参数+审核冻结快照';
ALTER TABLE mission MODIFY COLUMN backfill_ratio DECIMAL(5,2) NULL COMMENT '回传比例%';
ALTER TABLE nav_result MODIFY COLUMN protection_level DOUBLE NULL COMMENT 'PL 保护级(米)';
ALTER TABLE spatial_object MODIFY COLUMN altitude_min DECIMAL(10,2) NULL COMMENT '米';
ALTER TABLE spatial_object MODIFY COLUMN attrs JSON NOT NULL DEFAULT (JSON_OBJECT()) COMMENT '类型特有属性';
