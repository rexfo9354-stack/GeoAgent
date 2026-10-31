<script setup lang="ts">
/**
 * 回放轨迹曲线：高度随航迹点变化，带当前帧游标与事件刻度；点击/拖动曲线可定位回放帧。
 * 与二维/三维回放共用 replayIndex，实现「曲线 ↔ 地图」联动。
 */
import { computed, ref } from 'vue';
import type { MagNavPoint } from '@/api/mag/types';
import type { ReplayEventMark } from '@/composables/useReplayPlayback';

const props = withDefaults(
  defineProps<{
    points: MagNavPoint[];
    index: number;
    events?: ReplayEventMark[];
    height?: number;
    /** 序列名（默认高度） */
    label?: string;
  }>(),
  { events: () => [], height: 120, label: '高度' }
);

const emit = defineEmits<{
  seek: [index: number];
}>();

const W = 1000;
const PAD = { l: 46, r: 12, t: 12, b: 18 };
const dragging = ref(false);
const hover = ref<{ x: number; y: number; idx: number; value: number } | null>(null);
const el = ref<SVGSVGElement | null>(null);

const count = computed(() => props.points.length);
const maxIdx = computed(() => Math.max(count.value - 1, 0));

const values = computed(() =>
  props.points.map((p) => {
    const n = Number(p.altitude);
    return Number.isFinite(n) ? n : null;
  })
);

const range = computed(() => {
  const nums = values.value.filter((v): v is number => v != null);
  if (!nums.length) return null;
  let min = Math.min(...nums);
  let max = Math.max(...nums);
  if (min === max) {
    min -= 5;
    max += 5;
  }
  const pad = (max - min) * 0.1;
  return { min: min - pad, max: max + pad };
});

const plotW = W - PAD.l - PAD.r;
const plotH = computed(() => props.height - PAD.t - PAD.b);

function px(i: number) {
  return PAD.l + (plotW * i) / Math.max(maxIdx.value, 1);
}

function py(v: number) {
  const r = range.value;
  if (!r) return PAD.t + plotH.value / 2;
  return PAD.t + plotH.value * (1 - (v - r.min) / (r.max - r.min || 1));
}

/** 断点分段折线，避免缺值被画成直线 */
const segments = computed(() => {
  if (!range.value) return [] as string[];
  const out: string[] = [];
  let cur: string[] = [];
  values.value.forEach((v, i) => {
    if (v == null) {
      if (cur.length > 1) out.push(cur.join(' '));
      cur = [];
      return;
    }
    cur.push(`${cur.length === 0 ? 'M' : 'L'}${px(i).toFixed(2)},${py(v).toFixed(2)}`);
  });
  if (cur.length > 1) out.push(cur.join(' '));
  return out;
});

const yTicks = computed(() => {
  const r = range.value;
  if (!r) return [];
  const steps = 2;
  return Array.from({ length: steps + 1 }, (_, i) => {
    const v = r.min + ((r.max - r.min) * i) / steps;
    return { v, y: py(v) };
  });
});

const cursorX = computed(() => px(Math.max(0, Math.min(maxIdx.value, props.index))));
const currentValue = computed(() => {
  const v = values.value[Math.max(0, Math.min(maxIdx.value, props.index))];
  return v == null ? null : v;
});

const eventTicks = computed(() =>
  (props.events ?? []).map((ev) => ({ ...ev, x: px(Math.max(0, Math.min(maxIdx.value, ev.index))) }))
);

function indexFromClientX(clientX: number): number {
  const node = el.value;
  if (!node) return 0;
  const rect = node.getBoundingClientRect();
  if (!rect.width) return 0;
  const x = ((clientX - rect.left) / rect.width) * W;
  const ratio = (x - PAD.l) / plotW;
  return Math.round(Math.max(0, Math.min(1, ratio)) * maxIdx.value);
}

function onPointerDown(evt: PointerEvent) {
  if (maxIdx.value < 1) return;
  dragging.value = true;
  (evt.target as Element).setPointerCapture?.(evt.pointerId);
  emit('seek', indexFromClientX(evt.clientX));
}

function onPointerMove(evt: PointerEvent) {
  if (maxIdx.value < 1) return;
  if (dragging.value) {
    emit('seek', indexFromClientX(evt.clientX));
    return;
  }
  const idx = indexFromClientX(evt.clientX);
  const v = values.value[idx];
  hover.value = v == null ? null : { x: px(idx), y: py(v), idx, value: v };
}

function onPointerUp() {
  dragging.value = false;
}

function onPointerLeave() {
  hover.value = null;
  dragging.value = false;
}
</script>

<template>
  <div
    class="replay-chart"
    @pointerdown="onPointerDown"
    @pointermove="onPointerMove"
    @pointerup="onPointerUp"
    @pointerleave="onPointerLeave"
  >
    <div class="rc-head">
      <span class="rc-title">{{ label }}曲线</span>
      <span class="rc-now">
        P{{ Math.min(maxIdx + 1, Math.max(index + 1, 0)) }}/{{ count }}
        <em v-if="currentValue != null">{{ currentValue.toFixed(1) }} m</em>
      </span>
    </div>
    <svg
      ref="el"
      class="rc-svg"
      :viewBox="`0 0 ${W} ${height}`"
      :style="{ height: `${height}px` }"
      role="img"
      aria-label="回放高度曲线"
    >
      <g v-if="range">
        <line
          v-for="t in yTicks"
          :key="`y${t.v}`"
          :x1="PAD.l"
          :x2="W - PAD.r"
          :y1="t.y"
          :y2="t.y"
          stroke="rgba(255,255,255,0.08)"
        />
        <text v-for="t in yTicks" :key="`t${t.v}`" :x="PAD.l - 6" :y="t.y + 3" class="rc-axis" text-anchor="end">
          {{ t.v.toFixed(0) }}
        </text>
        <path v-for="(d, i) in segments" :key="`s${i}`" :d="d" fill="none" stroke="#00d4ff" stroke-width="2" />
        <g v-for="(ev, i) in eventTicks" :key="`e${i}`">
          <line :x1="ev.x" :x2="ev.x" :y1="PAD.t" :y2="height - PAD.b" stroke="rgba(210,153,34,0.55)" stroke-dasharray="3 3" />
          <circle :cx="ev.x" :cy="height - PAD.b" r="3" fill="#d29922">
            <title>{{ ev.label }}</title>
          </circle>
        </g>
        <line :x1="cursorX" :x2="cursorX" :y1="PAD.t" :y2="height - PAD.b" stroke="#f85149" stroke-width="1.5" />
        <circle v-if="currentValue != null" :cx="cursorX" :cy="py(currentValue)" r="3.5" fill="#f85149" />
        <g v-if="hover">
          <circle :cx="hover.x" :cy="hover.y" r="3" fill="#e6edf3" />
          <text :x="Math.min(hover.x + 8, W - PAD.r - 60)" :y="Math.max(hover.y - 8, PAD.t + 10)" class="rc-hover">
            P{{ hover.idx + 1 }} · {{ hover.value.toFixed(1) }} m
          </text>
        </g>
      </g>
      <text v-else :x="W / 2" :y="height / 2" class="rc-empty" text-anchor="middle">该航迹无高度数据</text>
    </svg>
  </div>
</template>

<style scoped>
.replay-chart {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 6px 8px;
  border: 1px solid rgba(255, 255, 255, 0.1);
  border-radius: 4px;
  background: rgba(13, 17, 23, 0.6);
}
.rc-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  font-size: 11px;
  color: var(--hud-muted, #8b949e);
}
.rc-title {
  color: var(--hud-text, #c9d1d9);
}
.rc-now em {
  margin-left: 6px;
  font-family: var(--hud-mono, monospace);
  font-style: normal;
  color: #00d4ff;
}
.rc-svg {
  width: 100%;
  display: block;
  cursor: crosshair;
  touch-action: none;
}
.rc-axis {
  font-size: 10px;
  fill: #6e7681;
  font-family: var(--hud-mono, monospace);
}
.rc-hover {
  font-size: 10px;
  fill: #e6edf3;
  paint-order: stroke;
  stroke: #0d1117;
  stroke-width: 3px;
}
.rc-empty {
  font-size: 11px;
  fill: #6e7681;
}
</style>
