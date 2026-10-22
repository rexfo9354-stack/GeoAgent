<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { ElMessage } from 'element-plus';
import PageHead from '@/components/PageHead.vue';
import { fetchPythonBootstrap } from '@/api/mag/algo';

interface PyWorker {
  id: number;
  worker_code?: string;
  host?: string;
  cpu_pct?: string | number | null;
  mem_pct?: string | number | null;
  gpu_pct?: string | number | null;
  task_count?: number;
  status?: string;
  last_heartbeat?: string | null;
}

interface AlgoTask {
  id: number;
  task_type?: string;
  status?: string;
  progress?: number;
  shard_total?: number;
  shard_done?: number;
  priority?: number;
  created_by?: string | null;
}

const loading = ref(false);
const workers = ref<PyWorker[]>([]);
const tasks = ref<AlgoTask[]>([]);

const stats = computed(() => {
  let busy = 0;
  let idle = 0;
  for (const w of workers.value) {
    if (w.status === 'busy') busy += 1;
    else idle += 1;
  }
  return [
    { label: 'Worker 总数', value: workers.value.length },
    { label: '忙碌', value: busy, tone: 'warn' as const },
    { label: '空闲', value: idle, tone: 'ok' as const },
    { label: '队列任务', value: tasks.value.length }
  ];
});

const queued = computed(() =>
  tasks.value.filter((t) => t.status === 'PENDING' || t.status === 'RUNNING' || t.status === 'RETRYING')
);

async function load() {
  loading.value = true;
  try {
    const res = await fetchPythonBootstrap();
    const d = (res.data ?? {}) as { algoTasks?: AlgoTask[]; workers?: PyWorker[] };
    workers.value = d.workers ?? [];
    tasks.value = d.algoTasks ?? [];
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '加载失败');
  } finally {
    loading.value = false;
  }
}

function pct(v?: string | number | null) {
  if (v == null || v === '') return 0;
  const n = Number(v);
  return Number.isNaN(n) ? 0 : Math.max(0, Math.min(100, n));
}
function barColor(v: number) {
  if (v >= 85) return '#ff4d4f';
  if (v >= 65) return '#faad14';
  return '#52c41a';
}
function workerStatusTag(s?: string) {
  return s === 'busy' ? 'warning' : s === 'idle' ? 'success' : s === 'offline' ? 'info' : 'info';
}

const statusMap: Record<string, { label: string; tag: 'primary' | 'success' | 'info' | 'warning' | 'danger' }> = {
  PENDING: { label: '排队中', tag: 'info' },
  RUNNING: { label: '执行中', tag: 'success' },
  RETRYING: { label: '重试中', tag: 'warning' },
  SUCCEEDED: { label: '已完成', tag: 'success' },
  FAILED: { label: '失败', tag: 'danger' },
  ABORTED: { label: '已中止', tag: 'info' }
};

onMounted(load);
</script>

<template>
  <div class="admin-page">
    <PageHead :stats="stats">
      <template #actions>
        <el-button :loading="loading" @click="load">刷新</el-button>
      </template>
    </PageHead>

    <el-card shadow="never" v-loading="loading">
      <template #header>
        <div class="admin-card-head">
          <span>Worker 节点</span>
          <span class="summary">共 <b>{{ workers.length }}</b> 个</span>
        </div>
      </template>
      <div class="worker-grid">
        <div v-for="w in workers" :key="w.id" class="worker-card">
          <div class="wc-head">
            <div>
              <div class="wc-code">{{ w.worker_code }}</div>
              <div class="wc-host">{{ w.host || '—' }}</div>
            </div>
            <el-tag size="small" :type="workerStatusTag(w.status)" effect="light">
              {{ w.status === 'busy' ? '忙碌' : w.status === 'idle' ? '空闲' : w.status }}
            </el-tag>
          </div>
          <div class="wc-metrics">
            <div class="wm-row">
              <span class="wm-label">CPU</span>
              <el-progress :percentage="pct(w.cpu_pct)" :stroke-width="7" :color="barColor(pct(w.cpu_pct))" :show-text="false" style="flex:1" />
              <span class="wm-val">{{ pct(w.cpu_pct).toFixed(0) }}%</span>
            </div>
            <div class="wm-row">
              <span class="wm-label">MEM</span>
              <el-progress :percentage="pct(w.mem_pct)" :stroke-width="7" :color="barColor(pct(w.mem_pct))" :show-text="false" style="flex:1" />
              <span class="wm-val">{{ pct(w.mem_pct).toFixed(0) }}%</span>
            </div>
            <div class="wm-row" v-if="w.gpu_pct != null">
              <span class="wm-label">GPU</span>
              <el-progress :percentage="pct(w.gpu_pct)" :stroke-width="7" :color="barColor(pct(w.gpu_pct))" :show-text="false" style="flex:1" />
              <span class="wm-val">{{ pct(w.gpu_pct).toFixed(0) }}%</span>
            </div>
          </div>
          <div class="wc-foot">
            <span>承载任务 <b>{{ w.task_count ?? 0 }}</b></span>
            <span class="wc-hb">{{ w.last_heartbeat || '—' }}</span>
          </div>
        </div>
        <div v-if="!workers.length" class="worker-empty">暂无 Worker 在线</div>
      </div>
    </el-card>

    <el-card shadow="never">
      <template #header>
        <div class="admin-card-head">
          <span>任务队列</span>
          <span class="summary">进行中 <b>{{ queued.length }}</b> / 共 {{ tasks.length }}</span>
        </div>
      </template>
      <el-table v-loading="loading" :data="tasks" stripe size="small">
        <el-table-column prop="id" label="任务ID" width="86" />
        <el-table-column label="算法" min-width="130">
          <template #default="{ row }"><span class="mono">{{ row.task_type }}</span></template>
        </el-table-column>
        <el-table-column label="优先级" width="80">
          <template #default="{ row }">{{ row.priority ?? '—' }}</template>
        </el-table-column>
        <el-table-column label="分片" width="110">
          <template #default="{ row }">{{ row.shard_done ?? 0 }}/{{ row.shard_total ?? 0 }}</template>
        </el-table-column>
        <el-table-column label="进度" width="150">
          <template #default="{ row }">
            <el-progress
              :percentage="Math.max(0, Math.min(100, Number(row.progress ?? 0)))"
              :stroke-width="8"
              :show-text="false"
            />
          </template>
        </el-table-column>
        <el-table-column label="状态" width="106">
          <template #default="{ row }">
            <el-tag size="small" :type="(statusMap[row.status] || { tag: 'info' }).tag" effect="light">
              {{ (statusMap[row.status] || { label: row.status }).label }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="created_by" label="提交人" width="110">
          <template #default="{ row }">{{ row.created_by || '—' }}</template>
        </el-table-column>
        <template #empty>暂无任务</template>
      </el-table>
    </el-card>
  </div>
</template>

<style scoped>
.worker-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(280px, 1fr));
  gap: 12px;
}
.worker-card {
  border: 1px solid var(--hud-border);
  border-radius: 8px;
  padding: 12px 14px;
  background: var(--hud-panel2);
}
.wc-head {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  margin-bottom: 10px;
}
.wc-code {
  font-weight: 600;
  font-size: 13px;
  color: var(--hud-text);
}
.wc-host {
  font-size: 11px;
  color: var(--hud-muted);
  font-family: ui-monospace, monospace;
  margin-top: 2px;
}
.wc-metrics {
  display: flex;
  flex-direction: column;
  gap: 6px;
}
.wm-row {
  display: flex;
  align-items: center;
  gap: 8px;
}
.wm-label {
  font-size: 11px;
  color: var(--hud-muted);
  width: 32px;
}
.wm-val {
  font-size: 11px;
  color: var(--el-text-color-regular);
  width: 34px;
  text-align: right;
}
.wc-foot {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-top: 10px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
.wc-foot b {
  color: var(--hud-accent);
}
.wc-hb {
  font-size: 11px;
  color: var(--hud-muted);
}
.worker-empty {
  color: var(--hud-muted);
  font-size: 13px;
  padding: 20px 0;
  text-align: center;
}
.mono {
  font-family: ui-monospace, monospace;
  color: var(--hud-accent);
}
.summary {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
.summary b {
  color: var(--hud-accent);
}
</style>
