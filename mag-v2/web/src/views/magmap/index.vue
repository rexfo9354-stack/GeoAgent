<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue';
import { useRoute } from 'vue-router';
import { ElMessage, ElMessageBox } from 'element-plus';
import PageHead from '@/components/PageHead.vue';
import {
  addMapProduct,
  delMapProduct,
  deprecateMapProduct,
  fetchMagmapBootstrap,
  getMapProduct,
  grayMapProduct,
  listCoverageByMap,
  listMapProducts,
  publishMapProduct,
  retestMapProduct,
  updateMapProduct
} from '@/api/mag/mapprod';
import { dictOf, MAP_PROD_STATUS } from '@/config/biz-dict';
import { useProductionLineage } from '@/composables/useProductionLineage';
import { parseQcGate, gateTagType, type QcGateSummary } from '@/composables/useQcGate';
import { fetchAlgoQualityReport } from '@/api/mag/algo';
import type { MagCoverageCell, MagMapProduct } from '@/api/mag/types';

const route = useRoute();
const lineage = useProductionLineage();

const loading = ref(false);
const rows = ref<MagMapProduct[]>([]);
const total = ref(0);
const query = reactive<Record<string, any>>({
  pageNum: 1,
  pageSize: 10,
  mapCode: undefined,
  name: undefined,
  status: undefined
});

const history = ref<Record<string, any>[]>([]);
const bootLoading = ref(false);

const stats = computed(() => {
  const published = rows.value.filter((r) => r.status === 'CURRENT' || r.status === 'RELEASED' || r.status === 'PUBLISHED').length;
  const gray = rows.value.filter((r) => r.status === 'GRAY').length;
  const processing = rows.value.filter((r) => r.status === 'PROCESSING' || r.status === 'QUALITY_CHECK' || r.status === 'TESTING').length;
  return [
    { label: '产品总数', value: total.value },
    { label: '当前/已发布', value: published, tone: 'ok' as const },
    { label: '灰度中', value: gray, tone: gray ? ('warn' as const) : ('default' as const) },
    { label: '处理/质检中', value: processing }
  ];
});

async function load() {
  loading.value = true;
  try {
    const res = await listMapProducts({ ...query });
    rows.value = res.data.rows ?? [];
    total.value = res.data.total ?? 0;
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '加载失败');
  } finally {
    loading.value = false;
  }
}

async function loadBootstrap() {
  bootLoading.value = true;
  try {
    const res = await fetchMagmapBootstrap();
    history.value = ((res.data?.history as Record<string, any>[]) ?? []).slice(0, 12);
  } catch {
    history.value = [];
  } finally {
    bootLoading.value = false;
  }
}

function search() {
  query.pageNum = 1;
  return load();
}
function reset() {
  query.pageNum = 1;
  query.pageSize = 10;
  query.mapCode = undefined;
  query.name = undefined;
  query.status = undefined;
  return load();
}

/* ---------------- 新建 / 编辑 ---------------- */
const dialog = ref(false);
const dialogTitle = ref('新建磁图产品');
const saving = ref(false);
const form = reactive<Partial<MagMapProduct>>({
  id: undefined,
  mapCode: '',
  name: '',
  version: 'v1.0',
  status: 'PROCESSING',
  resolutionM: 10,
  validFrom: '',
  validTo: '',
  sourceTaskId: undefined,
  changeNote: ''
});

function openAdd() {
  dialogTitle.value = '新建磁图产品';
  Object.assign(form, {
    id: undefined,
    mapCode: '',
    name: '',
    version: 'v1.0',
    status: 'PROCESSING',
    resolutionM: 10,
    validFrom: '',
    validTo: '',
    sourceTaskId: undefined,
    changeNote: ''
  });
  dialog.value = true;
}

async function openEdit(row: MagMapProduct) {
  dialogTitle.value = '编辑磁图产品';
  Object.assign(form, row);
  dialog.value = true;
  try {
    const res = await getMapProduct(row.id);
    if (res.data) Object.assign(form, res.data);
  } catch {
    /* 保留列表数据 */
  }
}

async function submit() {
  if (!form.mapCode) {
    ElMessage.warning('请填写产品编码');
    return;
  }
  saving.value = true;
  try {
    const payload = { ...form };
    if (payload.id) await updateMapProduct(payload);
    else await addMapProduct(payload);
    ElMessage.success(payload.id ? '已更新' : '已创建');
    dialog.value = false;
    await load();
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '保存失败');
  } finally {
    saving.value = false;
  }
}

async function remove(row: MagMapProduct) {
  try {
    await ElMessageBox.confirm(`确认删除磁图产品「${row.mapCode || row.id}」？该操作不可撤销。`, '删除确认', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消'
    });
  } catch {
    return;
  }
  try {
    await delMapProduct(row.id);
    ElMessage.success('已删除');
    await load();
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '删除失败');
  }
}

/* ---------------- 业务动作 ---------------- */
const actionLoading = ref(0);
const qcByTask = ref<Record<number, QcGateSummary>>({});

async function loadQcForProduct(row: MagMapProduct): Promise<QcGateSummary | null> {
  if (!row.sourceTaskId) return null;
  if (qcByTask.value[row.sourceTaskId]) return qcByTask.value[row.sourceTaskId];
  try {
    const res = await fetchAlgoQualityReport(row.sourceTaskId);
    const summary = parseQcGate(res.data as Record<string, unknown>);
    qcByTask.value = { ...qcByTask.value, [row.sourceTaskId]: summary };
    return summary;
  } catch {
    return null;
  }
}

async function assertReleaseQc(row: MagMapProduct, action: string): Promise<boolean> {
  if (!row.sourceTaskId) return true;
  const summary = await loadQcForProduct(row);
  if (!summary) {
    ElMessage.error(`${action}被拒绝：上游算法任务 #${row.sourceTaskId} 无质检报告`);
    return false;
  }
  if (!summary.releaseOk) {
    ElMessage.error(
      `${action}被拒绝：质检门禁 ${summary.gate}（算法 #${row.sourceTaskId}），仅 PASS 可发布`
    );
    return false;
  }
  return true;
}

async function act(row: MagMapProduct, kind: 'publish' | 'gray' | 'deprecate' | 'retest') {
  const labelMap = { publish: '发布', gray: '灰度', deprecate: '作废', retest: '重新测试' } as const;
  const label = labelMap[kind];
  if (kind === 'publish' || kind === 'gray') {
    const ok = await assertReleaseQc(row, label);
    if (!ok) return;
  }
  try {
    await ElMessageBox.confirm(`确认对产品「${row.mapCode || row.id}」执行${label}操作？`, `${label}确认`, {
      type: kind === 'deprecate' ? 'warning' : 'info',
      confirmButtonText: `确认${label}`,
      cancelButtonText: '取消'
    });
  } catch {
    return;
  }
  actionLoading.value = row.id;
  try {
    if (kind === 'publish') await publishMapProduct(row.id);
    else if (kind === 'gray') await grayMapProduct(row.id, { grayRatio: row.grayRatio ?? 0.2 });
    else if (kind === 'deprecate') await deprecateMapProduct(row.id);
    else await retestMapProduct(row.id);
    ElMessage.success(`${label}成功`);
    await load();
    await loadBootstrap();
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : `${label}失败`);
  } finally {
    actionLoading.value = 0;
  }
}

/** 与 MagMapProdStateService 门禁对齐 */
function canPublish(row: MagMapProduct) {
  return ['GRAY', 'RELEASED', 'QUALITY_CHECK', 'PROCESSING'].includes(row.status || '');
}
function canGray(row: MagMapProduct) {
  return ['RELEASED', 'QUALITY_CHECK', 'CURRENT', 'PROCESSING'].includes(row.status || '');
}
function canDeprecate(row: MagMapProduct) {
  return ['CURRENT', 'GRAY', 'RELEASED'].includes(row.status || '');
}
function canRetest(row: MagMapProduct) {
  return ['CURRENT', 'GRAY', 'RELEASED'].includes(row.status || '');
}

/* ---------------- 详情抽屉 ---------------- */
const drawer = ref(false);
const detail = ref<MagMapProduct | null>(null);
const coverage = ref<MagCoverageCell[]>([]);
const coverageLoading = ref(false);

async function openDetail(row: MagMapProduct) {
  detail.value = row;
  drawer.value = true;
  coverage.value = [];
  compareId.value = null;
  compareCoverage.value = [];
  try {
    const res = await getMapProduct(row.id);
    if (res.data) detail.value = res.data;
  } catch {
    /* 保留列表数据 */
  }
  const focus = detail.value ?? row;
  if (focus.sourceTaskId) void loadQcForProduct(focus);
  coverageLoading.value = true;
  try {
    const cov = await listCoverageByMap(row.id);
    coverage.value = cov.data ?? [];
  } catch {
    coverage.value = [];
  } finally {
    coverageLoading.value = false;
  }
}

function pct(v?: number | null) {
  if (v === null || v === undefined) return '—';
  return `${(v * 100).toFixed(1)}%`;
}
function pctWidth(v?: number | null) {
  if (v === null || v === undefined) return '0%';
  return `${Math.min(100, Math.max(0, v * 100))}%`;
}

/* ---- Stage D：版本 diff / 覆盖对比 ---- */
const compareId = ref<number | null>(null);
const compareCoverage = ref<MagCoverageCell[]>([]);
const compareLoading = ref(false);

const siblings = computed(() => {
  if (!detail.value?.mapCode) return [] as MagMapProduct[];
  return rows.value.filter(
    (r) => r.mapCode === detail.value!.mapCode && r.id !== detail.value!.id
  );
});

const compareTarget = computed(() =>
  siblings.value.find((r) => r.id === compareId.value) ?? null
);

const versionDiff = computed(() => {
  const a = detail.value;
  const b = compareTarget.value;
  if (!a || !b) return [] as { field: string; left: string; right: string; changed: boolean }[];
  const fields: { key: keyof MagMapProduct; label: string; fmt?: (v: unknown) => string }[] = [
    { key: 'version', label: '版本' },
    { key: 'status', label: '状态', fmt: (v) => dictOf(MAP_PROD_STATUS, String(v ?? '')).label },
    { key: 'coverageRatio', label: '覆盖率', fmt: (v) => pct(v as number | null) },
    { key: 'resolutionM', label: '分辨率(m)', fmt: (v) => (v == null ? '—' : String(v)) },
    { key: 'grayRatio', label: '灰度比例', fmt: (v) => pct(v as number | null) },
    { key: 'validFrom', label: '生效' },
    { key: 'validTo', label: '失效' },
    { key: 'publishedAt', label: '发布时间' },
    { key: 'changeNote', label: '变更说明' },
    { key: 'sourceTaskId', label: '上游算法', fmt: (v) => (v == null ? '—' : `#${v}`) }
  ];
  return fields.map((f) => {
    const lv = a[f.key];
    const rv = b[f.key];
    const left = f.fmt ? f.fmt(lv) : lv == null || lv === '' ? '—' : String(lv);
    const right = f.fmt ? f.fmt(rv) : rv == null || rv === '' ? '—' : String(rv);
    return { field: f.label, left, right, changed: left !== right };
  });
});

const coverageCompare = computed(() => {
  const curCovered = coverage.value.filter((c) => c.covered === true).length;
  const curTotal = coverage.value.length;
  const othCovered = compareCoverage.value.filter((c) => c.covered === true).length;
  const othTotal = compareCoverage.value.length;
  const curRatio = curTotal ? curCovered / curTotal : null;
  const othRatio = othTotal ? othCovered / othTotal : null;
  const delta =
    curRatio != null && othRatio != null ? curRatio - othRatio : null;
  return {
    curCovered,
    curTotal,
    othCovered,
    othTotal,
    curRatio,
    othRatio,
    delta
  };
});

async function onCompareChange(id: number | null) {
  compareId.value = id;
  compareCoverage.value = [];
  if (id == null) return;
  compareLoading.value = true;
  try {
    const cov = await listCoverageByMap(id);
    compareCoverage.value = cov.data ?? [];
  } catch {
    compareCoverage.value = [];
  } finally {
    compareLoading.value = false;
  }
}

function diffRowClass({ row }: { row: { changed: boolean } }) {
  return row.changed ? 'diff-changed' : '';
}

onMounted(async () => {
  await load();
  await loadBootstrap();
  const focusId = Number(route.query.id);
  const sourceTaskId = Number(route.query.sourceTaskId);
  if (Number.isFinite(focusId) && focusId > 0) {
    const hit = rows.value.find((r) => r.id === focusId);
    if (hit) await openDetail(hit);
    else {
      try {
        const res = await getMapProduct(focusId);
        if (res.data) await openDetail(res.data);
      } catch {
        /* ignore */
      }
    }
  } else if (Number.isFinite(sourceTaskId) && sourceTaskId > 0) {
    const hit = rows.value.find((r) => Number(r.sourceTaskId) === sourceTaskId);
    if (hit) await openDetail(hit);
  }
});
</script>

<template>
  <div class="admin-page">
    <PageHead :stats="stats">
      <template #actions>
        <el-button :loading="loading || bootLoading" @click="load(); loadBootstrap()">刷新</el-button>
        <el-button type="primary" @click="openAdd">新建产品</el-button>
      </template>
    </PageHead>

    <!-- 版本发布历史 -->
    <el-card shadow="never" v-loading="bootLoading">
      <template #header>
        <div class="admin-card-head">
          <span>版本发布历史</span>
          <span class="summary">最近 <b>{{ history.length }}</b> 条</span>
        </div>
      </template>
      <el-table v-if="history.length" :data="history" size="small" stripe>
        <el-table-column prop="mapCode" label="产品编码" width="150" show-overflow-tooltip />
        <el-table-column prop="version" label="版本" width="90" />
        <el-table-column label="状态" width="110">
          <template #default="{ row }">
            <el-tag size="small" :type="dictOf(MAP_PROD_STATUS, row.status).tag">
              {{ dictOf(MAP_PROD_STATUS, row.status).label }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="publishedAt" label="发布时间" min-width="165">
          <template #default="{ row }">{{ row.publishedAt || row.createdAt || '—' }}</template>
        </el-table-column>
        <el-table-column prop="createdBy" label="发布人" width="110">
          <template #default="{ row }">{{ row.createdBy || '—' }}</template>
        </el-table-column>
        <el-table-column prop="changeNote" label="变更说明" min-width="200" show-overflow-tooltip>
          <template #default="{ row }">{{ row.changeNote || '—' }}</template>
        </el-table-column>
        <template #empty>暂无发布历史</template>
      </el-table>
      <el-empty v-else description="暂无发布历史" :image-size="60" />
    </el-card>

    <!-- 筛选 -->
    <el-card shadow="never">
      <el-form class="admin-search" inline @submit.prevent>
        <el-form-item label="产品编码">
          <el-input v-model="query.mapCode" clearable placeholder="如 MAP-2026" style="width: 160px" @keyup.enter="search" />
        </el-form-item>
        <el-form-item label="名称">
          <el-input v-model="query.name" clearable placeholder="产品名称" style="width: 160px" @keyup.enter="search" />
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="query.status" clearable placeholder="全部" style="width: 130px">
            <el-option v-for="(v, k) in MAP_PROD_STATUS" :key="k" :label="v.label" :value="k" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="search">搜索</el-button>
          <el-button @click="reset">重置</el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <!-- 列表 -->
    <el-card shadow="never">
      <template #header>
        <div class="admin-card-head">
          <span>产品清单</span>
          <span class="summary">共 <b>{{ total }}</b> 条</span>
        </div>
      </template>

      <el-table v-loading="loading" :data="rows" stripe>
        <el-table-column prop="id" label="ID" width="70" />
        <el-table-column prop="mapCode" label="产品编码" width="145" show-overflow-tooltip />
        <el-table-column prop="name" label="名称" min-width="150" show-overflow-tooltip>
          <template #default="{ row }">{{ row.name || '—' }}</template>
        </el-table-column>
        <el-table-column prop="version" label="版本" width="85" />
        <el-table-column label="状态" width="105">
          <template #default="{ row }">
            <el-tag size="small" :type="dictOf(MAP_PROD_STATUS, row.status).tag" effect="light">
              {{ dictOf(MAP_PROD_STATUS, row.status).label }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="覆盖率" width="130">
          <template #default="{ row }">
            <div v-if="row.coverageRatio != null" class="mini-bar">
              <div class="mb-fill" :style="{ width: pctWidth(row.coverageRatio) }" />
              <span class="mb-text">{{ pct(row.coverageRatio) }}</span>
            </div>
            <span v-else>—</span>
          </template>
        </el-table-column>
        <el-table-column label="灰度" width="80">
          <template #default="{ row }">{{ row.grayRatio != null ? pct(row.grayRatio) : '—' }}</template>
        </el-table-column>
        <el-table-column prop="resolutionM" label="分辨率(m)" width="100" align="right">
          <template #default="{ row }">{{ row.resolutionM ?? '—' }}</template>
        </el-table-column>
        <el-table-column prop="validFrom" label="生效" min-width="150">
          <template #default="{ row }">{{ row.validFrom || '—' }}</template>
        </el-table-column>
        <el-table-column label="操作" width="230" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openDetail(row)">详情</el-button>
            <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button v-if="canPublish(row)" link type="success" :loading="actionLoading === row.id" @click="act(row, 'publish')">发布为当前</el-button>
            <el-button v-if="canGray(row)" link type="warning" :loading="actionLoading === row.id" @click="act(row, 'gray')">灰度</el-button>
            <el-dropdown trigger="click" style="margin-left: 6px">
              <el-button link type="info">更多</el-button>
              <template #dropdown>
                <el-dropdown-menu>
                  <el-dropdown-item v-if="canRetest(row)" @click="act(row, 'retest')">重新测试</el-dropdown-item>
                  <el-dropdown-item v-if="canDeprecate(row)" @click="act(row, 'deprecate')">作废</el-dropdown-item>
                  <el-dropdown-item
                    v-if="row.sourceTaskId"
                    @click="lineage.toAlgo({ taskId: row.sourceTaskId })"
                  >上游算法任务</el-dropdown-item>
                  <el-dropdown-item @click="lineage.toProduction({ magMapId: row.id })">关联生产作业</el-dropdown-item>
                  <el-dropdown-item divided @click="remove(row)">
                    <span style="color: #ff4d4f">删除</span>
                  </el-dropdown-item>
                </el-dropdown-menu>
              </template>
            </el-dropdown>
          </template>
        </el-table-column>
        <template #empty>暂无磁图产品</template>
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

    <!-- 新建 / 编辑弹窗 -->
    <el-dialog v-model="dialog" :title="dialogTitle" width="560px">
      <el-form label-width="100px" @submit.prevent>
        <el-form-item label="产品编码" required>
          <el-input v-model="form.mapCode" placeholder="如 MAP-BJ-2026Q4" />
        </el-form-item>
        <el-form-item label="名称">
          <el-input v-model="form.name" placeholder="如 北京市域地磁基准图" />
        </el-form-item>
        <el-form-item label="版本">
          <el-input v-model="form.version" placeholder="如 v1.2" style="width: 160px" />
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="form.status" style="width: 180px">
            <el-option label="处理中" value="PROCESSING" />
            <el-option label="质检中" value="QUALITY_CHECK" />
            <el-option label="灰度中" value="GRAY" />
            <el-option label="当前发布" value="CURRENT" />
            <el-option label="已发布" value="RELEASED" />
            <el-option label="已作废" value="DEPRECATED" />
          </el-select>
        </el-form-item>
        <el-form-item label="分辨率(m)">
          <el-input-number v-model="form.resolutionM" :min="0.1" :step="1" style="width: 160px" />
        </el-form-item>
        <el-form-item label="上游算法任务">
          <el-input-number v-model="form.sourceTaskId" :min="0" style="width: 160px" placeholder="algo_task.id" />
        </el-form-item>
        <el-form-item label="生效时间">
          <el-input v-model="form.validFrom" placeholder="2026-10-01 00:00:00" />
        </el-form-item>
        <el-form-item label="失效时间">
          <el-input v-model="form.validTo" placeholder="2027-10-01 00:00:00" />
        </el-form-item>
        <el-form-item label="变更说明">
          <el-input v-model="form.changeNote" type="textarea" :rows="2" placeholder="本次版本变更内容" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialog = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submit">保存</el-button>
      </template>
    </el-dialog>

    <!-- 详情抽屉 -->
    <el-drawer v-model="drawer" title="磁图产品详情" size="560px">
      <el-descriptions v-if="detail" :column="1" border>
        <el-descriptions-item label="ID">{{ detail.id }}</el-descriptions-item>
        <el-descriptions-item label="产品编码">{{ detail.mapCode || '—' }}</el-descriptions-item>
        <el-descriptions-item label="名称">{{ detail.name || '—' }}</el-descriptions-item>
        <el-descriptions-item label="版本">{{ detail.version || '—' }}</el-descriptions-item>
        <el-descriptions-item label="状态">
          <el-tag size="small" :type="dictOf(MAP_PROD_STATUS, detail.status).tag">
            {{ dictOf(MAP_PROD_STATUS, detail.status).label }}
          </el-tag>
        </el-descriptions-item>
        <el-descriptions-item label="覆盖率">{{ pct(detail.coverageRatio) }}</el-descriptions-item>
        <el-descriptions-item label="分辨率">{{ detail.resolutionM ?? '—' }} m</el-descriptions-item>
        <el-descriptions-item label="上游算法任务">
          <el-button
            v-if="detail.sourceTaskId"
            link
            type="primary"
            @click="lineage.toAlgo({ taskId: detail.sourceTaskId })"
          >#{{ detail.sourceTaskId }}</el-button>
          <span v-else>—</span>
        </el-descriptions-item>
        <el-descriptions-item label="质检门禁">
          <template v-if="detail.sourceTaskId && qcByTask[detail.sourceTaskId]">
            <el-tag size="small" :type="gateTagType(qcByTask[detail.sourceTaskId].gate)">
              {{ qcByTask[detail.sourceTaskId].gate }} · {{ qcByTask[detail.sourceTaskId].label }}
            </el-tag>
          </template>
          <el-button
            v-else-if="detail.sourceTaskId"
            link
            type="primary"
            @click="loadQcForProduct(detail)"
          >加载门禁</el-button>
          <span v-else class="muted">未绑定算法（手工产品）</span>
        </el-descriptions-item>
        <el-descriptions-item label="生产作业">
          <el-button link type="primary" @click="lineage.toProduction({ magMapId: detail.id })">按产品查作业</el-button>
        </el-descriptions-item>
        <el-descriptions-item label="生效时间">{{ detail.validFrom || '—' }}</el-descriptions-item>
        <el-descriptions-item label="失效时间">{{ detail.validTo || '—' }}</el-descriptions-item>
        <el-descriptions-item label="发布时间">{{ detail.publishedAt || '—' }}</el-descriptions-item>
        <el-descriptions-item label="发布人">{{ detail.publishedBy || detail.createdBy || '—' }}</el-descriptions-item>
        <el-descriptions-item label="变更说明">{{ detail.changeNote || '—' }}</el-descriptions-item>
      </el-descriptions>

      <div class="detail-block">
        <div class="db-title">
          版本对比
          <el-select
            :model-value="compareId"
            clearable
            placeholder="选择同编码另一版本"
            style="width: 220px; margin-left: 10px"
            size="small"
            @update:model-value="onCompareChange"
          >
            <el-option
              v-for="s in siblings"
              :key="s.id"
              :label="`${s.version || '—'} · ${dictOf(MAP_PROD_STATUS, s.status).label} (#${s.id})`"
              :value="s.id"
            />
          </el-select>
        </div>
        <el-empty v-if="!siblings.length" description="本页无同编码其它版本" :image-size="40" />
        <el-table
          v-else-if="compareTarget"
          :data="versionDiff"
          size="small"
          stripe
          max-height="220"
          :row-class-name="diffRowClass"
        >
          <el-table-column prop="field" label="字段" width="100" />
          <el-table-column :label="`本版 ${detail?.version || ''}`" min-width="120">
            <template #default="{ row }">{{ row.left }}</template>
          </el-table-column>
          <el-table-column :label="`对比 ${compareTarget.version || ''}`" min-width="120">
            <template #default="{ row }"><span :class="{ changed: row.changed }">{{ row.right }}</span></template>
          </el-table-column>
        </el-table>
      </div>

      <div class="detail-block" v-loading="coverageLoading || compareLoading">
        <div class="db-title">覆盖单元（{{ coverage.length }}）</div>
        <div v-if="compareTarget" class="cov-cmp">
          <div class="cov-item">
            <span>本版覆盖</span>
            <b>{{ coverageCompare.curCovered }}/{{ coverageCompare.curTotal }}</b>
            <em>{{ pct(coverageCompare.curRatio) }}</em>
          </div>
          <div class="cov-item">
            <span>对比版</span>
            <b>{{ coverageCompare.othCovered }}/{{ coverageCompare.othTotal }}</b>
            <em>{{ pct(coverageCompare.othRatio) }}</em>
          </div>
          <div class="cov-item">
            <span>差值</span>
            <b :class="(coverageCompare.delta ?? 0) >= 0 ? 'up' : 'down'">
              {{ coverageCompare.delta == null ? '—' : ((coverageCompare.delta >= 0 ? '+' : '') + (coverageCompare.delta * 100).toFixed(1) + '%') }}
            </b>
          </div>
        </div>
        <el-table v-if="coverage.length" :data="coverage" size="small" max-height="240" stripe>
          <el-table-column prop="cellCode" label="单元" width="120" show-overflow-tooltip />
          <el-table-column label="覆盖" width="80">
            <template #default="{ row }">
              <el-tag size="small" :type="row.covered ? 'success' : 'info'" effect="plain">
                {{ row.covered ? '是' : '否' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="sigmaNt" label="σ(nT)" width="90" align="right">
            <template #default="{ row }">{{ row.sigmaNt ?? '—' }}</template>
          </el-table-column>
          <el-table-column prop="quality" label="质量" min-width="100">
            <template #default="{ row }">{{ row.quality || '—' }}</template>
          </el-table-column>
          <template #empty>暂无覆盖数据</template>
        </el-table>
        <el-empty v-else description="暂无覆盖数据" :image-size="50" />
      </div>

      <template #footer>
        <el-button @click="drawer = false">关闭</el-button>
        <el-button type="primary" @click="detail && (openEdit(detail), (drawer = false))">编辑</el-button>
      </template>
    </el-drawer>
  </div>
</template>

<style scoped>
.summary {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
.summary b {
  color: var(--hud-accent, #00d4ff);
}
.mini-bar {
  position: relative;
  height: 16px;
  background: var(--hud-panel2, #111820);
  border-radius: var(--el-border-radius-base, 0);
  overflow: hidden;
}
.mb-fill {
  position: absolute;
  inset: 0 auto 0 0;
  background: linear-gradient(90deg, var(--hud-accent), var(--hud-accent));
  border-radius: 8px;
}
.mb-text {
  position: relative;
  z-index: 1;
  font-size: 11px;
  line-height: 16px;
  padding-left: 6px;
  color: var(--hud-text);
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
.muted {
  color: var(--hud-muted, #8b9bb4);
}
.changed {
  color: var(--hud-yellow, #faad14);
  font-weight: 600;
}
:deep(.diff-changed) > td {
  background: rgba(250, 173, 20, 0.06) !important;
}
.cov-cmp {
  display: flex;
  gap: 16px;
  margin-bottom: 10px;
  flex-wrap: wrap;
}
.cov-item {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 100px;
  font-size: 12px;
  color: var(--hud-muted);
}
.cov-item b {
  color: var(--hud-text);
  font-size: 15px;
}
.cov-item em {
  font-style: normal;
  color: var(--hud-accent, #00d4ff);
}
.cov-item .up {
  color: var(--hud-green, #00e676);
}
.cov-item .down {
  color: var(--hud-red, #ff4d4f);
}
</style>
