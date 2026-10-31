<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { useRoute } from 'vue-router';
import { useVehicleLineage } from '@/composables/useVehicleLineage';

const route = useRoute();
const vehicleLineage = useVehicleLineage();

type Kind = '矢量' | '标量';

interface DeviceItem {
  id: string;
  name: string;
  en: string;
  kind: Kind;
  recommend?: boolean;
  output: string;
  bandwidth: string;
  iface: string;
  caps: string[];
  limit: string;
  scene: string;
  realtime: string;
  vector: string;
}

/** 四类磁力仪的设备能力与可视化支持（对应平台【传感器标定 / 数据曲线 / 实时监控】模块） */
const DEVICES: DeviceItem[] = [
  {
    id: 'DEV-01',
    name: '磁通门磁力仪',
    en: 'Fluxgate Magnetometer',
    kind: '矢量',
    recommend: true,
    output: 'Bx / By / Bz 三分量',
    bandwidth: '最高 1000 Hz',
    iface: '串口 / 网口 / USB 流式输出',
    caps: [
      '实时三条时序曲线（X / Y / Z 分量）+ 总场强度曲线',
      '三维磁场矢量箭头、磁场椭球可视化',
      '标定前后曲线对比（对接【传感器标定】模块）',
      '高频流式刷新，适合动态载体实时曲线'
    ],
    limit: '零点漂移大，可视化界面需增加漂移监测曲线',
    scene: '车载 / 船载 / 机载动态测量，标定模块主用设备',
    realtime: '三分量 + 总场，多曲线并行',
    vector: '支持矢量箭头 / 磁场椭球'
  },
  {
    id: 'DEV-02',
    name: '光泵磁力仪',
    en: 'Optically Pumped Magnetometer',
    kind: '标量',
    output: '磁场总强度（模量）',
    bandwidth: '0 ~ 10 Hz',
    iface: '串口 / 网口（标量数据流）',
    caps: [
      '单条实时总磁场强度时序曲线',
      '叠加在基准图上绘制航迹 + 总场值剖面',
      '输出可用于航磁剖面与等值线成图'
    ],
    limit: '带宽低（0~10Hz），曲线刷新慢；无法输出 X/Y/Z 分量，不能画矢量箭头',
    scene: '航空静态 / 缓变航磁采集可视化',
    realtime: '单条总场曲线',
    vector: '不支持'
  },
  {
    id: 'DEV-03',
    name: '质子旋进磁力仪',
    en: 'Proton Precession Magnetometer',
    kind: '标量',
    output: '磁场总强度（模量）',
    bandwidth: '0 ~ 1 Hz',
    iface: '主机自带屏幕 / 串口导入',
    caps: [
      '单条总场曲线（主机屏幕直接显示）',
      '上位机导入后绘制剖面图、等值线图'
    ],
    limit: '带宽极低（0~1Hz）、动态响应差，不适合运动载体实时动态可视化；适合地面静态勘探，不适合机载 / 车载动态实时曲线',
    scene: '地面静态勘探、日变站长期观测',
    realtime: '单条总场曲线（低频）',
    vector: '不支持'
  },
  {
    id: 'DEV-04',
    name: '磁阻传感器（AMR / GMI）',
    en: 'AMR / GMI Magnetoresistive Sensor',
    kind: '矢量',
    output: 'Bx / By / Bz 三分量',
    bandwidth: '最高 1 MHz',
    iface: 'SPI / I²C / 模拟差分（板载）',
    caps: [
      '超高刷新率（最高 1MHz），适合高速动态波形',
      '三分量实时曲线、矢量方向可视化',
      '体积极小，适合行人与机器人载体集成'
    ],
    limit: '分辨率低（约 300 nT）、噪声大导致曲线波动明显；温漂大，界面需增加温度同步曲线',
    scene: '行人 / 机器人 / 小型无人机姿态与磁扰动监测',
    realtime: '三分量高速波形',
    vector: '支持矢量方向'
  }
];

const keyword = ref('');
const kindFilter = ref<Kind | undefined>(undefined);

const filtered = computed(() =>
  DEVICES.filter((d) => {
    if (kindFilter.value && d.kind !== kindFilter.value) return false;
    if (keyword.value) {
      const k = keyword.value.toLowerCase();
      const hay = `${d.id} ${d.name} ${d.en} ${d.output} ${d.scene} ${d.limit} ${d.caps.join(' ')}`.toLowerCase();
      if (!hay.includes(k)) return false;
    }
    return true;
  })
);

const stats = computed(() => ({
  total: DEVICES.length,
  vector: DEVICES.filter((d) => d.kind === '矢量').length,
  scalar: DEVICES.filter((d) => d.kind === '标量').length,
  fast: Math.max(...DEVICES.map((d) => parseBandwidth(d.bandwidth)))
}));

/** 从"最高 1000 Hz / 0 ~ 10 Hz"里取出最大采样率（Hz），仅用于统计展示 */
function parseBandwidth(text: string): number {
  const nums = text.match(/[\d.]+/g);
  return nums ? Math.max(...nums.map(Number)) : 0;
}

function showRate(hz: number): string {
  return hz >= 1000 ? hz / 1000 + ' kHz' : hz + ' Hz';
}

onMounted(() => {
  const sensor = typeof route.query.sensor === 'string' ? route.query.sensor : '';
  if (sensor) keyword.value = sensor;
});
</script>

<template>
  <div class="mag-device-page">
    <header class="page-head">
      <div class="head-left">
        <h2>磁力设备</h2>
        <p>四类磁力仪的测量类型、可视化能力与使用局限，决定曲线与三维矢量视图的呈现方式</p>
      </div>
      <div class="head-stats">
        <span>设备 <b>{{ stats.total }}</b></span>
        <span>矢量 <b class="ok">{{ stats.vector }}</b></span>
        <span>标量 <b class="warn">{{ stats.scalar }}</b></span>
        <span>最高采样 <b>{{ showRate(stats.fast) }}</b></span>
      </div>
    </header>

    <div class="toolbar">
      <el-input v-model="keyword" clearable placeholder="搜索设备 / 能力 / 适用场景" style="width: 320px" />
      <el-select v-model="kindFilter" clearable placeholder="全部测量类型" style="width: 160px">
        <el-option label="矢量（三分量）" value="矢量" />
        <el-option label="标量（总场模量）" value="标量" />
      </el-select>
      <el-button size="small" @click="vehicleLineage.toLedger()">载具专题</el-button>
      <span class="count">共 {{ filtered.length }} 种</span>
    </div>

    <div class="card-grid">
      <article v-for="d in filtered" :key="d.id" class="dev-card">
        <header class="card-head">
          <span class="dev-id">{{ d.id }}</span>
          <div class="dev-title">
            <h3>{{ d.name }}</h3>
            <p>{{ d.en }}</p>
          </div>
          <span class="kind" :class="d.kind === '矢量' ? 'k-vec' : 'k-sca'">{{ d.kind }}</span>
          <span v-if="d.recommend" class="rec">推荐</span>
        </header>

        <div class="meta">
          <div><label>输出量</label><span>{{ d.output }}</span></div>
          <div><label>最高采样</label><span>{{ d.bandwidth }}</span></div>
          <div><label>通信</label><span>{{ d.iface }}</span></div>
        </div>

        <div class="cap-block">
          <label>可视化能力</label>
          <ul>
            <li v-for="c in d.caps" :key="c">{{ c }}</li>
          </ul>
        </div>

        <div class="limit">
          <span class="limit-tag">局限</span>
          <span>{{ d.limit }}</span>
        </div>

        <div class="scene">
          <label>适用场景</label>
          <span>{{ d.scene }}</span>
        </div>
      </article>
      <div v-if="!filtered.length" class="empty">没有匹配的磁力设备</div>
    </div>

    <div class="table-wrap">
      <table class="dev-table">
        <colgroup>
          <col style="width: 168px" />
          <col style="width: 100px" />
          <col style="width: 150px" />
          <col style="width: 110px" />
          <col style="width: 160px" />
          <col style="width: 150px" />
          <col style="width: 240px" />
          <col style="width: 320px" />
        </colgroup>
        <thead>
          <tr>
            <th>设备</th>
            <th>测量类型</th>
            <th>输出量</th>
            <th>最高采样</th>
            <th>实时曲线</th>
            <th>矢量可视化</th>
            <th>适用场景</th>
            <th>主要局限</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="d in filtered" :key="d.id">
            <td class="name">{{ d.name }}</td>
            <td>
              <span class="kind" :class="d.kind === '矢量' ? 'k-vec' : 'k-sca'">{{ d.kind }}</span>
            </td>
            <td>{{ d.output }}</td>
            <td class="mono">{{ d.bandwidth }}</td>
            <td>{{ d.realtime }}</td>
            <td>{{ d.vector }}</td>
            <td class="muted">{{ d.scene }}</td>
            <td class="muted">{{ d.limit }}</td>
          </tr>
          <tr v-if="!filtered.length">
            <td colspan="8" class="empty">没有匹配的磁力设备</td>
          </tr>
        </tbody>
      </table>
    </div>
  </div>
</template>

<style scoped>
.mag-device-page {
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
.card-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(520px, 1fr));
  gap: 12px;
}
.dev-card {
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 14px 16px;
  border: 1px solid var(--hud-border, #1e3a5f);
  background: var(--hud-panel, #0c1018);
}
.dev-card:hover {
  border-color: rgba(0, 212, 255, 0.55);
}
.card-head {
  display: flex;
  align-items: center;
  gap: 10px;
}
.dev-id {
  font-family: var(--hud-mono, monospace);
  font-size: 11px;
  color: var(--hud-accent, #00d4ff);
  border: 1px solid rgba(0, 212, 255, 0.4);
  padding: 1px 6px;
}
.dev-title {
  flex: 1;
  min-width: 0;
}
.dev-title h3 {
  margin: 0;
  font-size: 14px;
  color: var(--hud-text, #e8f0fe);
}
.dev-title p {
  margin: 2px 0 0;
  font-size: 11px;
  color: var(--hud-muted, #6b8299);
}
.kind {
  font-size: 11px;
  padding: 1px 7px;
  border: 1px solid transparent;
  white-space: nowrap;
}
.k-vec {
  color: #00d4ff;
  border-color: rgba(0, 212, 255, 0.45);
  background: rgba(0, 212, 255, 0.08);
}
.k-sca {
  color: #f0a020;
  border-color: rgba(240, 160, 32, 0.45);
  background: rgba(240, 160, 32, 0.08);
}
.rec {
  font-size: 11px;
  color: #2ee6a8;
  border: 1px solid rgba(46, 230, 168, 0.45);
  background: rgba(46, 230, 168, 0.08);
  padding: 1px 7px;
  white-space: nowrap;
}
.meta {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 8px;
  padding: 8px 10px;
  border: 1px dashed rgba(0, 212, 255, 0.18);
}
.meta label,
.cap-block label,
.scene label {
  display: block;
  font-size: 11px;
  color: var(--hud-muted, #6b8299);
  margin-bottom: 3px;
}
.meta span {
  font-size: 12px;
  color: var(--hud-text, #e8f0fe);
}
.cap-block ul {
  margin: 0;
  padding-left: 16px;
  font-size: 12px;
  line-height: 1.7;
  color: #c3d4e6;
}
.cap-block li::marker {
  color: var(--hud-accent, #00d4ff);
}
.limit {
  display: flex;
  gap: 8px;
  align-items: flex-start;
  padding: 8px 10px;
  font-size: 12px;
  line-height: 1.6;
  color: #ffb4a2;
  border-left: 2px solid rgba(255, 120, 90, 0.6);
  background: rgba(255, 120, 90, 0.06);
}
.limit-tag {
  flex: none;
  font-size: 11px;
  color: #ff8f73;
  border: 1px solid rgba(255, 120, 90, 0.5);
  padding: 0 5px;
  line-height: 17px;
}
.scene {
  font-size: 12px;
  color: #c3d4e6;
}
.table-wrap {
  border: 1px solid var(--hud-border, #1e3a5f);
  background: var(--hud-panel, #0c1018);
  overflow-x: auto;
}
.dev-table {
  width: 100%;
  min-width: 1400px;
  border-collapse: collapse;
  table-layout: fixed;
  font-size: 12px;
}
.dev-table thead th {
  position: sticky;
  top: 0;
  z-index: 2;
  padding: 9px 10px;
  text-align: left;
  font-weight: 600;
  color: var(--hud-accent, #00d4ff);
  background: #101820;
  border-bottom: 1px solid rgba(0, 212, 255, 0.35);
  white-space: nowrap;
}
.dev-table tbody td {
  padding: 8px 10px;
  vertical-align: top;
  color: #c3d4e6;
  border-bottom: 1px solid rgba(255, 255, 255, 0.05);
  line-height: 1.6;
}
.dev-table tbody tr:hover td {
  background: rgba(0, 212, 255, 0.04);
}
.dev-table .name {
  color: var(--hud-text, #e8f0fe);
  font-weight: 600;
}
.dev-table .muted {
  color: var(--hud-muted, #8aa3bb);
}
.dev-table .mono {
  font-family: var(--hud-mono, monospace);
}
.empty {
  padding: 24px;
  text-align: center;
  font-size: 12px;
  color: var(--hud-muted, #6b8299);
}
</style>
