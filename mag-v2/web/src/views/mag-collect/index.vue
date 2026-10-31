<script setup lang="ts">
import { computed, ref } from 'vue';

interface CollectDevice {
  id: string;
  model: string;
  sensor: string;
  vehicle: string;
  mount: string;
  rate: string;
  state: '执行中' | '待命' | '离线';
  mission: string;
}

/** 地磁采集设备台账：设备基础档案 + 当前挂载任务 */
const DEVICES: CollectDevice[] = [
  {
    id: 'MAG-001',
    model: 'Fluxgate FG-3',
    sensor: '磁通门（三分量）',
    vehicle: '多旋翼无人机',
    mount: '机腹吊舱',
    rate: '1000 Hz',
    state: '执行中',
    mission: 'U-Mission-0006.002'
  },
  {
    id: 'MAG-002',
    model: 'OPM-1000',
    sensor: '光泵（总场）',
    vehicle: '固定翼',
    mount: '机尾探杆',
    rate: '10 Hz',
    state: '待命',
    mission: '—'
  },
  {
    id: 'MAG-003',
    model: 'PPM-1',
    sensor: '质子旋进（总场）',
    vehicle: '地面日变站',
    mount: '固定基座',
    rate: '1 Hz',
    state: '离线',
    mission: '—'
  }
];

type Tone = 'ok' | 'warn' | 'default';

interface StatusRow {
  label: string;
  value: string;
  note: string;
  tone?: Tone;
}

interface StatusGroup {
  group: string;
  rows: StatusRow[];
}

/** 飞行任务状态：顶部遥测 + 天气模块当前值 */
const STATUS: StatusGroup[] = [
  {
    group: '任务信息',
    rows: [
      { label: '任务名称', value: 'U-Mission-0006.002', note: '当前任务标识' },
      { label: '任务场景', value: 'Light Tower at Skytop Playground [Trial 2]', note: '灯塔场景的第 2 次试验' }
    ]
  },
  {
    group: '位置与运动',
    rows: [
      { label: '飞行器位置', value: '经度 -76.11343，纬度 43.00889', note: '顶部遥测位置' },
      { label: '飞行高度', value: '15.6 m', note: '顶部当前高度值' },
      { label: '飞行速度', value: '2.852 m/s', note: '约 10.27 km/h' }
    ]
  },
  {
    group: '姿态（飞行预览）',
    rows: [
      { label: '经度 Longitude', value: '-76.113928', note: '预览位姿' },
      { label: '纬度 Latitude', value: '43.008900', note: '预览位姿' },
      { label: 'Altitude', value: '144 m', note: '绝对高度读数' },
      { label: 'Pitch（俯仰角）', value: '0.0000°', note: '姿态' },
      { label: 'Yaw（偏航角）', value: '87.0000°', note: '姿态' },
      { label: 'Roll（横滚角）', value: '0.0000°', note: '姿态' }
    ]
  },
  {
    group: '定位状态',
    rows: [
      { label: 'GPS 状态', value: '3D Fixed', note: '三维定位状态', tone: 'ok' },
      { label: '卫星数量', value: '13', note: '当前显示的卫星数' }
    ]
  },
  {
    group: '电源状态',
    rows: [
      { label: '剩余电量', value: '69%', note: '电池剩余电量', tone: 'ok' },
      { label: '电池温度', value: '41°C', note: '电池温度读数', tone: 'warn' }
    ]
  },
  {
    group: '环境条件',
    rows: [
      { label: '环境温度', value: '22.41°C', note: '天气模块显示' },
      { label: '风速', value: '0.62 m/s', note: '约 2.23 km/h' },
      { label: '能见度', value: '16.089 km', note: '天气模块显示' }
    ]
  }
];

const keyword = ref('');

const filteredDevices = computed(() =>
  DEVICES.filter((d) => {
    if (!keyword.value) return true;
    const k = keyword.value.toLowerCase();
    return `${d.id} ${d.model} ${d.sensor} ${d.vehicle} ${d.mount} ${d.mission}`.toLowerCase().includes(k);
  })
);

const filteredStatus = computed(() => {
  if (!keyword.value) return STATUS;
  const k = keyword.value.toLowerCase();
  return STATUS.map((g) => ({
    ...g,
    rows: g.rows.filter((r) => `${g.group} ${r.label} ${r.value} ${r.note}`.toLowerCase().includes(k))
  })).filter((g) => g.rows.length);
});

const stats = computed(() => ({
  total: DEVICES.length,
  online: DEVICES.filter((d) => d.state !== '离线').length,
  running: DEVICES.filter((d) => d.state === '执行中').length,
  mission: DEVICES.find((d) => d.state === '执行中')?.mission ?? '—'
}));

const STATE_CLASS: Record<CollectDevice['state'], string> = {
  执行中: 's-run',
  待命: 's-idle',
  离线: 's-off'
};
</script>

<template>
  <div class="collect-page">
    <header class="page-head">
      <div class="head-left">
        <h2>地磁采集设备台账</h2>
        <p>登记在册的采集设备档案，以及与设备绑定的当前飞行任务状态（遥测 + 天气模块）</p>
      </div>
      <div class="head-stats">
        <span>采集设备 <b>{{ stats.total }}</b></span>
        <span>在线 <b class="ok">{{ stats.online }}</b></span>
        <span>执行任务 <b class="warn">{{ stats.running }}</b></span>
        <span>当前架次 <b>{{ stats.mission }}</b></span>
      </div>
    </header>

    <div class="toolbar">
      <el-input v-model="keyword" clearable placeholder="搜索设备编号 / 型号 / 任务 / 指标" style="width: 340px" />
      <span class="count">设备 {{ filteredDevices.length }} 台 · 指标 {{ filteredStatus.reduce((n, g) => n + g.rows.length, 0) }} 项</span>
    </div>

    <div class="grid">
      <section class="panel">
        <h3 class="panel-title">设备档案</h3>
        <div class="dev-list">
          <article v-for="d in filteredDevices" :key="d.id" class="dev-item">
            <header class="dev-head">
              <span class="dev-id">{{ d.id }}</span>
              <span class="dev-model">{{ d.model }}</span>
              <span class="state" :class="STATE_CLASS[d.state]">{{ d.state }}</span>
            </header>
            <dl class="dev-meta">
              <div><dt>磁力仪类型</dt><dd>{{ d.sensor }}</dd></div>
              <div><dt>安装载具</dt><dd>{{ d.vehicle }}</dd></div>
              <div><dt>安装方式</dt><dd>{{ d.mount }}</dd></div>
              <div><dt>采样率</dt><dd class="mono">{{ d.rate }}</dd></div>
              <div><dt>当前任务</dt><dd class="mono">{{ d.mission }}</dd></div>
            </dl>
          </article>
          <p v-if="!filteredDevices.length" class="empty">没有匹配的采集设备</p>
        </div>
      </section>

      <section class="panel">
        <h3 class="panel-title">飞行任务状态</h3>
        <div class="table-wrap">
          <table class="status-table">
            <colgroup>
              <col style="width: 132px" />
              <col style="width: 300px" />
              <col style="width: 220px" />
            </colgroup>
            <thead>
              <tr>
                <th>指标</th>
                <th>当前值</th>
                <th>说明</th>
              </tr>
            </thead>
            <tbody>
              <template v-for="g in filteredStatus" :key="g.group">
                <tr class="group-row">
                  <td colspan="3">{{ g.group }}</td>
                </tr>
                <tr v-for="r in g.rows" :key="r.label">
                  <td class="metric">{{ r.label }}</td>
                  <td>
                    <span class="value" :class="r.tone === 'ok' ? 'v-ok' : r.tone === 'warn' ? 'v-warn' : ''">{{ r.value }}</span>
                  </td>
                  <td class="note">{{ r.note }}</td>
                </tr>
              </template>
              <tr v-if="!filteredStatus.length">
                <td colspan="3" class="empty">没有匹配的指标</td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>
    </div>
  </div>
</template>

<style scoped>
.collect-page {
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.page-head {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 16px;
  padding: 14px 16px;
  border: 1px solid var(--hud-border, #1e3a5f);
  border-left: 3px solid var(--hud-accent, #00d4ff);
  background: linear-gradient(90deg, rgba(0, 212, 255, 0.08), transparent 60%);
}
.page-head h2 {
  margin: 0;
  font-size: 16px;
  letter-spacing: 0.5px;
  color: var(--hud-text, #e8f0fe);
}
.page-head p {
  margin: 4px 0 0;
  font-size: 12px;
  color: var(--hud-muted, #6b8299);
}
.head-stats {
  display: flex;
  gap: 16px;
  font-size: 12px;
  color: var(--hud-muted, #6b8299);
  font-family: var(--hud-mono, monospace);
}
.head-stats b {
  color: var(--hud-text, #e8f0fe);
  font-weight: 600;
}
.head-stats b.warn {
  color: #f0a020;
}
.head-stats b.ok {
  color: #00d4ff;
}
.toolbar {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}
.toolbar .count {
  font-size: 12px;
  color: var(--hud-muted, #6b8299);
  font-family: var(--hud-mono, monospace);
}
.grid {
  display: grid;
  grid-template-columns: minmax(340px, 0.8fr) minmax(0, 1.2fr);
  gap: 12px;
  align-items: start;
}
.panel {
  border: 1px solid var(--hud-border, #1e3a5f);
  background: var(--hud-panel, #0c1018);
}
.panel-title {
  margin: 0;
  padding: 9px 12px;
  font-size: 12px;
  font-weight: 600;
  color: var(--hud-accent, #00d4ff);
  border-bottom: 1px solid rgba(0, 212, 255, 0.3);
  background: #101820;
}
.dev-list {
  display: flex;
  flex-direction: column;
}
.dev-item {
  padding: 12px;
  border-bottom: 1px solid rgba(255, 255, 255, 0.06);
}
.dev-head {
  display: flex;
  align-items: center;
  gap: 8px;
}
.dev-id {
  font-family: var(--hud-mono, monospace);
  font-size: 12px;
  color: var(--hud-text, #e8f0fe);
  font-weight: 600;
}
.dev-model {
  flex: 1;
  font-size: 12px;
  color: var(--hud-muted, #8aa3bb);
}
.state {
  font-size: 11px;
  padding: 1px 7px;
  border: 1px solid transparent;
  white-space: nowrap;
}
.s-run {
  color: #00d4ff;
  border-color: rgba(0, 212, 255, 0.45);
  background: rgba(0, 212, 255, 0.08);
}
.s-idle {
  color: #f0a020;
  border-color: rgba(240, 160, 32, 0.45);
  background: rgba(240, 160, 32, 0.08);
}
.s-off {
  color: #8aa3bb;
  border-color: rgba(138, 163, 187, 0.4);
  background: rgba(138, 163, 187, 0.08);
}
.dev-meta {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 6px 12px;
  margin: 10px 0 0;
}
.dev-meta > div:last-child {
  grid-column: 1 / -1;
}
.dev-meta dt {
  font-size: 11px;
  color: var(--hud-muted, #6b8299);
}
.dev-meta dd {
  margin: 2px 0 0;
  font-size: 12px;
  color: #c3d4e6;
}
.dev-meta dd.mono {
  font-family: var(--hud-mono, monospace);
  color: #8fd7ff;
}
.table-wrap {
  overflow-x: auto;
}
.status-table {
  width: 100%;
  min-width: 660px;
  border-collapse: collapse;
  table-layout: fixed;
  font-size: 12px;
}
.status-table thead th {
  padding: 8px 10px;
  text-align: left;
  font-weight: 600;
  color: var(--hud-accent, #00d4ff);
  background: #101820;
  border-bottom: 1px solid rgba(0, 212, 255, 0.3);
  white-space: nowrap;
}
.status-table tbody td {
  padding: 8px 10px;
  vertical-align: top;
  color: #c3d4e6;
  border-bottom: 1px solid rgba(255, 255, 255, 0.05);
  line-height: 1.6;
}
.status-table tbody tr:hover td {
  background: rgba(0, 212, 255, 0.04);
}
.group-row td {
  padding: 6px 10px;
  font-size: 11px;
  letter-spacing: 1px;
  color: var(--hud-muted, #6b8299);
  background: rgba(0, 212, 255, 0.05);
  border-bottom: 1px solid rgba(0, 212, 255, 0.18);
}
.metric {
  color: var(--hud-text, #e8f0fe);
}
.value {
  font-family: var(--hud-mono, monospace);
  color: #d8e6f3;
}
.v-ok {
  color: #2ee6a8;
}
.v-warn {
  color: #f0a020;
}
.note {
  color: var(--hud-muted, #8aa3bb);
}
.empty {
  padding: 20px;
  text-align: center;
  font-size: 12px;
  color: var(--hud-muted, #6b8299);
}
</style>
