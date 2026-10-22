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

/** 接口管理 bootstrap（端点清单） */
export function fetchApiBootstrap() {
  return request.get<any, ApiResult<Record<string, unknown>>>('/mag/api/bootstrap');
}

/** 需求对照 bootstrap（清单 + 路由） */
export function fetchGapsBootstrap() {
  return request.get<any, ApiResult<Record<string, unknown>>>('/mag/gaps/bootstrap');
}

/** 数据中心 bootstrap */
export function fetchDataBootstrap() {
  return request.get<any, ApiResult<Record<string, unknown>>>('/mag/data/bootstrap');
}
