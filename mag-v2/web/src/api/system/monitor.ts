import request from '@/utils/request';
import type { ApiResult } from '@/types/api';
import type { LoginInfo, OnlineUser, OperLog, PageResult } from './types';

/* ---------------- 在线用户 ---------------- */

export function listOnline(params: Record<string, unknown> = {}) {
  return request.get<any, ApiResult<PageResult<OnlineUser>>>('/monitor/online/list', { params });
}

/** 强退：tokenId 即在线用户列表的 tokenId */
export function forceLogout(tokenId: string) {
  return request.delete<any, ApiResult<void>>(`/monitor/online/${tokenId}`);
}

/* ---------------- 操作日志 ---------------- */

export function listOperlog(params: Record<string, unknown>) {
  return request.get<any, ApiResult<PageResult<OperLog>>>('/monitor/operlog/list', { params });
}

export function delOperlog(operIds: string | string[]) {
  const ids = Array.isArray(operIds) ? operIds.join(',') : operIds;
  return request.delete<any, ApiResult<void>>(`/monitor/operlog/${ids}`);
}

export function cleanOperlog() {
  return request.delete<any, ApiResult<void>>('/monitor/operlog/clean');
}

/* ---------------- 登录日志（注意路径大小写：loginInfo） ---------------- */

export function listLoginInfo(params: Record<string, unknown>) {
  return request.get<any, ApiResult<PageResult<LoginInfo>>>('/monitor/loginInfo/list', { params });
}

export function delLoginInfo(infoIds: string | string[]) {
  const ids = Array.isArray(infoIds) ? infoIds.join(',') : infoIds;
  return request.delete<any, ApiResult<void>>(`/monitor/loginInfo/${ids}`);
}

export function cleanLoginInfo() {
  return request.delete<any, ApiResult<void>>('/monitor/loginInfo/clean');
}
