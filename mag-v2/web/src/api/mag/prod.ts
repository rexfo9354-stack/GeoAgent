import request from '@/utils/request';
import type { ApiResult } from '@/types/api';
import type { MagProdJob, MagProdNode, PageResult } from './types';

const BASE = '/mag/prod';

export function listProdJobs(params: Record<string, unknown>) {
  return request.get<any, ApiResult<PageResult<MagProdJob>>>(`${BASE}/job/list`, { params });
}

export function addProdJob(data: Partial<MagProdJob>) {
  return request.post<any, ApiResult<MagProdJob>>(`${BASE}/job`, data);
}

export function updateProdJob(data: Partial<MagProdJob>) {
  return request.put<any, ApiResult<MagProdJob>>(`${BASE}/job`, data);
}

export function retryProdJob(id: number) {
  return request.post<any, ApiResult<MagProdJob>>(`${BASE}/job/${id}/retry`);
}

export function abortProdJob(id: number) {
  return request.post<any, ApiResult<MagProdJob>>(`${BASE}/job/${id}/abort`);
}

export function listProdNodes() {
  return request.get<any, ApiResult<MagProdNode[]>>(`${BASE}/nodes`);
}
