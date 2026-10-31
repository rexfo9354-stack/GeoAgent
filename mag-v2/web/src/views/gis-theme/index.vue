<script setup lang="ts">
/**
 * GIS 专题图：轨迹回放 / 3D 地形·建筑 / 走廊高度层 / 禁飞冲突 / 覆盖热力。
 * 数据走 /mag；三维用 CesiumGlobe；WebGL 不可用时回放降级 2D OpenLayers。
 */
import { computed, nextTick, onMounted, onUnmounted, ref, watch } from 'vue';
import { ElMessage } from 'element-plus';
import Map from 'ol/Map';
import View from 'ol/View';
import VectorLayer from 'ol/layer/Vector';
import VectorSource from 'ol/source/Vector';
import Feature from 'ol/Feature';
import LineString from 'ol/geom/LineString';
import Point from 'ol/geom/Point';
import { fromLonLat } from 'ol/proj';
import { Circle as CircleStyle, Fill, Stroke, Style } from 'ol/style';
import 'ol/ol.css';
import PageHead from '@/components/PageHead.vue';
import CesiumGlobe from '@/components/CesiumGlobe.vue';
import ReplayTrackChart from '@/components/ReplayTrackChart.vue';
import type { GlobeSpatial } from '@/components/CesiumGlobe.vue';
import { createEsriBaseLayer } from '@/config/gis-basemap';
import { useReplayPlayback } from '@/composables/useReplayPlayback';
import { fetchSpatialExport } from '@/api/mag/gis';
import { fetchReplayMeta, fetchReplayNav } from '@/api/mag/replay';
import { listMissions } from '@/api/mag/mission';
import { listCoverage } from '@/api/mag/mapprod';
import { geomagGrid, geomagPoint } from '@/api/mag/model';
import type { MagCoverageCell, MagMission, MagNavPoint, MagReplayMeta } from '@/api/mag/types';
import {
  checkRouteNfzConflict,
  polygonOuterRing,
  RESTRICT_OBJ_TYPES,
  type ConflictResult
} from '@/utils/gisConflict';
import { toastErr } from '@/utils/admin';

type ThemeKey = 'scene' | 'replay' | 'terrain' | 'corridor' | 'conflict' | 'coverage' | 'igrf';

const THEMES: { key: ThemeKey; label: string; desc: string }[] = [
  { key: 'scene', label: '多场景总览', desc: '多区域 · 多业务 · 多场景 · 三维' },
  { key: 'replay', label: '轨迹回放', desc: '任务遥测航迹 · 2D/3D · 时间轴' },
  { key: 'terrain', label: '3D 地形 / 建筑', desc: 'World Terrain · 白膜 OSM Buildings' },
  { key: 'corridor', label: '走廊与高度层', desc: '管廊宽带 · 高度挤出' },
  { key: 'conflict', label: '禁飞冲突', desc: '航迹 vs 管制区检测' },
  { key: 'coverage', label: '覆盖热力', desc: '磁图覆盖网格着色' },
  { key: 'igrf', label: 'IGRF 参考场', desc: 'ppigrf 网格 · GeoJSON 上球' }
];

const SCENE_REGIONS: { id: number; name: string; lon: number; lat: number; height: number }[] = [
  { id: 1, name: '华东试验场', lon: 121.47, lat: 31.23, height: 12000 },
  { id: 2, name: '西北管廊区', lon: 121.55, lat: 31.21, height: 15000 },
  { id: 3, name: '演示项目', lon: 121.47, lat: 31.23, height: 12000 },
  { id: 4, name: '西南山区试验场', lon: 103.96, lat: 29.85, height: 25000 },
  { id: 5, name: '华北平原试验场', lon: 116.56, lat: 39.55, height: 25000 },
  { id: 6, name: '华南海岸试验场', lon: 113.56, lat: 22.25, height: 25000 }
];

const BUSINESS_META: Record<string, { label: string; color: string }> = {
  mapping: { label: '常规建图', color: '#58a6ff' },
  recheck: { label: '增量复测', color: '#3fb950' },
  calibration: { label: '磁标定', color: '#a371f7' },
  corridor: { label: '管廊巡检', color: '#39c5cf' },
  gnss_denied: { label: 'GNSS 拒止', color: '#d29922' },
  mag_noise: { label: '磁干扰', color: '#f778ba' },
  obstacle: { label: '建筑白膜', color: '#e6edf3' },
  safety: { label: '禁飞/安全', color: '#f85149' }
};

const MISSION_BIZ: Record<string, string> = {
  mapping: 'mapping',
  recheck: 'recheck',
  calibration: 'calibration',
  gnss_denied_nav: 'gnss_denied'
};

const SCENARIO_META: Record<string, string> = {
  normal: '常规',
  mountain: '山区',
  high_mag_noise: '强磁干扰',
  coastal: '海岸',
  gnss_denied: '拒止'
};

const theme = ref<ThemeKey>('scene');
const sceneRegion = ref<number | 'all'>('all');
const sceneBiz = ref<string>('all');
const sceneScenario = ref<string>('all');
const sceneTracks = ref<GlobeSpatial[]>([]);
const mapMode = ref<'3d' | '2d'>('3d');
const webglOk = ref(true);
const loading = ref(false);

const missions = ref<MagMission[]>([]);
const missionId = ref<number | undefined>();
const meta = ref<MagReplayMeta | null>(null);
const replayPoints = ref<MagNavPoint[]>([]);
/** 回放播放器：倍速 0.5–8x / 暂停续播 / 逐帧 / 事件标记 */
const playback = useReplayPlayback({
  points: replayPoints,
  events: computed(() => meta.value?.events)
});
const {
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

const spatialAll = ref<GlobeSpatial[]>([]);
const coverageCells = ref<MagCoverageCell[]>([]);
const conflict = ref<ConflictResult | null>(null);
const igrfSpatial = ref<GlobeSpatial[]>([]);
const igrfStats = ref<{ min?: number; max?: number; mean?: number; cellCount?: number } | null>(null);
const igrfPointHint = ref('');
const igrfForm = ref({
  west: 121.35,
  south: 31.15,
  east: 121.55,
  north: 31.35,
  altM: 100,
  stepDeg: 0.05,
  field: 'fNt' as string
});

const cesiumRef = ref<{
  flyTo: (lon: number, lat: number, height?: number) => void;
  resize: () => void;
  setTerrainEnabled: (on: boolean) => Promise<boolean>;
  toggleTerrain: () => Promise<void>;
  setBuildingWhite: (on: boolean) => Promise<boolean>;
  toggleBuildingWhite: () => Promise<void>;
  setBuildingOpacity: (pct: number) => void;
  terrainOn: { value: boolean };
  terrainBusy: { value: boolean };
  terrainHint: { value: string };
  buildingOn: { value: boolean };
  buildingBusy: { value: boolean };
  buildingHint: { value: string };
  buildingOpacityPct: { value: number };
} | null>(null);

const olEl = ref<HTMLDivElement | null>(null);
let olMap: Map | null = null;
let olTrack: VectorSource | null = null;

const buildingOpacity = ref(75);
const terrainActive = ref(false);
const buildingActive = ref(false);
const sceneHint = ref('');

const stats = computed(() => [
  { label: '专题', value: THEMES.find((t) => t.key === theme.value)?.label || '—' },
  { label: '视图', value: mapMode.value === '3d' ? '三维' : '二维' },
  { label: '航迹点', value: replayPoints.value.length },
  {
    label: '空间对象',
    value: theme.value === 'scene' ? sceneSpatial.value.length : spatialAll.value.length
  }
]);

async function ensureSceneTerrain() {
  // 航迹高度为地面高程 + 离地高度，需要地形才能贴地显示
  if (terrainActive.value || mapMode.value !== '3d') return;
  await cesiumRef.value?.setTerrainEnabled(true);
  syncSceneFlags();
}

function flyToScene() {
  if (sceneRegion.value === 'all') {
    cesiumRef.value?.flyTo(105, 33, 4500000);
    return;
  }
  const r = SCENE_REGIONS.find((x) => x.id === sceneRegion.value);
  if (r) cesiumRef.value?.flyTo(r.lon, r.lat, r.height);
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

function parseAttrsObj(raw: unknown): Record<string, unknown> {
  if (raw == null || raw === '') return {};
  try {
    const obj = typeof raw === 'string' ? JSON.parse(raw) : raw;
    return obj && typeof obj === 'object' ? (obj as Record<string, unknown>) : {};
  } catch {
    return {};
  }
}

function toSpatialList(body: { features?: unknown[] } | undefined): GlobeSpatial[] {
  const out: GlobeSpatial[] = [];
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
    const g = geometry as { type: string; coordinates: unknown };
    const attrs = parseAttrsObj(properties.attrs);
    out.push({
      id: Number(properties.id),
      name: String(properties.name || ''),
      objType: String(properties.objType || ''),
      geometry: g,
      altitudeMin: Number(properties.altitudeMin ?? 0),
      altitudeMax: Number(properties.altitudeMax ?? 80),
      widthM: parseAttrsWidth(properties.attrs),
      projectId: Number(properties.projectId),
      business: String(attrs.business || ''),
      scenario: String(attrs.scenario || '')
    });
  }
  return out;
}

function sigmaColor(cell: MagCoverageCell): string {
  if (cell.covered === false) return '#484f58';
  const s = Number(cell.sigmaNt);
  if (!Number.isFinite(s)) return '#3fb950';
  if (s <= 5) return '#238636';
  if (s <= 15) return '#3fb950';
  if (s <= 30) return '#d29922';
  return '#f85149';
}

const coverageSpatial = computed<GlobeSpatial[]>(() =>
  coverageCells.value
    .filter(
      (c) =>
        Number.isFinite(Number(c.lonMin)) &&
        Number.isFinite(Number(c.lonMax)) &&
        Number.isFinite(Number(c.latMin)) &&
        Number.isFinite(Number(c.latMax))
    )
    .map((c) => {
      const lon0 = Number(c.lonMin);
      const lon1 = Number(c.lonMax);
      const lat0 = Number(c.latMin);
      const lat1 = Number(c.latMax);
      return {
        id: c.id,
        name: `cov-${c.cellX},${c.cellY}`,
        objType: 'coverage_cell',
        color: sigmaColor(c),
        altitudeMin: 0,
        altitudeMax: 40,
        geometry: {
          type: 'Polygon',
          coordinates: [
            [
              [lon0, lat0],
              [lon1, lat0],
              [lon1, lat1],
              [lon0, lat1],
              [lon0, lat0]
            ]
          ]
        }
      } satisfies GlobeSpatial;
    })
);

const sceneAll = computed<GlobeSpatial[]>(() => [...spatialAll.value, ...sceneTracks.value]);

const sceneSpatial = computed<GlobeSpatial[]>(() =>
  sceneAll.value
    .filter((o) => sceneRegion.value === 'all' || o.projectId === sceneRegion.value)
    .filter((o) => sceneBiz.value === 'all' || (o.business || 'other') === sceneBiz.value)
    .filter((o) => sceneScenario.value === 'all' || o.scenario === sceneScenario.value)
    .map((o) => ({ ...o, color: BUSINESS_META[o.business || '']?.color ?? '#8b949e' }))
);

const sceneRegionOptions = computed(() =>
  SCENE_REGIONS.map((r) => ({
    ...r,
    count: sceneAll.value.filter((o) => o.projectId === r.id).length
  })).filter((r) => r.count > 0)
);

const sceneBizOptions = computed(() => {
  const counts: Record<string, number> = {};
  for (const o of sceneAll.value) {
    if (sceneRegion.value !== 'all' && o.projectId !== sceneRegion.value) continue;
    if (sceneScenario.value !== 'all' && o.scenario !== sceneScenario.value) continue;
    const key = o.business || 'other';
    counts[key] = (counts[key] || 0) + 1;
  }
  return Object.entries(counts).map(([key, count]) => ({
    key,
    count,
    label: BUSINESS_META[key]?.label || '其他',
    color: BUSINESS_META[key]?.color || '#8b949e'
  }));
});

const sceneScenarioOptions = computed(() => [
  ...new Set(spatialAll.value.map((o) => o.scenario).filter((s): s is string => !!s))
]);

function igrfColor(value: number, min: number, max: number): string {
  if (!Number.isFinite(value) || max <= min) return '#58a6ff';
  const t = Math.max(0, Math.min(1, (value - min) / (max - min)));
  if (t < 0.33) return '#238636';
  if (t < 0.66) return '#d29922';
  return '#f85149';
}

const displaySpatial = computed<GlobeSpatial[]>(() => {
  if (theme.value === 'scene') return sceneSpatial.value;
  if (theme.value === 'coverage') return coverageSpatial.value;
  if (theme.value === 'igrf') return igrfSpatial.value;
  if (theme.value === 'corridor') {
    return spatialAll.value.filter(
      (o) =>
        o.objType === 'airway_corridor' ||
        o.objType === 'operation_route' ||
        o.objType === 'flight_level' ||
        (Number(o.widthM) || 0) > 0
    );
  }
  if (theme.value === 'conflict') {
    return spatialAll.value.filter((o) => RESTRICT_OBJ_TYPES.includes(o.objType as (typeof RESTRICT_OBJ_TYPES)[number]));
  }
  if (theme.value === 'terrain') {
    return spatialAll.value.filter(
      (o) => o.geometry?.type === 'Polygon' && o.objType !== 'safety_boundary'
    );
  }
  return spatialAll.value.filter(
    (o) => o.objType === 'operation_route' || o.objType === 'airway_corridor' || RESTRICT_OBJ_TYPES.includes(o.objType as (typeof RESTRICT_OBJ_TYPES)[number])
  );
});

const showReplayOnGlobe = computed(() => theme.value === 'replay' || theme.value === 'conflict');

function detectWebgl(): boolean {
  try {
    const canvas = document.createElement('canvas');
    return !!(canvas.getContext('webgl') || canvas.getContext('experimental-webgl'));
  } catch {
    return false;
  }
}

function seekEvent(pos: number) {
  seekProgress(pos);
}

async function loadMissions() {
  try {
    const res = await listMissions({ pageNum: 1, pageSize: 50 });
    missions.value = res.data?.rows ?? [];
    if (missionId.value == null && missions.value[0]?.id != null) {
      missionId.value = missions.value[0].id;
    }
  } catch (e) {
    toastErr(e, '任务列表加载失败');
  }
}

async function loadReplay() {
  if (!missionId.value) {
    ElMessage.warning('请先选择任务');
    return;
  }
  loading.value = true;
  try {
    const [m, n] = await Promise.all([
      fetchReplayMeta({ missionId: missionId.value }),
      fetchReplayNav({ missionId: missionId.value })
    ]);
    meta.value = m.data ?? null;
    replayPoints.value = n.data?.navResults ?? [];
    replayIndex.value = 0;
    if (!replayPoints.value.length) ElMessage.info('该任务暂无航迹点');
    else {
      const p0 = replayPoints.value[0];
      const lon = Number(p0.lon);
      const lat = Number(p0.lat);
      if (Number.isFinite(lon) && Number.isFinite(lat)) {
        nextTick(() => cesiumRef.value?.flyTo(lon, lat, 8000));
      }
    }
    syncOlTrack();
    runConflictCheck();
  } catch (e) {
    toastErr(e, '回放加载失败');
    replayPoints.value = [];
  } finally {
    loading.value = false;
  }
}

async function loadSpatial() {
  loading.value = true;
  try {
    const res = await fetchSpatialExport();
    spatialAll.value = toSpatialList(res.data as { features?: unknown[] } | undefined);
  } catch (e) {
    toastErr(e, '空间对象加载失败');
  } finally {
    loading.value = false;
  }
}

function projectScenario(projectId: number): string {
  return spatialAll.value.find((o) => o.projectId === projectId && o.scenario)?.scenario || '';
}

async function loadSceneTracks() {
  if (!missions.value.length) await loadMissions();
  const list = missions.value.filter((m) => m.projectId != null);
  const results = await Promise.all(
    list.map(async (m) => {
      try {
        const res = await fetchReplayNav({ missionId: m.id });
        return { m, pts: res.data?.navResults ?? [] };
      } catch {
        return null;
      }
    })
  );
  const tracks: GlobeSpatial[] = [];
  for (const row of results) {
    if (!row) continue;
    const coords: number[][] = [];
    const alts: number[] = [];
    for (const p of row.pts) {
      const lon = Number(p.lon);
      const lat = Number(p.lat);
      if (!Number.isFinite(lon) || !Number.isFinite(lat)) continue;
      coords.push([lon, lat]);
      alts.push(Number(p.altitude ?? 80));
    }
    if (coords.length < 2) continue;
    const business = MISSION_BIZ[row.m.missionType || ''] || 'mapping';
    const projectId = Number(row.m.projectId);
    const avgAlt = alts.reduce((a, b) => a + b, 0) / alts.length;
    tracks.push({
      id: row.m.id,
      name: row.m.name || row.m.code || String(row.m.id),
      objType: 'mission_track',
      geometry: { type: 'LineString', coordinates: coords },
      altitudeMin: avgAlt,
      altitudeMax: avgAlt,
      projectId,
      business,
      scenario: projectScenario(projectId),
      color: BUSINESS_META[business]?.color,
      emphasis: true
    });
  }
  sceneTracks.value = tracks;
}

async function loadCoverage() {
  loading.value = true;
  try {
    const res = await listCoverage({ pageNum: 1, pageSize: 500 });
    coverageCells.value = res.data?.rows ?? [];
    if (!coverageCells.value.length) ElMessage.info('暂无覆盖网格数据');
  } catch (e) {
    toastErr(e, '覆盖数据加载失败');
  } finally {
    loading.value = false;
  }
}

function runConflictCheck() {
  const zones = spatialAll.value
    .filter((o) => RESTRICT_OBJ_TYPES.includes(o.objType as (typeof RESTRICT_OBJ_TYPES)[number]))
    .map((o) => {
      const ring = polygonOuterRing(o.geometry);
      if (!ring) return null;
      return { id: o.id, name: o.name, objType: o.objType, ring };
    })
    .filter(Boolean) as Array<{ id?: number; name?: string; objType?: string; ring: number[][] }>;

  let route = replayPoints.value
    .map((p) => [Number(p.lon), Number(p.lat)] as [number, number])
    .filter(([lon, lat]) => Number.isFinite(lon) && Number.isFinite(lat));

  if (!route.length) {
    const lines = spatialAll.value.filter((o) => o.objType === 'operation_route' || o.objType === 'airway_corridor');
    const fromLines: Array<[number, number]> = [];
    for (const line of lines) {
      if (line.geometry?.type !== 'LineString' || !Array.isArray(line.geometry.coordinates)) continue;
      for (const c of line.geometry.coordinates as number[][]) {
        if (Array.isArray(c) && c.length >= 2) fromLines.push([Number(c[0]), Number(c[1])]);
      }
    }
    route = fromLines.filter(([lon, lat]) => Number.isFinite(lon) && Number.isFinite(lat));
  }

  conflict.value = checkRouteNfzConflict(route, zones);
  if (theme.value === 'conflict') {
    if (conflict.value.hasConflict) ElMessage.warning(conflict.value.message);
    else ElMessage.success(conflict.value.message);
  }
}

async function onTheme(key: ThemeKey) {
  theme.value = key;
  stopPlay();
  if (key === 'scene') {
    await loadSpatial();
    await loadSceneTracks();
    if (webglOk.value) mapMode.value = '3d';
    nextTick(() => {
      flyToScene();
      void ensureSceneTerrain();
    });
  }
  if (key === 'replay' || key === 'conflict') {
    if (!missions.value.length) await loadMissions();
    if (replayPoints.value.length === 0 && missionId.value) await loadReplay();
  }
  if (key === 'corridor' || key === 'conflict' || key === 'terrain') {
    if (!spatialAll.value.length) await loadSpatial();
  }
  if (key === 'conflict') {
    if (!spatialAll.value.length) await loadSpatial();
    runConflictCheck();
  }
  if (key === 'coverage') await loadCoverage();
  if (key === 'igrf') {
    if (igrfSpatial.value.length === 0) await loadIgrfGrid();
    nextTick(() => {
      cesiumRef.value?.flyTo(
        (igrfForm.value.west + igrfForm.value.east) / 2,
        (igrfForm.value.south + igrfForm.value.north) / 2,
        28000
      );
    });
  }
  nextTick(() => {
    cesiumRef.value?.resize();
    olMap?.updateSize();
  });
}

async function loadIgrfGrid() {
  loading.value = true;
  igrfPointHint.value = '';
  try {
    const r = await geomagGrid({
      west: igrfForm.value.west,
      south: igrfForm.value.south,
      east: igrfForm.value.east,
      north: igrfForm.value.north,
      altM: igrfForm.value.altM,
      stepDeg: igrfForm.value.stepDeg,
      format: 'geojson',
      field: igrfForm.value.field
    });
    const envelope = (r.data || {}) as Record<string, unknown>;
    if (envelope.ok === false) {
      const err = envelope.error as { message?: string } | undefined;
      throw new Error(err?.message || 'IGRF 网格失败');
    }
    const data = (envelope.data || envelope) as {
      stats?: { min?: number; max?: number; mean?: number };
      cellCount?: number;
      geojson?: { features?: Array<{ geometry?: { coordinates?: number[] }; properties?: Record<string, unknown> }> };
    };
    igrfStats.value = {
      min: data.stats?.min,
      max: data.stats?.max,
      mean: data.stats?.mean,
      cellCount: data.cellCount
    };
    const min = Number(data.stats?.min ?? 0);
    const max = Number(data.stats?.max ?? 1);
    const features = data.geojson?.features ?? [];
    igrfSpatial.value = features
      .map((f, i) => {
        const coords = f.geometry?.coordinates;
        if (!Array.isArray(coords) || coords.length < 2) return null;
        const lon = Number(coords[0]);
        const lat = Number(coords[1]);
        const alt = Number(coords[2] ?? igrfForm.value.altM);
        const value = Number(f.properties?.value ?? f.properties?.[igrfForm.value.field] ?? NaN);
        if (!Number.isFinite(lon) || !Number.isFinite(lat)) return null;
        return {
          id: i + 1,
          name: `${igrfForm.value.field}=${Number.isFinite(value) ? value.toFixed(1) : '?'}`,
          objType: 'coverage_cell',
          color: igrfColor(value, min, max),
          altitudeMin: Math.max(0, alt - 20),
          altitudeMax: alt + 40,
          geometry: {
            type: 'Polygon',
            coordinates: [
              [
                [lon - igrfForm.value.stepDeg / 2, lat - igrfForm.value.stepDeg / 2],
                [lon + igrfForm.value.stepDeg / 2, lat - igrfForm.value.stepDeg / 2],
                [lon + igrfForm.value.stepDeg / 2, lat + igrfForm.value.stepDeg / 2],
                [lon - igrfForm.value.stepDeg / 2, lat + igrfForm.value.stepDeg / 2],
                [lon - igrfForm.value.stepDeg / 2, lat - igrfForm.value.stepDeg / 2]
              ]
            ]
          }
        } satisfies GlobeSpatial;
      })
      .filter(Boolean) as GlobeSpatial[];
    if (!igrfSpatial.value.length) ElMessage.info('网格为空，检查 bbox/step 或算法服务');
  } catch (e) {
    toastErr(e, 'IGRF 网格加载失败');
    igrfSpatial.value = [];
  } finally {
    loading.value = false;
  }
}

async function probeIgrfCenter() {
  const lon = (igrfForm.value.west + igrfForm.value.east) / 2;
  const lat = (igrfForm.value.south + igrfForm.value.north) / 2;
  try {
    const r = await geomagPoint({ lon, lat, altM: igrfForm.value.altM });
    const envelope = (r.data || {}) as Record<string, unknown>;
    const data = (envelope.data || envelope) as Record<string, unknown>;
    if (envelope.ok === false) {
      const err = envelope.error as { message?: string } | undefined;
      throw new Error(err?.message || '点查失败');
    }
    igrfPointHint.value = `中心点 F=${Number(data.fNt).toFixed(1)} nT · D=${Number(data.declDeg).toFixed(2)}° · I=${Number(data.inclDeg).toFixed(2)}°`;
  } catch (e) {
    toastErr(e, 'IGRF 点查失败');
  }
}

function syncSceneFlags() {
  const g = cesiumRef.value;
  if (!g) return;
  const tOn = g.terrainOn as unknown;
  const bOn = g.buildingOn as unknown;
  terrainActive.value = typeof tOn === 'boolean' ? tOn : !!(tOn as { value?: boolean })?.value;
  buildingActive.value = typeof bOn === 'boolean' ? bOn : !!(bOn as { value?: boolean })?.value;
  const th = g.terrainHint as unknown;
  const bh = g.buildingHint as unknown;
  const tHint = typeof th === 'string' ? th : String((th as { value?: string })?.value || '');
  const bHint = typeof bh === 'string' ? bh : String((bh as { value?: string })?.value || '');
  sceneHint.value = tHint || bHint;
}

async function toggleTerrain() {
  await cesiumRef.value?.toggleTerrain();
  syncSceneFlags();
}

async function toggleBuilding() {
  await cesiumRef.value?.toggleBuildingWhite();
  syncSceneFlags();
}

function onOpacity(v: number | number[]) {
  const pct = Array.isArray(v) ? Number(v[0]) : Number(v);
  buildingOpacity.value = pct;
  cesiumRef.value?.setBuildingOpacity(pct);
}

function ensureOl() {
  if (!olEl.value || olMap) return;
  olTrack = new VectorSource();
  olMap = new Map({
    target: olEl.value,
    layers: [
      createEsriBaseLayer(),
      new VectorLayer({
        source: olTrack,
        style: (f) => {
          const kind = f.get('kind');
          if (kind === 'cur') {
            return new Style({
              image: new CircleStyle({
                radius: 7,
                fill: new Fill({ color: '#f85149' }),
                stroke: new Stroke({ color: '#fff', width: 2 })
              })
            });
          }
          return new Style({
            stroke: new Stroke({
              color: kind === 'done' ? '#3fb950' : 'rgba(88,166,255,0.55)',
              width: kind === 'done' ? 4 : 2
            })
          });
        }
      })
    ],
    view: new View({ center: fromLonLat([121.47, 31.23]), zoom: 11 })
  });
  syncOlTrack();
}

function syncOlTrack() {
  if (!olTrack) return;
  olTrack.clear();
  const pts = replayPoints.value.filter(
    (p) => Number.isFinite(Number(p.lon)) && Number.isFinite(Number(p.lat))
  );
  if (pts.length < 1) return;
  const idx = Math.max(0, Math.min(pts.length - 1, replayIndex.value));
  const toCoord = (p: MagNavPoint) => fromLonLat([Number(p.lon), Number(p.lat)]);
  const done = pts.slice(0, idx + 1).map(toCoord);
  const todo = pts.slice(idx).map(toCoord);
  if (done.length > 1) {
    olTrack.addFeature(new Feature({ geometry: new LineString(done), kind: 'done' }));
  }
  if (todo.length > 1) {
    olTrack.addFeature(new Feature({ geometry: new LineString(todo), kind: 'todo' }));
  }
  const cur = pts[idx];
  olTrack.addFeature(
    new Feature({
      geometry: new Point(toCoord(cur)),
      kind: 'cur'
    })
  );
  const view = olMap?.getView();
  if (view && done.length) {
    view.fit(new LineString(pts.map(toCoord)), { padding: [48, 48, 48, 48], maxZoom: 14, duration: 0 });
  }
}

watch(mapMode, (mode) => {
  nextTick(() => {
    if (mode === '2d') {
      ensureOl();
      olMap?.updateSize();
      syncOlTrack();
    } else {
      cesiumRef.value?.resize();
    }
  });
});

watch(replayIndex, () => {
  if (mapMode.value === '2d') syncOlTrack();
});

watch(sceneRegion, () => {
  if (theme.value === 'scene') flyToScene();
});

onMounted(async () => {
  webglOk.value = detectWebgl();
  if (!webglOk.value) {
    mapMode.value = '2d';
    ElMessage.warning('WebGL 不可用，已降级为二维回放');
  }
  await loadMissions();
  await loadSpatial();
  if (theme.value === 'scene') {
    await loadSceneTracks();
    window.setTimeout(() => void ensureSceneTerrain(), 2000);
  }
  if (missionId.value) await loadReplay();
  nextTick(() => {
    if (mapMode.value === '2d') ensureOl();
    else cesiumRef.value?.resize();
  });
});

onUnmounted(() => {
  stopPlay();
  olMap?.setTarget(undefined);
  olMap?.dispose();
  olMap = null;
  olTrack = null;
});
</script>

<template>
  <div class="admin-page gis-theme-page">
    <PageHead :stats="stats">
      <template #actions>
        <el-radio-group v-model="mapMode" size="small">
          <el-radio-button value="3d" :disabled="!webglOk">三维</el-radio-button>
          <el-radio-button value="2d">二维</el-radio-button>
        </el-radio-group>
        <el-button :loading="loading" @click="onTheme(theme)">刷新专题数据</el-button>
      </template>
    </PageHead>

    <div class="theme-shell">
      <aside class="theme-side">
        <div class="theme-tabs">
          <button
            v-for="t in THEMES"
            :key="t.key"
            type="button"
            class="theme-tab"
            :class="{ active: theme === t.key }"
            @click="onTheme(t.key)"
          >
            <strong>{{ t.label }}</strong>
            <span>{{ t.desc }}</span>
          </button>
        </div>

        <div v-if="theme === 'scene'" class="panel">
          <div class="panel-title">区域</div>
          <el-select v-model="sceneRegion" style="width: 100%">
            <el-option label="全部区域" value="all" />
            <el-option
              v-for="r in sceneRegionOptions"
              :key="r.id"
              :label="`${r.name}（${r.count}）`"
              :value="r.id"
            />
          </el-select>
          <div class="panel-title">业务</div>
          <div class="chips">
            <button
              type="button"
              class="chip"
              :class="{ active: sceneBiz === 'all' }"
              @click="sceneBiz = 'all'"
            >
              全部
            </button>
            <button
              v-for="b in sceneBizOptions"
              :key="b.key"
              type="button"
              class="chip"
              :class="{ active: sceneBiz === b.key }"
              @click="sceneBiz = sceneBiz === b.key ? 'all' : b.key"
            >
              <i :style="{ background: b.color }" />
              {{ b.label }} <em>{{ b.count }}</em>
            </button>
          </div>
          <div class="panel-title">场景</div>
          <el-select v-model="sceneScenario" style="width: 100%">
            <el-option label="全部场景" value="all" />
            <el-option
              v-for="s in sceneScenarioOptions"
              :key="s"
              :label="SCENARIO_META[s] || s"
              :value="s"
            />
          </el-select>
          <p class="hint">
            当前显示 {{ sceneSpatial.length }} 个对象（含任务航迹）。切换区域会飞到对应地区；二维视图只显示回放航迹，多场景请用三维。
          </p>
        </div>

        <div v-if="theme === 'replay' || theme === 'conflict'" class="panel">
          <div class="panel-title">任务回放</div>
          <el-select
            v-model="missionId"
            filterable
            clearable
            placeholder="选择飞行任务"
            style="width: 100%"
            @change="loadReplay"
          >
            <el-option
              v-for="m in missions"
              :key="m.id"
              :label="m.name || m.code || String(m.id)"
              :value="m.id"
            />
          </el-select>
          <div class="row">
            <el-button type="primary" size="small" :loading="loading" @click="loadReplay">加载航迹</el-button>
            <el-button
              size="small"
              :disabled="replayPoints.length < 2"
              @click="togglePlay"
            >
              {{ playing ? '暂停' : '播放' }}
            </el-button>
            <el-button size="small" :disabled="replayPoints.length < 2" @click="stepReplay(-1)">上一帧</el-button>
            <el-button size="small" :disabled="replayPoints.length < 2" @click="stepReplay(1)">下一帧</el-button>
          </div>
          <div class="row speed-row">
            <span class="hint">倍速</span>
            <el-radio-group v-model="replaySpeed" size="small">
              <el-radio-button v-for="s in replaySpeeds" :key="s" :value="s">{{ s }}x</el-radio-button>
            </el-radio-group>
          </div>
          <el-slider
            v-model="replayIndex"
            :min="0"
            :max="Math.max(0, replayPoints.length - 1)"
            :disabled="replayPoints.length < 1"
          />
          <ReplayTrackChart
            v-if="replayPoints.length"
            :points="replayPoints"
            :index="replayIndex"
            :events="replayEvents"
            @seek="seekReplayFrame"
          />
          <div class="hint">
            {{ replayPoints.length ? replayIndex + 1 : 0 }}/{{ replayPoints.length }} · /mag/replay/nav
          </div>
          <div v-if="replayEvents.length" class="events">
            <button
              v-for="(ev, i) in replayEvents"
              :key="i"
              type="button"
              class="event-chip"
              :class="[ev.type, { passed: replayIndex >= ev.index }]"
              :title="`跳转到第 ${ev.index + 1} 帧`"
              @click="seekEvent(ev.pos)"
            >
              {{ ev.label }}
            </button>
          </div>
          <p v-else class="hint">暂无事件标记（meta.events）</p>
        </div>

        <div v-if="theme === 'terrain'" class="panel">
          <div class="panel-title">三维场景</div>
          <div class="row">
            <el-button size="small" :disabled="mapMode !== '3d'" @click="toggleTerrain">
              {{ terrainActive ? '关闭地形' : '开启地形' }}
            </el-button>
            <el-button size="small" :disabled="mapMode !== '3d'" @click="toggleBuilding">
              {{ buildingActive ? '关闭白膜' : '开启白膜' }}
            </el-button>
          </div>
          <div class="row opacity">
            <span>白膜透明</span>
            <el-slider
              v-model="buildingOpacity"
              :min="10"
              :max="100"
              :disabled="mapMode !== '3d'"
              @change="onOpacity"
            />
          </div>
          <p class="hint">
            {{ sceneHint || 'Ion Token 可用时走 World Terrain；否则试 ArcGIS 高程。' }}
          </p>
        </div>

        <div v-if="theme === 'corridor'" class="panel">
          <div class="panel-title">走廊 / 高度层</div>
          <p class="hint">
            展示管廊、作业航线与高度层面。有 <code>attrs.width</code> 的线以走廊宽带挤出，面按
            altitudeMin/Max 挤出。
          </p>
          <el-button size="small" :loading="loading" @click="loadSpatial">刷新空间对象</el-button>
          <ul class="mini-list">
            <li v-for="o in displaySpatial.slice(0, 12)" :key="o.id">
              {{ o.name || o.objType }}
              <em v-if="o.widthM">{{ o.widthM }}m</em>
              <em v-else>{{ o.altitudeMin }}–{{ o.altitudeMax }}m</em>
            </li>
          </ul>
        </div>

        <div v-if="theme === 'conflict'" class="panel">
          <div class="panel-title">禁飞检测</div>
          <el-button type="warning" size="small" @click="runConflictCheck">重新检测</el-button>
          <p class="hint" :class="{ bad: conflict?.hasConflict, ok: conflict && !conflict.hasConflict }">
            {{ conflict?.message || '加载航迹或航线后可检测' }}
          </p>
          <ul v-if="conflict?.conflicts?.length" class="mini-list">
            <li v-for="(c, i) in conflict.conflicts" :key="i">
              {{ c.zone.name }} · 航点 #{{ c.waypoints.join(', #') }}
            </li>
          </ul>
        </div>

        <div v-if="theme === 'coverage'" class="panel">
          <div class="panel-title">覆盖热力</div>
          <el-button size="small" :loading="loading" @click="loadCoverage">刷新覆盖网格</el-button>
          <p class="hint">按 σ 着色：绿优 / 黄中 / 红差；未覆盖灰。数据源 /mag/coverage/list。</p>
          <div class="hint">网格 {{ coverageCells.length }} 格</div>
        </div>

        <div v-if="theme === 'igrf'" class="panel">
          <div class="panel-title">IGRF 参考场</div>
          <p class="hint">经 BFF → agent → mag-algo-ppigrf；模型场非实测。</p>
          <el-form label-width="64px" size="small">
            <el-form-item label="西">
              <el-input-number v-model="igrfForm.west" :step="0.05" controls-position="right" style="width: 100%" />
            </el-form-item>
            <el-form-item label="南">
              <el-input-number v-model="igrfForm.south" :step="0.05" controls-position="right" style="width: 100%" />
            </el-form-item>
            <el-form-item label="东">
              <el-input-number v-model="igrfForm.east" :step="0.05" controls-position="right" style="width: 100%" />
            </el-form-item>
            <el-form-item label="北">
              <el-input-number v-model="igrfForm.north" :step="0.05" controls-position="right" style="width: 100%" />
            </el-form-item>
            <el-form-item label="步长°">
              <el-input-number v-model="igrfForm.stepDeg" :min="0.02" :max="0.5" :step="0.01" controls-position="right" style="width: 100%" />
            </el-form-item>
            <el-form-item label="场">
              <el-select v-model="igrfForm.field" style="width: 100%">
                <el-option label="总场 F (nT)" value="fNt" />
                <el-option label="磁偏角 D" value="declDeg" />
                <el-option label="磁倾角 I" value="inclDeg" />
              </el-select>
            </el-form-item>
          </el-form>
          <div class="row">
            <el-button type="primary" size="small" :loading="loading" @click="loadIgrfGrid">加载网格</el-button>
            <el-button size="small" @click="probeIgrfCenter">中心点查</el-button>
          </div>
          <p v-if="igrfStats" class="hint">
            格数 {{ igrfStats.cellCount ?? igrfSpatial.length }} · min {{ igrfStats.min?.toFixed?.(1) }} · max
            {{ igrfStats.max?.toFixed?.(1) }} · mean {{ igrfStats.mean?.toFixed?.(1) }}
          </p>
          <p v-if="igrfPointHint" class="hint">{{ igrfPointHint }}</p>
        </div>
      </aside>

      <el-card shadow="never" body-style="padding:0" class="map-card" v-loading="loading">
        <div class="map-host">
          <CesiumGlobe
            v-show="mapMode === '3d'"
            ref="cesiumRef"
            :active="mapMode === '3d'"
            :show-tool-bar="theme === 'terrain' || theme === 'corridor' || theme === 'scene'"
            :replay-points="showReplayOnGlobe ? replayPoints : []"
            :replay-index="replayIndex"
            :spatial="displaySpatial"
          />
          <div v-show="mapMode === '2d'" ref="olEl" class="ol-host" />
          <div v-if="!webglOk && mapMode === '3d'" class="fallback-banner">WebGL 不可用，请切到二维</div>
        </div>
      </el-card>
    </div>
  </div>
</template>

<style scoped>
.gis-theme-page {
  display: flex;
  flex-direction: column;
  gap: 12px;
  min-height: calc(100vh - 120px);
}
.theme-shell {
  display: grid;
  grid-template-columns: 300px 1fr;
  gap: 12px;
  flex: 1;
  min-height: 0;
}
.theme-side {
  display: flex;
  flex-direction: column;
  gap: 10px;
  min-height: 0;
  overflow: auto;
}
.theme-tabs {
  display: flex;
  flex-direction: column;
  gap: 6px;
}
.theme-tab {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 2px;
  padding: 10px 12px;
  border: 1px solid var(--el-border-color);
  border-radius: 6px;
  background: var(--el-bg-color);
  cursor: pointer;
  text-align: left;
}
.theme-tab strong {
  font-size: 13px;
  color: var(--el-text-color-primary);
}
.theme-tab span {
  font-size: 11px;
  color: var(--el-text-color-secondary);
}
.theme-tab.active {
  border-color: var(--el-color-primary);
  background: color-mix(in srgb, var(--el-color-primary) 10%, transparent);
}
.panel {
  display: flex;
  flex-direction: column;
  gap: 8px;
  padding: 12px;
  border: 1px solid var(--el-border-color);
  border-radius: 6px;
  background: var(--el-bg-color);
}
.panel-title {
  font-size: 13px;
  font-weight: 600;
}
.row {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
}
.row.opacity {
  display: grid;
  grid-template-columns: 64px 1fr;
  align-items: center;
}
.hint {
  font-size: 12px;
  color: var(--el-text-color-secondary);
  line-height: 1.45;
  margin: 0;
}
.hint.ok {
  color: var(--el-color-success);
}
.hint.bad {
  color: var(--el-color-danger);
}
.events {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}
.chips {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}
.chip {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  border: 1px solid var(--el-border-color);
  background: var(--el-fill-color-light);
  border-radius: 999px;
  padding: 2px 9px;
  font-size: 12px;
  cursor: pointer;
  color: var(--el-text-color-regular);
}
.chip i {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  display: inline-block;
}
.chip em {
  font-style: normal;
  color: var(--el-text-color-secondary);
}
.chip.active {
  border-color: var(--el-color-primary);
  color: var(--el-color-primary);
}
.event-chip {
  border: 1px solid var(--el-border-color);
  background: var(--el-fill-color-light);
  border-radius: 999px;
  padding: 2px 8px;
  font-size: 11px;
  cursor: pointer;
}
.event-chip.warn {
  border-color: var(--el-color-warning);
  color: var(--el-color-warning-dark-2);
}
.event-chip.passed {
  background: var(--el-color-primary-light-9);
  border-color: var(--el-color-primary);
}
.speed-row {
  gap: 6px;
}
.mini-list {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 4px;
  font-size: 12px;
}
.mini-list em {
  margin-left: 6px;
  color: var(--el-text-color-secondary);
  font-style: normal;
}
.map-card {
  min-height: 560px;
  height: calc(100vh - 180px);
}
.map-card :deep(.el-card__body) {
  height: 100%;
}
.map-host {
  position: relative;
  width: 100%;
  height: 100%;
  min-height: 520px;
  background: #0d1117;
}
.ol-host {
  width: 100%;
  height: 100%;
}
.fallback-banner {
  position: absolute;
  left: 12px;
  bottom: 12px;
  z-index: 5;
  padding: 8px 12px;
  background: rgba(13, 17, 23, 0.88);
  border: 1px solid #f85149;
  color: #ffd7d5;
  font-size: 12px;
}
@media (max-width: 960px) {
  .theme-shell {
    grid-template-columns: 1fr;
  }
  .map-card {
    height: 60vh;
  }
}
</style>
