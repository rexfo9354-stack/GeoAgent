import request from '@/utils/request';
import type { ApiResult } from '@/types/api';
import type { MagAuditLog, PageResult } from './types';

export function listAuditLogs(params: Record<string, string | number>) {
  return request.get<any, ApiResult<PageResult<MagAuditLog>>>('/mag/audit/list', { params });
}
