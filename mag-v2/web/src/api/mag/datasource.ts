import request from '@/utils/request';
import type { ApiResult } from '@/types/api';
import type { MagDataSource, PageResult } from './types';

const BASE = '/mag/datasource';

export function listDataSources(params: Record<string, unknown>) {
  return request.get<any, ApiResult<PageResult<MagDataSource>>>(`${BASE}/list`, { params });
}

export function getDataSource(id: number) {
  return request.get<any, ApiResult<MagDataSource>>(`${BASE}/${id}`);
}

export function addDataSource(data: Partial<MagDataSource>) {
  return request.post<any, ApiResult<MagDataSource>>(BASE, data);
}

export function updateDataSource(data: Partial<MagDataSource>) {
  return request.put<any, ApiResult<MagDataSource>>(BASE, data);
}

export function delDataSource(ids: number | string) {
  return request.delete<any, ApiResult<void>>(`${BASE}/${ids}`);
}

/** 数据源 bootstrap（含实时探活） */
export function fetchDatasourceBootstrap() {
  return request.get<any, ApiResult<Record<string, unknown>>>('/mag/datasource/bootstrap');
}
