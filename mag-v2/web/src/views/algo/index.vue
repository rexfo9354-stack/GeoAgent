<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { useRoute } from 'vue-router';
import { ElMessage } from 'element-plus';
import PageHead from '@/components/PageHead.vue';
import { fetchAlgoBootstrap, listAlgoTasks, fetchAlgoShards, fetchAlgoQualityReport } from '@/api/mag/algo';
import { PROD_STATUS, dictOf } from '@/config/biz-dict';
import { useProductionLineage } from '@/composables/useProductionLineage';
import { parseQcGate, gateTagType, type QcGateSummary } from '@/composables/useQcGate';

const route = useRoute();
const lineage = useProductionLineage();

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
const filterProdJobId = ref<number | null>(null);
const filterTaskId = ref<number | null>(null);
const filterMissionId = ref<number | null>(null);

const visibleTasks = computed(() => {
  let list = tasks.value;
  if (filterProdJobId.value != null) {
    list = list.filter((t) => Number(t.prod_job_id) === filterProdJobId.value);
  }
  if (filterMissionId.value != null) {
    list = list.filter((t) => Number(t.mission_id) === filterMissionId.value);
  }
  if (filterTaskId.value != null) {
    const hit = list.find((t) => t.id === filterTaskId.value);
    if (hit) return [hit, ...list.filter((t) => t.id !== hit.id)];
    return list;
  }
  return list;
});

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

function clearFilter() {
  filterProdJobId.value = null;
  filterTaskId.value = null;
  filterMissionId.value = null;
}

function rowClassName({ row }: { row: AlgoTask }) {
  if (filterTaskId.value != null && row.id === filterTaskId.value) return 'row-focus';
  return '';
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

/* 质量报告 / 门禁 */
const qcVisible = ref(false);
const qcLoading = ref(false);
const qc = ref<Record<string, unknown> | null>(null);
const qcTask = ref<AlgoTask | null>(null);
const qcGateCache = ref<Record<number, QcGateSummary>>({});

async function openQuality(row: AlgoTask) {
  qcTask.value = row;
  qcVisible.value = true;
  qcLoading.value = true;
  qc.value = null;
  try {
    const res = await fetchAlgoQualityReport(row.id);
    qc.value = res.data ?? {};
    const summary = parseQcGate(res.data as Record<string, unknown>);
    qcGateCache.value = { ...qcGateCache.value, [row.id]: summary };
  } catch (e) {
    qc.value = { error: e instanceof Error ? e.message : '无质量报告' };
  } finally {
    qcLoading.value = false;
  }
}

const qcSummary = computed(() => parseQcGate(qc.value));
const qcReport = computed(() => qcSummary.value.raw);

async function prefetchGates(list: AlgoTask[]) {
  const targets = list.slice(0, 12);
  await Promise.all(
    targets.map(async (t) => {
      if (qcGateCache.value[t.id]) return;
      try {
        const res = await fetchAlgoQualityReport(t.id);
        const summary = parseQcGate(res.data as Record<string, unknown>);
        qcGateCache.value = { ...qcGateCache.value, [t.id]: summary };
      } catch {
        /* ignore */
      }
    })
  );
}

onMounted(async () => {
  const q = route.query;
  const pj = Number(q.prodJobId);
  const tid = Number(q.taskId);
  const mid = Number(q.missionId);
  if (Number.isFinite(pj) && pj > 0) filterProdJobId.value = pj;
  if (Number.isFinite(tid) && tid > 0) filterTaskId.value = tid;
  if (Number.isFinite(mid) && mid > 0) filterMissionId.value = mid;
  await load();
  void prefetchGates(visibleTasks.value);
  if (filterTaskId.value != null) {
    const hit = tasks.value.find((t) => t.id === filterTaskId.value);
    if (hit) void openQuality(hit);
  }
});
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
          <span class="summary">
            共 <b>{{ tasks.length }}</b> 项
            <template v-if="filterProdJobId || filterTaskId || filterMissionId">
              · 已按血缘筛选
              <el-button link type="primary" @click="clearFilter">清除</el-button>
            </template>
          </span>
        </div>
      </template>
      <el-table
        v-loading="loading"
        :data="visibleTasks"
        stripe
        :row-class-name="rowClassName"
      >
        <el-table-column prop="id" label="任务ID" width="86" />
        <el-table-column label="算法" min-width="130">
          <template #default="{ row }">
            <span class="mono">{{ row.task_type || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="关联作业" width="110">
          <template #default="{ row }">
            <el-button
              v-if="row.prod_job_id"
              link
              type="primary"
              @click="lineage.toProduction({ jobId: row.prod_job_id })"
            >#{{ row.prod_job_id }}</el-button>
            <span v-else class="muted">—</span>
          </template>
        </el-table-column>
        <el-table-column label="关联任务" width="110">
          <template #default="{ row }">
            <el-button
              v-if="row.mission_id"
              link
              type="primary"
              @click="lineage.toMission(row.mission_id)"
            >#{{ row.mission_id }}</el-button>
            <span v-else class="muted">—</span>
          </template>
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
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag size="small" :type="dictOf(PROD_STATUS, row.status).tag" effect="light">
              {{ dictOf(PROD_STATUS, row.status).label }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="质检门禁" width="110">
          <template #default="{ row }">
            <el-tag
              v-if="qcGateCache[row.id]"
              size="small"
              :type="gateTagType(qcGateCache[row.id].gate)"
              effect="light"
            >{{ qcGateCache[row.id].gate }}</el-tag>
            <el-button v-else link type="primary" @click="openQuality(row)">查门禁</el-button>
          </template>
        </el-table-column>
        <el-table-column label="重试" width="66">
          <template #default="{ row }">{{ row.retry_count ?? 0 }}</template>
        </el-table-column>
        <el-table-column prop="created_at" label="创建时间" min-width="160">
          <template #default="{ row }">{{ row.created_at || '—' }}</template>
        </el-table-column>
        <el-table-column label="操作" width="220" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openShards(row)">分片</el-button>
            <el-button link type="primary" @click="openQuality(row)">质量报告</el-button>
            <el-button
              link
              type="primary"
              @click="lineage.toMagmap({ sourceTaskId: row.id })"
            >成图</el-button>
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

    <!-- 质量报告 / 门禁 -->
    <el-dialog v-model="qcVisible" :title="`质检门禁 · 任务 #${qcTask?.id ?? ''}`" width="560px">
      <div v-loading="qcLoading" style="min-height: 120px">
        <template v-if="qc && (qc as any).error">
          <el-alert type="warning" :title="String((qc as any).error)" :closable="false" />
        </template>
        <template v-else-if="qcReport && Object.keys(qcReport).length">
          <el-alert
            :type="qcSummary.releaseOk ? 'success' : qcSummary.gate === 'FAIL' ? 'error' : 'warning'"
            :title="qcSummary.label"
            :description="qcSummary.releaseOk ? '可作为磁图发布决策依据' : '未通过门禁，磁图发布/灰度将被拒绝'"
            :closable="false"
            show-icon
            style="margin-bottom: 14px"
          />
          <div class="qc-score">
            <div class="qs-ring" :class="(qcSummary.score ?? 0) >= 80 ? 'good' : (qcSummary.score ?? 0) >= 60 ? 'mid' : 'bad'">
              <span class="qs-num">{{ qcSummary.score ?? '—' }}</span>
              <span class="qs-unit">分</span>
            </div>
            <div class="qs-items">
              <div class="qs-item"><span>坏点率</span><b>{{ qcSummary.badPointRate ?? '—' }}</b></div>
              <div class="qs-item"><span>RMSE</span><b>{{ qcSummary.rmse ?? '—' }} nT</b></div>
              <div class="qs-item"><span>最大残差</span><b>{{ qcSummary.maxResidual ?? '—' }} nT</b></div>
              <div class="qs-item"><span>门禁</span><b>{{ qcSummary.gate }}</b></div>
            </div>
          </div>
          <el-descriptions :column="2" border size="small" style="margin-top: 14px">
            <el-descriptions-item label="门禁结论">
              <el-tag size="small" :type="gateTagType(qcSummary.gate)">{{ qcSummary.gate }}</el-tag>
            </el-descriptions-item>
            <el-descriptions-item label="可发布">
              <el-tag size="small" :type="qcSummary.releaseOk ? 'success' : 'danger'">
                {{ qcSummary.releaseOk ? '是' : '否' }}
              </el-tag>
            </el-descriptions-item>
            <el-descriptions-item label="审核人">{{ qcSummary.reviewer || '—' }}</el-descriptions-item>
            <el-descriptions-item label="审核时间">{{ qcSummary.reviewedAt || '—' }}</el-descriptions-item>
            <el-descriptions-item label="关联作业">
              <el-button
                v-if="qcSummary.prodJobId || qcTask?.prod_job_id"
                link
                type="primary"
                @click="lineage.toProduction({ jobId: Number(qcSummary.prodJobId ?? qcTask?.prod_job_id) })"
              >#{{ qcSummary.prodJobId ?? qcTask?.prod_job_id }}</el-button>
              <span v-else>—</span>
            </el-descriptions-item>
          </el-descriptions>
        </template>
        <el-empty v-else description="暂无质检报告" :image-size="64" />
      </div>
      <template #footer>
        <el-button
          v-if="qcTask?.prod_job_id"
          type="primary"
          plain
          @click="lineage.toProduction({ jobId: qcTask.prod_job_id })"
        >打开生产作业</el-button>
        <el-button
          v-if="qcTask"
          type="primary"
          plain
          @click="lineage.toMagmap({ sourceTaskId: qcTask.id })"
        >下游磁图</el-button>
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
.muted {
  color: var(--hud-muted);
}
:deep(.row-focus) > td {
  background: rgba(0, 212, 255, 0.08) !important;
}
</style>
