import request from '@/utils/request';
import type { ApiResult } from '@/types/api';
import type { PageResult, SysRole } from './types';

export function listRole(params: Record<string, unknown>) {
  return request.get<any, ApiResult<PageResult<SysRole>>>('/system/role/list', { params });
}

export function getRole(roleId: string) {
  return request.get<any, ApiResult<SysRole>>(`/system/role/${roleId}`);
}

export function addRole(data: SysRole) {
  return request.post<any, ApiResult<void>>('/system/role', data);
}

export function updateRole(data: SysRole) {
  return request.put<any, ApiResult<void>>('/system/role', data);
}

export function delRole(roleIds: string | string[]) {
  const ids = Array.isArray(roleIds) ? roleIds.join(',') : roleIds;
  return request.delete<any, ApiResult<void>>(`/system/role/${ids}`);
}

export function changeRoleStatus(roleId: string, status: string) {
  return request.put<any, ApiResult<void>>('/system/role/changeStatus', { roleId, status });
}

/** 角色下拉（新增用户时选角色） */
export function roleOptionselect() {
  return request.get<any, ApiResult<SysRole[]>>('/system/role/optionselect');
}

/** 角色的菜单权限树：data = { checkedKeys, menus } */
export function roleMenuTreeselect(roleId: string) {
  return request.get<any, ApiResult<{ checkedKeys: string[]; menus: unknown[] }>>(
    `/system/menu/roleMenuTreeselect/${roleId}`
  );
}

/** 修改角色权限（菜单权限 + 数据权限）——注意不是 PUT /system/role */
export function updateRolePermission(data: SysRole) {
  return request.put<any, ApiResult<void>>('/system/role/permission', data);
}

