import request from '@/utils/request';
import type { ApiResult } from '@/types/api';
import type { MagAlarm, PageResult } from './types';

export function listAlarms(params: Record<string, unknown>) {
  return request.get<any, ApiResult<PageResult<MagAlarm>>>('/mag/alarm/list', { params });
}

export function ackAlarm(id: number) {
  return request.post<any, ApiResult<MagAlarm>>(`/mag/alarm/${id}/ack`);
}
