import type Map from 'ol/Map';
import { fromLonLat, toLonLat } from 'ol/proj';

/** 与 OpenLayers / Cesium 互通的视图快照（WGS84）。 */
export type DualViewState = {
  lon: number;
  lat: number;
  zoom: number;
  /** 可视范围 [west, south, east, north]，可选 */
  extentLonLat?: [number, number, number, number];
  widthPx?: number;
  height?: number;
  heading?: number;
  pitch?: number;
  /** 为 true 时 apply 到 Cesium 只改中心，保留当前相机高度 */
  keepHeight?: boolean;
};

const EARTH_CIRCUMFERENCE = 40075016.686;
const TILE_SIZE = 256;
const FOVY = (60 * Math.PI) / 180;

/** OL zoom → Cesium 相机高度（米），按竖直俯视近似。 */
export function olZoomToCameraHeight(zoom: number, lat: number, viewportWidthPx: number): number {
  const w = Math.max(64, viewportWidthPx || 512);
  const resolution =
    (EARTH_CIRCUMFERENCE * Math.cos((lat * Math.PI) / 180)) / (TILE_SIZE * Math.pow(2, zoom));
  const visibleWidthM = resolution * w;
  return Math.max(80, visibleWidthM / 2 / Math.tan(FOVY / 2));
}

/** Cesium 高度 → OL zoom。 */
export function cameraHeightToOlZoom(height: number, lat: number, viewportWidthPx: number): number {
  const w = Math.max(64, viewportWidthPx || 512);
  const h = Math.max(80, height);
  const visibleWidthM = 2 * h * Math.tan(FOVY / 2);
  const resolution = visibleWidthM / w;
  const cosLat = Math.max(0.05, Math.cos((lat * Math.PI) / 180));
  const zoom = Math.log2(EARTH_CIRCUMFERENCE * cosLat / (TILE_SIZE * resolution));
  if (!Number.isFinite(zoom)) return 11;
  return Math.min(18, Math.max(3, zoom));
}

export function captureOlViewState(map: Map): DualViewState | null {
  const view = map.getView();
  const center = view.getCenter();
  const size = map.getSize();
  if (!center || !size || size[0] < 8 || size[1] < 8) return null;
  const [lon, lat] = toLonLat(center);
  const extent = view.calculateExtent(size);
  const sw = toLonLat([extent[0], extent[1]]);
  const ne = toLonLat([extent[2], extent[3]]);
  return {
    lon,
    lat,
    zoom: view.getZoom() ?? 11,
    widthPx: size[0],
    extentLonLat: [sw[0], sw[1], ne[0], ne[1]],
    height: olZoomToCameraHeight(view.getZoom() ?? 11, lat, size[0])
  };
}

export function applyViewStateToOl(map: Map, state: DualViewState, _animate = false): void {
  const view = map.getView();
  const curCenter = view.getCenter();
  if (curCenter) {
    const [clon, clat] = toLonLat(curCenter);
    if (Math.abs(clon - state.lon) < 5e-5 && Math.abs(clat - state.lat) < 5e-5) {
      // 中心未变：不要 setCenter，避免无意义 moveend → 再推 Cesium
      return;
    }
  }
  // 只改中心，不碰 zoom（双屏两侧窗宽不同，缩放各自独立）
  view.setCenter(fromLonLat([state.lon, state.lat]));
}

/** 两次视图快照是否足够接近（避免浮点换算来回抖）。 */
export function viewsNearlyEqual(a: DualViewState | null, b: DualViewState | null): boolean {
  if (!a || !b) return false;
  const dLon = Math.abs(a.lon - b.lon);
  const dLat = Math.abs(a.lat - b.lat);
  // 中心足够近即视为相同（缩放由两侧各自维护）
  return dLon < 5e-5 && dLat < 5e-5;
}

/**
 * 双向同步锁：一方驱动时忽略另一方的回声事件。
 * 冷却期内两侧事件都挡（含本侧回声），避免 OL↔Cesium 高度/zoom 换算死循环。
 */
export function createViewSyncGate(cooldownMs = 480) {
  let source: 'ol' | 'cesium' | null = null;
  let until = 0;
  let last: DualViewState | null = null;

  return {
    begin(from: 'ol' | 'cesium', state?: DualViewState | null) {
      source = from;
      until = performance.now() + cooldownMs;
      if (state) last = { ...state };
    },
    /** 冷却期内一律挡，打断互推；过期后放行。 */
    blocked(_from: 'ol' | 'cesium') {
      if (performance.now() > until) {
        source = null;
        return false;
      }
      return source != null;
    },
    /** 与上次已同步状态几乎相同则跳过。 */
    redundant(state: DualViewState | null) {
      return viewsNearlyEqual(last, state);
    },
    remember(state: DualViewState | null) {
      if (state) last = { ...state };
    },
    end() {
      // 保留 until
    }
  };
}
