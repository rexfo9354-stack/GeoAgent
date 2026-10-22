import request from '@/utils/request';
import type { ApiResult } from '@/types/api';
import type { PageResult, SysUser, SysUserDetail, TreeNode } from './types';

export function listUser(params: Record<string, unknown>) {
  return request.get<any, ApiResult<PageResult<SysUser>>>('/system/user/list', { params });
}

/** 详情：data = { user, roles, posts, roleIds, postIds } */
export function getUser(userId: string) {
  return request.get<any, ApiResult<SysUserDetail>>(`/system/user/${userId}`);
}

export function addUser(data: SysUser) {
  return request.post<any, ApiResult<void>>('/system/user', data);
}

export function updateUser(data: SysUser) {
  return request.put<any, ApiResult<void>>('/system/user', data);
}

export function delUser(userIds: string | string[]) {
  const ids = Array.isArray(userIds) ? userIds.join(',') : userIds;
  return request.delete<any, ApiResult<void>>(`/system/user/${ids}`);
}

export function resetUserPwd(userId: string, password: string) {
  return request.put<any, ApiResult<void>>('/system/user/resetPwd', { userId, password });
}

export function changeUserStatus(userId: string, status: string) {
  return request.put<any, ApiResult<void>>('/system/user/changeStatus', { userId, status });
}

/** 用户页左侧部门树 */
export function userDeptTree() {
  return request.get<any, ApiResult<TreeNode[]>>('/system/user/deptTree');
}
