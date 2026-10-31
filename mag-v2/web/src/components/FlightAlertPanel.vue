<script setup lang="ts">
/**
 * 飞行监控告警面板：展示当前阈值告警（低电量/掉高/超速/断流）与数据新鲜度，
 * 并支持在线调整阈值（父组件持久化到 localStorage）。
 */
import { computed, ref } from 'vue';
import {
  DEFAULT_THRESHOLDS,
  type FlightAlert,
  type FlightAlertThresholds
} from '@/composables/useFlightAlerts';

const props = withDefaults(
  defineProps<{
    alerts: FlightAlert[];
    thresholds: FlightAlertThresholds;
    /** 距最近一帧遥测的秒数；null 表示尚未收到 */
    frameAgeSec?: number | null;
    /** 父组件秒级时钟，用于刷新「持续」时长 */
    clock?: number;
    deviceSn?: string;
    pushState?: string;
  }>(),
  { frameAgeSec: null, clock: 0, deviceSn: '', pushState: '' }
);

const emit = defineEmits<{
  'update:thresholds': [FlightAlertThresholds];
}>();

const showSettings = ref(false);

const worst = computed<'none' | 'warning' | 'critical'>(() => {
  if (props.alerts.some((a) => a.level === 'critical')) return 'critical';
  if (props.alerts.length) return 'warning';
  return 'none';
});

const tagType = computed<'success' | 'warning' | 'danger'>(() => {
  if (worst.value === 'critical') return 'danger';
  if (worst.value === 'warning') return 'warning';
  return 'success';
});

const linkText = computed(() => {
  if (props.frameAgeSec == null) return '等待遥测';
  return `${props.frameAgeSec.toFixed(0)} s 前更新`;
});

const linkStale = computed(
  () => props.frameAgeSec != null && props.frameAgeSec >= props.thresholds.linkTimeoutSec
);

function patch(key: keyof FlightAlertThresholds, value: number | undefined) {
  emit('update:thresholds', { ...props.thresholds, [key]: Number(value ?? 0) });
}

function restore() {
  emit('update:thresholds', { ...DEFAULT_THRESHOLDS });
}

function sinceText(since: number): string {
  if (!since) return '—';
  const sec = Math.max(0, Math.round((props.clock - since) / 1000));
  if (sec < 60) return `${sec} s`;
  return `${Math.floor(sec / 60)} min ${sec % 60} s`;
}
</script>

<template>
  <div class="alert-dock" :class="`is-${worst}`">
    <div class="ad-head">
      <span class="ad-title">监控告警</span>
      <el-tag size="small" :type="tagType">
        {{ alerts.length ? `${alerts.length} 条` : '阈值内' }}
      </el-tag>
      <span class="ad-link" :class="{ stale: linkStale }">
        {{ pushState === 'live' ? 'WS' : '轮询' }} · {{ linkText }}
      </span>
      <button type="button" class="ad-toggle" @click="showSettings = !showSettings">
        {{ showSettings ? '收起阈值' : '阈值' }}
      </button>
    </div>

    <div v-if="showSettings" class="ad-settings">
      <label>
        <span>低电量 %</span>
        <el-input-number
          size="small"
          :model-value="thresholds.batteryWarnPct"
          :min="5"
          :max="90"
          :step="5"
          controls-position="right"
          @update:model-value="patch('batteryWarnPct', $event)"
        />
      </label>
      <label>
        <span>严重电量 %</span>
        <el-input-number
          size="small"
          :model-value="thresholds.batteryCriticalPct"
          :min="1"
          :max="50"
          :step="1"
          controls-position="right"
          @update:model-value="patch('batteryCriticalPct', $event)"
        />
      </label>
      <label>
        <span>掉高 m</span>
        <el-input-number
          size="small"
          :model-value="thresholds.altDropM"
          :min="1"
          :max="500"
          :step="5"
          controls-position="right"
          @update:model-value="patch('altDropM', $event)"
        />
      </label>
      <label>
        <span>超速 m/s</span>
        <el-input-number
          size="small"
          :model-value="thresholds.speedMaxMs"
          :min="1"
          :max="120"
          :step="1"
          controls-position="right"
          @update:model-value="patch('speedMaxMs', $event)"
        />
      </label>
      <label>
        <span>断流 s</span>
        <el-input-number
          size="small"
          :model-value="thresholds.linkTimeoutSec"
          :min="3"
          :max="300"
          :step="1"
          controls-position="right"
          @update:model-value="patch('linkTimeoutSec', $event)"
        />
      </label>
      <button type="button" class="ad-restore" @click="restore">恢复默认</button>
    </div>

    <ul v-if="alerts.length" class="ad-list">
      <li v-for="a in alerts" :key="a.key" :class="a.level">
        <div class="ad-row">
          <b>{{ a.title }}</b>
          <em>持续 {{ sinceText(a.since) }}</em>
        </div>
        <span>{{ a.detail }}</span>
      </li>
    </ul>
    <p v-else class="ad-empty">
      当前遥测在阈值内<span v-if="deviceSn"> · {{ deviceSn }}</span>
    </p>
  </div>
</template>

<style scoped>
.alert-dock {
  min-width: 268px;
  max-width: 340px;
  padding: 6px 8px 7px;
  border: 1px solid var(--hud-border, rgba(255, 255, 255, 0.12));
  border-radius: 4px;
  background: var(--hud-panel, rgba(13, 17, 23, 0.92));
  color: var(--hud-text, #c9d1d9);
  font-size: 12px;
  box-shadow: 0 4px 14px rgba(0, 0, 0, 0.35);
}
.alert-dock.is-warning {
  border-color: rgba(210, 153, 34, 0.6);
}
.alert-dock.is-critical {
  border-color: rgba(248, 81, 73, 0.7);
}
.ad-head {
  display: flex;
  align-items: center;
  gap: 6px;
}
.ad-title {
  font-weight: 600;
  font-size: 12px;
  color: var(--hud-text, #e6edf3);
}
.ad-link {
  margin-left: auto;
  font-family: var(--hud-mono, monospace);
  font-size: 11px;
  color: var(--hud-muted, #8b949e);
}
.ad-link.stale {
  color: #d29922;
}
.ad-toggle {
  border: 1px solid var(--hud-border, rgba(255, 255, 255, 0.16));
  border-radius: 3px;
  background: transparent;
  color: var(--hud-muted, #8b949e);
  font-size: 11px;
  padding: 1px 6px;
  cursor: pointer;
}
.ad-toggle:hover {
  color: #e6edf3;
}
.ad-settings {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 4px 8px;
  margin-top: 6px;
  padding-top: 6px;
  border-top: 1px dashed rgba(255, 255, 255, 0.12);
}
.ad-settings label {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 4px;
  font-size: 11px;
  color: var(--hud-muted, #8b949e);
}
.ad-settings :deep(.el-input-number) {
  width: 92px;
}
.ad-restore {
  grid-column: 1 / -1;
  justify-self: start;
  border: 1px solid var(--hud-border, rgba(255, 255, 255, 0.16));
  border-radius: 3px;
  background: transparent;
  color: var(--hud-muted, #8b949e);
  font-size: 11px;
  padding: 1px 8px;
  cursor: pointer;
}
.ad-restore:hover {
  color: #e6edf3;
}
.ad-list {
  list-style: none;
  margin: 6px 0 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 4px;
  max-height: 168px;
  overflow: auto;
}
.ad-list li {
  padding: 4px 6px;
  border-left: 2px solid #d29922;
  border-radius: 2px;
  background: rgba(210, 153, 34, 0.1);
  line-height: 1.4;
}
.ad-list li.critical {
  border-left-color: #f85149;
  background: rgba(248, 81, 73, 0.12);
}
.ad-list li > span {
  color: var(--hud-muted, #8b949e);
  font-size: 11px;
}
.ad-row {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 8px;
}
.ad-row b {
  color: var(--hud-text, #e6edf3);
  font-size: 12px;
}
.ad-row em {
  font-style: normal;
  font-family: var(--hud-mono, monospace);
  font-size: 10px;
  color: var(--hud-muted, #8b949e);
}
.ad-empty {
  margin: 5px 0 0;
  font-size: 11px;
  color: var(--hud-muted, #8b949e);
}
</style>
