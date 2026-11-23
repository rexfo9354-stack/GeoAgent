export interface PageResult<T> {
  rows: T[];
  total: number;
}

export interface MagAlarm {
  id: number;
  tenantId?: number;
  level?: string;
  alarmType?: string;
  source?: string;
  missionId?: number | null;
  deviceId?: number | null;
  title?: string;
  message?: string;
  status?: string;
  handler?: string | null;
  handledAt?: string | null;
  createdAt?: string;
}

export interface GisTreeNode {
  id: string | number;
  label: string;
  children?: GisTreeNode[];
}

export interface MagMission {
  id: number;
  tenantId?: number;
  missionType?: string;
  name?: string;
  code?: string;
  projectId?: number | null;
  region?: string | null;
  route?: string | null;
  heightLayer?: string | null;
  priority?: string | null;
  paramsSnapshot?: string | null;
  status?: string;
  version?: number;
  reviewer?: string | null;
  reviewerComment?: string | null;
  reviewTime?: string | null;
  publishTime?: string | null;
  progress?: number | null;
  backfillRatio?: number | null;
  createdBy?: string | null;
  createdAt?: string;
  updatedAt?: string;
}

export interface MagDevice {
  id: number;
  tenantId?: number;
  sn?: string;
  model?: string;
  hardwareVersion?: string | null;
  fwVersion?: string | null;
  mapVersion?: string | null;
  certSn?: string | null;
  onlineStatus?: string;
  status?: string;
  battery?: number | string | null;
  signalQuality?: number | null;
  lastSeen?: string | null;
  createdAt?: string;
  updatedAt?: string;
}

export interface MagMapProduct {
  id: number;
  tenantId?: number;
  mapCode?: string;
  name?: string;
  projectId?: number | null;
  version?: string;
  status?: string;
  resolutionM?: number;
  /** 产品定位不确定度（米） */
  uncertaintyM?: number | null;
  /** {model,offsets,rate,base_version} */
  driftParams?: string | null;
  validFrom?: string;
  validTo?: string;
  /** 历史 UI 字段；后端实体无此列，勿当作权威 */
  missionId?: number | null;
  coverageRatio?: number | null;
  grayRatio?: number | null;
  objectKey?: string | null;
  /** 产品元数据。三维起伏面读 surfaceGrid */
  metaJson?: string | null;
  /** 上游算法任务 ID */
  sourceTaskId?: number | null;
  publishedAt?: string | null;
  publishedBy?: string | null;
  createdBy?: string | null;
  createdAt?: string;
  updatedAt?: string;
  changeNote?: string | null;
}

export interface MagDataSource {
  id: number;
  tenantId?: number;
  name?: string;
  /** terminal / external / manual */
  sourceType?: string;
  status?: string;
  batchNo?: string;
  recordCount?: number | null;
  totalSize?: number | null;
  deviceId?: number | null;
  taskId?: number | null;
  createdAt?: string;
}

export interface MagAuditLog {
  id: number;
  tenantId?: number;
  action?: string;
  subjectType?: string;
  resource?: string;
  operator?: string;
  detail?: string;
  ts?: string;
  createdAt?: string;
}

/** 航线规划（/mag/plan） */
export interface MagPlan {
  id: number;
  tenantId?: number;
  planName?: string;
  missionType?: string;
  projectId?: number | null;
  scanPattern?: string | null;
  heightLayer?: string | null;
  overlapPct?: number | null;
  sampleRateHz?: number | null;
  speedMs?: number | null;
  sensorsJson?: string | null;
  waypoints?: number | null;
  routeJson?: string | null;
  regionsJson?: string | null;
  nfzConflict?: boolean | null;
  routeValid?: boolean | null;
  validationJson?: string | null;
  status?: string;
  missionId?: number | null;
  createdBy?: string | null;
  createdAt?: string;
  updatedAt?: string;
}

/** 生产作业（/mag/prod/job） */
export interface MagProdJob {
  id: number;
  tenantId?: number;
  sourceBatch?: string;
  missionId?: number | null;
  magMapId?: number | null;
  nodeId?: number | null;
  priority?: number | null;
  stage?: string | null;
  progress?: number | null;
  status?: string;
  retryCount?: number | null;
  errorMsg?: string | null;
  createdAt?: string;
  updatedAt?: string;
}

/** 生产节点（/mag/prod/nodes） */
export interface MagProdNode {
  id: number;
  tenantId?: number;
  addr?: string;
  capacity?: number | null;
  load?: number | null;
  health?: string;
  lastHeartbeat?: string | null;
  registeredAt?: string | null;
}

/** 网关连接（/mag/gw） */
export interface MagGwConnection {
  id: number;
  tenantId?: number;
  deviceId?: number | null;
  proto?: string;
  sessionId?: string;
  rateBps?: number | null;
  cacheBytes?: number | null;
  serverHost?: string;
  status?: string;
  connectedAt?: string | null;
  lastHeartbeat?: string | null;
  createdAt?: string;
}

/** 传输作业（/mag/transfer） */
export interface MagTransfer {
  id: number;
  tenantId?: number;
  jobCode?: string;
  deviceId?: number | null;
  missionId?: number | null;
  transferType?: string;
  totalChunks?: number | null;
  doneChunks?: number | null;
  totalBytes?: number | null;
  doneBytes?: number | null;
  progress?: number | null;
  status?: string;
  errorMsg?: string | null;
  createdAt?: string;
  startedAt?: string | null;
  finishedAt?: string | null;
}

/** 设备分组（/mag/group） */
export interface MagDeviceGroup {
  id: number;
  tenantId?: number;
  name?: string;
  description?: string | null;
  createdBy?: string | null;
  createdAt?: string;
  members?: unknown;
}

/** 导航点位（/mag/nav、/mag/replay/nav） */
export interface MagNavPoint {
  id: number;
  tenantId?: number;
  taskId?: number | null;
  deviceId?: number | null;
  ts?: string | null;
  lat?: number | null;
  lon?: number | null;
  altitude?: number | null;
  heading?: number | null;
  protectionLevel?: number | null;
  confidence?: number | null;
  navState?: string | null;
  fusionMode?: string | null;
}

/** 覆盖率单元（/mag/coverage） */
export interface MagCoverageCell {
  id: number;
  tenantId?: number;
  magMapId?: number | null;
  cellX?: number | null;
  cellY?: number | null;
  lonMin?: number | null;
  lonMax?: number | null;
  latMin?: number | null;
  latMax?: number | null;
  covered?: boolean | null;
  sigmaNt?: number | null;
  quality?: string | null;
  updatedAt?: string | null;
}

/** 标定记录（/mag/calib） */
export interface MagCalib {
  id: number;
  tenantId?: number;
  deviceId?: number | null;
  missionId?: number | null;
  projectId?: number | null;
  version?: string | null;
  status?: string;
  method?: string | null;
  coefficient?: string | null;
  residualRms?: number | null;
  maxResidual?: number | null;
  validFrom?: string | null;
  validTo?: string | null;
  reviewedBy?: string | null;
  reviewedAt?: string | null;
  rejectReason?: string | null;
  createdBy?: string | null;
  createdAt?: string;
  updatedAt?: string;
}

/** 设备证书（/mag/cert） */
export interface MagCert {
  id: number;
  tenantId?: number;
  deviceId?: number | null;
  certSn?: string;
  certPem?: string | null;
  notBefore?: string | null;
  notAfter?: string | null;
  status?: string;
  revokedAt?: string | null;
  revokedReason?: string | null;
  createdAt?: string;
}

/** 曲线序列（/mag/curves/series、/mag/telemetry/series） */
export interface MagSeries {
  missionId?: number | null;
  taskId?: number | null;
  deviceId?: number | null;
  mag?: number[];
  timestamps?: string[];
  series?: Record<string, number[]>;
  imu?: unknown[];
  gnss?: unknown[];
}

/** 回放元信息（/mag/replay/meta） */
export interface MagReplayMeta {
  missionId?: number | null;
  missionCode?: string;
  missionName?: string;
  status?: string;
  events?: unknown[];
  navPointCount?: number;
}

/** 运维服务（/mag/ops/bootstrap） */
export interface MagOpsService {
  id: number;
  tenant_id?: number;
  service_name?: string;
  version?: string;
  port?: number | null;
  replicas?: number | null;
  ready_replicas?: number | null;
  status?: string;
  cpu_pct?: string | number | null;
  mem_pct?: string | number | null;
  updated_at?: string;
}
