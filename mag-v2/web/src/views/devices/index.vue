<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { listDevices } from '@/api/mag/device';
import type { MagDevice } from '@/api/mag/types';
import { usePagedList } from '@/composables/usePagedList';

const { loading, rows, total, query, load, search, reset } = usePagedList<MagDevice>(listDevices, {
  sn: undefined,
  model: undefined,
  onlineStatus: undefined,
  orderByColumn: 'id',
  isAsc: 'desc'
});

const detail = ref<MagDevice | null>(null);
const drawer = ref(false);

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
  detail.value = row;
  drawer.value = true;
}

onMounted(load);
</script>

<template>
  <div class="admin-page">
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
        </el-form-item>
      </el-form>
    </el-card>

    <el-card shadow="never">
      <template #header>
        <div class="admin-card-head">
          <span>终端台账</span>
          <span class="summary">
            共 <b>{{ total }}</b> 台 · 本页 在线/作业 <b class="ok">{{ summary.online }}</b> ·
            离线 <b class="muted">{{ summary.offline }}</b> · 故障 <b class="bad">{{ summary.fault }}</b>
          </span>
        </div>
      </template>

      <el-table v-loading="loading" :data="rows" stripe>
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
</style>
