/**
 * 卫星/底图瓦片源（国内优先高德卫星；Esri 备用；谷歌常不可达）
 * Cesium / OpenLayers 共用 URL 模板。
 */

export type ImagerySourceId = 'gaode' | 'esri' | 'google' | 'dark' | 'street';

export type ImagerySource = {
  id: ImagerySourceId;
  label: string;
  /** UrlTemplate：{z}/{x}/{y} 或 {z}/{y}/{x}；高德用 {s} 子域 */
  url: string;
  subdomains?: string[];
  maximumLevel: number;
  credit: string;
  /** Esri XYZ 为 z/y/x；其余多为 z/x/y */
  order: 'zxy' | 'zyx';
};

/** 「影像」模式候选：按顺序尝试，失败自动下一个 */
export const SATELLITE_CANDIDATES: ImagerySource[] = [
  {
    id: 'gaode',
    label: '高德卫星',
    url: 'https://webst0{s}.is.autonavi.com/appmaptile?style=6&x={x}&y={y}&z={z}',
    subdomains: ['1', '2', '3', '4'],
    maximumLevel: 18,
    credit: 'Gaode',
    order: 'zxy'
  },
  {
    id: 'esri',
    label: 'Esri 卫星',
    url: 'https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}',
    maximumLevel: 16,
    credit: 'Tiles © Esri',
    order: 'zyx'
  },
  {
    id: 'google',
    label: '谷歌卫星',
    url: 'https://mt{s}.google.com/vt/lyrs=s&x={x}&y={y}&z={z}',
    subdomains: ['0', '1', '2', '3'],
    maximumLevel: 20,
    credit: 'Google',
    order: 'zxy'
  }
];

export const BASE_MAP_SOURCES: Record<'dark' | 'street', ImagerySource> = {
  dark: {
    id: 'dark',
    label: '暗色',
    url: 'https://server.arcgisonline.com/ArcGIS/rest/services/Canvas/World_Dark_Gray_Base/MapServer/tile/{z}/{y}/{x}',
    maximumLevel: 16,
    credit: 'Tiles © Esri',
    order: 'zyx'
  },
  street: {
    id: 'street',
    label: '街道',
    url: 'https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/{z}/{y}/{x}',
    maximumLevel: 16,
    credit: 'Tiles © Esri',
    order: 'zyx'
  }
};

/** OpenLayers XYZ：优先高德卫星 */
export function olImageryUrl(): string {
  return SATELLITE_CANDIDATES[0].url.replace('{s}', '1');
}
