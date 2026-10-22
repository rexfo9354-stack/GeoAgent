<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { ElMessage } from 'element-plus';
import PageHead from '@/components/PageHead.vue';
import { fetchAlgoBootstrap, listAlgoTasks, fetchAlgoShards, fetchAlgoQualityReport } from '@/api/mag/algo';
import { PROD_STATUS, PROD_STAGE, dictOf, textOf } from '@/config/biz-dict';

interface AlgoTask {
  id: number;
  task_type?: string;
  prod_job_id?: number | null;
  mission_id?: number | null;
  priority?: number;
  status?: string;
  progress?: number;
  shard_total?: number;
  shard_done?: number;
  result_key?: string | null;
  retry_count?: number;
  error_msg?: string | null;
  created_by?: string | null;
  created_at?: string;
  updated_at?: string;
}

interface AlgoLib {
  id: number;
  code?: string;
  name?: string;
  module?: string;
  version?: string;
  status?: string;
  description?: string;
}

const loading = ref(false);
const tasks = ref<AlgoTask[]>([]);
const libs = ref<AlgoLib[]>([]);

const stats = computed(() => {
  let run = 0;
  let fail = 0;
  let done = 0;
  for (const t of tasks.value) {
    if (t.status === 'RUNNING' || t.status === 'RETRYING') run += 1;
    else if (t.status === 'FAILED') fail += 1;
    else if (t.status === 'SUCCEEDED') done += 1;
  }
  return [
    { label: '算法任务', value: tasks.value.length },
    { label: '算法库', value: libs.value.length },
    { label: '运行中', value: run, tone: 'ok' as const },
    { label: '失败', value: fail, tone: fail ? ('bad' as const) : ('default' as const) },
    { label: '已完成', value: done }
  ];
});

async function load() {
  loading.value = true;
  try {
    const [bs, tl] = await Promise.all([fetchAlgoBootstrap(), listAlgoTasks({})]);
    const b = (bs.data ?? {}) as { pipeline?: AlgoLib[] };
    libs.value = (b.pipeline ?? []) as AlgoLib[];
    const t = (tl.data ?? {}) as { tasks?: AlgoTask[] };
    tasks.value = t.tasks ?? [];
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '加载失败');
  } finally {
    loading.value = false;
  }
}

/* 分片抽屉 */
const shardVisible = ref(false);
const shardLoading = ref(false);
const shards = ref<Record<string, unknown>[]>([]);
const shardTask = ref<AlgoTask | null>(null);
async function openShards(row: AlgoTask) {
  shardTask.value = row;
  shardVisible.value = true;
  shardLoading.value = true;
  shards.value = [];
  try {
    const res = await fetchAlgoShards(row.id);
    shards.value = (res.data as unknown as Record<string, unknown>[]) ?? [];
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '加载分片失败');
  } finally {
    shardLoading.value = false;
  }
}

/* 质量报告 */
const qcVisible = ref(false);
const qcLoading = ref(false);
const qc = ref<Record<string, unknown> | null>(null);
const qcTask = ref<AlgoTask | null>(null);
async function openQuality(row: AlgoTask) {
  qcTask.value = row;
  qcVisible.value = true;
  qcLoading.value = true;
  qc.value = null;
  try {
    const res = await fetchAlgoQualityReport(row.id);
    qc.value = res.data ?? {};
  } catch (e) {
    qc.value = { error: e instanceof Error ? e.message : '无质量报告' };
  } finally {
    qcLoading.value = false;
  }
}
const qcReport = computed(() => {
  const r = (qc.value as { report?: Record<string, unknown> } | null)?.report;
  return r ?? (qc.value as Record<string, unknown> | null);
});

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

    <!-- 算法库 -->
    <el-card shadow="never">
      <template #header>
        <div class="admin-card-head">
          <span>算法库</span>
          <span class="summary">共 <b>{{ libs.length }}</b> 个算法</span>
        </div>
      </template>
      <div class="lib-grid">
        <div v-for="l in libs" :key="l.id" class="lib-card">
          <div class="lc-head">
            <span class="lc-name">{{ l.name }}</span>
            <el-tag size="small" effect="plain">{{ l.version || '—' }}</el-tag>
          </div>
          <div class="lc-code">{{ l.code }}</div>
          <div class="lc-desc">{{ l.description || '—' }}</div>
          <div class="lc-foot">
            <el-tag size="small" type="info" effect="plain">{{ l.module || '—' }}</el-tag>
            <el-tag size="small" type="success" effect="light">{{ l.status === 'ACTIVE' ? '启用' : l.status }}</el-tag>
          </div>
        </div>
        <div v-if="!libs.length" class="lib-empty">暂无算法登记</div>
      </div>
    </el-card>

    <!-- 算法任务 -->
    <el-card shadow="never">
      <template #header>
        <div class="admin-card-head">
          <span>算法任务</span>
          <span class="summary">共 <b>{{ tasks.length }}</b> 项</span>
        </div>
      </template>
      <el-table v-loading="loading" :data="tasks" stripe>
        <el-table-column prop="id" label="任务ID" width="86" />
        <el-table-column label="算法" min-width="130">
          <template #default="{ row }">
            <span class="mono">{{ row.task_type || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="关联作业" width="100">
          <template #default="{ row }">{{ row.prod_job_id ?? '—' }}</template>
        </el-table-column>
        <el-table-column label="关联任务" width="100">
          <template #default="{ row }">{{ row.mission_id ?? '—' }}</template>
        </el-table-column>
        <el-table-column label="分片进度" width="180">
          <template #default="{ row }">
            <div class="shard-cell">
              <el-progress
                :percentage="row.shard_total ? Math.round((row.shard_done / row.shard_total) * 100) : 0"
                :stroke-width="8"
                :show-text="false"
                style="flex: 1"
              />
              <span class="shard-txt">{{ row.shard_done ?? 0 }}/{{ row.shard_total ?? 0 }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="106">
          <template #default="{ row }">
            <el-tag size="small" :type="(statusMap[row.status] || { tag: 'info' }).tag" effect="light">
              {{ (statusMap[row.status] || { label: row.status }).label }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="重试" width="66">
          <template #default="{ row }">{{ row.retry_count ?? 0 }}</template>
        </el-table-column>
        <el-table-column prop="created_at" label="创建时间" min-width="160">
          <template #default="{ row }">{{ row.created_at || '—' }}</template>
        </el-table-column>
        <el-table-column label="操作" width="170" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openShards(row)">分片</el-button>
            <el-button link type="primary" @click="openQuality(row)">质量报告</el-button>
          </template>
        </el-table-column>
        <template #empty>暂无算法任务</template>
      </el-table>
    </el-card>

    <!-- 分片抽屉 -->
    <el-drawer v-model="shardVisible" :title="`分片明细 · 任务 #${shardTask?.id ?? ''}`" size="520px">
      <el-table v-loading="shardLoading" :data="shards" size="small" stripe>
        <el-table-column prop="shard_key" label="分片" width="110" />
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag
              size="small"
              :type="row.status === 'DONE' ? 'success' : row.status === 'RUNNING' ? 'primary' : row.status === 'RETRYING' ? 'warning' : 'info'"
              effect="light"
            >{{ row.status }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="input_path" label="输入" min-width="180" show-overflow-tooltip />
        <el-table-column prop="output_path" label="输出" min-width="170" show-overflow-tooltip />
        <el-table-column prop="retry_count" label="重试" width="66" />
        <template #empty>该任务暂无分片记录</template>
      </el-table>
    </el-drawer>

    <!-- 质量报告 -->
    <el-dialog v-model="qcVisible" :title="`质量报告 · 任务 #${qcTask?.id ?? ''}`" width="560px">
      <div v-loading="qcLoading" style="min-height: 120px">
        <template v-if="qcReport">
          <el-alert v-if="(qcReport as any).error" type="warning" :title="String((qcReport as any).error)" :closable="false" />
          <template v-else>
            <div class="qc-score">
              <div class="qs-ring" :class="Number(qcReport.score) >= 80 ? 'good' : Number(qcReport.score) >= 60 ? 'mid' : 'bad'">
                <span class="qs-num">{{ qcReport.score ?? '—' }}</span>
                <span class="qs-unit">分</span>
              </div>
              <div class="qs-items">
                <div class="qs-item"><span>坏点率</span><b>{{ qcReport.bad_point_rate ?? '—' }}</b></div>
                <div class="qs-item"><span>RMSE</span><b>{{ qcReport.rmse ?? '—' }} nT</b></div>
                <div class="qs-item"><span>最大残差</span><b>{{ qcReport.max_residual ?? '—' }} nT</b></div>
                <div class="qs-item"><span>漂移拟合</span><b>{{ qcReport.drift_fit ?? '—' }}</b></div>
              </div>
            </div>
            <el-descriptions :column="2" border size="small" style="margin-top: 14px">
              <el-descriptions-item label="质检结论">
                <el-tag size="small" :type="qcReport.gate === 'PASS' ? 'success' : qcReport.gate === 'FAIL' ? 'danger' : 'warning'">
                  {{ qcReport.gate ?? '—' }}
                </el-tag>
              </el-descriptions-item>
              <el-descriptions-item label="审核人">{{ qcReport.reviewer || '—' }}</el-descriptions-item>
              <el-descriptions-item label="审核时间">{{ qcReport.reviewed_at || '—' }}</el-descriptions-item>
              <el-descriptions-item label="关联作业">{{ qcReport.prod_job_id ?? '—' }}</el-descriptions-item>
            </el-descriptions>
          </template>
        </template>
      </div>
      <template #footer>
        <el-button @click="qcVisible = false">关闭</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.lib-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(260px, 1fr));
  gap: 12px;
}
.lib-card {
  border: 1px solid var(--hud-border);
  border-radius: 8px;
  padding: 12px 14px;
  background: var(--hud-panel2);
}
.lc-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
}
.lc-name {
  font-weight: 600;
  font-size: 13px;
  color: var(--hud-text);
}
.lc-code {
  font-size: 11px;
  color: var(--hud-muted);
  font-family: ui-monospace, monospace;
  margin: 4px 0 8px;
}
.lc-desc {
  font-size: 12px;
  color: var(--el-text-color-secondary);
  line-height: 1.6;
  min-height: 38px;
}
.lc-foot {
  display: flex;
  gap: 6px;
  margin-top: 8px;
}
.lib-empty {
  color: var(--hud-muted);
  font-size: 13px;
  padding: 20px 0;
  text-align: center;
}
.mono {
  font-family: ui-monospace, monospace;
  color: var(--hud-accent);
}
.shard-cell {
  display: flex;
  align-items: center;
  gap: 8px;
}
.shard-txt {
  font-size: 12px;
  color: var(--el-text-color-secondary);
  white-space: nowrap;
}
.summary {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
.summary b {
  color: var(--hud-accent);
}
.qc-score {
  display: flex;
  gap: 20px;
  align-items: center;
}
.qs-ring {
  width: 96px;
  height: 96px;
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-direction: column;
  border: 6px solid var(--hud-accent);
  flex: none;
}
.qs-ring.good {
  border-color: var(--hud-green);
}
.qs-ring.mid {
  border-color: var(--hud-yellow);
}
.qs-ring.bad {
  border-color: var(--hud-red);
}
.qs-num {
  font-size: 26px;
  font-weight: 700;
  color: var(--hud-text);
  line-height: 1;
}
.qs-unit {
  font-size: 11px;
  color: var(--hud-muted);
}
.qs-items {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 8px 20px;
  flex: 1;
}
.qs-item {
  display: flex;
  justify-content: space-between;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
.qs-item b {
  color: var(--hud-text);
}
</style>
