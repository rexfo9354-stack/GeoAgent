<script setup lang="ts">
/**
 * 工作流画布（可复用）：
 * 只负责 Vue Flow 实例、背景/控件/小地图、对齐辅助线与画布内的绝对定位浮层。
 * 业务状态（选中、右键菜单、撤销栈、运行态）全部留在宿主页面，通过事件回传。
 *
 * 关窍：父页面用 useVueFlow(flowId) 取到同一个 store，因此 fitView / viewport /
 * getSelectedNodes 等能力在拆分后仍然可用。
 */
import { ConnectionLineType, VueFlow, useVueFlow } from '@vue-flow/core';
import '@vue-flow/core/dist/style.css';
import '@vue-flow/core/dist/theme-default.css';
import { Background } from '@vue-flow/background';
import { Controls } from '@vue-flow/controls';
import { MiniMap } from '@vue-flow/minimap';
import '@vue-flow/controls/dist/style.css';
import '@vue-flow/minimap/dist/style.css';

/** 三次贝塞尔连线（Vue Flow BezierEdge） */
const BEZIER = ConnectionLineType.Bezier;
const DEFAULT_EDGE = { type: 'default' as const };

const props = withDefaults(
  defineProps<{
    /** 与宿主 useVueFlow(id) 相同的实例 id */
    flowId: string;
    nodes: any[];
    edges: any[];
    nodeTypes: Record<string, any>;
    /** 运行中锁定拖拽/连线/选中 */
    readonly?: boolean;
    /** 对齐辅助线（画布坐标系下的 x / y） */
    guides?: { v: number[]; h: number[] };
    /** 左下角操作提示 */
    tip?: string;
  }>(),
  {
    readonly: false,
    guides: () => ({ v: [], h: [] }),
    tip: ''
  }
);

const emit = defineEmits([
  'update:nodes',
  'update:edges',
  'connect',
  'node-click',
  'edge-click',
  'pane-click',
  'node-context-menu',
  'edge-context-menu',
  'pane-context-menu',
  'node-drag',
  'node-drag-stop'
]);

const { viewport } = useVueFlow(props.flowId);
</script>

<template>
  <div class="wf-canvas-body">
    <VueFlow
      :id="flowId"
      :nodes="nodes as any"
      :edges="edges as any"
      :node-types="nodeTypes"
      :min-zoom="0.25"
      :max-zoom="2"
      :default-viewport="{ x: 0, y: 0, zoom: 0.9 }"
      :nodes-draggable="!readonly"
      :nodes-connectable="!readonly"
      :elements-selectable="!readonly"
      :edges-updatable="false"
      :delete-key-code="null"
      :selection-on-drag="true"
      :pan-on-drag="[1]"
      :multi-selection-key-code="['Meta', 'Control']"
      :connection-line-type="BEZIER"
      :default-edge-options="DEFAULT_EDGE"
      fit-view-on-init
      @update:nodes="(v: any) => emit('update:nodes', v)"
      @update:edges="(v: any) => emit('update:edges', v)"
      @connect="(c: any) => emit('connect', c)"
      @node-click="(p: any) => emit('node-click', p)"
      @edge-click="(p: any) => emit('edge-click', p)"
      @pane-click="(p: any) => emit('pane-click', p)"
      @node-context-menu="(p: any) => emit('node-context-menu', p)"
      @edge-context-menu="(p: any) => emit('edge-context-menu', p)"
      @pane-context-menu="(p: any) => emit('pane-context-menu', p)"
      @node-drag="(p: any) => emit('node-drag', p)"
      @node-drag-stop="() => emit('node-drag-stop')"
    >
      <!-- 勿设 bg-color：SVG pattern 内底色会盖住网格线 -->
      <Background
        id="wf-grid"
        variant="lines"
        :gap="5"
        :line-width="1"
        color="rgba(0, 212, 255, 0.045)"
      />
      <Controls class="wf-controls" />
      <MiniMap pannable zoomable class="wf-minimap" />
    </VueFlow>

    <!-- 对齐辅助线：屏幕坐标 = 画布坐标 * zoom + 平移 -->
    <template v-for="(g, i) in props.guides.v" :key="`gv${i}`">
      <div class="wf-guide wf-guide-v" :style="{ left: `${g * viewport.zoom + viewport.x}px` }" />
    </template>
    <template v-for="(g, i) in props.guides.h" :key="`gh${i}`">
      <div class="wf-guide wf-guide-h" :style="{ top: `${g * viewport.zoom + viewport.y}px` }" />
    </template>

    <!-- 右键菜单等画布内浮层 -->
    <slot name="overlay" />

    <div v-if="tip" class="wf-canvas-tip">{{ tip }}</div>
  </div>
</template>

<style scoped>
.wf-canvas-body {
  position: absolute;
  inset: 0;
  background-color: var(--hud-bg, #060a0f);
}
.wf-canvas-body :deep(.vue-flow) {
  height: 100%;
  background-color: var(--hud-bg, #060a0f);
}
/* 底色留给 .vue-flow，背景 SVG 保持透明以露出 pattern 网格 */
.wf-canvas-body :deep(.vue-flow__background) {
  background: transparent;
}
.wf-guide {
  position: absolute;
  pointer-events: none;
  z-index: 6;
  background: var(--hud-accent, #00d4ff);
  opacity: 0.65;
}
.wf-guide-v {
  top: 0;
  bottom: 0;
  width: 1px;
}
.wf-guide-h {
  left: 0;
  right: 0;
  height: 1px;
}
.wf-canvas-tip {
  position: absolute;
  left: 12px;
  bottom: 10px;
  font-size: 11px;
  color: var(--hud-muted, #6b8299);
  background: rgba(12, 16, 24, 0.9);
  border: 1px solid var(--hud-border, #1e3a5f);
  padding: 4px 8px;
  pointer-events: none;
}
.wf-canvas-body :deep(.wf-controls) {
  background: var(--hud-panel, #0c1018);
  border: 1px solid var(--hud-border, #1e3a5f);
  box-shadow: none;
}
.wf-canvas-body :deep(.wf-controls button) {
  background: var(--hud-panel2, #111820);
  border-bottom-color: var(--hud-border, #1e3a5f);
  fill: var(--hud-accent, #00d4ff);
  color: var(--hud-accent, #00d4ff);
}
.wf-canvas-body :deep(.wf-controls button:hover) {
  background: rgba(0, 212, 255, 0.12);
}
.wf-canvas-body :deep(.wf-minimap) {
  background: var(--hud-panel, #0c1018);
  border: 1px solid var(--hud-border, #1e3a5f);
}
</style>
