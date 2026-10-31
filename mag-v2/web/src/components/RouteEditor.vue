<script setup lang="ts">
/**
 * 航线编辑器：航点增删、拖动、逐点高度、里程/时长估算、KML/GeoJSON/CSV 导入导出。
 * 航点为 WGS84（lon/lat/alt），保存时写回 LineString（第三位保留高度）。
 */
import { computed, nextTick, onMounted, onUnmounted, ref } from 'vue';
import { ElMessage } from 'element-plus';
import Map from 'ol/Map';
import View from 'ol/View';
import VectorLayer from 'ol/layer/Vector';
import VectorSource from 'ol/source/Vector';
import Feature from 'ol/Feature';
import type { FeatureLike } from 'ol/Feature';
import Point from 'ol/geom/Point';
import LineString from 'ol/geom/LineString';
import Modify from 'ol/interaction/Modify';
import { fromLonLat, toLonLat } from 'ol/proj';
import { Circle as CircleStyle, Fill, Stroke, Style, Text } from 'ol/style';
import 'ol/ol.css';
import { createEsriBaseLayer, createMagWmsLayer } from '@/config/gis-basemap';

export type Waypoint = { lon: number; lat: number; alt: number };

const props = withDefaults(
  defineProps<{
    initialRoute?: string | null;
    heightLayer?: string | null;
    speedMs?: number | null;
    /** 保存按钮文案 */
    saveLabel?: string;
    /** 保存中（由父级持有的异步状态） */
    saving?: boolean;
  }>(),
  { initialRoute: null, heightLayer: '100m', speedMs: 8, saveLabel: '保存航线', saving: false }
);

const emit = defineEmits<{
  save: [payload: { routeJson: string; waypoints: number }];
  cancel: [];
}>();

const mapEl = ref<HTMLDivElement | null>(null);
const fileInput = ref<HTMLInputElement | null>(null);
const points = ref<Waypoint[]>([]);
const selected = ref<number | null>(null);
const addMode = ref(false);
const dirty = ref(false);
const batchAlt = ref<number>(defaultAlt());

const routeSource = new VectorSource();
const pointSource = new VectorSource();
let map: Map | null = null;
let modify: Modify | null = null;

function defaultAlt() {
  const n = Number(String(props.heightLayer ?? '').replace(/[^\d.]/g, ''));
  return Number.isFinite(n) && n > 0 ? n : 100;
}

function round6(n: number) {
  return Math.round(n * 1e6) / 1e6;
}

/* ---------------- 初始化 ---------------- */

function parseInitial() {
  if (!props.initialRoute) return [];
  try {
    const parsed = JSON.parse(props.initialRoute) as {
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
    if (!Array.isArray(coords)) return [];
    const alt = defaultAlt();
    return coords
      .filter((c) => Array.isArray(c) && c.length >= 2 && Number.isFinite(c[0]) && Number.isFinite(c[1]))
      .map((c) => ({
        lon: round6(Number(c[0])),
        lat: round6(Number(c[1])),
        alt: Number.isFinite(Number(c[2])) ? Number(c[2]) : alt
      }));
  } catch {
    return [];
  }
}

function pointStyle(feature: FeatureLike) {
  const seq = Number(feature.get('seq'));
  const on = seq === selected.value;
  return new Style({
    image: new CircleStyle({
      radius: on ? 9 : 6,
      fill: new Fill({ color: on ? '#00d4ff' : '#d29922' }),
      stroke: new Stroke({ color: '#e6f7ff', width: on ? 2 : 1 })
    }),
    text: new Text({
      text: `P${seq + 1}`,
      offsetY: -16,
      font: '11px sans-serif',
      fill: new Fill({ color: '#e6edf3' }),
      backgroundFill: new Fill({ color: 'rgba(13,17,23,0.8)' }),
      padding: [1, 4, 1, 4]
    })
  });
}

function render() {
  pointSource.clear();
  routeSource.clear();
  const list = points.value;
  if (list.length >= 2) {
    routeSource.addFeature(
      new Feature({
        geometry: new LineString(list.map((p) => fromLonLat([p.lon, p.lat])))
      })
    );
  }
  list.forEach((p, i) => {
    const f = new Feature({ geometry: new Point(fromLonLat([p.lon, p.lat])) });
    f.set('seq', i);
    f.set('alt', p.alt);
    pointSource.addFeature(f);
  });
}

function ensureMap() {
  if (map || !mapEl.value) return;
  map = new Map({
    target: mapEl.value,
    layers: [
      createEsriBaseLayer(),
      createMagWmsLayer(false),
      new VectorLayer({
        source: routeSource,
        zIndex: 6,
        style: new Style({ stroke: new Stroke({ color: '#d29922', width: 3 }) })
      }),
      new VectorLayer({ source: pointSource, zIndex: 8, style: pointStyle })
    ],
    view: new View({ center: fromLonLat([121.47, 31.23]), zoom: 13, minZoom: 3, maxZoom: 20 })
  });
  modify = new Modify({ source: pointSource, pixelTolerance: 10 });
  modify.on('modifyend', (evt) => {
    const touched: number[] = [];
    evt.features.forEach((f) => {
      const seq = Number(f.get('seq'));
      const geom = f.getGeometry();
      if (!Number.isFinite(seq) || !(geom instanceof Point)) return;
      const [lon, lat] = toLonLat(geom.getCoordinates());
      if (!points.value[seq]) return;
      points.value[seq].lon = round6(lon);
      points.value[seq].lat = round6(lat);
      touched.push(seq);
    });
    if (touched.length) {
      dirty.value = true;
      // 线要素同步重建（点要素位置已由 Modify 更新）
      rebuildLine();
      if (selected.value != null && !touched.includes(selected.value)) {
        /* 保持原选中 */
      }
    }
  });
  map.addInteraction(modify);
  map.on('singleclick', (evt) => {
    if (addMode.value) {
      const [lon, lat] = toLonLat(evt.coordinate);
      points.value.push({ lon: round6(lon), lat: round6(lat), alt: batchAlt.value || defaultAlt() });
      selected.value = points.value.length - 1;
      dirty.value = true;
      render();
      return;
    }
    const hit = map?.forEachFeatureAtPixel(evt.pixel, (f) => f, {
      layerFilter: (l) => l.getSource() === pointSource,
      hitTolerance: 8
    });
    const seq = Number(hit?.get('seq'));
    selected.value = Number.isFinite(seq) ? seq : null;
    pointSource.changed();
  });
  map.on('pointermove', (evt) => {
    if (!map) return;
    const hit = map.hasFeatureAtPixel(evt.pixel, { hitTolerance: 8 });
    const target = map.getTargetElement();
    if (target instanceof HTMLElement) {
      target.style.cursor = addMode.value ? 'crosshair' : hit ? 'pointer' : '';
    }
  });
}

function rebuildLine() {
  routeSource.clear();
  const list = points.value;
  if (list.length >= 2) {
    routeSource.addFeature(
      new Feature({ geometry: new LineString(list.map((p) => fromLonLat([p.lon, p.lat]))) })
    );
  }
}

function fitRoute() {
  const extent = routeSource.getExtent();
  if (map && extent && Number.isFinite(extent[0])) {
    map.getView().fit(extent, { padding: [48, 48, 48, 48], maxZoom: 16, duration: 300 });
  }
}

/* ---------------- 编辑操作 ---------------- */

/** 与 el-table row-key="lon" 对齐的当前行标识 */
const currentRowKey = computed<number | undefined>(() => {
  if (selected.value == null) return undefined;
  return points.value[selected.value]?.lon;
});

function selectRow(index: number) {
  selected.value = index;
  pointSource.changed();
  const p = points.value[index];
  if (p && map) map.getView().animate({ center: fromLonLat([p.lon, p.lat]), duration: 250 });
}

function removeAt(index: number) {
  if (index < 0 || index >= points.value.length) return;
  points.value.splice(index, 1);
  selected.value = null;
  dirty.value = true;
  render();
}

function removeSelected() {
  if (selected.value == null) {
    ElMessage.info('先选中一个航点');
    return;
  }
  removeAt(selected.value);
}

function moveStep(index: number, delta: number) {
  const target = index + delta;
  if (target < 0 || target >= points.value.length) return;
  const list = points.value;
  const [item] = list.splice(index, 1);
  list.splice(target, 0, item);
  selected.value = target;
  dirty.value = true;
  render();
}

function applyBatchAlt() {
  const v = Number(batchAlt.value);
  if (!Number.isFinite(v) || v <= 0) return;
  for (const p of points.value) p.alt = v;
  dirty.value = true;
  render();
}

function setAlt(index: number, v: number | undefined) {
  const n = Number(v);
  if (!Number.isFinite(n) || n <= 0) return;
  points.value[index].alt = n;
  dirty.value = true;
}

function clearAll() {
  points.value = [];
  selected.value = null;
  dirty.value = true;
  render();
}

/* ---------------- 统计 ---------------- */

function meters(a: Waypoint, b: Waypoint) {
  const R = 6371000;
  const toRad = (d: number) => (d * Math.PI) / 180;
  const dLat = toRad(b.lat - a.lat);
  const dLon = toRad(b.lon - a.lon);
  const h =
    Math.sin(dLat / 2) ** 2 + Math.cos(toRad(a.lat)) * Math.cos(toRad(b.lat)) * Math.sin(dLon / 2) ** 2;
  return 2 * R * Math.asin(Math.min(1, Math.sqrt(h)));
}

const totalMeters = computed(() => {
  let sum = 0;
  for (let i = 1; i < points.value.length; i += 1) sum += meters(points.value[i - 1], points.value[i]);
  return sum;
});

const speed = computed(() => {
  const n = Number(props.speedMs);
  return Number.isFinite(n) && n > 0 ? n : 8;
});

const durationSec = computed(() => (speed.value > 0 ? totalMeters.value / speed.value : 0));

function fmtDuration(sec: number) {
  const s = Math.max(0, Math.round(sec));
  const h = Math.floor(s / 3600);
  const m = Math.floor((s % 3600) / 60);
  const r = s % 60;
  return h > 0 ? `${h}h ${m}m ${r}s` : `${m}m ${r}s`;
}

/* ---------------- 导入 / 导出 ---------------- */

function routeJson(): string {
  return JSON.stringify({
    type: 'LineString',
    coordinates: points.value.map((p) => [round6(p.lon), round6(p.lat), Math.round(p.alt * 10) / 10])
  });
}

function save() {
  if (points.value.length < 2) {
    ElMessage.warning('至少需要 2 个航点');
    return;
  }
  emit('save', { routeJson: routeJson(), waypoints: points.value.length });
}

function pickFile() {
  fileInput.value?.click();
}

function readText(file: File): Promise<string> {
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => resolve(String(reader.result ?? ''));
    reader.onerror = () => reject(new Error('文件读取失败'));
    reader.readAsText(file);
  });
}

async function onFile(evt: Event) {
  const input = evt.target as HTMLInputElement;
  const file = input.files?.[0];
  input.value = '';
  if (!file) return;
  try {
    const text = await readText(file);
    const name = file.name.toLowerCase();
    let parsed: Waypoint[] = [];
    if (name.endsWith('.kml')) parsed = parseKml(text);
    else if (name.endsWith('.csv') || name.endsWith('.txt')) parsed = parseCsv(text);
    else parsed = parseGeoJsonSafe(text) ?? parseCsv(text);
    if (!parsed.length) {
      ElMessage.error('未从文件中解析出有效航点');
      return;
    }
    points.value = parsed;
    selected.value = null;
    dirty.value = true;
    batchAlt.value = parsed[0]?.alt || defaultAlt();
    render();
    await nextTick();
    fitRoute();
    ElMessage.success(`已导入 ${parsed.length} 个航点`);
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '导入失败');
  }
}

function toWaypoint(lon: number, lat: number, alt: number, fallback: number): Waypoint | null {
  if (!Number.isFinite(lon) || !Number.isFinite(lat)) return null;
  if (Math.abs(lon) > 180 || Math.abs(lat) > 90) return null;
  return {
    lon: round6(lon),
    lat: round6(lat),
    alt: Number.isFinite(alt) && alt > 0 ? alt : fallback
  };
}

function parseGeoJsonSafe(text: string): Waypoint[] | null {
  let obj: unknown;
  try {
    obj = JSON.parse(text);
  } catch {
    return null;
  }
  const alt = defaultAlt();
  const out: Waypoint[] = [];
  const pushCoords = (coords: unknown) => {
    if (!Array.isArray(coords)) return;
    for (const c of coords) {
      if (!Array.isArray(c)) continue;
      const wp = toWaypoint(Number(c[0]), Number(c[1]), Number(c[2]), alt);
      if (wp) out.push(wp);
    }
  };
  const walk = (node: unknown) => {
    if (!node || typeof node !== 'object') return;
    const n = node as { type?: string; coordinates?: unknown; geometry?: unknown; features?: unknown[] };
    if (n.type === 'FeatureCollection' && Array.isArray(n.features)) {
      n.features.forEach(walk);
      return;
    }
    if (n.type === 'Feature') {
      walk(n.geometry);
      return;
    }
    if (n.type === 'LineString') {
      pushCoords(n.coordinates);
      return;
    }
    if (n.type === 'MultiLineString' && Array.isArray(n.coordinates)) {
      (n.coordinates as unknown[]).forEach(pushCoords);
    }
  };
  walk(obj);
  return out;
}

function parseKml(text: string): Waypoint[] {
  const alt = defaultAlt();
  const doc = new DOMParser().parseFromString(text, 'application/xml');
  const out: Waypoint[] = [];
  const nodes = doc.getElementsByTagName('coordinates');
  for (let i = 0; i < nodes.length; i += 1) {
    const raw = (nodes[i].textContent ?? '').trim();
    if (!raw) continue;
    for (const token of raw.split(/\s+/)) {
      const parts = token.split(',').map((p) => Number(p));
      const wp = toWaypoint(parts[0], parts[1], parts[2], alt);
      if (wp) out.push(wp);
    }
  }
  return out;
}

function parseCsv(text: string): Waypoint[] {
  const alt = defaultAlt();
  const out: Waypoint[] = [];
  for (const line of text.split(/\r?\n/)) {
    const trimmed = line.trim();
    if (!trimmed || trimmed.startsWith('#')) continue;
    const parts = trimmed.split(/[,;\t]/).map((p) => p.trim());
    const lon = Number(parts[0]);
    const lat = Number(parts[1]);
    if (!Number.isFinite(lon) || !Number.isFinite(lat)) continue; // 跳过表头
    const wp = toWaypoint(lon, lat, Number(parts[2]), alt);
    if (wp) out.push(wp);
  }
  return out;
}

function download(name: string, content: string, mime: string) {
  const blob = new Blob([content], { type: mime });
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = name;
  a.click();
  window.setTimeout(() => URL.revokeObjectURL(url), 1000);
}

function stamp() {
  const d = new Date();
  const p = (n: number) => String(n).padStart(2, '0');
  return `${d.getFullYear()}${p(d.getMonth() + 1)}${p(d.getDate())}-${p(d.getHours())}${p(d.getMinutes())}`;
}

function exportGeoJson() {
  const geo = {
    type: 'Feature',
    properties: { waypoints: points.value.length, totalMeters: Math.round(totalMeters.value) },
    geometry: JSON.parse(routeJson())
  };
  download(`route-${stamp()}.geojson`, JSON.stringify(geo, null, 2), 'application/geo+json');
}

function exportKml() {
  const coords = points.value.map((p) => `${p.lon},${p.lat},${p.alt.toFixed(1)}`).join(' ');
  const kml = `<?xml version="1.0" encoding="UTF-8"?>
<kml xmlns="http://www.opengis.net/kml/2.2">
  <Document>
    <name>mag-stack route</name>
    <Placemark>
      <name>route</name>
      <LineString>
        <tessellate>1</tessellate>
        <altitudeMode>absolute</altitudeMode>
        <coordinates>${coords}</coordinates>
      </LineString>
    </Placemark>
  </Document>
</kml>`;
  download(`route-${stamp()}.kml`, kml, 'application/vnd.google-earth.kml+xml');
}

function exportCsv() {
  const rows = ['lon,lat,alt', ...points.value.map((p) => `${p.lon},${p.lat},${p.alt.toFixed(1)}`)];
  download(`route-${stamp()}.csv`, rows.join('\n'), 'text/csv');
}

/* ---------------- 生命周期 ---------------- */

onMounted(async () => {
  points.value = parseInitial();
  batchAlt.value = points.value[0]?.alt || defaultAlt();
  await nextTick();
  ensureMap();
  render();
  await nextTick();
  requestAnimationFrame(() => {
    map?.updateSize();
    fitRoute();
  });
});

onUnmounted(() => {
  map?.setTarget(undefined);
  map?.dispose();
  map = null;
  modify = null;
});
</script>

<template>
  <div class="route-editor">
    <div class="re-map-wrap">
      <div ref="mapEl" class="re-map" />
      <div class="re-tools">
        <el-button size="small" :type="addMode ? 'primary' : 'default'" @click="addMode = !addMode">
          {{ addMode ? '点击地图加点中' : '加点' }}
        </el-button>
        <el-button size="small" :disabled="selected == null" @click="removeSelected">删除选中</el-button>
        <el-button size="small" :disabled="!points.length" @click="fitRoute">缩放到航线</el-button>
        <span class="re-hint">拖动黄色圆点可直接改坐标</span>
      </div>
    </div>

    <aside class="re-side">
      <div class="re-stats">
        <div class="re-stat">
          <span>航点</span>
          <b>{{ points.length }}</b>
        </div>
        <div class="re-stat">
          <span>里程</span>
          <b>{{ (totalMeters / 1000).toFixed(3) }} km</b>
        </div>
        <div class="re-stat">
          <span>预计时长</span>
          <b>{{ fmtDuration(durationSec) }}</b>
        </div>
        <div class="re-stat">
          <span>巡航速度</span>
          <b>{{ speed.toFixed(1) }} m/s</b>
        </div>
      </div>

      <div class="re-batch">
        <el-input-number v-model="batchAlt" :min="5" :max="5000" :step="10" size="small" />
        <el-button size="small" @click="applyBatchAlt">批量高度</el-button>
        <span class="re-unit">m</span>
      </div>

      <div class="re-list">
        <el-table
          :data="points"
          size="small"
          height="100%"
          highlight-current-row
          :current-row-key="currentRowKey"
          row-key="lon"
          @row-click="(row: Waypoint) => selectRow(points.indexOf(row))"
        >
          <el-table-column label="#" width="46">
            <template #default="{ $index }">P{{ $index + 1 }}</template>
          </el-table-column>
          <el-table-column label="经度" min-width="88">
            <template #default="{ row }">{{ row.lon.toFixed(6) }}</template>
          </el-table-column>
          <el-table-column label="纬度" min-width="88">
            <template #default="{ row }">{{ row.lat.toFixed(6) }}</template>
          </el-table-column>
          <el-table-column label="高度" width="92">
            <template #default="{ row, $index }">
              <el-input-number
                :model-value="row.alt"
                :min="5"
                :max="5000"
                :step="5"
                size="small"
                controls-position="right"
                style="width: 100%"
                @update:model-value="(v: number | undefined) => setAlt($index, v)"
              />
            </template>
          </el-table-column>
          <el-table-column label="操作" width="72">
            <template #default="{ $index }">
              <el-button link size="small" :disabled="$index === 0" @click.stop="moveStep($index, -1)">↑</el-button>
              <el-button link size="small" :disabled="$index === points.length - 1" @click.stop="moveStep($index, 1)">↓</el-button>
              <el-button link size="small" type="danger" @click.stop="removeAt($index)">×</el-button>
            </template>
          </el-table-column>
          <template #empty>暂无航点，点「加点」后在地图上点击。</template>
        </el-table>
      </div>

      <div class="re-io">
        <input ref="fileInput" type="file" accept=".kml,.geojson,.json,.csv,.txt" hidden @change="onFile" />
        <el-button size="small" @click="pickFile">导入 KML/GeoJSON/CSV</el-button>
        <el-button size="small" :disabled="points.length < 2" @click="exportGeoJson">GeoJSON</el-button>
        <el-button size="small" :disabled="points.length < 1" @click="exportKml">KML</el-button>
        <el-button size="small" :disabled="points.length < 1" @click="exportCsv">CSV</el-button>
        <el-button size="small" type="danger" plain :disabled="!points.length" @click="clearAll">清空</el-button>
      </div>

      <div class="re-footer">
        <span v-if="dirty" class="re-dirty">未保存</span>
        <el-button size="small" @click="emit('cancel')">取消</el-button>
        <el-button size="small" type="primary" :disabled="points.length < 2" :loading="saving" @click="save">{{ saveLabel }}</el-button>
      </div>
    </aside>
  </div>
</template>

<style scoped>
.route-editor {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 420px;
  gap: 8px;
  height: 62vh;
  min-height: 420px;
}
.re-map-wrap {
  position: relative;
  min-width: 0;
  border: 1px solid rgba(255, 255, 255, 0.1);
  background: #0d1117;
}
.re-map {
  width: 100%;
  height: 100%;
}
.re-tools {
  position: absolute;
  z-index: 4;
  top: 8px;
  left: 8px;
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 5px 8px;
  border: 1px solid rgba(255, 255, 255, 0.1);
  border-radius: 4px;
  background: rgba(13, 17, 23, 0.86);
}
.re-hint {
  font-size: 11px;
  color: #8b949e;
}
.re-side {
  display: flex;
  flex-direction: column;
  min-height: 0;
  gap: 8px;
  padding: 10px;
  border: 1px solid rgba(255, 255, 255, 0.1);
  background: #161b22;
  color: #c9d1d9;
}
.re-stats {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 6px;
}
.re-stat {
  display: flex;
  flex-direction: column;
  gap: 2px;
  padding: 6px 8px;
  border: 1px solid rgba(255, 255, 255, 0.08);
  border-radius: 3px;
  background: rgba(255, 255, 255, 0.02);
  font-size: 11px;
  color: #8b949e;
}
.re-stat b {
  font-family: var(--hud-mono, monospace);
  font-size: 13px;
  color: #e6edf3;
}
.re-batch {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 12px;
}
.re-unit {
  color: #8b949e;
  font-size: 11px;
}
.re-list {
  flex: 1;
  min-height: 0;
}
.re-list :deep(.el-table) {
  --el-table-border-color: rgba(255, 255, 255, 0.08);
  --el-table-tr-bg-color: transparent;
  --el-table-header-bg-color: #0d1117;
  --el-table-bg-color: transparent;
  --el-table-text-color: #c9d1d9;
  --el-table-header-text-color: #8b949e;
  --el-table-row-hover-bg-color: rgba(0, 212, 255, 0.06);
}
.re-io {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}
.re-footer {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 8px;
  padding-top: 6px;
  border-top: 1px solid rgba(255, 255, 255, 0.08);
}
.re-dirty {
  margin-right: auto;
  font-size: 11px;
  color: #d29922;
}
</style>
