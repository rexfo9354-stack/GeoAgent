<script setup lang="ts">
/**
 * 地图图层控制面板（2D/3D 共用）：
 * 底图切换、空间对象分组显隐与透明度、地形夸张、旋转/倾斜/高度、视角复位与书签。
 * 面板本身不持有地图实例，所有变更通过事件交给页面下发。
 */
import { computed, ref } from 'vue';

export type BaseMapKind = 'dark' | 'imagery' | 'street' | 'none';
export type LayerFilterState = Record<string, { visible: boolean; opacity: number }>;
export type MapBookmark = {
  id: string;
  name: string;
  createdAt: number;
  view: { lon: number; lat: number; zoom?: number; height?: number; heading?: number; pitch?: number };
};
export type CameraOrbit = { heading: number; pitch: number; height: number };

const props = withDefaults(
  defineProps<{
    baseMap: BaseMapKind;
    filter: LayerFilterState;
    types: { value: string; label: string; count: number }[];
    terrainExaggeration: number;
    has3d: boolean;
    bookmarks: MapBookmark[];
    orbit: CameraOrbit;
    /** 三维地形是否已开启（夸大才生效） */
    terrainOn?: boolean;
  }>(),
  { terrainOn: false }
);

const emit = defineEmits<{
  'update:baseMap': [kind: BaseMapKind];
  'update:filter': [next: LayerFilterState];
  'update:terrainExaggeration': [v: number];
  'update:orbit': [next: CameraOrbit];
  resetView: [];
  saveBookmark: [];
  gotoBookmark: [bm: MapBookmark];
  deleteBookmark: [id: string];
}>();

const BASE_MAPS: { value: BaseMapKind; label: string }[] = [
  { value: 'dark', label: '暗色' },
  { value: 'imagery', label: '卫星影像' },
  { value: 'street', label: '街道' },
  { value: 'none', label: '无' }
];

const open = ref(false);
const showOpacity = ref(false);
const tab = ref<'layers' | 'view'>('layers');

const totalHidden = computed(
  () => props.types.filter((t) => (props.filter[t.value]?.visible ?? true) === false).length
);

function stateOf(objType: string) {
  return props.filter[objType] ?? { visible: true, opacity: 1 };
}

function setVisible(objType: string, visible: boolean) {
  emit('update:filter', {
    ...props.filter,
    [objType]: { ...stateOf(objType), visible }
  });
}

function setOpacity(objType: string, opacity: number) {
  emit('update:filter', {
    ...props.filter,
    [objType]: { ...stateOf(objType), opacity: Math.max(0.05, Math.min(1, opacity)) }
  });
}

function allVisible() {
  const next: LayerFilterState = {};
  for (const t of props.types) next[t.value] = { ...stateOf(t.value), visible: true };
  emit('update:filter', next);
}

function updateOrbit(patch: Partial<CameraOrbit>) {
  emit('update:orbit', { ...props.orbit, ...patch });
}

function fmtTime(ts: number) {
  const d = new Date(ts);
  const p = (n: number) => String(n).padStart(2, '0');
  return `${d.getMonth() + 1}-${p(d.getDate())} ${p(d.getHours())}:${p(d.getMinutes())}`;
}
</script>

<template>
  <div class="layer-panel" :class="{ collapsed: !open }">
    <div class="lp-head" @click="open = !open">
      <span class="lp-title">图层控制</span>
      <span v-if="totalHidden" class="lp-badge">{{ totalHidden }} 隐藏</span>
      <span class="lp-caret">{{ open ? '▾' : '▸' }}</span>
    </div>
    <div v-show="open" class="lp-body" @wheel.stop>
      <div class="lp-tabs">
        <button type="button" :class="{ active: tab === 'layers' }" @click="tab = 'layers'">图层</button>
        <button type="button" :class="{ active: tab === 'view' }" @click="tab = 'view'">视角</button>
      </div>

      <template v-if="tab === 'layers'">
        <div class="lp-label">底图</div>
        <el-radio-group
          :model-value="baseMap"
          size="small"
          class="lp-bases"
          @update:model-value="(v: string | number | boolean) => emit('update:baseMap', v as BaseMapKind)"
        >
          <el-radio-button v-for="b in BASE_MAPS" :key="b.value" :value="b.value">{{ b.label }}</el-radio-button>
        </el-radio-group>

        <div class="lp-label-row">
          <span class="lp-label">空间对象 · {{ types.length }} 组</span>
          <button type="button" class="lp-link" @click="showOpacity = !showOpacity">
            {{ showOpacity ? '收起透明度' : '透明度' }}
          </button>
          <button v-if="totalHidden" type="button" class="lp-link" @click="allVisible">全部显示</button>
        </div>
        <p v-if="!types.length" class="lp-hint">暂无空间对象。</p>
        <div v-for="t in types" :key="t.value" class="lp-row">
          <label class="lp-row-top">
            <el-checkbox
              :model-value="stateOf(t.value).visible"
              size="small"
              @update:model-value="(v: string | number | boolean) => setVisible(t.value, !!v)"
            />
            <span class="lp-row-name">{{ t.label }}</span>
            <span class="lp-row-count">{{ t.count }}</span>
          </label>
          <div v-if="showOpacity" class="lp-opacity" :class="{ off: !stateOf(t.value).visible }">
            <el-slider
              :model-value="stateOf(t.value).opacity"
              :min="5"
              :max="100"
              :step="5"
              :show-tooltip="false"
              size="small"
              @update:model-value="(v: number | number[]) => setOpacity(t.value, Number(v) / 100)"
            />
            <span>{{ Math.round(stateOf(t.value).opacity * 100) }}%</span>
          </div>
        </div>

        <template v-if="has3d">
          <div class="lp-label">地形夸张 · {{ terrainExaggeration.toFixed(1) }}×</div>
          <el-slider
            :model-value="terrainExaggeration"
            :min="1"
            :max="5"
            :step="0.5"
            size="small"
            :show-tooltip="false"
            @update:model-value="(v: number | number[]) => emit('update:terrainExaggeration', Number(v))"
          />
          <p class="lp-hint">{{ terrainOn ? '作用于三维球地形高程' : '需先开启三维地形（球内「地形」按钮）' }}</p>
        </template>
      </template>

      <template v-else>
        <div class="lp-label">旋转 · {{ Math.round(orbit.heading) }}°</div>
        <el-slider
          :model-value="orbit.heading"
          :min="0"
          :max="360"
          :step="1"
          size="small"
          :disabled="!has3d"
          :show-tooltip="false"
          @change="(v: number | number[]) => updateOrbit({ heading: Number(v) })"
        />
        <div class="lp-label">倾斜 · {{ Math.round(orbit.pitch) }}°</div>
        <el-slider
          :model-value="orbit.pitch"
          :min="-90"
          :max="-5"
          :step="1"
          size="small"
          :disabled="!has3d"
          :show-tooltip="false"
          @change="(v: number | number[]) => updateOrbit({ pitch: Number(v) })"
        />
        <div class="lp-label">相机高度 · {{ Math.round(orbit.height) }} m</div>
        <el-slider
          :model-value="orbit.height"
          :min="100"
          :max="60000"
          :step="50"
          size="small"
          :disabled="!has3d"
          :show-tooltip="false"
          @change="(v: number | number[]) => updateOrbit({ height: Number(v) })"
        />

        <div class="lp-actions">
          <el-button size="small" @click="emit('resetView')">视角复位</el-button>
          <el-button size="small" type="primary" plain @click="emit('saveBookmark')">收藏当前视角</el-button>
        </div>

        <div class="lp-label">视角书签 · {{ bookmarks.length }}</div>
        <p v-if="!bookmarks.length" class="lp-hint">暂无书签，调整好视角后点「收藏当前视角」。</p>
        <ul v-else class="lp-bookmarks">
          <li v-for="bm in bookmarks" :key="bm.id">
            <button type="button" class="lp-bm-go" @click="emit('gotoBookmark', bm)">
              <span class="lp-bm-name">{{ bm.name }}</span>
              <span class="lp-bm-meta">{{ fmtTime(bm.createdAt) }} · {{ Math.round(bm.view.height ?? 0) }}m</span>
            </button>
            <button type="button" class="lp-bm-del" title="删除书签" @click="emit('deleteBookmark', bm.id)">×</button>
          </li>
        </ul>
      </template>
    </div>
  </div>
</template>

<style scoped>
.layer-panel {
  position: absolute;
  z-index: 9;
  top: 52px;
  right: 12px;
  width: 246px;
  max-height: calc(100% - 68px);
  display: flex;
  flex-direction: column;
  border: 1px solid var(--hud-border, rgba(255, 255, 255, 0.12));
  border-radius: 4px;
  background: var(--hud-panel, rgba(13, 17, 23, 0.92));
  color: var(--hud-text, #c9d1d9);
  font-size: 12px;
  backdrop-filter: blur(4px);
}
.layer-panel.collapsed {
  width: auto;
}
.lp-head {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 7px 10px;
  cursor: pointer;
  user-select: none;
  border-bottom: 1px solid var(--hud-border, rgba(255, 255, 255, 0.08));
}
.layer-panel.collapsed .lp-head {
  border-bottom: 0;
}
.lp-title {
  font-weight: 600;
  letter-spacing: 0.4px;
}
.lp-badge {
  padding: 0 5px;
  border-radius: 8px;
  background: rgba(210, 153, 34, 0.2);
  color: #d29922;
  font-size: 10px;
}
.lp-caret {
  margin-left: auto;
  color: var(--hud-muted, #8b949e);
}
.lp-body {
  padding: 8px 10px 12px;
  overflow: auto;
  min-height: 0;
}
.lp-tabs {
  display: flex;
  margin-bottom: 8px;
  border: 1px solid rgba(255, 255, 255, 0.1);
}
.lp-tabs button {
  flex: 1;
  padding: 4px 0;
  border: 0;
  background: #0d1117;
  color: var(--hud-muted, #8b949e);
  font-size: 11px;
  cursor: pointer;
}
.lp-tabs button + button {
  border-left: 1px solid rgba(255, 255, 255, 0.1);
}
.lp-tabs button.active {
  background: rgba(0, 212, 255, 0.12);
  color: var(--hud-accent, #00d4ff);
  font-weight: 600;
}
.lp-label {
  margin: 10px 0 4px;
  font-size: 10px;
  letter-spacing: 0.4px;
  text-transform: uppercase;
  color: var(--hud-muted, #8b949e);
}
.lp-label-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.lp-link {
  border: 0;
  background: none;
  color: var(--hud-accent, #00d4ff);
  font-size: 11px;
  cursor: pointer;
  padding: 0;
}
.lp-bases {
  display: flex;
}
.lp-bases :deep(.el-radio-button__inner) {
  padding: 4px 8px;
  font-size: 11px;
}
.lp-row {
  padding: 4px 0 6px;
  border-bottom: 1px solid rgba(255, 255, 255, 0.05);
}
.lp-row-top {
  display: flex;
  align-items: center;
  gap: 4px;
  cursor: pointer;
}
.lp-row-name {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.lp-row-count {
  color: var(--hud-muted, #8b949e);
  font-size: 11px;
}
.lp-opacity {
  display: flex;
  align-items: center;
  gap: 6px;
  padding-left: 22px;
  color: var(--hud-muted, #8b949e);
  font-size: 10px;
}
.lp-opacity.off {
  opacity: 0.4;
}
.lp-opacity :deep(.el-slider) {
  flex: 1;
  margin-right: 2px;
}
.lp-hint {
  margin: 4px 0 0;
  font-size: 11px;
  line-height: 1.5;
  color: var(--hud-muted, #8b949e);
}
.lp-actions {
  display: flex;
  gap: 6px;
  margin-top: 10px;
}
.lp-actions .el-button {
  flex: 1;
  margin-left: 0;
}
.lp-bookmarks {
  margin: 0;
  padding: 0;
  list-style: none;
}
.lp-bookmarks li {
  display: flex;
  align-items: stretch;
  gap: 4px;
  margin-bottom: 4px;
  border: 1px solid rgba(255, 255, 255, 0.08);
  border-radius: 3px;
  background: rgba(255, 255, 255, 0.02);
}
.lp-bm-go {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 1px;
  padding: 5px 8px;
  border: 0;
  background: none;
  color: var(--hud-text, #c9d1d9);
  text-align: left;
  cursor: pointer;
}
.lp-bm-go:hover {
  background: rgba(0, 212, 255, 0.08);
}
.lp-bm-name {
  max-width: 100%;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.lp-bm-meta {
  font-family: var(--hud-mono, monospace);
  font-size: 10px;
  color: var(--hud-muted, #8b949e);
}
.lp-bm-del {
  width: 24px;
  border: 0;
  border-left: 1px solid rgba(255, 255, 255, 0.08);
  background: none;
  color: var(--hud-muted, #8b949e);
  cursor: pointer;
}
.lp-bm-del:hover {
  color: #f85149;
}
</style>
