<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { ElMessage, ElMessageBox } from 'element-plus';
import PageHead from '@/components/PageHead.vue';
import { usePagedList } from '@/composables/usePagedList';
import { listProdJobs, retryProdJob, abortProdJob, listProdNodes } from '@/api/mag/prod';
import type { MagProdJob, MagProdNode } from '@/api/mag/types';
import { PROD_STATUS, PROD_STAGE, NODE_HEALTH, dictOf, textOf } from '@/config/biz-dict';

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
function openDetail(row: MagProdJob) {
  detail.value = row;
  drawer.value = true;
}

function nodeName(id?: number | null) {
  if (id == null) return '—';
  const n = nodes.value.find((x) => x.id === id);
  return n ? n.addr ?? `node-${id}` : `node-${id}`;
}

onMounted(() => {
  load();
  loadNodes();
});
</script>

<template>
  <div class="admin-page">
    <PageHead :stats="stats">
      <template #actions>
        <el-button :loading="nodesLoading" @click="loadNodes">刷新节点</el-button>
        <el-button :loading="loading" @click="load">刷新作业</el-button>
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
        <el-table-column prop="sourceBatch" label="来源批次" min-width="160" />
        <el-table-column label="关联任务" width="110">
          <template #default="{ row }">{{ row.missionId ?? '—' }}</template>
        </el-table-column>
        <el-table-column label="执行节点" width="140">
          <template #default="{ row }">{{ nodeName(row.nodeId) }}</template>
        </el-table-column>
        <el-table-column label="阶段" width="90">
          <template #default="{ row }">
            <el-tag v-if="row.stage" size="small" effect="plain">{{ textOf(PROD_STAGE, row.stage) }}</el-tag>
            <span v-else class="muted">—</span>
          </template>
        </el-table-column>
        <el-table-column label="进度" width="150">
          <template #default="{ row }">
            <el-progress
              :percentage="Math.max(0, Math.min(100, Number(row.progress ?? 0)))"
              :stroke-width="9"
              :color="row.status === 'FAILED' ? '#ff4d4f' : row.status === 'SUCCEEDED' ? '#52c41a' : '#1677ff'"
            />
          </template>
        </el-table-column>
        <el-table-column label="状态" width="106">
          <template #default="{ row }">
            <el-tag size="small" :type="dictOf(PROD_STATUS, row.status).tag" effect="light">
              {{ dictOf(PROD_STATUS, row.status).label }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="重试" width="70">
          <template #default="{ row }">{{ row.retryCount ?? 0 }}</template>
        </el-table-column>
        <el-table-column label="操作" width="180" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openDetail(row)">详情</el-button>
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

    <el-drawer v-model="drawer" title="作业详情" size="460px">
      <el-descriptions v-if="detail" :column="1" border>
        <el-descriptions-item label="作业ID">{{ detail.id }}</el-descriptions-item>
        <el-descriptions-item label="来源批次">{{ detail.sourceBatch || '—' }}</el-descriptions-item>
        <el-descriptions-item label="关联任务">{{ detail.missionId ?? '—' }}</el-descriptions-item>
        <el-descriptions-item label="磁图产品ID">{{ detail.magMapId ?? '—' }}</el-descriptions-item>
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
</style>
