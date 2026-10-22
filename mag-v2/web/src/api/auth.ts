import request from '@/utils/request';
import type { ApiResult, LoginBody, LoginVo, UserMe } from '@/types/api';

export function login(data: LoginBody) {
  return request.post<any, ApiResult<LoginVo>>('/auth/login', data);
}

export function logout() {
  return request.post<any, ApiResult<void>>('/auth/logout');
}

export function fetchMe() {
  return request.get<any, ApiResult<UserMe>>('/auth/me');
}
