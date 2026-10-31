import TileLayer from 'ol/layer/Tile';
import XYZ from 'ol/source/XYZ';
import TileWMS from 'ol/source/TileWMS';
import WMTS from 'ol/source/WMTS';
import WMTSTileGrid from 'ol/tilegrid/WMTS';
import { get as getProjection } from 'ol/proj';
import { getTopLeft, getWidth } from 'ol/extent';

/** 可选底图：暗色 / 影像 / 街道 / 无底图 */
export type BaseMapKind = 'dark' | 'imagery' | 'street' | 'none';

/** 与 public/pp/map-ol.js 同一套 Esri 暗色底图 */
export function createEsriBaseLayer() {
  return new TileLayer({
    source: new XYZ({
      url: 'https://server.arcgisonline.com/ArcGIS/rest/services/Canvas/World_Dark_Gray_Base/MapServer/tile/{z}/{y}/{x}',
      attributions: 'Tiles © Esri',
      maxZoom: 16
    }),
    zIndex: 0
  });
}

const BASE_MAP_URL: Record<Exclude<BaseMapKind, 'none'>, string> = {
  dark: 'https://server.arcgisonline.com/ArcGIS/rest/services/Canvas/World_Dark_Gray_Base/MapServer/tile/{z}/{y}/{x}',
  imagery: 'https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}',
  street: 'https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/{z}/{y}/{x}'
};

/** 二维底图按类型创建；none 返回 null（不挂底图层） */
export function createBaseLayer(kind: BaseMapKind): TileLayer | null {
  if (kind === 'none') return null;
  return new TileLayer({
    source: new XYZ({
      url: BASE_MAP_URL[kind],
      attributions: 'Tiles © Esri',
      maxZoom: 16
    }),
    zIndex: 0
  });
}

/** GeoServer WMS：覆盖/航迹/空间对象（nginx /geoserver → :8081） */
export function createMagWmsLayer(visible = true) {
  return new TileLayer({
    source: new TileWMS({
      url: '/geoserver/wms',
      params: {
        LAYERS: 'mag:coverage,mag:track,mag:spatial,mag:spatial_line,mag:spatial_pt',
        TILED: true,
        FORMAT: 'image/png'
      },
      serverType: 'geoserver',
      crossOrigin: 'anonymous',
      transition: 0
    }),
    opacity: 0.55,
    visible,
    zIndex: 1
  });
}

/** GeoServer GWC WMTS：mag:coverage / EPSG:900913 */
export function createMagWmtsLayer(visible = false) {
  const projection = getProjection('EPSG:3857');
  if (!projection) {
    throw new Error('EPSG:3857 不可用');
  }
  const projectionExtent = projection.getExtent();
  const size = getWidth(projectionExtent) / 256;
  const resolutions: number[] = [];
  const matrixIds: string[] = [];
  for (let z = 0; z < 14; z++) {
    resolutions[z] = size / Math.pow(2, z);
    matrixIds[z] = `EPSG:900913:${z}`;
  }
  return new TileLayer({
    source: new WMTS({
      url: '/geoserver/gwc/service/wmts',
      layer: 'mag:coverage',
      matrixSet: 'EPSG:900913',
      format: 'image/png',
      projection,
      tileGrid: new WMTSTileGrid({
        origin: getTopLeft(projectionExtent),
        resolutions,
        matrixIds
      }),
      style: '',
      wrapX: true
    }),
    opacity: 0.5,
    visible,
    zIndex: 2
  });
}
