-- =====================================================================
-- 地磁导航综合管理平台 · 业务 Schema 增补（V2）
-- 依据原型 5 组 21 页交互逻辑分析补强（库: ry-vue / MySQL 8.x / 幂等）
-- 对应设计文档: 数据库设计-原型交互映射.md
-- =====================================================================

USE ry-vue;

-- ---------------------------------------------------------------------
-- 26. 空间对象类型字典（GIS 页 50+ 类型目录）
--   data: gis-type-catalog.js GIS_TYPE_CATALOG / GIS_RESTRICT_OBJ_TYPES
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS gis_type_dict (
  id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  category    VARCHAR(32)     NOT NULL COMMENT '大类 id：natural/urban/air/restrict/util/...',
  category_cn VARCHAR(64)     NULL,
  obj_type    VARCHAR(32)     NOT NULL,
  label       VARCHAR(64)     NOT NULL,
  icon        VARCHAR(32)     NULL,
  is_restrict TINYINT         NOT NULL DEFAULT 0 COMMENT '1=禁飞敏感类(参与冲突检测)',
  sort_no     INT             NOT NULL DEFAULT 0,
  enabled     TINYINT         NOT NULL DEFAULT 1,
  remark      VARCHAR(255)    NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_gtd_obj_type (obj_type)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='空间对象类型字典';

-- ---------------------------------------------------------------------
-- 27. 空间对象版本快照（GIS 编辑 undo/redo、版本回滚、对比）
--   data: gis-advanced.js GIS_VERSIONS / GIS-07 编辑历史 GisEditHistory
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS spatial_object_version (
  id         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  obj_id     BIGINT UNSIGNED NOT NULL,
  version    INT             NOT NULL DEFAULT 1,
  action     VARCHAR(16)     NULL COMMENT 'create/edit/import/rollback',
  snapshot   JSON            NOT NULL COMMENT '全量快照 GeoJSON+属性',
  summary    VARCHAR(255)    NULL,
  operator   VARCHAR(64)     NULL,
  created_at DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_sov_obj_ver (obj_id, version),
  CONSTRAINT fk_sov_obj FOREIGN KEY (obj_id) REFERENCES spatial_object (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='空间对象版本快照';

-- ---------------------------------------------------------------------
-- 28. 空间层级树（地理节点-作业区-对象 三级，GIS 层级过滤/面包屑）
--   data: gis-hierarchy.js GIS_HIERARCHY
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS spatial_geo_tree (
  id         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  project_id BIGINT UNSIGNED NOT NULL,
  parent_id  BIGINT UNSIGNED NULL,
  node_type  VARCHAR(16)     NOT NULL COMMENT 'geo_node/exp_area',
  code       VARCHAR(64)     NOT NULL,
  name       VARCHAR(128)    NOT NULL,
  sort_no    INT             NOT NULL DEFAULT 0,
  enabled    TINYINT         NOT NULL DEFAULT 1,
  PRIMARY KEY (id),
  UNIQUE KEY uk_sgt_code (project_id, code),
  CONSTRAINT fk_sgt_project FOREIGN KEY (project_id) REFERENCES project (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='空间层级树';

-- ---------------------------------------------------------------------
-- 29. 设备分组（终端管控 - 设备组）
--   data: pages-v2.js DEV_GROUPS
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS device_group (
  id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  name        VARCHAR(64)     NOT NULL,
  description VARCHAR(255)    NULL,
  created_by  VARCHAR(64)     NULL,
  created_at  DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_dg_name (name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='设备分组';

CREATE TABLE IF NOT EXISTS device_group_member (
  group_id  BIGINT UNSIGNED NOT NULL,
  device_id BIGINT UNSIGNED NOT NULL,
  PRIMARY KEY (group_id, device_id),
  CONSTRAINT fk_dgm_group FOREIGN KEY (group_id) REFERENCES device_group (id),
  CONSTRAINT fk_dgm_device FOREIGN KEY (device_id) REFERENCES device (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='设备分组-成员';

-- ---------------------------------------------------------------------
-- 30. 载体磁标定系数 SM-5(7态)（分析算法/标定任务 → 系数确认流转）
--   data: fe-alg-v1.js CALIB_COEFFS / SM5_STATES
--   status: DRAFT/PENDING_REVIEW/ACTIVE/DEPRECATED/SUPERSEDED/REJECTED/ARCHIVED
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS calib_coeff (
  id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  device_id     BIGINT UNSIGNED NOT NULL,
  version       VARCHAR(64)     NOT NULL,
  status        VARCHAR(24)     NOT NULL DEFAULT 'DRAFT',
  method        VARCHAR(32)     NULL COMMENT 'multi_heading/yaw_spin/...',
  coefficient   JSON            NULL COMMENT '硬磁/软磁补偿系数 Bx By Bz 矩阵',
  residual_rms  DECIMAL(10,2)   NULL COMMENT '残差 RMS nT',
  max_residual  DECIMAL(10,2)   NULL,
  valid_from    DATETIME(3)     NULL,
  valid_to      DATETIME(3)     NULL,
  mission_id    BIGINT UNSIGNED NULL,
  project_id    BIGINT UNSIGNED NOT NULL,
  reviewed_by   VARCHAR(64)     NULL,
  reviewed_at   DATETIME(3)     NULL,
  reject_reason VARCHAR(255)    NULL,
  created_by    VARCHAR(64)     NULL,
  created_at    DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at    DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_cc_dev_ver (device_id, version),
  KEY idx_cc_status (device_id, status),
  CONSTRAINT fk_cc_device FOREIGN KEY (device_id) REFERENCES device (id),
  CONSTRAINT fk_cc_mission FOREIGN KEY (mission_id) REFERENCES mission (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='载体磁标定系数 SM-5';

-- ---------------------------------------------------------------------
-- 31. 磁图指纹库台账（算法/磁图库 联动）
--   data: fe-algo-mgmt-v1.js ALGO_FINGERPRINT_LIBS
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS fp_library (
  id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  code          VARCHAR(64)     NOT NULL,
  mag_map_id    BIGINT UNSIGNED NULL,
  project_id    BIGINT UNSIGNED NOT NULL,
  region        VARCHAR(128)    NULL,
  tiles         INT             NOT NULL DEFAULT 0,
  resolution_m  DECIMAL(10,2)   NULL,
  points_count  BIGINT          NOT NULL DEFAULT 0,
  version       VARCHAR(32)     NULL,
  status        VARCHAR(16)     NOT NULL DEFAULT 'CURRENT' COMMENT 'CURRENT/GRAY/DEPRECATED',
  object_key    VARCHAR(512)    NULL,
  hash          VARCHAR(64)     NULL,
  created_at    DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at    DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_fp_code (code),
  KEY idx_fp_mag (mag_map_id),
  CONSTRAINT fk_fp_project FOREIGN KEY (project_id) REFERENCES project (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='磁图指纹库';

-- ---------------------------------------------------------------------
-- 32. 算法模块库（分析算法页 全链路 pipeline 台账）
--   data: fe-algo-mgmt-v1.js ALGO_PIPELINE
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS algo_library (
  id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  code        VARCHAR(64)     NOT NULL,
  name        VARCHAR(128)    NOT NULL,
  module      VARCHAR(128)    NULL COMMENT '入口脚本/服务',
  version     VARCHAR(32)     NULL,
  status      VARCHAR(16)     NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE/BETA/DISABLED',
  lang        VARCHAR(32)     NULL,
  params      JSON            NULL,
  description VARCHAR(255)    NULL,
  created_at  DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at  DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_alg_code_ver (code, version)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='算法模块库';

-- ---------------------------------------------------------------------
-- 33. 融合算法配置（EKF/UKF/粒子滤波 + 多传感器开关/权重）
--   data: fe-algo-mgmt-v1.js algoFusionConfig
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS algo_fusion_config (
  id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  code          VARCHAR(64)     NOT NULL,
  filter_type   VARCHAR(16)     NOT NULL DEFAULT 'EKF' COMMENT 'EKF/UKF/PF',
  sensors       JSON            NULL COMMENT '{mag,imu,gnss,lidar,vision}',
  imu_rate      INT             NULL,
  mag_rate      INT             NULL,
  process_noise DECIMAL(10,4)   NULL,
  meas_noise    DECIMAL(10,4)   NULL,
  lidar_weight  DECIMAL(5,2)    NULL,
  vision_weight DECIMAL(5,2)    NULL,
  status        VARCHAR(16)     NOT NULL DEFAULT 'ACTIVE',
  updated_by    VARCHAR(64)     NULL,
  created_at    DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at    DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_afc_code (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='融合算法配置';

-- ---------------------------------------------------------------------
-- 34. 算法场景预设（开阔场/地下管廊/深海/金属密集区）
--   data: fe-algo-mgmt-v1.js ALGO_SCENARIOS
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS algo_scenario (
  id           BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  code         VARCHAR(64)     NOT NULL,
  name         VARCHAR(64)     NOT NULL,
  icon         VARCHAR(8)      NULL,
  map_overlap  INT             NULL COMMENT '航带重叠率%',
  sample_hz    INT             NULL,
  match_window INT             NULL,
  pl_target    DECIMAL(5,1)    NULL COMMENT '目标保护级 m',
  power        VARCHAR(16)     NULL COMMENT 'low/normal/high',
  active       TINYINT         NOT NULL DEFAULT 0,
  remark       VARCHAR(255)    NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_asc_code (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='算法场景预设';

-- ---------------------------------------------------------------------
-- 35. 算法部署台账（ARM/FPGA 端侧部署清单）
--   data: fe-algo-mgmt-v1.js ALGO_DEPLOY_TARGETS
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS algo_deploy_target (
  id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  code        VARCHAR(64)     NOT NULL,
  platform    VARCHAR(128)    NOT NULL,
  os          VARCHAR(64)     NULL,
  runtime     VARCHAR(64)     NULL COMMENT 'ONNX/TensorRT/NCNN/HLS',
  latency_ms  INT             NULL,
  memory_mb   INT             NULL,
  status      VARCHAR(16)     NOT NULL DEFAULT 'verified' COMMENT 'verified/beta/disabled',
  remark      VARCHAR(255)    NULL,
  created_at  DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_adt_code (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='算法部署台账';

-- ---------------------------------------------------------------------
-- 36. 算法仿真环境（Gazebo/Webots + 场景 + 通过率）
--   data: fe-algo-mgmt-v1.js ALGO_SIM_ENVS
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS algo_sim_env (
  id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  code        VARCHAR(64)     NOT NULL,
  name        VARCHAR(64)     NOT NULL,
  scene       VARCHAR(128)    NULL,
  host        VARCHAR(128)    NULL,
  last_run    DATETIME(3)     NULL,
  pass_count  INT             NOT NULL DEFAULT 0,
  fail_count  INT             NOT NULL DEFAULT 0,
  status      VARCHAR(16)     NOT NULL DEFAULT 'ready' COMMENT 'ready/busy/error',
  created_at  DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_ase_code (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='算法仿真环境';

-- ---------------------------------------------------------------------
-- 37. 算法外场测试记录（CEP/PL95 统计）
--   data: fe-algo-mgmt-v1.js ALGO_FIELD_TESTS
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS algo_field_test (
  id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  code        VARCHAR(64)     NOT NULL,
  site        VARCHAR(128)    NOT NULL,
  test_date   DATE            NULL,
  cep_m       DECIMAL(10,2)   NULL,
  pl95_m      DECIMAL(10,2)   NULL,
  duration    VARCHAR(32)     NULL,
  report_key  VARCHAR(512)    NULL,
  result      VARCHAR(16)     NULL COMMENT 'pass/fail/pending',
  remark      VARCHAR(255)    NULL,
  created_at  DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_aft_code (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='算法外场测试';

-- ---------------------------------------------------------------------
-- 38. 生产质量报告/门禁评审（生产 QC 阶段 与算法调度 py 质量报告）
--   data: fe-chain-v1.js PY_QUALITY_REPORTS
--   gate: PASS/FAIL/PENDING + reviewer 评审
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS quality_report (
  id             BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  algo_task_id   BIGINT UNSIGNED NULL,
  prod_job_id    BIGINT UNSIGNED NULL,
  score          DECIMAL(5,1)    NULL COMMENT '综合质量分',
  bad_point_rate DECIMAL(6,4)    NULL,
  rmse           DECIMAL(10,2)   NULL,
  max_residual   DECIMAL(10,2)   NULL,
  drift_fit      VARCHAR(8)      NULL COMMENT 'PASS/WARN/FAIL/PENDING',
  gate           VARCHAR(8)      NOT NULL DEFAULT 'PENDING' COMMENT 'PASS/FAIL/PENDING',
  reviewer       VARCHAR(64)     NULL,
  reviewed_at    DATETIME(3)     NULL,
  metrics        JSON            NULL COMMENT '{coverage,sigmaP95,outlierTiles,...}',
  created_at     DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  KEY idx_qr_task (algo_task_id),
  CONSTRAINT fk_qr_atask FOREIGN KEY (algo_task_id) REFERENCES algo_task (id),
  CONSTRAINT fk_qr_job FOREIGN KEY (prod_job_id) REFERENCES prod_job (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='生产质量报告';

-- ---------------------------------------------------------------------
-- 39. Python 算法调度 Worker（队列 Worker 监控）
--   data: fe-gaps-v1.js PY_WORKERS
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS py_worker (
  id             BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  worker_code    VARCHAR(64)     NOT NULL,
  host           VARCHAR(128)    NULL,
  cpu_pct        DECIMAL(5,1)    NULL,
  mem_pct        DECIMAL(5,1)    NULL,
  gpu_pct        DECIMAL(5,1)    NULL,
  task_count     INT             NOT NULL DEFAULT 0,
  status         VARCHAR(16)     NOT NULL DEFAULT 'idle' COMMENT 'idle/busy/offline',
  last_heartbeat DATETIME(3)     NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_pw_code (worker_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='算法调度Worker';

-- ---------------------------------------------------------------------
-- 40. Python 算法实例（资源限制/实例管理）
--   data: fe-gaps-v1.js PY_INSTANCES
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS py_instance (
  id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  instance_code VARCHAR(64)     NOT NULL,
  instance_type VARCHAR(32)     NOT NULL COMMENT 'mag_solver/preprocess/quality_check/...',
  image         VARCHAR(128)    NULL,
  cpu_cores     VARCHAR(16)     NULL,
  memory_gb     VARCHAR(16)     NULL,
  gpu_count     VARCHAR(8)      NULL,
  status        VARCHAR(16)     NOT NULL DEFAULT 'stopped' COMMENT 'running/stopped/error',
  project_id    BIGINT UNSIGNED NULL,
  created_at    DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_pi_code (instance_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='算法调度实例';

-- ---------------------------------------------------------------------
-- 41. Python 工作流编排（JSON/DAG）
--   data: fe-gaps-v1.js PY-03 工作流编排 JSON/DAG
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS py_workflow (
  id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  code        VARCHAR(64)     NOT NULL,
  name        VARCHAR(128)    NOT NULL,
  dag         JSON            NULL COMMENT '节点/边 DAG 定义',
  params      JSON            NULL,
  status      VARCHAR(16)     NOT NULL DEFAULT 'draft' COMMENT 'draft/active/disabled',
  created_by  VARCHAR(64)     NULL,
  created_at  DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at  DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_pwf_code (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='算法工作流DAG';

-- ---------------------------------------------------------------------
-- 42. 基础设施数据源连接台账（数据源页 TDengine/MinIO/PostGIS/Redis/Kafka 等）
--   data: fe-gaps-v1.js DATASOURCES（注意与 v1 data_source 导入批次表区分）
--   conn_type: timeseries/object/spatial/cache/stream/db
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS infra_connection (
  id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  name          VARCHAR(128)    NOT NULL,
  conn_type     VARCHAR(32)     NOT NULL,
  endpoint      VARCHAR(255)    NULL,
  username      VARCHAR(64)     NULL,
  password      VARCHAR(255)    NULL COMMENT '加密存储',
  status        VARCHAR(16)     NOT NULL DEFAULT 'online' COMMENT 'online/degraded/offline',
  metrics       JSON            NULL COMMENT '{records,throughput,latency,...}',
  last_check    DATETIME(3)     NULL,
  remark        VARCHAR(255)    NULL,
  created_at    DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at    DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_ic_name (name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='基础设施数据源连接';

-- ---------------------------------------------------------------------
-- 43. 通信网关实时连接会话（网关页）
--   data: pages-v2.js GW_CONNECTIONS
--   注: 实时高频写，可定期归档清理
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS gw_connection (
  id             BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  device_id      BIGINT UNSIGNED NOT NULL,
  proto          VARCHAR(16)     NULL COMMENT 'MQTT/TLS/gRPC/...',
  session_id     VARCHAR(64)     NULL,
  rate_bps       BIGINT          NULL,
  cache_bytes    BIGINT          NULL,
  server_host    VARCHAR(128)    NULL,
  status         VARCHAR(16)     NOT NULL DEFAULT 'ONLINE',
  connected_at   DATETIME(3)     NULL,
  last_heartbeat DATETIME(3)     NULL,
  created_at     DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  KEY idx_gw_dev (device_id, status),
  CONSTRAINT fk_gw_device FOREIGN KEY (device_id) REFERENCES device (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='网关连接会话';

-- ---------------------------------------------------------------------
-- 44. 传输任务批次（断点续传/离线补传）
--   data: pages-v2.js GW_TRANSFERS
--   transfer_type: resume(断点续传)/offline(离线补传)/mirror(镜像回传)
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS transfer_job (
  id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  job_code      VARCHAR(64)     NOT NULL,
  device_id     BIGINT UNSIGNED NOT NULL,
  mission_id    BIGINT UNSIGNED NULL,
  transfer_type VARCHAR(16)     NOT NULL DEFAULT 'resume',
  total_chunks  INT             NOT NULL DEFAULT 0,
  done_chunks   INT             NOT NULL DEFAULT 0,
  total_bytes   BIGINT          NULL,
  done_bytes    BIGINT          NULL,
  progress      INT             NOT NULL DEFAULT 0,
  status        VARCHAR(16)     NOT NULL DEFAULT 'waiting' COMMENT 'waiting/transferring/complete/failed',
  error_msg     TEXT            NULL,
  started_at    DATETIME(3)     NULL,
  finished_at   DATETIME(3)     NULL,
  created_at    DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_tj_code (job_code),
  KEY idx_tj_dev_stat (device_id, status),
  CONSTRAINT fk_tj_device FOREIGN KEY (device_id) REFERENCES device (id),
  CONSTRAINT fk_tj_mission FOREIGN KEY (mission_id) REFERENCES mission (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='传输任务批次';

-- ---------------------------------------------------------------------
-- 45. 接口台账（接口管理页 REST/gRPC/MQTT 主题）
--   data: fe-gaps-v1.js initGrpcTab / initMqttEndpoint
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS api_endpoint (
  id           BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  ep_code      VARCHAR(128)    NOT NULL,
  ep_type      VARCHAR(16)     NOT NULL COMMENT 'rest/grpc/mqtt',
  service_name VARCHAR(128)    NULL,
  method       VARCHAR(64)     NULL,
  proto        VARCHAR(128)    NULL,
  topic        VARCHAR(255)    NULL,
  mqtt_dir     VARCHAR(8)      NULL COMMENT 'in/out/both',
  qos          TINYINT         NULL,
  version      VARCHAR(32)     NULL,
  status       VARCHAR(16)     NOT NULL DEFAULT 'ok' COMMENT 'ok/mock/disabled',
  remark       VARCHAR(255)    NULL,
  created_at   DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_ap_ep (ep_code, ep_type)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='接口台账';

-- ---------------------------------------------------------------------
-- 46. 安全基线自检项（系统管理-安全基线）
--   data: fe-gaps-v1.js SEC-05 initSecurityBaseline
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS security_baseline (
  id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  check_code  VARCHAR(64)     NOT NULL,
  item        VARCHAR(128)    NOT NULL,
  requirement VARCHAR(255)    NULL,
  status      VARCHAR(16)     NOT NULL DEFAULT 'warn' COMMENT 'pass/fail/warn',
  score       DECIMAL(5,2)    NULL,
  result      JSON            NULL,
  checked_at  DATETIME(3)     NULL,
  operator    VARCHAR(64)     NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_sb_code (check_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='安全基线自检';

-- ---------------------------------------------------------------------
-- 47. 运维服务台账 & 服务健康（运维中心）
--   data: app.js renderOps svcTable
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS ops_service (
  id           BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  service_name VARCHAR(64)     NOT NULL,
  status       VARCHAR(16)     NOT NULL DEFAULT 'healthy' COMMENT 'healthy/degraded/down',
  replicas     INT             NOT NULL DEFAULT 1,
  ready_replicas INT           NOT NULL DEFAULT 0,
  cpu_pct      DECIMAL(5,1)    NULL,
  mem_pct      DECIMAL(5,1)    NULL,
  port         INT             NULL,
  version      VARCHAR(32)     NULL,
  updated_at   DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_osvc_name (service_name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='运维服务台账';

-- ---------------------------------------------------------------------
-- 48. 运维指标采样（CPU/存储/备份/连接 时序）
--   data: app.js renderOps opsKpi
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS ops_metric (
  id       BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  metric_type VARCHAR(32) NOT NULL COMMENT 'cpu/mem/storage/backup/latency/...',
  name     VARCHAR(64)     NULL,
  value    DECIMAL(15,3)   NOT NULL,
  unit     VARCHAR(16)     NULL,
  ts       DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  KEY idx_om_type_ts (metric_type, ts)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='运维指标采样';

-- ---------------------------------------------------------------------
-- 49. 磁图覆盖格点（磁图库 coverage 网格单元格）
--   data: biz-spatial.js buildMagCoverageCells / MAG_COVERAGE
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS mag_coverage_cell (
  id         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  mag_map_id BIGINT UNSIGNED NOT NULL,
  cell_x     INT             NOT NULL,
  cell_y     INT             NOT NULL,
  lon_min    DECIMAL(10,6)   NOT NULL,
  lon_max    DECIMAL(10,6)   NOT NULL,
  lat_min    DECIMAL(10,6)   NOT NULL,
  lat_max    DECIMAL(10,6)   NOT NULL,
  covered    TINYINT         NOT NULL DEFAULT 0,
  sigma_nT   DECIMAL(10,2)   NULL,
  quality    VARCHAR(16)     NULL,
  updated_at DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_mcc_map_cell (mag_map_id, cell_x, cell_y),
  CONSTRAINT fk_mcc_mag FOREIGN KEY (mag_map_id) REFERENCES mag_map_product (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='磁图覆盖格点';

-- ---------------------------------------------------------------------
-- 50. 回放事件锚点（数据回放时间轴标记）
--   data: pages-v2.js REPLAY_EVENTS
--   注意: 与 mission_event 事件溯源职责不同，回放锚点面向时间轴渲染
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS replay_event (
  id         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  mission_id BIGINT UNSIGNED NULL,
  device_id  BIGINT UNSIGNED NULL,
  pos        DECIMAL(6,4)    NOT NULL COMMENT '时间轴归一化位置 0-1',
  event_type VARCHAR(16)     NULL COMMENT 'info/warn/fail',
  label      VARCHAR(128)    NULL,
  payload    JSON            NULL,
  created_at DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  KEY idx_rep_mission (mission_id),
  CONSTRAINT fk_rep_mission FOREIGN KEY (mission_id) REFERENCES mission (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='回放事件锚点';