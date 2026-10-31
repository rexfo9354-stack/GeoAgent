import request from '@/utils/request';
import type { ApiResult } from '@/types/api';

/** 分析页任务下拉项（含航迹点统计） */
export interface AnalysisMissionOption {
  id: number;
  code: string;
  name?: string | null;
  status?: string | null;
  missionType?: string | null;
  projectId?: number | null;
  navPointCount: number;
  startTs?: string | null;
  endTs?: string | null;
  hasRoute?: boolean;
  /** 有可对比的规划折线（mission.route 或 mission_plan.route_json） */
  hasPlannedRoute?: boolean;
  /** 规划折线与实际航迹在同一区域（可输出可信偏差） */
  geoMatchWithTrack?: boolean;
}

export interface AnalysisMission {
  id: number;
  code: string;
  name?: string | null;
  status?: string | null;
  missionType?: string | null;
  projectId?: number | null;
  heightLayer?: string | null;
  progress?: number | null;
}

export interface CoverageProduct {
  id: number;
  mapCode?: string | null;
  name?: string | null;
  version?: string | null;
  status?: string | null;
  resolutionM?: number | null;
  declaredRatio?: number | null;
  cellTotal: number;
  cellCovered: number;
  computedRatio?: number | null;
  coveredAreaKm2?: number | null;
}

export interface CoverageBlock {
  available: boolean;
  reason?: string;
  projectId?: number | null;
  mapProductCount?: number;
  cellTotal?: number;
  cellCovered?: number;
  computedRatio?: number | null;
  coveredAreaKm2?: number | null;
  mapProducts?: CoverageProduct[];
}

export interface AltitudeBlock {
  available: boolean;
  reason?: string;
  count?: number;
  min?: number;
  max?: number;
  avg?: number;
  p50?: number;
  p95?: number;
  bins?: { from: number; to: number; label: string; count: number }[];
}

export interface DeviationBlock {
  thresholdM: number;
  sampleCount: number;
  maxM: number;
  meanM: number;
  p95M: number;
  overLimitCount: number;
  overLimitRatio: number;
}

export interface TrackBlock {
  available: boolean;
  reason?: string;
  pointCount?: number;
  lengthM?: number;
  durationSec?: number | null;
  startTs?: string | null;
  endTs?: string | null;
  plannedSource?: string | null;
  planned?: number[][];
  actual?: number[][];
  /** 规划航线与航迹区域不匹配（偏差不可信，deviation 为空） */
  plannedMismatch?: boolean;
  /** 规划航线中心与实际航迹中心的距离（米） */
  plannedGapM?: number | null;
  deviation?: DeviationBlock | null;
  deviationReason?: string;
}

export interface AnalysisOverview {
  available: boolean;
  reason?: string;
  generatedAt?: string;
  mission?: AnalysisMission;
  coverage?: CoverageBlock;
  altitude?: AltitudeBlock;
  track?: TrackBlock;
}

/** 分析任务下拉 */
export function fetchAnalysisMissions(params?: Record<string, unknown>) {
  return request.get<any, ApiResult<{ missions: AnalysisMissionOption[]; total: number }>>(
    '/mag/analysis/missions',
    { params }
  );
}

/** 单任务分析聚合（覆盖率/高度分布/航迹偏差） */
export function fetchAnalysisOverview(params: Record<string, unknown>) {
  return request.get<any, ApiResult<AnalysisOverview>>('/mag/analysis/overview', { params });
}
