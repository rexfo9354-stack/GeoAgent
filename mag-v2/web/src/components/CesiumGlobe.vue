<script setup lang="ts">
import { computed, nextTick, onMounted, onUnmounted, ref, watch } from 'vue';
import type { MagNavPoint } from '@/api/mag/types';
import type { LonLat } from '@/utils/gimbalFootprint';
import {
  ALTITUDE_STOPS,
  DELTAF_STOPS,
  SURFACE_STOPS,
  buildSurfaceMesh,
  decimateIndexed,
  finiteRange,
  gridIndexAt,
  gridZAt,
  localEnToLonLat,
  lonLatToLocalEn,
  rampCss,
  sampleColor,
  sampleGridBilinear,
  surfaceColorRange,
  type HomeRing,
  type MagSurfaceGrid,
  type TrackMarker
} from '@/utils/magScene';
import {
  cameraHeightToOlZoom,
  olZoomToCameraHeight,
  type DualViewState
} from '@/composables/useOlCesiumViewSync';
import { zoneAlertLabel, zoneAlertsAt, type ZoneAlertMesh } from '@/utils/zoneAlert';
import {
  BASE_MAP_SOURCES,
  SATELLITE_CANDIDATES,
  type ImagerySource
} from '@/config/imagery-providers';

export type FlightObserve = 'first' | 'third' | 'bird' | 'free';

export type FlightPreviewState = {
  enabled: boolean;
  lon: number;
  lat: number;
  alt: number;
  heading: number;
  observe: FlightObserve;
  pan: number;
  tilt: number;
  hfov: number;
  vfov: number;
  showFrustum: boolean;
  showPip: boolean;
  showLabels: boolean;
  footprint: LonLat[];
  /** 机载视角已扫过的地面足迹（历史多边形），用于高亮覆盖区 */
  sweptFootprints?: LonLat[][];
};

export type GlobeDevice = { lon: number; lat: number; sn: string; online?: boolean };
export type GlobeSpatial = {
  id?: number;
  name?: string;
  objType?: string;
  geometry: { type: string; coordinates: unknown };
  altitudeMin?: number;
  altitudeMax?: number;
  /** 走廊/航线宽度（米）；>0 时用 Cesium corridor 挤出 */
  widthM?: number;
  /** 圆形空域半径（米）；Point 几何 + radiusM>0 时渲染为圆柱空域 */
  radiusM?: number;
  /** 可选填充色（覆盖热力等专题） */
  color?: string;
  /** 任务航线等需要加粗的线 */
  emphasis?: boolean;
  projectId?: number;
  /** 业务分类（attrs.business），用于专题过滤 */
  business?: string;
  /** 场景分类（attrs.scenario） */
  scenario?: string;
};

/** 实时遥测驱动的实体（与回放预览 craft 相互独立） */
export type LiveCraftState = {
  enabled: boolean;
  lon: number;
  lat: number;
  alt: number;
  heading: number;
  sn: string;
  online?: boolean;
  /** 短时丢点后的航向外推 */
  estimated?: boolean;
  /** 超过外推窗口，停在最后实测点 */
  stalled?: boolean;
  ageSec?: number;
};

/** 剖面采样结果（A→B 双线性采样，供父组件画断面图） */
export type MagProfileData = {
  field: 'F' | 'deltaF';
  unit: string;
  /** anomaly=磁异常网格取值；altitude=没有磁异常数据，退化为地形高程剖面 */
  source: 'anomaly' | 'altitude';
  /** frames=沿剖面走廊取实测点；grid=从网格插值 */
  sampled: 'frames' | 'grid';
  /** 走廊半宽（m），仅 sampled=frames 时给出 */
  corridorM?: number;
  lengthM: number;
  /** 取值网格的格距（m），即剖面本身的物理分辨率 */
  cellM: number;
  lo: number;
  hi: number;
  a: { lon: number; lat: number };
  b: { lon: number; lat: number };
  /** dem：同一位置的色面高程（磁异常剖面时作为地形参照；高程剖面时为 null） */
  samples: Array<{ distM: number; value: number | null; dem?: number | null }>;
};

const RESTRICT_TYPES = new Set([
  'restricted_zone',
  'temp_restricted_zone',
  'military_zone',
  'safety_boundary',
  'em_sensitive_zone',
  'geo_fence'
]);

const props = withDefaults(
  defineProps<{
    replayPoints?: MagNavPoint[];
    replayIndex?: number;
    spatial?: GlobeSpatial[];
    devices?: GlobeDevice[];
    active?: boolean;
    /** 为 true 时上报相机变化（双屏同步用） */
    emitCamera?: boolean;
    flight?: FlightPreviewState | null;
    /** 显示球内地形/白膜工具条 */
    showToolBar?: boolean;
    /** 航迹着色。deltaF 时使用 trackScalars，对不上的点保持灰色 */
    trackColorMode?: 'altitude' | 'deltaF';
    /** 与 replayPoints 等长的 ΔF（nT）；null 表示该点没有对齐磁测 */
    trackScalars?: Array<number | null> | null;
    trackMarkers?: TrackMarker[];
    homeRing?: HomeRing | null;
    /** 回放时显示 Cesium 时间轴，拖动后发出 replaySeek */
    replayTimeline?: boolean;
    magGrid?: MagSurfaceGrid | null;
    /** 剖面专用取值网格（磁异常 ΔF）。省略时退回 magGrid（可能只是高程色面） */
    profileGrid?: MagSurfaceGrid | null;
    /** 剖面的实测磁异常点（lng/lat/ΔF）。给定时优先按"剖面走廊"直接取实测点 */
    profileFrames?: Array<{ lon: number; lat: number; value: number }> | null;
    /** 色面开关。关闭时父组件不传入 magGrid，工具条仍可再打开 */
    magSurfaceOn?: boolean;
    enableTrackColorToggle?: boolean;
    trackColorBusy?: boolean;
    /** 实时遥测实体（监控视图的设备定位驱动） */
    liveCraft?: LiveCraftState | null;
    /** GeoServer WMS 业务层。与二维地图同一组图层 */
    wmsOn?: boolean;
    /** GeoServer WMTS 覆盖格 */
    wmtsOn?: boolean;
  }>(),
  {
    replayPoints: () => [],
    replayIndex: 0,
    spatial: () => [],
    devices: () => [],
    active: true,
    emitCamera: false,
    flight: null,
    showToolBar: true,
    trackColorMode: 'altitude',
    trackScalars: null,
    trackMarkers: () => [],
    homeRing: null,
    replayTimeline: false,
    magGrid: null,
    profileGrid: null,
    profileFrames: null,
    magSurfaceOn: true,
    enableTrackColorToggle: false,
    trackColorBusy: false,
    liveCraft: null
  }
);

const emit = defineEmits<{
  cameraChange: [state: DualViewState];
  focusRegion: [id: number];
  cameraIdle: [orbit: { heading: number; pitch: number; height: number }];
  trackColor: [mode: 'altitude' | 'deltaF'];
  magSurface: [visible: boolean];
  replaySeek: [index: number];
  pickMarker: [marker: TrackMarker];
  snapshot: [];
  magProfile: [data: MagProfileData];
  /** 进入剖面模式时请求父组件准备磁异常网格（ΔF 需对齐磁测帧） */
  requestProfile: [];
}>();

const host = ref<HTMLDivElement | null>(null);
const pipHost = ref<HTMLDivElement | null>(null);
const timelineHost = ref<HTMLDivElement | null>(null);
const gridReadout = ref('');
const zoneAlertText = ref('');
const ready = ref(false);
const bootError = ref('');
const buildingOn = ref(false);
const buildingOpacityPct = ref(75);
const buildingBusy = ref(false);
const buildingHint = ref('');
const terrainOn = ref(false);
const terrainBusy = ref(false);
const terrainHint = ref('');
let viewer: import('cesium').Viewer | null = null;
let CesiumMod: typeof import('cesium') | null = null;
let booting = false;
let applyingExternal = false;
let removeCameraListener: (() => void) | null = null;
let cameraRaf = 0;
let managedEntities: import('cesium').Entity[] = [];
let buildingTileset: import('cesium').Cesium3DTileset | null = null;
let buildingFallback: import('cesium').Entity[] = [];
let flightDs: import('cesium').CustomDataSource | null = null;
let trackDs: import('cesium').CustomDataSource | null = null;
let lineDs: import('cesium').CustomDataSource | null = null;
let markerDs: import('cesium').CustomDataSource | null = null;
let magPrimitive: import('cesium').Primitive | null = null;
let zonePrims: import('cesium').Primitive[] = [];
let zoneSig = '';
let zoneAnimOff: (() => void) | null = null;
let magModelMatrix: import('cesium').Matrix4 | null = null;
let magGridLive: MagSurfaceGrid | null = null;
let replayTimeline: import('cesium').Timeline | null = null;
let removeClock: (() => void) | null = null;
let suppressClock = false;
let sweepDs: import('cesium').CustomDataSource | null = null;
/** 扫过覆盖单独一层。东向航段的四边形以前朝下，从上空看会被剔掉。 */
let sweepPrimitives: import('cesium').PrimitiveCollection | null = null;
let removeSweepOrder: (() => void) | null = null;
let labelDs: import('cesium').CustomDataSource | null = null;
/** 机体重用 + CallbackProperty，禁止每帧重建 */
let craftEntity: import('cesium').Entity | null = null;
let frustumPoly: import('cesium').Entity | null = null;
let frustumEdges: import('cesium').Entity | null = null;
let frustumRing: import('cesium').Entity | null = null;
let lastSweepLen = -1;
let trackSignature = '';
let pipViewer: import('cesium').Viewer | null = null;
let removeFollow: (() => void) | null = null;
let removeClick: (() => void) | null = null;
let posing = false;
/** 实时遥测实体（liveCraft 驱动），与回放预览 craft 分数据源、可同屏 */
let liveDs: import('cesium').CustomDataSource | null = null;
let liveCraftEntity: import('cesium').Entity | null = null;
const liveCraftBox = { on: false, lon: 0, lat: 0, alt: 80, heading: 0, sn: '', estimated: false, stalled: false };
/** 磁测剖面：色面上取 A/B 两点双线性采样 */
let profileDs: import('cesium').CustomDataSource | null = null;
let profilePts: Array<{ east: number; north: number }> = [];
/** 当前剖面折线实体（换网格重建时先移除，避免叠加多条） */
let profileLine: import('cesium').Entity | null = null;
const profileMode = ref(false);
const profileHint = ref('');

/** 可变位姿盒：preRender / CallbackProperty 直接读，不依赖每帧换 Entity */
const liveFlight = {
  enabled: false,
  lon: 0,
  lat: 0,
  alt: 80,
  heading: 0,
  observe: 'third' as FlightObserve,
  pan: 0,
  tilt: -55,
  hfov: 62,
  vfov: 48,
  showFrustum: true,
  showPip: false,
  footprint: [] as LonLat[]
};

/** 底图 / 空间对象分组 / 地形夸张（图层控制面板共享状态） */
export type BaseMapKind = 'dark' | 'imagery' | 'street' | 'none';
export type SpatialLayerState = { visible: boolean; opacity: number };

const baseMapKind = ref<BaseMapKind>('imagery');
const spatialLayerState = ref<Record<string, SpatialLayerState>>({});
const terrainExaggeration = ref(1);
let baseImageryLayer: import('cesium').ImageryLayer | null = null;
/** 卫星影像候选下标（失败时递增） */
let satelliteCandidateIdx = 0;
let imageryErrorHooked = false;

function makeUrlTemplateProvider(Cesium: typeof import('cesium'), src: ImagerySource) {
  return new Cesium.UrlTemplateImageryProvider({
    url: src.url,
    subdomains: src.subdomains,
    maximumLevel: src.maximumLevel,
    credit: src.credit
  });
}

function pickImagerySource(kind: Exclude<BaseMapKind, 'none'>): ImagerySource {
  if (kind === 'imagery') {
    const i = Math.min(Math.max(0, satelliteCandidateIdx), SATELLITE_CANDIDATES.length - 1);
    return SATELLITE_CANDIDATES[i];
  }
  return BASE_MAP_SOURCES[kind];
}

function hookImageryFallback(layer: import('cesium').ImageryLayer) {
  const provider = layer.imageryProvider as { errorEvent?: { addEventListener: (fn: () => void) => void } };
  if (!provider?.errorEvent || imageryErrorHooked) return;
  imageryErrorHooked = true;
  let failing = false;
  provider.errorEvent.addEventListener(() => {
    if (baseMapKind.value !== 'imagery' || failing) return;
    if (satelliteCandidateIdx >= SATELLITE_CANDIDATES.length - 1) return;
    failing = true;
    satelliteCandidateIdx += 1;
    console.warn('[CesiumGlobe] 卫星瓦片失败，切换备用源 →', SATELLITE_CANDIDATES[satelliteCandidateIdx]?.label);
    imageryErrorHooked = false;
    setBaseMap('imagery');
    failing = false;
  });
}

function layerState(objType?: string): SpatialLayerState {
  if (!objType) return { visible: true, opacity: 1 };
  return spatialLayerState.value[objType] ?? { visible: true, opacity: 1 };
}

function setBaseUrl() {
  (window as unknown as { CESIUM_BASE_URL: string }).CESIUM_BASE_URL = '/cesium/';
}

function waitForSize(el: HTMLElement, tries = 0): Promise<boolean> {
  if (el.clientWidth > 24 && el.clientHeight > 24) return Promise.resolve(true);
  if (tries > 40) return Promise.resolve(el.clientWidth > 0 && el.clientHeight > 0);
  return new Promise((resolve) => {
    requestAnimationFrame(() => {
      void waitForSize(el, tries + 1).then(resolve);
    });
  });
}

async function boot() {
  if (!props.active || !host.value || viewer || booting) return;
  booting = true;
  bootError.value = '';
  setBaseUrl();
  try {
    await waitForSize(host.value);
    if (!host.value) return;
    const Cesium = await import('cesium');
    CesiumMod = Cesium;
    await import('cesium/Build/Cesium/Widgets/widgets.css');
    const ionTok = String(
      (window as unknown as { CESIUM_ION_TOKEN?: string }).CESIUM_ION_TOKEN ||
        import.meta.env.VITE_CESIUM_ION_TOKEN ||
        ''
    );
    Cesium.Ion.defaultAccessToken = ionTok;
    satelliteCandidateIdx = 0;
    imageryErrorHooked = false;
    const bootSrc = pickImagerySource(baseMapKind.value === 'none' ? 'imagery' : baseMapKind.value);
    const baseImagery = new Cesium.ImageryLayer(makeUrlTemplateProvider(Cesium, bootSrc));
    viewer = new Cesium.Viewer(host.value, {
      animation: false,
      timeline: false,
      geocoder: false,
      homeButton: false,
      sceneModePicker: true,
      baseLayerPicker: false,
      navigationHelpButton: false,
      fullscreenButton: false,
      infoBox: false,
      selectionIndicator: false,
      terrainProvider: new Cesium.EllipsoidTerrainProvider(),
      baseLayer: baseImagery
    });
    baseImageryLayer = baseImagery;
    if (baseMapKind.value === 'imagery') hookImageryFallback(baseImagery);
    else if (baseMapKind.value !== 'none') setBaseMap(baseMapKind.value);
    console.info('[CesiumGlobe] 底图 →', bootSrc.label);
    if (terrainExaggeration.value !== 1) {
      viewer.scene.verticalExaggeration = terrainExaggeration.value;
    }
    viewer.scene.globe.depthTestAgainstTerrain = false;
    // 关掉惯性，避免一次滚轮/联动后相机继续“自己放大”
    const ssc = viewer.scene.screenSpaceCameraController;
    ssc.inertiaZoom = 0;
    ssc.inertiaTranslate = 0;
    ssc.inertiaSpin = 0;
    viewer.imageryLayers.addImageryProvider(
      new Cesium.WebMapServiceImageryProvider({
        url: '/geoserver/wms',
        layers: 'mag:coverage,mag:track,mag:spatial,mag:spatial_line,mag:spatial_pt',
        parameters: { transparent: true, format: 'image/png' }
      })
    );
    viewer.camera.setView({
      destination: Cesium.Cartesian3.fromDegrees(121.47, 31.23, 28000)
    });
    flightDs = new Cesium.CustomDataSource('flight-preview');
    trackDs = new Cesium.CustomDataSource('flight-track');
    lineDs = new Cesium.CustomDataSource('flight-line');
    markerDs = new Cesium.CustomDataSource('track-markers');
    sweepDs = new Cesium.CustomDataSource('flight-sweep');
    labelDs = new Cesium.CustomDataSource('region-labels');
    liveDs = new Cesium.CustomDataSource('live-craft');
    profileDs = new Cesium.CustomDataSource('mag-profile');
    sweepPrimitives = new Cesium.PrimitiveCollection();
    viewer.scene.primitives.add(sweepPrimitives);
    viewer.dataSources.add(trackDs);
    viewer.dataSources.add(lineDs);
    viewer.dataSources.add(markerDs);
    viewer.dataSources.add(flightDs);
    viewer.dataSources.add(sweepDs);
    viewer.dataSources.add(labelDs);
    viewer.dataSources.add(liveDs);
    viewer.dataSources.add(profileDs);
    bindSweepOrder();
    bindRegionClick();
    bindFollow();
    bindCameraEmit();
    redraw();
    syncTrack();
    syncMarkers();
    syncMagGrid();
    void syncReplayClock();
    syncLabels();
    syncFlightFromProps();
    syncLiveCraft();
    syncSwept();
    syncZoneAlerts();
    if (props.flight?.enabled && props.flight.showPip) void ensurePip();
    requestAnimationFrame(() => viewer?.resize());
    ready.value = true;
  } catch (e) {
    bootError.value = e instanceof Error ? e.message : String(e);
  } finally {
    booting = false;
  }
}

function captureCameraState(): DualViewState | null {
  const Cesium = CesiumMod;
  if (!viewer || !Cesium) return null;
  const canvas = viewer.scene.canvas;
  const widthPx = canvas?.clientWidth || 512;
  const centerPx = new Cesium.Cartesian2(widthPx / 2, (canvas?.clientHeight || 400) / 2);
  let lon = 121.47;
  let lat = 31.23;
  const picked = viewer.camera.pickEllipsoid(centerPx, viewer.scene.globe.ellipsoid);
  if (picked) {
    const carto = Cesium.Cartographic.fromCartesian(picked);
    lon = Cesium.Math.toDegrees(carto.longitude);
    lat = Cesium.Math.toDegrees(carto.latitude);
  } else {
    const carto = viewer.camera.positionCartographic;
    lon = Cesium.Math.toDegrees(carto.longitude);
    lat = Cesium.Math.toDegrees(carto.latitude);
  }
  const height = viewer.camera.positionCartographic.height;
  let extentLonLat: DualViewState['extentLonLat'];
  try {
    const rect = viewer.camera.computeViewRectangle(viewer.scene.globe.ellipsoid);
    if (rect) {
      extentLonLat = [
        Cesium.Math.toDegrees(rect.west),
        Cesium.Math.toDegrees(rect.south),
        Cesium.Math.toDegrees(rect.east),
        Cesium.Math.toDegrees(rect.north)
      ];
    }
  } catch {
    /* ignore */
  }
  return {
    lon,
    lat,
    height,
    widthPx,
    zoom: cameraHeightToOlZoom(height, lat, widthPx),
    extentLonLat,
    heading: viewer.camera.heading,
    pitch: viewer.camera.pitch
  };
}

function followLocked() {
  return liveFlight.enabled && liveFlight.observe !== 'free';
}

function scheduleCameraEmit() {
  if (followLocked()) return;
  if (!props.emitCamera || applyingExternal || !viewer) return;
  if (cameraRaf) cancelAnimationFrame(cameraRaf);
  cameraRaf = requestAnimationFrame(() => {
    cameraRaf = 0;
    const state = captureCameraState();
    if (state) emit('cameraChange', state);
  });
}

function bindCameraEmit() {
  removeCameraListener?.();
  removeCameraListener = null;
  if (!viewer) return;
  // 只在交互结束时同步，避免 camera.changed 高频回写导致场景持续蠕动
  const onMoveEnd = () => {
    if (props.emitCamera) scheduleCameraEmit();
    emit('cameraIdle', currentCameraOrbit());
  };
  viewer.camera.moveEnd.addEventListener(onMoveEnd);
  removeCameraListener = () => {
    try {
      viewer?.camera.moveEnd.removeEventListener(onMoveEnd);
    } catch {
      /* destroyed */
    }
  };
}

/** 由 OpenLayers 驱动三维相机。keepHeight 时只平移中心，避免高度↔zoom 互推放大。 */
function applyViewState(state: DualViewState) {
  const Cesium = CesiumMod;
  if (followLocked()) return;
  if (!viewer || !Cesium || !state) return;
  if (!Number.isFinite(state.lon) || !Number.isFinite(state.lat)) return;
  applyingExternal = true;
  try {
    const widthPx = state.widthPx || viewer.scene.canvas.clientWidth || 512;
    const curH = viewer.camera.positionCartographic.height;
    const height = state.keepHeight
      ? Math.max(80, curH)
      : Math.max(
          80,
          state.height ?? olZoomToCameraHeight(state.zoom ?? 11, state.lat, widthPx)
        );
    const pitch = state.keepHeight ? viewer.camera.pitch : Cesium.Math.toRadians(-90);
    const heading = state.keepHeight ? viewer.camera.heading : 0;
    viewer.camera.setView({
      destination: Cesium.Cartesian3.fromDegrees(state.lon, state.lat, height),
      orientation: {
        heading,
        pitch,
        roll: 0
      }
    });
    viewer.scene.requestRender();
  } finally {
    window.setTimeout(() => {
      applyingExternal = false;
    }, 500);
  }
}

function trackEntity(entity: import('cesium').Entity) {
  managedEntities.push(entity);
  return entity;
}

function clearEntities() {
  if (!viewer) return;
  for (const ent of managedEntities) {
    try {
      viewer.entities.remove(ent);
    } catch {
      /* ignore */
    }
  }
  managedEntities = [];
}

function buildingAlpha() {
  return Math.max(0.1, Math.min(1, buildingOpacityPct.value / 100));
}

function getIonToken() {
  return String(
    (window as unknown as { CESIUM_ION_TOKEN?: string }).CESIUM_ION_TOKEN ||
      import.meta.env.VITE_CESIUM_ION_TOKEN ||
      ''
  );
}

async function createTerrainProvider() {
  const Cesium = CesiumMod;
  if (!Cesium) return null;
  const ionToken = getIonToken();
  if (ionToken && typeof Cesium.createWorldTerrainAsync === 'function') {
    try {
      Cesium.Ion.defaultAccessToken = ionToken;
      return await Cesium.createWorldTerrainAsync({ requestVertexNormals: true });
    } catch (e) {
      console.warn('[CesiumGlobe] Ion World Terrain 不可用，回退 ArcGIS', e);
    }
  }
  const ArcGIS = (
    Cesium as unknown as {
      ArcGISTiledElevationTerrainProvider?: {
        fromUrl: (url: string) => Promise<import('cesium').TerrainProvider>;
      };
    }
  ).ArcGISTiledElevationTerrainProvider;
  if (ArcGIS?.fromUrl) {
    try {
      return await ArcGIS.fromUrl(
        'https://elevation3d.arcgis.com/arcgis/rest/services/WorldElevation3D/Terrain3D/ImageServer'
      );
    } catch (e) {
      console.warn('[CesiumGlobe] ArcGIS 地形不可用', e);
    }
  }
  return new Cesium.EllipsoidTerrainProvider();
}

async function setTerrainEnabled(enabled: boolean) {
  const Cesium = CesiumMod;
  if (!viewer || !Cesium) {
    terrainHint.value = '请先进入三维视图';
    return false;
  }
  terrainBusy.value = true;
  terrainHint.value = enabled ? '正在加载地形…' : '';
  try {
    if (!enabled) {
      viewer.terrainProvider = new Cesium.EllipsoidTerrainProvider();
      viewer.scene.globe.depthTestAgainstTerrain = false;
      terrainOn.value = false;
      terrainHint.value = '地形高程已关闭';
      viewer.scene.requestRender();
      return true;
    }
    const provider = await createTerrainProvider();
    if (!provider) {
      terrainOn.value = false;
      terrainHint.value = '地形服务不可用';
      return false;
    }
    viewer.terrainProvider = provider;
    const isEllipsoid = provider instanceof Cesium.EllipsoidTerrainProvider;
    viewer.scene.globe.depthTestAgainstTerrain = !isEllipsoid;
    terrainOn.value = true;
    if (isEllipsoid) {
      terrainHint.value = '地形服务不可用，使用椭球近似';
    } else if (getIonToken()) {
      terrainHint.value = '已开启 · Cesium Ion World Terrain';
    } else {
      terrainHint.value = '已开启 · ArcGIS WorldElevation3D';
    }
    viewer.scene.requestRender();
    return true;
  } catch (e) {
    terrainOn.value = false;
    terrainHint.value = e instanceof Error ? e.message : '地形切换失败';
    try {
      viewer.terrainProvider = new Cesium.EllipsoidTerrainProvider();
      viewer.scene.globe.depthTestAgainstTerrain = false;
    } catch {
      /* ignore */
    }
    return false;
  } finally {
    terrainBusy.value = false;
  }
}

async function toggleTerrain() {
  await setTerrainEnabled(!terrainOn.value);
}

function getBuildingTilesetUrl() {
  return String(
    (window as unknown as { GIS_BUILDING_TILESET_URL?: string }).GIS_BUILDING_TILESET_URL || ''
  );
}

function applyWhiteBuildingStyle(tileset: import('cesium').Cesium3DTileset) {
  const Cesium = CesiumMod;
  if (!Cesium) return;
  tileset.style = new Cesium.Cesium3DTileStyle({
    color: `color("white", ${buildingAlpha()})`,
    show: true
  });
}

function removeBuildingFallback() {
  if (!viewer) return;
  for (const ent of buildingFallback) {
    try {
      viewer.entities.remove(ent);
    } catch {
      /* ignore */
    }
  }
  buildingFallback = [];
}

function removeBuildingTileset() {
  removeBuildingFallback();
  if (!viewer || !buildingTileset) return;
  try {
    viewer.scene.primitives.remove(buildingTileset);
    if (!buildingTileset.isDestroyed()) buildingTileset.destroy();
  } catch {
    /* ignore */
  }
  buildingTileset = null;
}

function addFallbackWhiteBuildings() {
  const Cesium = CesiumMod;
  if (!viewer || !Cesium) return;
  removeBuildingFallback();
  const carto = viewer.camera.positionCartographic;
  const lon = Cesium.Math.toDegrees(carto.longitude);
  const lat = Cesium.Math.toDegrees(carto.latitude);
  const white = Cesium.Color.WHITE.withAlpha(buildingAlpha());
  const offsets = [
    [0, 0],
    [0.003, 0],
    [0.0015, 0.002],
    [-0.0025, 0.001],
    [0.002, -0.002],
    [-0.001, -0.0025],
    [0.004, 0.0015],
    [-0.003, -0.001],
    [0.0005, 0.003],
    [0.0025, 0.0025]
  ];
  buildingFallback = offsets.map((off, i) => {
    const cx = lon + off[0];
    const cy = lat + off[1];
    const w = 0.00035 + (i % 3) * 0.00008;
    const h = 0.00028 + (i % 4) * 0.00006;
    const height = 25 + (i % 6) * 18;
    return viewer!.entities.add({
      name: `white-building-demo-${i}`,
      rectangle: {
        coordinates: Cesium.Rectangle.fromDegrees(cx - w, cy - h, cx + w, cy + h),
        height: 0,
        extrudedHeight: height,
        material: white,
        outline: false
      }
    });
  });
}

async function createBuildingTileset() {
  const Cesium = CesiumMod;
  if (!Cesium) throw new Error('Cesium 未就绪');
  const customUrl = getBuildingTilesetUrl();
  if (customUrl) {
    return Cesium.Cesium3DTileset.fromUrl(customUrl, { enableCollision: false });
  }
  const ionToken = getIonToken();
  if (!ionToken) {
    const err = new Error('NO_ION_TOKEN') as Error & { hint?: string };
    err.hint = '请配置 /pp/cesium-config.js 中的 CESIUM_ION_TOKEN';
    throw err;
  }
  Cesium.Ion.defaultAccessToken = ionToken;
  if (typeof Cesium.createOsmBuildingsAsync === 'function') {
    try {
      return await Cesium.createOsmBuildingsAsync({
        defaultColor: Cesium.Color.WHITE.withAlpha(buildingAlpha())
      });
    } catch (e) {
      console.warn('[CesiumGlobe] createOsmBuildingsAsync 失败，尝试 Ion 96188', e);
    }
  }
  return Cesium.Cesium3DTileset.fromIonAssetId(96188, { enableCollision: false });
}

function flyToLocalBuildings() {
  const Cesium = CesiumMod;
  if (!viewer || !Cesium) return;
  const carto = viewer.camera.positionCartographic;
  viewer.camera.flyTo({
    destination: Cesium.Cartesian3.fromDegrees(
      Cesium.Math.toDegrees(carto.longitude),
      Cesium.Math.toDegrees(carto.latitude),
      2200
    ),
    orientation: {
      heading: 0,
      pitch: Cesium.Math.toRadians(-48),
      roll: 0
    },
    duration: 0.85
  });
}

async function setBuildingWhite(enabled: boolean) {
  if (!viewer || !CesiumMod) {
    buildingHint.value = '请先进入三维视图';
    return false;
  }
  buildingBusy.value = true;
  buildingHint.value = '';
  removeBuildingTileset();
  if (!enabled) {
    buildingOn.value = false;
    buildingBusy.value = false;
    buildingHint.value = '建筑白膜已关闭';
    viewer.scene.requestRender();
    return true;
  }
  try {
    buildingHint.value = '正在加载建筑白膜…';
    const tileset = await createBuildingTileset();
    viewer.scene.primitives.add(tileset);
    buildingTileset = tileset;
    applyWhiteBuildingStyle(tileset);
    buildingOn.value = true;
    flyToLocalBuildings();
    buildingHint.value = getBuildingTilesetUrl()
      ? '已叠加私有化 3D Tiles 白膜'
      : '已叠加 · Cesium OSM Buildings';
    viewer.scene.requestRender();
    return true;
  } catch (e) {
    console.warn('[CesiumGlobe] 白膜加载失败，改用演示体块', e);
    try {
      addFallbackWhiteBuildings();
      buildingOn.value = true;
      flyToLocalBuildings();
      const hint = e instanceof Error ? (e as Error & { hint?: string }).hint || e.message : String(e);
      buildingHint.value = `演示白膜（Ion/OSM 不可用：${hint}）`;
      viewer.scene.requestRender();
      return true;
    } catch (e2) {
      buildingOn.value = false;
      buildingHint.value = e2 instanceof Error ? e2.message : '建筑白膜加载失败';
      return false;
    }
  } finally {
    buildingBusy.value = false;
  }
}

async function toggleBuildingWhite() {
  await setBuildingWhite(!buildingOn.value);
}

function setBuildingOpacity(pct: number) {
  const Cesium = CesiumMod;
  buildingOpacityPct.value = Math.max(10, Math.min(100, Math.round(pct)));
  if (buildingTileset) applyWhiteBuildingStyle(buildingTileset);
  if (Cesium && buildingFallback.length) {
    const white = Cesium.Color.WHITE.withAlpha(buildingAlpha());
    for (const ent of buildingFallback) {
      if (ent.rectangle) {
        // Color 可作为材质常量赋值
        (ent.rectangle as { material: unknown }).material = white;
      }
    }
  }
  viewer?.scene.requestRender();
}

function polyColor(obj: GlobeSpatial) {
  if (obj.color) return obj.color;
  const objType = obj.objType;
  if (objType === 'restricted_zone') return '#f85149';
  if (objType === 'temp_restricted_zone') return '#f0883e';
  if (objType === 'military_zone') return '#bc8cff';
  if (objType === 'safety_boundary') return '#f778ba';
  if (objType === 'em_sensitive_zone') return '#e3b341';
  if (objType && RESTRICT_TYPES.has(objType)) return '#f85149';
  if (objType === 'flight_level') return '#a371f7';
  if (objType === 'coverage_cell') return '#3fb950';
  if (objType === 'project_area' || objType === 'flyable_zone') return '#58a6ff';
  return '#58a6ff';
}

function lineColor(objType?: string) {
  if (objType === 'operation_route') return '#d29922';
  if (objType === 'airway_corridor') return '#3fb950';
  return '#3fb950';
}

function addSpatial(Cesium: typeof import('cesium')) {
  if (!viewer) return;
  for (const obj of props.spatial) {
    const g = obj.geometry;
    if (!g?.type || g.coordinates == null) continue;
    const st = layerState(obj.objType);
    if (!st.visible) continue;
    const op = Math.max(0, Math.min(1, st.opacity));
    const h0 = Number(obj.altitudeMin ?? 0);
    const h1 = Number(obj.altitudeMax ?? 80);
    const low = Math.min(h0, h1);
    const high = Math.max(h0, h1);
    const name = String(obj.name || obj.objType || obj.id || 'spatial');
    const css = polyColor(obj);
    if (g.type === 'Polygon' && Array.isArray(g.coordinates)) {
      const ring = (g.coordinates[0] as number[][]) || [];
      const flat: number[] = [];
      for (const c of ring) {
        if (Array.isArray(c) && c.length >= 2) flat.push(Number(c[0]), Number(c[1]));
      }
      if (flat.length < 6) continue;
      const alpha = RESTRICT_TYPES.has(String(obj.objType || '')) ? 0.38 : 0.28;
      trackEntity(
        viewer.entities.add({
          name,
          properties: { spatialId: obj.id },
          polygon: {
            hierarchy: Cesium.Cartesian3.fromDegreesArray(flat),
            height: low,
            extrudedHeight: Math.max(low + 8, high),
            material: Cesium.Color.fromCssColorString(css).withAlpha(alpha * op),
            outline: true,
            outlineColor: Cesium.Color.fromCssColorString(css)
          }
        })
      );
    } else if (g.type === 'LineString' && Array.isArray(g.coordinates)) {
      const coords = g.coordinates as number[][];
      const widthM = Number(obj.widthM ?? 0);
      const stroke = obj.color || lineColor(obj.objType);
      const lineWidth = obj.emphasis ? 6 : obj.objType === 'operation_route' ? 5 : 3;
      if (widthM > 0) {
        const groundFlat: number[] = [];
        for (const c of coords) {
          if (Array.isArray(c) && c.length >= 2) groundFlat.push(Number(c[0]), Number(c[1]));
        }
        if (groundFlat.length < 4) continue;
        trackEntity(
          viewer.entities.add({
            name,
            properties: { spatialId: obj.id },
            corridor: {
              positions: Cesium.Cartesian3.fromDegreesArray(groundFlat),
              width: widthM,
              height: low,
              extrudedHeight: high === low ? low + 1 : high,
              material: Cesium.Color.fromCssColorString(stroke).withAlpha(0.35 * op),
              outline: true,
              outlineColor: Cesium.Color.fromCssColorString(stroke)
            }
          })
        );
      } else {
        const flat: number[] = [];
        for (const c of coords) {
          if (Array.isArray(c) && c.length >= 2) {
            flat.push(Number(c[0]), Number(c[1]), high || 80);
          }
        }
        if (flat.length < 6) continue;
        trackEntity(
          viewer.entities.add({
            name,
            properties: { spatialId: obj.id },
            polyline: {
              positions: Cesium.Cartesian3.fromDegreesArrayHeights(flat),
              width: lineWidth,
              material: Cesium.Color.fromCssColorString(stroke).withAlpha(op)
            }
          })
        );
        if (obj.objType === 'mission_route' && coords.length >= 2) {
          const mid = coords[Math.floor((coords.length - 1) / 2)];
          if (mid && mid.length >= 2) {
            trackEntity(
              viewer.entities.add({
                position: Cesium.Cartesian3.fromDegrees(Number(mid[0]), Number(mid[1]), high || 80),
                properties: { spatialId: obj.id },
                label: {
                  text: name,
                  font: '12px sans-serif',
                  pixelOffset: new Cesium.Cartesian2(0, -14),
                  fillColor: Cesium.Color.WHITE,
                  showBackground: true,
                  backgroundColor: Cesium.Color.fromCssColorString('#0d1117').withAlpha(0.8),
                  disableDepthTestDistance: Number.POSITIVE_INFINITY
                }
              })
            );
          }
        }
      }
    } else if (g.type === 'Point' && Array.isArray(g.coordinates) && g.coordinates.length >= 2) {
      const [lon, lat] = g.coordinates as number[];
      const radiusM = Number(obj.radiusM ?? 0);
      if (radiusM > 0) {
        // 圆形空域：Point + radiusM → 拉伸圆柱（禁飞半球/杆状限高等）
        const isRestrict = RESTRICT_TYPES.has(String(obj.objType || ''));
        const alpha = isRestrict ? 0.38 : 0.28;
        trackEntity(
          viewer.entities.add({
            name,
            properties: { spatialId: obj.id },
            position: Cesium.Cartesian3.fromDegrees(Number(lon), Number(lat)),
            ellipse: {
              semiMajorAxis: radiusM,
              semiMinorAxis: radiusM,
              height: low,
              extrudedHeight: Math.max(low + 8, high),
              material: Cesium.Color.fromCssColorString(css).withAlpha(alpha * op),
              outline: true,
              outlineColor: Cesium.Color.fromCssColorString(css)
            },
            label: {
              text: `${name}${high - low > 1 ? ` ${low}~${high}m` : ''}`,
              font: '11px sans-serif',
              pixelOffset: new Cesium.Cartesian2(0, -18),
              fillColor: Cesium.Color.WHITE,
              showBackground: true,
              backgroundColor: Cesium.Color.fromCssColorString('#0d1117').withAlpha(0.8),
              disableDepthTestDistance: Number.POSITIVE_INFINITY
            }
          })
        );
        continue;
      }
      trackEntity(
        viewer.entities.add({
          name,
          properties: { spatialId: obj.id },
          position: Cesium.Cartesian3.fromDegrees(Number(lon), Number(lat), high || 40),
          point: {
            pixelSize: obj.emphasis ? 16 : 11,
            color: Cesium.Color.fromCssColorString(obj.color || '#faad14').withAlpha(op),
            outlineColor: Cesium.Color.WHITE,
            outlineWidth: obj.emphasis ? 2 : 1
          },
          label: {
            text: name,
            font: '11px sans-serif',
            pixelOffset: new Cesium.Cartesian2(0, -18),
            fillColor: Cesium.Color.WHITE,
            showBackground: true,
            backgroundColor: Cesium.Color.fromCssColorString('#0d1117').withAlpha(0.8),
            disableDepthTestDistance: Number.POSITIVE_INFINITY
          }
        })
      );
    }
  }
}

function addDevices(Cesium: typeof import('cesium')) {
  if (!viewer) return;
  for (const d of props.devices) {
    trackEntity(
      viewer.entities.add({
        name: d.sn,
        position: Cesium.Cartesian3.fromDegrees(d.lon, d.lat, 60),
        point: {
          pixelSize: 12,
          color: Cesium.Color.fromCssColorString(d.online ? '#52c41a' : '#8b949e')
        },
        label: {
          text: d.sn,
          font: '11px sans-serif',
          pixelOffset: new Cesium.Cartesian2(0, -18),
          fillColor: Cesium.Color.WHITE,
          showBackground: true
        }
      })
    );
  }
}

type TrackRow = { lon: number; lat: number; alt: number; scalar: number | null; orig: number };

function trackRows(): TrackRow[] {
  const scalars = props.trackScalars;
  const rows: TrackRow[] = [];
  props.replayPoints.forEach((p, orig) => {
    const lon = Number(p.lon);
    const lat = Number(p.lat);
    if (!Number.isFinite(lon) || !Number.isFinite(lat)) return;
    const scalar = scalars && orig < scalars.length ? scalars[orig] : null;
    rows.push({ lon, lat, alt: Number(p.altitude ?? 80), scalar: scalar != null && Number.isFinite(scalar) ? scalar : null, orig });
  });
  return rows;
}

function clearTrackLine() {
  lineDs?.entities.removeAll();
}

/** 航迹折线独立 Primitive：按高度或 ΔF 逐点着色，进度点仍走 Entity */
function syncTrack() {
  const Cesium = CesiumMod;
  if (!trackDs || !Cesium || !viewer) return;
  const rows = trackRows();
  const first = rows[0];
  const last = rows[rows.length - 1];
  let scalarMix = 0;
  if (props.trackColorMode === 'deltaF') {
    for (let i = 0; i < rows.length; i += 17) scalarMix += rows[i].scalar ?? 0;
  }
  const scalarTag =
    props.trackColorMode === 'deltaF'
      ? `${props.trackScalars?.length ?? 0}:${scalarMix}:${first?.scalar ?? ''}:${last?.scalar ?? ''}`
      : 'alt';
  const sig = `${props.trackColorMode}:${scalarTag}:${rows.length}:${first?.lon},${first?.lat}:${last?.lon},${last?.lat}`;
  if (sig !== trackSignature) {
    trackSignature = sig;
    clearTrackLine();
    if (lineDs && rows.length > 1) {
      const picked = decimateIndexed(rows.length, 1200);
      const samples = picked.map((i) => (props.trackColorMode === 'deltaF' ? rows[i].scalar : rows[i].alt));
      const range = finiteRange(samples);
      const stops = props.trackColorMode === 'deltaF' ? DELTAF_STOPS : ALTITUDE_STOPS;
      for (let k = 0; k < picked.length - 1; k++) {
        const a = rows[picked[k]];
        const b = rows[picked[k + 1]];
        const value = props.trackColorMode === 'deltaF' ? a.scalar : a.alt;
        const rgb = range ? sampleColor(value, range.min, range.max, stops) : sampleColor(null, 0, 1, stops);
        lineDs.entities.add({
          polyline: {
            positions: Cesium.Cartesian3.fromDegreesArrayHeights([a.lon, a.lat, a.alt, b.lon, b.lat, b.alt]),
            width: 5,
            material: Cesium.Color.fromBytes(rgb[0], rgb[1], rgb[2], 240),
            arcType: Cesium.ArcType.NONE
          }
        });
      }
    }
  }
  syncCursor(rows);
  viewer.scene.requestRender();
}

function syncCursor(rows = trackRows()) {
  const Cesium = CesiumMod;
  if (!trackDs || !Cesium) return;
  const prev = trackDs.entities.values.find((e) => e.name === '回放位置');
  if (prev) trackDs.entities.remove(prev);
  if (liveFlight.enabled || rows.length < 1) return;
  const want = Math.max(0, props.replayIndex);
  let at = rows.findIndex((r) => r.orig >= want);
  if (at < 0) at = rows.length - 1;
  const cur = rows[at];
  if (!cur) return;
  trackDs.entities.add({
    name: '回放位置',
    position: Cesium.Cartesian3.fromDegrees(cur.lon, cur.lat, cur.alt),
    point: { pixelSize: 14, color: Cesium.Color.fromCssColorString('#f85149') },
    label: {
      text: `#${cur.orig + 1}/${props.replayPoints.length}`,
      font: '11px sans-serif',
      pixelOffset: new Cesium.Cartesian2(0, -22),
      fillColor: Cesium.Color.WHITE,
      showBackground: true
    }
  });
}

function syncMarkers() {
  const Cesium = CesiumMod;
  if (!markerDs || !Cesium) return;
  markerDs.entities.removeAll();
  const range = finiteRange(props.trackMarkers.map((m) => m.alt));
  for (const m of props.trackMarkers) {
    const rgb = range ? sampleColor(m.alt, range.min, range.max, ALTITUDE_STOPS) : [250, 173, 20];
    markerDs.entities.add({
      name: m.label,
      position: Cesium.Cartesian3.fromDegrees(m.lon, m.lat, m.alt),
      point: {
        pixelSize: 16,
        color: Cesium.Color.fromBytes(rgb[0], rgb[1], rgb[2], 255),
        outlineColor: Cesium.Color.WHITE,
        outlineWidth: 2,
        disableDepthTestDistance: Number.POSITIVE_INFINITY
      },
      label: {
        text: m.label,
        font: '12px sans-serif',
        pixelOffset: new Cesium.Cartesian2(0, -18),
        fillColor: Cesium.Color.WHITE,
        showBackground: true,
        backgroundColor: Cesium.Color.fromCssColorString('#0d1117').withAlpha(0.78),
        disableDepthTestDistance: Number.POSITIVE_INFINITY
      },
      properties: {
        markerKey: m.key,
        waypointIndex: m.waypointIndex ?? -1,
        markerLon: m.lon,
        markerLat: m.lat,
        markerAlt: m.alt,
        markerLabel: m.label
      }
    });
  }
  const home = props.homeRing;
  if (home && home.radiusM > 0) {
    markerDs.entities.add({
      name: 'Home',
      position: Cesium.Cartesian3.fromDegrees(home.lon, home.lat, 0),
      ellipse: {
        semiMajorAxis: home.radiusM,
        semiMinorAxis: home.radiusM,
        height: 1,
        material: Cesium.Color.fromCssColorString('#3ee0d0').withAlpha(0.35),
        outline: true,
        outlineColor: Cesium.Color.fromCssColorString('#7af0e4')
      },
      label: {
        text: 'Home',
        font: '13px sans-serif',
        fillColor: Cesium.Color.WHITE,
        showBackground: true,
        backgroundColor: Cesium.Color.fromCssColorString('#0d1117').withAlpha(0.8),
        disableDepthTestDistance: Number.POSITIVE_INFINITY,
        pixelOffset: new Cesium.Cartesian2(0, -18)
      }
    });
  }
  viewer?.scene.requestRender();
}

function surfaceAppearance(Cesium: typeof import('cesium')) {
  const options = {
    translucent: true,
    closed: false,
    vertexFormat: new Cesium.VertexFormat({ position: true, normal: true, color: true }),
    renderState: {
      depthTest: { enabled: true },
      depthMask: false,
      cull: { enabled: false },
      blending: Cesium.BlendingState.ALPHA_BLEND
    },
    vertexShaderSource: `
      in vec3 position3DHigh;
      in vec3 position3DLow;
      in vec3 normal;
      in vec4 color;
      in float batchId;
      out vec3 v_normalEC;
      out vec4 v_color;
      void main() {
        vec4 p = czm_computePosition();
        v_normalEC = czm_normal * normal;
        v_color = color;
        gl_Position = czm_modelViewProjectionRelativeToEye * p;
      }
    `,
    fragmentShaderSource: `
      in vec3 v_normalEC;
      in vec4 v_color;
      void main() {
        vec3 n = normalize(v_normalEC);
        float shade = 0.42 + 0.58 * abs(dot(n, normalize(vec3(0.35, 0.55, 0.76))));
        out_FragColor = vec4(v_color.rgb * shade, 0.5);
      }
    `
  };
  return new Cesium.Appearance(options);
}

function clearMagGrid() {
  if (magPrimitive && viewer) viewer.scene.primitives.remove(magPrimitive);
  magPrimitive = null;
  magModelMatrix = null;
  magGridLive = null;
}

function syncMagGrid() {
  const Cesium = CesiumMod;
  clearMagGrid();
  gridReadout.value = '';
  if (!viewer || !Cesium || !props.magGrid) return;
  try {
    const mesh = buildSurfaceMesh(props.magGrid);
    let radius = 1;
    for (let i = 0; i < mesh.positions.length; i += 3) {
      radius = Math.max(radius, Math.hypot(mesh.positions[i], mesh.positions[i + 1], mesh.positions[i + 2]));
    }
    const geometry = new Cesium.Geometry({
      attributes: {
        position: new Cesium.GeometryAttribute({
          componentDatatype: Cesium.ComponentDatatype.DOUBLE,
          componentsPerAttribute: 3,
          values: mesh.positions
        }),
        normal: new Cesium.GeometryAttribute({
          componentDatatype: Cesium.ComponentDatatype.FLOAT,
          componentsPerAttribute: 3,
          values: mesh.normals
        }),
        color: new Cesium.GeometryAttribute({
          componentDatatype: Cesium.ComponentDatatype.UNSIGNED_BYTE,
          componentsPerAttribute: 4,
          normalize: true,
          values: mesh.colors
        })
      } as import('cesium').GeometryAttributes,
      indices: mesh.indices,
      primitiveType: Cesium.PrimitiveType.TRIANGLES,
      boundingSphere: new Cesium.BoundingSphere(Cesium.Cartesian3.ZERO, radius)
    });
    magModelMatrix = Cesium.Transforms.eastNorthUpToFixedFrame(
      Cesium.Cartesian3.fromDegrees(mesh.centerLon, mesh.centerLat, 0)
    );
    magGridLive = props.magGrid;
    magPrimitive = viewer.scene.primitives.add(
      new Cesium.Primitive({
        geometryInstances: new Cesium.GeometryInstance({ geometry, modelMatrix: magModelMatrix }),
        appearance: surfaceAppearance(Cesium),
        asynchronous: false
      })
    );
  } catch (e) {
    console.warn('[CesiumGlobe] 磁网格起伏面失败', e);
    clearMagGrid();
  }
  viewer.scene.requestRender();
}

/* ---------- 实时遥测实体 ---------- */

/** 只写 live 盒 + 确保实体存在一次；位姿由 CallbackProperty 每帧自取 */
function syncLiveCraft() {
  const Cesium = CesiumMod;
  if (!liveDs || !Cesium) return;
  const lc = props.liveCraft;
  const ok = !!(
    lc?.enabled &&
    Number.isFinite(lc.lon) &&
    Number.isFinite(lc.lat) &&
    (lc.lon !== 0 || lc.lat !== 0)
  );
  liveCraftBox.on = ok;
  if (ok && lc) {
    liveCraftBox.lon = lc.lon;
    liveCraftBox.lat = lc.lat;
    liveCraftBox.alt = Number.isFinite(lc.alt) ? lc.alt : 80;
    liveCraftBox.heading = Number.isFinite(lc.heading) ? lc.heading : 0;
    liveCraftBox.sn = lc.sn || '实时';
    liveCraftBox.estimated = !!lc.estimated;
    liveCraftBox.stalled = !!lc.stalled;
    if (!liveCraftEntity || !liveDs.entities.contains(liveCraftEntity)) {
      liveCraftEntity = liveDs.entities.add({
        name: '实时实体',
        show: new Cesium.CallbackProperty(() => liveCraftBox.on, false) as unknown as boolean,
        position: new Cesium.CallbackProperty(
          () => Cesium.Cartesian3.fromDegrees(liveCraftBox.lon, liveCraftBox.lat, liveCraftBox.alt),
          false
        ) as unknown as import('cesium').PositionProperty,
        orientation: new Cesium.CallbackProperty(() => {
          const pos = Cesium.Cartesian3.fromDegrees(liveCraftBox.lon, liveCraftBox.lat, liveCraftBox.alt);
          const hpr = new Cesium.HeadingPitchRoll(
            Cesium.Math.toRadians(liveCraftBox.heading) - Math.PI / 2,
            0,
            0
          );
          return Cesium.Transforms.headingPitchRollQuaternion(pos, hpr);
        }, false) as unknown as import('cesium').Property,
        model: {
          uri: '/pp/assets/uav-drone.gltf',
          minimumPixelSize: 40,
          maximumScale: 60,
          scale: 2.5,
          color: new Cesium.CallbackProperty(
            () =>
              Cesium.Color.fromCssColorString(
                liveCraftBox.stalled ? '#8b949e' : liveCraftBox.estimated ? '#d29922' : '#00d4ff'
              ).withAlpha(0.92),
            false
          ) as unknown as import('cesium').Color,
          colorBlendMode: Cesium.ColorBlendMode.MIX,
          colorBlendAmount: 0.55
        },
        label: {
          text: new Cesium.CallbackProperty(() => {
            const tag = liveCraftBox.stalled ? ' · 中断' : liveCraftBox.estimated ? ' · 推估' : '';
            return liveCraftBox.sn + tag;
          }, false) as unknown as import('cesium').Property,
          font: '12px sans-serif',
          fillColor: Cesium.Color.fromCssColorString('#00d4ff'),
          outlineColor: Cesium.Color.BLACK,
          outlineWidth: 2,
          style: Cesium.LabelStyle.FILL_AND_OUTLINE,
          pixelOffset: new Cesium.Cartesian2(0, -30),
          distanceDisplayCondition: new Cesium.DistanceDisplayCondition(0, 80000)
        },
        point: {
          pixelSize: 6,
          color: Cesium.Color.fromCssColorString('#00d4ff'),
          outlineColor: Cesium.Color.fromCssColorString('#e6f7ff'),
          outlineWidth: 1
        }
      });
    }
  }
  viewer?.scene.requestRender();
}

/* ---------- 磁测剖面（色面上取 A/B 两点 → 双线性采样） ---------- */

/** 已生成剖面的几何（A/B 局部坐标 + 网格），供断面图 hover 反查三维位置 */
let profileGeom: {
  pa: { east: number; north: number };
  pb: { east: number; north: number };
  lengthM: number;
  surface: MagSurfaceGrid;
} | null = null;
let profileHover: import('cesium').Entity | null = null;

function clearMagProfile() {
  profilePts = [];
  profileLine = null;
  profileGeom = null;
  profileHover = null;
  profileHint.value = profileMode.value ? '剖面：在色面上点选起点' : '';
  profileDs?.entities.removeAll();
  viewer?.scene.requestRender();
}

/** 断面图 hover 联动：按里程在三维色面上放置/清除标记点 */
function setMagProfileHover(distM: number | null) {
  const Cesium = CesiumMod;
  if (!Cesium || !profileDs || !profileGeom) return;
  if (profileHover) {
    profileDs.entities.remove(profileHover);
    profileHover = null;
  }
  if (distM != null && distM >= 0 && distM <= profileGeom.lengthM) {
    const { pa, pb, lengthM, surface } = profileGeom;
    const t = lengthM > 0 ? distM / lengthM : 0;
    const east = pa.east + (pb.east - pa.east) * t;
    const north = pa.north + (pb.north - pa.north) * t;
    const ll = localEnToLonLat(surface, east, north);
    const z = gridZAt(surface, sampleGridBilinear(surface, east, north) ?? NaN) + 8;
    if (Number.isFinite(ll.lon) && Number.isFinite(ll.lat) && Number.isFinite(z)) {
      profileHover = profileDs.entities.add({
        position: Cesium.Cartesian3.fromDegrees(ll.lon, ll.lat, z),
        point: {
          pixelSize: 12,
          color: Cesium.Color.fromCssColorString('#ffffff'),
          outlineColor: Cesium.Color.fromCssColorString('#ff7b72'),
          outlineWidth: 3,
          disableDepthTestDistance: Number.POSITIVE_INFINITY
        }
      });
    }
  }
  viewer?.scene.requestRender();
}

function toggleProfileMode() {
  profileMode.value = !profileMode.value;
  if (!profileMode.value) {
    clearMagProfile();
    return;
  }
  profileHint.value = props.magGrid
    ? '剖面：在色面上点选起点'
    : '剖面：当前没有色面网格，先打开色面或选择有磁图产品的任务';
  // 让父组件按需准备磁异常网格（无产品网格时由对齐磁测帧生成），剖面优先取 ΔF
  emit('requestProfile');
}

function addProfilePoint(Cesium: typeof import('cesium'), cartesian: import('cesium').Cartesian3) {
  if (!magModelMatrix || !magGridLive || !profileDs) return;
  const inv = Cesium.Matrix4.inverse(magModelMatrix, new Cesium.Matrix4());
  const local = Cesium.Matrix4.multiplyByPoint(inv, cartesian, new Cesium.Cartesian3());
  if (!gridIndexAt(magGridLive, local.x, local.y)) {
    profileHint.value = '剖面取点需落在色面网格内';
    return;
  }
  if (profilePts.length >= 2) clearMagProfile();
  profilePts.push({ east: local.x, north: local.y });
  const p = profilePts[profilePts.length - 1];
  const ll = localEnToLonLat(magGridLive, p.east, p.north);
  const v = sampleGridBilinear(magGridLive, p.east, p.north);
  profileDs.entities.add({
    position: Cesium.Cartesian3.fromDegrees(ll.lon, ll.lat, gridZAt(magGridLive, v ?? NaN) + 2),
    point: {
      pixelSize: 9,
      color: Cesium.Color.fromCssColorString('#ffd700'),
      outlineColor: Cesium.Color.fromCssColorString('#0d1117'),
      outlineWidth: 2,
      disableDepthTestDistance: Number.POSITIVE_INFINITY
    }
  });
  if (profilePts.length === 1) {
    profileHint.value = '剖面：点选终点';
    return;
  }
  buildMagProfile(Cesium);
}

function buildMagProfile(Cesium: typeof import('cesium')) {
  const surface = magGridLive;
  if (!surface || !profileDs || profilePts.length < 2) return;
  const [pa, pb] = profilePts;
  const lengthM = Math.hypot(pb.east - pa.east, pb.north - pa.north);
  if (lengthM < surface.cellM * 0.5) {
    profileHint.value = '剖面起终点太近，请重新取点';
    clearMagProfile();
    return;
  }
  // 取值网格：优先磁异常网格（产品 ΔF 或对齐磁测帧生成），没有才退回色面网格（多为高程）
  const valGrid = props.profileGrid ?? surface;
  const isAnomaly = valGrid.field === 'deltaF';
  // 只有色面本身就是高程场时，才能当地形参照线
  const demGrid = surface.unit === 'm' ? surface : null;
  const abx = pb.east - pa.east;
  const aby = pb.north - pa.north;
  const ab2 = abx * abx + aby * aby || 1;
  const corridorM = Math.max(surface.cellM * 0.5, 15);
  const samples: MagProfileData['samples'] = [];
  let sampledFrom: 'frames' | 'grid' = 'grid';

  // ① 优先：沿剖面走廊（±半格距）直接取实测 ΔF 测点，剖面密度由测点决定而不是网格格距
  const frames = props.profileFrames ?? [];
  if (isAnomaly && frames.length >= 20) {
    const picked: Array<{ distM: number; value: number; dem: number | null }> = [];
    for (const f of frames) {
      const p = lonLatToLocalEn(surface, f.lon, f.lat);
      const t = ((p.east - pa.east) * abx + (p.north - pa.north) * aby) / ab2;
      if (t < 0 || t > 1) continue;
      const projx = pa.east + abx * t;
      const projy = pa.north + aby * t;
      if (Math.hypot(p.east - projx, p.north - projy) > corridorM) continue;
      picked.push({
        distM: t * lengthM,
        value: f.value,
        dem: demGrid ? sampleGridBilinear(demGrid, projx, projy) : null
      });
    }
    if (picked.length >= 20) {
      picked.sort((a, b) => a.distM - b.distM);
      // 断面图最多画 400 个点，超出等间隔抽稀（保留首尾）
      const stride = Math.max(1, Math.ceil(picked.length / 400));
      for (let i = 0; i < picked.length; i += stride) samples.push(picked[i]);
      sampledFrom = 'frames';
    }
  }

  // ② 兜底：按取值网格半格距插值采样
  if (!samples.length) {
    const step = Math.max(valGrid.cellM * 0.5, 1);
    const N = Math.max(40, Math.min(320, Math.round(lengthM / step)));
    for (let i = 0; i <= N; i++) {
      const t = i / N;
      const east = pa.east + abx * t;
      const north = pa.north + aby * t;
      const ll = localEnToLonLat(surface, east, north);
      // 取值网格可能与色面网格不同源（中心/格距不同），必须换到它自己的局部坐标系再采样
      const vl = valGrid === surface ? { east, north } : lonLatToLocalEn(valGrid, ll.lon, ll.lat);
      const value = sampleGridBilinear(valGrid, vl.east, vl.north);
      const dem = demGrid && demGrid !== valGrid ? sampleGridBilinear(demGrid, east, north) : null;
      samples.push({ distM: t * lengthM, value, dem });
    }
  }

  // 剖面线贴色面画：位置按里程反算，高度用色面网格自身的场值映射
  const linePositions: import('cesium').Cartesian3[] = [];
  for (const s of samples) {
    if (s.value == null) continue;
    const t = lengthM > 0 ? s.distM / lengthM : 0;
    const east = pa.east + abx * t;
    const north = pa.north + aby * t;
    const ll = localEnToLonLat(surface, east, north);
    const surfV = sampleGridBilinear(surface, east, north);
    linePositions.push(Cesium.Cartesian3.fromDegrees(ll.lon, ll.lat, gridZAt(surface, surfV ?? NaN) + 3));
  }
  if (profileLine) profileDs.entities.remove(profileLine);
  profileLine = profileDs.entities.add({
    polyline: {
      positions: linePositions,
      width: 3,
      material: Cesium.Color.fromCssColorString('#ffd700')
    }
  });
  profileGeom = { pa, pb, lengthM, surface };
  const range = surfaceColorRange(valGrid);
  emit('magProfile', {
    field: valGrid.field,
    unit: valGrid.unit,
    source: isAnomaly ? 'anomaly' : 'altitude',
    sampled: sampledFrom,
    corridorM: sampledFrom === 'frames' ? corridorM : undefined,
    lengthM,
    cellM: valGrid.cellM,
    lo: range?.min ?? 0,
    hi: range?.max ?? 1,
    a: localEnToLonLat(surface, pa.east, pa.north),
    b: localEnToLonLat(surface, pb.east, pb.north),
    samples
  });
  profileHint.value = isAnomaly
    ? `剖面已生成（${sampledFrom === 'frames' ? `实测 ${samples.length} 点` : '网格插值'}）`
    : '当前无磁异常网格，剖面为地形高程';
  viewer?.scene.requestRender();
}

/** 磁异常网格/实测点异步到达后，用同一 A/B 点重算一次剖面 */
watch(
  () => [props.profileGrid, props.profileFrames],
  ([grid, frames]) => {
    if (!profileMode.value || profilePts.length < 2) return;
    if (!grid && !(Array.isArray(frames) && frames.length)) return;
    const Cesium = CesiumMod;
    if (Cesium) buildMagProfile(Cesium);
  }
);

/* ---------- 三维快照（WebGL 同帧抓取 + 信息条合成 + 下载） ---------- */

function captureSnapshot(lines?: string[]): string | null {
  const Cesium = CesiumMod;
  if (!viewer || !Cesium) return null;
  try {
    // 同一 JS 回合内 render() 后立即取像素，无需 preserveDrawingBuffer
    viewer.render();
    const src = viewer.scene.canvas as HTMLCanvasElement;
    const w = src.clientWidth || src.width;
    const h = src.clientHeight || src.height;
    if (!w || !h) return null;
    const out = document.createElement('canvas');
    out.width = w;
    out.height = h;
    const ctx = out.getContext('2d');
    if (!ctx) return null;
    ctx.drawImage(src, 0, 0, w, h);
    const stamp = new Date().toLocaleString('zh-CN', { hour12: false });
    const infos = [...(lines ?? [])];
    if (infos.length) {
      const bannerH = 36 + infos.length * 20 + 10;
      ctx.fillStyle = 'rgba(13, 17, 23, 0.82)';
      ctx.fillRect(0, h - bannerH, w, bannerH);
      ctx.fillStyle = '#e6edf3';
      ctx.font = '500 15px sans-serif';
      ctx.fillText('地磁平台 · 三维任务快照', 16, h - bannerH + 24);
      ctx.font = '12px sans-serif';
      ctx.fillStyle = '#9aa7b3';
      let y = h - bannerH + 46;
      for (const ln of infos) {
        ctx.fillText(ln, 16, y);
        y += 20;
      }
    }
    ctx.font = '12px sans-serif';
    ctx.textAlign = 'right';
    ctx.fillStyle = 'rgba(230, 237, 243, 0.85)';
    ctx.fillText(stamp, w - 12, 22);
    ctx.textAlign = 'left';
    const url = out.toDataURL('image/png');
    const a = document.createElement('a');
    a.href = url;
    a.download = `gis-3d-snapshot-${new Date().toISOString().slice(0, 19).replace(/[:T]/g, '-')}.png`;
    a.click();
    return url;
  } catch (e) {
    console.warn('[CesiumGlobe] 快照失败', e);
    return null;
  }
}

function zoneAppearance(Cesium: typeof import('cesium')) {
  const options = {
    translucent: true,
    closed: false,
    vertexFormat: new Cesium.VertexFormat({ position: true, normal: true, st: true, color: true }),
    renderState: {
      depthTest: { enabled: true },
      depthMask: false,
      cull: { enabled: false },
      blending: Cesium.BlendingState.ALPHA_BLEND
    },
    vertexShaderSource: `
      in vec3 position3DHigh;
      in vec3 position3DLow;
      in vec3 normal;
      in vec2 st;
      in vec4 color;
      in float batchId;
      out vec3 v_positionEC;
      out vec3 v_normalEC;
      out vec2 v_st;
      out vec4 v_color;
      void main() {
        vec4 p = czm_computePosition();
        v_positionEC = (czm_modelViewRelativeToEye * p).xyz;
        v_normalEC = czm_normal * normal;
        v_st = st;
        v_color = color;
        gl_Position = czm_modelViewProjectionRelativeToEye * p;
      }
    `,
    fragmentShaderSource: `
      in vec3 v_positionEC;
      in vec3 v_normalEC;
      in vec2 v_st;
      in vec4 v_color;
      void main() {
        float t = czm_frameNumber / 50.0;
        float stripe = fract(v_st.x * 6.0 + v_st.y * 2.0 - t);
        float band = smoothstep(0.02, 0.18, stripe) * (1.0 - smoothstep(0.28, 0.48, stripe));
        float sweep = smoothstep(0.0, 0.08, fract(v_st.y - t * 0.35)) * (1.0 - smoothstep(0.08, 0.22, fract(v_st.y - t * 0.35)));
        float pulse = 0.62 + 0.38 * sin(t * 2.4);
        vec3 n = normalize(v_normalEC);
        vec3 eye = normalize(v_positionEC);
        float shade = 0.4 + 0.6 * abs(dot(n, normalize(vec3(0.28, 0.62, 0.74))));
        float fres = pow(1.0 - clamp(abs(dot(n, eye)), 0.0, 1.0), 1.5);
        vec3 rgb = v_color.rgb * shade + vec3(1.0) * (band * 0.55 + sweep * 0.35);
        float alpha = (0.18 + 0.42 * band + 0.28 * fres) * pulse;
        out_FragColor = vec4(rgb, alpha);
      }
    `
  };
  return new Cesium.Appearance(options);
}

function clearZoneAlerts() {
  if (viewer) {
    for (const prim of zonePrims) {
      try {
        viewer.scene.primitives.remove(prim);
      } catch {
        /* ignore */
      }
    }
  }
  zonePrims = [];
  zoneSig = '';
  zoneAlertText.value = '';
}

function ensureZoneAnim() {
  if (zoneAnimOff || !viewer) return;
  const tick = () => {
    if (zonePrims.length) viewer?.scene.requestRender();
  };
  viewer.scene.preUpdate.addEventListener(tick);
  zoneAnimOff = () => {
    try {
      viewer?.scene.preUpdate.removeEventListener(tick);
    } catch {
      /* destroyed */
    }
  };
}

function addZonePrimitive(Cesium: typeof import('cesium'), mesh: ZoneAlertMesh) {
  if (!viewer) return;
  let radius = 1;
  for (let i = 0; i < mesh.positions.length; i += 3) {
    radius = Math.max(radius, Math.hypot(mesh.positions[i], mesh.positions[i + 1], mesh.positions[i + 2]));
  }
  const geometry = new Cesium.Geometry({
    attributes: {
      position: new Cesium.GeometryAttribute({
        componentDatatype: Cesium.ComponentDatatype.DOUBLE,
        componentsPerAttribute: 3,
        values: mesh.positions
      }),
      normal: new Cesium.GeometryAttribute({
        componentDatatype: Cesium.ComponentDatatype.FLOAT,
        componentsPerAttribute: 3,
        values: mesh.normals
      }),
      st: new Cesium.GeometryAttribute({
        componentDatatype: Cesium.ComponentDatatype.FLOAT,
        componentsPerAttribute: 2,
        values: mesh.sts
      }),
      color: new Cesium.GeometryAttribute({
        componentDatatype: Cesium.ComponentDatatype.UNSIGNED_BYTE,
        componentsPerAttribute: 4,
        normalize: true,
        values: mesh.colors
      })
    } as import('cesium').GeometryAttributes,
    indices: mesh.indices,
    primitiveType: Cesium.PrimitiveType.TRIANGLES,
    boundingSphere: new Cesium.BoundingSphere(Cesium.Cartesian3.ZERO, radius)
  });
  const modelMatrix = Cesium.Transforms.eastNorthUpToFixedFrame(
    Cesium.Cartesian3.fromDegrees(mesh.centerLon, mesh.centerLat, 0)
  );
  zonePrims.push(
    viewer.scene.primitives.add(
      new Cesium.Primitive({
        geometryInstances: new Cesium.GeometryInstance({ geometry, modelMatrix }),
        appearance: zoneAppearance(Cesium),
        asynchronous: false
      })
    )
  );
}

function droneSample(): { lon: number; lat: number; alt: number } | null {
  if (liveFlight.enabled && Number.isFinite(liveFlight.lon) && Number.isFinite(liveFlight.lat)) {
    return { lon: liveFlight.lon, lat: liveFlight.lat, alt: liveFlight.alt };
  }
  const rows = trackRows();
  if (!rows.length) return null;
  const want = Math.max(0, props.replayIndex);
  let at = rows.findIndex((r) => r.orig >= want);
  if (at < 0) at = rows.length - 1;
  const cur = rows[at];
  if (!cur) return null;
  return { lon: cur.lon, lat: cur.lat, alt: cur.alt };
}

/** 飞机碰到敏感区、管控区、管廊或建筑时，用矩形面着色器标出整块区域 */
function syncZoneAlerts() {
  const Cesium = CesiumMod;
  if (!viewer || !Cesium) return;
  const drone = droneSample();
  if (!drone) {
    if (zonePrims.length) clearZoneAlerts();
    return;
  }
  const visible = props.spatial.filter((obj) => layerState(obj.objType).visible);
  let meshes: ZoneAlertMesh[] = [];
  try {
    meshes = zoneAlertsAt(drone, visible);
  } catch (e) {
    console.warn('[CesiumGlobe] 区域触碰计算失败', e);
    meshes = [];
  }
  const sig = meshes.map((m) => m.key).join('|');
  if (sig === zoneSig) return;
  clearZoneAlerts();
  zoneSig = sig;
  if (!meshes.length) {
    viewer.scene.requestRender();
    return;
  }
  try {
    for (const mesh of meshes) addZonePrimitive(Cesium, mesh);
    const names = meshes.map((m) => `${zoneAlertLabel(m.kind)} ${m.name}`);
    zoneAlertText.value = `触碰 ${names.join(' · ')}`;
    ensureZoneAnim();
  } catch (e) {
    console.warn('[CesiumGlobe] 区域矩形面失败', e);
    clearZoneAlerts();
  }
  viewer.scene.requestRender();
}

function pointStamps(): number[] | null {
  if (!props.replayPoints.length) return null;
  const stamps = props.replayPoints.map((p) => Date.parse(String(p.ts ?? '')));
  if (stamps.some((t) => !Number.isFinite(t))) return null;
  if (!(stamps[stamps.length - 1] > stamps[0])) return null;
  return stamps;
}

function destroyReplayTimeline() {
  removeClock?.();
  removeClock = null;
  replayTimeline?.destroy();
  replayTimeline = null;
}

async function syncReplayClock() {
  const Cesium = CesiumMod;
  if (!viewer || !Cesium || !props.replayTimeline) {
    destroyReplayTimeline();
    return;
  }
  await nextTick();
  const stamps = pointStamps();
  if (!stamps || !timelineHost.value) {
    destroyReplayTimeline();
    return;
  }
  const start = Cesium.JulianDate.fromDate(new Date(stamps[0]));
  const stop = Cesium.JulianDate.fromDate(new Date(stamps[stamps.length - 1]));
  viewer.clock.startTime = start.clone();
  viewer.clock.stopTime = stop.clone();
  viewer.clock.clockRange = Cesium.ClockRange.CLAMPED;
  viewer.clock.shouldAnimate = false;
  if (!replayTimeline) {
    try {
      replayTimeline = new Cesium.Timeline(timelineHost.value, viewer.clock);
    } catch (e) {
      console.warn('[CesiumGlobe] 时间轴不可用', e);
      return;
    }
    const onTick = () => {
      if (suppressClock || !viewer || !CesiumMod) return;
      const live = pointStamps();
      if (!live) return;
      const ms = CesiumMod.JulianDate.toDate(viewer.clock.currentTime).getTime();
      let best = 0;
      let bestD = Infinity;
      for (let i = 0; i < live.length; i++) {
        const d = Math.abs(live[i] - ms);
        if (d < bestD) {
          bestD = d;
          best = i;
        }
      }
      if (best !== props.replayIndex) emit('replaySeek', best);
    };
    viewer.clock.onTick.addEventListener(onTick);
    removeClock = () => {
      try {
        viewer?.clock.onTick.removeEventListener(onTick);
      } catch {
        /* destroyed */
      }
    };
  }
  if (!replayTimeline) return;
  replayTimeline.zoomTo(start, stop);
  applyClockIndex();
  replayTimeline.resize();
}

function applyClockIndex() {
  const Cesium = CesiumMod;
  const stamps = pointStamps();
  if (!viewer || !Cesium || !stamps || !replayTimeline) return;
  const idx = Math.max(0, Math.min(stamps.length - 1, props.replayIndex));
  suppressClock = true;
  viewer.clock.currentTime = Cesium.JulianDate.fromDate(new Date(stamps[idx]));
  suppressClock = false;
}

function unlockLookAt() {
  const Cesium = CesiumMod;
  if (!viewer || !Cesium) return;
  viewer.camera.lookAtTransform(Cesium.Matrix4.IDENTITY);
}

function applyObserver() {
  const Cesium = CesiumMod;
  if (!viewer || !Cesium || !liveFlight.enabled || posing) return;
  if (liveFlight.observe === 'free') {
    unlockLookAt();
    return;
  }
  posing = true;
  try {
    const dest = Cesium.Cartesian3.fromDegrees(liveFlight.lon, liveFlight.lat, liveFlight.alt);
    if (liveFlight.observe === 'first') {
      unlockLookAt();
      viewer.camera.setView({
        destination: Cesium.Cartesian3.fromDegrees(liveFlight.lon, liveFlight.lat, liveFlight.alt + 1.8),
        orientation: {
          heading: Cesium.Math.toRadians(liveFlight.heading),
          pitch: Cesium.Math.toRadians(-12),
          roll: 0
        }
      });
    } else if (liveFlight.observe === 'bird') {
      viewer.camera.lookAt(
        dest,
        new Cesium.HeadingPitchRange(0, Cesium.Math.toRadians(-89), Math.max(480, liveFlight.alt + 280))
      );
    } else {
      viewer.camera.lookAt(
        dest,
        new Cesium.HeadingPitchRange(Cesium.Math.toRadians(liveFlight.heading), Cesium.Math.toRadians(-28), 140)
      );
    }
  } finally {
    posing = false;
  }
}

function bindFollow() {
  removeFollow?.();
  removeFollow = null;
  if (!viewer) return;
  const onPre = () => {
    if (followLocked()) applyObserver();
  };
  viewer.scene.preRender.addEventListener(onPre);
  removeFollow = () => {
    try {
      viewer?.scene.preRender.removeEventListener(onPre);
    } catch {
      /* destroyed */
    }
  };
}

function bindRegionClick() {
  const Cesium = CesiumMod;
  removeClick?.();
  removeClick = null;
  if (!viewer || !Cesium) return;
  const handler = new Cesium.ScreenSpaceEventHandler(viewer.scene.canvas);
  handler.setInputAction((movement: { position: import('cesium').Cartesian2 }) => {
    // 剖面模式：点击优先作为 A/B 取点，不触发区域/标记选中
    if (profileMode.value && magModelMatrix && magGridLive) {
      const cartesian = viewer?.scene.pickPosition(movement.position);
      if (cartesian) addProfilePoint(Cesium, cartesian);
      return;
    }
    const picked = viewer?.scene.pick(movement.position) as { id?: import('cesium').Entity } | undefined;
    const bag = picked?.id?.properties;
    const now = Cesium.JulianDate.now();
    const markerKey = bag?.markerKey?.getValue?.(now);
    if (markerKey) {
      const waypointIndex = Number(bag?.waypointIndex?.getValue?.(now));
      emit('pickMarker', {
        key: String(markerKey),
        lon: Number(bag?.markerLon?.getValue?.(now)),
        lat: Number(bag?.markerLat?.getValue?.(now)),
        alt: Number(bag?.markerAlt?.getValue?.(now)),
        label: String(bag?.markerLabel?.getValue?.(now) ?? ''),
        waypointIndex: Number.isFinite(waypointIndex) && waypointIndex >= 0 ? waypointIndex : undefined
      });
      return;
    }
    const raw = bag?.spatialId?.getValue(now);
    const id = Number(raw);
    if (Number.isFinite(id) && id > 0) {
      emit('focusRegion', id);
      return;
    }
    if (!viewer || !magModelMatrix || !magGridLive) return;
    const cartesian = viewer.scene.pickPosition(movement.position);
    if (!cartesian) {
      gridReadout.value = '';
      return;
    }
    const inv = Cesium.Matrix4.inverse(magModelMatrix, new Cesium.Matrix4());
    const local = Cesium.Matrix4.multiplyByPoint(inv, cartesian, new Cesium.Cartesian3());
    const cell = gridIndexAt(magGridLive, local.x, local.y);
    if (!cell) {
      gridReadout.value = '';
      return;
    }
    const value = magGridLive.values[cell.row * magGridLive.cols + cell.col];
    const label = magGridLive.field === 'deltaF' ? 'ΔF' : 'F';
    gridReadout.value = `${label} ${Number.isFinite(value) ? value.toFixed(1) : '—'} nT · 行 ${cell.row} 列 ${cell.col}`;
  }, Cesium.ScreenSpaceEventType.LEFT_CLICK);
  removeClick = () => handler.destroy();
}

function posePip() {
  const Cesium = CesiumMod;
  if (!pipViewer || !Cesium || !liveFlight.enabled || !liveFlight.showPip) return;
  const frustum = pipViewer.camera.frustum;
  if (frustum instanceof Cesium.PerspectiveFrustum) {
    frustum.fov = Cesium.Math.toRadians(Math.max(4, liveFlight.vfov));
    frustum.aspectRatio = 4 / 3;
  }
  pipViewer.camera.setView({
    destination: Cesium.Cartesian3.fromDegrees(liveFlight.lon, liveFlight.lat, liveFlight.alt),
    orientation: {
      heading: Cesium.Math.toRadians(liveFlight.heading + liveFlight.pan),
      pitch: Cesium.Math.toRadians(liveFlight.tilt),
      roll: 0
    }
  });
  pipViewer.scene.requestRender();
}

async function ensurePip() {
  const Cesium = CesiumMod;
  if (!Cesium || !pipHost.value || pipViewer) return;
  await waitForSize(pipHost.value);
  if (!pipHost.value || pipViewer || !CesiumMod) return;
  const pipSrc = pickImagerySource('imagery');
  const credits = document.createElement('div');
  pipViewer = new Cesium.Viewer(pipHost.value, {
    animation: false,
    timeline: false,
    geocoder: false,
    homeButton: false,
    sceneModePicker: false,
    baseLayerPicker: false,
    navigationHelpButton: false,
    fullscreenButton: false,
    infoBox: false,
    selectionIndicator: false,
    terrainProvider: new Cesium.EllipsoidTerrainProvider(),
    baseLayer: new Cesium.ImageryLayer(makeUrlTemplateProvider(Cesium, pipSrc)),
    creditContainer: credits
  });
  pipViewer.scene.screenSpaceCameraController.enableInputs = false;
  pipViewer.scene.globe.depthTestAgainstTerrain = false;
  posePip();
}

function removeCraftAndFrustum() {
  if (!flightDs) return;
  for (const ent of [craftEntity, frustumPoly, frustumEdges, frustumRing]) {
    if (!ent) continue;
    try {
      flightDs.entities.remove(ent);
    } catch {
      /* ignore */
    }
  }
  craftEntity = null;
  frustumPoly = null;
  frustumEdges = null;
  frustumRing = null;
}

function footprintFlat(): number[] {
  const flat: number[] = [];
  for (const pair of liveFlight.footprint) flat.push(pair[0], pair[1]);
  return flat;
}

function craftPosition(Cesium: typeof import('cesium'), result?: import('cesium').Cartesian3) {
  // 第 4 参是椭球。把 CallbackProperty 的 result 填到这里时，fromRadians 会去读 radiiSquared，得到 undefined。
  return Cesium.Cartesian3.fromDegrees(
    liveFlight.lon,
    liveFlight.lat,
    liveFlight.alt,
    Cesium.Ellipsoid.WGS84,
    result
  );
}

function craftOrientation(Cesium: typeof import('cesium')) {
  const position = craftPosition(Cesium);
  const hpr = new Cesium.HeadingPitchRoll(Cesium.Math.toRadians(liveFlight.heading) - Math.PI / 2, 0, 0);
  return Cesium.Transforms.headingPitchRollQuaternion(position, hpr);
}

function ensureCraftEntity(Cesium: typeof import('cesium')) {
  if (!flightDs) return;
  if (craftEntity && flightDs.entities.contains(craftEntity)) return;
  craftEntity = flightDs.entities.add({
    name: '无人机',
    // CallbackProperty 运行时合法；Cesium 类型定义偏严，这里放宽
    position: new Cesium.CallbackProperty((time: unknown, result?: import('cesium').Cartesian3) => {
      void time;
      return craftPosition(Cesium, result);
    }, false) as unknown as import('cesium').PositionProperty,
    orientation: new Cesium.CallbackProperty(() => craftOrientation(Cesium), false) as unknown as import('cesium').Property,
    model: {
      uri: '/pp/assets/uav-drone.gltf',
      minimumPixelSize: 56,
      maximumScale: 80,
      scale: 4
    }
  });
}

function ensureFrustumEntities(Cesium: typeof import('cesium')) {
  if (!flightDs) return;
  const amber = Cesium.Color.fromCssColorString('#d29922');
  const frustumVisible = () => liveFlight.showFrustum && liveFlight.footprint.length >= 3;
  const showProp = new Cesium.CallbackProperty(frustumVisible, false) as unknown as boolean;
  if (!frustumPoly || !flightDs.entities.contains(frustumPoly)) {
    frustumPoly = flightDs.entities.add({
      show: showProp,
      polygon: {
        hierarchy: new Cesium.CallbackProperty(() => {
          const flat = footprintFlat();
          if (flat.length < 6) return new Cesium.PolygonHierarchy();
          return new Cesium.PolygonHierarchy(Cesium.Cartesian3.fromDegreesArray(flat));
        }, false) as unknown as import('cesium').PolygonHierarchy,
        material: amber.withAlpha(0.28),
        height: 1,
        outline: true,
        outlineColor: amber
      }
    });
  }
  if (!frustumEdges || !flightDs.entities.contains(frustumEdges)) {
    frustumEdges = flightDs.entities.add({
      show: showProp,
      polyline: {
        positions: new Cesium.CallbackProperty(() => {
          if (!frustumVisible()) return [];
          const origin = craftPosition(Cesium);
          const edges: import('cesium').Cartesian3[] = [];
          for (const [lon, lat] of liveFlight.footprint) {
            edges.push(origin, Cesium.Cartesian3.fromDegrees(lon, lat, 1));
          }
          return edges;
        }, false) as unknown as import('cesium').Cartesian3[],
        width: 1.5,
        arcType: Cesium.ArcType.NONE,
        material: amber.withAlpha(0.9)
      }
    });
  }
  if (!frustumRing || !flightDs.entities.contains(frustumRing)) {
    frustumRing = flightDs.entities.add({
      show: showProp,
      polyline: {
        positions: new Cesium.CallbackProperty(() => {
          if (!frustumVisible()) return [];
          const ground = liveFlight.footprint.map(([lon, lat]) =>
            Cesium.Cartesian3.fromDegrees(lon, lat, 1)
          );
          return [...ground, ground[0]];
        }, false) as unknown as import('cesium').Cartesian3[],
        width: 2,
        arcType: Cesium.ArcType.NONE,
        material: amber
      }
    });
  }
}

function writeLiveFlight(flight: FlightPreviewState | null | undefined) {
  if (!flight?.enabled || !Number.isFinite(flight.lon) || !Number.isFinite(flight.lat)) {
    liveFlight.enabled = false;
    return false;
  }
  liveFlight.enabled = true;
  liveFlight.lon = flight.lon;
  liveFlight.lat = flight.lat;
  liveFlight.alt = flight.alt;
  liveFlight.heading = flight.heading;
  liveFlight.observe = flight.observe;
  liveFlight.pan = flight.pan;
  liveFlight.tilt = flight.tilt;
  liveFlight.hfov = flight.hfov;
  liveFlight.vfov = flight.vfov;
  liveFlight.showFrustum = flight.showFrustum;
  liveFlight.showPip = flight.showPip;
  liveFlight.footprint = flight.footprint ?? [];
  return true;
}

/** 只写 live 盒 + 确保实体存在一次；位姿由 CallbackProperty 每帧自取，禁止 remove/add */
function syncFlightFromProps() {
  const Cesium = CesiumMod;
  if (!flightDs || !Cesium) return;
  const wasOn = liveFlight.enabled;
  const on = writeLiveFlight(props.flight);
  if (wasOn !== on) {
    trackSignature = '';
    syncTrack();
  }
  if (!on) {
    removeCraftAndFrustum();
    unlockLookAt();
    viewer?.scene.requestRender();
    return;
  }
  ensureCraftEntity(Cesium);
  ensureFrustumEntities(Cesium);
  posePip();
  // 连续渲染下不必每帧 requestRender；跟随时 preRender 已驱动
  if (liveFlight.observe === 'free') viewer?.scene.requestRender();
}

function bindSweepOrder() {
  removeSweepOrder?.();
  removeSweepOrder = null;
  if (!viewer || !sweepPrimitives) return;
  const raise = () => {
    if (!viewer || !sweepPrimitives) return;
    viewer.scene.primitives.raiseToTop(sweepPrimitives);
  };
  viewer.scene.preRender.addEventListener(raise);
  removeSweepOrder = () => {
    try {
      viewer?.scene.preRender.removeEventListener(raise);
    } catch {
      /* destroyed */
    }
  };
}

function clearSweepOverlay() {
  sweepPrimitives?.removeAll();
}

function addSweepOverlay(Cesium: typeof import('cesium'), flat: number[]) {
  if (!sweepPrimitives || flat.length < 6) return;
  const color = Cesium.Color.fromCssColorString('#3fb950').withAlpha(0.42);
  sweepPrimitives.add(
    new Cesium.Primitive({
      geometryInstances: new Cesium.GeometryInstance({
        geometry: new Cesium.PolygonGeometry({
          polygonHierarchy: new Cesium.PolygonHierarchy(Cesium.Cartesian3.fromDegreesArray(flat)),
          height: 0.8,
          vertexFormat: Cesium.PerInstanceColorAppearance.VERTEX_FORMAT
        }),
        attributes: {
          color: Cesium.ColorGeometryInstanceAttribute.fromColor(color)
        }
      }),
      appearance: new Cesium.PerInstanceColorAppearance({
        translucent: true,
        closed: false,
        renderState: {
          // 航向翻转后个别四边形仍可能朝下，关闭背面剔除才能在黄线两侧都看见覆盖
          cull: { enabled: false },
          depthTest: { enabled: true },
          depthMask: false
        }
      }),
      asynchronous: false
    })
  );
}

/** 增量追加扫过地面高亮。东、西航段都要画出来，不能只留下朝上一面的那一段。 */
function syncSwept() {
  const Cesium = CesiumMod;
  if (!sweepPrimitives || !Cesium) return;
  const flight = props.flight;
  const rings = flight?.enabled ? flight.sweptFootprints ?? [] : [];
  if (!flight?.enabled || rings.length === 0) {
    if (lastSweepLen !== 0) {
      clearSweepOverlay();
      lastSweepLen = 0;
      viewer?.scene.requestRender();
    }
    return;
  }
  if (rings.length < lastSweepLen) {
    clearSweepOverlay();
    lastSweepLen = 0;
  }
  if (rings.length === lastSweepLen) return;
  for (let i = lastSweepLen; i < rings.length; i++) {
    const ring = rings[i];
    if (!ring || ring.length < 3) continue;
    const flat: number[] = [];
    for (const pair of ring) flat.push(pair[0], pair[1]);
    addSweepOverlay(Cesium, flat);
  }
  lastSweepLen = rings.length;
  viewer?.scene.requestRender();
}

function ringCentroid(ring: number[][]): [number, number] | null {
  let lon = 0;
  let lat = 0;
  let n = 0;
  for (const c of ring) {
    if (!Array.isArray(c) || c.length < 2) continue;
    const x = Number(c[0]);
    const y = Number(c[1]);
    if (!Number.isFinite(x) || !Number.isFinite(y)) continue;
    lon += x;
    lat += y;
    n += 1;
  }
  if (!n) return null;
  return [lon / n, lat / n];
}

function syncLabels() {
  const Cesium = CesiumMod;
  if (!labelDs || !Cesium) return;
  labelDs.entities.removeAll();
  if (!props.flight?.showLabels) {
    viewer?.scene.requestRender();
    return;
  }
  for (const obj of props.spatial) {
    const g = obj.geometry;
    if (g?.type !== 'Polygon' || !Array.isArray(g.coordinates)) continue;
    if (!layerState(obj.objType).visible) continue;
    const name = String(obj.name || '').trim();
    if (!name || obj.id == null || !Number.isFinite(obj.id)) continue;
    const ring = (g.coordinates[0] as number[][]) || [];
    const center = ringCentroid(ring);
    if (!center) continue;
    const height = Number(obj.altitudeMax ?? 80) + 18;
    labelDs.entities.add({
      position: Cesium.Cartesian3.fromDegrees(center[0], center[1], height),
      label: {
        text: name,
        font: '13px sans-serif',
        fillColor: Cesium.Color.WHITE,
        showBackground: true,
        backgroundColor: Cesium.Color.fromCssColorString('rgba(13,17,23,0.85)'),
        backgroundPadding: new Cesium.Cartesian2(8, 4),
        disableDepthTestDistance: Number.POSITIVE_INFINITY
      },
      properties: { spatialId: obj.id }
    });
  }
  viewer?.scene.requestRender();
}

function redraw() {
  const Cesium = CesiumMod;
  if (!viewer || !Cesium) return;
  clearEntities();
  addSpatial(Cesium);
  addDevices(Cesium);
  // 航迹在 trackDs，不在这里清重建
}

/** 切换底图：替换影像底图层，WMS 业务叠加层保持不变 */
function setBaseMap(kind: BaseMapKind) {
  const Cesium = CesiumMod;
  if (!viewer || !Cesium) {
    baseMapKind.value = kind;
    return;
  }
  const layers = viewer.imageryLayers;
  const old = baseImageryLayer;
  const prevKind = baseMapKind.value;
  baseMapKind.value = kind;
  if (kind === 'none') {
    if (old) {
      try {
        layers.remove(old, true);
      } catch {
        /* ignore */
      }
    }
    baseImageryLayer = null;
    viewer.scene.requestRender();
    return;
  }
  // 从其他底图切回影像时从首选源重试；同为 imagery 时保留候选下标（失败回退链）
  if (kind === 'imagery' && prevKind !== 'imagery') {
    satelliteCandidateIdx = 0;
  }
  const src = pickImagerySource(kind);
  const layer = new Cesium.ImageryLayer(makeUrlTemplateProvider(Cesium, src));
  layers.add(layer, 0);
  if (old) {
    try {
      layers.remove(old, true);
    } catch {
      /* ignore */
    }
  }
  baseImageryLayer = layer;
  imageryErrorHooked = false;
  if (kind === 'imagery') hookImageryFallback(layer);
  console.info('[CesiumGlobe] 底图 →', src.label);
  viewer.scene.requestRender();
}

/** 空间对象分组显隐 / 透明度；改完按新状态重建实体 */
function setSpatialFilter(next: Record<string, SpatialLayerState>) {
  spatialLayerState.value = { ...(next || {}) };
  redraw();
  syncLabels();
  syncZoneAlerts();
  viewer?.scene.requestRender();
}

/** 地形夸张倍数（1 为真实高程） */
function setTerrainExaggeration(v: number) {
  const n = Number(v);
  terrainExaggeration.value = Number.isFinite(n) ? Math.max(0.5, Math.min(8, n)) : 1;
  if (viewer) {
    viewer.scene.verticalExaggeration = terrainExaggeration.value;
    viewer.scene.requestRender();
  }
}

/** 书签视角：按经纬高 + 朝向/俯仰还原 */
function applyBookmark(view: { lon: number; lat: number; height?: number; heading?: number; pitch?: number }) {
  const Cesium = CesiumMod;
  if (!viewer || !Cesium || !view) return;
  if (!Number.isFinite(view.lon) || !Number.isFinite(view.lat)) return;
  viewer.camera.setView({
    destination: Cesium.Cartesian3.fromDegrees(
      view.lon,
      view.lat,
      Math.max(50, Number(view.height ?? 28000))
    ),
    orientation: {
      heading: Cesium.Math.toRadians(Number(view.heading ?? 0)),
      pitch: Cesium.Math.toRadians(Number(view.pitch ?? -90)),
      roll: 0
    }
  });
  viewer.scene.requestRender();
}

/** 旋转 / 倾斜 / 高度：保持屏幕中心地面点不变 */
function setCameraOrbit(orbit: { heading?: number; pitch?: number; height?: number }) {
  const Cesium = CesiumMod;
  if (!viewer || !Cesium) return;
  const canvas = viewer.scene.canvas;
  const px = new Cesium.Cartesian2((canvas?.clientWidth || 512) / 2, (canvas?.clientHeight || 400) / 2);
  let lon = Cesium.Math.toDegrees(viewer.camera.positionCartographic.longitude);
  let lat = Cesium.Math.toDegrees(viewer.camera.positionCartographic.latitude);
  const picked = viewer.camera.pickEllipsoid(px, viewer.scene.globe.ellipsoid);
  if (picked) {
    const carto = Cesium.Cartographic.fromCartesian(picked);
    lon = Cesium.Math.toDegrees(carto.longitude);
    lat = Cesium.Math.toDegrees(carto.latitude);
  }
  const heading = Number.isFinite(Number(orbit.heading)) ? Number(orbit.heading) : Cesium.Math.toDegrees(viewer.camera.heading);
  const pitch = Number.isFinite(Number(orbit.pitch)) ? Number(orbit.pitch) : Cesium.Math.toDegrees(viewer.camera.pitch);
  const height = Number.isFinite(Number(orbit.height))
    ? Number(orbit.height)
    : viewer.camera.positionCartographic.height;
  viewer.camera.setView({
    destination: Cesium.Cartesian3.fromDegrees(lon, lat, Math.max(50, height)),
    orientation: {
      heading: Cesium.Math.toRadians(heading),
      pitch: Cesium.Math.toRadians(Math.max(-90, Math.min(0, pitch))),
      roll: 0
    }
  });
  viewer.scene.requestRender();
}

function currentCameraOrbit() {
  if (!viewer || !CesiumMod) return { heading: 0, pitch: -90, height: 28000 };
  return {
    heading: CesiumMod.Math.toDegrees(viewer.camera.heading),
    pitch: CesiumMod.Math.toDegrees(viewer.camera.pitch),
    height: viewer.camera.positionCartographic.height
  };
}

function flyTo(lon: number, lat: number, height = 1200) {
  const Cesium = CesiumMod;
  if (!viewer || !Cesium) return;
  viewer.camera.flyTo({
    destination: Cesium.Cartesian3.fromDegrees(lon, lat, height),
    duration: 0.8
  });
}

/** 俯视框住一块范围，用于从飞行预览一键定位到航迹和色面 */
function frameTo(west: number, south: number, east: number, north: number) {
  const Cesium = CesiumMod;
  if (!viewer || !Cesium) return;
  if (![west, south, east, north].every((n) => Number.isFinite(n))) return;
  viewer.camera.cancelFlight();
  viewer.camera.flyTo({
    destination: Cesium.Rectangle.fromDegrees(west, south, east, north),
    duration: 0.9
  });
}

function resize() {
  viewer?.resize();
}

// 空间/设备与航迹分离：播放时绝不因 index 清掉航线
watch(
  () => [props.spatial, props.devices] as const,
  () => redraw(),
  { deep: true }
);

watch(
  () => props.replayPoints,
  () => {
    trackSignature = '';
    syncTrack();
    void syncReplayClock();
  },
  { deep: true }
);

watch(
  () => [props.trackColorMode, props.trackScalars] as const,
  () => {
    trackSignature = '';
    syncTrack();
  }
);

watch(
  () => [props.trackMarkers, props.homeRing] as const,
  () => syncMarkers(),
  { deep: true }
);

watch(
  () => props.magGrid,
  () => {
    clearMagProfile();
    syncMagGrid();
  }
);

watch(
  () => {
    const lc = props.liveCraft;
    if (!lc) return null;
    return [lc.enabled, lc.lon, lc.lat, lc.alt, lc.heading, lc.sn, lc.estimated, lc.stalled] as const;
  },
  () => syncLiveCraft()
);

watch(
  () => props.replayTimeline,
  () => {
    void syncReplayClock();
  }
);

// 非飞行预览时，整型 index 只刷新进度点，并让时间轴跟着走
watch(
  () => props.replayIndex,
  () => {
    if (!liveFlight.enabled) syncCursor();
    syncZoneAlerts();
    applyClockIndex();
  }
);

watch(
  () => props.active,
  (on) => {
    if (on) {
      void boot();
      requestAnimationFrame(() => resize());
    }
  }
);

watch(
  () => props.emitCamera,
  () => {
    bindCameraEmit();
  }
);

// 只盯位姿/视锥字段，避免 deep 遍历 sweptFootprints 拖垮每帧
watch(
  () => {
    const f = props.flight;
    if (!f) return null;
    return [
      f.enabled,
      f.lon,
      f.lat,
      f.alt,
      f.heading,
      f.observe,
      f.pan,
      f.tilt,
      f.hfov,
      f.vfov,
      f.showFrustum,
      f.showPip,
      f.footprint
    ] as const;
  },
  () => {
    syncFlightFromProps();
    syncZoneAlerts();
    if (!followLocked() && liveFlight.observe === 'free') unlockLookAt();
  }
);

watch(
  () => props.flight?.sweptFootprints?.length ?? 0,
  () => syncSwept()
);

watch(
  () => [props.spatial, props.flight?.showLabels] as const,
  () => {
    syncLabels();
    syncZoneAlerts();
  },
  { deep: true }
);

watch(
  () => props.flight?.showPip && props.flight?.enabled,
  async (on) => {
    if (!on) return;
    await nextTick();
    await ensurePip();
    pipViewer?.resize();
    posePip();
  }
);

const showTimeline = computed(() => props.replayTimeline && pointStamps() != null);

const trackLegend = computed(() => {
  const rows = trackRows();
  if (rows.length < 2) return null;
  if (props.trackColorMode === 'deltaF') {
    const range = finiteRange(rows.map((r) => r.scalar));
    if (!range) return { title: 'ΔF', unit: 'nT', min: 0, max: 0, css: rampCss(DELTAF_STOPS), empty: true };
    return { title: 'ΔF', unit: 'nT', min: range.min, max: range.max, css: rampCss(DELTAF_STOPS), empty: false };
  }
  const range = finiteRange(rows.map((r) => r.alt));
  if (!range) return null;
  return { title: '高度', unit: 'm', min: range.min, max: range.max, css: rampCss(ALTITUDE_STOPS), empty: false };
});

const surfaceLegend = computed(() => {
  const grid = props.magGrid;
  if (!grid) return null;
  const range = surfaceColorRange(grid);
  if (!range) return null;
    return {
    title: grid.legendTitle || (grid.field === 'deltaF' ? 'ΔF' : 'F'),
    unit: grid.unit,
    min: range.min,
    max: range.max,
    css: rampCss(SURFACE_STOPS)
  };
});

onMounted(() => {
  void boot();
});

onUnmounted(() => {
  if (cameraRaf) cancelAnimationFrame(cameraRaf);
  removeCameraListener?.();
  removeCameraListener = null;
  removeFollow?.();
  removeFollow = null;
  removeClick?.();
  removeClick = null;
  removeSweepOrder?.();
  removeSweepOrder = null;
  destroyReplayTimeline();
  zoneAnimOff?.();
  zoneAnimOff = null;
  clearZoneAlerts();
  clearTrackLine();
  clearMagGrid();
  removeBuildingTileset();
  pipViewer?.destroy();
  pipViewer = null;
  viewer?.destroy();
  viewer = null;
  flightDs = null;
  trackDs = null;
  lineDs = null;
  markerDs = null;
  sweepDs = null;
  sweepPrimitives = null;
  labelDs = null;
  liveDs = null;
  profileDs = null;
  liveCraftEntity = null;
  liveCraftBox.on = false;
  profilePts = [];
  craftEntity = null;
  frustumPoly = null;
  frustumEdges = null;
  frustumRing = null;
  lastSweepLen = -1;
  trackSignature = '';
  liveFlight.enabled = false;
});

defineExpose({
  ready,
  flyTo,
  frameTo,
  resize,
  applyViewState,
  captureCameraState,
  setBuildingWhite,
  toggleBuildingWhite,
  setBuildingOpacity,
  buildingOn,
  buildingOpacityPct,
  buildingBusy,
  buildingHint,
  setTerrainEnabled,
  toggleTerrain,
  terrainOn,
  terrainBusy,
  terrainHint,
  setBaseMap,
  baseMapKind,
  setSpatialFilter,
  setTerrainExaggeration,
  terrainExaggeration,
  applyBookmark,
  setCameraOrbit,
  currentCameraOrbit,
  captureSnapshot,
  clearMagProfile,
  setMagProfileHover,
  toggleProfileMode
});
</script>

<template>
  <div class="cesium-wrap-inner">
    <div v-if="active && showToolBar" class="building-bar">
      <button
        type="button"
        class="building-btn"
        :class="{ active: terrainOn }"
        :disabled="terrainBusy"
        title="三维地形高程（Ion World Terrain → ArcGIS → 椭球）"
        @click="toggleTerrain"
      >
        {{ terrainBusy ? '地形…' : '地形' }}
      </button>
      <button
        type="button"
        class="building-btn"
        :class="{ active: buildingOn }"
        :disabled="buildingBusy"
        title="Cesium 城市建筑白膜（OSM Buildings / 私有化 3D Tiles）"
        @click="toggleBuildingWhite"
      >
        {{ buildingBusy ? '加载中…' : '白膜' }}
      </button>
      <label v-show="buildingOn" class="building-opacity" title="建筑白膜透明度">
        透明
        <input
          type="range"
          min="10"
          max="100"
          :value="buildingOpacityPct"
          @input="setBuildingOpacity(Number(($event.target as HTMLInputElement).value))"
        />
        <span>{{ buildingOpacityPct }}%</span>
      </label>
      <span v-if="terrainHint || buildingHint" class="building-hint">{{ terrainHint || buildingHint }}</span>
      <button
        type="button"
        class="building-btn"
        title="导出三维场景快照 PNG（含任务信息条）"
        @click="emit('snapshot')"
      >
        快照
      </button>
      <button
        type="button"
        class="building-btn"
        :class="{ active: profileMode }"
        title="在色面上取 A/B 两点生成磁测剖面断面图"
        @click="toggleProfileMode"
      >
        剖面
      </button>
      <span v-if="profileHint" class="building-hint">{{ profileHint }}</span>
      <template v-if="enableTrackColorToggle">
        <button
          type="button"
          class="building-btn"
          :class="{ active: trackColorMode === 'altitude' }"
          @click="emit('trackColor', 'altitude')"
        >
          高度
        </button>
        <button
          type="button"
          class="building-btn"
          :class="{ active: trackColorMode === 'deltaF' }"
          :disabled="trackColorBusy"
          @click="emit('trackColor', 'deltaF')"
        >
          {{ trackColorBusy ? 'ΔF…' : 'ΔF' }}
        </button>
        <button
          type="button"
          class="building-btn"
          :class="{ active: magSurfaceOn }"
          @click="emit('magSurface', !magSurfaceOn)"
        >
          色面
        </button>
      </template>
    </div>
    <div ref="host" class="cesium-host" />
    <div v-if="trackLegend || surfaceLegend" class="track-legend">
      <div v-if="trackLegend" class="legend-block">
        <span class="legend-cap">{{ trackLegend.max.toFixed(1) }} {{ trackLegend.unit }}</span>
        <i class="legend-bar" :style="{ background: trackLegend.css }" />
        <span class="legend-cap">{{ trackLegend.empty ? '无对齐磁测' : trackLegend.min.toFixed(1) + ' ' + trackLegend.unit }}</span>
        <span class="legend-name">{{ trackLegend.title }}</span>
      </div>
      <div v-if="surfaceLegend" class="legend-block">
        <span class="legend-cap">{{ surfaceLegend.max.toFixed(1) }} {{ surfaceLegend.unit }}</span>
        <i class="legend-bar" :style="{ background: surfaceLegend.css }" />
        <span class="legend-cap">{{ surfaceLegend.min.toFixed(1) }} {{ surfaceLegend.unit }}</span>
        <span class="legend-name">色面</span>
      </div>
    </div>
    <p v-if="gridReadout" class="grid-readout">{{ gridReadout }}</p>
    <p v-if="zoneAlertText" class="zone-alert">{{ zoneAlertText }}</p>
    <div v-show="showTimeline" ref="timelineHost" class="replay-timeline" />
    <div v-show="flight?.enabled && flight?.showPip" class="pip-wrap">
      <div class="pip-title">机载相机 · 水平视场 {{ flight?.hfov?.toFixed(1) }}°</div>
      <div ref="pipHost" class="pip-host" />
    </div>
    <p v-if="bootError" class="cesium-boot-err">三维球启动失败：{{ bootError }}</p>
  </div>
</template>

<style scoped>
.cesium-wrap-inner {
  position: relative;
  width: 100%;
  height: 100%;
  min-height: 0;
}
.building-bar {
  position: absolute;
  z-index: 5;
  top: 10px;
  left: 12px;
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  max-width: calc(100% - 24px);
  padding: 6px 8px;
  border-radius: 4px;
  background: rgba(13, 17, 23, 0.82);
  border: 1px solid rgba(255, 255, 255, 0.1);
}
.building-btn {
  padding: 4px 10px;
  border: 1px solid rgba(255, 255, 255, 0.16);
  border-radius: 3px;
  background: #21262d;
  color: #c9d1d9;
  font-size: 12px;
  cursor: pointer;
}
.building-btn.active {
  border-color: rgba(0, 212, 255, 0.55);
  background: rgba(0, 212, 255, 0.16);
  color: #00d4ff;
}
.building-btn:disabled {
  opacity: 0.6;
  cursor: wait;
}
.building-opacity {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  color: #8b949e;
  font-size: 11px;
}
.building-opacity input {
  width: 88px;
  vertical-align: middle;
}
.building-hint {
  color: #8b949e;
  font-size: 11px;
}
.cesium-host {
  width: 100%;
  height: 100%;
  min-height: 0;
  background: #0d1117;
}
.cesium-boot-err {
  position: absolute;
  left: 12px;
  bottom: 12px;
  z-index: 6;
  margin: 0;
  padding: 8px 12px;
  max-width: 72%;
  color: #ffd7d5;
  background: rgba(13, 17, 23, 0.88);
  border: 1px solid #f85149;
  font-size: 12px;
}
.pip-wrap {
  position: absolute;
  z-index: 6;
  right: 12px;
  bottom: 28px;
  width: 280px;
  border: 1px solid rgba(210, 153, 34, 0.7);
  background: #0d1117;
  box-shadow: 0 8px 24px rgba(0, 0, 0, 0.35);
}
.pip-title {
  padding: 4px 8px;
  font-size: 11px;
  color: #d29922;
  background: rgba(13, 17, 23, 0.92);
}
.pip-host {
  height: 168px;
}
.pip-host :deep(.cesium-viewer-bottom) {
  display: none;
}
.cesium-host :deep(.cesium-viewer-bottom),
.cesium-host :deep(.cesium-viewer-toolbar) {
  z-index: 2;
}
.track-legend {
  position: absolute;
  z-index: 6;
  left: 12px;
  bottom: 42px;
  display: flex;
  gap: 10px;
  padding: 6px 8px;
  background: rgba(13, 17, 23, 0.82);
  border: 1px solid rgba(255, 255, 255, 0.1);
  border-radius: 4px;
  pointer-events: none;
}
.legend-block {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 2px;
}
.legend-bar {
  display: block;
  width: 12px;
  height: 72px;
  border-radius: 2px;
}
.legend-cap,
.legend-name {
  color: #c9d1d9;
  font-size: 10px;
  line-height: 1.2;
}
.zone-alert {
  position: absolute;
  z-index: 6;
  left: 12px;
  top: 52px;
  margin: 0;
  max-width: 420px;
  padding: 6px 10px;
  color: #ffe8e6;
  background: rgba(88, 16, 16, 0.88);
  border: 1px solid rgba(248, 81, 73, 0.7);
  border-radius: 4px;
  font-size: 12px;
}
.grid-readout {
  position: absolute;
  z-index: 6;
  right: 12px;
  bottom: 42px;
  margin: 0;
  padding: 6px 8px;
  color: #e6edf3;
  background: rgba(13, 17, 23, 0.88);
  border: 1px solid rgba(255, 255, 255, 0.12);
  border-radius: 4px;
  font-size: 12px;
}
.replay-timeline {
  position: absolute;
  z-index: 7;
  left: 0;
  right: 0;
  bottom: 0;
  height: 30px;
  background: rgba(13, 17, 23, 0.92);
}
</style>
