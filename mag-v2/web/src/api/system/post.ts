import request from '@/utils/request';
import type { ApiResult } from '@/types/api';
import type { PageResult, SysPost } from './types';

export function listPost(params: Record<string, unknown>) {
  return request.get<any, ApiResult<PageResult<SysPost>>>('/system/post/list', { params });
}

export function getPost(postId: string) {
  return request.get<any, ApiResult<SysPost>>(`/system/post/${postId}`);
}

export function addPost(data: SysPost) {
  return request.post<any, ApiResult<void>>('/system/post', data);
}

export function updatePost(data: SysPost) {
  return request.put<any, ApiResult<void>>('/system/post', data);
}

export function delPost(postIds: string | string[]) {
  const ids = Array.isArray(postIds) ? postIds.join(',') : postIds;
  return request.delete<any, ApiResult<void>>(`/system/post/${ids}`);
}
