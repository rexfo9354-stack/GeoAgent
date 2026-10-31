<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref, watch } from 'vue';
import { useRoute } from 'vue-router';
import { listDevices } from '@/api/mag/device';
import { fetchMonitorPositions } from '@/api/mag/monitor';
import type { MagDevice } from '@/api/mag/types';
import { usePagedList } from '@/composables/usePagedList';
import { useVehicleLineage } from '@/composables/useVehicleLineage';
import TaskGisScene, { type GisSceneItem } from '../tasks/TaskGisScene.vue';

const route = useRoute();
const vehicleLineage = useVehicleLineage();
const vehicleTypeHint = ref<string | null>(null);

const { loading, rows, total, query, load, search, reset } = usePagedList<MagDevice>(listDevices, {
  sn: undefined,
  model: undefined,
  onlineStatus: undefined,
  orderByColumn: 'id',
  isAsc: 'desc'
});

const detail = ref<MagDevice | null>(null);
const drawer = ref(false);
const activeId = ref<number | null>(null);
const userPicked = ref(false);

type DeviceFix = { lon: number; lat: number; gnssFix?: number; ts?: string };
const fixes = ref<Record<string, DeviceFix>>({});
let fixTimer = 0;

const ONLINE_COLOR: Record<string, string> = {
  ONLINE: '#3fb950',
  BUSY: '#d29922',
  OFFLINE: '#6e7681',
  FAULT: '#f85149',
  REGISTERED: '#58a6ff',
  UPDATING: '#d29922'
};

function deviceFix(row: MagDevice) {
  const sn = String(row.sn || '').trim().toUpperCase();
  return sn ? fixes.value[sn] ?? null : null;
}

async function loadFixes() {
  try {
    const res = await fetchMonitorPositions();
    const next: Record<string, DeviceFix> = {};
    for (const raw of res.data?.devices ?? []) {
      const d = raw as Record<string, unknown>;
      const sn = String(d.deviceSn ?? d.sn ?? '').trim().toUpperCase();
      const lat = Number(d.lat);
      const lon = Number(d.lon);
      if (!sn || !Number.isFinite(lat) || !Number.isFinite(lon)) continue;
      if (Math.abs(lat) < 1e-6 && Math.abs(lon) < 1e-6) continue;
      const fix = Number(d.gnssFix);
      next[sn] = {
        lon,
        lat,
        gnssFix: Number.isFinite(fix) ? fix : undefined,
        ts: d.ts != null && d.ts !== '' ? String(d.ts) : undefined
      };
    }
    fixes.value = next;
  } catch {
    /* 台账仍可用；没有定位时场景不画点 */
  }
}

const ONLINE_OPTIONS = [
  { value: 'ONLINE', label: '在线', tag: 'success' },
  { value: 'OFFLINE', label: '离线', tag: 'info' },
  { value: 'BUSY', label: '作业中', tag: 'warning' },
  { value: 'FAULT', label: '故障', tag: 'danger' },
  { value: 'REGISTERED', label: '已注册', tag: 'primary' },
  { value: 'UPDATING', label: '升级中', tag: 'warning' }
];

const onlineMap = Object.fromEntries(ONLINE_OPTIONS.map((o) => [o.value, o]));

function onlineText(v?: string) {
  return v ? onlineMap[v]?.label ?? v : '—';
}
function onlineTag(v?: string) {
  return (v ? onlineMap[v]?.tag : 'info') as any;
}

const statusMap: Record<string, { label: string; tag: string }> = {
  active: { label: '启用', tag: 'success' },
  inactive: { label: '停用', tag: 'info' },
  maintenance: { label: '维护', tag: 'warning' },
  retired: { label: '退役', tag: 'info' }
};
function statusText(v?: string) {
  return v ? statusMap[v]?.label ?? v : '—';
}
function statusTag(v?: string) {
  return (v ? statusMap[v]?.tag : 'info') as any;
}

const summary = computed(() => {
  let online = 0;
  let fault = 0;
  let offline = 0;
  for (const r of rows.value) {
    if (r.onlineStatus === 'ONLINE' || r.onlineStatus === 'BUSY') online += 1;
    else if (r.onlineStatus === 'FAULT') fault += 1;
    else if (r.onlineStatus === 'OFFLINE') offline += 1;
  }
  return { online, fault, offline };
});

function batteryOf(v?: number | string | null) {
  if (v === null || v === undefined || v === '') return null;
  const n = Number(v);
  if (Number.isNaN(n)) return null;
  return Math.max(0, Math.min(100, n));
}
function batteryColor(v: number | null) {
  if (v === null) return '#909399';
  if (v <= 20) return '#ff4d4f';
  if (v <= 50) return '#faad14';
  return '#52c41a';
}

function openDetail(row: MagDevice) {
  userPicked.value = true;
  activeId.value = row.id;
  detail.value = row;
  drawer.value = true;
}

function pickDevice(row: MagDevice) {
  userPicked.value = true;
  activeId.value = row.id;
}

function pickFromScene(id: number) {
  userPicked.value = true;
  activeId.value = id;
}

watch([rows, fixes], () => {
  const list = rows.value;
  const still = list.some((row) => row.id === activeId.value);
  if (userPicked.value && still) return;
  if (!still) userPicked.value = false;
  const hit = list.find((row) => deviceFix(row)) ?? list[0];
  activeId.value = hit?.id ?? null;
});

const sceneItems = computed<GisSceneItem[]>(() =>
  rows.value.map((row) => {
    const fix = deviceFix(row);
    const battery = batteryOf(row.battery);
    const place = fix ? `${fix.lon.toFixed(5)}, ${fix.lat.toFixed(5)}` : '暂无定位';
    return {
      id: row.id,
      title: row.sn || `终端 ${row.id}`,
      code: row.model || '—',
      status: row.onlineStatus,
      statusLabel: onlineText(row.onlineStatus),
      statusTag: onlineTag(row.onlineStatus),
      typeLabel: statusText(row.status),
      heightLayer: place,
      point: fix ? { lon: fix.lon, lat: fix.lat } : null,
      color: ONLINE_COLOR[row.onlineStatus || ''] || '#8b949e',
      meta: `电量 ${battery !== null ? battery + '%' : '—'} · 信号 ${row.signalQuality ?? '—'} · 上报 ${row.lastSeen || fix?.ts || '—'}`,
      gisQuery: fix && row.sn ? { view: 'monitor', sn: row.sn } : null
    };
  })
);

const activeDevice = computed(() => rows.value.find((row) => row.id === activeId.value) ?? null);

onMounted(() => {
  const vt = typeof route.query.vehicleType === 'string' ? route.query.vehicleType : '';
  vehicleTypeHint.value = vt || null;
  void load();
  void loadFixes();
  fixTimer = window.setInterval(() => void loadFixes(), 12000);
});

onUnmounted(() => {
  if (fixTimer) window.clearInterval(fixTimer);
});
</script>

<template>
  <div class="admin-page">
    <el-alert
      v-if="vehicleTypeHint"
      type="info"
      :closable="true"
      show-icon
      style="margin-bottom: 12px"
      :title="`来自载具专题：${vehicleTypeHint}`"
      @close="vehicleTypeHint = null"
    >
      <template #default>
        终端资产按 SN 管理，载具类别为决策卡约束。
        <el-button
          link
          type="primary"
          @click="vehicleLineage.toLedger({ type: vehicleTypeHint })"
        >返回载具专题</el-button>
      </template>
    </el-alert>

    <el-card shadow="never">
      <el-form class="admin-search" inline @submit.prevent>
        <el-form-item label="SN">
          <el-input v-model="query.sn" clearable placeholder="精确匹配，如 UAV-001" style="width: 180px" @keyup.enter="search" />
        </el-form-item>
        <el-form-item label="型号">
          <el-input v-model="query.model" clearable placeholder="模糊匹配" style="width: 160px" @keyup.enter="search" />
        </el-form-item>
        <el-form-item label="在线状态">
          <el-select v-model="query.onlineStatus" clearable placeholder="全部" style="width: 140px">
            <el-option v-for="o in ONLINE_OPTIONS" :key="o.value" :label="o.label" :value="o.value" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="search">搜索</el-button>
          <el-button @click="reset">重置</el-button>
          <el-button @click="vehicleLineage.toLedger()">载具专题</el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <div class="task-split">
    <el-card shadow="never" class="task-list">
      <template #header>
        <div class="admin-card-head">
          <span>终端台账</span>
          <span class="summary">
            共 <b>{{ total }}</b> 台 · 本页 在线/作业 <b class="ok">{{ summary.online }}</b> ·
            离线 <b class="muted">{{ summary.offline }}</b> · 故障 <b class="bad">{{ summary.fault }}</b>
            · 点一行，场景定位终端
          </span>
        </div>
      </template>

      <el-table
        v-loading="loading"
        :data="rows"
        stripe
        row-key="id"
        highlight-current-row
        :current-row-key="activeId ?? undefined"
        @row-click="pickDevice"
      >
        <el-table-column prop="id" label="ID" width="80" />
        <el-table-column prop="sn" label="SN" width="140" />
        <el-table-column prop="model" label="型号" width="130" />
        <el-table-column label="在线状态" width="110">
          <template #default="{ row }">
            <el-tag size="small" :type="onlineTag(row.onlineStatus)" effect="light">
              {{ onlineText(row.onlineStatus) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag size="small" :type="statusTag(row.status)" effect="plain">
              {{ statusText(row.status) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="电量" width="140">
          <template #default="{ row }">
            <el-progress
              v-if="batteryOf(row.battery) !== null"
              :percentage="batteryOf(row.battery)!"
              :stroke-width="10"
              :color="batteryColor(batteryOf(row.battery))"
            />
            <span v-else class="muted">—</span>
          </template>
        </el-table-column>
        <el-table-column label="信号" width="100">
          <template #default="{ row }">
            <span v-if="row.signalQuality != null">{{ row.signalQuality }}</span>
            <span v-else class="muted">—</span>
          </template>
        </el-table-column>
        <el-table-column prop="fwVersion" label="固件" width="100">
          <template #default="{ row }">{{ row.fwVersion || '—' }}</template>
        </el-table-column>
        <el-table-column prop="lastSeen" label="最后上报" min-width="165">
          <template #default="{ row }">{{ row.lastSeen || '—' }}</template>
        </el-table-column>
        <el-table-column label="操作" width="90" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openDetail(row)">详情</el-button>
          </template>
        </el-table-column>
        <template #empty>暂无设备</template>
      </el-table>

      <div class="admin-pager">
        <el-pagination
          v-model:current-page="query.pageNum"
          v-model:page-size="query.pageSize"
          :total="total"
          :page-sizes="[10, 20, 50]"
          layout="total, sizes, prev, pager, next"
          @current-change="load"
          @size-change="search"
        />
      </div>
    </el-card>

    <TaskGisScene
      class="task-scene"
      title="终端场景"
      locate-label="台有定位的终端"
      metric-label="位置"
      full-label="在实时监控中定位"
      empty-text="点左侧终端，或点地图上的终端。有定位的终端会同时出现在二维和三维场景里。"
      :items="sceneItems"
      :selected-id="activeId"
      @select="pickFromScene"
    >
      <template #actions>
        <el-button v-if="activeDevice" size="small" @click="openDetail(activeDevice)">详情</el-button>
      </template>
    </TaskGisScene>
    </div>

    <el-drawer v-model="drawer" title="终端详情" size="420px">
      <el-descriptions v-if="detail" :column="1" border>
        <el-descriptions-item label="ID">{{ detail.id }}</el-descriptions-item>
        <el-descriptions-item label="SN">{{ detail.sn || '—' }}</el-descriptions-item>
        <el-descriptions-item label="型号">{{ detail.model || '—' }}</el-descriptions-item>
        <el-descriptions-item label="在线状态">
          <el-tag size="small" :type="onlineTag(detail.onlineStatus)">{{ onlineText(detail.onlineStatus) }}</el-tag>
        </el-descriptions-item>
        <el-descriptions-item label="状态">{{ statusText(detail.status) }}</el-descriptions-item>
        <el-descriptions-item label="电量">
          {{ batteryOf(detail.battery) !== null ? batteryOf(detail.battery) + '%' : '—' }}
        </el-descriptions-item>
        <el-descriptions-item label="信号质量">{{ detail.signalQuality ?? '—' }}</el-descriptions-item>
        <el-descriptions-item label="硬件版本">{{ detail.hardwareVersion || '—' }}</el-descriptions-item>
        <el-descriptions-item label="固件版本">{{ detail.fwVersion || '—' }}</el-descriptions-item>
        <el-descriptions-item label="磁图版本">{{ detail.mapVersion || '—' }}</el-descriptions-item>
        <el-descriptions-item label="证书SN">{{ detail.certSn || '—' }}</el-descriptions-item>
        <el-descriptions-item label="最后上报">{{ detail.lastSeen || '—' }}</el-descriptions-item>
        <el-descriptions-item label="创建时间">{{ detail.createdAt || '—' }}</el-descriptions-item>
        <el-descriptions-item label="更新时间">{{ detail.updatedAt || '—' }}</el-descriptions-item>
      </el-descriptions>
    </el-drawer>
  </div>
</template>

<style scoped>
.summary {
  font-size: 12px;
  font-weight: 400;
  color: var(--el-text-color-secondary);
}
.summary b {
  font-weight: 600;
}
.summary .ok {
  color: var(--hud-green);
}
.summary .bad {
  color: var(--hud-red);
}
.summary .muted {
  color: var(--el-text-color-secondary);
}
.muted {
  color: var(--el-text-color-secondary);
}
.task-split {
  display: grid;
  grid-template-columns: minmax(0, 1.15fr) minmax(420px, 0.9fr);
  gap: 8px;
  min-height: calc(100vh - 250px);
  align-items: stretch;
}
.task-list {
  min-width: 0;
  min-height: 0;
}
.task-list :deep(.el-card__body) {
  min-height: 0;
}
.task-scene {
  height: calc(100vh - 250px);
  min-height: 640px;
}
@media (max-width: 1200px) {
  .task-split {
    grid-template-columns: 1fr;
  }
  .task-scene {
    min-height: 720px;
  }
}
</style>
