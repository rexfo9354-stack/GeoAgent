<script setup lang="ts">
import { computed, nextTick, onMounted, onUnmounted, ref, watch } from 'vue';
import { useRouter } from 'vue-router';
import Map from 'ol/Map';
import View from 'ol/View';
import VectorLayer from 'ol/layer/Vector';
import VectorSource from 'ol/source/Vector';
import Feature from 'ol/Feature';
import LineString from 'ol/geom/LineString';
import Point from 'ol/geom/Point';
import { fromLonLat } from 'ol/proj';
import CircleStyle from 'ol/style/Circle';
import { Fill, Stroke, Style, Text } from 'ol/style';
import 'ol/ol.css';
import CesiumGlobe from '@/components/CesiumGlobe.vue';
import type { GlobeSpatial } from '@/components/CesiumGlobe.vue';
import { createEsriBaseLayer, createMagWmsLayer } from '@/config/gis-basemap';

export type GisSceneItem = {
  id: number;
  title: string;
  code?: string;
  status?: string;
  statusLabel: string;
  statusTag?: 'primary' | 'success' | 'info' | 'warning' | 'danger';
  typeLabel: string;
  heightLayer?: string | null;
  route?: string | null;
  /** 终端等点位；与航线二选一或同时存在 */
  point?: { lon: number; lat: number } | null;
  meta?: string;
  color?: string;
  /** 已关联的飞行任务，用于跳到 GIS 双屏 */
  missionId?: number | null;
  /** 打开 GIS 时附带的查询，例如实时监控里的终端 SN */
  gisQuery?: Record<string, string> | null;
};

const props = withDefaults(
  defineProps<{
    items: GisSceneItem[];
    selectedId: number | null;
    title?: string;
    emptyText?: string;
    /** 计数后面的量词，航线页用「条航线」，终端页用「台有定位的终端」 */
    locateLabel?: string;
    /** 卡片里高度层那一格的名称 */
    metricLabel?: string;
    /** 右上角跳进 GIS 的按钮文案 */
    fullLabel?: string;
  }>(),
  {
    title: '任务场景',
    emptyText: '点左侧记录，或点地图上的航线，二维和三维会一起飞到该条记录。',
    locateLabel: '条航线',
    metricLabel: '高度层',
    fullLabel: '在 GIS 双屏中预览'
  }
);

const emit = defineEmits<{
  select: [id: number];
}>();

const router = useRouter();
const olEl = ref<HTMLDivElement | null>(null);
const cesiumRef = ref<InstanceType<typeof CesiumGlobe> | null>(null);
const routeSource = new VectorSource();
let map: Map | null = null;

const STATUS_COLOR: Record<string, string> = {
  EXECUTING: '#3fb950',
  PAUSED: '#d29922',
  PENDING_REVIEW: '#d29922',
  APPROVED: '#58a6ff',
  PUBLISHED: '#58a6ff',
  DISPATCHED: '#79c0ff',
  ACKED: '#79c0ff',
  COMPLETED: '#8b949e',
  FAILED: '#f85149',
  REJECTED: '#f85149',
  CANCELLED: '#6e7681',
  DRAFT: '#8b949e',
  VALIDATED: '#3fb950',
  INVALID: '#f85149',
  SUBMITTED: '#58a6ff',
  CONVERTED: '#3fb950'
};

function parseRoute(raw?: string | null): number[][] | null {
  if (!raw) return null;
  try {
    const parsed = JSON.parse(raw) as {
      type?: string;
      coordinates?: number[][];
      geometry?: { type?: string; coordinates?: number[][] };
    };
    const coords =
      parsed?.type === 'LineString'
        ? parsed.coordinates
        : parsed?.geometry?.type === 'LineString'
          ? parsed.geometry.coordinates
          : undefined;
    if (!Array.isArray(coords) || coords.length < 2) return null;
    const ring = coords.filter((c) => Array.isArray(c) && c.length >= 2 && Number.isFinite(c[0]) && Number.isFinite(c[1]));
    return ring.length >= 2 ? ring : null;
  } catch {
    return null;
  }
}

function parsePoint(raw?: { lon: number; lat: number } | null) {
  if (!raw) return null;
  const lon = Number(raw.lon);
  const lat = Number(raw.lat);
  if (!Number.isFinite(lon) || !Number.isFinite(lat)) return null;
  if (Math.abs(lon) > 180 || Math.abs(lat) > 90) return null;
  if (Math.abs(lon) < 1e-6 && Math.abs(lat) < 1e-6) return null;
  return { lon, lat };
}

function heightOf(row: GisSceneItem) {
  const n = Number(String(row.heightLayer ?? '').replace(/[^\d.]/g, ''));
  return Number.isFinite(n) && n > 2 ? n : 100;
}

function statusColor(status?: string) {
  return STATUS_COLOR[status || ''] || '#8b949e';
}

const selected = computed(() => props.items.find((m) => m.id === props.selectedId) ?? null);

const locatedCount = computed(
  () => props.items.filter((m) => parseRoute(m.route) || parsePoint(m.point)).length
);

function itemColor(row: GisSceneItem, on: boolean) {
  if (on) return '#00d4ff';
  return row.color || statusColor(row.status);
}

const globeRoutes = computed<GlobeSpatial[]>(() => {
  const out: GlobeSpatial[] = [];
  for (const row of props.items) {
    const coords = parseRoute(row.route);
    const point = parsePoint(row.point);
    if (!coords && !point) continue;
    const h = heightOf(row);
    const on = row.id === props.selectedId;
    out.push({
      id: row.id,
      name: `${coords ? row.code || row.title || row.id : row.title || row.id} · ${row.statusLabel}`,
      objType: coords ? 'mission_route' : 'device_fix',
      geometry: coords
        ? { type: 'LineString', coordinates: coords }
        : { type: 'Point', coordinates: [point!.lon, point!.lat] },
      altitudeMin: coords ? h : 60,
      altitudeMax: coords ? h : 60,
      color: itemColor(row, on),
      emphasis: on
    });
  }
  return out;
});

function styleFor(row: GisSceneItem, on: boolean, kind: 'line' | 'point') {
  const color = itemColor(row, on);
  const label = kind === 'point' ? String(row.title || row.code || row.id) : String(row.code || row.title || row.id);
  if (kind === 'point') {
    return new Style({
      image: new CircleStyle({
        radius: on ? 9 : 7,
        fill: new Fill({ color }),
        stroke: new Stroke({ color: '#e6f7ff', width: on ? 2 : 1.5 })
      }),
      text: new Text({
        text: label,
        offsetY: -16,
        font: '12px sans-serif',
        fill: new Fill({ color: '#e6edf3' }),
        stroke: new Stroke({ color: '#0d1117', width: 3 })
      })
    });
  }
  return new Style({
    stroke: new Stroke({ color, width: on ? 5 : 2.5 }),
    text: new Text({
      text: label,
      font: '12px sans-serif',
      fill: new Fill({ color: '#e6edf3' }),
      stroke: new Stroke({ color: '#0d1117', width: 3 }),
      placement: 'line',
      overflow: true
    })
  });
}

function redraw() {
  routeSource.clear();
  for (const row of props.items) {
    const on = row.id === props.selectedId;
    const coords = parseRoute(row.route);
    if (coords) {
      const feature = new Feature({
        geometry: new LineString(coords.map((c) => fromLonLat([Number(c[0]), Number(c[1])])))
      });
      feature.set('missionId', row.id);
      feature.setStyle(styleFor(row, on, 'line'));
      routeSource.addFeature(feature);
    }
    const point = parsePoint(row.point);
    if (point) {
      const feature = new Feature({ geometry: new Point(fromLonLat([point.lon, point.lat])) });
      feature.set('missionId', row.id);
      feature.setStyle(styleFor(row, on, 'point'));
      routeSource.addFeature(feature);
    }
  }
}

function focusSelected() {
  const row = selected.value;
  const coords = row ? parseRoute(row.route) : null;
  const point = row ? parsePoint(row.point) : null;
  if (map) {
    if (point && !coords) {
      map.getView().animate({ center: fromLonLat([point.lon, point.lat]), zoom: 15, duration: 350 });
    } else {
      const feature = routeSource.getFeatures().find((f) => Number(f.get('missionId')) === props.selectedId);
      const extent = feature?.getGeometry()?.getExtent() ?? (routeSource.getFeatures().length ? routeSource.getExtent() : null);
      if (extent && Number.isFinite(extent[0])) {
        map.getView().fit(extent, { padding: [32, 32, 32, 32], maxZoom: 15, duration: 350 });
      }
    }
  }
  if (point && !coords && cesiumRef.value) {
    cesiumRef.value.flyTo(point.lon, point.lat, 1400);
  } else if (coords && cesiumRef.value) {
    const mid = coords[Math.floor((coords.length - 1) / 2)];
    const h = row ? heightOf(row) : 100;
    cesiumRef.value.flyTo(Number(mid[0]), Number(mid[1]), Math.max(900, h * 14));
  }
}

function onOlClick(pixel: number[]) {
  if (!map) return;
  const feature = map.forEachFeatureAtPixel(pixel, (f) => f, { hitTolerance: 8 });
  const id = Number(feature?.get('missionId'));
  if (Number.isFinite(id) && id > 0) emit('select', id);
}

const canOpenGis = computed(() => {
  const row = selected.value;
  if (!row) return false;
  if (row.gisQuery && Object.keys(row.gisQuery).length > 0) return true;
  return row.missionId != null;
});

function openFull() {
  const query = selected.value?.gisQuery;
  if (query && Object.keys(query).length > 0) {
    void router.push({ path: '/pp/gis-map', query });
    return;
  }
  const missionId = selected.value?.missionId;
  if (missionId == null) return;
  void router.push({ path: '/pp/gis-map', query: { missionId: String(missionId) } });
}

watch(
  () =>
    [
      props.selectedId,
      props.items
        .map((m) => `${m.id}:${m.status}:${m.route ?? ''}:${m.point?.lon ?? ''},${m.point?.lat ?? ''}:${m.color ?? ''}:${m.meta ?? ''}`)
        .join('|')
    ] as const,
  async () => {
    redraw();
    await nextTick();
    focusSelected();
  }
);

onMounted(async () => {
  await nextTick();
  if (!olEl.value) return;
  map = new Map({
    target: olEl.value,
    layers: [
      createEsriBaseLayer(),
      createMagWmsLayer(true),
      new VectorLayer({ source: routeSource, zIndex: 8 })
    ],
    view: new View({
      center: fromLonLat([121.47, 31.23]),
      zoom: 10,
      minZoom: 3,
      maxZoom: 18
    })
  });
  map.on('singleclick', (evt) => onOlClick(evt.pixel));
  map.on('pointermove', (evt) => {
    if (!map) return;
    const hit = map.hasFeatureAtPixel(evt.pixel, { hitTolerance: 8 });
    const target = map.getTargetElement();
    if (target instanceof HTMLElement) target.style.cursor = hit ? 'pointer' : '';
  });
  redraw();
  await nextTick();
  requestAnimationFrame(() => {
    map?.updateSize();
    cesiumRef.value?.resize();
    focusSelected();
  });
});

onUnmounted(() => {
  map?.setTarget(undefined);
  map?.dispose();
  map = null;
});
</script>

<template>
  <section class="task-gis">
    <header class="task-gis-head">
      <div>
        <div class="task-gis-title">{{ title }}</div>
        <div class="task-gis-sub">本页 {{ locatedCount }} {{ locateLabel }}叠在二维业务图层和三维场景上</div>
      </div>
      <el-button size="small" type="primary" :disabled="!canOpenGis" @click="openFull">{{ fullLabel }}</el-button>
    </header>
    <div class="task-gis-body">
      <div class="pane">
        <div class="pane-label">二维</div>
        <div ref="olEl" class="pane-host" />
      </div>
      <div class="pane">
        <div class="pane-label">三维</div>
        <CesiumGlobe
          ref="cesiumRef"
          class="pane-host"
          :active="true"
          :show-tool-bar="false"
          :spatial="globeRoutes"
          @focus-region="emit('select', $event)"
        />
      </div>
    </div>
    <div v-if="selected" class="task-card">
      <div class="task-card-main">
        <b>{{ selected.title || '未命名' }}</b>
        <span>{{ selected.code || '—' }}</span>
        <el-tag size="small" :type="selected.statusTag || 'info'" effect="light">{{ selected.statusLabel }}</el-tag>
        <span>{{ selected.typeLabel }}</span>
        <span>{{ metricLabel }} {{ selected.heightLayer || '—' }}</span>
        <span v-if="selected.meta">{{ selected.meta }}</span>
      </div>
      <div class="task-card-actions">
        <slot name="actions" :item="selected" />
      </div>
    </div>
    <p v-else class="task-gis-empty">{{ emptyText }}</p>
  </section>
</template>

<style scoped>
.task-gis {
  display: flex;
  flex-direction: column;
  min-width: 0;
  min-height: 0;
  height: 100%;
  background: #0d1117;
  border: 1px solid rgba(255, 255, 255, 0.08);
  color: #c9d1d9;
}
.task-gis-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding: 10px 12px;
  border-bottom: 1px solid rgba(255, 255, 255, 0.08);
}
.task-gis-title {
  font-size: 14px;
  font-weight: 600;
  color: #e6edf3;
}
.task-gis-sub {
  margin-top: 2px;
  font-size: 12px;
  color: #8b949e;
}
.task-gis-body {
  flex: 1;
  min-height: 0;
  display: grid;
  grid-template-rows: minmax(0, 1fr) minmax(0, 1fr);
}
.pane {
  position: relative;
  min-height: 0;
  border-bottom: 1px solid rgba(255, 255, 255, 0.08);
}
.pane-label {
  position: absolute;
  z-index: 4;
  top: 8px;
  left: 8px;
  padding: 2px 8px;
  font-size: 12px;
  color: #e6edf3;
  background: rgba(13, 17, 23, 0.78);
  border: 1px solid rgba(255, 255, 255, 0.12);
}
.pane-host {
  width: 100%;
  height: 100%;
  min-height: 220px;
}
.task-card {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding: 8px 12px;
  border-top: 1px solid rgba(255, 255, 255, 0.08);
  background: #161b22;
}
.task-card-main {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  min-width: 0;
  font-size: 12px;
  color: #8b949e;
}
.task-card-main b {
  color: #e6edf3;
  font-size: 13px;
}
.task-card-actions {
  display: flex;
  flex: none;
  gap: 6px;
}
.task-gis-empty {
  margin: 0;
  padding: 8px 12px;
  font-size: 12px;
  color: #8b949e;
  border-top: 1px solid rgba(255, 255, 255, 0.08);
}
</style>
