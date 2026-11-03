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

/* ========== 任务空域（airspace，/mag/spatial/airspace/*） ========== */

export interface AirspaceObject {
  id: number;
  objType: string;
  projectId: number;
  name: string;
  code?: string;
  geometry: string;
  altitudeMin?: number | null;
  altitudeMax?: number | null;
  attrs?: string;
  status: string;
}

export interface AirspaceStats {
  total: number;
  restrictCount: number;
  flyableCount: number;
  byType: Record<string, number>;
}

export interface AirspaceConflictItem {
  objectId: number;
  objType: string;
  name: string;
  intersectType: string;
  altitudeMin?: number | null;
  altitudeMax?: number | null;
  altitudeChecked?: boolean;
}

export interface AirspaceConflictResult {
  hasConflict: boolean;
  conflicts: AirspaceConflictItem[];
}

export interface AirspaceRouteCheckRow extends AirspaceConflictResult {
  routeId: number;
  routeName: string;
  altitudeMin?: number | null;
  altitudeMax?: number | null;
}

/** 空域列表（限制类 + 可飞类，含高度范围） */
export function listAirspaces(params?: { projectId?: number }) {
  return request.get<any, ApiResult<AirspaceObject[]>>('/mag/spatial/airspace/list', { params });
}

/** 空域统计（按类型计数 + 限制/可飞汇总） */
export function airspaceStats(params?: { projectId?: number }) {
  return request.get<any, ApiResult<AirspaceStats>>('/mag/spatial/airspace/stats', { params });
}

/** 3D 空域冲突判定：geometry + altitudeMin/altitudeMax（米），带高度时启用垂直相交过滤 */
export function airspaceConflictCheck(body: {
  projectId?: number;
  geometry: Record<string, unknown>;
  altitudeMin?: number | null;
  altitudeMax?: number | null;
}) {
  return request.post<any, ApiResult<AirspaceConflictResult>>('/mag/spatial/airspace/conflict-check', body);
}

/** 任务航线批量空域核查（项目下 mission_route 逐一按自身高度范围检测） */
export function airspaceRouteCheck(params?: { projectId?: number }) {
  return request.get<any, ApiResult<AirspaceRouteCheckRow[]>>('/mag/spatial/airspace/route-check', { params });
}
