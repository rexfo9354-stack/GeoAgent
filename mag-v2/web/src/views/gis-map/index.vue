<script setup lang="ts">
import { computed, nextTick, onMounted, onUnmounted, ref, watch } from 'vue';
import { useRoute } from 'vue-router';
import { ElMessage, ElMessageBox } from 'element-plus';
import Map from 'ol/Map';
import View from 'ol/View';
import TileLayer from 'ol/layer/Tile';
import VectorLayer from 'ol/layer/Vector';
import VectorSource from 'ol/source/Vector';
import GeoJSON from 'ol/format/GeoJSON';
import Feature from 'ol/Feature';
import Point from 'ol/geom/Point';
import Polygon from 'ol/geom/Polygon';
import { fromLonLat, toLonLat } from 'ol/proj';
import { Circle as CircleStyle, Fill, Stroke, Style, Text } from 'ol/style';
import Draw, { type DrawEvent } from 'ol/interaction/Draw';
import Modify from 'ol/interaction/Modify';
import type { FeatureLike } from 'ol/Feature';
import type { Geometry } from 'ol/geom';
import 'ol/ol.css';
import PageHead from '@/components/PageHead.vue';
import GisMapAskPanel from '@/components/GisMapAskPanel.vue';
import CesiumGlobe from '@/components/CesiumGlobe.vue';
import GlobeSceneStrip from '@/components/GlobeSceneStrip.vue';
import MapLayerPanel from '@/components/MapLayerPanel.vue';
import ReplayTrackChart from '@/components/ReplayTrackChart.vue';
import type { BaseMapKind, CameraOrbit, LayerFilterState, MapBookmark } from '@/components/MapLayerPanel.vue';
import FlightPreviewHud from '@/components/FlightPreviewHud.vue';
import type { FlightHudMission, FlightHudTelemetry } from '@/components/FlightPreviewHud.vue';
import FlightAlertPanel from '@/components/FlightAlertPanel.vue';
import type { GlobeDevice, GlobeSpatial, LiveCraftState, MagProfileData } from '@/components/CesiumGlobe.vue';
import { createBaseLayer, createMagWmsLayer, createMagWmtsLayer } from '@/config/gis-basemap';
import {
  airspaceRouteCheck,
  createSpatial,
  deleteSpatial,
  fetchGisTree,
  fetchSpatialExport,
  updateSpatial,
  type AirspaceRouteCheckRow,
  type SpatialSaveBody
} from '@/api/mag/gis';
import { fetchMonitorPositions, fetchSpaceWeather } from '@/api/mag/monitor';
import { fetchReplayMeta, fetchReplayNav } from '@/api/mag/replay';
import { listMissions } from '@/api/mag/mission';
import { listPlans } from '@/api/mag/plan';
import { listCoverageByMap, listMapProducts, saveMapProductSurfaceGrid } from '@/api/mag/mapprod';
import { listCalibs } from '@/api/mag/asset';
import { listDevices } from '@/api/mag/device';
import { fetchAlignedMagFrames, type AlignedMagFrameDto } from '@/api/mag/mag-frames';
import { fetchWaypointPhotoBlob, fetchWaypointPhotos, type WaypointPhoto } from '@/api/mag/waypointPhoto';
import type { MagCalib, MagCoverageCell, MagMapProduct, MagMission, MagNavPoint, MagReplayMeta } from '@/api/mag/types';
import { useTelemetrySocket, useThrottledReload } from '@/composables/useTelemetrySocket';
import { useReplayPlayback } from '@/composables/useReplayPlayback';
import { useFlightAlerts, type FlightSample } from '@/composables/useFlightAlerts';
import { useMapSceneBridge } from '@/composables/useMapSceneBridge';
import {
  applyViewStateToOl,
  captureOlViewState,
  createViewSyncGate,
  type DualViewState
} from '@/composables/useOlCesiumViewSync';
import { useUserStore } from '@/store/user';
import { toastErr } from '@/utils/admin';
import {
  fovFromZoom,
  gimbalFootprint,
  headingFromTrack,
  poseAtTrack,
  trackFromRoute,
  type LonLat
} from '@/utils/gimbalFootprint';
import {
  alignDeltaT,
  buildTrackMarkers,
  finiteRange,
  gridFromSamples,
  gridFromPointsResampled,
  parseHomeRing,
  parseRouteVertices,
  parseSurfaceGrid,
  sampleColor,
  surfaceColorRange,
  SURFACE_STOPS,
  type HomeRing,
  type MagSurfaceGrid,
  type TrackMarker
} from '@/utils/magScene';
import {
  coastFix,
  coverageCellsToOverlays,
  describeScene,
  parseTimeMs,
  pickCalib,
  pickMapProduct,
  visitedCellOverlays
} from '@/utils/globeBindings';
import { reduceField } from '@/lib/geomag/fieldChain';
import { computeIgrf } from '@/lib/geomag/igrf-model';
import { buildTwin, sceneInstant, twinLine, type TwinPose } from '@/utils/twinScene';
import type { GisMapContext } from '@/api/mag/agent';

/**
 * 业务图层 / 监控：Vue + OpenLayers（含 GeoServer WMS）。
 * 双屏 / 回放 / 总览：Vue + Cesium（不再 iframe 嵌 public/pp）。
 * 回放轨迹走 /mag/replay/nav + /mag/mission/list。
 */

const VIEW_LABEL: Record<string, string> = {
  layers: '图层',
  dual: '双屏',
  replay: '回放',
  monitor: '监控',
  dash: '总览'
};

type Tool = 'pan' | 'edit' | 'point' | 'line' | 'poly' | 'note';

const TYPE_OPTIONS = [
  { value: 'airport_point', label: '起降点', geom: 'point' },
  { value: 'map_note', label: '标注', geom: 'point' },
  { value: 'operation_route', label: '作业航线', geom: 'line' },
  { value: 'airway_corridor', label: '管廊', geom: 'line' },
  { value: 'restricted_zone', label: '管制区', geom: 'poly' },
  { value: 'project_area', label: '项目区', geom: 'poly' },
  { value: 'flight_level', label: '高度层', geom: 'poly' },
  { value: 'safety_boundary', label: '安全边界', geom: 'poly' }
];

const view = ref<keyof typeof VIEW_LABEL>('replay');
const loading = ref(false);
const saving = ref(false);
const mapEl = ref<HTMLDivElement | null>(null);
const dualOlEl = ref<HTMLDivElement | null>(null);
const cesiumRef = ref<{
  flyTo: (lon: number, lat: number, height?: number) => void;
  frameTo: (west: number, south: number, east: number, north: number) => void;
  resize: () => void;
  applyViewState: (state: DualViewState) => void;
  captureCameraState: () => DualViewState | null;
  setBaseMap: (kind: BaseMapKind) => void;
  setSpatialFilter: (next: LayerFilterState) => void;
  setTerrainExaggeration: (v: number) => void;
  applyBookmark: (view: { lon: number; lat: number; height?: number; heading?: number; pitch?: number }) => void;
  setCameraOrbit: (orbit: CameraOrbit) => void;
  currentCameraOrbit: () => CameraOrbit;
  captureSnapshot: (lines?: string[]) => string | null;
  clearMagProfile: () => void;
  setMagProfileHover?: (distM: number | null) => void;
  ready?: boolean;
} | null>(null);
const dualSyncGate = createViewSyncGate(800);
/** 默认关闭：自动联动曾导致持续放大；需要时再勾选（仅同步中心） */
const dualLinkCenter = ref(false);
let dualOlRaf = 0;
let dualOlUnbind: (() => void) | null = null;
const wmsOn = ref(true);
const wmtsOn = ref(false);
let wmsLayer: TileLayer | null = null;
let wmtsLayer: TileLayer | null = null;
let dualMap: Map | null = null;
let dualWms: TileLayer | null = null;
let dualWmts: TileLayer | null = null;
let monitorWms: TileLayer | null = null;
let monitorWmts: TileLayer | null = null;
const tool = ref<Tool>('pan');
const selectedId = ref<number | null>(null);
const highlightFeatureId = ref<number | null>(null);
const projectId = ref(1);
const form = ref({
  name: '新对象',
  objType: 'restricted_zone',
  altitudeMin: 0,
  altitudeMax: 200,
  widthM: 30,
  note: '标注'
});

const user = useUserStore();
const actor = computed(() => user.me?.userName || 'admin');
const lineType = computed(() => form.value.objType === 'operation_route' || form.value.objType === 'airway_corridor');
const noteType = computed(() => form.value.objType === 'map_note');

const geojson = new GeoJSON({
  dataProjection: 'EPSG:4326',
  featureProjection: 'EPSG:3857'
});

const vectorSource = new VectorSource();
const footprintSource = new VectorSource();
const positionSource = new VectorSource();
const flightPreview = ref(false);
const showRegionLabels = ref(true);
type ObserveMode = 'first' | 'third' | 'bird' | 'free';
const observe = ref<ObserveMode>('third');
const gimbalPan = ref(0);
const gimbalTilt = ref(-55);
const gimbalZoom = ref(1);
const showFrustum = ref(true);
const showPip = ref(false);
const showFootprint = ref(true);
/** 机载视角扫过地面高亮 */
const showSweptGround = ref(true);
const sweptFootprints = ref<LonLat[][]>([]);
let lastSweepAt = -1;
/** 地面绿色覆盖按回放帧号累计，每 5 帧着一次色 */
const SWEEP_FRAME_STEP = 5;
const SWEEP_MAX = 260;
/** 回放/双屏默认展开右侧飞行控制台，避免操作条“找不到” */
const flightDockOpen = ref(true);
const flightDockAvailable = computed(
  () => view.value === 'layers' || view.value === 'dual' || view.value === 'replay' || view.value === 'dash'
);
const showFlightDock = computed(() => flightDockOpen.value && flightDockAvailable.value);
/** 底部精简回放条：回放/总览始终可见；侧栏打开时仍保留，便于大屏操作 */
const showReplayBar = computed(() => view.value === 'replay' || view.value === 'dash');

function footprintLayer() {
  return new VectorLayer({
    source: footprintSource,
    zIndex: 8,
    style: (feature) => {
      const swept = feature.get('kind') === 'swept';
      return new Style({
        fill: new Fill({
          color: swept ? 'rgba(63, 185, 80, 0.22)' : 'rgba(210, 153, 34, 0.28)'
        }),
        stroke: new Stroke({
          color: swept ? '#3fb950' : '#d29922',
          width: swept ? 1 : 2
        })
      });
    }
  });
}
let map: Map | null = null;
let monitorMap: Map | null = null;
let monitorLoaded = false;
let fitted = false;
let draw: Draw | null = null;
let modify: Modify | null = null;
let mapBaseLayer: TileLayer | null = null;
let dualBaseLayer: TileLayer | null = null;
let monitorBaseLayer: TileLayer | null = null;

/* ---------- 图层控制（底图 / 分组显隐 / 地形 / 视角书签） ---------- */

const PREF_KEY = 'mag.gis.mapPrefs.v1';
const BOOKMARK_KEY = 'mag.gis.mapBookmarks.v1';

function readPrefs(): { baseMap?: BaseMapKind; filter?: LayerFilterState; terrainEx?: number } {
  try {
    const raw = localStorage.getItem(PREF_KEY);
    return raw
      ? (JSON.parse(raw) as { baseMap?: BaseMapKind; filter?: LayerFilterState; terrainEx?: number })
      : {};
  } catch {
    return {};
  }
}

const prefs = readPrefs();
/** 默认卫星影像（高德/Esri）；本地若曾存 dark/none 仍尊重用户选择 */
const baseMap = ref<BaseMapKind>(prefs.baseMap ?? 'imagery');
const layerFilter = ref<LayerFilterState>(prefs.filter ?? {});
const terrainEx = ref(Number.isFinite(Number(prefs.terrainEx)) ? Number(prefs.terrainEx) : 1);
const orbit = ref<CameraOrbit>({ heading: 0, pitch: -90, height: 28000 });
const bookmarks = ref<MapBookmark[]>(readBookmarks());

function readBookmarks(): MapBookmark[] {
  try {
    const raw = localStorage.getItem(BOOKMARK_KEY);
    const list = raw ? (JSON.parse(raw) as MapBookmark[]) : [];
    return Array.isArray(list) ? list.filter((b) => b?.id && b?.view) : [];
  } catch {
    return [];
  }
}

function persistPrefs() {
  try {
    localStorage.setItem(
      PREF_KEY,
      JSON.stringify({ baseMap: baseMap.value, filter: layerFilter.value, terrainEx: terrainEx.value })
    );
  } catch {
    /* 隐私模式下忽略 */
  }
}

function persistBookmarks() {
  try {
    localStorage.setItem(BOOKMARK_KEY, JSON.stringify(bookmarks.value.slice(0, 20)));
  } catch {
    /* 隐私模式下忽略 */
  }
}

/** 底图切换：2D 三个地图实例 + 三维球同步 */
function applyBaseMap(kind: BaseMapKind) {
  const swap = (inst: Map | null, old: TileLayer | null): TileLayer | null => {
    const next = createBaseLayer(kind);
    if (!inst) return next;
    if (old) inst.removeLayer(old);
    if (next) inst.addLayer(next);
    return next;
  };
  mapBaseLayer = swap(map, mapBaseLayer);
  dualBaseLayer = swap(dualMap, dualBaseLayer);
  monitorBaseLayer = swap(monitorMap, monitorBaseLayer);
  cesiumRef.value?.setBaseMap(kind);
  persistPrefs();
}

function onLayerFilter(next: LayerFilterState) {
  layerFilter.value = next;
  vectorSource.changed();
  cesiumRef.value?.setSpatialFilter(next);
  persistPrefs();
}

const mapTypes = computed(() => {
  const counts = new globalThis.Map<string, number>();
  for (const row of layerRows.value) counts.set(row.objType, (counts.get(row.objType) || 0) + 1);
  return [...counts.entries()].map(([value, count]) => ({ value, label: typeLabel(value), count }));
});

function onCameraIdle(next: CameraOrbit) {
  orbit.value = next;
}

function currentBookmarkView(): MapBookmark['view'] {
  const olInst = dualMap ?? map;
  const ol = olInst ? captureOlViewState(olInst) : null;
  const cam = cesiumRef.value?.captureCameraState?.();
  const lon = cam && Number.isFinite(cam.lon) ? cam.lon : ol?.lon ?? 121.47;
  const lat = cam && Number.isFinite(cam.lat) ? cam.lat : ol?.lat ?? 31.23;
  return {
    lon,
    lat,
    zoom: ol?.zoom ?? 11,
    height: cam?.height ?? 28000,
    heading: cam?.heading,
    pitch: cam?.pitch
  };
}

async function saveBookmark() {
  try {
    const { value } = await ElMessageBox.prompt('给当前视角起个名字', '收藏视角', {
      inputValue: `视角 ${bookmarks.value.length + 1}`,
      inputPattern: /\S+/,
      inputErrorMessage: '名称不能为空'
    });
    const name = String(value || '').trim();
    if (!name) return;
    bookmarks.value = [
      { id: `bm-${Date.now()}`, name: name.slice(0, 40), createdAt: Date.now(), view: currentBookmarkView() },
      ...bookmarks.value
    ];
    persistBookmarks();
    ElMessage.success('已收藏当前视角');
  } catch {
    /* 取消 */
  }
}

/** 书签/复位需要同时改中心与缩放（同步工具默认只改中心） */
function applyOlView(inst: Map | null, view: { lon: number; lat: number; zoom?: number }) {
  if (!inst) return;
  const v = inst.getView();
  v.setCenter(fromLonLat([view.lon, view.lat]));
  const z = Number(view.zoom);
  if (Number.isFinite(z)) v.setZoom(z);
}

function gotoBookmark(bm: MapBookmark) {
  if (flightFollowOn()) observe.value = 'free';
  const { lon, lat, zoom, height, heading, pitch } = bm.view;
  dualSyncGate.begin('ol', { lon, lat, zoom: zoom ?? 11, height: height ?? 28000 });
  applyOlView(dualMap, { lon, lat, zoom });
  applyOlView(map, { lon, lat, zoom });
  cesiumRef.value?.applyBookmark({ lon, lat, height, heading, pitch });
  dualSyncGate.end();
}

function deleteBookmark(id: string) {
  bookmarks.value = bookmarks.value.filter((b) => b.id !== id);
  persistBookmarks();
}

function resetView() {
  if (flightFollowOn()) observe.value = 'free';
  const home = { lon: 121.47, lat: 31.23, zoom: 11 };
  orbit.value = { heading: 0, pitch: -90, height: 28000 };
  dualSyncGate.begin('ol', { ...home, height: 28000 });
  applyOlView(dualMap, home);
  applyOlView(map, home);
  cesiumRef.value?.applyBookmark({ ...home, height: 28000, heading: 0, pitch: -90 });
  dualSyncGate.end();
}

function onBaseMapChange(kind: BaseMapKind) {
  baseMap.value = kind;
  applyBaseMap(kind);
}

function onOrbitChange(next: CameraOrbit) {
  orbit.value = next;
  cesiumRef.value?.setCameraOrbit(next);
}

function onTerrainEx(v: number) {
  terrainEx.value = v;
  cesiumRef.value?.setTerrainExaggeration(v);
  persistPrefs();
}

function roundCoord(pair: number[]) {
  return [Math.round(pair[0] * 1e6) / 1e6, Math.round(pair[1] * 1e6) / 1e6];
}

function geometryJson(geom: Geometry): string | null {
  const clone = geom.clone();
  clone.transform('EPSG:3857', 'EPSG:4326');
  const type = clone.getType();
  if (type === 'Point') {
    const c = (clone as unknown as { getCoordinates: () => number[] }).getCoordinates();
    return JSON.stringify({ type: 'Point', coordinates: roundCoord(c) });
  }
  if (type === 'LineString') {
    const cs = (clone as unknown as { getCoordinates: () => number[][] }).getCoordinates();
    return JSON.stringify({ type: 'LineString', coordinates: cs.map(roundCoord) });
  }
  if (type === 'Polygon') {
    const rings = (clone as unknown as { getCoordinates: () => number[][][] }).getCoordinates();
    return JSON.stringify({ type: 'Polygon', coordinates: rings.map((ring) => ring.map(roundCoord)) });
  }
  return null;
}

function attrsJson() {
  const attrs: Record<string, unknown> = {};
  if (noteType.value) attrs.text = form.value.note || form.value.name;
  if (lineType.value && form.value.widthM > 0) attrs.width = form.value.widthM;
  return JSON.stringify(attrs);
}

function parseAttrs(raw: unknown): { text?: string; width?: number } {
  if (!raw) return {};
  try {
    const obj = typeof raw === 'string' ? JSON.parse(raw) : raw;
    return {
      text: obj?.text != null ? String(obj.text) : undefined,
      width: obj?.width != null ? Number(obj.width) : undefined
    };
  } catch {
    return {};
  }
}

/** #rrggbb → rgba()，用于分组透明度 */
function withAlpha(hex: string, alpha: number) {
  if (!(alpha < 1)) return hex;
  const raw = hex.replace('#', '');
  const full = raw.length === 3 ? raw.split('').map((c) => c + c).join('') : raw;
  const int = Number.parseInt(full, 16);
  if (!Number.isFinite(int)) return hex;
  const r = (int >> 16) & 255;
  const g = (int >> 8) & 255;
  const b = int & 255;
  return `rgba(${r}, ${g}, ${b}, ${Math.max(0, alpha).toFixed(3)})`;
}

function featureStyle(feature: FeatureLike) {
  const kind = feature.getGeometry()?.getType() ?? '';
  const objType = String(feature.get('objType') || '');
  const st = layerFilter.value[objType];
  if (st && st.visible === false) return undefined;
  const alpha = st?.opacity ?? 1;
  const fid = Number(feature.get('id'));
  const active = fid === selectedId.value || fid === highlightFeatureId.value;
  const color = objType === 'restricted_zone' ? '#f85149' : objType === 'operation_route' ? '#d29922' : objType === 'map_note' ? '#e6edf3' : '#00d4ff';
  const regionName =
    flightPreview.value && showRegionLabels.value && (kind === 'Polygon' || kind === 'MultiPolygon')
      ? String(feature.get('name') || '').trim()
      : '';
  const text = objType === 'map_note' ? String(feature.get('name') || '') : regionName;
  const label = text
    ? new Text({
        text,
        offsetY: -14,
        font: '12px sans-serif',
        fill: new Fill({ color: '#e6edf3' }),
        backgroundFill: new Fill({ color: 'rgba(13,17,23,0.8)' }),
        padding: [2, 4, 2, 4]
      })
    : undefined;
  if (kind === 'Point' || kind === 'MultiPoint') {
    return new Style({
      image: new CircleStyle({
        radius: active ? 8 : 6,
        fill: new Fill({ color: withAlpha(color, alpha) }),
        stroke: new Stroke({ color: '#e6f7ff', width: active ? 2 : 1 })
      }),
      text: label
    });
  }
  if (kind === 'LineString' || kind === 'MultiLineString') {
    return new Style({ stroke: new Stroke({ color: withAlpha(color, alpha), width: active ? 4 : 2 }) });
  }
  return new Style({
    fill: new Fill({ color: withAlpha(color, (active ? 0.35 : 0.22) * alpha) }),
    stroke: new Stroke({ color: withAlpha(color, alpha), width: active ? 2.5 : 1.5 }),
    text: label
  });
}

function bodyFromFeature(feature: Feature<Geometry>, geometry: string): SpatialSaveBody {
  const id = feature.get('id') as number | undefined;
  const name = noteType.value ? (form.value.note || form.value.name || '标注') : (form.value.name || '新对象');
  return {
    id: id || undefined,
    objType: form.value.objType,
    projectId: projectId.value,
    name: name.slice(0, 128),
    code: (feature.get('code') as string) || `DR-${Date.now()}`,
    description: noteType.value ? form.value.note : name,
    geometry,
    altitudeMin: form.value.altitudeMin,
    altitudeMax: form.value.altitudeMax,
    attrs: attrsJson(),
    status: 'active',
    createdBy: actor.value,
    updatedBy: actor.value
  };
}

function fillFormFromFeature(feature: FeatureLike) {
  const extra = parseAttrs(feature.get('attrs'));
  form.value.name = String(feature.get('name') || '');
  form.value.objType = String(feature.get('objType') || form.value.objType);
  const altMin = feature.get('altitudeMin');
  const altMax = feature.get('altitudeMax');
  if (altMin != null && altMin !== '') form.value.altitudeMin = Number(altMin);
  if (altMax != null && altMax !== '') form.value.altitudeMax = Number(altMax);
  if (extra.width != null && Number.isFinite(extra.width)) form.value.widthM = extra.width;
  if (extra.text) form.value.note = extra.text;
  const pid = feature.get('projectId');
  if (pid != null && pid !== '') projectId.value = Number(pid);
}

function selectFeature(feature: Feature<Geometry> | null) {
  selectedId.value = feature ? (Number(feature.get('id')) || null) : null;
  if (feature) fillFormFromFeature(feature);
  vectorSource.changed();
}

function clearInteractions() {
  if (!map) return;
  if (draw) {
    map.removeInteraction(draw);
    draw = null;
  }
  if (modify) {
    map.removeInteraction(modify);
    modify = null;
  }
}

function bindInteractions() {
  if (!map) return;
  clearInteractions();
  if (tool.value === 'edit') {
    modify = new Modify({
      source: vectorSource,
      filter: (f) => f.get('id') != null && f.get('objType') !== 'airport_buffer'
    });
    modify.on('modifyend', (evt) => {
      evt.features.forEach((f) => {
        const feature = f as Feature<Geometry>;
        selectFeature(feature);
        const geometry = feature.getGeometry();
        const json = geometry ? geometryJson(geometry) : null;
        if (json) void persist(feature, json, false);
      });
    });
    map.addInteraction(modify);
    return;
  }
  const typeMap: Partial<Record<Tool, 'Point' | 'LineString' | 'Polygon'>> = {
    point: 'Point',
    note: 'Point',
    line: 'LineString',
    poly: 'Polygon'
  };
  const drawType = typeMap[tool.value];
  if (!drawType) return;
  draw = new Draw({ source: vectorSource, type: drawType });
  draw.on('drawend', (evt: DrawEvent) => {
    const feature = evt.feature as Feature<Geometry>;
    const geometry = feature.getGeometry();
    const json = geometry ? geometryJson(geometry) : null;
    if (!json) return;
    feature.set('objType', form.value.objType);
    feature.set('name', noteType.value ? form.value.note : form.value.name);
    void persist(feature, json, true);
  });
  map.addInteraction(draw);
}

async function persist(feature: Feature<Geometry>, geometry: string, isNew: boolean) {
  saving.value = true;
  try {
    const body = bodyFromFeature(feature, geometry);
    if (!body.name.trim()) {
      ElMessage.warning('请先填写名称');
      if (isNew) vectorSource.removeFeature(feature);
      return;
    }
    if (isNew) {
      body.id = undefined;
      body.code = `DR-${Date.now()}`;
      await createSpatial(body);
      ElMessage.success('已写入数据库');
    } else if (body.id) {
      await updateSpatial(body);
      ElMessage.success('已更新数据库');
    } else {
      ElMessage.warning('对象没有库内编号');
      return;
    }
    await loadLayers();
  } catch (e) {
    if (isNew) vectorSource.removeFeature(feature);
    toastErr(e, '入库失败');
  } finally {
    saving.value = false;
  }
}

async function saveSelected() {
  const feature = vectorSource.getFeatures().find((f) => f.get('id') === selectedId.value);
  if (!feature) {
    ElMessage.warning('请先点选一个对象');
    return;
  }
  const geometry = feature.getGeometry();
  const json = geometry ? geometryJson(geometry) : null;
  if (!json) return;
  feature.set('name', noteType.value ? form.value.note : form.value.name);
  feature.set('objType', form.value.objType);
  await persist(feature, json, false);
}

async function removeSelected() {
  if (!selectedId.value) {
    ElMessage.warning('请先点选一个对象');
    return;
  }
  await ElMessageBox.confirm('从数据库删除该对象？删除后地图不再显示。', '删除', { type: 'warning' });
  saving.value = true;
  try {
    await deleteSpatial(selectedId.value);
    selectedId.value = null;
    ElMessage.success('已从数据库删除');
    await loadLayers();
  } catch (e) {
    toastErr(e, '删除失败');
  } finally {
    saving.value = false;
  }
}

function onTool(next: Tool) {
  tool.value = next;
  if (next === 'note') form.value.objType = 'map_note';
  else if (next === 'point' && form.value.objType !== 'airport_point' && form.value.objType !== 'map_note') form.value.objType = 'airport_point';
  else if (next === 'line' && !lineType.value) form.value.objType = 'operation_route';
  else if (next === 'poly' && !['restricted_zone', 'project_area', 'flight_level', 'safety_boundary'].includes(form.value.objType)) {
    form.value.objType = 'restricted_zone';
  }
  bindInteractions();
}

function ensureMap() {
  if (map || !mapEl.value) return;
  wmsLayer = createMagWmsLayer(wmsOn.value);
  wmtsLayer = createMagWmtsLayer(wmtsOn.value);
  if (!mapBaseLayer) mapBaseLayer = createBaseLayer(baseMap.value);
  map = new Map({
    target: mapEl.value,
    layers: [
      ...(mapBaseLayer ? [mapBaseLayer] : []),
      wmsLayer,
      wmtsLayer,
      new VectorLayer({ source: vectorSource, style: featureStyle, zIndex: 3 }),
      footprintLayer()
    ],
    view: new View({
      center: fromLonLat([121.47, 31.23]),
      zoom: 11,
      minZoom: 3,
      maxZoom: 18
    })
  });
  map.on('singleclick', (evt) => {
    if (tool.value !== 'pan' && tool.value !== 'edit') return;
    const hit = map?.forEachFeatureAtPixel(evt.pixel, (f) => f as Feature<Geometry>, {
      layerFilter: (layer) => layer.getSource() !== footprintSource
    });
    selectFeature(hit || null);
    if (!hit || !flightPreview.value || !showRegionLabels.value) return;
    const kind = hit.getGeometry()?.getType();
    const id = Number(hit.get('id'));
    if ((kind === 'Polygon' || kind === 'MultiPolygon') && Number.isFinite(id) && id > 0) {
      focusSpatialOnMaps(id);
    }
  });
  bindInteractions();
}

function fitFeatures() {
  if (!map) return;
  const extent = vectorSource.getExtent();
  if (!extent || !Number.isFinite(extent[0])) return;
  map.getView().fit(extent, { padding: [40, 40, 40, 40], maxZoom: 14, duration: 200 });
}

/* ---------- P2-1：monitor 视图原生 2D（设备位置） ---------- */

const monitorEl = ref<HTMLDivElement | null>(null);
const positions = ref<Record<string, unknown>[]>([]);
const monitorLoading = ref(false);
const focusSn = ref('');

/* ---------- 飞行监控：阈值告警 + 断流提示 ---------- */

function deviceKey(d: Record<string, unknown>): string {
  return String(d.deviceSn ?? d.sn ?? d.deviceId ?? '');
}

const monitorDeviceKey = ref('');
/** 设备水平速度（由相邻两次定位差算得，m/s）；positions 接口不含速度字段 */
const speedByDevice = ref<Record<string, number>>({});
/** 设备航向（相邻两次定位的移动方位角，°，北为 0）；静止保持上次航向 */
const headingByDevice = ref<Record<string, number>>({});
const fixPrev = new globalThis.Map<string, { lat: number; lon: number; ts: number }>();

/** 监控设备清单：包含无最新定位的设备（便于观察断流/电量），地图仅绘制有坐标的点 */
const monitorDevices = computed(() => positions.value.filter((d) => deviceKey(d) !== ''));

const monitorDevice = computed<Record<string, unknown> | null>(() => {
  const list = monitorDevices.value;
  if (!list.length) return null;
  return list.find((d) => deviceKey(d) === monitorDeviceKey.value) ?? list[0];
});

const monitorSample = computed<FlightSample | null>(() => {
  const d = monitorDevice.value;
  if (!d) return null;
  return {
    batteryPct: numOrNull(d.battery),
    altitude: numOrNull(d.alt),
    speedMs: speedByDevice.value[deviceKey(d)] ?? null,
    ts: numOrNull(d.ts)
  };
});

const {
  thresholds: alertThresholds,
  alerts: monitorAlerts,
  frameAgeSec: monitorFrameAge,
  now: monitorClock,
  markFrame: markMonitorFrame,
  reset: resetMonitorAlerts
} = useFlightAlerts({
  sample: monitorSample,
  enabled: computed(() => view.value === 'monitor')
});

watch(monitorDeviceKey, () => resetMonitorAlerts());

/** 移动方位角（°，正北 0 顺时针）。退化位移返回 null。 */
function bearingDeg(lon1: number, lat1: number, lon2: number, lat2: number): number | null {
  const toRad = (d: number) => (d * Math.PI) / 180;
  const p1 = toRad(lat1);
  const p2 = toRad(lat2);
  const dl = toRad(lon2 - lon1);
  const y = Math.sin(dl) * Math.cos(p2);
  const x = Math.cos(p1) * Math.sin(p2) - Math.sin(p1) * Math.cos(p2) * Math.cos(dl);
  const deg = (Math.atan2(y, x) * 180) / Math.PI;
  return Number.isFinite(deg) ? (deg + 360) % 360 : null;
}

/** 定位刷新 → 由位移/时间差估算速度，供超速告警使用（仅接受 0–200 m/s 的合理值） */
watch(positions, (list) => {
  const at = Date.now();
  for (const d of list) {
    const lat = Number(d.lat);
    const lon = Number(d.lon);
    if (!Number.isFinite(lat) || !Number.isFinite(lon)) continue;
    const key = deviceKey(d);
    if (!key) continue;
    const ts = numOrNull(d.ts) ?? at;
    const prev = fixPrev.get(key);
    if (prev && ts > prev.ts + 200) {
      const dist = metersBetween(prev.lon, prev.lat, lon, lat);
      const v = dist / ((ts - prev.ts) / 1000);
      if (Number.isFinite(v) && v >= 0 && v < 200) {
        speedByDevice.value = { ...speedByDevice.value, [key]: v };
      }
      // 位移超过 2 m 才更新航向，避免漂移抖动
      if (dist > 2) {
        const brg = bearingDeg(prev.lon, prev.lat, lon, lat);
        if (brg != null) headingByDevice.value = { ...headingByDevice.value, [key]: brg };
      }
    }
    fixPrev.set(key, { lat, lon, ts });
    const mx = numOrNull(d.magX);
    const my = numOrNull(d.magY);
    const mz = numOrNull(d.magZ);
    const magTs = numOrNull(d.magTs) ?? ts;
    if (mx != null && my != null && mz != null) {
      const prevMag = magMemory.value[key];
      const changed = !prevMag || prevMag.t !== magTs || prevMag.x !== mx || prevMag.y !== my || prevMag.z !== mz;
      if (changed) {
        const f = Math.hypot(mx, my, mz);
        magMemory.value = {
          ...magMemory.value,
          [key]: {
            x: mx,
            y: my,
            z: mz,
            t: magTs,
            prevX: prevMag?.x ?? mx,
            prevY: prevMag?.y ?? my,
            prevZ: prevMag?.z ?? mz,
            prevT: prevMag?.t ?? magTs,
            sum: (prevMag?.sum ?? 0) + f,
            n: (prevMag?.n ?? 0) + 1
          }
        };
      }
    }
    const focused = monitorDeviceKey.value || deviceKey(list[0] ?? {});
    if (key === focused) {
      const prevTrail = liveTrail.value[liveTrail.value.length - 1];
      if (!prevTrail || Math.abs(prevTrail.lon - lon) > 1e-6 || Math.abs(prevTrail.lat - lat) > 1e-6) {
        liveTrail.value = [...liveTrail.value, { lon, lat }].slice(-800);
      }
    }
  }
});


function positionStyle(feature: FeatureLike) {
  const online = String(feature.get('onlineStatus')) === 'ONLINE';
  const fix = Number(feature.get('gnssFix') ?? 0) > 0;
  const color = online ? (fix ? '#52c41a' : '#faad14') : '#57606a';
  return new Style({
    image: new CircleStyle({
      radius: 7,
      fill: new Fill({ color }),
      stroke: new Stroke({ color: '#e6f7ff', width: 1.5 })
    }),
    text: new Text({
      text: String(feature.get('deviceSn') || ''),
      offsetY: -16,
      font: '11px sans-serif',
      fill: new Fill({ color: '#e6edf3' }),
      backgroundFill: new Fill({ color: 'rgba(13,17,23,0.8)' }),
      padding: [2, 4, 2, 4]
    })
  });
}

function ensureMonitorMap() {
  if (monitorMap || !monitorEl.value) return;
  monitorWms = createMagWmsLayer(wmsOn.value);
  monitorWmts = createMagWmtsLayer(wmtsOn.value);
  if (!monitorBaseLayer) monitorBaseLayer = createBaseLayer(baseMap.value);
  monitorMap = new Map({
    target: monitorEl.value,
    layers: [
      ...(monitorBaseLayer ? [monitorBaseLayer] : []),
      monitorWms,
      monitorWmts,
      new VectorLayer({ source: positionSource, style: positionStyle, zIndex: 4 })
    ],
    view: new View({
      center: fromLonLat([121.47, 31.23]),
      zoom: 11,
      minZoom: 3,
      maxZoom: 18
    })
  });
}

async function loadPositions() {
  monitorLoading.value = true;
  try {
    const res = await fetchMonitorPositions();
    const devices = (res.data?.devices ?? []) as Record<string, unknown>[];
    positions.value = devices;
    positionSource.clear();
    const feats: Feature<Geometry>[] = [];
    for (const d of devices) {
      const lat = Number(d.lat);
      const lon = Number(d.lon);
      if (!Number.isFinite(lat) || !Number.isFinite(lon) || (lat === 0 && lon === 0)) continue;
      const f = new Feature({ geometry: new Point(fromLonLat([lon, lat])) });
      f.set('deviceSn', d.deviceSn);
      f.set('onlineStatus', d.onlineStatus);
      f.set('gnssFix', d.gnssFix);
      feats.push(f);
    }
    positionSource.addFeatures(feats);
    if (monitorMap) {
      const hit = focusSn.value ? findDeviceLonLat(focusSn.value) : null;
      if (hit) {
        monitorMap.getView().animate({
          center: fromLonLat([hit.lon, hit.lat]),
          zoom: 15,
          duration: 400
        });
        focusSn.value = '';
      } else {
        const extent = positionSource.getExtent();
        if (extent && Number.isFinite(extent[0])) {
          monitorMap.getView().fit(extent, { padding: [40, 40, 40, 40], maxZoom: 14, duration: 200 });
        }
      }
      nextTick(() => monitorMap?.updateSize());
    }
    monitorLoaded = true;
    markMonitorFrame();
  } catch (e) {
    toastErr(e, '设备位置加载失败');
  } finally {
    monitorLoading.value = false;
  }
}

const { pushState: monitorPushState } = useTelemetrySocket(() => {
  markMonitorFrame();
  throttledMonitorReload();
});
/** 三维实时实体开关：开启时 WS 推送也会在 globe 视图刷新设备定位 */
const showLiveCraft = ref(true);
const globeViewOn = computed(() => view.value === 'dual' || view.value === 'dash' || view.value === 'layers');
const throttledMonitorReload = useThrottledReload(() => {
  if (view.value === 'monitor') void loadPositions();
  else if (showLiveCraft.value && globeViewOn.value) void loadPositions();
}, 5000);
/** WS 不可用时兜底轮询（8 s），保证监控数据持续刷新、断流判定不被 WS 状态误伤 */
let monitorPollTimer = 0;

function syncOverlayLayers() {
  wmsLayer?.setVisible(wmsOn.value);
  wmtsLayer?.setVisible(wmtsOn.value);
  dualWms?.setVisible(wmsOn.value);
  dualWmts?.setVisible(wmtsOn.value);
  monitorWms?.setVisible(wmsOn.value);
  monitorWmts?.setVisible(wmtsOn.value);
}

function flightFollowOn() {
  return flightPreview.value && observe.value !== 'free';
}

function pushOlToCesium() {
  if (flightFollowOn()) return;
  if (!dualLinkCenter.value || !dualMap || view.value !== 'dual') return;
  if (dualSyncGate.blocked('ol')) return;
  const state = captureOlViewState(dualMap);
  if (!state) return;
  // 只比中心，忽略 zoom/height（两侧宽度不同会漂移）
  if (dualSyncGate.redundant({ ...state, zoom: 0, height: 0 })) return;
  dualSyncGate.begin('ol', { ...state, zoom: 0, height: 0 });
  // 只推中心，保留 Cesium 当前相机高度与俯仰
  cesiumRef.value?.applyViewState({
    lon: state.lon,
    lat: state.lat,
    zoom: state.zoom,
    widthPx: state.widthPx,
    keepHeight: true
  });
  dualSyncGate.end();
}

function onDualOlViewChange() {
  if (view.value !== 'dual') return;
  if (dualSyncGate.blocked('ol')) return;
  pushOlToCesium();
}

function onCesiumCameraChange(state: DualViewState) {
  if (flightFollowOn()) return;
  if (!dualLinkCenter.value || view.value !== 'dual' || !dualMap) return;
  if (dualSyncGate.blocked('cesium')) return;
  if (dualSyncGate.redundant({ ...state, zoom: 0, height: 0 })) return;
  dualSyncGate.begin('cesium', { ...state, zoom: 0, height: 0 });
  // 只改 2D 中心，绝不 setZoom（否则会与 Cesium 高度换算互相放大）
  const viewOl = dualMap.getView();
  const curZoom = viewOl.getZoom() ?? 11;
  applyViewStateToOl(
    dualMap,
    {
      lon: state.lon,
      lat: state.lat,
      zoom: curZoom
    },
    false
  );
  dualSyncGate.end();
}

function unbindDualOlSync() {
  dualOlUnbind?.();
  dualOlUnbind = null;
}

function bindDualOlSync() {
  if (!dualMap || !dualLinkCenter.value) {
    unbindDualOlSync();
    return;
  }
  if (dualOlUnbind) return;
  const onEnd = () => onDualOlViewChange();
  dualMap.on('moveend', onEnd);
  dualOlUnbind = () => {
    dualMap?.un('moveend', onEnd);
  };
}

function ensureDualMap() {
  if (dualMap || !dualOlEl.value) return;
  dualWms = createMagWmsLayer(wmsOn.value);
  dualWmts = createMagWmtsLayer(wmtsOn.value);
  if (!dualBaseLayer) dualBaseLayer = createBaseLayer(baseMap.value);
  dualMap = new Map({
    target: dualOlEl.value,
    layers: [
      ...(dualBaseLayer ? [dualBaseLayer] : []),
      dualWms,
      dualWmts,
      new VectorLayer({ source: vectorSource, style: featureStyle, zIndex: 3 }),
      footprintLayer()
    ],
    view: new View({
      center: fromLonLat([121.47, 31.23]),
      zoom: 11,
      minZoom: 3,
      maxZoom: 18
    })
  });
  dualMap.on('singleclick', (evt) => {
    const hit = dualMap?.forEachFeatureAtPixel(evt.pixel, (f) => f as Feature<Geometry>, {
      layerFilter: (layer) => layer.getSource() !== footprintSource
    });
    if (hit) {
      const id = Number(hit.get('id'));
      if (Number.isFinite(id) && id > 0) selectDualLayer(id);
      else selectFeature(hit);
    } else {
      selectFeature(null);
      highlightFeatureId.value = null;
      vectorSource.changed();
    }
  });
  // 默认不绑定联动；勾选「中心联动」后再绑
}

const spatialRev = ref(0);
const missions = ref<MagMission[]>([]);
const selectedMissionId = ref<number | null>(null);
const replayPoints = ref<MagNavPoint[]>([]);
const replayMeta = ref<MagReplayMeta | null>(null);
/** 回放播放器：倍速 0.5–8x / 暂停续播 / 逐帧 / 事件标记 */
const playback = useReplayPlayback({
  points: replayPoints,
  events: computed(() => replayMeta.value?.events)
});
const {
  cursor: replayCursor,
  index: replayIndex,
  playing,
  speed: replaySpeed,
  speedChoices: replaySpeeds,
  events: replayEvents,
  pause: stopPlay,
  toggle: togglePlay,
  step: stepReplay,
  seek: seekReplayFrame,
  seekProgress
} = playback;
const replayLoading = ref(false);
const trackColorMode = ref<'altitude' | 'deltaF'>('altitude');
const trackScalars = ref<Array<number | null> | null>(null);
const trackColorBusy = ref(false);
const trackMarkers = ref<TrackMarker[]>([]);
const homeRing = ref<HomeRing | null>(null);
const magGrid = ref<MagSurfaceGrid | null>(null);
const savedGridProductId = ref<number | null>(null);
const mapProductRows = ref<MagMapProduct[]>([]);
const coverageCells = ref<MagCoverageCell[]>([]);
const calibRows = ref<MagCalib[]>([]);
const spaceWx = ref<{ latestKp?: number | null; stormWindow?: boolean | null; observedAt?: string | null; error?: string | null } | null>(null);
const sceneNow = ref(Date.now());
const pinnedSceneMs = ref<number | null>(null);
const selectedTwinId = ref<number | null>(null);
const previewPose = ref<(TwinPose & { deviceId: number }) | null>(null);
const magMemory = ref<Record<string, {
  x: number; y: number; z: number; t: number;
  prevX: number; prevY: number; prevZ: number; prevT: number;
  sum: number; n: number;
}>>({});
const liveTrail = ref<Array<{ lon: number; lat: number }>>([]);
const surfaceSaving = ref(false);
const showMagSurface = ref(true);
const showSceneTrack = computed(
  () => view.value === 'replay' || view.value === 'dual' || view.value === 'dash' || flightPreview.value
);
const sceneAtMs = computed(() => {
  let replayMs: number | null = null;
  if (showSceneTrack.value && replayPoints.value.length) {
    const point = replayPoints.value[Math.min(replayIndex.value, replayPoints.value.length - 1)];
    replayMs = parseTimeMs(point?.ts);
  }
  return sceneInstant({
    liveMs: sceneNow.value,
    replayMs,
    pinnedMs: pinnedSceneMs.value,
    replaying: showSceneTrack.value && replayMs != null
  });
});
const activeMapProduct = computed(() => pickMapProduct(mapProductRows.value, sceneAtMs.value));
const gridProductId = computed(() => (activeMapProduct.value?.id == null ? null : Number(activeMapProduct.value.id)));
const gridProductResolution = computed(() => {
  const res = Number(activeMapProduct.value?.resolutionM);
  return Number.isFinite(res) && res > 0 ? res : null;
});
const sceneGrid = computed(() => {
  const fromProduct = parseSurfaceGrid(activeMapProduct.value?.metaJson);
  if (magGrid.value && savedGridProductId.value != null && savedGridProductId.value === gridProductId.value) {
    return magGrid.value;
  }
  if (fromProduct) return fromProduct;
  if (!showSceneTrack.value) return null;
  const useDelta = trackColorMode.value === 'deltaF' && !!trackScalars.value;
  return gridFromSamples(
    replayPoints.value.map((p, i) => ({
      lon: Number(p.lon),
      lat: Number(p.lat),
      value: useDelta ? (trackScalars.value?.[i] ?? null) : Number(p.altitude)
    })),
    {
      field: useDelta ? 'deltaF' : 'F',
      legendTitle: useDelta ? 'ΔF' : '高度',
      unit: useDelta ? 'nT' : 'm'
    }
  );
});
/**
 * 剖面取值网格：剖面要回答的是「沿测线磁异常怎么变」，不是「地形多高」。
 * 1) 磁图产品网格且是 ΔF → 直接用；
 * 2) 否则用对齐后的磁测帧铺一张 ΔF 网格（与色面回退网格同几何）；
 * 3) 都没有 → null，剖面退回色面（高程）并在卡片上明确标注。
 */
const anomalyGrid = computed<MagSurfaceGrid | null>(() => {
  if (sceneGrid.value && sceneGrid.value.field === 'deltaF') return sceneGrid.value;
  const scalars = trackScalars.value;
  if (!scalars || !scalars.some((v) => v != null)) return null;
  return gridFromSamples(
    replayPoints.value.map((p, i) => ({ lon: Number(p.lon), lat: Number(p.lat), value: scalars[i] ?? null })),
    { field: 'deltaF', legendTitle: 'ΔF', unit: 'nT' }
  );
});
let anomalyBusy = false;
/** 进入剖面模式时按需加载 ΔF（对齐磁测帧）；失败不阻塞，剖面退回高程并标注 */
async function ensureAnomalyGrid() {
  if (anomalyGrid.value || anomalyBusy || !showSceneTrack.value) return;
  anomalyBusy = true;
  try {
    const scalars = await loadDeltaScalars();
    if (scalars && scalars.some((v) => v != null)) trackScalars.value = scalars;
  } catch {
    // 静默：没有可对齐的磁测时，剖面只能显示高程
  } finally {
    anomalyBusy = false;
  }
}

/** 逐测点的对齐 ΔF（经纬度 + nT），供剖面按「剖面走廊」直接取实测点，而不是从网格插值 */
const profileFrames = computed<Array<{ lon: number; lat: number; value: number }>>(() => {
  const scalars = trackScalars.value;
  if (!scalars) return [];
  const out: Array<{ lon: number; lat: number; value: number }> = [];
  replayPoints.value.forEach((p, i) => {
    const v = scalars[i];
    const lon = Number(p.lon);
    const lat = Number(p.lat);
    if (v == null || !Number.isFinite(v) || !Number.isFinite(lon) || !Number.isFinite(lat)) return;
    out.push({ lon, lat, value: v });
  });
  return out;
});

/**
 * 把当前任务的磁异常 ΔF 按产品标称分辨率重采样成规则网格，写入产品 meta_json.surfaceGrid。
 * 写完后 3D 色面/剖面直接用产品网格（不依赖产品是否由算法产物生成），刷新页面也还在。
 */
async function saveAnomalySurface() {
  if (surfaceSaving.value) return;
  const pid = gridProductId.value;
  if (pid == null) {
    ElMessage.warning('当前任务所属项目没有磁图产品，无法写入色面');
    return;
  }
  const pts = profileFrames.value;
  if (pts.length < 20) {
    ElMessage.warning(`可对齐的磁测点只有 ${pts.length} 个，不足以生成色面`);
    return;
  }
  surfaceSaving.value = true;
  try {
    const cellM = Math.max(gridProductResolution.value ?? 10, 2);
    const grid = gridFromPointsResampled(pts, {
      cellM,
      maxCells: 60_000,
      field: 'deltaF',
      unit: 'nT',
      legendTitle: 'ΔF',
      zScale: 80
    });
    if (!grid) {
      ElMessage.warning('网格生成失败：有效磁测点不足');
      return;
    }
    const tsList = replayPoints.value
      .map((p) => (p.ts == null ? null : String(p.ts)))
      .filter((v): v is string => !!v);
    await saveMapProductSurfaceGrid(pid, {
      originLon: grid.originLon,
      originLat: grid.originLat,
      origin: 'center',
      cols: grid.cols,
      rows: grid.rows,
      cellM: grid.cellM,
      values: grid.values,
      field: 'deltaF',
      unit: 'nT',
      rampId: 'delta-surface',
      vMin: grid.vMin,
      vMax: grid.vMax,
      zScale: grid.zScale ?? 80,
      magFrame: 'IGRF-14',
      windowStart: tsList[0],
      windowEnd: tsList[tsList.length - 1],
      frameCount: pts.length,
      algorithm: 'idw+igrf(frontend-align)'
    });
    magGrid.value = { ...grid, rampId: 'delta-surface' };
    savedGridProductId.value = pid;
    ElMessage.success(
      `已写入产品 #${pid} 色面：${grid.cols}×${grid.rows}，格距 ${grid.cellM.toFixed(0)} m`
    );
  } catch (e) {
    toastErr(e, '写入产品色面失败');
  } finally {
    surfaceSaving.value = false;
  }
}

const photoCard = ref<{
  fileName: string;
  lon: number | null;
  lat: number | null;
  alt: number | null;
  heading: number | null;
  url: string;
} | null>(null);
let photoObjectUrl = '';
const globeReady = ref(false);
const dualLayerQ = ref('');
const dualLeftTab = ref<'geo' | 'layers'>('layers');
const dualPropTab = ref<'props' | 'meta'>('props');
const geoTree = ref<Array<{ id: string | number; label: string; children?: unknown[]; raw?: Record<string, unknown> }>>(
  []
);
const geoTreeLoading = ref(false);
let missionsLoaded = false;
let geoTreeLoaded = false;

type LayerRow = {
  id: number;
  name: string;
  objType: string;
  typeLabel: string;
  status: string;
  altitudeMin: number;
  altitudeMax: number;
};

type DualTreeNode = {
  id: string;
  label: string;
  kind: 'type' | 'spatial' | 'geo';
  spatialId?: number;
  children?: DualTreeNode[];
};

const typeLabel = (objType: string) => TYPE_OPTIONS.find((t) => t.value === objType)?.label || objType || '对象';

const layerRows = computed<LayerRow[]>(() => {
  spatialRev.value;
  const q = dualLayerQ.value.trim().toLowerCase();
  return vectorSource
    .getFeatures()
    .map((f) => {
      const id = Number(f.get('id'));
      const objType = String(f.get('objType') || '');
      const name = String(f.get('name') || `#${id}`);
      return {
        id,
        name,
        objType,
        typeLabel: typeLabel(objType),
        status: String(f.get('status') || 'active'),
        altitudeMin: Number(f.get('altitudeMin') ?? 0),
        altitudeMax: Number(f.get('altitudeMax') ?? 80)
      };
    })
    .filter((r) => Number.isFinite(r.id) && r.id > 0)
    .filter((r) => {
      if (!q) return true;
      return (
        r.name.toLowerCase().includes(q) ||
        r.objType.toLowerCase().includes(q) ||
        r.typeLabel.toLowerCase().includes(q) ||
        String(r.id).includes(q)
      );
    })
    .sort((a, b) => a.id - b.id);
});

/** 区域图层：按类型分组的树 */
const layerTreeData = computed<DualTreeNode[]>(() => {
  const groups = new globalThis.Map<string, LayerRow[]>();
  for (const row of layerRows.value) {
    const list = groups.get(row.objType) || [];
    list.push(row);
    groups.set(row.objType, list);
  }
  const nodes: DualTreeNode[] = [];
  for (const t of TYPE_OPTIONS) {
    const rows = groups.get(t.value);
    if (!rows?.length) continue;
    nodes.push({
      id: `type:${t.value}`,
      label: `${t.label}（${rows.length}）`,
      kind: 'type',
      children: rows.map((r) => ({
        id: `spatial:${r.id}`,
        label: r.name,
        kind: 'spatial' as const,
        spatialId: r.id
      }))
    });
  }
  for (const [objType, rows] of groups) {
    if (TYPE_OPTIONS.some((t) => t.value === objType)) continue;
    nodes.push({
      id: `type:${objType}`,
      label: `${typeLabel(objType)}（${rows.length}）`,
      kind: 'type',
      children: rows.map((r) => ({
        id: `spatial:${r.id}`,
        label: r.name,
        kind: 'spatial' as const,
        spatialId: r.id
      }))
    });
  }
  return nodes;
});

const selectedLayerMeta = computed(() => layerRows.value.find((r) => r.id === selectedId.value) || null);

function mapGeoTree(nodes: unknown[]): typeof geoTree.value {
  return (nodes || []).map((raw) => {
    const n = raw as {
      id?: string | number;
      label?: string;
      name?: string;
      type?: string;
      children?: unknown[];
    };
    return {
      id: n.id ?? `geo-${n.name || Math.random()}`,
      label: String(n.label || n.name || n.id || '节点'),
      raw: n as Record<string, unknown>,
      children: n.children?.length ? mapGeoTree(n.children) : undefined
    };
  });
}

async function loadGeoTree() {
  geoTreeLoading.value = true;
  try {
    const res = await fetchGisTree();
    const data = res.data as unknown;
    const list = Array.isArray(data) ? data : (data as { children?: unknown[] })?.children || [];
    geoTree.value = mapGeoTree(list as unknown[]);
    geoTreeLoaded = true;
  } catch (e) {
    toastErr(e, '区划树加载失败');
  } finally {
    geoTreeLoading.value = false;
  }
}

function focusSpatialOnMaps(id: number) {
  const pos = findSpatialLonLat(id);
  if (!pos) return;
  if (flightFollowOn()) observe.value = 'free';
  // 选中定位时先上锁，避免 fit/flyTo 触发双屏互推
  dualSyncGate.begin('ol', {
    lon: pos.lon,
    lat: pos.lat,
    zoom: 14,
    height: 1200
  });
  const fitOpts = { padding: [48, 48, 48, 48], duration: 400, maxZoom: 16 };
  if (pos.extent && dualMap) dualMap.getView().fit(pos.extent, fitOpts);
  else if (dualMap) dualMap.getView().animate({ center: fromLonLat([pos.lon, pos.lat]), zoom: 14, duration: 400 });
  if (pos.extent && map) map.getView().fit(pos.extent, fitOpts);
  cesiumRef.value?.flyTo(pos.lon, pos.lat, 1200);
}

function selectDualLayer(id: number) {
  const f = vectorSource.getFeatures().find((x) => Number(x.get('id')) === id) as Feature<Geometry> | undefined;
  if (!f) return;
  selectFeature(f);
  highlightFeatureId.value = id;
  vectorSource.changed();
  focusSpatialOnMaps(id);
}

function onLayerTreeClick(data: DualTreeNode) {
  if (data.kind === 'spatial' && data.spatialId != null) {
    selectDualLayer(data.spatialId);
    return;
  }
  if (data.kind === 'type') {
    dualLayerQ.value = data.id.replace(/^type:/, '');
  }
}

function onGeoTreeClick(data: { label: string; raw?: Record<string, unknown> }) {
  const name = String(data.raw?.name || data.label || '');
  if (!name) return;
  dualLeftTab.value = 'layers';
  dualLayerQ.value = name;
  const hit = layerRows.value.find((r) => r.name.includes(name) || name.includes(r.name));
  if (hit) selectDualLayer(hit.id);
}

function parseAttrsWidth(raw: unknown): number | undefined {
  if (raw == null || raw === '') return undefined;
  try {
    const obj = typeof raw === 'string' ? JSON.parse(raw) : raw;
    const w = Number((obj as { width?: unknown })?.width);
    return Number.isFinite(w) && w > 0 ? w : undefined;
  } catch {
    return undefined;
  }
}

function parseAttrsRadius(raw: unknown): number | undefined {
  if (raw == null || raw === '') return undefined;
  try {
    const obj = typeof raw === 'string' ? JSON.parse(raw) : raw;
    const r = Number((obj as { radius?: unknown })?.radius);
    return Number.isFinite(r) && r > 0 ? r : undefined;
  } catch {
    return undefined;
  }
}

const sigmaOverlays = computed(() => coverageCellsToOverlays(coverageCells.value));
const liveCoverageSamples = computed(() => {
  if (showSceneTrack.value && replayPoints.value.length) {
    const end = Math.min(replayPoints.value.length, replayIndex.value + 1);
    return replayPoints.value.slice(0, end).map((p) => ({ lon: Number(p.lon), lat: Number(p.lat) }));
  }
  return liveTrail.value;
});
const liveCoverageOverlays = computed(() => {
  const samples = liveCoverageSamples.value.filter((p) => Number.isFinite(p.lon) && Number.isFinite(p.lat));
  if (!samples.length) return [];
  const grid = sceneGrid.value;
  const originLon = grid?.originLon ?? samples[0].lon;
  const originLat = grid?.originLat ?? samples[0].lat;
  const cellM = grid?.cellM ?? gridProductResolution.value ?? 50;
  return visitedCellOverlays(samples, originLon, originLat, cellM);
});

const globeSpatial = computed<GlobeSpatial[]>(() => {
  spatialRev.value;
  const base = vectorSource.getFeatures().map((f) => {
    const written = geojson.writeFeatureObject(f) as {
      geometry: GlobeSpatial['geometry'];
      properties?: Record<string, unknown>;
    };
    const p = written.properties ?? {};
    const id = Number(p.id ?? f.get('id'));
    const highlighted = Number.isFinite(id) && highlightFeatureId.value != null && id === highlightFeatureId.value;
    return {
      id,
      name: String(p.name ?? f.get('name') ?? ''),
      objType: String(p.objType ?? f.get('objType') ?? ''),
      geometry: written.geometry,
      altitudeMin: Number(p.altitudeMin ?? f.get('altitudeMin') ?? 0),
      altitudeMax: Number(p.altitudeMax ?? f.get('altitudeMax') ?? 80),
      widthM: parseAttrsWidth(p.attrs ?? f.get('attrs')),
      radiusM: parseAttrsRadius(p.attrs ?? f.get('attrs')),
      color: highlighted ? '#ffe08a' : undefined,
      emphasis: highlighted
    };
  });
  return [...base, ...sigmaOverlays.value, ...liveCoverageOverlays.value];
});

const globeDevices = computed<GlobeDevice[]>(() =>
  positions.value
    .map((d) => ({
      sn: String(d.deviceSn ?? d.sn ?? ''),
      lon: Number(d.lon),
      lat: Number(d.lat),
      online: String(d.onlineStatus ?? '') === 'ONLINE'
    }))
    .filter((d) => d.sn && Number.isFinite(d.lon) && Number.isFinite(d.lat))
);

/** 实时遥测实体：优先监控面板选中的设备，否则第一台有定位的设备 */
const liveCraftState = computed<LiveCraftState | null>(() => {
  if (!showLiveCraft.value) return null;
  const list = globeDevices.value;
  if (!list.length) return null;
  const focused = monitorDeviceKey.value
    ? list.find((d) => d.sn === monitorDeviceKey.value)
    : null;
  const hit = focused ?? list[0];
  const raw = positions.value.find((p) => deviceKey(p) === hit.sn);
  const alt = numOrNull(raw?.alt);
  const gnssHeading = numOrNull(raw?.heading);
  const heading = gnssHeading != null ? gnssHeading : headingByDevice.value[hit.sn];
  const fixMs = parseTimeMs(raw?.ts) ?? sceneNow.value;
  const speed = speedByDevice.value[hit.sn] ?? 0;
  const coast = coastFix({
    lon: hit.lon,
    lat: hit.lat,
    headingDeg: heading ?? Number.NaN,
    speedMs: speed,
    fixMs,
    nowMs: sceneAtMs.value
  });
  const deviceId = numOrNull(raw?.deviceId);
  const posed = previewPose.value && deviceId != null && previewPose.value.deviceId === deviceId
    ? previewPose.value
    : null;
  return {
    enabled: true,
    lon: posed ? posed.lon : coast.lon,
    lat: posed ? posed.lat : coast.lat,
    alt: posed ? posed.alt : alt != null ? alt : 80,
    heading: heading != null ? heading : 0,
    sn: hit.sn,
    online: hit.online,
    estimated: coast.estimated,
    stalled: coast.stalled,
    ageSec: coast.ageSec
  };
});

const sceneFacts = computed(() => {
  const product = activeMapProduct.value;
  const grid = sceneGrid.value;
  const raw = positions.value.find((p) => deviceKey(p) === liveCraftState.value?.sn);
  const deviceId = numOrNull(raw?.deviceId);
  const calib = pickCalib(calibRows.value, deviceId, sceneAtMs.value);
  const placed = coverageCellsToOverlays(coverageCells.value).length;
  const diurnalStations = positions.value.filter((d) => String(d.model ?? '').includes('日变')).length;
  const me = user.me;
  const scope = me
    ? `${me.tenantName || '当前租户'} · ${(me.roles ?? []).join('、') || '无角色'} · 球上设备来自已授权清单`
    : '未登录';
  const key = raw ? deviceKey(raw) : '';
  const mem = key ? magMemory.value[key] : undefined;
  const lon = numOrNull(raw?.lon);
  const lat = numOrNull(raw?.lat);
  const alt = numOrNull(raw?.alt);
  const bases = positions.value
    .filter((d) => String(d.model ?? '').includes('日变'))
    .map((d) => {
      const id = deviceKey(d);
      const sample = magMemory.value[id];
      return {
        lon: Number(d.lon),
        lat: Number(d.lat),
        fNt: sample ? Math.hypot(sample.x, sample.y, sample.z) : Number.NaN,
        meanNt: sample && sample.n > 1 ? sample.sum / sample.n : null
      };
    })
    .filter((base) => Number.isFinite(base.lon) && Number.isFinite(base.lat));
  let fIgrf: number | null = null;
  if (lon != null && lat != null) {
    fIgrf = computeIgrf({
      latDeg: lat,
      lonDeg: lon,
      altKm: (alt ?? 0) / 1000,
      date: new Date(sceneAtMs.value)
    }).f;
  }
  const chain = reduceField({
    meas: mem ? [mem.x, mem.y, mem.z] : null,
    prevMeas: mem && mem.prevT !== mem.t ? [mem.prevX, mem.prevY, mem.prevZ] : null,
    dtSec: mem && mem.t > mem.prevT ? (mem.t - mem.prevT) / 1000 : null,
    coefficient: calib?.coefficient,
    fIgrf,
    altM: alt,
    at: lon != null && lat != null ? { lon, lat } : null,
    bases
  });
  const scopedIds = positions.value
    .map((d) => numOrNull(d.deviceId))
    .filter((id): id is number => id != null);
  const focusId = selectedTwinId.value ?? deviceId;
  const focus = focusId == null ? null : positions.value.find((d) => numOrNull(d.deviceId) === focusId);
  const rms = Number(calib?.residualRms);
  const twin = focusId == null
    ? null
    : buildTwin({
        deviceId: focusId,
        sn: focus ? deviceKey(focus) : raw ? deviceKey(raw) : null,
        model: focus ? String(focus.model ?? '') : raw ? String(raw.model ?? '') : null,
        capabilities: (focus ?? raw)?.capabilities,
        calibLabel: calib
          ? `标定 ${calib.version || calib.method || '#' + calib.id} · 残差 ${Number.isFinite(rms) ? rms.toFixed(2) + ' nT' : '未填'}`
          : null,
        pose: liveCraftState.value
          ? { lon: liveCraftState.value.lon, lat: liveCraftState.value.lat, alt: liveCraftState.value.alt }
          : null,
        scopedIds
      });
  return describeScene({
    product,
    grid,
    calib,
    kp: spaceWx.value,
    sigmaCount: placed,
    sigmaSkipped: Math.max(0, coverageCells.value.length - placed),
    liveCells: liveCoverageOverlays.value.length,
    diurnalStations,
    fix: liveCraftState.value
      ? {
          lon: liveCraftState.value.lon,
          lat: liveCraftState.value.lat,
          estimated: !!liveCraftState.value.estimated,
          stalled: !!liveCraftState.value.stalled,
          ageSec: liveCraftState.value.ageSec ?? 0
        }
      : null,
    scope,
    fieldLine: chain.line,
    twin: twinLine(twin)
  });
});

async function loadMissions() {
  try {
    const res = await listMissions({ pageNum: 1, pageSize: 50 });
    missions.value = res.data?.rows ?? [];
    missionsLoaded = true;
    if (selectedMissionId.value == null && missions.value[0]?.id != null) {
      selectedMissionId.value = missions.value[0].id;
    }
  } catch (e) {
    toastErr(e, '任务列表加载失败');
  }
}

const aircraftPose = computed(() => poseAtTrack(replayPoints.value, replayCursor.value));

function clearSweptGround() {
  sweptFootprints.value = [];
  lastSweepAt = -1;
  footprintSource.clear();
}

function pushSweptFootprint(ring: LonLat[]) {
  if (!showSweptGround.value || ring.length < 3) return;
  const frame = Math.floor(replayCursor.value);
  if (sweptFootprints.value.length && frame - lastSweepAt < SWEEP_FRAME_STEP) return;
  lastSweepAt = frame;
  const next = sweptFootprints.value.concat([ring]);
  if (next.length > SWEEP_MAX) {
    const drop = next.length - SWEEP_MAX;
    next.splice(0, drop);
    // 超限时整体重建二维扫过层
    footprintSource.getFeatures().forEach((f) => {
      if (f.get('kind') === 'swept') footprintSource.removeFeature(f);
    });
    for (const r of next) {
      footprintSource.addFeature(
        new Feature({
          geometry: new Polygon([r.map(([lon, lat]) => fromLonLat([lon, lat]))]),
          kind: 'swept'
        })
      );
    }
  } else {
    footprintSource.addFeature(
      new Feature({
        geometry: new Polygon([ring.map(([lon, lat]) => fromLonLat([lon, lat]))]),
        kind: 'swept'
      })
    );
  }
  sweptFootprints.value = next;
}

/** 相对起飞点高度（仅当航迹首点有 altitude） */
function poseRelativeAlt(absAlt: number | null | undefined): number | null {
  if (absAlt == null || !Number.isFinite(absAlt)) return null;
  const homeAlt = Number(replayPoints.value[0]?.altitude);
  if (Number.isFinite(homeAlt) && replayPoints.value.length) {
    return Math.max(0, absAlt - homeAlt);
  }
  return absAlt;
}

/** 球面距离（m） */
function metersBetween(lon1: number, lat1: number, lon2: number, lat2: number) {
  const R = 6371000;
  const toRad = (d: number) => (d * Math.PI) / 180;
  const dLat = toRad(lat2 - lat1);
  const dLon = toRad(lon2 - lon1);
  const a =
    Math.sin(dLat / 2) ** 2 +
    Math.cos(toRad(lat1)) * Math.cos(toRad(lat2)) * Math.sin(dLon / 2) ** 2;
  return 2 * R * Math.asin(Math.min(1, Math.sqrt(a)));
}

function gpsLabelFromFix(fix: unknown): string | null {
  const n = Number(fix);
  if (!Number.isFinite(n)) return null;
  if (n >= 4) return 'RTK 固定解';
  if (n === 3) return '三维定位';
  if (n === 2) return '二维定位';
  if (n === 1) return '单点定位';
  return '无定位';
}

function numOrNull(v: unknown): number | null {
  const n = Number(v);
  return Number.isFinite(n) ? n : null;
}

/** 当前回放点关联的实时设备（monitor/positions） */
function liveDeviceForHud(): Record<string, unknown> | null {
  const pts = replayPoints.value;
  const idx = Math.max(0, Math.min(Math.max(pts.length - 1, 0), replayIndex.value));
  const deviceId = pts[idx]?.deviceId ?? pts[0]?.deviceId;
  if (deviceId != null) {
    const hit = positions.value.find((p) => Number(p.deviceId) === Number(deviceId));
    if (hit) return hit;
  }
  return positions.value.find((p) => Number.isFinite(Number(p.lat)) && Number.isFinite(Number(p.lon))) ?? null;
}

/**
 * 飞行预览 HUD：只使用真实数据
 * - 航迹 nav_result / 规划航线 → 经纬高、航向、速度、距家
 * - 设备最新定位 imu_gnss + device → 电量、型号、GNSS fix、高度/航向兜底
 * - 平台未采集字段（Pitch/Roll/卫星数/天气/剩余续航）→ null，界面显示 —
 */
const flightHudTelemetry = computed<FlightHudTelemetry>(() => {
  const pose = aircraftPose.value;
  const pts = replayPoints.value;
  const idx = Math.max(0, Math.min(Math.max(pts.length - 1, 0), replayIndex.value));
  const nav = pts[idx];
  const live = liveDeviceForHud();

  const lon = pose?.lon ?? numOrNull(live?.lon);
  const lat = pose?.lat ?? numOrNull(live?.lat);
  const alt =
    (pose && Number.isFinite(pose.alt) ? pose.alt : null) ??
    numOrNull(nav?.altitude) ??
    numOrNull(live?.alt);
  const yaw =
    numOrNull(nav?.heading) ??
    (pose ? pose.heading : null) ??
    numOrNull(live?.heading);

  let horizontalSpeed: number | null = null;
  let verticalSpeed: number | null = null;
  let distHome: number | null = null;
  if (pts.length >= 1 && lon != null && lat != null) {
    const home = pts[0];
    const hLon = numOrNull(home.lon);
    const hLat = numOrNull(home.lat);
    if (hLon != null && hLat != null) distHome = metersBetween(hLon, hLat, lon, lat);
  }
  if (pts.length >= 2 && idx > 0 && lon != null && lat != null) {
    const prev = pts[idx - 1];
    const pLon = numOrNull(prev.lon);
    const pLat = numOrNull(prev.lat);
    const pAlt = numOrNull(prev.altitude);
    const t0 = prev.ts ? Date.parse(String(prev.ts)) : NaN;
    const t1 = nav?.ts ? Date.parse(String(nav.ts)) : NaN;
    const dt = Number.isFinite(t0) && Number.isFinite(t1) && t1 > t0 ? (t1 - t0) / 1000 : 0.28;
    if (pLon != null && pLat != null && dt > 0) {
      horizontalSpeed = metersBetween(pLon, pLat, lon, lat) / dt;
      if (pAlt != null && alt != null) verticalSpeed = (alt - pAlt) / dt;
    }
  }

  const batteryPct = numOrNull(live?.battery);
  const gpsStatus = gpsLabelFromFix(live?.gnssFix) ?? (nav?.navState ? String(nav.navState) : null);
  const fixN = numOrNull(live?.gnssFix);
  const sources: string[] = [];
  if (pose) sources.push('航迹');
  if (live) sources.push('设备定位');

  return {
    model: live?.model != null ? String(live.model) : null,
    controlMode: null,
    lon,
    lat,
    altitude: alt,
    pitch: null,
    yaw,
    roll: null,
    verticalSpeed,
    horizontalSpeed,
    distHome,
    batteryPct,
    timeLeftSec: null,
    gpsStatus,
    satellites: null,
    rtk: fixN != null ? fixN >= 4 : null,
    source: sources.length ? sources.join(' + ') : '无有效遥测'
  };
});

const flightHudMission = computed<FlightHudMission>(() => {
  const t = flightHudTelemetry.value;
  const mission = missions.value.find((m) => m.id === selectedMissionId.value);
  const positionNote =
    t.lon != null && t.lat != null ? `经度 ${t.lon.toFixed(5)}，纬度 ${t.lat.toFixed(5)}` : null;
  return {
    name: mission?.code || mission?.name || null,
    scene: mission?.name || mission?.region || null,
    positionNote,
    altitudeM: poseRelativeAlt(t.altitude),
    speedMs: t.horizontalSpeed,
    gpsStatus: t.gpsStatus,
    satellites: t.satellites,
    batteryPct: t.batteryPct,
    batteryTempC: null,
    ambientTempC: null,
    windMs: null,
    visibilityKm: null
  };
});

const flightFov = computed(() => fovFromZoom(gimbalZoom.value));

const flightState = computed(() => {
  const pose = aircraftPose.value;
  const fov = flightFov.value;
  const needFoot =
    pose &&
    flightPreview.value &&
    (showFrustum.value || showFootprint.value || showSweptGround.value);
  const footprint = needFoot
    ? gimbalFootprint({
        lon: pose!.lon,
        lat: pose!.lat,
        alt: pose!.alt,
        heading: pose!.heading,
        pan: gimbalPan.value,
        tilt: gimbalTilt.value,
        hfov: fov.hfov,
        vfov: fov.vfov
      })
    : [];
  return {
    enabled: flightPreview.value && !!pose,
    lon: pose?.lon ?? 0,
    lat: pose?.lat ?? 0,
    alt: pose?.alt ?? 80,
    heading: pose?.heading ?? 0,
    observe: observe.value,
    pan: gimbalPan.value,
    tilt: gimbalTilt.value,
    hfov: fov.hfov,
    vfov: fov.vfov,
    showFrustum: showFrustum.value,
    showPip: showPip.value,
    showLabels: flightPreview.value && showRegionLabels.value,
    footprint,
    sweptFootprints: showSweptGround.value ? sweptFootprints.value : []
  };
});

/** 仅刷新当前拍摄范围，扫过覆盖由 pushSweptFootprint 增量维护 */
function drawFootprint() {
  footprintSource.getFeatures().forEach((f) => {
    if (f.get('kind') !== 'swept') footprintSource.removeFeature(f);
  });
  if (!flightState.value.enabled) return;
  const ring = flightState.value.footprint;
  if (showFootprint.value && ring.length >= 3) {
    footprintSource.addFeature(
      new Feature({
        geometry: new Polygon([ring.map(([lon, lat]) => fromLonLat([lon, lat]))]),
        kind: 'live'
      })
    );
  }
}

let lastPan2dMs = 0;
function pan2dToAircraft(lon: number, lat: number) {
  if (!flightFollowOn()) return;
  const now = performance.now();
  // 每帧推二维中心会拖垮渲染，看起来像三维航线在闪
  if (now - lastPan2dMs < 100) return;
  lastPan2dMs = now;
  dualSyncGate.begin('cesium', { lon, lat, zoom: 0, height: 0 });
  const center = fromLonLat([lon, lat]);
  if (view.value === 'dual' && dualMap) dualMap.getView().setCenter(center);
  if (view.value === 'layers' && map) map.getView().setCenter(center);
}

function onReplaySliderInput(v: number | number[]) {
  const n = Number(Array.isArray(v) ? v[0] : v);
  if (!Number.isFinite(n)) return;
  seekReplayFrame(n);
}

watch(flightState, (state) => {
  if (state.enabled && state.footprint.length >= 3) pushSweptFootprint(state.footprint);
  drawFootprint();
  if (state.enabled) pan2dToAircraft(state.lon, state.lat);
});

// 拖拽进度条回退时清空覆盖，重新累计扫过区域
watch(replayCursor, (c, prev) => {
  if (typeof prev === 'number' && c + 0.05 < prev) clearSweptGround();
});

watch(showSweptGround, (on) => {
  if (!on) {
    clearSweptGround();
    drawFootprint();
  }
});

watch([flightPreview, showRegionLabels], () => {
  vectorSource.changed();
});

/* ---------- 三维快照 / 磁测剖面 ---------- */

/** 工具条「快照」：拼任务信息条后由 Cesium 同帧抓帧导出 PNG */
function onGlobeSnapshot() {
  const lines: string[] = [];
  const mission = missions.value.find((m) => m.id === selectedMissionId.value);
  if (mission) lines.push(`任务：${mission.code || mission.name || `#${mission.id}`}`);
  const cam = cesiumRef.value?.captureCameraState?.();
  if (cam) lines.push(`视角：${cam.lon.toFixed(5)}, ${cam.lat.toFixed(5)} · 相机高度 ${Math.round(cam.height ?? 0)} m`);
  if (showSceneTrack.value && replayPoints.value.length) {
    lines.push(`航迹点：${replayPoints.value.length}`);
    if (trackColorMode.value === 'deltaF' && trackScalars.value) {
      const rng = finiteRange(trackScalars.value);
      if (rng) lines.push(`ΔF 范围：${rng.min.toFixed(1)} ~ ${rng.max.toFixed(1)} nT`);
    }
  }
  if (liveCraftState.value) lines.push(`实时实体：${liveCraftState.value.sn}${liveCraftState.value.online === false ? '（离线）' : ''}`);
  lines.push(`时间：${new Date().toLocaleString('zh-CN', { hour12: false })}`);
  const url = cesiumRef.value?.captureSnapshot?.(lines);
  if (url) ElMessage.success('三维快照已导出');
  else ElMessage.warning('快照失败：三维场景未就绪');
}

/** 剖面数据 + 断面图卡片 */
const magProfileData = ref<MagProfileData | null>(null);
const profileCanvasEl = ref<HTMLCanvasElement | null>(null);

function onMagProfile(data: MagProfileData) {
  magProfileData.value = data;
}

function closeMagProfile() {
  magProfileData.value = null;
  cesiumRef.value?.clearMagProfile?.();
}

watch(magProfileData, () => nextTick(drawProfileChart));

/* ---------- 剖面分析：视图模式 / 去趋势 / hover 联动 / 导出 ---------- */
type MagProfilePt = { distM: number; value: number; dem?: number | null };
/** 视图模式：curve=ΔF 曲线 · gradient=沿线水平梯度 · smooth=平滑对比 */
const profileView = ref<'curve' | 'gradient' | 'smooth'>('curve');
/** 线性去趋势：扣除区域背景梯度（日变/航向漂移常让长剖面整体倾斜） */
const profileDetrend = ref(false);
/** hover 里程（m），与三维色面标记双向联动 */
const profileHoverM = ref<number | null>(null);

/** 有效样本（value 非 null）；去趋势开启时做最小二乘线性扣除 */
function profileBasePts(data: MagProfileData): MagProfilePt[] {
  const raw = data.samples.filter((s) => s.value != null) as MagProfilePt[];
  if (!profileDetrend.value || raw.length < 3) return raw.map((p) => ({ ...p }));
  const n = raw.length;
  let sx = 0, sy = 0, sxx = 0, sxy = 0;
  for (const p of raw) {
    sx += p.distM;
    sy += p.value;
    sxx += p.distM * p.distM;
    sxy += p.distM * p.value;
  }
  const den = n * sxx - sx * sx;
  if (!den) return raw.map((p) => ({ ...p }));
  const k = (n * sxy - sx * sy) / den;
  const b = (sy - k * sx) / n;
  return raw.map((p) => ({ ...p, value: p.value - (k * p.distM + b) }));
}

/** 沿线水平梯度（中央差分，nT/m）：梯度极值对应磁性体边界，定位比峰谷更准 */
function profileGradient(pts: MagProfilePt[]): MagProfilePt[] {
  const out: MagProfilePt[] = [];
  for (let i = 0; i < pts.length; i++) {
    const a = pts[Math.max(0, i - 1)];
    const c = pts[Math.min(pts.length - 1, i + 1)];
    const dd = c.distM - a.distM;
    out.push({ distM: pts[i].distM, dem: pts[i].dem, value: dd > 0.01 ? (c.value - a.value) / dd : 0 });
  }
  return out;
}

/** 滑动平均（窗口 ≈ 点数/40，奇数，保底 3）：粗线看趋势，细线看原始噪声 */
function profileSmooth(pts: MagProfilePt[]): MagProfilePt[] {
  if (pts.length < 5) return pts;
  const win = Math.max(3, Math.round(pts.length / 40) | 1);
  const half = Math.floor(win / 2);
  return pts.map((p, i) => {
    let s = 0;
    let c = 0;
    for (let j = Math.max(0, i - half); j <= Math.min(pts.length - 1, i + half); j++) {
      s += pts[j].value;
      c++;
    }
    return { ...p, value: s / c };
  });
}

/**
 * 半宽法埋深粗估：h ≈ (1.0~1.3)×半幅值点半宽（水平圆柱~球体近似）。
 * 基线近似 0（去趋势后更稳）；峰不孤立（半宽 > 60% 剖面长）时放弃。
 */
function profileDepth(pts: MagProfilePt[], lengthM: number) {
  if (pts.length < 8) return null;
  const pi = pts.reduce((a, p, i) => (p.value > pts[a].value ? i : a), 0);
  const peak = pts[pi];
  if (peak.value <= 0) return null;
  const half = peak.value / 2;
  let xl: number | null = null;
  let xr: number | null = null;
  for (let i = pi - 1; i >= 0; i--) {
    if (pts[i].value < half) {
      const t = (half - pts[i].value) / (pts[i + 1].value - pts[i].value || 1);
      xl = pts[i].distM + t * (pts[i + 1].distM - pts[i].distM);
      break;
    }
  }
  for (let i = pi + 1; i < pts.length; i++) {
    if (pts[i].value < half) {
      const t = (half - pts[i].value) / (pts[i - 1].value - pts[i].value || 1);
      xr = pts[i].distM - t * (pts[i].distM - pts[i - 1].distM);
      break;
    }
  }
  if (xl == null || xr == null || xr <= xl) return null;
  const halfW = (xr - xl) / 2;
  if (halfW > lengthM * 0.6) return null;
  return { loM: halfW, hiM: halfW * 1.3, atM: peak.distM };
}

/** 统计摘要：峰峰值 / σ / 最大梯度，及埋深粗估（只对 ΔF 有意义） */
const profileStats = computed(() => {
  const data = magProfileData.value;
  if (!data || data.source !== 'anomaly') return null;
  const pts = profileBasePts(data);
  if (pts.length < 2) return null;
  const vals = pts.map((p) => p.value);
  const max = Math.max(...vals);
  const min = Math.min(...vals);
  const mean = vals.reduce((a, b) => a + b, 0) / vals.length;
  const sd = Math.sqrt(vals.reduce((a, v) => a + (v - mean) ** 2, 0) / vals.length);
  const g = profileGradient(pts);
  const mg = g.reduce((a, b) => (Math.abs(b.value) > Math.abs(a.value) ? b : a));
  return {
    p2p: max - min,
    sd,
    gradAbs: Math.abs(mg.value),
    gradAt: mg.distM,
    depth: profileDepth(pts, data.lengthM)
  };
});

watch([profileView, profileDetrend], () => drawProfileChart());

/** hover → 三维：按里程反查 A→B 位置，在色面上放标记 */
function onProfileHoverMove(e: MouseEvent) {
  const data = magProfileData.value;
  const canvas = profileCanvasEl.value;
  if (!data || !canvas) return;
  const rect = canvas.getBoundingClientRect();
  const padL = 46;
  const padR = data.source === 'anomaly' ? 44 : 12;
  const W = canvas.clientWidth || 520;
  const m = ((e.clientX - rect.left - padL) / (W - padL - padR)) * data.lengthM;
  if (m < 0 || m > data.lengthM) {
    profileHoverM.value = null;
    cesiumRef.value?.setMagProfileHover?.(null);
  } else {
    profileHoverM.value = m;
    cesiumRef.value?.setMagProfileHover?.(m);
  }
  drawProfileChart();
}
function onProfileHoverLeave() {
  if (profileHoverM.value == null) return;
  profileHoverM.value = null;
  cesiumRef.value?.setMagProfileHover?.(null);
  drawProfileChart();
}

function downloadProfileBlob(blob: Blob, name: string) {
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = name;
  a.click();
  URL.revokeObjectURL(url);
}
/** 导出剖面原始样本（dist / ΔF / 地形），供外部解释与报告 */
function exportProfileCsv() {
  const data = magProfileData.value;
  if (!data) return;
  const rows = ['dist_m,value,unit,dem_m'];
  for (const s of data.samples) {
    rows.push(
      `${s.distM.toFixed(2)},${s.value != null ? s.value.toFixed(3) : ''},${data.unit || ''},${s.dem != null ? s.dem.toFixed(2) : ''}`
    );
  }
  downloadProfileBlob(new Blob(['\ufeff' + rows.join('\n')], { type: 'text/csv;charset=utf-8' }), 'mag-profile.csv');
}
/** 导出断面图 PNG（含当前视图模式与标注） */
function exportProfilePng() {
  const canvas = profileCanvasEl.value;
  if (!canvas) return;
  canvas.toBlob((b) => {
    if (b) downloadProfileBlob(b, 'mag-profile.png');
  });
}

function drawProfileChart() {
  const data = magProfileData.value;
  const canvas = profileCanvasEl.value;
  if (!data || !canvas) return;
  const dpr = Math.min(window.devicePixelRatio || 1, 2);
  const W = canvas.clientWidth || 520;
  const H = 220;
  canvas.width = Math.round(W * dpr);
  canvas.height = Math.round(H * dpr);
  const ctx = canvas.getContext('2d');
  if (!ctx) return;
  ctx.scale(dpr, dpr);
  ctx.clearRect(0, 0, W, H);
  const isAnomaly = data.source === 'anomaly';
  const mode = isAnomaly ? profileView.value : 'curve';
  const label = mode === 'gradient' ? '水平梯度' : data.field === 'deltaF' ? 'ΔF' : '高程';
  const unit = mode === 'gradient' ? 'nT/m' : data.unit || (isAnomaly ? 'nT' : 'm');
  // 磁异常剖面右侧留出地形高程轴；高程剖面不需要
  const pad = { l: 46, r: isAnomaly ? 44 : 12, t: 20, b: 26 };
  const base = profileBasePts(data);
  if (!base.length) {
    ctx.fillStyle = '#8b949e';
    ctx.font = '12px sans-serif';
    ctx.fillText('剖面线未命中有效网格值', pad.l, H / 2);
    return;
  }
  let drawPts = base;
  let rawPts: MagProfilePt[] | null = null;
  if (mode === 'gradient') drawPts = profileGradient(base);
  else if (mode === 'smooth') {
    rawPts = base;
    drawPts = profileSmooth(base);
  }
  let cLo: number;
  let cHi: number;
  if (mode === 'curve' && !profileDetrend.value) {
    cLo = data.lo;
    cHi = data.hi;
  } else {
    cLo = Math.min(...drawPts.map((p) => p.value));
    cHi = Math.max(...drawPts.map((p) => p.value));
  }
  if (!(cHi > cLo)) cHi = cLo + 1;
  // 色标用原始范围；坐标轴范围外扩 8% 留白
  let aLo = cLo;
  let aHi = cHi;
  if (!(aHi > aLo)) aHi = aLo + 1;
  const aSpan = aHi - aLo;
  aLo -= aSpan * 0.08;
  aHi += aSpan * 0.08;
  const x = (d: number) => pad.l + (d / (data.lengthM || 1)) * (W - pad.l - pad.r);
  const y = (v: number) => pad.t + (1 - (v - aLo) / (aHi - aLo)) * (H - pad.t - pad.b);
  // 水平网格线 + 纵轴刻度
  ctx.strokeStyle = 'rgba(139, 148, 158, 0.3)';
  ctx.lineWidth = 1;
  ctx.font = '10px sans-serif';
  ctx.fillStyle = '#8b949e';
  for (let i = 0; i <= 3; i++) {
    const v = aLo + ((aHi - aLo) * i) / 3;
    const yy = y(v);
    ctx.beginPath();
    ctx.moveTo(pad.l, yy);
    ctx.lineTo(W - pad.r, yy);
    ctx.stroke();
    ctx.fillText(v.toFixed(0), 6, yy + 3);
  }
  // 横轴里程
  ctx.textAlign = 'center';
  for (let i = 0; i <= 4; i++) {
    const d = (data.lengthM * i) / 4;
    ctx.fillText(`${Math.round(d)} m`, x(d), H - 8);
  }
  ctx.textAlign = 'left';
  // 纵轴名称 + 单位（明确这是磁异常还是高程，避免与海拔混淆）
  ctx.fillStyle = isAnomaly ? '#7ee0ff' : '#c8cdd4';
  ctx.fillText(`${label}（${unit}）`, 2, pad.t - 7);
  // 地形高程参照线（虚线灰，独立缩放，右侧标 m）
  const demPts = data.samples.filter((s) => s.dem != null) as Array<{ distM: number; dem: number }>;
  if (isAnomaly && demPts.length > 1) {
    let dLo = Math.min(...demPts.map((p) => p.dem));
    let dHi = Math.max(...demPts.map((p) => p.dem));
    if (!(dHi > dLo)) dHi = dLo + 1;
    const dy = (v: number) => pad.t + (1 - (v - dLo) / (dHi - dLo)) * (H - pad.t - pad.b);
    ctx.save();
    ctx.setLineDash([4, 3]);
    ctx.strokeStyle = 'rgba(200, 205, 212, 0.5)';
    ctx.lineWidth = 1.2;
    ctx.beginPath();
    ctx.moveTo(x(demPts[0].distM), dy(demPts[0].dem));
    for (const p of demPts.slice(1)) ctx.lineTo(x(p.distM), dy(p.dem));
    ctx.stroke();
    ctx.restore();
    ctx.fillStyle = 'rgba(200, 205, 212, 0.7)';
    ctx.textAlign = 'right';
    ctx.fillText(`${dHi.toFixed(0)} m`, W - 2, pad.t + 8);
    ctx.fillText(`${dLo.toFixed(0)} m`, W - 2, H - pad.b - 2);
    ctx.textAlign = 'left';
  }
  // 平滑对比：原始细线（灰）打底
  if (rawPts) {
    ctx.beginPath();
    ctx.moveTo(x(rawPts[0].distM), y(rawPts[0].value));
    for (const p of rawPts.slice(1)) ctx.lineTo(x(p.distM), y(p.value));
    ctx.strokeStyle = 'rgba(139, 148, 158, 0.55)';
    ctx.lineWidth = 1;
    ctx.stroke();
  }
  // 面积填充
  ctx.beginPath();
  ctx.moveTo(x(drawPts[0].distM), y(drawPts[0].value));
  for (const p of drawPts.slice(1)) ctx.lineTo(x(p.distM), y(p.value));
  ctx.lineTo(x(drawPts[drawPts.length - 1].distM), H - pad.b);
  ctx.lineTo(x(drawPts[0].distM), H - pad.b);
  ctx.closePath();
  ctx.fillStyle = mode === 'gradient' ? 'rgba(227, 179, 65, 0.10)' : 'rgba(0, 212, 255, 0.10)';
  ctx.fill();
  // 逐段着色（梯度模式单色琥珀，其余按色标）
  ctx.lineWidth = 2;
  for (let i = 1; i < drawPts.length; i++) {
    if (mode === 'gradient') ctx.strokeStyle = '#e3b341';
    else {
      const rgb = sampleColor((drawPts[i - 1].value + drawPts[i].value) / 2, cLo, cHi, SURFACE_STOPS);
      ctx.strokeStyle = `rgb(${rgb[0]}, ${rgb[1]}, ${rgb[2]})`;
    }
    ctx.beginPath();
    ctx.moveTo(x(drawPts[i - 1].distM), y(drawPts[i - 1].value));
    ctx.lineTo(x(drawPts[i].distM), y(drawPts[i].value));
    ctx.stroke();
  }
  // 极值标注：剖面最该看的就是峰谷位置与幅值
  const mark = (p: { distM: number; value: number }, color: string, tag: string, above: boolean) => {
    const px = x(p.distM);
    const py = y(p.value);
    ctx.fillStyle = color;
    ctx.beginPath();
    ctx.arc(px, py, 2.6, 0, Math.PI * 2);
    ctx.fill();
    ctx.font = '10px sans-serif';
    const text = `${tag} ${p.value.toFixed(mode === 'gradient' ? 2 : 0)} ${unit} @ ${Math.round(p.distM)} m`;
    const tw = ctx.measureText(text).width;
    const tx = Math.max(pad.l, Math.min(W - pad.r - tw, px - tw / 2));
    const ty = above ? Math.max(pad.t + 12, py - 8) : Math.min(H - pad.b - 4, py + 14);
    ctx.fillStyle = 'rgba(13, 17, 23, 0.72)';
    ctx.fillRect(tx - 3, ty - 10, tw + 6, 13);
    ctx.fillStyle = color;
    ctx.fillText(text, tx, ty);
  };
  const maxP = drawPts.reduce((a, b) => (b.value > a.value ? b : a));
  const minP = drawPts.reduce((a, b) => (b.value < a.value ? b : a));
  if (mode === 'gradient') {
    mark(maxP, '#ff7b72', '梯度峰', true);
    if (minP !== maxP) mark(minP, '#3fb950', '梯度谷', false);
  } else {
    mark(maxP, '#ff7b72', isAnomaly ? '异常峰' : '最高', true);
    if (minP !== maxP) mark(minP, '#3fb950', isAnomaly ? '异常谷' : '最低', false);
    // 半宽法埋深粗估（孤立峰才有意义），标在顶部
    if (isAnomaly) {
      const dep = profileDepth(drawPts, data.lengthM);
      if (dep) {
        const text = `埋深≈${Math.round(dep.loM)}–${Math.round(dep.hiM)} m（半宽法）`;
        ctx.font = '10px sans-serif';
        const tw = ctx.measureText(text).width;
        const px = Math.max(pad.l, Math.min(W - pad.r - tw, x(dep.atM) - tw / 2));
        ctx.fillStyle = '#d29922';
        ctx.fillText(text, px, pad.t + 12 + (x(dep.atM) < W / 2 ? 12 : 0));
      }
    }
  }
  // hover 十字线：与三维色面标记双向联动
  if (profileHoverM.value != null) {
    const px = x(profileHoverM.value);
    if (px >= pad.l && px <= W - pad.r) {
      ctx.save();
      ctx.setLineDash([3, 3]);
      ctx.strokeStyle = 'rgba(255, 255, 255, 0.65)';
      ctx.lineWidth = 1;
      ctx.beginPath();
      ctx.moveTo(px, pad.t);
      ctx.lineTo(px, H - pad.b);
      ctx.stroke();
      ctx.restore();
      let best = drawPts[0];
      for (const p of drawPts) if (Math.abs(p.distM - profileHoverM.value!) < Math.abs(best.distM - profileHoverM.value!)) best = p;
      ctx.fillStyle = '#ffffff';
      ctx.beginPath();
      ctx.arc(x(best.distM), y(best.value), 3.4, 0, Math.PI * 2);
      ctx.fill();
    }
  }
}

let flightPosTimer = 0;
watch(flightPreview, (on) => {
  if (flightPosTimer) {
    window.clearInterval(flightPosTimer);
    flightPosTimer = 0;
  }
  if (!on) {
    footprintSource.clear();
    return;
  }
  void loadPositions();
  flightPosTimer = window.setInterval(() => void loadPositions(), 5000);
  void (async () => {
    if (!missionsLoaded) await loadMissions();
    if (replayPoints.value.length === 0) await loadReplay();
    if (view.value === 'layers') {
      view.value = 'dual';
      onView('dual');
    }
  })();
});

async function loadReplay() {
  replayLoading.value = true;
  stopPlay();
  clearSweptGround();
  try {
    const params: Record<string, unknown> = { limit: 800 };
    if (selectedMissionId.value != null) params.missionId = selectedMissionId.value;
    const [metaRes, navRes] = await Promise.all([fetchReplayMeta(params), fetchReplayNav(params)]);
    replayMeta.value = metaRes.data ?? null;
    replayPoints.value = navRes.data?.navResults ?? [];
    if (replayPoints.value.length < 2) {
      const mission = missions.value.find((item) => item.id === selectedMissionId.value);
      const height = Number(String(mission?.heightLayer ?? '').replace(/[^\d.]/g, ''));
      const planned = trackFromRoute(mission?.route, Number.isFinite(height) ? height : 100);
      if (planned.length >= 2) replayPoints.value = planned;
    }
    replayIndex.value = 0;
    const mid = Number(metaRes.data?.missionId ?? navRes.data?.missionId);
    if (Number.isFinite(mid) && mid > 0) selectedMissionId.value = mid;
    await loadReplayDecor();
  } catch (e) {
    toastErr(e, '回放轨迹加载失败');
    replayPoints.value = [];
  } finally {
    replayLoading.value = false;
    if (view.value === 'replay' || view.value === 'dual' || view.value === 'dash') flyToReplay();
  }
}

function flyToReplay() {
  const pts = replayPoints.value.filter((p) => Number.isFinite(Number(p.lon)) && Number.isFinite(Number(p.lat)));
  if (pts.length < 1) return;
  let minLon = Infinity;
  let maxLon = -Infinity;
  let minLat = Infinity;
  let maxLat = -Infinity;
  for (const p of pts) {
    const lon = Number(p.lon);
    const lat = Number(p.lat);
    minLon = Math.min(minLon, lon);
    maxLon = Math.max(maxLon, lon);
    minLat = Math.min(minLat, lat);
    maxLat = Math.max(maxLat, lat);
  }
  const padLon = Math.max((maxLon - minLon) * 0.35, 0.003);
  const padLat = Math.max((maxLat - minLat) * 0.35, 0.003);
  nextTick(() => cesiumRef.value?.frameTo(minLon - padLon, minLat - padLat, maxLon + padLon, maxLat + padLat));
}

async function locateFlightScene() {
  flightDockOpen.value = true;
  if (view.value !== 'replay' && view.value !== 'dual' && view.value !== 'dash') {
    view.value = 'replay';
    globeReady.value = true;
  }
  if (!missionsLoaded) await loadMissions();
  if (replayPoints.value.length < 2) await loadReplay();
  else flyToReplay();
  if (replayPoints.value.length < 2) ElMessage.info('当前没有可定位的航迹');
}

function closePhoto() {
  if (photoObjectUrl) URL.revokeObjectURL(photoObjectUrl);
  photoObjectUrl = '';
  photoCard.value = null;
}

function formatLocalDateTime(ms: number) {
  const d = new Date(ms);
  const p = (n: number) => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}T${p(d.getHours())}:${p(d.getMinutes())}:${p(d.getSeconds())}`;
}

async function loadReplayDecor() {
  trackColorMode.value = 'altitude';
  trackScalars.value = null;
  closePhoto();
  const mission = missions.value.find((item) => item.id === selectedMissionId.value);
  const alt = Number(replayPoints.value.find((p) => Number.isFinite(Number(p.altitude)))?.altitude ?? 80);
  let vertices = parseRouteVertices(mission?.route);
  let home: HomeRing | null = null;
  try {
    const planRes = await listPlans({
      pageNum: 1,
      pageSize: 100,
      projectId: mission?.projectId ?? undefined
    });
    const plan =
      (planRes.data?.rows ?? []).find((p) => Number(p.missionId) === Number(selectedMissionId.value)) ?? null;
    if (plan?.routeJson) {
      const fromPlan = parseRouteVertices(plan.routeJson);
      if (fromPlan.length >= 2) vertices = fromPlan;
    }
    home = parseHomeRing(plan?.regionsJson);
  } catch {
    home = null;
  }
  let photos: WaypointPhoto[] = [];
  if (selectedMissionId.value != null) {
    try {
      const ph = await fetchWaypointPhotos({ missionId: selectedMissionId.value });
      photos = ph.data ?? [];
    } catch {
      photos = [];
    }
  }
  trackMarkers.value = buildTrackMarkers(vertices, photos, alt);
  homeRing.value = home;
  magGrid.value = null;
  savedGridProductId.value = null;
  mapProductRows.value = [];
  const projectIdForGrid = mission?.projectId;
  if (projectIdForGrid == null) return;
  try {
    const prod = await listMapProducts({ pageNum: 1, pageSize: 20, projectId: projectIdForGrid });
    mapProductRows.value = prod.data?.rows ?? [];
  } catch {
    mapProductRows.value = [];
  }
}

async function loadDeltaScalars() {
  const pts = replayPoints.value;
  const deviceId = pts.find((p) => p.deviceId != null)?.deviceId;
  if (deviceId == null) return null;
  const devRes = await listDevices({ pageNum: 1, pageSize: 500 });
  const sn = devRes.data?.rows?.find((d) => Number(d.id) === Number(deviceId))?.sn;
  if (!sn) return null;
  const times = pts.map((p) => Date.parse(String(p.ts ?? ''))).filter((t) => Number.isFinite(t));
  if (times.length < 2) return null;
  const start = Math.min(...times);
  const end = Math.max(...times);
  const frames: AlignedMagFrameDto[] = [];
  const day = 24 * 3600 * 1000;
  for (let t = start; t < end && frames.length < 8000; t += day) {
    const res = await fetchAlignedMagFrames({
      sn,
      start: formatLocalDateTime(t),
      end: formatLocalDateTime(Math.min(end, t + day - 1000)),
      toleranceMs: 500,
      limit: 2000
    });
    frames.push(...(res.data ?? []));
  }
  return alignDeltaT(pts, frames, { toleranceMs: 500 });
}

async function onTrackColor(mode: 'altitude' | 'deltaF') {
  if (mode === 'altitude') {
    trackColorMode.value = 'altitude';
    return;
  }
  if (trackColorBusy.value) return;
  trackColorBusy.value = true;
  try {
    const scalars = await loadDeltaScalars();
    if (!scalars || !scalars.some((v) => v != null)) {
      ElMessage.info('该任务没有可对齐的磁测，航迹保持高度色');
      trackColorMode.value = 'altitude';
      trackScalars.value = null;
      return;
    }
    trackScalars.value = scalars;
    trackColorMode.value = 'deltaF';
  } catch (e) {
    toastErr(e, 'ΔF 对齐失败');
    trackColorMode.value = 'altitude';
  } finally {
    trackColorBusy.value = false;
  }
}

function onReplaySeek(index: number) {
  if (playing.value) stopPlay();
  seekReplayFrame(index);
}

async function onPickMarker(marker: TrackMarker) {
  closePhoto();
  let heading: number | null = null;
  let best = Infinity;
  replayPoints.value.forEach((p, i) => {
    const lon = Number(p.lon);
    const lat = Number(p.lat);
    if (!Number.isFinite(lon) || !Number.isFinite(lat)) return;
    const d = metersBetween(marker.lon, marker.lat, lon, lat);
    if (d < best) {
      best = d;
      heading = headingFromTrack(replayPoints.value, i);
    }
  });
  photoCard.value = {
    fileName: '',
    lon: marker.lon,
    lat: marker.lat,
    alt: marker.alt,
    heading,
    url: ''
  };
  if (selectedMissionId.value == null || marker.waypointIndex == null) return;
  try {
    const res = await fetchWaypointPhotos({
      missionId: selectedMissionId.value,
      waypointIndex: marker.waypointIndex
    });
    const photo = res.data?.[0];
    if (!photo) return;
    const blobRes = await fetchWaypointPhotoBlob(photo.id);
    const blob = blobRes instanceof Blob ? blobRes : null;
    if (!blob) return;
    photoObjectUrl = URL.createObjectURL(blob);
    photoCard.value = {
      fileName: photo.fileName,
      lon: photo.lon != null ? Number(photo.lon) : marker.lon,
      lat: photo.lat != null ? Number(photo.lat) : marker.lat,
      alt: photo.altitude != null ? Number(photo.altitude) : marker.alt,
      heading,
      url: photoObjectUrl
    };
  } catch (e) {
    toastErr(e, '航点照片加载失败');
  }
}

function onView(v: string | number | boolean) {
  if (v === 'layers') {
    nextTick(() => map?.updateSize());
    return;
  }
  if (v === 'monitor') {
    nextTick(() => {
      ensureMonitorMap();
      monitorMap?.updateSize();
      void loadPositions();
    });
    return;
  }
  nextTick(() => {
    globeReady.value = true;
    if (v === 'dual') {
      ensureDualMap();
      dualMap?.updateSize();
      if (!fitted) void loadLayers();
      if (!geoTreeLoaded) void loadGeoTree();
      // 只做一次尺寸校正，禁止自动 push 视角（会触发持续放大）
      requestAnimationFrame(() => {
        dualMap?.updateSize();
        cesiumRef.value?.resize();
      });
    }
    if ((v === 'dash' || v === 'dual') && !monitorLoaded) void loadPositions();
    if (v === 'dual' || v === 'replay' || v === 'dash') {
      flightDockOpen.value = true;
      void (async () => {
        if (!missionsLoaded) await loadMissions();
        if (replayPoints.value.length === 0) await loadReplay();
        else flyToReplay();
      })();
    }
  });
}

function setViewFromAsk(next: string) {
  if (!(next in VIEW_LABEL)) return;
  view.value = next as keyof typeof VIEW_LABEL;
  onView(next);
}

function devicePosition(d: Record<string, unknown>) {
  const lat = Number(d.lat);
  const lon = Number(d.lon);
  return Number.isFinite(lat) && Number.isFinite(lon) ? { lon, lat } : null;
}

function findDeviceLonLat(sn: string) {
  const target = sn.toUpperCase();
  for (const d of positions.value) {
    const ds = String(d.deviceSn ?? d.sn ?? '').toUpperCase();
    if (ds === target) {
      const pos = devicePosition(d);
      if (pos) return pos;
    }
  }
  return null;
}

function findDeviceById(deviceId: number) {
  for (const d of positions.value) {
    const id = Number(d.deviceId ?? d.id);
    if (id === deviceId) {
      const pos = devicePosition(d);
      if (pos) return pos;
    }
  }
  return null;
}

function setAskBaseMap(kind: string) {
  if (kind !== 'dark' && kind !== 'imagery' && kind !== 'street' && kind !== 'none') return false;
  baseMap.value = kind;
  applyBaseMap(kind);
  return true;
}

function setAskLayerVisible(layerId: string, visible: boolean) {
  const prev = layerFilter.value[layerId] ?? { visible: true, opacity: 1 };
  onLayerFilter({ ...layerFilter.value, [layerId]: { ...prev, visible } });
  return true;
}

function focusAskMission(missionId: number) {
  selectedMissionId.value = missionId;
  return true;
}

function findSpatialLonLat(id: number) {
  const f = vectorSource.getFeatures().find((x) => Number(x.get('id')) === id);
  if (!f) return null;
  const g = f.getGeometry();
  if (!g) return null;
  const extent = g.getExtent();
  const [lon, lat] = toLonLat([(extent[0] + extent[2]) / 2, (extent[1] + extent[3]) / 2]);
  return { lon, lat, extent: [...extent] };
}

function highlightSpatial(id: number | null) {
  highlightFeatureId.value = id;
  vectorSource.changed();
  if (id != null) selectedId.value = id;
}

const mapAskContext = computed<GisMapContext>(() => ({
  view: view.value,
  projectId: projectId.value,
  selectedId: selectedId.value,
  bbox: null
}));

function scopedDeviceIds(): number[] {
  return positions.value
    .map((row) => numOrNull(row.deviceId))
    .filter((id): id is number => id != null);
}

function selectTwinDevice(deviceId: number): boolean {
  if (!scopedDeviceIds().includes(deviceId)) return false;
  selectedTwinId.value = deviceId;
  const raw = positions.value.find((row) => numOrNull(row.deviceId) === deviceId);
  const sn = raw ? deviceKey(raw) : '';
  if (sn) monitorDeviceKey.value = sn;
  const pos = findDeviceById(deviceId);
  if (pos) cesiumRef.value?.flyTo(pos.lon, pos.lat, 800);
  return true;
}

function writeSceneClock(timeMs: number): boolean {
  pinnedSceneMs.value = timeMs;
  return true;
}

function writeTwinPose(deviceId: number, lon: number, lat: number, alt: number): boolean {
  if (!scopedDeviceIds().includes(deviceId)) return false;
  selectedTwinId.value = deviceId;
  previewPose.value = { deviceId, lon, lat, alt };
  return true;
}

const { applyCommands: applySceneCommands } = useMapSceneBridge({
  getView: () => view.value,
  setView: setViewFromAsk,
  getOlMap: () => map,
  getMonitorMap: () => monitorMap,
  flyCesium: (lon, lat, height) => cesiumRef.value?.flyTo(lon, lat, height),
  getSelectedId: () => selectedId.value,
  findDeviceLonLat,
  findDeviceById,
  findSpatialLonLat,
  highlightSpatial,
  setBaseMap: setAskBaseMap,
  setLayerVisible: setAskLayerVisible,
  focusMission: focusAskMission,
  selectTwin: selectTwinDevice,
  setSceneClock: writeSceneClock,
  setTwinPose: writeTwinPose
});

/** 后端曾把整行 MagSpatialObject 放进 properties，其中 geometry 是 GeoJSON 字符串。
 *  OpenLayers 的 Feature.setProperties 会用同名键覆盖已解析的 Geometry，
 *  随后 VectorSource 对字符串调用 getExtent 即报 h.getExtent is not a function。 */
function toMapFeatureCollection(body: { features?: unknown[] } | undefined) {
  const features: Array<{ type: 'Feature'; geometry: unknown; properties: Record<string, unknown> }> = [];
  for (const raw of body?.features ?? []) {
    const row = raw as { geometry?: unknown; properties?: Record<string, unknown> };
    const properties = { ...(row.properties ?? {}) };
    let geometry: unknown = row.geometry ?? properties.geometry;
    if (typeof geometry === 'string') {
      try {
        geometry = JSON.parse(geometry);
      } catch {
        geometry = null;
      }
    }
    delete properties.geometry;
    if (geometry == null || properties.status === 'deleted') continue;
    features.push({ type: 'Feature', geometry, properties });
  }
  return { type: 'FeatureCollection', features };
}

async function loadLayers() {
  loading.value = true;
  try {
    const res = await fetchSpatialExport();
    const collection = toMapFeatureCollection(res.data as { features?: unknown[] } | undefined);
    vectorSource.clear();
    vectorSource.addFeatures(geojson.readFeatures(collection));
    if (selectedId.value && !vectorSource.getFeatures().some((f) => f.get('id') === selectedId.value)) {
      selectedId.value = null;
    }
    spatialRev.value += 1;
    if (!fitted) {
      fitFeatures();
      fitted = true;
    }
  } catch (e) {
    toastErr(e, '图层加载失败');
  } finally {
    loading.value = false;
    nextTick(() => map?.updateSize());
  }
}

/* ===== 任务空域（airspace）核查 ===== */

const airspaceDialog = ref(false);
const airspaceChecking = ref(false);
const airspaceRows = ref<AirspaceRouteCheckRow[]>([]);

/** 空域语义色（与 CesiumGlobe polyColor 保持一致） */
function airspaceTypeLabel(objType: string) {
  const map: Record<string, string> = {
    restricted_zone: '禁飞区',
    temp_restricted_zone: '临时限飞',
    military_zone: '军事区',
    geo_fence: '地理围栏',
    safety_boundary: '安全边界',
    em_sensitive_zone: '电磁敏感',
    flyable_zone: '可飞区',
    flight_level: '高度层'
  };
  return map[objType] || objType;
}

function airspaceHeight(min?: number | null, max?: number | null) {
  const lo = min != null ? `${min}m` : '地面';
  const hi = max != null ? `${max}m` : '无限高';
  return `${lo} ~ ${hi}`;
}

/** 批量核查：项目下全部任务航线按自身高度范围对空域做 3D 冲突检测 */
async function runAirspaceCheck() {
  airspaceChecking.value = true;
  try {
    const res = await airspaceRouteCheck({});
    airspaceRows.value = res.data ?? [];
    airspaceDialog.value = true;
  } catch (e) {
    toastErr(e, '空域核查失败');
  } finally {
    airspaceChecking.value = false;
  }
}

watch(view, (v) => {
  if (v === 'layers') nextTick(() => map?.updateSize());
  if (v === 'dual' || v === 'replay' || v === 'dash') {
    nextTick(() => {
      dualMap?.updateSize();
      cesiumRef.value?.resize();
    });
  }
  if (v !== 'dual') {
    dualLinkCenter.value = false;
    unbindDualOlSync();
  }
});

watch(dualLinkCenter, (on) => {
  if (on && view.value === 'dual') {
    bindDualOlSync();
  } else {
    unbindDualOlSync();
  }
});

watch([wmsOn, wmtsOn], () => syncOverlayLayers());

/** 三维球挂载后把已保存的底图/分组/地形夸张同步过去 */
watch(
  () => cesiumRef.value?.ready,
  (on) => {
    if (on && showSceneTrack.value && replayPoints.value.length > 1) flyToReplay();
  }
);

watch(globeReady, (on) => {
  if (!on) return;
  nextTick(() => {
    cesiumRef.value?.setBaseMap(baseMap.value);
    cesiumRef.value?.setSpatialFilter(layerFilter.value);
    cesiumRef.value?.setTerrainExaggeration(terrainEx.value);
  });
});

function openFlightDual() {
  flightPreview.value = true;
  view.value = 'dual';
  onView('dual');
}

const pageRoute = useRoute();

watch(gridProductId, (id) => {
  coverageCells.value = [];
  if (id == null) return;
  listCoverageByMap(id)
    .then((res) => {
      coverageCells.value = res.data ?? [];
    })
    .catch(() => {
      coverageCells.value = [];
    });
});

async function loadSceneBindings() {
  try {
    const res = await listCalibs({ pageNum: 1, pageSize: 200 });
    calibRows.value = res.data?.rows ?? [];
  } catch {
    calibRows.value = [];
  }
  try {
    const wx = await fetchSpaceWeather();
    spaceWx.value = wx.data ?? { error: '空间天气暂不可用' };
  } catch {
    spaceWx.value = { error: '空间天气暂不可用' };
  }
}

let sceneClock = 0;

onMounted(async () => {
  const mid = Number(pageRoute.query.missionId);
  const sn = String(pageRoute.query.sn || '').trim();
  if (Number.isFinite(mid) && mid > 0) {
    selectedMissionId.value = mid;
    flightDockOpen.value = true;
    flightPreview.value = true;
    view.value = 'dual';
  } else if (sn) {
    focusSn.value = sn;
    view.value = 'monitor';
  }
  await nextTick();
  ensureMap();
  sceneClock = window.setInterval(() => {
    sceneNow.value = Date.now();
  }, 1000);
  void loadSceneBindings();
  await loadLayers();
  monitorPollTimer = window.setInterval(() => {
    if (view.value === 'monitor') void loadPositions();
  }, 8000);
  if (flightPreview.value) {
    if (!missionsLoaded) await loadMissions();
    await loadReplay();
  }
  if (view.value === 'dual' || view.value === 'replay' || view.value === 'dash') onView(view.value);
  else if (view.value === 'monitor') onView('monitor');
});

onUnmounted(() => {
  if (sceneClock) window.clearInterval(sceneClock);
  closePhoto();
  stopPlay();
  clearInteractions();
  if (flightPosTimer) {
    window.clearInterval(flightPosTimer);
    flightPosTimer = 0;
  }
  if (monitorPollTimer) {
    window.clearInterval(monitorPollTimer);
    monitorPollTimer = 0;
  }
  if (dualOlRaf) cancelAnimationFrame(dualOlRaf);
  dualOlUnbind?.();
  dualOlUnbind = null;
  map?.setTarget(undefined);
  map?.dispose();
  map = null;
  monitorMap?.setTarget(undefined);
  monitorMap?.dispose();
  monitorMap = null;
  dualMap?.setTarget(undefined);
  dualMap?.dispose();
  dualMap = null;
});
</script>

<template>
  <div class="admin-page gis-map-page" :class="{ 'is-dual': view === 'dual' }">
    <PageHead>
      <template #actions>
        <el-radio-group v-model="view" size="default" @change="onView">
          <el-radio-button v-for="(label, key) in VIEW_LABEL" :key="key" :value="key">
            {{ label }}
          </el-radio-button>
        </el-radio-group>
        <el-button v-if="flightDockAvailable" :type="flightDockOpen ? 'primary' : 'default'" @click="flightDockOpen = !flightDockOpen">
          飞行
        </el-button>
        <el-popover placement="bottom-end" :width="220" trigger="click">
          <template #reference>
            <el-button>工具</el-button>
          </template>
          <div class="tool-pop">
            <el-checkbox v-model="wmsOn">WMS 业务层</el-checkbox>
            <el-checkbox v-model="wmtsOn">WMTS 覆盖</el-checkbox>
            <el-button v-if="flightDockAvailable" size="small" :loading="replayLoading" @click="locateFlightScene">
              定位航迹
            </el-button>
            <el-button v-if="view === 'layers'" size="small" :loading="loading" @click="loadLayers">刷新图层</el-button>
            <el-button v-if="view === 'layers'" size="small" type="warning" plain :loading="airspaceChecking" @click="runAirspaceCheck">
              空域核查
            </el-button>
            <el-button v-if="view === 'monitor' || view === 'dash'" size="small" :loading="monitorLoading" @click="loadPositions">
              刷新位置
            </el-button>
            <el-button v-if="view === 'replay'" size="small" :loading="replayLoading" @click="loadReplay">加载回放</el-button>
          </div>
        </el-popover>
      </template>
    </PageHead>

    <div class="map-row">
    <div class="map-stage">
    <el-card v-show="view === 'layers'" shadow="never" body-style="padding:0" class="map-card" v-loading="loading">
      <div class="ol-wrap">
        <div class="edit-bar">
          <el-button size="small" :type="tool === 'pan' ? 'primary' : 'default'" @click="onTool('pan')">平移</el-button>
          <el-button size="small" :type="tool === 'edit' ? 'primary' : 'default'" @click="onTool('edit')">改节点</el-button>
          <el-button size="small" :type="tool === 'point' ? 'primary' : 'default'" @click="onTool('point')">绘点</el-button>
          <el-button size="small" :type="tool === 'line' ? 'primary' : 'default'" @click="onTool('line')">绘线</el-button>
          <el-button size="small" :type="tool === 'poly' ? 'primary' : 'default'" @click="onTool('poly')">绘面</el-button>
          <el-button size="small" :type="tool === 'note' ? 'primary' : 'default'" @click="onTool('note')">标注</el-button>
          <el-button size="small" type="danger" :disabled="!selectedId" :loading="saving" @click="removeSelected">删除</el-button>
        </div>
        <div ref="mapEl" class="ol-host" />
        <aside class="edit-panel">
          <p class="hint">绘制、改节点和删除都会写入数据库。高度下限、上限随对象保存，三维按这个区间挤出。</p>
          <el-form label-position="top" size="small">
            <el-form-item label="项目">
              <el-select v-model="projectId" style="width: 100%">
                <el-option :value="1" label="华东试验场" />
                <el-option :value="2" label="西北管廊区" />
                <el-option :value="3" label="演示项目" />
              </el-select>
            </el-form-item>
            <el-form-item label="名称">
              <el-input v-model="form.name" maxlength="128" />
            </el-form-item>
            <el-form-item label="类型">
              <el-select v-model="form.objType" style="width: 100%">
                <el-option v-for="t in TYPE_OPTIONS" :key="t.value" :value="t.value" :label="t.label" />
              </el-select>
            </el-form-item>
            <el-form-item v-if="noteType" label="标注文字">
              <el-input v-model="form.note" maxlength="128" />
            </el-form-item>
            <el-form-item label="高度下限 (m)">
              <el-input-number v-model="form.altitudeMin" :step="5" controls-position="right" style="width: 100%" />
            </el-form-item>
            <el-form-item label="高度上限 (m)">
              <el-input-number v-model="form.altitudeMax" :step="5" controls-position="right" style="width: 100%" />
            </el-form-item>
            <el-form-item v-if="lineType" label="走廊宽度 (m)">
              <el-input-number v-model="form.widthM" :min="1" :step="5" controls-position="right" style="width: 100%" />
            </el-form-item>
            <el-button type="primary" :disabled="!selectedId" :loading="saving" @click="saveSelected">保存属性</el-button>
          </el-form>
        </aside>
      </div>
    </el-card>

    <el-card v-show="view === 'monitor'" shadow="never" body-style="padding:0" class="map-card" v-loading="monitorLoading">
      <div class="ol-wrap">
        <div class="edit-bar">
          <el-tag size="small" :type="monitorPushState === 'live' ? 'success' : 'warning'" style="margin-right: 8px">
            {{ monitorPushState === 'live' ? 'WS 推送' : '轮询兜底' }}
          </el-tag>
          <el-select
            v-model="monitorDeviceKey"
            size="small"
            placeholder="监控设备"
            style="width: 168px"
            :disabled="!monitorDevices.length"
          >
            <el-option
              v-for="d in monitorDevices"
              :key="deviceKey(d)"
              :label="`${deviceKey(d)} · ${d.battery ?? '—'}%`"
              :value="deviceKey(d)"
            />
          </el-select>
          <span class="hint-inline">在线设备按 GNSS 最近定位展示 · 遥测帧到达自动刷新</span>
        </div>
        <FlightAlertPanel
          class="alert-dock"
          :alerts="monitorAlerts"
          :thresholds="alertThresholds"
          :frame-age-sec="monitorFrameAge"
          :clock="monitorClock"
          :device-sn="monitorDevice ? deviceKey(monitorDevice) : ''"
          :push-state="monitorPushState"
          @update:thresholds="alertThresholds = $event"
        />
        <div ref="monitorEl" class="ol-host" />
        <aside class="edit-panel">
          <p class="hint">2D 监控：设备点来自 /mag/monitor/positions，底图叠 GeoServer WMS。</p>
          <el-form label-position="top" size="small">
            <el-form-item v-for="pt in positions.slice(0, 8)" :key="String(pt.deviceSn)" :label="String(pt.deviceSn)">
              <span>在线 {{ String(pt.onlineStatus) }} · 电量 {{ pt.battery ?? '—' }}% · {{ Number(pt.lat).toFixed(4) }}, {{ Number(pt.lon).toFixed(4) }}</span>
            </el-form-item>
          </el-form>
        </aside>
      </div>
    </el-card>

    <el-card v-show="view === 'dual' || view === 'replay' || view === 'dash'" shadow="never" body-style="padding:0" class="map-card">
      <div class="cesium-wrap" :class="{ dual: view === 'dual', 'dual-shell': view === 'dual', 'has-prop': view === 'dual' && !!selectedId }">
        <!-- 双屏业务左栏：空间资源（对齐旧 #view-gis .gis-left） -->
        <aside v-if="view === 'dual'" class="dual-left" @wheel.stop>
          <div class="dual-left-head">
            <div class="dual-left-title-row">
              <span>空间资源</span>
              <el-button size="small" type="primary" @click="view = 'layers'; onView('layers')">+ 新建</el-button>
            </div>
            <el-input v-model="dualLayerQ" size="small" clearable placeholder="过滤图层 / 名称 / 类型…" />
            <div class="dual-left-tabs">
              <button type="button" :class="{ active: dualLeftTab === 'layers' }" @click="dualLeftTab = 'layers'">
                区域图层
              </button>
              <button
                type="button"
                :class="{ active: dualLeftTab === 'geo' }"
                @click="dualLeftTab = 'geo'; if (!geoTreeLoaded) loadGeoTree()"
              >
                区划
              </button>
            </div>
          </div>
          <div v-show="dualLeftTab === 'layers'" class="dual-left-body" v-loading="loading">
            <div class="dual-section-label">按类型 · {{ layerRows.length }} 个对象</div>
            <el-tree
              v-if="layerTreeData.length"
              class="dual-tree"
              :data="layerTreeData"
              node-key="id"
              :props="{ label: 'label', children: 'children' }"
              default-expand-all
              highlight-current
              :expand-on-click-node="false"
              :current-node-key="selectedId != null ? `spatial:${selectedId}` : undefined"
              @node-click="onLayerTreeClick"
            />
            <p v-else class="hint">暂无图层，可先到「业务图层」绘制，或点刷新。</p>
          </div>
          <div v-show="dualLeftTab === 'geo'" class="dual-left-body" v-loading="geoTreeLoading">
            <div class="dual-section-label">行政区划</div>
            <el-tree
              v-if="geoTree.length"
              class="dual-tree"
              :data="geoTree"
              node-key="id"
              :props="{ label: 'label', children: 'children' }"
              highlight-current
              :expand-on-click-node="false"
              @node-click="onGeoTreeClick"
            />
            <p v-else-if="!geoTreeLoading" class="hint">区划树为空。</p>
          </div>
        </aside>

        <div v-show="view === 'dual'" class="dual-pane-wrap">
          <div class="edit-bar dual-sync-bar">
            <el-checkbox v-model="dualLinkCenter" size="small">中心联动</el-checkbox>
            <span class="hint-inline">默认关闭；开启后仅同步中心，缩放两侧独立</span>
            <el-button size="small" :loading="loading" @click="loadLayers">刷新图层</el-button>
          </div>
          <div ref="dualOlEl" class="ol-host dual-pane" />
        </div>
        <div class="cesium-pane">
          <CesiumGlobe
            v-if="globeReady"
            ref="cesiumRef"
            :active="view === 'dual' || view === 'replay' || view === 'dash'"
            :emit-camera="view === 'dual' && dualLinkCenter"
            :replay-points="showSceneTrack ? replayPoints : []"
            :replay-index="replayIndex"
            :spatial="globeSpatial"
            :devices="view === 'dash' || view === 'dual' ? globeDevices : []"
            :flight="flightState"
            :track-color-mode="trackColorMode"
            :track-scalars="trackScalars"
            :track-markers="showSceneTrack ? trackMarkers : []"
            :home-ring="showSceneTrack ? homeRing : null"
            :replay-timeline="showSceneTrack && replayPoints.length > 1"
            :mag-grid="showMagSurface ? sceneGrid : null"
            :profile-grid="anomalyGrid"
            :profile-frames="profileFrames"
            :mag-surface-on="showMagSurface"
            :live-craft="liveCraftState"
            @mag-surface="showMagSurface = $event"
            @snapshot="onGlobeSnapshot"
            @mag-profile="onMagProfile"
            @request-profile="ensureAnomalyGrid"
            :enable-track-color-toggle="showSceneTrack"
            :track-color-busy="trackColorBusy"
            @camera-change="onCesiumCameraChange"
            @camera-idle="onCameraIdle"
            @focus-region="selectDualLayer"
            @track-color="onTrackColor"
            @replay-seek="onReplaySeek"
            @pick-marker="onPickMarker"
          />
          <div v-if="view === 'dual' || view === 'replay' || view === 'dash'" class="globe-bottom">
            <GlobeSceneStrip :facts="sceneFacts" />
            <div v-if="showReplayBar" class="replay-bar">
              <el-button size="small" :loading="replayLoading" @click="loadReplay">加载</el-button>
              <el-button size="small" :disabled="replayPoints.length < 2" @click="togglePlay">
                {{ playing ? '暂停' : '播放' }}
              </el-button>
              <el-button size="small" :disabled="replayPoints.length < 2" @click="stepReplay(-1)">上一帧</el-button>
              <el-button size="small" :disabled="replayPoints.length < 2" @click="stepReplay(1)">下一帧</el-button>
              <el-slider
                class="replay-bar-slider"
                :model-value="Math.round(replayCursor)"
                :min="0"
                :max="Math.max(0, replayPoints.length - 1)"
                :disabled="replayPoints.length < 1"
                :show-tooltip="false"
                @input="onReplaySliderInput"
              />
              <span class="hint-inline">{{ replayPoints.length ? replayIndex + 1 : 0 }}/{{ replayPoints.length }}</span>
              <el-select v-model="replaySpeed" size="small" class="flight-speed">
                <el-option v-for="s in replaySpeeds" :key="s" :value="s" :label="`${s}x`" />
              </el-select>
              <el-button size="small" :type="flightDockOpen ? 'primary' : 'default'" @click="flightDockOpen = !flightDockOpen">
                {{ flightDockOpen ? '收起面板' : '更多' }}
              </el-button>
            </div>
          </div>
          <aside v-if="photoCard && showSceneTrack" class="photo-card">
            <header>
              <b>{{ photoCard.fileName || '航点' }}</b>
              <button type="button" @click="closePhoto">关闭</button>
            </header>
            <img v-if="photoCard.url" :src="photoCard.url" alt="" />
            <p v-else class="hint">该航点没有照片</p>
            <dl>
              <div><dt>经度</dt><dd>{{ photoCard.lon != null ? photoCard.lon.toFixed(6) : '—' }}</dd></div>
              <div><dt>纬度</dt><dd>{{ photoCard.lat != null ? photoCard.lat.toFixed(6) : '—' }}</dd></div>
              <div><dt>高度</dt><dd>{{ photoCard.alt != null ? photoCard.alt.toFixed(1) + ' m' : '—' }}</dd></div>
              <div><dt>航向</dt><dd>{{ photoCard.heading != null ? photoCard.heading.toFixed(1) + '°' : '—' }}</dd></div>
            </dl>
          </aside>
          <aside v-if="magProfileData" class="profile-card">
            <header>
              <b>{{ magProfileData.source === 'anomaly' ? 'ΔF 磁异常剖面 A→B' : '地形高程剖面 A→B' }}</b>
              <button type="button" @click="closeMagProfile">关闭</button>
            </header>
            <p class="hint">
              长度 {{ magProfileData.lengthM.toFixed(0) }} m · 采样 {{ magProfileData.samples.length }} 点 ·
              格距 {{ magProfileData.cellM.toFixed(0) }} m ·
              {{ magProfileData.a.lon.toFixed(5) }}, {{ magProfileData.a.lat.toFixed(5) }} →
              {{ magProfileData.b.lon.toFixed(5) }}, {{ magProfileData.b.lat.toFixed(5) }}
            </p>
            <p v-if="magProfileData.source === 'anomaly'" class="hint muted-tip">
              实线=磁异常 ΔF（左轴 nT）· 虚线=地形高程（右轴 m）
              <template v-if="magProfileData.sampled === 'frames'">
                · 实测点（走廊 ±{{ Math.round(magProfileData.corridorM ?? 0) }} m）
              </template>
              <template v-else>· 网格插值</template>
            </p>
            <p v-else class="hint warn-tip">
              当前没有可用的磁异常网格（无 ΔF 磁图产品、或磁测帧无法对齐），本图仅为地形高程，不能用于磁异常解释。
            </p>
            <div v-if="magProfileData.source === 'anomaly'" class="profile-view-row">
              <span class="seg">
                <button type="button" :class="{ on: profileView === 'curve' }" @click="profileView = 'curve'">曲线</button>
                <button type="button" :class="{ on: profileView === 'gradient' }" @click="profileView = 'gradient'">梯度</button>
                <button type="button" :class="{ on: profileView === 'smooth' }" @click="profileView = 'smooth'">平滑对比</button>
              </span>
              <label class="detrend"><input v-model="profileDetrend" type="checkbox" />去趋势</label>
              <span class="exp">
                <button type="button" @click="exportProfileCsv" title="导出原始样本（里程/ΔF/地形）">CSV</button>
                <button type="button" @click="exportProfilePng" title="导出断面图 PNG">PNG</button>
              </span>
            </div>
            <p v-if="profileStats" class="hint stats-tip">
              峰峰 {{ profileStats.p2p.toFixed(0) }} nT · σ {{ profileStats.sd.toFixed(1) }} ·
              最大梯度 {{ profileStats.gradAbs.toFixed(2) }} nT/m @ {{ Math.round(profileStats.gradAt) }} m
              <template v-if="profileStats.depth">
                · 埋深粗估 ≈{{ Math.round(profileStats.depth.loM) }}–{{ Math.round(profileStats.depth.hiM) }} m（半宽法）
              </template>
            </p>
            <canvas
              ref="profileCanvasEl"
              class="profile-canvas"
              @mousemove="onProfileHoverMove"
              @mouseleave="onProfileHoverLeave"
            ></canvas>
            <div class="profile-actions">
              <button
                type="button"
                :disabled="surfaceSaving || magProfileData.source !== 'anomaly' || gridProductId == null"
                @click="saveAnomalySurface"
              >
                {{ surfaceSaving ? '写入中…' : '写入产品色面' }}
              </button>
              <span class="hint">
                {{
                  gridProductId == null
                    ? '该项目无磁图产品'
                    : `产品 #${gridProductId}${gridProductResolution ? ' · 标称 ' + gridProductResolution + ' m' : ''}`
                }}
              </span>
            </div>
          </aside>
          <div v-if="flightPreview" class="flight-hud-overlay">
            <FlightPreviewHud :telemetry="flightHudTelemetry" :mission="flightHudMission" @locate="locateFlightScene" />
          </div>
        </div>

        <!-- 双屏业务右栏：属性面板（对齐旧 #view-gis .gis-right） -->
        <aside v-if="view === 'dual' && selectedId" class="dual-right" @wheel.stop>
          <div class="dual-right-head">
            属性面板
            <el-tag v-if="selectedId" size="small" type="info">#{{ selectedId }}</el-tag>
          </div>
          <div class="dual-prop-tabs">
            <button type="button" :class="{ active: dualPropTab === 'props' }" @click="dualPropTab = 'props'">属性</button>
            <button type="button" :class="{ active: dualPropTab === 'meta' }" @click="dualPropTab = 'meta'">概要</button>
          </div>
          <div class="dual-right-body">
            <template v-if="!selectedId">
              <p class="hint">← 在左侧选图层，或在 2D 图上点选对象查看属性。</p>
            </template>
            <template v-else-if="dualPropTab === 'meta'">
              <div class="dual-meta-row"><span>名称</span><b>{{ selectedLayerMeta?.name || '—' }}</b></div>
              <div class="dual-meta-row"><span>类型</span><b>{{ selectedLayerMeta?.typeLabel || '—' }}</b></div>
              <div class="dual-meta-row"><span>状态</span><b>{{ selectedLayerMeta?.status || '—' }}</b></div>
              <div class="dual-meta-row"><span>高度</span><b>{{ selectedLayerMeta?.altitudeMin ?? 0 }} ~ {{ selectedLayerMeta?.altitudeMax ?? 80 }} m</b></div>
            </template>
            <el-form v-else label-position="top" size="small">
              <el-form-item label="项目">
                <el-select v-model="projectId" style="width: 100%">
                  <el-option :value="1" label="华东试验场" />
                  <el-option :value="2" label="西北管廊区" />
                  <el-option :value="3" label="演示项目" />
                </el-select>
              </el-form-item>
              <el-form-item label="名称">
                <el-input v-model="form.name" maxlength="128" />
              </el-form-item>
              <el-form-item label="类型">
                <el-select v-model="form.objType" style="width: 100%">
                  <el-option v-for="t in TYPE_OPTIONS" :key="t.value" :value="t.value" :label="t.label" />
                </el-select>
              </el-form-item>
              <el-form-item v-if="noteType" label="标注文字">
                <el-input v-model="form.note" maxlength="128" />
              </el-form-item>
              <el-form-item label="高度下限 (m)">
                <el-input-number v-model="form.altitudeMin" :step="5" controls-position="right" style="width: 100%" />
              </el-form-item>
              <el-form-item label="高度上限 (m)">
                <el-input-number v-model="form.altitudeMax" :step="5" controls-position="right" style="width: 100%" />
              </el-form-item>
              <el-form-item v-if="lineType" label="走廊宽度 (m)">
                <el-input-number v-model="form.widthM" :min="1" :step="5" controls-position="right" style="width: 100%" />
              </el-form-item>
              <el-button type="primary" :disabled="!selectedId" :loading="saving" @click="saveSelected">保存属性</el-button>
              <el-button type="danger" plain :disabled="!selectedId" :loading="saving" @click="removeSelected">删除</el-button>
            </el-form>
          </div>
        </aside>
      </div>
    </el-card>

    <MapLayerPanel
      :base-map="baseMap"
      :filter="layerFilter"
      :types="mapTypes"
      :terrain-exaggeration="terrainEx"
      :has-3d="view === 'dual' || view === 'replay' || view === 'dash'"
      :bookmarks="bookmarks"
      :orbit="orbit"
      :style="{ right: view === 'dual' ? '272px' : '12px' }"
      @update:base-map="onBaseMapChange"
      @update:filter="onLayerFilter"
      @update:terrain-exaggeration="onTerrainEx"
      @update:orbit="onOrbitChange"
      @reset-view="resetView"
      @save-bookmark="saveBookmark"
      @goto-bookmark="gotoBookmark"
      @delete-bookmark="deleteBookmark"
    />
    </div>

    <aside v-show="showFlightDock" class="flight-dock">
      <div class="flight-title">飞行预览</div>
      <el-button type="primary" class="flight-locate" :loading="replayLoading" @click="locateFlightScene">
        定位到航迹色面
      </el-button>
      <div class="flight-switch">
        <span>色面</span>
        <el-switch v-model="showMagSurface" />
      </div>
      <div class="flight-switch">
        <span>实时实体</span>
        <el-switch v-model="showLiveCraft" />
      </div>
      <div class="flight-switch">
        <span>预览</span>
        <el-switch v-model="flightPreview" />
      </div>
      <el-form label-position="top" size="small">
        <el-form-item label="任务">
          <el-select
            v-model="selectedMissionId"
            filterable
            placeholder="选择任务"
            style="width: 100%"
            @change="loadReplay"
          >
            <el-option
              v-for="m in missions"
              :key="m.id"
              :value="m.id"
              :label="`${m.code || m.id} · ${m.name || m.status || ''}`"
            />
          </el-select>
        </el-form-item>
      </el-form>
      <div class="flight-play">
        <el-button size="small" :disabled="replayPoints.length < 2" @click="togglePlay">
          {{ playing ? '暂停' : '播放' }}
        </el-button>
        <el-button size="small" :disabled="replayPoints.length < 2" @click="stepReplay(-1)">上一帧</el-button>
        <el-button size="small" :disabled="replayPoints.length < 2" @click="stepReplay(1)">下一帧</el-button>
        <span class="hint-inline">{{ replayPoints.length ? replayIndex + 1 : 0 }}/{{ replayPoints.length }}</span>
        <el-select v-model="replaySpeed" size="small" class="flight-speed">
          <el-option v-for="s in replaySpeeds" :key="s" :value="s" :label="`${s}x`" />
        </el-select>
        <el-button size="small" :type="trackColorMode === 'altitude' ? 'primary' : 'default'" @click="onTrackColor('altitude')">
          高度
        </el-button>
        <el-button
          size="small"
          :loading="trackColorBusy"
          :type="trackColorMode === 'deltaF' ? 'primary' : 'default'"
          @click="onTrackColor('deltaF')"
        >
          ΔF
        </el-button>
      </div>
      <p class="hint">ΔF = |B| − F_IGRF，只画能在 500 ms 内对齐到导航点的磁测。</p>
      <el-slider
        :model-value="Math.round(replayCursor)"
        :min="0"
        :max="Math.max(0, replayPoints.length - 1)"
        :disabled="replayPoints.length < 1"
        @input="onReplaySliderInput"
      />
      <ReplayTrackChart
        v-if="view === 'replay' && replayPoints.length"
        :points="replayPoints"
        :index="replayIndex"
        :events="replayEvents"
        @seek="seekReplayFrame"
      />
      <div v-if="view === 'replay' && replayEvents.length" class="replay-events">
        <button
          v-for="(ev, i) in replayEvents"
          :key="i"
          type="button"
          class="replay-event-chip"
          :class="{ passed: replayIndex >= ev.index }"
          :title="`跳转到第 ${ev.index + 1} 帧`"
          @click="seekProgress(ev.pos)"
        >
          {{ ev.label }}
        </button>
      </div>
      <div v-if="flightPreview" class="flight-meta-block">
        <div class="flight-meta muted">{{ flightHudTelemetry.source || '无有效遥测' }}</div>
        <div class="flight-meta">
          {{ flightHudTelemetry.model || '—' }} · 经度 {{ flightHudTelemetry.lon?.toFixed(6) ?? '—' }} ·
          纬度 {{ flightHudTelemetry.lat?.toFixed(6) ?? '—' }}
        </div>
        <div class="flight-meta">
          高度 {{ flightHudTelemetry.altitude != null ? flightHudTelemetry.altitude.toFixed(1) + ' m' : '—' }} ·
          偏航 {{ flightHudTelemetry.yaw != null ? flightHudTelemetry.yaw.toFixed(1) + '°' : '—' }} ·
          俯仰/横滚 {{ flightHudTelemetry.pitch != null || flightHudTelemetry.roll != null
            ? `${flightHudTelemetry.pitch?.toFixed(2) ?? '—'} / ${flightHudTelemetry.roll?.toFixed(2) ?? '—'}`
            : '未上报' }}
        </div>
        <div class="flight-meta">
          速度 {{ flightHudTelemetry.horizontalSpeed != null ? flightHudTelemetry.horizontalSpeed.toFixed(3) + ' m/s' : '—' }} ·
          定位 {{ flightHudTelemetry.gpsStatus || '—' }} ·
          电量 {{ flightHudTelemetry.batteryPct != null ? Math.round(flightHudTelemetry.batteryPct) + '%' : '—' }}
        </div>
        <div class="flight-meta muted">
          任务 {{ flightHudMission.name || '—' }} · {{ flightHudMission.scene || '—' }}
        </div>
      </div>
      <p v-else-if="!aircraftPose" class="hint">当前任务没有航迹。选择任务后会按航线生成回放。</p>
      <div v-else class="flight-meta">
        航向 {{ aircraftPose.heading.toFixed(0) }}° · 高度 {{ aircraftPose.alt.toFixed(0) }} m
      </div>
      <el-button v-if="view === 'layers'" size="small" type="primary" class="flight-open" @click="openFlightDual">
        打开双屏看三维
      </el-button>

      <details class="flight-more">
        <summary>观察、云台与显示</summary>
      <div class="flight-label">观察方式</div>
      <el-radio-group v-model="observe" size="small" class="flight-modes">
        <el-radio-button value="first">第一人称</el-radio-button>
        <el-radio-button value="third">第三人称</el-radio-button>
        <el-radio-button value="bird">鸟瞰</el-radio-button>
        <el-radio-button value="free">自由</el-radio-button>
      </el-radio-group>

      <div class="flight-label">云台</div>
      <div class="flight-slider">
        <span>P {{ gimbalPan }}°</span>
        <el-slider v-model="gimbalPan" :min="-180" :max="180" :show-tooltip="false" />
      </div>
      <div class="flight-slider">
        <span>T {{ gimbalTilt }}°</span>
        <el-slider v-model="gimbalTilt" :min="-90" :max="30" :show-tooltip="false" />
      </div>
      <div class="flight-slider">
        <span>Z {{ gimbalZoom.toFixed(1) }}×</span>
        <el-slider v-model="gimbalZoom" :min="1" :max="8" :step="0.1" :show-tooltip="false" />
      </div>
      <div class="flight-fov">水平视场角 <b>{{ flightFov.hfov.toFixed(1) }}°</b></div>

      <div class="flight-label">显示</div>
      <div class="flight-toggles">
        <el-checkbox v-model="showFrustum" size="small">视锥</el-checkbox>
        <el-checkbox v-model="showPip" size="small">机载画中画</el-checkbox>
        <el-checkbox v-model="showFootprint" size="small">当前拍摄范围</el-checkbox>
        <el-checkbox v-model="showSweptGround" size="small">扫过地面高亮</el-checkbox>
        <el-checkbox v-model="showRegionLabels" size="small">区块名称</el-checkbox>
      </div>
      <p class="hint">
        播放时每 5 帧按云台视场在地面着色一次（绿色覆盖）。第一人称、第三人称、鸟瞰时机位跟着飞机。点区块名称会改成自由视角。画中画默认关闭。
      </p>
      </details>
    </aside>
    </div>

    <GisMapAskPanel :map-context="mapAskContext" :apply-scene-commands="applySceneCommands" />

    <!-- 任务空域核查结果 -->
    <el-dialog v-model="airspaceDialog" title="任务航线空域核查（3D）" width="640px">
      <p class="hint" style="margin-top: 0">
        按每条任务航线自身的 altitude_min / altitude_max 高度范围，与限制类空域做垂直相交判定；未提供高度的航线退化为平面判定。
      </p>
      <el-table :data="airspaceRows" size="small" max-height="420">
        <el-table-column prop="routeName" label="任务航线" min-width="140" show-overflow-tooltip />
        <el-table-column label="飞行高度" width="130">
          <template #default="{ row }">{{ airspaceHeight(row.altitudeMin, row.altitudeMax) }}</template>
        </el-table-column>
        <el-table-column label="结论" width="90">
          <template #default="{ row }">
            <el-tag v-if="row.hasConflict" type="danger" size="small">冲突 {{ row.conflicts.length }}</el-tag>
            <el-tag v-else type="success" size="small">通过</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="冲突空域" min-width="200">
          <template #default="{ row }">
            <template v-if="row.conflicts.length">
              <div v-for="c in row.conflicts" :key="c.objectId" class="flight-meta">
                {{ airspaceTypeLabel(c.objType) }} · {{ c.name }}（{{ airspaceHeight(c.altitudeMin, c.altitudeMax) }}）
              </div>
            </template>
            <span v-else class="hint">—</span>
          </template>
        </el-table-column>
      </el-table>
      <template #footer>
        <el-button @click="airspaceDialog = false">关闭</el-button>
        <el-button type="primary" :loading="airspaceChecking" @click="runAirspaceCheck">重新核查</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.gis-map-page {
  gap: 8px;
  min-height: calc(100vh - 120px);
}
.gis-map-page.is-dual {
  overflow: hidden;
  height: calc(100vh - 96px);
  min-height: 0;
}
.map-row {
  flex: 1;
  min-height: 0;
  display: flex;
  align-items: stretch;
  gap: 8px;
}
.map-stage {
  flex: 1;
  min-width: 0;
  min-height: 0;
  display: flex;
  flex-direction: column;
  position: relative;
}
.map-card {
  flex: 1;
  display: flex;
  flex-direction: column;
  min-height: 0;
}
.map-card :deep(.el-card__body) {
  flex: 1;
  display: flex;
  min-height: 0;
  position: relative;
}
.ol-wrap {
  display: flex;
  width: 100%;
  min-height: 560px;
  height: calc(100vh - 128px);
  position: relative;
}
.ol-host {
  flex: 1;
  min-width: 0;
  height: 100%;
  background: #0d1117;
}
.ol-host :deep(.ol-zoom) {
  top: 52px;
  left: 12px;
}
.edit-bar {
  position: absolute;
  z-index: 5;
  top: 10px;
  left: 12px;
  display: flex;
  gap: 6px;
  flex-wrap: wrap;
  max-width: calc(100% - 300px);
}
.alert-dock {
  position: absolute;
  z-index: 6;
  top: 10px;
  right: 272px;
}
.hint-inline {
  color: #8b949e;
  font-size: 12px;
}
.edit-panel {
  width: 260px;
  flex: none;
  padding: 12px;
  overflow: auto;
  background: #161b22;
  border-left: 1px solid rgba(255, 255, 255, 0.08);
  color: #c9d1d9;
}
.hint {
  margin: 0 0 12px;
  font-size: 12px;
  line-height: 1.5;
  color: #8b949e;
}
.cesium-wrap {
  display: flex;
  width: 100%;
  min-height: 560px;
  height: calc(100vh - 128px);
  background: #0d1117;
  overflow: hidden;
}
.cesium-wrap.dual-shell {
  display: grid;
  grid-template-columns: 220px minmax(0, 1fr) minmax(0, 1fr);
  grid-template-rows: minmax(0, 1fr);
  overflow: hidden;
}
.cesium-wrap.dual-shell.has-prop {
  grid-template-columns: 220px minmax(0, 1fr) minmax(0, 1fr) 240px;
}
.tool-pop {
  display: flex;
  flex-direction: column;
  align-items: stretch;
  gap: 8px;
}
.globe-bottom {
  position: absolute;
  z-index: 12;
  left: 12px;
  right: 12px;
  bottom: 32px;
  display: flex;
  align-items: flex-end;
  gap: 8px;
  pointer-events: none;
}
.globe-bottom > * {
  pointer-events: auto;
}
.replay-bar {
  flex: 1;
  min-width: 0;
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 4px 8px;
  background: rgba(13, 17, 23, 0.88);
  border: 1px solid rgba(255, 255, 255, 0.14);
}
.replay-bar-slider {
  flex: 1;
  min-width: 80px;
  margin: 0 4px;
}
.flight-more {
  margin-top: 8px;
}
.flight-more summary {
  cursor: pointer;
  color: #e6edf3;
  font-size: 12px;
  font-weight: 600;
}
.dual-left,
.dual-right {
  display: flex;
  flex-direction: column;
  min-height: 0;
  background: #161b22;
  color: #c9d1d9;
}
.dual-left {
  border-right: 1px solid rgba(255, 255, 255, 0.08);
}
.dual-right {
  border-left: 1px solid rgba(255, 255, 255, 0.08);
}
.dual-left-head,
.dual-right-head {
  flex: none;
  padding: 10px 12px;
  border-bottom: 1px solid rgba(255, 255, 255, 0.08);
}
.dual-left-title-row,
.dual-right-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 8px;
  font-size: 12px;
  font-weight: 600;
}
.dual-right-head {
  margin-bottom: 0;
}
.dual-left-tabs,
.dual-prop-tabs {
  display: flex;
  margin-top: 8px;
  border: 1px solid rgba(255, 255, 255, 0.1);
}
.dual-left-tabs button,
.dual-prop-tabs button {
  flex: 1;
  padding: 5px 0;
  border: 0;
  background: #0d1117;
  color: #8b949e;
  font-size: 11px;
  cursor: pointer;
}
.dual-left-tabs button + button,
.dual-prop-tabs button + button {
  border-left: 1px solid rgba(255, 255, 255, 0.1);
}
.dual-left-tabs button.active,
.dual-prop-tabs button.active {
  background: rgba(0, 212, 255, 0.12);
  color: #00d4ff;
  font-weight: 600;
}
.dual-left-body,
.dual-right-body {
  flex: 1;
  min-height: 0;
  overflow: auto;
  padding: 8px 10px 12px;
}
.dual-section-label {
  margin: 4px 0 8px;
  font-size: 10px;
  letter-spacing: 0.4px;
  text-transform: uppercase;
  color: #8b949e;
}
.dual-tree {
  background: transparent;
  color: #c9d1d9;
  --el-tree-node-hover-bg-color: rgba(0, 212, 255, 0.08);
  --el-fill-color-blank: transparent;
}
.dual-tree :deep(.el-tree-node__content) {
  height: 30px;
  border-radius: 4px;
}
.dual-tree :deep(.el-tree-node.is-current > .el-tree-node__content) {
  background: rgba(0, 212, 255, 0.14);
  color: #00d4ff;
}
.dual-tree :deep(.el-tree-node__label) {
  font-size: 12px;
}
.dual-meta-row {
  display: flex;
  justify-content: space-between;
  gap: 8px;
  padding: 8px 0;
  border-bottom: 1px solid rgba(255, 255, 255, 0.06);
  font-size: 12px;
}
.dual-meta-row span {
  color: #8b949e;
}
.dual-meta-row b {
  font-weight: 500;
  color: #e6edf3;
  text-align: right;
}
.dual-pane-wrap {
  min-width: 0;
  display: flex;
  flex-direction: column;
  position: relative;
  border-right: 1px solid rgba(255, 255, 255, 0.08);
}
.cesium-wrap:not(.dual-shell) .dual-pane-wrap,
.cesium-wrap:not(.dual-shell) .cesium-pane {
  flex: 1;
}
.dual-pane {
  flex: 1;
  min-width: 0;
  height: 100%;
}
.dual-sync-bar {
  position: absolute;
  z-index: 5;
  top: 10px;
  left: 12px;
  max-width: calc(100% - 24px);
}
.cesium-pane {
  min-width: 0;
  min-height: 0;
  position: relative;
  height: 100%;
  overflow: hidden;
}
.photo-card {
  position: absolute;
  z-index: 13;
  top: 12px;
  right: 12px;
  width: 240px;
  padding: 8px;
  background: rgba(13, 17, 23, 0.92);
  border: 1px solid rgba(255, 255, 255, 0.14);
  border-radius: 4px;
  color: #e6edf3;
}
.photo-card header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 8px;
  margin-bottom: 6px;
  font-size: 12px;
}
.photo-card header button {
  border: 0;
  background: transparent;
  color: #8b949e;
  cursor: pointer;
}
.photo-card img {
  display: block;
  width: 100%;
  max-height: 140px;
  object-fit: cover;
  background: #010409;
}
.photo-card dl {
  margin: 6px 0 0;
}
.photo-card dl div {
  display: flex;
  justify-content: space-between;
  gap: 8px;
  font-size: 12px;
  line-height: 1.6;
}
.photo-card dt {
  color: #8b949e;
}
.photo-card dd {
  margin: 0;
}
/* 磁测剖面断面图卡片 */
.profile-card {
  position: absolute;
  z-index: 13;
  top: 12px;
  right: 12px;
  width: 560px;
  max-width: calc(100% - 24px);
  padding: 8px 10px;
  background: rgba(13, 17, 23, 0.92);
  border: 1px solid rgba(255, 255, 255, 0.14);
  border-radius: 4px;
  color: #e6edf3;
}
.profile-card header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 8px;
  font-size: 12px;
}
.profile-card header button {
  border: 0;
  background: transparent;
  color: #8b949e;
  cursor: pointer;
}
.profile-card .hint {
  margin: 4px 0 6px;
  color: #8b949e;
  font-size: 11px;
}
.profile-card .muted-tip {
  color: #7d8590;
}
.profile-card .warn-tip {
  color: #e3b341;
  border-left: 2px solid #e3b341;
  padding-left: 6px;
}
.profile-card .stats-tip {
  color: #79c0ff;
}
.profile-view-row {
  display: flex;
  align-items: center;
  gap: 10px;
  margin: 2px 0 6px;
  font-size: 11px;
}
.profile-view-row .seg,
.profile-view-row .exp {
  display: inline-flex;
  gap: 2px;
  border: 1px solid rgba(255, 255, 255, 0.16);
  border-radius: 4px;
  padding: 1px;
}
.profile-view-row button {
  border: 0;
  background: transparent;
  color: #8b949e;
  font-size: 11px;
  padding: 2px 8px;
  border-radius: 3px;
  cursor: pointer;
}
.profile-view-row button.on {
  background: rgba(56, 139, 253, 0.35);
  color: #fff;
}
.profile-view-row .detrend {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  color: #8b949e;
  cursor: pointer;
  user-select: none;
}
.profile-view-row .exp {
  margin-left: auto;
  border-style: dashed;
}
.profile-canvas {
  display: block;
  width: 100%;
  height: 220px;
}
.profile-actions {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-top: 6px;
}
.profile-actions button {
  border: 1px solid rgba(126, 224, 255, 0.45);
  background: rgba(0, 212, 255, 0.12);
  color: #7ee0ff;
  border-radius: 3px;
  padding: 3px 8px;
  font-size: 11px;
  cursor: pointer;
}
.profile-actions button:disabled {
  border-color: rgba(255, 255, 255, 0.12);
  background: transparent;
  color: #6e7681;
  cursor: not-allowed;
}
.profile-actions .hint {
  margin: 0;
}
.flight-hud-overlay {
  position: absolute;
  z-index: 12;
  top: 12px;
  left: 12px;
  max-height: calc(100% - 24px);
  overflow: auto;
  pointer-events: none;
}
.flight-meta-block {
  display: flex;
  flex-direction: column;
  gap: 4px;
  margin: 8px 0;
}
.flight-meta.muted {
  color: var(--hud-muted, #6b8299);
  font-size: 11px;
}
.flight-dock {
  width: 312px;
  flex: none;
  min-height: 0;
  max-height: calc(100vh - 120px);
  overflow: auto;
  padding: 14px 14px 18px;
  background: #161b22;
  border: 1px solid rgba(255, 255, 255, 0.12);
  color: #c9d1d9;
}
.flight-title {
  margin-bottom: 10px;
  font-size: 15px;
  font-weight: 600;
  color: #e6edf3;
}
.flight-locate {
  width: 100%;
  margin-bottom: 12px;
}
.flight-switch {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
  font-size: 12px;
}
.flight-play {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 4px;
}
.flight-speed {
  width: 82px;
  margin-left: auto;
}
.replay-events {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin: 4px 0 6px;
}
.replay-event-chip {
  padding: 2px 8px;
  border: 1px solid var(--el-border-color);
  border-radius: 999px;
  background: var(--el-fill-color-light);
  font-size: 11px;
  color: var(--el-text-color-regular);
  cursor: pointer;
}
.replay-event-chip.passed {
  border-color: var(--el-color-primary);
  background: var(--el-color-primary-light-9);
  color: var(--el-color-primary);
}
.flight-open {
  width: 100%;
  margin: 8px 0 4px;
}
.flight-label {
  margin: 12px 0 6px;
  font-size: 12px;
  font-weight: 600;
  color: #e6edf3;
}
.flight-meta {
  margin: 8px 0 0;
  font-size: 12px;
  color: #8b949e;
}
.flight-modes {
  display: grid;
  grid-template-columns: 1fr 1fr;
  width: 100%;
}
.flight-modes :deep(.el-radio-button) {
  width: 100%;
}
.flight-modes :deep(.el-radio-button__inner) {
  width: 100%;
  padding: 7px 0;
}
.flight-slider {
  display: grid;
  grid-template-columns: 64px 1fr;
  align-items: center;
  gap: 6px;
  font-size: 12px;
  color: #8b949e;
}
.flight-slider :deep(.el-slider) {
  margin-right: 6px;
}
.flight-fov {
  margin-top: 4px;
  padding: 6px 8px;
  text-align: right;
  font-size: 12px;
  color: #e6edf3;
  background: rgba(210, 153, 34, 0.14);
}
.flight-fov b {
  color: #d29922;
  font-size: 14px;
}
.flight-toggles {
  display: flex;
  flex-direction: column;
  gap: 2px;
  margin: 6px 0;
}
.flight-dock :deep(.el-form-item) {
  margin-bottom: 8px;
}
.flight-dock :deep(.el-form-item__label) {
  color: #8b949e;
}
@media (max-width: 1280px) {
  .cesium-wrap.dual-shell,
  .cesium-wrap.dual-shell.has-prop {
    grid-template-columns: 180px minmax(0, 1fr) minmax(0, 1fr);
  }
  .cesium-wrap.dual-shell.has-prop {
    grid-template-columns: 180px minmax(0, 1fr) minmax(0, 1fr) 200px;
  }
}
</style>
