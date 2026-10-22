/**
 * AUTOMATED — 由 mag-v2/backend/scripts/gen_ts_types.py 生成（P2-4 契约对账）。
 * 源：Java VO（mag-module-biz/vo + mag-module-stream/model），嵌套类以 `父$子` 限定。
 * 请勿手改；引用解析：本文件生成接口 > 手写 types.ts > unknown（生成器回退）。
 */

import type { MagAlarm, MagCoverageCell, MagDevice, MagDeviceGroup, MagGwConnection, MagMapProduct, MagMission, MagProdJob } from './types';

export interface Category {
  id: string;
  name: string;
  icon: string;
  types: unknown[];
}

export interface IngestMessage {
  deviceId: string;
  pointCode: string;
  pointName: string;
  value: unknown;
  timestamp: number;
  quality: string;
  type: string;
  unit: string;
}

export interface IngestRequest {
  deviceId: string;
  messages: IngestMessage[];
}

export interface MagAlarmAssignRequest {
  handler: string;
}

export interface MagBootstrapVo {
  missions: MagMission[];
  devices: MagDevice[];
  spatials: unknown[];
  mapProducts: MagMapProduct[];
  alarms: MagAlarm[];
  coverageCells: MagCoverageCell[];
  prodJobs: MagProdJob[];
  calibCoeffs: unknown[];
  gwConnections: MagGwConnection[];
  transferJobs: unknown[];
  deviceCerts: unknown[];
  deviceGroups: MagDeviceGroup[];
  plans: unknown[];
}

export interface MagControlResult {
  bizNo: string;
  deviceId: string;
  pointCode: string;
  status: unknown;
  message: string;
  elapsedMs: number;
  at: number;
}

export interface MagDashboardKpiVo {
  onlineDevices: number;
  executingMissions: number;
  pendingReview: number;
  openAlarms: number;
  projectId: number;
}

export interface MagDashboardTodoVo {
  id: string;
  text: string;
  color: string;
  actionView: string;
  actionFilter: string;
  done: boolean;
}

export interface MagDeviceBootstrapVo {
  devices: MagDevice[];
  certs: unknown[];
  groups: MagDeviceGroup[];
  transferJobs: unknown[];
  calibCoeffs: unknown[];
  deviceTasks: Record<string, string>;
  missionCodes: Record<string, string>;
}

export interface MagGisBootstrapVo {
  spatials: unknown[];
  hierarchy: Record<string, unknown>[];
}

export interface MagGisTypeCatalogVo {
  categories: number;
  total: number;
  demo: number;
  restrictObjTypes: string[];
  catalog: unknown[];
}

export interface MagMissionValidateRouteRequest {
  projectId: number;
  missionId: number;
  route: Record<string, unknown>;
  heightLayer: string;
  overlapPct: number;
}

export interface MagPlanValidateVo {
  coord: boolean;
  nfz: boolean;
  clearance: boolean;
  routeValid: boolean;
  nfzConflict: boolean;
  message: string;
}

export interface MagSpatialConflictItemVo {
  objectId: number;
  objType: string;
  name: string;
  intersectType: string;
}

export interface MagSpatialConflictRequest {
  projectId: number;
  geometry: Record<string, unknown>;
  altitudeMin: string;
  altitudeMax: string;
  validFrom: string;
  validTo: string;
}

export interface MagSpatialConflictVo {
  hasConflict: boolean;
  conflicts: MagSpatialConflictItemVo[];
}

export interface TypeItem {
  objType: string;
  label: string;
  geom: string;
  demo: boolean;
  color: string;
  instanceCount: number;
}
