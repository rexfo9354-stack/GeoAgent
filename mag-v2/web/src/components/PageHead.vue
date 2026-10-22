<script setup lang="ts">
/**
 * 业务页统一工具条：统计块 + 右侧操作区（页面标题由 layout 顶栏 route.meta.title 展示）。
 */
defineProps<{
  stats?: { label: string; value: number | string; unit?: string; tone?: 'default' | 'ok' | 'warn' | 'bad' }[];
}>();
</script>

<template>
  <div v-if="stats?.length || $slots.actions" class="page-head">
    <div v-if="stats?.length" class="ph-stats">
      <div v-for="s in stats" :key="s.label" class="ph-stat" :class="`tone-${s.tone || 'default'}`">
        <span class="ps-val">{{ s.value }}<em v-if="s.unit">{{ s.unit }}</em></span>
        <span class="ps-label">{{ s.label }}</span>
      </div>
    </div>
    <div v-if="$slots.actions" class="ph-actions">
      <slot name="actions" />
    </div>
  </div>
</template>

<style scoped>
.page-head {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
}
.ph-stats {
  display: flex;
  gap: 10px;
  flex-wrap: wrap;
}
.ph-stat {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  min-width: 84px;
  padding: 6px 12px;
  border-radius: var(--el-border-radius-base, 0);
  background: var(--hud-panel, #0c1018);
  border: 1px solid var(--hud-border, #1e3a5f);
  box-shadow: inset 0 1px 0 rgba(0, 212, 255, 0.06);
}
.ph-stat .ps-val {
  font-size: 18px;
  font-weight: 600;
  color: var(--hud-accent, #00d4ff);
  line-height: 1.2;
  font-family: var(--hud-mono, monospace);
}
.ph-stat .ps-val em {
  font-size: 11px;
  font-style: normal;
  font-weight: 400;
  color: var(--hud-muted, #6b8299);
  margin-left: 2px;
}
.ph-stat .ps-label {
  font-size: 11px;
  color: var(--hud-muted, #6b8299);
  margin-top: 2px;
}
.tone-ok .ps-val {
  color: var(--hud-green, #00e676);
}
.tone-warn .ps-val {
  color: var(--hud-yellow, #ffc107);
}
.tone-bad .ps-val {
  color: var(--hud-red, #ff5252);
}
.ph-actions {
  margin-left: auto;
  display: flex;
  gap: 8px;
  align-items: center;
  flex-wrap: wrap;
}
</style>
