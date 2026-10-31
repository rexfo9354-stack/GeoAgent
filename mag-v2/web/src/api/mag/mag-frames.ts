import request from '@/utils/request';
import type { ApiResult } from '@/types/api';

/** 对齐后的磁测帧（含 GNSS 位置） */
export type AlignedMagFrameDto = {
  id?: number;
  deviceId?: number;
  taskId?: number;
  ts?: string;
  magX?: number | null;
  magY?: number | null;
  magZ?: number | null;
  quality?: number | null;
  lat?: number | null;
  lon?: number | null;
  alt?: number | null;
  fix?: number | null;
  gnssDeltaMs?: number | null;
};

/** GET /mag/stream/mag-frames/magnetic */
export function fetchAlignedMagFrames(params: {
  sn: string;
  start: string;
  end: string;
  toleranceMs?: number;
  limit?: number;
}) {
  return request.get<any, ApiResult<AlignedMagFrameDto[]>>('/mag/stream/mag-frames/magnetic', {
    params
  });
}
