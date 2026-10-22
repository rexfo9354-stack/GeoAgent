import request from '@/utils/request';
import type { ApiResult } from '@/types/api';
import type { MagGwConnection, MagTransfer, PageResult } from './types';

const GW = '/mag/gw';
const TR = '/mag/transfer';

export function listGwConnections(params: Record<string, unknown>) {
  return request.get<any, ApiResult<PageResult<MagGwConnection>>>(`${GW}/list`, { params });
}

export function getGwConnection(id: number) {
  return request.get<any, ApiResult<MagGwConnection>>(`${GW}/${id}`);
}

export function addGwConnection(data: Partial<MagGwConnection>) {
  return request.post<any, ApiResult<MagGwConnection>>(GW, data);
}

export function updateGwConnection(data: Partial<MagGwConnection>) {
  return request.put<any, ApiResult<MagGwConnection>>(GW, data);
}

export function delGwConnection(ids: number | string) {
  return request.delete<any, ApiResult<void>>(`${GW}/${ids}`);
}

export function listTransfers(params: Record<string, unknown>) {
  return request.get<any, ApiResult<PageResult<MagTransfer>>>(`${TR}/list`, { params });
}

export function getTransfer(id: number) {
  return request.get<any, ApiResult<MagTransfer>>(`${TR}/${id}`);
}

export function addTransfer(data: Partial<MagTransfer>) {
  return request.post<any, ApiResult<MagTransfer>>(TR, data);
}

export function updateTransfer(data: Partial<MagTransfer>) {
  return request.put<any, ApiResult<MagTransfer>>(TR, data);
}

export function delTransfer(ids: number | string) {
  return request.delete<any, ApiResult<void>>(`${TR}/${ids}`);
}

/** 网关实时摘要（/mag/gateway/live/summary） */
export function fetchGatewayLiveSummary() {
  return request.get<any, ApiResult<Record<string, unknown>>>('/mag/gateway/live/summary');
}
