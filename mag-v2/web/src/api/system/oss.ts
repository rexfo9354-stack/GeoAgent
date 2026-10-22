import request from '@/utils/request';
import type { ApiResult } from '@/types/api';
import type { PageResult } from './types';

export interface SysOss {
  ossId?: string;
  fileName?: string;
  originalName?: string;
  fileSuffix?: string;
  url?: string;
  createTime?: string;
  createBy?: string;
  service?: string;
}

export function listOss(params: Record<string, unknown>) {
  return request.get<any, ApiResult<PageResult<SysOss>>>('/resource/oss/list', { params });
}

export function delOss(ossIds: string | string[]) {
  const ids = Array.isArray(ossIds) ? ossIds.join(',') : ossIds;
  return request.delete<any, ApiResult<void>>(`/resource/oss/${ids}`);
}
