import request from '@/utils/request';
import type { ApiResult } from '@/types/api';
import type { MagMission, PageResult } from './types';

const BASE = '/mag/mission';

export function listMissions(params: Record<string, unknown>) {
  return request.get<any, ApiResult<PageResult<MagMission>>>(`${BASE}/list`, { params });
}

export function getMission(id: number) {
  return request.get<any, ApiResult<MagMission>>(`${BASE}/${id}`);
}

export function addMission(data: Partial<MagMission>) {
  return request.post<any, ApiResult<MagMission>>(BASE, data);
}

export function updateMission(data: Partial<MagMission>) {
  return request.put<any, ApiResult<MagMission>>(BASE, data);
}

export function delMission(ids: number | string) {
  return request.delete<any, ApiResult<void>>(`${BASE}/${ids}`);
}

/** 保存草稿（新增/编辑同一入口） */
export function saveMissionDraft(data: Partial<MagMission>) {
  return request.post<any, ApiResult<MagMission>>(`${BASE}/draft`, data);
}

/** 航线校验 */
export function validateRoute(data: Record<string, unknown>) {
  return request.post<any, ApiResult<Record<string, unknown>>>(`${BASE}/validate-route`, data);
}

export function approveMission(id: number, data?: Record<string, unknown>) {
  return request.post<any, ApiResult<MagMission>>(`${BASE}/${id}/approve`, data ?? {});
}

export function rejectMission(id: number, data?: Record<string, unknown>) {
  return request.post<any, ApiResult<MagMission>>(`${BASE}/${id}/reject`, data ?? {});
}

export function publishMission(id: number) {
  return request.post<any, ApiResult<MagMission>>(`${BASE}/${id}/publish`);
}

export function dispatchMission(id: number, data?: Record<string, unknown>) {
  return request.post<any, ApiResult<MagMission>>(`${BASE}/${id}/dispatch`, data ?? {});
}

export function ackMission(id: number) {
  return request.post<any, ApiResult<MagMission>>(`${BASE}/${id}/ack`);
}

export function pauseMission(id: number) {
  return request.post<any, ApiResult<MagMission>>(`${BASE}/${id}/pause`);
}

export function resumeMission(id: number) {
  return request.post<any, ApiResult<MagMission>>(`${BASE}/${id}/resume`);
}

export function cancelMission(id: number) {
  return request.post<any, ApiResult<MagMission>>(`${BASE}/${id}/cancel`);
}
