import request from '@/utils/request';
import type { ApiResult } from '@/types/api';

/** 航点照片元数据（文件走鉴权端点按需取 Blob） */
export interface WaypointPhoto {
  id: number;
  missionId: number;
  waypointIndex: number;
  deviceId?: number | null;
  fileName: string;
  contentType: string;
  fileSize: number;
  sha256: string;
  capturedAt?: string | null;
  lon?: number | null;
  lat?: number | null;
  altitude?: number | null;
  remark?: string | null;
  createdBy?: string | null;
  createdAt?: string | null;
}

export interface WaypointPhotoUploadPayload {
  missionId: number;
  waypointIndex?: number;
  deviceId?: number | null;
  lon?: number | null;
  lat?: number | null;
  altitude?: number | null;
  capturedAt?: string | null;
  remark?: string | null;
}

/** 按任务（可选航点）查询照片 */
export function fetchWaypointPhotos(params: { missionId: number; waypointIndex?: number }) {
  return request.get<any, ApiResult<WaypointPhoto[]>>('/mag/waypoint-photo/list', { params });
}

/** 上传照片（multipart，服务端校验 MIME/大小并计算 SHA-256） */
export function uploadWaypointPhoto(file: File, payload: WaypointPhotoUploadPayload) {
  const fd = new FormData();
  fd.append('file', file);
  Object.entries(payload).forEach(([key, value]) => {
    if (value !== undefined && value !== null && value !== '') {
      fd.append(key, String(value));
    }
  });
  return request.post<any, ApiResult<WaypointPhoto>>('/mag/waypoint-photo/upload', fd, {
    timeout: 120000
  });
}

/** 删除照片（同时删除磁盘文件） */
export function deleteWaypointPhoto(id: number) {
  return request.delete<any, ApiResult<void>>(`/mag/waypoint-photo/${id}`);
}

/** 取照片二进制（带 token，供 Object URL 展示） */
export function fetchWaypointPhotoBlob(id: number) {
  return request.get<any, Blob>(`/mag/waypoint-photo/file/${id}`, {
    responseType: 'blob'
  });
}
