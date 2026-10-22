<script setup lang="ts">
import { computed, nextTick, onMounted, onUnmounted, ref, watch } from 'vue';
import { ElMessage, ElMessageBox } from 'element-plus';
import Map from 'ol/Map';
import View from 'ol/View';
import TileLayer from 'ol/layer/Tile';
import VectorLayer from 'ol/layer/Vector';
import XYZ from 'ol/source/XYZ';
import VectorSource from 'ol/source/Vector';
import GeoJSON from 'ol/format/GeoJSON';
import Feature from 'ol/Feature';
import Point from 'ol/geom/Point';
import { fromLonLat } from 'ol/proj';
import { Circle as CircleStyle, Fill, Stroke, Style, Text } from 'ol/style';
import Draw, { type DrawEvent } from 'ol/interaction/Draw';
import Modify from 'ol/interaction/Modify';
import type { FeatureLike } from 'ol/Feature';
import type { Geometry } from 'ol/geom';
import 'ol/ol.css';
import PageHead from '@/components/PageHead.vue';
import { createSpatial, deleteSpatial, fetchSpatialExport, updateSpatial, type SpatialSaveBody } from '@/api/mag/gis';
import { fetchMonitorPositions } from '@/api/mag/monitor';
import { useTelemetrySocket, useThrottledReload } from '@/composables/useTelemetrySocket';
import { useUserStore } from '@/store/user';
import { toastErr } from '@/utils/admin';

/**
 * 业务图层：OpenLayers 上绘制、改节点、标注、删除，全部走 /mag/spatial 入库。
 * P2-1 去 iframe：monitor（设备监控地图，纯 2D）已原生渲染，WS 帧驱动刷新；
 * dual / replay / dash 依赖 Cesium 三维，暂由 public/pp iframe 承载
 * （Cesium bundle 化列入 P3 评估，见 ARCHITECTURE.md §7）。
 */

const VIEW_HASH: Record<string, string> = {
  layers: '',
  dual: '/gis',
  replay: '/replay',
  monitor: '/monitor',
  dash: '/'
};

const VIEW_LABEL: Record<string, string> = {
  layers: '业务图层（2D）',
  dual: 'GIS 双屏（2D + 3D）',
  replay: '回放三维（Cesium）',
  monitor: '实时监控地图',
  dash: '工作台总览地图'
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

const view = ref<keyof typeof VIEW_HASH>('layers');
const frameKey = ref(0);
const loading = ref(false);
const saving = ref(false);
const mapEl = ref<HTMLDivElement | null>(null);
const tool = ref<Tool>('pan');
const selectedId = ref<number | null>(null);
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

const frameSrc = computed(
  () => `/pp/index.html?embed=1&v=${frameKey.value}#${VIEW_HASH[view.value]}`
);

const geojson = new GeoJSON({
  dataProjection: 'EPSG:4326',
  featureProjection: 'EPSG:3857'
});

const vectorSource = new VectorSource();
const positionSource = new VectorSource();
let map: Map | null = null;
let monitorMap: Map | null = null;
let monitorLoaded = false;
let fitted = false;
let draw: Draw | null = null;
let modify: Modify | null = null;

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

function featureStyle(feature: FeatureLike) {
  const kind = feature.getGeometry()?.getType() ?? '';
  const objType = String(feature.get('objType') || '');
  const active = feature.get('id') === selectedId.value;
  const color = objType === 'restricted_zone' ? '#f85149' : objType === 'operation_route' ? '#d29922' : objType === 'map_note' ? '#e6edf3' : '#00d4ff';
  const text = objType === 'map_note' ? String(feature.get('name') || '') : '';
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
        fill: new Fill({ color }),
        stroke: new Stroke({ color: '#e6f7ff', width: active ? 2 : 1 })
      }),
      text: label
    });
  }
  if (kind === 'LineString' || kind === 'MultiLineString') {
    return new Style({ stroke: new Stroke({ color, width: active ? 4 : 2 }) });
  }
  return new Style({
    fill: new Fill({ color: active ? 'rgba(0, 212, 255, 0.35)' : 'rgba(0, 212, 255, 0.22)' }),
    stroke: new Stroke({ color, width: active ? 2.5 : 1.5 })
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
  map = new Map({
    target: mapEl.value,
    layers: [
      new TileLayer({
        source: new XYZ({
          url: 'https://server.arcgisonline.com/ArcGIS/rest/services/Canvas/World_Dark_Gray_Base/MapServer/tile/{z}/{y}/{x}',
          attributions: 'Tiles © Esri',
          maxZoom: 16
        })
      }),
      new VectorLayer({ source: vectorSource, style: featureStyle, zIndex: 3 })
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
    const hit = map?.forEachFeatureAtPixel(evt.pixel, (f) => f as Feature<Geometry>);
    selectFeature(hit || null);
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
  monitorMap = new Map({
    target: monitorEl.value,
    layers: [
      new TileLayer({
        source: new XYZ({
          url: 'https://server.arcgisonline.com/ArcGIS/rest/services/Canvas/World_Dark_Gray_Base/MapServer/tile/{z}/{y}/{x}',
          attributions: 'Tiles © Esri',
          maxZoom: 16
        })
      }),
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
      const extent = positionSource.getExtent();
      if (extent && Number.isFinite(extent[0])) {
        monitorMap.getView().fit(extent, { padding: [40, 40, 40, 40], maxZoom: 14, duration: 200 });
      }
      nextTick(() => monitorMap?.updateSize());
    }
    monitorLoaded = true;
  } catch (e) {
    toastErr(e, '设备位置加载失败');
  } finally {
    monitorLoading.value = false;
  }
}

const { pushState: monitorPushState } = useTelemetrySocket(() => throttledMonitorReload());
const throttledMonitorReload = useThrottledReload(() => {
  if (view.value === 'monitor') void loadPositions();
}, 5000);

function onView(v: string | number | boolean) {
  if (v === 'layers') {
    nextTick(() => map?.updateSize());
    return;
  }
  if (v === 'monitor') {
    frameKey.value = Date.now();
    nextTick(() => {
      ensureMonitorMap();
      monitorMap?.updateSize();
      if (!monitorLoaded) void loadPositions();
    });
    return;
  }
  frameKey.value = Date.now();
}

function openFull() {
  if (view.value === 'layers' || view.value === 'monitor') return;
  window.open(`/pp/index.html#${VIEW_HASH[view.value]}`, '_blank');
}

async function loadLayers() {
  loading.value = true;
  try {
    const res = await fetchSpatialExport();
    const body = res.data as { type?: string; features?: unknown[] } | undefined;
    const collection = {
      type: 'FeatureCollection',
      features: (body?.features ?? []).filter((f) => {
        const row = f as { geometry?: unknown; properties?: { status?: string } };
        return row.geometry != null && row.properties?.status !== 'deleted';
      })
    };
    vectorSource.clear();
    vectorSource.addFeatures(geojson.readFeatures(collection));
    if (selectedId.value && !vectorSource.getFeatures().some((f) => f.get('id') === selectedId.value)) {
      selectedId.value = null;
    }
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

watch(view, (v) => {
  if (v === 'layers') nextTick(() => map?.updateSize());
});

onMounted(async () => {
  await nextTick();
  ensureMap();
  await loadLayers();
});

onUnmounted(() => {
  clearInteractions();
  map?.setTarget(undefined);
  map?.dispose();
  map = null;
  monitorMap?.setTarget(undefined);
  monitorMap?.dispose();
  monitorMap = null;
});
</script>

<template>
  <div class="admin-page gis-map-page">
    <PageHead>
      <template #actions>
        <el-radio-group v-model="view" size="default" @change="onView">
          <el-radio-button v-for="(label, key) in VIEW_LABEL" :key="key" :value="key">
            {{ label }}
          </el-radio-button>
        </el-radio-group>
        <el-button v-if="view !== 'layers'" @click="openFull">新标签页打开</el-button>
        <el-button v-if="view === 'layers'" :loading="loading" @click="loadLayers">刷新图层</el-button>
        <el-button v-if="view === 'monitor'" :loading="monitorLoading" @click="loadPositions">刷新位置</el-button>
        <el-button v-if="view === 'dual' || view === 'replay' || view === 'dash'" @click="frameKey = Date.now()">重载画布</el-button>
      </template>
    </PageHead>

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
          <span class="hint-inline">在线设备按 GNSS 最近定位展示 · 遥测帧到达自动刷新</span>
        </div>
        <div ref="monitorEl" class="ol-host" />
        <aside class="edit-panel">
          <p class="hint">原生 2D 监控视图（P2-1 去 iframe）：点击图元看定位时间。</p>
          <el-form label-position="top" size="small">
            <el-form-item v-for="pt in positions.slice(0, 8)" :key="String(pt.deviceSn)" :label="String(pt.deviceSn)">
              <span>在线 {{ String(pt.onlineStatus) }} · 电量 {{ pt.battery ?? '—' }}% · {{ Number(pt.lat).toFixed(4) }}, {{ Number(pt.lon).toFixed(4) }}</span>
            </el-form-item>
          </el-form>
        </aside>
      </div>
    </el-card>

    <el-card v-show="view === 'dual' || view === 'replay' || view === 'dash'" shadow="never" body-style="padding:0" class="map-card">
      <iframe
        v-if="view === 'dual' || view === 'replay' || view === 'dash'"
        :key="frameKey"
        class="map-frame"
        :src="frameSrc"
        title="2D/3D 空间可视化"
      />
    </el-card>
  </div>
</template>

<style scoped>
.gis-map-page {
  gap: 8px;
  min-height: calc(100vh - 120px);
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
.map-frame {
  width: 100%;
  flex: 1;
  min-height: 560px;
  height: calc(100vh - 128px);
  border: 0;
  background: #0d1117;
  display: block;
}
</style>
