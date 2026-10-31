import request from '@/utils/request';
import type { ApiResult } from '@/types/api';

/** 工作台聚合契约：GET /mag/dashboard/situation（服务端一次聚合，前端不做二次统计） */
export interface SituationToday {
  sorties: number;
  frames: number;
  jobsDone: number;
  lastTelemetryAt: string | null;
  /** -1 表示从未有数据 */
  minutesSinceTelemetry: number;
}

export interface SituationKpi {
  deviceTotal: number;
  deviceOnline: number;
  deviceBusy: number;
  deviceFault: number;
  missionTotal: number;
  missionExecuting: number;
  missionPendingReview: number;
  jobFailed: number;
  jobRunning: number;
  openAlarms: number;
  mapProductTotal: number;
  mapProductCurrent: number;
}

export interface CodeCount {
  code: string;
  cnt: number;
}

export interface DayPoint {
  day: string;
  frames: number;
}

export interface ProductBrief {
  id: number;
  mapCode: string;
  name: string;
  version: string;
  status: string;
  coverageRatio: number | null;
  resolutionM: number | null;
  publishedAt: string | null;
  createdAt: string | null;
}

export interface JobBrief {
  id: number;
  sourceBatch: string | null;
  stage: string | null;
  status: string;
  progress: number | null;
  retryCount: number | null;
  errorMsg: string | null;
  updatedAt: string | null;
}

export interface DashboardTodo {
  id: string;
  text: string;
  color: string;
  actionView: string;
  actionFilter?: string;
  done: boolean;
}

export interface DashboardSituation {
  projectId: number | null;
  generatedAt: string;
  today: SituationToday;
  kpi: SituationKpi;
  missionStatus: CodeCount[];
  deviceStatus: CodeCount[];
  prodJobStatus: CodeCount[];
  trend: DayPoint[];
  recentProducts: ProductBrief[];
  failedJobs: JobBrief[];
  todos: DashboardTodo[];
}

export function fetchDashboardSituation(params?: Record<string, unknown>) {
  return request.get<any, ApiResult<DashboardSituation>>('/mag/dashboard/situation', { params });
}
