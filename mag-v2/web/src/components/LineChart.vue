<script setup lang="ts">
/**
 * 轻量折线图（原生 SVG，零依赖）
 * 支持多条序列、自动缩放、网格、悬浮提示。
 */
import { computed, ref } from 'vue';

const props = withDefaults(
  defineProps<{
    /** 序列：{ name, color, values } */
    series: { name: string; color?: string; values: number[] }[];
    /** X 轴标签（可选，长度与 values 对齐） */
    labels?: string[];
    height?: number;
    /** Y 轴单位后缀 */
    unit?: string;
    /** 空数据提示 */
    emptyText?: string;
  }>(),
  { height: 260, unit: '', emptyText: '暂无数据', labels: undefined }
);

const W = 1000;
const PAD = { l: 56, r: 16, t: 16, b: 28 };

const hover = ref<{ x: number; y: number; idx: number } | null>(null);

const hasData = computed(() =>
  props.series.some((s) => Array.isArray(s.values) && s.values.length > 0)
);

const count = computed(() => {
  const lens = props.series.filter((s) => s.values?.length).map((s) => s.values.length);
  return lens.length ? Math.max(...lens) : 0;
});

const range = computed(() => {
  const all: number[] = [];
  for (const s of props.series) for (const v of s.values ?? []) if (Number.isFinite(v)) all.push(v);
  if (!all.length) return { min: 0, max: 1 };
  let min = Math.min(...all);
  let max = Math.max(...all);
  if (min === max) {
    min -= 1;
    max += 1;
  }
  const pad = (max - min) * 0.08;
  return { min: min - pad, max: max + pad };
});

const H = computed(() => props.height);

function px(i: number) {
  const n = Math.max(count.value - 1, 1);
  const innerW = W - PAD.l - PAD.r;
  return PAD.l + (innerW * i) / n;
}
function py(v: number) {
  const { min, max } = range.value;
  const innerH = H.value - PAD.t - PAD.b;
  return PAD.t + innerH * (1 - (v - min) / (max - min || 1));
}

const paths = computed(() =>
  props.series.map((s, i) => {
    const color = s.color || ['#1677ff', '#52c41a', '#faad14', '#ff4d4f', '#722ed1'][i % 5];
    const d = (s.values ?? [])
      .map((v, idx) => `${idx === 0 ? 'M' : 'L'}${px(idx).toFixed(2)},${py(v).toFixed(2)}`)
      .join(' ');
    return { name: s.name, color, d, count: (s.values ?? []).length };
  })
);

const yTicks = computed(() => {
  const { min, max } = range.value;
  const steps = 4;
  return Array.from({ length: steps + 1 }, (_, i) => {
    const v = min + ((max - min) * i) / steps;
    return { v, y: py(v) };
  });
});

const xTicks = computed(() => {
  const n = count.value;
  if (n <= 1) return [];
  const steps = Math.min(6, n - 1) || 1;
  return Array.from({ length: steps + 1 }, (_, i) => {
    const idx = Math.round((n - 1) * (i / steps));
    return { idx, x: px(idx), label: props.labels?.[idx] ?? String(idx) };
  });
});

function onMove(e: MouseEvent) {
  if (!hasData.value) return;
  const svg = e.currentTarget as SVGSVGElement;
  const rect = svg.getBoundingClientRect();
  const relX = ((e.clientX - rect.left) / rect.width) * W;
  const innerW = W - PAD.l - PAD.r;
  const n = Math.max(count.value - 1, 1);
  let idx = Math.round(((relX - PAD.l) / innerW) * n);
  idx = Math.max(0, Math.min(count.value - 1, idx));
  hover.value = { x: px(idx), y: 0, idx };
}
function onLeave() {
  hover.value = null;
}
function fmt(v: number) {
  if (!Number.isFinite(v)) return '—';
  if (Math.abs(v) >= 1000) return v.toFixed(0);
  if (Math.abs(v) >= 1) return v.toFixed(2);
  return v.toFixed(4);
}
</script>

<template>
  <div class="svg-chart">
    <div v-if="!hasData" class="chart-empty">{{ emptyText }}</div>
    <template v-else>
      <svg
        :viewBox="`0 0 ${W} ${H}`"
        class="chart-svg"
        @mousemove="onMove"
        @mouseleave="onLeave"
      >
        <!-- Y 网格 -->
        <g class="grid">
          <line
            v-for="t in yTicks"
            :key="'y' + t.v"
            :x1="PAD.l"
            :x2="W - PAD.r"
            :y1="t.y"
            :y2="t.y"
          />
        </g>
        <!-- Y 刻度 -->
        <g class="axis">
          <text
            v-for="t in yTicks"
            :key="'yl' + t.v"
            :x="PAD.l - 8"
            :y="t.y + 4"
            text-anchor="end"
          >
            {{ fmt(t.v) }}{{ unit }}
          </text>
        </g>
        <!-- X 刻度 -->
        <g class="axis">
          <text
            v-for="t in xTicks"
            :key="'xl' + t.idx"
            :x="t.x"
            :y="H - 8"
            text-anchor="middle"
          >
            {{ t.label }}
          </text>
        </g>
        <!-- 悬浮竖线 -->
        <line
          v-if="hover"
          class="hover-line"
          :x1="hover.x"
          :x2="hover.x"
          :y1="PAD.t"
          :y2="H - PAD.b"
        />
        <!-- 折线 -->
        <path v-for="p in paths" :key="p.name" :d="p.d" :stroke="p.color" class="line" />
        <!-- 悬浮点 -->
        <template v-if="hover">
          <circle
            v-for="(s, i) in series"
            :key="'pt' + i"
            :cx="hover.x"
            :cy="py(s.values[hover.idx])"
            r="3.5"
            :fill="s.color || ['#1677ff', '#52c41a', '#faad14', '#ff4d4f', '#722ed1'][i % 5]"
          />
        </template>
      </svg>

      <div class="chart-tip" :style="{ left: `calc(${(hover?.x ?? 0) / W * 100}% )` }" v-if="hover">
        <div class="tip-label">
          {{ labels?.[hover.idx] ?? `#${hover.idx}` }}
        </div>
        <div v-for="(s, i) in series" :key="'tip' + i" class="tip-row">
          <span class="dot" :style="{ background: s.color || ['#1677ff', '#52c41a', '#faad14', '#ff4d4f', '#722ed1'][i % 5] }" />
          <span class="tip-name">{{ s.name }}</span>
          <span class="tip-val">{{ fmt(s.values[hover.idx]) }}{{ unit }}</span>
        </div>
      </div>

      <div class="chart-legend">
        <span v-for="(p, i) in paths" :key="'lg' + i" class="lg-item">
          <span class="lg-dot" :style="{ background: p.color }" />
          {{ p.name }}
          <em class="lg-count">{{ p.count }} 点</em>
        </span>
      </div>
    </template>
  </div>
</template>

<style scoped>
.svg-chart {
  position: relative;
  width: 100%;
}
.chart-svg {
  width: 100%;
  display: block;
}
.grid line {
  stroke: var(--hud-border);
  stroke-width: 1;
}
.axis text {
  fill: var(--hud-muted);
  font-size: 11px;
}
.line {
  fill: none;
  stroke-width: 1.6;
  stroke-linejoin: round;
  stroke-linecap: round;
}
.hover-line {
  stroke: var(--hud-muted);
  stroke-width: 1;
  stroke-dasharray: 3 3;
}
.chart-tip {
  position: absolute;
  top: 8px;
  transform: translateX(-50%);
  background: rgba(255, 255, 255, 0.98);
  border: 1px solid var(--el-border-color-light);
  border-radius: 6px;
  box-shadow: 0 4px 14px rgba(0, 0, 0, 0.08);
  padding: 8px 10px;
  font-size: 12px;
  pointer-events: none;
  min-width: 150px;
  z-index: 5;
}
.tip-label {
  color: var(--el-text-color-secondary);
  margin-bottom: 4px;
}
.tip-row {
  display: flex;
  align-items: center;
  gap: 6px;
  line-height: 1.7;
}
.dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  flex: none;
}
.tip-name {
  color: var(--el-text-color-regular);
}
.tip-val {
  margin-left: auto;
  font-weight: 600;
  color: var(--hud-text);
}
.chart-legend {
  display: flex;
  flex-wrap: wrap;
  gap: 14px;
  margin-top: 8px;
  padding-left: 8px;
  font-size: 12px;
  color: var(--el-text-color-regular);
}
.lg-item {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}
.lg-dot {
  width: 10px;
  height: 3px;
  border-radius: 2px;
}
.lg-count {
  color: var(--hud-muted);
  font-style: normal;
}
.chart-empty {
  padding: 60px 0;
  text-align: center;
  color: var(--hud-muted);
  font-size: 13px;
  border: 1px dashed var(--el-border-color-light);
  border-radius: 8px;
}
</style>
