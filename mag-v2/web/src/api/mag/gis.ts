import request from '@/utils/request';
import type { ApiResult } from '@/types/api';
import type { GisTreeNode } from './types';
import type { Category } from './types.generated';

export function fetchGisTree() {
  return request.get<any, ApiResult<GisTreeNode[]>>('/mag/gis/tree');
}

/** GIS 大类目录（契约：generated Category/TypeItem） */
export function fetchGisTypes() {
  return request.get<any, ApiResult<Category[]>>('/mag/gis/types');
}

export function fetchSpatialList(params: Record<string, string | number>) {
  return request.get<any, ApiResult<{ rows: unknown[]; total: number }>>('/mag/spatial/list', { params });
}

export function fetchSpatialExport(params?: Record<string, string | number>) {
  return request.get<any, ApiResult<Record<string, unknown>>>('/mag/spatial/export', { params });
}

export interface SpatialSaveBody {
  id?: number;
  objType: string;
  projectId: number;
  name: string;
  code?: string;
  description?: string;
  geometry: string;
  altitudeMin?: number | null;
  altitudeMax?: number | null;
  attrs?: string;
  status?: string;
  createdBy?: string;
  updatedBy?: string;
}

export function createSpatial(body: SpatialSaveBody) {
  return request.post<any, ApiResult<SpatialSaveBody & { id: number }>>('/mag/spatial', body);
}

export function updateSpatial(body: SpatialSaveBody) {
  return request.put<any, ApiResult<SpatialSaveBody>>('/mag/spatial', body);
}

export function deleteSpatial(id: number) {
  return request.delete<any, ApiResult<void>>(`/mag/spatial/${id}`);
}
