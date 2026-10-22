import request from '@/utils/request';
import type { ApiResult } from '@/types/api';
import type { MagPlan, PageResult } from './types';
import type { MagPlanValidateVo } from './types.generated';

const BASE = '/mag/plan';

export function listPlans(params: Record<string, unknown>) {
  return request.get<any, ApiResult<PageResult<MagPlan>>>(`${BASE}/list`, { params });
}

export function latestPlan() {
  return request.get<any, ApiResult<MagPlan>>(`${BASE}/latest`);
}

export function getPlan(id: number) {
  return request.get<any, ApiResult<MagPlan>>(`${BASE}/${id}`);
}

export function addPlan(data: Partial<MagPlan>) {
  return request.post<any, ApiResult<MagPlan>>(BASE, data);
}

export function updatePlan(data: Partial<MagPlan>) {
  return request.put<any, ApiResult<MagPlan>>(BASE, data);
}

export function delPlan(ids: number | string) {
  return request.delete<any, ApiResult<void>>(`${BASE}/${ids}`);
}

/** 生成航线 */
export function generateRoute(id: number, data?: Record<string, unknown>) {
  return request.post<any, ApiResult<MagPlan>>(`${BASE}/${id}/generate-route`, data ?? {});
}

/** 校验航线（契约响应：MagPlanValidateVo 三重校验结果） */
export function validatePlan(id: number) {
  return request.post<any, ApiResult<MagPlanValidateVo>>(`${BASE}/${id}/validate`);
}

/** 提交（转任务） */
export function submitPlan(id: number) {
  return request.post<any, ApiResult<MagPlan>>(`${BASE}/${id}/submit`);
}
