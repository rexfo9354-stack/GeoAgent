import request from '@/utils/request';
import type { ApiResult } from '@/types/api';

export type DifySsoResult = {
  redirect: string;
  difyAccountId?: string;
  difyTenantId?: string;
  role?: string;
};

/** MAG 登录态换 Dify 控制台 Cookie，返回跳转地址 */
export function difySso() {
  return request.post<any, ApiResult<DifySsoResult>>('/mag/dify/sso');
}

export function difyLogout() {
  return request.post<any, ApiResult<void>>('/mag/dify/logout');
}
