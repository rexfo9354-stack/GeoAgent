import request from '@/utils/request';
import type { ApiResult, RouterVo } from '@/types/api';
import type { SysMenu, TreeNode } from './types';

/** 当前登录用户的 RBAC 菜单/路由树（按角色过滤） */
export function getRouters() {
  return request.get<any, ApiResult<RouterVo[]>>('/system/menu/getRouters');
}

/** 菜单列表（树形，data 直接是数组） */
export function listMenu(params: Record<string, unknown> = {}) {
  return request.get<any, ApiResult<SysMenu[]>>('/system/menu/list', { params });
}

export function getMenu(menuId: string) {
  return request.get<any, ApiResult<SysMenu>>(`/system/menu/${menuId}`);
}

export function addMenu(data: SysMenu) {
  return request.post<any, ApiResult<void>>('/system/menu', data);
}

export function updateMenu(data: SysMenu) {
  return request.put<any, ApiResult<void>>('/system/menu', data);
}

export function delMenu(menuId: string) {
  return request.delete<any, ApiResult<void>>(`/system/menu/${menuId}`);
}

/** 上级菜单下拉树 */
export function menuTreeselect() {
  return request.get<any, ApiResult<TreeNode[]>>('/system/menu/treeselect');
}
