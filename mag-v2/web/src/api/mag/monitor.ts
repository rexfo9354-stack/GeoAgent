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

export type SpaceWeather = {
  latestKp?: number | null;
  maxKpRecent?: number | null;
  stormWindow?: boolean | null;
  observedAt?: string | null;
  note?: string | null;
  error?: string | null;
};

export function fetchSpaceWeather() {
  return request.get<any, ApiResult<SpaceWeather>>('/mag/monitor/space-weather');
}
