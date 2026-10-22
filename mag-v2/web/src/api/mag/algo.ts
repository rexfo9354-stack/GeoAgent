import request from '@/utils/request';
import type { ApiResult } from '@/types/api';

/** 算法调度 bootstrap（流水线/指纹库/融合/场景/部署/仿真/外场） */
export function fetchAlgoBootstrap() {
  return request.get<any, ApiResult<Record<string, unknown>>>('/mag/algo/bootstrap');
}

/** 算法任务列表 */
export function listAlgoTasks(params: Record<string, unknown>) {
  return request.get<any, ApiResult<Record<string, unknown>>>('/mag/algo/task/list', { params });
}

/** 任务分片 */
export function fetchAlgoShards(id: number) {
  return request.get<any, ApiResult<unknown[]>>(`/mag/algo/task/${id}/shards`);
}

/** 任务质量报告 */
export function fetchAlgoQualityReport(id: number) {
  return request.get<any, ApiResult<Record<string, unknown>>>(`/mag/algo/task/${id}/quality-report`);
}

/** 算法调度（Python）bootstrap：任务/worker/实例 */
export function fetchPythonBootstrap() {
  return request.get<any, ApiResult<Record<string, unknown>>>('/mag/python/bootstrap');
}
