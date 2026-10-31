import request from '@/utils/request';
import type { ApiResult } from '@/types/api';
import type { MagNavPoint, MagReplayMeta, MagSeries } from './types';

/** 回放 bootstrap（默认任务 + 事件） */
export function fetchReplayBootstrap() {
  return request.get<any, ApiResult<MagReplayMeta>>('/mag/replay/bootstrap');
}

/** 回放元信息 */
export function fetchReplayMeta(params: Record<string, unknown>) {
  return request.get<any, ApiResult<MagReplayMeta>>('/mag/replay/meta', { params });
}

/** 回放导航点（data.navResults） */
export function fetchReplayNav(params: Record<string, unknown>) {
  return request.get<any, ApiResult<{ missionId?: number; navResults?: MagNavPoint[] }>>('/mag/replay/nav', {
    params
  });
}

/** 回放序列 */
export function fetchReplaySeries(params: Record<string, unknown>) {
  return request.get<any, ApiResult<MagSeries>>('/mag/replay/series', { params });
}
