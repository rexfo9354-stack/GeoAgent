import request from '@/utils/request';
import type { ApiResult } from '@/types/api';
import type { PageResult } from './types';

export interface MagTenant {
  id?: number;
  tenantCode: string;
  tenantName: string;
  status: string;
  contact?: string;
  remark?: string;
  createdAt?: string;
  updatedAt?: string;
}

export interface TenantLoginOption {
  id: number;
  tenantCode: string;
  tenantName: string;
}

export function listTenant(params: Record<string, unknown>) {
  return request.get<any, ApiResult<PageResult<MagTenant>>>('/system/tenant/list', { params });
}

export function getTenant(id: number) {
  return request.get<any, ApiResult<MagTenant>>(`/system/tenant/${id}`);
}

export function addTenant(data: MagTenant) {
  return request.post<any, ApiResult<void>>('/system/tenant', data);
}

export function updateTenant(data: MagTenant) {
  return request.put<any, ApiResult<void>>('/system/tenant', data);
}

export function delTenant(ids: number | number[]) {
  const idStr = Array.isArray(ids) ? ids.join(',') : String(ids);
  return request.delete<any, ApiResult<void>>(`/system/tenant/${idStr}`);
}

export function fetchLoginTenants() {
  return request.get<any, ApiResult<TenantLoginOption[]>>('/auth/tenants');
}

export function switchTenant(tenantId: number) {
  return request.post<any, ApiResult<void>>('/auth/switch-tenant', { tenantId });
}
