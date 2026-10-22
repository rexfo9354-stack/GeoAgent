import request from '@/utils/request';
import type { ApiResult } from '@/types/api';
import type { SysDept } from './types';

export function listDept(params?: Record<string, unknown>) {
  return request.get<any, ApiResult<SysDept[]>>('/system/dept/list', { params });
}
