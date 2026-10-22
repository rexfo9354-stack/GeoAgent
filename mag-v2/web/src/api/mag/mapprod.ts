import request from '@/utils/request';
import type { ApiResult } from '@/types/api';
import type { MagCoverageCell, MagMapProduct, PageResult } from './types';

const BASE = '/mag/mapprod';

export function listMapProducts(params: Record<string, unknown>) {
  return request.get<any, ApiResult<PageResult<MagMapProduct>>>(`${BASE}/list`, { params });
}

export function getMapProduct(id: number) {
  return request.get<any, ApiResult<MagMapProduct>>(`${BASE}/${id}`);
}

export function addMapProduct(data: Partial<MagMapProduct>) {
  return request.post<any, ApiResult<MagMapProduct>>(BASE, data);
}

export function updateMapProduct(data: Partial<MagMapProduct>) {
  return request.put<any, ApiResult<MagMapProduct>>(BASE, data);
}

export function delMapProduct(ids: number | string) {
  return request.delete<any, ApiResult<void>>(`${BASE}/${ids}`);
}

export function publishMapProduct(id: number) {
  return request.post<any, ApiResult<MagMapProduct>>(`${BASE}/${id}/publish`);
}

export function grayMapProduct(id: number, data?: Record<string, unknown>) {
  return request.post<any, ApiResult<MagMapProduct>>(`${BASE}/${id}/gray`, data ?? {});
}

export function deprecateMapProduct(id: number, data?: Record<string, unknown>) {
  return request.post<any, ApiResult<MagMapProduct>>(`${BASE}/${id}/deprecate`, data ?? {});
}

export function retestMapProduct(id: number) {
  return request.post<any, ApiResult<MagMapProduct>>(`${BASE}/${id}/retest`);
}

/** 磁图产品 bootstrap（含发布历史） */
export function fetchMagmapBootstrap() {
  return request.get<any, ApiResult<Record<string, unknown>>>('/mag/magmap/bootstrap');
}

/** 覆盖率单元（/mag/coverage） */
export function listCoverage(params: Record<string, unknown>) {
  return request.get<any, ApiResult<PageResult<MagCoverageCell>>>('/mag/coverage/list', { params });
}

export function listCoverageByMap(magMapId: number) {
  return request.get<any, ApiResult<MagCoverageCell[]>>(`/mag/coverage/${magMapId}`);
}
