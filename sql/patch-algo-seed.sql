-- 地磁算法域种子数据（幂等：先清后插）
-- 覆盖 algo_library / algo_task / algo_task_shard / py_worker / quality_report
-- 使用 --default-character-set=utf8mb4 导入以保证中文

SET NAMES utf8mb4;

/* ---------- 算法库 ---------- */
DELETE FROM `algo_library`;
INSERT INTO `algo_library` (`id`,`tenant_id`,`code`,`name`,`module`,`version`,`status`,`lang`,`description`) VALUES
 (1,1,'MAG-DENOISE','磁噪声抑制','preprocess','v2.1.0','ACTIVE','python','基于小波与自适应滤波的磁测数据去噪'),
 (2,1,'MAG-DRIFT','磁漂移校正','preprocess','v2.0.3','ACTIVE','python','长时漂移趋势拟合与补偿'),
 (3,1,'MAG-COMP','三分量补偿','compensate','v1.8.2','ACTIVE','python','载体磁干扰三分量软铁/硬铁补偿'),
 (4,1,'MAG-GRID','网格化插值','grid','v3.2.0','ACTIVE','python','克里金/最小曲率网格化与成图'),
 (5,1,'MAG-RTP','化极处理','transform','v1.5.0','ACTIVE','python','磁异常化极与延拓'),
 (6,1,'MAG-QC','磁图质检','quality','v2.4.1','ACTIVE','python','点云质量、坏点率与残差评估'),
 (7,1,'NAV-FUSION','组合导航融合','fusion','v1.9.0','ACTIVE','cpp','GNSS/INS/磁组合导航数据融合');

/* ---------- 算法任务 ---------- */
DELETE FROM `algo_task`;
INSERT INTO `algo_task` (`id`,`tenant_id`,`task_type`,`prod_job_id`,`mission_id`,`priority`,`status`,`progress`,`shard_total`,`shard_done`,`result_key`,`retry_count`,`error_msg`,`created_by`,`created_at`,`updated_at`) VALUES
 (1,1,'MAG-DRIFT',3102,1001,3,'SUCCEEDED',100,8,8,'mag/algo/drift/MAP-2026-0312.json',0,NULL,'admin','2026-09-08 21:55:23','2026-09-08 22:10:11'),
 (2,1,'MAG-DENOISE',3106,1002,3,'RUNNING',45,12,5,'mag/algo/denoise/MAP-2026-0313.partial',0,NULL,'zhaoalgo','2026-09-10 17:31:42','2026-09-10 22:01:42'),
 (3,1,'MAG-COMP',3106,1002,2,'RETRYING',30,6,2,NULL,2,'分片 shard-03 内存超限已重试','zhaoalgo','2026-09-10 18:05:00','2026-09-10 22:05:00'),
 (4,1,'MAG-GRID',3104,1003,3,'PENDING',0,10,0,NULL,0,NULL,'admin','2026-09-10 20:31:42','2026-09-10 20:31:42'),
 (5,1,'MAG-QC',3102,1001,4,'SUCCEEDED',100,4,4,'mag/qc/MAP-2026-0312.json',0,NULL,'lishen','2026-09-09 09:15:00','2026-09-09 09:40:22'),
 (6,1,'MAG-RTP',3103,1001,3,'FAILED',60,8,4,NULL,1,'输入磁图分辨率不足，化极失败','zhaoalgo','2026-09-06 14:20:00','2026-09-06 15:02:31');

/* ---------- 任务分片 ---------- */
DELETE FROM `algo_task_shard`;
INSERT INTO `algo_task_shard` (`tenant_id`,`task_id`,`shard_key`,`status`,`input_path`,`output_path`,`retry_count`) VALUES
 (1,1,'shard-01','DONE','mag/raw/MAP-2026-0312/01.bin','mag/algo/drift/01.json',0),
 (1,1,'shard-02','DONE','mag/raw/MAP-2026-0312/02.bin','mag/algo/drift/02.json',0),
 (1,2,'shard-01','DONE','mag/raw/MAP-2026-0313/01.bin','mag/algo/denoise/01.json',0),
 (1,2,'shard-02','DONE','mag/raw/MAP-2026-0313/02.bin','mag/algo/denoise/02.json',0),
 (1,2,'shard-03','RUNNING','mag/raw/MAP-2026-0313/03.bin',NULL,0),
 (1,2,'shard-04','PENDING','mag/raw/MAP-2026-0313/04.bin',NULL,0),
 (1,3,'shard-01','DONE','mag/raw/MAP-2026-0313/01.bin','mag/algo/comp/01.json',0),
 (1,3,'shard-02','DONE','mag/raw/MAP-2026-0313/02.bin','mag/algo/comp/02.json',0),
 (1,3,'shard-03','RETRYING','mag/raw/MAP-2026-0313/03.bin',NULL,2),
 (1,5,'shard-01','DONE','mag/algo/grid/MAP-2026-0312.grd','mag/qc/01.json',0);

/* ---------- Python Worker ---------- */
DELETE FROM `py_worker`;
INSERT INTO `py_worker` (`tenant_id`,`worker_code`,`host`,`cpu_pct`,`mem_pct`,`gpu_pct`,`task_count`,`status`,`last_heartbeat`) VALUES
 (1,'worker-01','10.0.2.11:9100',42.5,58.0,NULL,2,'busy','2026-10-11 16:40:00'),
 (1,'worker-02','10.0.2.12:9100',18.0,33.5,NULL,1,'busy','2026-10-11 16:40:02'),
 (1,'worker-03','10.0.2.13:9100',3.0,21.0,NULL,0,'idle','2026-10-11 16:39:50'),
 (1,'worker-gpu-01','10.0.2.21:9100',67.0,72.5,88.0,3,'busy','2026-10-11 16:40:05'),
 (1,'worker-gpu-02','10.0.2.22:9100',0.5,12.0,0.0,0,'idle','2026-10-11 16:38:10');

/* ---------- 质量报告 ---------- */
DELETE FROM `quality_report`;
INSERT INTO `quality_report` (`tenant_id`,`algo_task_id`,`prod_job_id`,`score`,`bad_point_rate`,`rmse`,`max_residual`,`drift_fit`,`gate`,`reviewer`,`reviewed_at`,`metrics`) VALUES
 (1,1,3102,92.5,0.0125,3.42,11.80,'PASS','PASS','lishen','2026-09-09 09:40:22','{"points":184320,"coverage":0.962,"noiseNt":1.8}'),
 (1,3,3106,71.0,0.0680,8.90,32.40,'PENDING','PENDING',NULL,NULL,'{"points":92160,"coverage":0.741,"noiseNt":4.2}'),
 (1,5,3102,88.0,0.0210,4.75,15.20,'PASS','PASS','lishen','2026-09-09 09:45:00','{"points":184320,"coverage":0.941,"noiseNt":2.1}'),
 (1,6,3103,54.5,0.1420,15.60,58.90,'FAIL','REJECTED','lishen','2026-09-06 15:20:00','{"points":65536,"coverage":0.512,"noiseNt":9.4}');
