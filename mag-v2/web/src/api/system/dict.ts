import request from '@/utils/request';
import type { ApiResult } from '@/types/api';
import type { PageResult, SysDictData, SysDictType } from './types';

/* ---------------- 字典类型 ---------------- */

export function listDictType(params: Record<string, unknown>) {
  return request.get<any, ApiResult<PageResult<SysDictType>>>('/system/dict/type/list', { params });
}

export function getDictType(dictId: string) {
  return request.get<any, ApiResult<SysDictType>>(`/system/dict/type/${dictId}`);
}

export function addDictType(data: SysDictType) {
  return request.post<any, ApiResult<void>>('/system/dict/type', data);
}

export function updateDictType(data: SysDictType) {
  return request.put<any, ApiResult<void>>('/system/dict/type', data);
}

export function delDictType(dictIds: string | string[]) {
  const ids = Array.isArray(dictIds) ? dictIds.join(',') : dictIds;
  return request.delete<any, ApiResult<void>>(`/system/dict/type/${ids}`);
}

/* ---------------- 字典数据 ---------------- */

export function listDictData(params: Record<string, unknown>) {
  return request.get<any, ApiResult<PageResult<SysDictData>>>('/system/dict/data/list', { params });
}

export function getDictData(dictCode: string) {
  return request.get<any, ApiResult<SysDictData>>(`/system/dict/data/${dictCode}`);
}

export function addDictData(data: SysDictData) {
  return request.post<any, ApiResult<void>>('/system/dict/data', data);
}

export function updateDictData(data: SysDictData) {
  return request.put<any, ApiResult<void>>('/system/dict/data', data);
}

export function delDictData(dictCodes: string | string[]) {
  const codes = Array.isArray(dictCodes) ? dictCodes.join(',') : dictCodes;
  return request.delete<any, ApiResult<void>>(`/system/dict/data/${codes}`);
}
