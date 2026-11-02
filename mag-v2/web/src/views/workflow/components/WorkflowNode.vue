<script setup lang="ts">
import { computed, inject, ref } from 'vue';
import { Handle, Position } from '@vue-flow/core';

const props = defineProps<{
  id: string;
  data: {
    nodeType: string;
    name: string;
    icon?: string;
    color?: string;
    branches?: { key: string; label: string }[];
    status?: string;
    config?: Record<string, any>;
  };
  selected?: boolean;
}>();

const color = computed(() => props.data.color || '#409eff');
const branches = computed(() => props.data.branches || []);
const status = computed(() => props.data.status || '');

/** 多智能体编排：节点内直接管理子智能体（宿主通过 provide 注入动作与选中态） */
const subAction = inject<(nodeId: string, action: 'select' | 'add' | 'remove', agentId?: string) => void>(
  'wfSubAgentAction',
  () => {}
);
const selectedSubId = inject<import('vue').Ref<string>>('wfSelectedSubAgent', ref(''));
const subAgents = computed<{ id: string; name: string; config?: Record<string, any> }[]>(
  () => props.data.config?.subGraph?.nodes || []
);
const isSupervisor = computed(() => props.data.nodeType === 'supervisor');

/** 工具面回显标签（与 NodeConfigPanel 绑定工具面选项一致） */
const TOOL_LABELS: Record<string, string> = {
  platform: '平台',
  knowledge: '知识',
  weather: '天气'
};
const toolLabel = (a: { config?: Record<string, any> }) => TOOL_LABELS[a.config?.toolCategory || ''] || '';
</script>

<template>
  <div class="wf-node" :class="[status ? `st-${status.toLowerCase()}` : '', { on: selected }]" :style="{ '--wf-color': color }">
    <Handle type="target" :position="Position.Left" class="wf-handle" />
    <div class="wf-node-head">
      <span class="wf-node-icon">{{ data.icon || '◆' }}</span>
      <span class="wf-node-name">{{ data.name }}</span>
      <span v-if="status" class="wf-node-status">{{ status }}</span>
    </div>
    <div class="wf-node-id">{{ id }}</div>

    <!-- supervisor：节点内直接呈现子智能体（点行选中 → 右侧面板编辑；行尾 × 删除；底部 ＋ 新增） -->
    <div v-if="isSupervisor" class="wf-subs">
      <div v-if="!subAgents.length" class="wf-subs-empty">暂无子智能体</div>
      <div
        v-for="a in subAgents"
        :key="a.id"
        class="wf-sub"
        :class="{ on: a.id === selectedSubId }"
        :title="a.config?.role || a.name"
        @mousedown.stop.prevent="subAction(id, 'select', a.id)"
        @click.stop="subAction(id, 'select', a.id)"
      >
        <span class="wf-sub-dot" />
        <span class="wf-sub-name">{{ a.name }}</span>
        <span v-if="toolLabel(a)" class="wf-sub-tool" :title="`绑定工具面：${toolLabel(a)}`">{{ toolLabel(a) }}</span>
        <span
          class="wf-sub-del"
          title="删除该子智能体"
          @mousedown.stop.prevent="subAction(id, 'remove', a.id)"
          @click.stop="subAction(id, 'remove', a.id)"
        >×</span>
      </div>
      <div
        class="wf-sub-add"
        @mousedown.stop.prevent="subAction(id, 'add')"
        @click.stop="subAction(id, 'add')"
      >＋ 添加子智能体</div>
    </div>

    <template v-if="branches.length">
      <template v-for="(b, i) in branches" :key="b.key">
        <Handle
          :id="b.key"
          type="source"
          :position="Position.Right"
          class="wf-handle"
          :style="{ top: `${18 + i * 18}px` }"
        />
        <span class="wf-branch-label" :style="{ top: `${12 + i * 18}px` }">{{ b.label }}</span>
      </template>
    </template>
    <Handle v-else id="out" type="source" :position="Position.Right" class="wf-handle" />
  </div>
</template>

<style scoped>
.wf-node {
  position: relative;
  min-width: 190px;
  padding: 8px 10px 7px;
  border-radius: 2px;
  background: var(--hud-panel, #0c1018);
  border: 1px solid var(--hud-border, #1e3a5f);
  border-top: 3px solid var(--wf-color);
  box-shadow: var(--hud-glow, 0 0 12px rgba(0, 212, 255, 0.15));
  color: var(--hud-text, #e8f0fe);
  font-size: 12px;
  transition: box-shadow 0.15s, border-color 0.15s;
}
.wf-node.on {
  border-color: var(--hud-accent, #00d4ff);
  box-shadow: 0 0 0 1px var(--hud-accent, #00d4ff), var(--hud-glow, 0 0 12px rgba(0, 212, 255, 0.15));
}
.wf-node-head {
  display: flex;
  align-items: center;
  gap: 6px;
  font-weight: 600;
  font-size: 13px;
  color: var(--hud-text, #e8f0fe);
}
.wf-node-icon {
  color: var(--wf-color);
}
.wf-node-name {
  flex: 1;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  color: var(--hud-text, #e8f0fe);
}
.wf-node-id {
  margin-top: 3px;
  font-size: 11px;
  color: var(--hud-muted, #6b8299);
  font-family: var(--hud-mono, Consolas, monospace);
}
.wf-node-status {
  font-size: 10px;
  padding: 1px 5px;
  border-radius: 2px;
  background: var(--hud-panel2, #111820);
  color: var(--hud-muted, #6b8299);
}
/* —— supervisor 节点内子智能体列表 —— */
.wf-subs {
  margin-top: 6px;
  border-top: 1px dashed var(--hud-border, #1e3a5f);
  padding-top: 5px;
  display: flex;
  flex-direction: column;
  gap: 3px;
}
.wf-subs-empty {
  font-size: 11px;
  color: var(--hud-muted, #6b8299);
  padding: 2px 0;
}
.wf-sub {
  display: flex;
  align-items: center;
  gap: 5px;
  padding: 2px 5px;
  border-radius: 2px;
  border: 1px solid transparent;
  cursor: pointer;
  font-size: 11px;
  color: var(--hud-text, #e8f0fe);
  transition: background 0.12s, border-color 0.12s;
}
.wf-sub:hover {
  background: rgba(0, 212, 255, 0.08);
  border-color: var(--hud-border, #1e3a5f);
}
.wf-sub.on {
  background: rgba(0, 212, 255, 0.14);
  border-color: var(--hud-accent, #00d4ff);
}
.wf-sub-dot {
  width: 5px;
  height: 5px;
  border-radius: 50%;
  background: var(--wf-color);
  flex: none;
}
.wf-sub-name {
  flex: 1;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.wf-sub-tool {
  flex: none;
  font-size: 9px;
  line-height: 1;
  padding: 2px 4px;
  border-radius: 2px;
  background: rgba(0, 212, 255, 0.12);
  border: 1px solid rgba(0, 212, 255, 0.35);
  color: var(--hud-accent, #00d4ff);
}
.wf-sub-del {
  flex: none;
  width: 14px;
  height: 14px;
  line-height: 12px;
  text-align: center;
  border-radius: 2px;
  color: var(--hud-muted, #6b8299);
  font-size: 12px;
  visibility: hidden;
}
.wf-sub:hover .wf-sub-del {
  visibility: visible;
}
.wf-sub-del:hover {
  color: var(--hud-red, #ff5252);
  background: rgba(255, 82, 82, 0.15);
}
.wf-sub-add {
  margin-top: 1px;
  padding: 2px 5px;
  font-size: 11px;
  color: var(--hud-accent, #00d4ff);
  border: 1px dashed var(--hud-border, #1e3a5f);
  border-radius: 2px;
  cursor: pointer;
  text-align: center;
  transition: border-color 0.12s, background 0.12s;
}
.wf-sub-add:hover {
  border-color: var(--hud-accent, #00d4ff);
  background: rgba(0, 212, 255, 0.08);
}
.st-running .wf-node-status {
  background: rgba(0, 212, 255, 0.15);
  color: var(--hud-accent, #00d4ff);
}
.st-ok .wf-node-status {
  background: rgba(0, 230, 118, 0.15);
  color: var(--hud-green, #00e676);
}
.st-failed .wf-node-status {
  background: rgba(255, 82, 82, 0.15);
  color: var(--hud-red, #ff5252);
}
.st-skipped .wf-node-status {
  color: var(--hud-muted, #6b8299);
}
.wf-handle {
  width: 8px;
  height: 8px;
  border: 1.5px solid var(--hud-panel, #0c1018);
  background: var(--wf-color);
}
.wf-branch-label {
  position: absolute;
  right: 6px;
  transform: translateY(-50%);
  font-size: 10px;
  color: var(--hud-muted, #6b8299);
  pointer-events: none;
}
</style>
