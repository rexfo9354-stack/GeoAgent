<script setup lang="ts">
import { computed } from 'vue';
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
  };
  selected?: boolean;
}>();

const color = computed(() => props.data.color || '#409eff');
const branches = computed(() => props.data.branches || []);
const status = computed(() => props.data.status || '');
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
