import request from '@/utils/request';
import type { ApiResult } from '@/types/api';

/** 运维 bootstrap（服务健康 + 指标） */
export function fetchOpsBootstrap() {
  return request.get<any, ApiResult<Record<string, unknown>>>('/mag/ops/bootstrap');
}

/** 基础设施状态 */
export function fetchInfraStatus() {
  return request.get<any, ApiResult<Record<string, unknown>>>('/mag/infra/status');
}

/** GeoServer 图层同步 */
export function syncGeoserver() {
  return request.post<any, ApiResult<Record<string, unknown>>>('/mag/infra/geoserver/sync');
}

/** PostGIS 最近一次 MySQL→PG 同步状态 */
export function fetchPostgisSyncStatus() {
  return request.get<any, ApiResult<Record<string, unknown>>>('/mag/infra/postgis/sync-status');
}

/** 需求对照 bootstrap（清单 + 路由） */
export function fetchGapsBootstrap() {
  return request.get<any, ApiResult<Record<string, unknown>>>('/mag/gaps/bootstrap');
}

/** 需求跟踪状态更新（P3-2 双向同步：页面 → DB，导出脚本沉淀 seed） */
export function updateGapStatus(id: string, status: 'pending' | 'done' | 'deferred') {
  return request.post<any, ApiResult<Record<string, unknown>>>(`/mag/gaps/checklist/${id}/status`, { status });
}

