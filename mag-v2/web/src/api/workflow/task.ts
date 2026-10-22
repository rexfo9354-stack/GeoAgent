import request from '@/utils/request';
import type { ApiResult } from '@/types/api';
import type { PageResult } from '@/api/system/types';

export interface FlowTaskRow {
  id?: string;
  definitionName?: string;
  nodeName?: string;
  flowStatus?: string;
  createTime?: string;
  businessId?: string;
  [key: string]: unknown;
}

export interface FlowInstanceRow {
  id?: string;
  definitionName?: string;
  flowStatus?: string;
  createTime?: string;
  businessId?: string;
  [key: string]: unknown;
}

export function pageTaskWait(params: Record<string, unknown>) {
  return request.get<any, ApiResult<PageResult<FlowTaskRow>>>('/workflow/task/pageByTaskWait', { params });
}

export function pageInstanceRunning(params: Record<string, unknown>) {
  return request.get<any, ApiResult<PageResult<FlowInstanceRow>>>('/workflow/instance/pageByRunning', {
    params
  });
}

export function completeTask(data: { taskId: string | number; message?: string }) {
  return request.post<any, ApiResult<unknown>>('/workflow/task/completeTask', data);
}

export function backProcess(data: { taskId: string | number; nodeCode: string; message: string }) {
  return request.post<any, ApiResult<unknown>>('/workflow/task/backProcess', data);
}

export interface BackNode {
  nodeCode?: string;
  nodeName?: string;
}

export function getBackTaskNode(taskId: string | number, nodeCode: string) {
  return request.get<any, ApiResult<BackNode[]>>(
    `/workflow/task/getBackTaskNode/${taskId}/${encodeURIComponent(nodeCode)}`
  );
}
