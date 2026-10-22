import request from '@/utils/request';
import type { ApiResult } from '@/types/api';
import type { MagDevice, PageResult } from './types';

export function listDevices(params: Record<string, unknown>) {
  return request.get<any, ApiResult<PageResult<MagDevice>>>('/mag/device/list', { params });
}
