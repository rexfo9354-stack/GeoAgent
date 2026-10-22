<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { ElMessage } from 'element-plus';
import PageHead from '@/components/PageHead.vue';
import { listAuditLogs } from '@/api/mag/audit';
import type { MagAuditLog } from '@/api/mag/types';

const loading = ref(false);
const rows = ref<MagAuditLog[]>([]);
const total = ref(0);
const query = ref<Record<string, unknown>>({
  pageNum: 1,
  pageSize: 20,
  action: undefined,
  subjectType: undefined,
  operator: undefined
});

const ACTION_MAP: Record<string, { label: string; tag: 'primary' | 'success' | 'info' | 'warning' | 'danger' }> = {
  'alarm.update': { label: '告警更新', tag: 'warning' },
  'alarm.ack': { label: '告警确认', tag: 'success' },
  'mission.create': { label: '任务创建', tag: 'primary' },
  'mission.update': { label: '任务更新', tag: 'primary' },
  'mission.publish': { label: '任务发布', tag: 'success' },
  'mission.dispatch': { label: '任务下发', tag: 'primary' },
  'mission.cancel': { label: '任务取消', tag: 'danger' },
  'device.update': { label: '设备更新', tag: 'primary' },
  'device.delete': { label: '设备删除', tag: 'danger' },
  'user.login': { label: '用户登录', tag: 'info' },
  'user.logout': { label: '用户登出', tag: 'info' }
};

function actionLabel(a?: string) {
  return a ? ACTION_MAP[a]?.label ?? a : '—';
}
function actionTag(a?: string) {
  return (a ? ACTION_MAP[a]?.tag : 'info') as 'primary' | 'success' | 'info' | 'warning' | 'danger';
}

const stats = computed(() => {
  const set = new Set(rows.value.map((r) => r.operator).filter(Boolean));
  return [
    { label: '日志总数', value: total.value },
    { label: '本页操作人', value: set.size },
    { label: '本页记录', value: rows.value.length }
  ];
});

async function load() {
  loading.value = true;
  try {
    const res = await listAuditLogs({ ...(query.value as Record<string, string | number>) });
    rows.value = res.data.rows ?? [];
    total.value = res.data.total ?? 0;
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '加载失败');
  } finally {
    loading.value = false;
  }
}
function search() {
  query.value.pageNum = 1;
  return load();
}
function reset() {
  query.value = { pageNum: 1, pageSize: 20, action: undefined, subjectType: undefined, operator: undefined };
  return load();
}

const detail = ref<MagAuditLog | null>(null);
const drawer = ref(false);
function openDetail(row: MagAuditLog) {
  detail.value = row;
  drawer.value = true;
}
function prettyDetail(s?: string) {
  if (!s) return '—';
  try {
    return JSON.stringify(JSON.parse(s), null, 2);
  } catch {
    return s;
  }
}

onMounted(load);
</script>

<template>
  <div class="admin-page">
    <PageHead :stats="stats">
      <template #actions>
        <el-button :loading="loading" @click="load">刷新</el-button>
      </template>
    </PageHead>

    <el-card shadow="never">
      <el-form class="admin-search" inline @submit.prevent>
        <el-form-item label="动作">
          <el-select v-model="query.action" clearable filterable placeholder="全部" style="width: 170px">
            <el-option v-for="(v, k) in ACTION_MAP" :key="k" :label="v.label" :value="k" />
          </el-select>
        </el-form-item>
        <el-form-item label="主体类型">
          <el-select v-model="query.subjectType" clearable placeholder="全部" style="width: 140px">
            <el-option label="告警" value="alarm" />
            <el-option label="任务" value="mission" />
            <el-option label="设备" value="device" />
            <el-option label="用户" value="user" />
          </el-select>
        </el-form-item>
        <el-form-item label="操作人">
          <el-input v-model="query.operator" clearable placeholder="如 admin" style="width: 140px" @keyup.enter="search" />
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
          <span>操作日志</span>
          <span class="summary">共 <b>{{ total }}</b> 条</span>
        </div>
      </template>

      <el-table v-loading="loading" :data="rows" stripe>
        <el-table-column prop="id" label="ID" width="70" />
        <el-table-column label="动作" width="120">
          <template #default="{ row }">
            <el-tag size="small" :type="actionTag(row.action)" effect="light">{{ actionLabel(row.action) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="subjectType" label="主体" width="100">
          <template #default="{ row }">{{ row.subjectType || '—' }}</template>
        </el-table-column>
        <el-table-column prop="resource" label="资源" width="130" show-overflow-tooltip />
        <el-table-column prop="operator" label="操作人" width="110" />
        <el-table-column prop="ts" label="时间" min-width="165" />
        <el-table-column prop="detail" label="详情" min-width="200" show-overflow-tooltip>
          <template #default="{ row }">{{ row.detail || '—' }}</template>
        </el-table-column>
        <el-table-column label="操作" width="80" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openDetail(row)">详情</el-button>
          </template>
        </el-table-column>
        <template #empty>暂无审计日志</template>
      </el-table>

      <div class="admin-pager">
        <el-pagination
          v-model:current-page="query.pageNum"
          v-model:page-size="query.pageSize"
          :total="total"
          :page-sizes="[20, 50, 100]"
          layout="total, sizes, prev, pager, next"
          @current-change="load"
          @size-change="search"
        />
      </div>
    </el-card>

    <el-drawer v-model="drawer" title="日志详情" size="520px">
      <el-descriptions v-if="detail" :column="1" border>
        <el-descriptions-item label="ID">{{ detail.id }}</el-descriptions-item>
        <el-descriptions-item label="动作">
          <el-tag size="small" :type="actionTag(detail.action)">{{ actionLabel(detail.action) }}</el-tag>
        </el-descriptions-item>
        <el-descriptions-item label="原始动作">{{ detail.action || '—' }}</el-descriptions-item>
        <el-descriptions-item label="主体类型">{{ detail.subjectType || '—' }}</el-descriptions-item>
        <el-descriptions-item label="资源">{{ detail.resource || '—' }}</el-descriptions-item>
        <el-descriptions-item label="操作人">{{ detail.operator || '—' }}</el-descriptions-item>
        <el-descriptions-item label="时间">{{ detail.ts || '—' }}</el-descriptions-item>
      </el-descriptions>
      <div class="detail-block">
        <div class="db-title">详情载荷</div>
        <pre class="detail-pre">{{ prettyDetail(detail?.detail) }}</pre>
      </div>
    </el-drawer>
  </div>
</template>

<style scoped>
.summary {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
.summary b {
  color: var(--hud-accent);
}
.detail-block {
  margin-top: 16px;
}
.db-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--el-text-color-regular);
  margin-bottom: 8px;
}
.detail-pre {
  background: var(--hud-panel);
  border-radius: 6px;
  padding: 10px 12px;
  font-size: 12px;
  color: var(--el-text-color-regular);
  font-family: ui-monospace, monospace;
  white-space: pre-wrap;
  word-break: break-all;
  margin: 0;
  max-height: 300px;
  overflow: auto;
}
</style>
