import request from '@/utils/request';
import type { ApiResult } from '@/types/api';
import type { PageResult } from './types';

export interface SysNotice {
  noticeId?: string;
  noticeTitle?: string;
  noticeType?: string;
  noticeContent?: string;
  status?: string;
  createBy?: string;
  createTime?: string;
}

export function listNotice(params: Record<string, unknown>) {
  return request.get<any, ApiResult<PageResult<SysNotice>>>('/system/notice/list', { params });
}

export function getNotice(noticeId: string) {
  return request.get<any, ApiResult<SysNotice>>(`/system/notice/${noticeId}`);
}

export function addNotice(data: SysNotice) {
  return request.post<any, ApiResult<void>>('/system/notice', data);
}

export function updateNotice(data: SysNotice) {
  return request.put<any, ApiResult<void>>('/system/notice', data);
}

export function delNotice(noticeIds: string | string[]) {
  const ids = Array.isArray(noticeIds) ? noticeIds.join(',') : noticeIds;
  return request.delete<any, ApiResult<void>>(`/system/notice/${ids}`);
}
