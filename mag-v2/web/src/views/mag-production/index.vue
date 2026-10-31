<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue';
import { useRoute } from 'vue-router';
import { ElMessage, ElMessageBox } from 'element-plus';
import PageHead from '@/components/PageHead.vue';
import { usePagedList } from '@/composables/usePagedList';
import { listProdJobs, addProdJob, retryProdJob, abortProdJob, listProdNodes } from '@/api/mag/prod';
import { listAlgoTasks, fetchAlgoQualityReport } from '@/api/mag/algo';
import type { MagProdJob, MagProdNode } from '@/api/mag/types';
import { PROD_STATUS, PROD_STAGE, NODE_HEALTH, dictOf, textOf } from '@/config/biz-dict';
import {
  PROD_PIPELINE_STAGES,
  pipelineStageIndex,
  useProductionLineage
} from '@/composables/useProductionLineage';

const route = useRoute();
const lineage = useProductionLineage();

const { loading, rows, total, query, load, search, reset } = usePagedList<MagProdJob>(listProdJobs, {
  sourceBatch: undefined,
  status: undefined,
  stage: undefined,
  orderByColumn: 'id',
  isAsc: 'desc'
});

const nodes = ref<MagProdNode[]>([]);
const nodesLoading = ref(false);

const stats = computed(() => {
  let running = 0;
  let failed = 0;
  let done = 0;
  for (const r of rows.value) {
    if (r.status === 'RUNNING' || r.status === 'RETRYING') running += 1;
    else if (r.status === 'FAILED') failed += 1;
    else if (r.status === 'SUCCEEDED') done += 1;
  }
  return [
    { label: '作业总数', value: total.value },
    { label: '本页进行中', value: running, tone: 'ok' as const },
    { label: '本页失败', value: failed, tone: failed ? ('bad' as const) : ('default' as const) },
    { label: '本页成功', value: done }
  ];
});

async function loadNodes() {
  nodesLoading.value = true;
  try {
    const res = await listProdNodes();
    nodes.value = res.data ?? [];
  } catch {
    nodes.value = [];
  } finally {
    nodesLoading.value = false;
  }
}

const acting = ref(0);
async function runAction(row: MagProdJob, label: string, fn: (id: number) => Promise<unknown>, confirmText?: string) {
  if (confirmText) {
    try {
      await ElMessageBox.confirm(confirmText, `${label}确认`, { type: 'warning' });
    } catch {
      return;
    }
  }
  acting.value = row.id;
  try {
    await fn(row.id);
    ElMessage.success(`${label}成功`);
    await load();
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : `${label}失败`);
  } finally {
    acting.value = 0;
  }
}

const detail = ref<MagProdJob | null>(null);
const drawer = ref(false);
const qcLoading = ref(false);
const qcSummary = ref<{
  algoTaskId?: number;
  score?: unknown;
  gate?: unknown;
  bad_point_rate?: unknown;
  rmse?: unknown;
  max_residual?: unknown;
  error?: string;
} | null>(null);

async function loadQcForJob(jobId: number) {
  qcLoading.value = true;
  qcSummary.value = null;
  try {
    const res = await listAlgoTasks({});
    const tasks = ((res.data as { tasks?: Record<string, unknown>[] })?.tasks ?? []) as Record<
      string,
      unknown
    >[];
    const hit = tasks.find((t) => Number(t.prod_job_id) === jobId);
    if (!hit?.id) {
      qcSummary.value = { error: '暂无关联算法任务' };
      return;
    }
    const algoTaskId = Number(hit.id);
    const qr = await fetchAlgoQualityReport(algoTaskId);
    const raw = (qr.data ?? {}) as Record<string, unknown>;
    const report = ((raw.report as Record<string, unknown> | undefined) ?? raw) as Record<string, unknown>;
    qcSummary.value = {
      algoTaskId,
      score: report.score,
      gate: report.gate,
      bad_point_rate: report.bad_point_rate,
      rmse: report.rmse,
      max_residual: report.max_residual,
      error: report.error ? String(report.error) : undefined
    };
  } catch (e) {
    qcSummary.value = { error: e instanceof Error ? e.message : '质检摘要加载失败' };
  } finally {
    qcLoading.value = false;
  }
}

function openDetail(row: MagProdJob) {
  detail.value = row;
  drawer.value = true;
  void loadQcForJob(row.id);
}

/* ---- 新建作业 ---- */
const createVisible = ref(false);
const creating = ref(false);
const createForm = reactive({
  sourceBatch: '',
  missionId: undefined as number | undefined,
  magMapId: undefined as number | undefined,
  nodeId: undefined as number | undefined,
  priority: 5
});

/** 节点调度策略：优先健康且负载率最低 */
function scoreNode(n: MagProdNode): number {
  const healthScore = n.health === 'healthy' ? 0 : n.health === 'degraded' ? 100 : 1000;
  const cap = Math.max(1, Number(n.capacity ?? 1));
  const load = Number(n.load ?? 0);
  return healthScore + (load / cap) * 10;
}

const suggestedNode = computed(() => {
  if (!nodes.value.length) return null;
  return [...nodes.value].sort((a, b) => scoreNode(a) - scoreNode(b))[0] ?? null;
});

function applySuggestedNode() {
  if (suggestedNode.value) createForm.nodeId = suggestedNode.value.id;
}

function openCreate(preset?: { batch?: string; missionId?: number }) {
  createForm.sourceBatch = preset?.batch || (typeof query.sourceBatch === 'string' ? query.sourceBatch : '') || '';
  createForm.missionId = preset?.missionId;
  createForm.magMapId = undefined;
  createForm.nodeId = suggestedNode.value?.id;
  createForm.priority = 5;
  createVisible.value = true;
}

async function submitCreate() {
  if (!createForm.sourceBatch?.trim()) {
    ElMessage.warning('请填写来源批次');
    return;
  }
  creating.value = true;
  try {
    const res = await addProdJob({
      sourceBatch: createForm.sourceBatch.trim(),
      missionId: createForm.missionId ?? null,
      magMapId: createForm.magMapId ?? null,
      nodeId: createForm.nodeId ?? null,
      priority: createForm.priority ?? 5,
      stage: 'preprocess',
      progress: 0,
      status: 'PENDING'
    });
    ElMessage.success(`作业已创建 #${res.data?.id ?? ''}`);
    createVisible.value = false;
    await load();
    const created = res.data;
    if (created?.id) {
      const hit = rows.value.find((r) => r.id === created.id) ?? created;
      openDetail(hit as MagProdJob);
    }
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '创建失败');
  } finally {
    creating.value = false;
  }
}

function stageDone(stage: string, current?: string | null) {
  const cur = pipelineStageIndex(current);
  const idx = pipelineStageIndex(stage);
  if (cur < 0 || idx < 0) return false;
  if (detail.value?.status === 'SUCCEEDED') return true;
  return idx < cur;
}

function stageActive(stage: string, current?: string | null) {
  return current === stage && detail.value?.status !== 'SUCCEEDED';
}

function nodeName(id?: number | null) {
  if (id == null) return '—';
  const n = nodes.value.find((x) => x.id === id);
  return n ? n.addr ?? `node-${id}` : `node-${id}`;
}

onMounted(async () => {
  const q = route.query;
  if (typeof q.sourceBatch === 'string' && q.sourceBatch) query.sourceBatch = q.sourceBatch;
  await Promise.all([load(), loadNodes()]);
  const jobId = Number(q.jobId);
  const magMapId = Number(q.magMapId);
  const missionId = Number(q.missionId);
  if (q.create === '1' || q.create === 'true') {
    openCreate({
      batch: typeof q.sourceBatch === 'string' ? q.sourceBatch : undefined,
      missionId: Number.isFinite(missionId) && missionId > 0 ? missionId : undefined
    });
  } else if (Number.isFinite(jobId) && jobId > 0) {
    const hit = rows.value.find((r) => r.id === jobId);
    if (hit) openDetail(hit);
  } else if (Number.isFinite(magMapId) && magMapId > 0) {
    const hit = rows.value.find((r) => Number(r.magMapId) === magMapId);
    if (hit) openDetail(hit);
  }
});
</script>

<template>
  <div class="admin-page">
    <PageHead :stats="stats">
      <template #actions>
        <el-button @click="$router.push('/pp/geomag-lab')">地磁场实验室</el-button>
        <el-button :loading="nodesLoading" @click="loadNodes">刷新节点</el-button>
        <el-button :loading="loading" @click="load">刷新作业</el-button>
        <el-button type="primary" @click="openCreate()">新建作业</el-button>
      </template>
    </PageHead>

    <!-- 节点状态 -->
    <el-card shadow="never">
      <template #header>
        <div class="admin-card-head">
          <span>计算节点</span>
          <span class="summary">共 <b>{{ nodes.length }}</b> 个节点</span>
        </div>
      </template>
      <div v-loading="nodesLoading" class="node-grid">
        <div v-for="n in nodes" :key="n.id" class="node-card" :class="`h-${n.health}`">
          <div class="nc-head">
            <span class="nc-addr">{{ n.addr || `node-${n.id}` }}</span>
            <el-tag size="small" :type="dictOf(NODE_HEALTH, n.health).tag" effect="light">
              {{ dictOf(NODE_HEALTH, n.health).label }}
            </el-tag>
          </div>
          <div class="nc-body">
            <div class="nc-row">
              <span class="nc-label">负载</span>
              <el-progress
                :percentage="n.capacity ? Math.round(((n.load ?? 0) / n.capacity) * 100) : 0"
                :stroke-width="8"
                :color="(n.load ?? 0) >= (n.capacity ?? 1) ? '#ff4d4f' : '#1677ff'"
                :show-text="false"
                style="flex: 1"
              />
              <span class="nc-val">{{ n.load ?? 0 }}/{{ n.capacity ?? '—' }}</span>
            </div>
          </div>
        </div>
        <div v-if="!nodes.length" class="node-empty">暂无计算节点</div>
      </div>
    </el-card>

    <!-- 作业列表 -->
    <el-card shadow="never">
      <template #header>
        <div class="admin-card-head">
          <span>生产作业</span>
          <span class="summary">共 <b>{{ total }}</b> 项</span>
        </div>
      </template>

      <el-form class="admin-search" inline @submit.prevent>
        <el-form-item label="来源批次">
          <el-input v-model="query.sourceBatch" clearable placeholder="如 BATCH-2026" style="width: 170px" @keyup.enter="search" />
        </el-form-item>
        <el-form-item label="阶段">
          <el-select v-model="query.stage" clearable placeholder="全部" style="width: 130px">
            <el-option v-for="(v, k) in PROD_STAGE" :key="k" :label="v" :value="k" />
          </el-select>
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="query.status" clearable placeholder="全部" style="width: 130px">
            <el-option v-for="(v, k) in PROD_STATUS" :key="k" :label="v.label" :value="k" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="search">搜索</el-button>
          <el-button @click="reset">重置</el-button>
        </el-form-item>
      </el-form>

      <el-table v-loading="loading" :data="rows" stripe>
        <el-table-column prop="id" label="作业ID" width="86" />
        <el-table-column label="来源批次" min-width="150">
          <template #default="{ row }">
            <el-button
              v-if="row.sourceBatch"
              link
              type="primary"
              @click="lineage.toDatasource({ batchNo: row.sourceBatch })"
            >{{ row.sourceBatch }}</el-button>
            <span v-else class="muted">—</span>
          </template>
        </el-table-column>
        <el-table-column label="关联任务" width="110">
          <template #default="{ row }">
            <el-button
              v-if="row.missionId"
              link
              type="primary"
              @click="lineage.toMission(row.missionId)"
            >#{{ row.missionId }}</el-button>
            <span v-else class="muted">—</span>
          </template>
        </el-table-column>
        <el-table-column label="磁图产品" width="100">
          <template #default="{ row }">
            <el-button
              v-if="row.magMapId"
              link
              type="primary"
              @click="lineage.toMagmap({ id: row.magMapId })"
            >#{{ row.magMapId }}</el-button>
            <span v-else class="muted">—</span>
          </template>
        </el-table-column>
        <el-table-column label="执行节点" width="130">
          <template #default="{ row }">{{ nodeName(row.nodeId) }}</template>
        </el-table-column>
        <el-table-column label="阶段" width="90">
          <template #default="{ row }">
            <el-tag v-if="row.stage" size="small" effect="plain">{{ textOf(PROD_STAGE, row.stage) }}</el-tag>
            <span v-else class="muted">—</span>
          </template>
        </el-table-column>
        <el-table-column label="进度" width="140">
          <template #default="{ row }">
            <el-progress
              :percentage="Math.max(0, Math.min(100, Number(row.progress ?? 0)))"
              :stroke-width="9"
              :color="row.status === 'FAILED' ? '#ff4d4f' : row.status === 'SUCCEEDED' ? '#52c41a' : '#1677ff'"
            />
          </template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag size="small" :type="dictOf(PROD_STATUS, row.status).tag" effect="light">
              {{ dictOf(PROD_STATUS, row.status).label }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="220" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openDetail(row)">详情</el-button>
            <el-button link type="primary" @click="lineage.toAlgo({ prodJobId: row.id })">算法</el-button>
            <el-button
              v-if="['FAILED', 'ABORTED'].includes(row.status || '')"
              link
              type="warning"
              :loading="acting === row.id"
              @click="runAction(row, '重试', retryProdJob, '确定重新执行该作业？')"
            >重试</el-button>
            <el-button
              v-if="['RUNNING', 'RETRYING', 'QUEUED'].includes(row.status || '')"
              link
              type="danger"
              :loading="acting === row.id"
              @click="runAction(row, '中止', abortProdJob, '中止后作业不可恢复，确定继续？')"
            >中止</el-button>
          </template>
        </el-table-column>
        <template #empty>暂无生产作业</template>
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

    <el-dialog v-model="createVisible" title="新建生产作业" width="480px">
      <el-form label-width="100px" @submit.prevent>
        <el-form-item label="来源批次" required>
          <el-input v-model="createForm.sourceBatch" placeholder="对应数据源 batchNo" />
        </el-form-item>
        <el-form-item label="关联任务">
          <el-input-number v-model="createForm.missionId" :min="0" controls-position="right" style="width: 100%" />
        </el-form-item>
        <el-form-item label="磁图产品">
          <el-input-number v-model="createForm.magMapId" :min="0" controls-position="right" style="width: 100%" />
        </el-form-item>
        <el-form-item label="执行节点">
          <div style="display: flex; gap: 8px; width: 100%">
            <el-select v-model="createForm.nodeId" clearable placeholder="自动调度 / 推荐节点" style="flex: 1">
              <el-option
                v-for="n in nodes"
                :key="n.id"
                :label="`${n.addr || 'node-' + n.id} · ${dictOf(NODE_HEALTH, n.health).label} · 负载 ${n.load ?? 0}/${n.capacity ?? '—'}`"
                :value="n.id"
              />
            </el-select>
            <el-button @click="applySuggestedNode" :disabled="!suggestedNode">推荐</el-button>
          </div>
        </el-form-item>
        <el-form-item label="调度策略">
          <div class="sched-hint">
            优先 <b>健康</b> 且 <b>负载率最低</b> 的节点
            <template v-if="suggestedNode">
              · 当前推荐
              <el-tag size="small" type="success" effect="plain">
                {{ suggestedNode.addr || `node-${suggestedNode.id}` }}
              </el-tag>
            </template>
          </div>
        </el-form-item>
        <el-form-item label="优先级">
          <el-input-number v-model="createForm.priority" :min="1" :max="99" controls-position="right" style="width: 140px" />
        </el-form-item>
        <el-alert
          type="info"
          :closable="false"
          title="创建后状态为排队中，Worker 将从「预处理」开始执行流水线。"
          style="margin-bottom: 4px"
        />
      </el-form>
      <template #footer>
        <el-button @click="createVisible = false">取消</el-button>
        <el-button type="primary" :loading="creating" @click="submitCreate">创建并排队</el-button>
      </template>
    </el-dialog>

    <el-drawer v-model="drawer" title="作业详情" size="520px">
      <template v-if="detail">
        <div class="pipe">
          <div class="pipe-title">生产阶段</div>
          <div class="pipe-steps">
            <div
              v-for="s in PROD_PIPELINE_STAGES"
              :key="s"
              class="pipe-step"
              :class="{ done: stageDone(s, detail.stage), active: stageActive(s, detail.stage) }"
            >
              <span class="ps-dot" />
              <span class="ps-label">{{ textOf(PROD_STAGE, s) }}</span>
            </div>
          </div>
        </div>

        <el-descriptions :column="1" border>
          <el-descriptions-item label="作业ID">{{ detail.id }}</el-descriptions-item>
          <el-descriptions-item label="来源批次">
            <el-button
              v-if="detail.sourceBatch"
              link
              type="primary"
              @click="lineage.toDatasource({ batchNo: detail.sourceBatch })"
            >{{ detail.sourceBatch }}</el-button>
            <span v-else>—</span>
          </el-descriptions-item>
          <el-descriptions-item label="关联任务">
            <el-button
              v-if="detail.missionId"
              link
              type="primary"
              @click="lineage.toMission(detail.missionId)"
            >#{{ detail.missionId }}</el-button>
            <span v-else>—</span>
          </el-descriptions-item>
          <el-descriptions-item label="磁图产品">
            <el-button
              v-if="detail.magMapId"
              link
              type="primary"
              @click="lineage.toMagmap({ id: detail.magMapId })"
            >#{{ detail.magMapId }}</el-button>
            <span v-else>—</span>
          </el-descriptions-item>
          <el-descriptions-item label="算法任务">
            <el-button link type="primary" @click="lineage.toAlgo({ prodJobId: detail.id })">查看算法/分片</el-button>
            <el-button link type="primary" @click="lineage.toPython({ prodJobId: detail.id })">调度队列</el-button>
          </el-descriptions-item>
          <el-descriptions-item label="执行节点">{{ nodeName(detail.nodeId) }}</el-descriptions-item>
          <el-descriptions-item label="阶段">{{ textOf(PROD_STAGE, detail.stage) }}</el-descriptions-item>
          <el-descriptions-item label="优先级">{{ detail.priority ?? '—' }}</el-descriptions-item>
          <el-descriptions-item label="进度">{{ detail.progress ?? 0 }}%</el-descriptions-item>
          <el-descriptions-item label="状态">
            <el-tag size="small" :type="dictOf(PROD_STATUS, detail.status).tag">
              {{ dictOf(PROD_STATUS, detail.status).label }}
            </el-tag>
          </el-descriptions-item>
          <el-descriptions-item label="重试次数">{{ detail.retryCount ?? 0 }}</el-descriptions-item>
          <el-descriptions-item label="错误信息">
            <span :class="{ bad: !!detail.errorMsg }">{{ detail.errorMsg || '—' }}</span>
          </el-descriptions-item>
          <el-descriptions-item label="创建时间">{{ detail.createdAt || '—' }}</el-descriptions-item>
          <el-descriptions-item label="更新时间">{{ detail.updatedAt || '—' }}</el-descriptions-item>
        </el-descriptions>

        <div class="qc-box" v-loading="qcLoading">
          <div class="pipe-title">质检摘要</div>
          <template v-if="qcSummary?.error && !qcSummary.algoTaskId">
            <el-alert type="info" :title="qcSummary.error" :closable="false" />
          </template>
          <template v-else-if="qcSummary">
            <el-alert
              v-if="qcSummary.error"
              type="warning"
              :title="qcSummary.error"
              :closable="false"
              style="margin-bottom: 8px"
            />
            <div class="qc-row">
              <span>算法任务</span>
              <el-button
                v-if="qcSummary.algoTaskId"
                link
                type="primary"
                @click="lineage.toAlgo({ taskId: qcSummary.algoTaskId, prodJobId: detail.id })"
              >#{{ qcSummary.algoTaskId }}</el-button>
              <span v-else>—</span>
            </div>
            <div class="qc-row">
              <span>门禁</span>
              <el-tag
                size="small"
                :type="qcSummary.gate === 'PASS' ? 'success' : qcSummary.gate === 'FAIL' ? 'danger' : 'info'"
              >{{ qcSummary.gate ?? '—' }}</el-tag>
            </div>
            <div class="qc-row"><span>得分</span><b>{{ qcSummary.score ?? '—' }}</b></div>
            <div class="qc-row"><span>坏点率</span><b>{{ qcSummary.bad_point_rate ?? '—' }}</b></div>
            <div class="qc-row"><span>RMSE</span><b>{{ qcSummary.rmse ?? '—' }}</b></div>
            <div class="qc-row"><span>最大残差</span><b>{{ qcSummary.max_residual ?? '—' }}</b></div>
          </template>
        </div>
      </template>
    </el-drawer>
  </div>
</template>

<style scoped>
.node-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(240px, 1fr));
  gap: 12px;
}
.node-card {
  border: 1px solid var(--hud-border, #1e3a5f);
  border-radius: var(--el-border-radius-base, 0);
  padding: 12px 14px;
  background: var(--hud-panel2, #111820);
}
.node-card.h-degraded {
  border-color: var(--hud-yellow, #ffc107);
  background: rgba(255, 193, 7, 0.08);
}
.node-card.h-down {
  border-color: var(--hud-red, #ff5252);
  background: rgba(255, 82, 82, 0.08);
}
.nc-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 10px;
}
.nc-addr {
  font-weight: 600;
  font-size: 13px;
  color: var(--hud-text);
  font-family: ui-monospace, monospace;
}
.nc-row {
  display: flex;
  align-items: center;
  gap: 8px;
}
.nc-label {
  font-size: 12px;
  color: var(--hud-muted);
  width: 32px;
}
.nc-val {
  font-size: 12px;
  color: var(--el-text-color-regular);
}
.node-empty {
  color: var(--hud-muted);
  font-size: 13px;
  padding: 20px 0;
  text-align: center;
}
.summary {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
.summary b {
  color: var(--hud-accent);
}
.muted {
  color: var(--hud-muted);
}
.bad {
  color: var(--hud-red);
}
.pipe {
  margin-bottom: 14px;
}
.pipe-title {
  font-size: 12px;
  color: var(--hud-muted);
  margin-bottom: 8px;
  letter-spacing: 0.4px;
}
.pipe-steps {
  display: flex;
  gap: 6px;
  flex-wrap: wrap;
}
.pipe-step {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 4px 10px;
  border: 1px solid var(--hud-border, #1e3a5f);
  color: var(--hud-muted);
  font-size: 12px;
}
.pipe-step .ps-dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: #3a4a5c;
}
.pipe-step.done {
  border-color: rgba(0, 230, 118, 0.45);
  color: var(--hud-text);
}
.pipe-step.done .ps-dot {
  background: var(--hud-green, #00e676);
}
.pipe-step.active {
  border-color: var(--hud-accent, #00d4ff);
  color: var(--hud-accent, #00d4ff);
  background: rgba(0, 212, 255, 0.08);
}
.pipe-step.active .ps-dot {
  background: var(--hud-accent, #00d4ff);
  box-shadow: 0 0 6px rgba(0, 212, 255, 0.6);
}
.qc-box {
  margin-top: 16px;
  padding-top: 8px;
  border-top: 1px solid var(--hud-border, #1e3a5f);
  min-height: 80px;
}
.qc-row {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 6px 0;
  font-size: 13px;
  color: var(--hud-muted);
  border-bottom: 1px dashed rgba(30, 58, 95, 0.5);
}
.qc-row b {
  color: var(--hud-text);
  font-weight: 600;
}
.sched-hint {
  font-size: 12px;
  color: var(--hud-muted);
  line-height: 1.6;
}
.sched-hint b {
  color: var(--hud-text);
}
</style>
