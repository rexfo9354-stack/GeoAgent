<script setup lang="ts">
import { computed, nextTick, onMounted, ref } from 'vue';
import { useRoute } from 'vue-router';
import { useVehicleLineage } from '@/composables/useVehicleLineage';

type FeatureKind = '矢量+总场' | '仅总场';

interface VehicleRow {
  id: string;
  type: string;
  platforms: string;
  sensors: string;
  mount: string;
  noise: string;
  features: string;
  featureKind: FeatureKind;
  processing: string;
}

/** 载具管理台账：五类载具的磁测配置与平台侧关键处理 */
const ROWS: VehicleRow[] = [
  {
    id: 'VEH-01',
    type: '航空载具',
    platforms: '固定翼、直升机、无人机',
    sensors: '光泵、磁通门',
    mount: '机尾探杆 / 吊舱拖曳',
    noise: '机身剩磁、涡流磁场',
    features: '总场强度、磁场梯度',
    featureKind: '仅总场',
    processing: '载体磁场补偿、磁场向上延拓 MSUC-UGMCOM'
  },
  {
    id: 'VEH-02',
    type: '水下载具',
    platforms: '科考船、AUV、潜艇',
    sensors: '光泵、磁通门',
    mount: '拖鱼拖曳 50–100 m',
    noise: '船体磁场、拖鱼摆动',
    features: '仅总场强度',
    featureKind: '仅总场',
    processing: '拖曳线缆位置修正、粒子滤波'
  },
  {
    id: 'VEH-03',
    type: '地面载具',
    platforms: '汽车、无人车、地面机器人',
    sensors: '磁通门',
    mount: '车顶悬臂刚性固定',
    noise: '车身金属、车载电器',
    features: '总场强度 + 三分量',
    featureKind: '矢量+总场',
    processing: '磁通门 9 参数标定、Huber-M 鲁棒匹配'
  },
  {
    id: 'VEH-04',
    type: '行人便携载具',
    platforms: '背包测绘、智能手机',
    sensors: 'MEMS 磁阻传感器',
    mount: '手持 / 手机内置',
    noise: '手机电路、建筑钢筋',
    features: '仅总场强度',
    featureKind: '仅总场',
    processing: 'PDR + 蓝牙多源融合、轨迹判别'
  },
  {
    id: 'VEH-05',
    type: '星载平台',
    platforms: '地磁探测卫星',
    sensors: '磁通门 + 标量磁强计',
    mount: '卫星伸杆伸出',
    noise: '卫星本体磁场',
    features: '矢量三分量、总场',
    featureKind: '矢量+总场',
    processing: 'IGRF 全球模型解算（不做局部匹配）'
  }
];

const route = useRoute();
const lineage = useVehicleLineage();

const keyword = ref('');
const kindFilter = ref<FeatureKind | undefined>(undefined);
const focusId = ref<string | null>(null);
const typeFilter = ref<string | null>(null);

const filtered = computed(() =>
  ROWS.filter((r) => {
    if (typeFilter.value && r.type !== typeFilter.value) return false;
    if (kindFilter.value && r.featureKind !== kindFilter.value) return false;
    if (keyword.value) {
      const k = keyword.value.toLowerCase();
      const hay = `${r.id} ${r.type} ${r.platforms} ${r.sensors} ${r.mount} ${r.noise} ${r.features} ${r.processing}`.toLowerCase();
      if (!hay.includes(k)) return false;
    }
    return true;
  })
);

const stats = computed(() => ({
  total: ROWS.length,
  vector: ROWS.filter((r) => r.featureKind === '矢量+总场').length,
  scalar: ROWS.filter((r) => r.featureKind === '仅总场').length,
  sensors: new Set(ROWS.flatMap((r) => r.sensors.split(/[、+]/).map((s) => s.trim()).filter(Boolean))).size
}));

async function applyQuery() {
  const id = typeof route.query.id === 'string' ? route.query.id : '';
  const type = typeof route.query.type === 'string' ? route.query.type : '';
  typeFilter.value = type || null;
  focusId.value = id || null;
  if (id) {
    await nextTick();
    const el = document.getElementById(`veh-row-${id}`);
    el?.scrollIntoView({ behavior: 'smooth', block: 'center' });
  }
}

onMounted(() => {
  void applyQuery();
});
</script>

<template>
  <div class="ledger-page">
    <header class="page-head">
      <div class="head-left">
        <h2>载具专题</h2>
        <p>按载具类别登记典型子平台、推荐磁力仪与安装方式，并给出核心干扰源、可用地磁特征量与平台侧关键处理</p>
      </div>
      <div class="head-stats">
        <span>载具类别 <b>{{ stats.total }}</b></span>
        <span>可测三分量 <b class="ok">{{ stats.vector }}</b></span>
        <span>仅总场 <b class="warn">{{ stats.scalar }}</b></span>
        <span>涉及磁力仪 <b>{{ stats.sensors }}</b> 类</span>
      </div>
    </header>

    <div class="lineage-bar">
      <span class="lb-label">业务串联</span>
      <el-button link type="primary" size="small" @click="lineage.toDevices()">终端管控</el-button>
      <el-button link type="primary" size="small" @click="lineage.toMagDevice()">磁力设备</el-button>
      <el-button link type="primary" size="small" @click="lineage.toTasks()">飞行任务</el-button>
      <el-button link type="primary" size="small" @click="lineage.toAlgo()">分析算法</el-button>
      <el-button link type="primary" size="small" @click="lineage.toProduction()">磁图生产</el-button>
      <el-button
        v-if="typeFilter || focusId"
        link
        size="small"
        @click="typeFilter = null; focusId = null; keyword = ''"
      >清除深链筛选</el-button>
    </div>

    <div class="toolbar">
      <el-input v-model="keyword" clearable placeholder="搜索载具 / 子平台 / 干扰 / 处理" style="width: 340px" />
      <el-select v-model="kindFilter" clearable placeholder="全部特征量" style="width: 170px">
        <el-option label="矢量 + 总场" value="矢量+总场" />
        <el-option label="仅总场" value="仅总场" />
      </el-select>
      <span class="count">共 {{ filtered.length }} 类载具</span>
      <span v-if="typeFilter" class="count">筛选类别：{{ typeFilter }}</span>
    </div>

    <div class="table-wrap">
      <table class="ledger-table">
        <colgroup>
          <col style="width: 66px" />
          <col style="width: 112px" />
          <col style="width: 170px" />
          <col style="width: 140px" />
          <col style="width: 170px" />
          <col style="width: 150px" />
          <col style="width: 160px" />
          <col style="width: 260px" />
          <col style="width: 200px" />
        </colgroup>
        <thead>
          <tr>
            <th>编号</th>
            <th>载具类别</th>
            <th>典型子平台</th>
            <th>推荐磁力仪</th>
            <th>安装方式</th>
            <th>核心干扰</th>
            <th>可用地磁特征量</th>
            <th>软件平台关键处理</th>
            <th>串联</th>
          </tr>
        </thead>
        <tbody>
          <tr
            v-for="r in filtered"
            :id="`veh-row-${r.id}`"
            :key="r.id"
            :class="{ focus: focusId === r.id }"
          >
            <td class="mono">{{ r.id }}</td>
            <td class="type">{{ r.type }}</td>
            <td>{{ r.platforms }}</td>
            <td class="sensor">{{ r.sensors }}</td>
            <td>{{ r.mount }}</td>
            <td class="noise">{{ r.noise }}</td>
            <td>
              <span class="feat" :class="r.featureKind === '矢量+总场' ? 'f-vec' : 'f-sca'">{{ r.features }}</span>
            </td>
            <td class="process">{{ r.processing }}</td>
            <td class="actions">
              <el-button
                link
                type="primary"
                size="small"
                @click="lineage.toMagDevice({ sensor: lineage.firstSensorKeyword(r.sensors) })"
              >磁力仪</el-button>
              <el-button
                link
                type="primary"
                size="small"
                @click="lineage.toDevices({ vehicleType: r.type })"
              >终端</el-button>
              <el-button
                link
                type="primary"
                size="small"
                @click="lineage.toAlgo({ q: r.processing.split(/[、,]/)[0]?.trim() })"
              >算法</el-button>
            </td>
          </tr>
          <tr v-if="!filtered.length">
            <td colspan="9" class="empty">没有匹配的载具类别</td>
          </tr>
        </tbody>
      </table>
    </div>
  </div>
</template>

<style scoped>
.ledger-page {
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
.lineage-bar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 4px 8px;
  padding: 6px 10px;
  border: 1px solid var(--hud-border, #1e3a5f);
  background: rgba(0, 212, 255, 0.04);
}
.lb-label {
  font-size: 12px;
  color: var(--hud-muted, #6b8299);
  margin-right: 4px;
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
.table-wrap {
  border: 1px solid var(--hud-border, #1e3a5f);
  background: var(--hud-panel, #0c1018);
  overflow-x: auto;
}
.ledger-table {
  width: 100%;
  min-width: 1560px;
  border-collapse: collapse;
  table-layout: fixed;
  font-size: 12px;
}
.ledger-table thead th {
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
.ledger-table tbody td {
  padding: 10px;
  vertical-align: top;
  color: #c3d4e6;
  border-bottom: 1px solid rgba(255, 255, 255, 0.05);
  line-height: 1.6;
}
.ledger-table tbody tr:hover td {
  background: rgba(0, 212, 255, 0.04);
}
.ledger-table tbody tr.focus td {
  background: rgba(0, 212, 255, 0.12);
  box-shadow: inset 0 0 0 1px rgba(0, 212, 255, 0.35);
}
.ledger-table .mono {
  font-family: var(--hud-mono, monospace);
  color: var(--hud-accent, #00d4ff);
}
.ledger-table .type {
  color: var(--hud-text, #e8f0fe);
  font-weight: 600;
}
.ledger-table .sensor {
  color: #8fd7ff;
}
.ledger-table .noise {
  color: #ffb4a2;
}
.ledger-table .process {
  color: #d8e6f3;
}
.ledger-table .actions {
  white-space: nowrap;
}
.feat {
  display: inline-block;
  padding: 1px 7px;
  border: 1px solid transparent;
  white-space: nowrap;
}
.f-vec {
  color: #00d4ff;
  border-color: rgba(0, 212, 255, 0.45);
  background: rgba(0, 212, 255, 0.08);
}
.f-sca {
  color: #f0a020;
  border-color: rgba(240, 160, 32, 0.45);
  background: rgba(240, 160, 32, 0.08);
}
.empty {
  padding: 24px;
  text-align: center;
  font-size: 12px;
  color: var(--hud-muted, #6b8299);
}
</style>
