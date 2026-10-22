import request from '@/utils/request';
import type { ApiResult } from '@/types/api';
import type { MagSeries } from './types';

/** 数据曲线 bootstrap（任务/设备下拉） */
export function fetchCurvesBootstrap() {
  return request.get<any, ApiResult<Record<string, unknown>>>('/mag/curves/bootstrap');
}

/** 曲线序列 */
export function fetchCurveSeries(params: Record<string, unknown>) {
  return request.get<any, ApiResult<MagSeries>>('/mag/curves/series', { params });
}

/** 遥测序列（等价曲线，按设备） */
export function fetchTelemetrySeries(params: Record<string, unknown>) {
  return request.get<any, ApiResult<MagSeries>>('/mag/telemetry/series', { params });
}
