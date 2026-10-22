<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { ackAlarm, listAlarms } from '@/api/mag/alarm';
import type { MagAlarm } from '@/api/mag/types';
import { usePagedList } from '@/composables/usePagedList';
import { confirmDelete, toastOk, toastErr } from '@/utils/admin';

const { loading, rows, total, query, load, search, reset } = usePagedList<MagAlarm>(listAlarms, {
  level: undefined,
  status: undefined,
  orderByColumn: 'id',
  isAsc: 'desc'
});

const LEVEL_OPTIONS = [
  { value: 'emergency', label: '紧急', tag: 'danger' },
  { value: 'critical', label: '严重', tag: 'danger' },
  { value: 'warning', label: '警告', tag: 'warning' },
  { value: 'info', label: '提示', tag: 'info' }
];
const levelMap = Object.fromEntries(LEVEL_OPTIONS.map((o) => [o.value, o]));
function levelText(v?: string) {
  return v ? levelMap[v]?.label ?? v : '—';
}
function levelTag(v?: string) {
  return (v ? levelMap[v]?.tag : 'info') as any;
}
function levelColor(v?: string) {
  return (v ? levelMap[v]?.tag : 'info') === 'danger' ? '#ff4d4f' : undefined;
}

const STATUS_OPTIONS = [
  { value: 'open', label: '未处理', tag: 'warning' },
  { value: 'acknowledged', label: '已确认', tag: 'success' },
  { value: 'closed', label: '已关闭', tag: 'info' }
];
const statusMap = Object.fromEntries(STATUS_OPTIONS.map((o) => [o.value, o]));
function statusText(v?: string) {
  return v ? statusMap[v]?.label ?? v : '—';
}
function statusTag(v?: string) {
  return (v ? statusMap[v]?.tag : 'info') as any;
}

const detail = ref<MagAlarm | null>(null);
const drawer = ref(false);

const summary = computed(() => {
  let open = 0;
  let acked = 0;
  let critical = 0;
  for (const r of rows.value) {
    if (r.status === 'open') open += 1;
    else if (r.status === 'acknowledged') acked += 1;
    if (r.level === 'critical' || r.level === 'emergency') critical += 1;
  }
  return { open, acked, critical };
});

async function onAck(row: MagAlarm) {
  const ok = await confirmDelete(`确认将告警 #${row.id} 标记为已处理？`);
  if (!ok) return;
  try {
    await ackAlarm(row.id);
    toastOk('告警已确认');
    if (detail.value?.id === row.id) detail.value = null;
    await load();
  } catch (e) {
    toastErr(e, '确认失败');
  }
}

function openDetail(row: MagAlarm) {
  detail.value = row;
  drawer.value = true;
}

onMounted(load);
</script>

<template>
  <div class="admin-page">
    <el-card shadow="never">
      <el-form class="admin-search" inline @submit.prevent>
        <el-form-item label="级别">
          <el-select v-model="query.level" clearable placeholder="全部" style="width: 130px">
            <el-option v-for="o in LEVEL_OPTIONS" :key="o.value" :label="o.label" :value="o.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="query.status" clearable placeholder="全部" style="width: 130px">
            <el-option v-for="o in STATUS_OPTIONS" :key="o.value" :label="o.label" :value="o.value" />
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
          <span>告警列表</span>
          <span class="summary">
            共 <b>{{ total }}</b> 条 · 本页 未处理 <b class="warn">{{ summary.open }}</b> ·
            已确认 <b class="ok">{{ summary.acked }}</b> · 严重及以上 <b class="bad">{{ summary.critical }}</b>
          </span>
        </div>
      </template>

      <el-table v-loading="loading" :data="rows" stripe>
        <el-table-column prop="id" label="ID" width="80" />
        <el-table-column label="级别" width="100">
          <template #default="{ row }">
            <el-tag size="small" :type="levelTag(row.level)" effect="dark" :color="levelColor(row.level)">
              {{ levelText(row.level) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="alarmType" label="类型" width="110">
          <template #default="{ row }">{{ row.alarmType || '—' }}</template>
        </el-table-column>
        <el-table-column prop="source" label="来源" width="150">
          <template #default="{ row }">{{ row.source || '—' }}</template>
        </el-table-column>
        <el-table-column prop="message" label="内容" min-width="240" show-overflow-tooltip />
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag size="small" :type="statusTag(row.status)" effect="light">{{ statusText(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="handler" label="处理人" width="100">
          <template #default="{ row }">{{ row.handler || '—' }}</template>
        </el-table-column>
        <el-table-column prop="handledAt" label="处理时间" width="170">
          <template #default="{ row }">{{ row.handledAt || '—' }}</template>
        </el-table-column>
        <el-table-column prop="createdAt" label="产生时间" width="170">
          <template #default="{ row }">{{ row.createdAt || '—' }}</template>
        </el-table-column>
        <el-table-column label="操作" width="130" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openDetail(row)">详情</el-button>
            <el-button
              v-if="row.status === 'open'"
              link
              type="success"
              @click="onAck(row)"
            >确认</el-button>
          </template>
        </el-table-column>
        <template #empty>暂无告警</template>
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

    <el-drawer v-model="drawer" title="告警详情" size="420px">
      <el-descriptions v-if="detail" :column="1" border>
        <el-descriptions-item label="ID">{{ detail.id }}</el-descriptions-item>
        <el-descriptions-item label="级别">
          <el-tag size="small" :type="levelTag(detail.level)" effect="dark">{{ levelText(detail.level) }}</el-tag>
        </el-descriptions-item>
        <el-descriptions-item label="类型">{{ detail.alarmType || '—' }}</el-descriptions-item>
        <el-descriptions-item label="来源">{{ detail.source || '—' }}</el-descriptions-item>
        <el-descriptions-item label="内容">{{ detail.message || '—' }}</el-descriptions-item>
        <el-descriptions-item label="状态">{{ statusText(detail.status) }}</el-descriptions-item>
        <el-descriptions-item label="处理人">{{ detail.handler || '—' }}</el-descriptions-item>
        <el-descriptions-item label="处理时间">{{ detail.handledAt || '—' }}</el-descriptions-item>
        <el-descriptions-item label="关联设备">{{ detail.deviceId ?? '—' }}</el-descriptions-item>
        <el-descriptions-item label="关联任务">{{ detail.missionId ?? '—' }}</el-descriptions-item>
        <el-descriptions-item label="产生时间">{{ detail.createdAt || '—' }}</el-descriptions-item>
      </el-descriptions>
      <div class="drawer-foot">
        <el-button
          v-if="detail && detail.status === 'open'"
          type="primary"
          @click="detail && onAck(detail)"
        >标记为已处理</el-button>
      </div>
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
.summary .warn {
  color: var(--hud-yellow);
}
.summary .bad {
  color: var(--hud-red);
}
.drawer-foot {
  margin-top: 16px;
}
</style>
