import request from '@/utils/request';
import type { ApiResult } from '@/types/api';
import type { PageResult, SysConfig } from './types';

export function listConfig(params: Record<string, unknown>) {
  return request.get<any, ApiResult<PageResult<SysConfig>>>('/system/config/list', { params });
}

export function getConfig(configId: string) {
  return request.get<any, ApiResult<SysConfig>>(`/system/config/${configId}`);
}

export function addConfig(data: SysConfig) {
  return request.post<any, ApiResult<void>>('/system/config', data);
}

export function updateConfig(data: SysConfig) {
  return request.put<any, ApiResult<void>>('/system/config', data);
}

export function delConfig(configIds: string | string[]) {
  const ids = Array.isArray(configIds) ? configIds.join(',') : configIds;
  return request.delete<any, ApiResult<void>>(`/system/config/${ids}`);
}
