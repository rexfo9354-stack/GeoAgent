import request from '@/utils/request';
import type { ApiResult } from '@/types/api';

export function fetchMonitorMetrics() {
  return request.get<any, ApiResult<Record<string, unknown>>>('/mag/monitor/metrics');
}

export function fetchTelemetryRecent(params?: Record<string, string | number>) {
  return request.get<any, ApiResult<{ items: unknown[]; pipelineReceived: number }>>(
    '/mag/monitor/telemetry/recent',
    { params }
  );
}

export function fetchGatewaySummary() {
  return request.get<any, ApiResult<Record<string, unknown>>>('/mag/gateway/live/summary');
}

export function fetchMonitorPositions() {
  return request.get<any, ApiResult<{ devices: Record<string, unknown>[] }>>('/mag/monitor/positions');
}
