-- =====================================================================
-- 地磁导航综合管理平台 · 业务 Schema（MySQL 8.x）
-- 库: ry-vue  字符集 utf8mb4 | 幂等（IF NOT EXISTS）
-- 说明: 几何数据暂用 JSON 存 GeoJSON，便于 RuoYi(MyBatis-Plus) 通用读写；
--       后续迁移 PostgreSQL+PostGIS 时改为 geometry 类型即可。
-- =====================================================================

USE ry-vue;

-- 1. 项目（全局数据隔离边界）
CREATE TABLE IF NOT EXISTS project (
  id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  name          VARCHAR(128)    NOT NULL,
  code          VARCHAR(64)     NOT NULL,
  region_geom   JSON            NULL COMMENT 'GeoJSON Polygon',
  owner         VARCHAR(64)     NULL,
  status        VARCHAR(16)     NOT NULL DEFAULT 'active',
  remark        VARCHAR(255)    NULL,
  created_by    VARCHAR(64)     NULL,
  created_at    DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at    DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_project_code (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='项目';

-- 2. 空间对象（7 类统一主表）
CREATE TABLE IF NOT EXISTS spatial_object (
  id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  obj_type      VARCHAR(32)     NOT NULL,
  project_id    BIGINT UNSIGNED NOT NULL,
  name          VARCHAR(128)    NOT NULL,
  code          VARCHAR(64)     NULL,
  description   TEXT            NULL,
  geometry      JSON            NULL COMMENT 'GeoJSON Geometry(4326)',
  altitude_min  DECIMAL(10,2)   NULL COMMENT '米',
  altitude_max  DECIMAL(10,2)   NULL,
  attrs         JSON            NOT NULL DEFAULT (JSON_OBJECT()) COMMENT '类型特有属性',
  status        VARCHAR(16)     NOT NULL DEFAULT 'active',
  version       INT             NOT NULL DEFAULT 1,
  valid_from    DATETIME(3)     NULL,
  valid_to      DATETIME(3)     NULL,
  created_by    VARCHAR(64)     NULL,
  updated_by    VARCHAR(64)     NULL,
  created_at    DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at    DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  KEY idx_so_type (obj_type),
  KEY idx_so_project (project_id),
  KEY idx_so_status (status),
  UNIQUE KEY uk_so_code (project_id, obj_type, code),
  CONSTRAINT fk_so_project FOREIGN KEY (project_id) REFERENCES project (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='空间对象（7类）';

-- 3. 空间对象审计（版本/操作留痕）
CREATE TABLE IF NOT EXISTS spatial_object_audit (
  id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  obj_id        BIGINT UNSIGNED NOT NULL,
  obj_type      VARCHAR(32)     NOT NULL,
  action        VARCHAR(16)     NOT NULL COMMENT 'create/update/delete/import/restore',
  version       INT             NOT NULL DEFAULT 1,
  old_snapshot  JSON            NULL,
  new_snapshot  JSON            NULL,
  operator      VARCHAR(64)     NULL,
  created_at    DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  KEY idx_soa_obj (obj_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='空间对象审计';

-- 4. 终端设备台账 SM-2(8态)
CREATE TABLE IF NOT EXISTS device (
  id              BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  sn              VARCHAR(64)     NOT NULL,
  model           VARCHAR(64)     NULL,
  hardware_version VARCHAR(32)    NULL,
  fw_version      VARCHAR(32)     NULL,
  map_version     VARCHAR(32)     NULL,
  capabilities    JSON            NULL COMMENT '{sensors[],protocols[],max_alt,payload}',
  cert_sn         VARCHAR(128)    NULL,
  online_status   VARCHAR(16)     NOT NULL DEFAULT 'REGISTERED',
  battery         DECIMAL(5,1)    NULL,
  signal_quality  TINYINT         NULL,
  last_seen       DATETIME(3)     NULL,
  params          JSON            NULL,
  status          VARCHAR(16)     NOT NULL DEFAULT 'active' COMMENT 'active/retired',
  created_at      DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at      DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_device_sn (sn),
  KEY idx_device_online (online_status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='终端设备 SM-2(8态)';

-- 5. 设备证书
CREATE TABLE IF NOT EXISTS device_cert (
  id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  device_id     BIGINT UNSIGNED NOT NULL,
  cert_sn       VARCHAR(128)    NOT NULL,
  cert_pem      TEXT            NULL,
  not_before    DATETIME(3)     NULL,
  not_after     DATETIME(3)     NULL,
  status        VARCHAR(16)     NOT NULL DEFAULT 'valid' COMMENT 'valid/revoked/expired',
  revoked_at    DATETIME(3)     NULL,
  revoked_reason VARCHAR(64)    NULL,
  created_at    DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_cert_sn (cert_sn),
  KEY idx_cert_dev_status (device_id, status),
  CONSTRAINT fk_cert_device FOREIGN KEY (device_id) REFERENCES device (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='设备证书';

-- 6. 设备参数下发
CREATE TABLE IF NOT EXISTS device_param (
  id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  device_id     BIGINT UNSIGNED NOT NULL,
  template_type VARCHAR(16)     NOT NULL COMMENT 'collect/comm/security',
  params        JSON            NULL,
  param_version VARCHAR(32)     NULL,
  status        VARCHAR(16)     NOT NULL DEFAULT 'sent' COMMENT 'sent/applied/readback_mismatch',
  sent_at       DATETIME(3)     NULL,
  applied_at    DATETIME(3)     NULL,
  PRIMARY KEY (id),
  CONSTRAINT fk_dp_device FOREIGN KEY (device_id) REFERENCES device (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='设备参数';

-- 7. 设备版本台账
CREATE TABLE IF NOT EXISTS device_version (
  id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  device_id   BIGINT UNSIGNED NOT NULL,
  component   VARCHAR(16)     NOT NULL COMMENT 'map/software',
  version     VARCHAR(32)     NOT NULL,
  status      VARCHAR(16)     NOT NULL DEFAULT 'active' COMMENT 'active/rolling/failed',
  sign        VARCHAR(512)    NULL,
  checksum    VARCHAR(64)     NULL,
  deploy_time DATETIME(3)     NULL,
  source      VARCHAR(32)     NULL COMMENT 'initial/ota/rollback',
  PRIMARY KEY (id),
  UNIQUE KEY uk_dv_dev_comp (device_id, component, version),
  CONSTRAINT fk_dv_device FOREIGN KEY (device_id) REFERENCES device (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='设备版本';

-- 8. OTA 任务
CREATE TABLE IF NOT EXISTS ota_task (
  id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  device_id     BIGINT UNSIGNED NOT NULL,
  package_type  VARCHAR(16)     NULL,
  target_version VARCHAR(32)    NULL,
  strategy      VARCHAR(16)     NULL COMMENT 'full/gray',
  status        VARCHAR(16)     NULL,
  result_msg    TEXT            NULL,
  created_at    DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  CONSTRAINT fk_ota_device FOREIGN KEY (device_id) REFERENCES device (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='OTA任务';

-- 9. 任务（mapping/recheck/gnss_denied_nav/calibration）SM-1 14态
CREATE TABLE IF NOT EXISTS mission (
  id                BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  mission_type      VARCHAR(24)     NOT NULL,
  name              VARCHAR(128)    NOT NULL,
  code              VARCHAR(64)     NOT NULL,
  project_id        BIGINT UNSIGNED NOT NULL,
  region            JSON            NULL COMMENT 'GeoJSON Polygon',
  route             JSON            NULL COMMENT 'GeoJSON LineString',
  height_layer      VARCHAR(32)     NULL,
  priority          VARCHAR(16)     NOT NULL DEFAULT 'normal' COMMENT 'high/normal/low',
  params_snapshot   JSON            NULL COMMENT '三类任务特有参数+审核冻结快照',
  status            VARCHAR(32)     NOT NULL DEFAULT 'DRAFT',
  version           INT             NOT NULL DEFAULT 1,
  reviewer          VARCHAR(64)     NULL,
  reviewer_comment  TEXT            NULL,
  review_time       DATETIME(3)     NULL,
  publish_time      DATETIME(3)     NULL,
  progress          INT             NOT NULL DEFAULT 0 COMMENT '0-100',
  backfill_ratio    DECIMAL(5,2)    NULL COMMENT '回传比例%',
  created_by        VARCHAR(64)     NULL,
  created_at        DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at        DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_mission_code (code),
  KEY idx_mission_type_status (mission_type, status),
  KEY idx_mission_project (project_id),
  KEY idx_mission_created (created_at),
  CONSTRAINT fk_mission_project FOREIGN KEY (project_id) REFERENCES project (id),
  CONSTRAINT chk_mission_type CHECK (mission_type IN ('mapping','recheck','gnss_denied_nav','calibration'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='飞行任务 SM-1(14态)';

-- 10. 任务审核记录
CREATE TABLE IF NOT EXISTS mission_review (
  id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  mission_id  BIGINT UNSIGNED NOT NULL,
  action      VARCHAR(16)     NOT NULL COMMENT 'submit/approve/reject/publish',
  operator    VARCHAR(64)     NULL,
  comment     TEXT            NULL,
  created_at  DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  KEY idx_mr_mission (mission_id),
  CONSTRAINT fk_mr_mission FOREIGN KEY (mission_id) REFERENCES mission (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='任务审核记录';

-- 11. 任务事件溯源
CREATE TABLE IF NOT EXISTS mission_event (
  id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  mission_id  BIGINT UNSIGNED NOT NULL,
  event_type  VARCHAR(32)     NOT NULL,
  payload     JSON            NULL,
  operator    VARCHAR(64)     NULL,
  created_at  DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  KEY idx_me_mission_time (mission_id, created_at),
  CONSTRAINT fk_me_mission FOREIGN KEY (mission_id) REFERENCES mission (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='任务事件';

-- 12. 任务-终端绑定
CREATE TABLE IF NOT EXISTS mission_device (
  mission_id  BIGINT UNSIGNED NOT NULL,
  device_id   BIGINT UNSIGNED NOT NULL,
  role        VARCHAR(16)     NOT NULL DEFAULT 'single' COMMENT 'leader/member/single',
  status      VARCHAR(16)     NOT NULL DEFAULT 'bound' COMMENT 'bound/executing/finished/released',
  bind_time   DATETIME(3)     NULL,
  PRIMARY KEY (mission_id, device_id),
  CONSTRAINT fk_md_mission FOREIGN KEY (mission_id) REFERENCES mission (id),
  CONSTRAINT fk_md_device  FOREIGN KEY (device_id)  REFERENCES device (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='任务终端绑定';

-- 13. 传输分片（断点续传）
CREATE TABLE IF NOT EXISTS transfer_chunk (
  id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  device_id     BIGINT UNSIGNED NOT NULL,
  task_id       BIGINT UNSIGNED NULL,
  chunk_no      INT             NOT NULL,
  offset_bytes  BIGINT          NOT NULL DEFAULT 0,
  size_bytes    BIGINT          NOT NULL DEFAULT 0,
  checksum      VARCHAR(64)     NULL COMMENT 'SHA256',
  status        VARCHAR(16)     NOT NULL DEFAULT 'pending' COMMENT 'pending/confirmed/failed',
  created_at    DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  KEY idx_tc_dev_task (device_id, task_id, chunk_no),
  CONSTRAINT fk_tc_device FOREIGN KEY (device_id) REFERENCES device (id),
  CONSTRAINT fk_tc_mission FOREIGN KEY (task_id) REFERENCES mission (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='传输分片';

-- 14. 地磁原始数据（高采样时序，MySQL 暂存，后续迁 TDengine）
CREATE TABLE IF NOT EXISTS mag_raw (
  id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  device_id   BIGINT UNSIGNED NOT NULL,
  task_id     BIGINT UNSIGNED NULL,
  ts          DATETIME(3)     NOT NULL,
  mag_x       DOUBLE          NULL,
  mag_y       DOUBLE          NULL,
  mag_z       DOUBLE          NULL,
  lat         DOUBLE          NULL,
  lon         DOUBLE          NULL,
  alt         DOUBLE          NULL,
  quality     TINYINT         NULL,
  PRIMARY KEY (id),
  KEY idx_mr_dev_time (device_id, ts),
  KEY idx_mr_task_time (task_id, ts),
  CONSTRAINT fk_mr_device FOREIGN KEY (device_id) REFERENCES device (id),
  CONSTRAINT fk_mraw_mission FOREIGN KEY (task_id) REFERENCES mission (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='地磁原始数据';

-- 15. IMU/GNSS 数据
CREATE TABLE IF NOT EXISTS imu_gnss (
  id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  device_id   BIGINT UNSIGNED NOT NULL,
  task_id     BIGINT UNSIGNED NULL,
  ts          DATETIME(3)     NOT NULL,
  accel_x     DOUBLE          NULL, accel_y DOUBLE NULL, accel_z DOUBLE NULL,
  gyro_x      DOUBLE          NULL, gyro_y DOUBLE NULL, gyro_z DOUBLE NULL,
  gnss_lat    DOUBLE          NULL, gnss_lon DOUBLE NULL, gnss_alt DOUBLE NULL,
  gnss_fix    TINYINT         NULL,
  heading     DOUBLE          NULL,
  PRIMARY KEY (id),
  KEY idx_ig_dev_time (device_id, ts),
  KEY idx_ig_task_time (task_id, ts),
  CONSTRAINT fk_ig_device FOREIGN KEY (device_id) REFERENCES device (id),
  CONSTRAINT fk_ig_mission FOREIGN KEY (task_id) REFERENCES mission (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='IMU/GNSS';

-- 16. 视觉图像元数据（文件在 MinIO）
CREATE TABLE IF NOT EXISTS image_meta (
  id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  object_key  VARCHAR(512)    NOT NULL,
  thumb_key   VARCHAR(512)    NULL,
  device_id   BIGINT UNSIGNED NOT NULL,
  task_id     BIGINT UNSIGNED NULL,
  ts          DATETIME(3)     NULL,
  geo         JSON            NULL COMMENT 'GeoJSON Point',
  file_sha256 VARCHAR(64)     NULL,
  file_size   BIGINT          NULL,
  PRIMARY KEY (id),
  KEY idx_im_task_time (task_id, ts),
  CONSTRAINT fk_im_device FOREIGN KEY (device_id) REFERENCES device (id),
  CONSTRAINT fk_im_mission FOREIGN KEY (task_id) REFERENCES mission (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='视觉图像元数据';

-- 17. 导航结果
CREATE TABLE IF NOT EXISTS nav_result (
  id               BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  task_id          BIGINT UNSIGNED NOT NULL,
  device_id        BIGINT UNSIGNED NOT NULL,
  ts               DATETIME(3)     NOT NULL,
  lat              DOUBLE          NULL,
  lon              DOUBLE          NULL,
  altitude         DOUBLE          NULL,
  heading          DOUBLE          NULL,
  protection_level DOUBLE          NULL COMMENT 'PL 保护级(米)',
  confidence       DOUBLE          NULL,
  nav_state        VARCHAR(16)     NULL,
  fusion_mode      VARCHAR(20)     NULL,
  PRIMARY KEY (id),
  KEY idx_nr_task_time (task_id, ts),
  CONSTRAINT fk_nr_mission FOREIGN KEY (task_id) REFERENCES mission (id),
  CONSTRAINT fk_nr_device FOREIGN KEY (device_id) REFERENCES device (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='导航结果';

-- 18. 磁图产品 SM-3(7态)
CREATE TABLE IF NOT EXISTS mag_map_product (
  id               BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  map_code         VARCHAR(64)     NOT NULL,
  name             VARCHAR(128)    NULL,
  project_id       BIGINT UNSIGNED NOT NULL,
  version          VARCHAR(32)     NOT NULL,
  status           VARCHAR(16)     NOT NULL DEFAULT 'PROCESSING',
  coverage_geom    JSON            NULL COMMENT 'GeoJSON Polygon',
  coverage_ratio   DECIMAL(5,2)    NULL,
  height_layer_id  BIGINT UNSIGNED NULL COMMENT '->spatial_object(flight_level)',
  resolution_m     DECIMAL(10,2)   NULL,
  uncertainty_m    DECIMAL(10,2)   NULL,
  valid_from       DATETIME(3)     NULL,
  valid_to         DATETIME(3)     NULL,
  drift_params     JSON            NULL COMMENT '{model,offsets,rate,base_version}',
  drift_updated_at DATETIME(3)     NULL,
  object_key       VARCHAR(512)    NULL,
  file_sha256      VARCHAR(64)     NULL,
  file_size        BIGINT          NULL,
  source_task_id   BIGINT UNSIGNED NULL,
  recheck_from_id  BIGINT UNSIGNED NULL,
  meta_json        JSON            NULL,
  published_at     DATETIME(3)     NULL,
  published_by     VARCHAR(64)     NULL,
  created_at       DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at       DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_mm_code_ver (map_code, version),
  KEY idx_mm_project_layer (project_id, height_layer_id, status),
  KEY idx_mm_valid (valid_to),
  CONSTRAINT fk_mm_project FOREIGN KEY (project_id) REFERENCES project (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='磁图产品 SM-3(7态)';

-- 19. 生产任务 SM-4(8态)
CREATE TABLE IF NOT EXISTS prod_job (
  id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  source_batch  VARCHAR(64)     NULL,
  mission_id    BIGINT UNSIGNED NULL,
  mag_map_id    BIGINT UNSIGNED NULL,
  priority      SMALLINT        NOT NULL DEFAULT 5,
  node_id       BIGINT UNSIGNED NULL,
  stage         VARCHAR(16)     NULL COMMENT 'preprocess/solve/qc/product',
  progress      INT             NOT NULL DEFAULT 0,
  status        VARCHAR(16)     NOT NULL DEFAULT 'PENDING',
  retry_count   INT             NOT NULL DEFAULT 0,
  error_msg     TEXT            NULL,
  created_at    DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at    DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  KEY idx_pj_status_pri (status, priority, created_at),
  CONSTRAINT fk_pj_mission FOREIGN KEY (mission_id) REFERENCES mission (id),
  CONSTRAINT fk_pj_mag FOREIGN KEY (mag_map_id) REFERENCES mag_map_product (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='生产任务 SM-4(8态)';

-- 20. 算力节点
CREATE TABLE IF NOT EXISTS prod_node (
  id              BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  addr            VARCHAR(128)    NOT NULL,
  capacity        INT             NULL,
  `load`          INT             NOT NULL DEFAULT 0,
  health          VARCHAR(16)     NOT NULL DEFAULT 'healthy' COMMENT 'healthy/degraded/offline',
  last_heartbeat  DATETIME(3)     NULL,
  registered_at   DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='算力节点';

-- 21. 算法任务（Python 调度）
CREATE TABLE IF NOT EXISTS algo_task (
  id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  task_type     VARCHAR(32)     NOT NULL COMMENT 'map_build/recheck_compare/drift_fit/quality_eval',
  prod_job_id   BIGINT UNSIGNED NULL,
  mission_id    BIGINT UNSIGNED NULL,
  params        JSON            NULL,
  priority      SMALLINT        NOT NULL DEFAULT 5,
  status        VARCHAR(16)     NOT NULL DEFAULT 'PENDING',
  progress      INT             NOT NULL DEFAULT 0,
  shard_total   INT             NOT NULL DEFAULT 0,
  shard_done    INT             NOT NULL DEFAULT 0,
  result_key    VARCHAR(512)    NULL,
  quality_report JSON           NULL,
  retry_count   INT             NOT NULL DEFAULT 0,
  error_msg     TEXT            NULL,
  created_by    VARCHAR(64)     NULL,
  created_at    DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at    DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  KEY idx_at_status_pri (status, priority, created_at),
  CONSTRAINT fk_at_job FOREIGN KEY (prod_job_id) REFERENCES prod_job (id),
  CONSTRAINT fk_at_mission FOREIGN KEY (mission_id) REFERENCES mission (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='算法任务';

-- 22. 算法任务分片
CREATE TABLE IF NOT EXISTS algo_task_shard (
  id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  task_id       BIGINT UNSIGNED NOT NULL,
  shard_key     VARCHAR(128)    NOT NULL,
  status        VARCHAR(16)     NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/RUNNING/SUCCESS/FAILED',
  input_path    VARCHAR(512)    NULL,
  output_path   VARCHAR(512)    NULL,
  retry_count   INT             NOT NULL DEFAULT 0,
  PRIMARY KEY (id),
  UNIQUE KEY uk_ats_task_shard (task_id, shard_key),
  KEY idx_ats_status (task_id, status),
  CONSTRAINT fk_ats_task FOREIGN KEY (task_id) REFERENCES algo_task (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='算法分片';

-- 23. 告警
CREATE TABLE IF NOT EXISTS alarm (
  id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  level       VARCHAR(8)      NOT NULL DEFAULT 'warning' COMMENT 'critical/warning/info',
  alarm_type  VARCHAR(32)     NULL,
  source      VARCHAR(128)    NULL,
  mission_id  BIGINT UNSIGNED NULL,
  device_id   BIGINT UNSIGNED NULL,
  message     TEXT            NULL,
  status      VARCHAR(16)     NOT NULL DEFAULT 'open' COMMENT 'open/acknowledged/resolved',
  handler     VARCHAR(64)     NULL,
  handled_at  DATETIME(3)     NULL,
  created_at  DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  KEY idx_alarm_lv_st (level, status, created_at),
  CONSTRAINT fk_al_mission FOREIGN KEY (mission_id) REFERENCES mission (id),
  CONSTRAINT fk_al_device FOREIGN KEY (device_id) REFERENCES device (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='告警';

-- 24. 操作审计（哈希链）
CREATE TABLE IF NOT EXISTS audit_log (
  id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  operator      VARCHAR(64)     NULL,
  subject_type  VARCHAR(16)     NULL COMMENT 'user/device/system',
  action        VARCHAR(32)     NOT NULL,
  resource      VARCHAR(128)    NULL,
  detail        JSON            NULL,
  ip            VARCHAR(64)     NULL,
  user_agent    VARCHAR(256)    NULL,
  ts            DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  prev_hash     VARCHAR(64)     NULL,
  hash          VARCHAR(64)     NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_audit_hash (hash),
  KEY idx_audit_op_ts (operator, ts),
  KEY idx_audit_action_ts (action, ts)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='操作审计(哈希链)';

-- 25. 数据源台账
CREATE TABLE IF NOT EXISTS data_source (
  id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  name          VARCHAR(128)    NOT NULL,
  source_type   VARCHAR(32)     NOT NULL COMMENT 'terminal/external/manual',
  device_id     BIGINT UNSIGNED NULL,
  task_id       BIGINT UNSIGNED NULL,
  batch_no      VARCHAR(64)     NULL,
  record_count  BIGINT          NULL,
  total_size    BIGINT          NULL,
  status        VARCHAR(16)     NULL,
  created_at    DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  CONSTRAINT fk_ds_device FOREIGN KEY (device_id) REFERENCES device (id),
  CONSTRAINT fk_ds_mission FOREIGN KEY (task_id) REFERENCES mission (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='数据源台账';

-- 26. 航线规划草稿（/pp/tasks#/mission/plan）
CREATE TABLE IF NOT EXISTS mission_plan (
  id              BIGINT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
  plan_name       VARCHAR(128)    NOT NULL,
  mission_type    VARCHAR(24)     NOT NULL DEFAULT 'mapping',
  project_id      BIGINT UNSIGNED NULL,
  scan_pattern    VARCHAR(24)     NULL,
  height_layer    VARCHAR(24)     NULL,
  overlap_pct     INT             NULL,
  sample_rate_hz  INT             NULL,
  speed_ms        INT             NULL,
  sensors_json    JSON            NULL,
  waypoints       INT             NULL DEFAULT 0,
  route_json      JSON            NULL COMMENT 'GeoJSON LineString',
  regions_json    JSON            NULL COMMENT '规划页面临时空间对象',
  nfz_conflict    TINYINT(1)      NOT NULL DEFAULT 0,
  route_valid     TINYINT(1)      NOT NULL DEFAULT 1,
  validation_json JSON            NULL,
  status          VARCHAR(24)     NOT NULL DEFAULT 'DRAFT',
  mission_id      BIGINT UNSIGNED NULL,
  created_by      VARCHAR(64)     NULL,
  created_at      DATETIME(3)     NULL,
  updated_at      DATETIME(3)     NULL,
  KEY idx_mp_status (status),
  KEY idx_mp_project (project_id),
  KEY idx_mp_updated (updated_at),
  CONSTRAINT fk_mp_mission FOREIGN KEY (mission_id) REFERENCES mission (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='航线规划草稿';