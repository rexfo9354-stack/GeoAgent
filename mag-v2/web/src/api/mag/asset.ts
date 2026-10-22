import request from '@/utils/request';
import type { ApiResult } from '@/types/api';
import type { MagCalib, MagCert, MagDeviceGroup, MagNavPoint, PageResult } from './types';

/* ---------- 标定（/mag/calib） ---------- */
const CALIB = '/mag/calib';

export function listCalibs(params: Record<string, unknown>) {
  return request.get<any, ApiResult<PageResult<MagCalib>>>(`${CALIB}/list`, { params });
}
export function getCalib(id: number) {
  return request.get<any, ApiResult<MagCalib>>(`${CALIB}/${id}`);
}
export function addCalib(data: Partial<MagCalib>) {
  return request.post<any, ApiResult<MagCalib>>(CALIB, data);
}
export function updateCalib(data: Partial<MagCalib>) {
  return request.put<any, ApiResult<MagCalib>>(CALIB, data);
}
export function delCalib(ids: number | string) {
  return request.delete<any, ApiResult<void>>(`${CALIB}/${ids}`);
}

/* ---------- 证书（/mag/cert） ---------- */
const CERT = '/mag/cert';

export function listCerts(params: Record<string, unknown>) {
  return request.get<any, ApiResult<PageResult<MagCert>>>(`${CERT}/list`, { params });
}
export function getCert(id: number) {
  return request.get<any, ApiResult<MagCert>>(`${CERT}/${id}`);
}
export function addCert(data: Partial<MagCert>) {
  return request.post<any, ApiResult<MagCert>>(CERT, data);
}
export function updateCert(data: Partial<MagCert>) {
  return request.put<any, ApiResult<MagCert>>(CERT, data);
}
export function delCert(ids: number | string) {
  return request.delete<any, ApiResult<void>>(`${CERT}/${ids}`);
}
export function revokeCert(ids: number | string, data?: Record<string, unknown>) {
  return request.post<any, ApiResult<void>>(`${CERT}/${ids}/revoke`, data ?? {});
}

/* ---------- 导航点位（/mag/nav） ---------- */
const NAV = '/mag/nav';

export function listNavPoints(params: Record<string, unknown>) {
  return request.get<any, ApiResult<PageResult<MagNavPoint>>>(`${NAV}/list`, { params });
}
export function getNavPoint(id: number) {
  return request.get<any, ApiResult<MagNavPoint>>(`${NAV}/${id}`);
}

/* ---------- 设备分组（/mag/group） ---------- */
const GROUP = '/mag/group';

export function listDeviceGroups(params: Record<string, unknown>) {
  return request.get<any, ApiResult<PageResult<MagDeviceGroup>>>(`${GROUP}/list`, { params });
}
export function getDeviceGroup(id: number) {
  return request.get<any, ApiResult<MagDeviceGroup>>(`${GROUP}/${id}`);
}
export function addDeviceGroup(data: Partial<MagDeviceGroup>) {
  return request.post<any, ApiResult<MagDeviceGroup>>(GROUP, data);
}
export function updateDeviceGroup(data: Partial<MagDeviceGroup>) {
  return request.put<any, ApiResult<MagDeviceGroup>>(GROUP, data);
}
export function delDeviceGroup(ids: number | string) {
  return request.delete<any, ApiResult<void>>(`${GROUP}/${ids}`);
}
