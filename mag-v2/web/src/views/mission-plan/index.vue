<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue';
import { ElMessage, ElMessageBox } from 'element-plus';
import PageHead from '@/components/PageHead.vue';
import LineChart from '@/components/LineChart.vue';
import RouteEditor from '@/components/RouteEditor.vue';
import { usePagedList } from '@/composables/usePagedList';
import {
  listPlans,
  addPlan,
  updatePlan,
  delPlan,
  generateRoute,
  validatePlan,
  submitPlan
} from '@/api/mag/plan';
import { airspaceConflictCheck } from '@/api/mag/gis';
import type { MagPlan } from '@/api/mag/types';
import { PLAN_STATUS, MISSION_TYPE, dictOf, textOf } from '@/config/biz-dict';
import TaskGisScene, { type GisSceneItem } from '../tasks/TaskGisScene.vue';

const { loading, rows, total, query, load, search, reset } = usePagedList<MagPlan>(listPlans, {
  planName: undefined,
  missionType: undefined,
  status: undefined,
  orderByColumn: 'id',
  isAsc: 'desc'
});

const selected = ref<MagPlan[]>([]);
const activeId = ref<number | null>(null);

function planHasRoute(row: MagPlan) {
  if (!row.routeJson) return false;
  try {
    const parsed = JSON.parse(row.routeJson) as { type?: string; coordinates?: unknown[] };
    return parsed.type === 'LineString' && Array.isArray(parsed.coordinates) && parsed.coordinates.length >= 2;
  } catch {
    return false;
  }
}

watch(rows, (list) => {
  if (activeId.value != null && list.some((row) => row.id === activeId.value)) return;
  const hit = list.find(planHasRoute) ?? list[0];
  activeId.value = hit?.id ?? null;
});

function pickPlan(row: MagPlan) {
  activeId.value = row.id;
}

function planMeta(row: MagPlan) {
  const check = row.routeValid === true ? '校验通过' : row.routeValid === false ? '校验未过' : '未校验';
  const overlap = row.overlapPct != null ? `${row.overlapPct}%` : '—';
  const nfz = row.nfzConflict ? ' · 禁飞冲突' : '';
  return `航点 ${row.waypoints ?? '—'} · 重叠 ${overlap} · ${check}${nfz}`;
}

const sceneItems = computed<GisSceneItem[]>(() =>
  rows.value.map((row) => ({
    id: row.id,
    title: row.planName || '未命名规划',
    code: row.scanPattern || '—',
    status: row.status,
    statusLabel: dictOf(PLAN_STATUS, row.status).label,
    statusTag: dictOf(PLAN_STATUS, row.status).tag,
    typeLabel: textOf(MISSION_TYPE, row.missionType),
    heightLayer: row.heightLayer,
    route: row.routeJson,
    meta: planMeta(row),
    color: row.routeValid === false || row.status === 'INVALID' ? '#f85149' : undefined,
    missionId: row.missionId
  }))
);

const activePlan = computed(() => rows.value.find((row) => row.id === activeId.value) ?? null);

const stats = computed(() => {
  let valid = 0;
  let invalid = 0;
  let submitted = 0;
  for (const r of rows.value) {
    if (r.routeValid) valid += 1;
    else if (r.routeValid === false) invalid += 1;
    if (r.status === 'SUBMITTED' || r.status === 'CONVERTED') submitted += 1;
  }
  return [
    { label: '规划总数', value: total.value },
    { label: '本页校验通过', value: valid, tone: 'ok' as const },
    { label: '本页校验未过', value: invalid, tone: 'bad' as const },
    { label: '本页已提交', value: submitted }
  ];
});

/* ---------------- 详情 / 航线预览 ---------------- */
const detail = ref<MagPlan | null>(null);
const drawer = ref(false);
function parseJson(s?: string | null) {
  if (!s) return null;
  try {
    return JSON.parse(s);
  } catch {
    return null;
  }
}
function openDetail(row: MagPlan) {
  detail.value = row;
  drawer.value = true;
}
const detailRoute = computed(() => parseJson(detail.value?.routeJson));
const detailSensors = computed(() => parseJson(detail.value?.sensorsJson));
const detailValidation = computed(() => parseJson(detail.value?.validationJson));

/** 航线轨迹图（经纬度 → 相对折线） */
const routeChart = computed(() => {
  const coords: number[][] = detailRoute.value?.coordinates ?? [];
  if (!coords.length) return { series: [], labels: [] };
  return {
    series: [
      { name: '经度', color: '#1677ff', values: coords.map((c) => c[0]) },
      { name: '纬度', color: '#52c41a', values: coords.map((c) => c[1]) }
    ],
    labels: coords.map((_, i) => `P${i + 1}`)
  };
});
const waypointCount = computed(() => routeChart.value.series[0]?.values.length ?? 0);

/* ---------------- 新增 / 编辑 ---------------- */
const formVisible = ref(false);
const formMode = ref<'add' | 'edit'>('add');
const formRef = ref();
const saving = ref(false);
const form = reactive<Partial<MagPlan>>({
  planName: '',
  missionType: 'mapping',
  scanPattern: 'manual',
  heightLayer: '100m',
  overlapPct: 30,
  speedMs: 8,
  sampleRateHz: 100
});
const rules = {
  planName: [{ required: true, message: '请输入规划名称', trigger: 'blur' }],
  missionType: [{ required: true, message: '请选择任务类型', trigger: 'change' }]
};

function openAdd() {
  formMode.value = 'add';
  Object.assign(form, {
    id: undefined,
    planName: '',
    missionType: 'mapping',
    scanPattern: 'manual',
    heightLayer: '100m',
    overlapPct: 30,
    speedMs: 8,
    sampleRateHz: 100
  });
  formVisible.value = true;
}
function openEdit(row: MagPlan) {
  formMode.value = 'edit';
  Object.assign(form, {
    id: row.id,
    planName: row.planName,
    missionType: row.missionType,
    scanPattern: row.scanPattern,
    heightLayer: row.heightLayer,
    overlapPct: row.overlapPct,
    speedMs: row.speedMs,
    sampleRateHz: row.sampleRateHz
  });
  formVisible.value = true;
}
async function submitForm() {
  const ok = await formRef.value?.validate().catch(() => false);
  if (!ok) return;
  saving.value = true;
  try {
    if (formMode.value === 'add') {
      await addPlan({ ...form });
      ElMessage.success('规划已创建');
    } else {
      await updatePlan({ ...form });
      ElMessage.success('规划已更新');
    }
    formVisible.value = false;
    await load();
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '保存失败');
  } finally {
    saving.value = false;
  }
}

/* ---------------- 删除 ---------------- */
async function removeOne(row: MagPlan) {
  try {
    await ElMessageBox.confirm(`确定删除规划「${row.planName}」？`, '删除确认', { type: 'warning' });
  } catch {
    return;
  }
  try {
    await delPlan(row.id);
    ElMessage.success('已删除');
    await load();
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '删除失败');
  }
}
async function removeBatch() {
  if (!selected.value.length) return;
  try {
    await ElMessageBox.confirm(`确定删除选中的 ${selected.value.length} 项规划？`, '批量删除', { type: 'warning' });
  } catch {
    return;
  }
  try {
    await delPlan(selected.value.map((r) => r.id).join(','));
    ElMessage.success('已批量删除');
    selected.value = [];
    await load();
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '删除失败');
  }
}

/* ---------------- 业务动作 ---------------- */
const acting = ref(0);
async function runAction(row: MagPlan, label: string, fn: (id: number) => Promise<unknown>, confirmText?: string) {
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

/* ---------------- 空域核查（3D：航线 × 限制类空域垂直相交） ---------------- */

/** "100m" / "100 米" / "100" → 100；解析失败返回 null（退化为平面判定） */
function parseHeightLayer(heightLayer?: string | null): number | null {
  if (!heightLayer) return null;
  const m = String(heightLayer).match(/(\d+(?:\.\d+)?)/);
  if (!m) return null;
  const v = Number(m[1]);
  return Number.isFinite(v) && v > 0 ? v : null;
}

async function checkPlanAirspace(row: MagPlan) {
  if (!planHasRoute(row)) {
    ElMessage.warning('该规划还没有航线，请先生成航线');
    return;
  }
  acting.value = row.id;
  try {
    const geometry = JSON.parse(row.routeJson!) as Record<string, unknown>;
    const ceiling = parseHeightLayer(row.heightLayer);
    const res = await airspaceConflictCheck({
      projectId: Number(row.projectId ?? 0) || undefined,
      geometry,
      altitudeMin: 0,
      altitudeMax: ceiling
    });
    const r = res.data;
    if (!r) {
      ElMessage.warning('空域核查无结果');
      return;
    }
    const lines: string[] = r.hasConflict
      ? r.conflicts.map((c) => `· ${c.name}（${c.altitudeMin ?? '地面'}~${c.altitudeMax ?? '无限高'}m）`)
      : [];
    const html = r.hasConflict
      ? `<div style="text-align:left">航线与 <b>${r.conflicts.length}</b> 个限制空域冲突（飞行高度 ≤ ${ceiling ?? '不限'}m）：`
          + `<div style="margin:8px 0 0">${lines.join('<br/>')}</div></div>`
      : `<div style="text-align:left">航线未与限制类空域冲突${ceiling != null ? `（飞行高度 ≤ ${ceiling}m）` : ''}。</div>`;
    await ElMessageBox.alert(html, r.hasConflict ? '空域核查：发现冲突' : '空域核查：通过', {
      type: r.hasConflict ? 'warning' : 'success',
      dangerouslyUseHTMLString: true,
      confirmButtonText: '知道了'
    });
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '空域核查失败');
  } finally {
    acting.value = 0;
  }
}

onMounted(load);

/* ---------------- 航线编辑（航点增删拖动 / 高度 / 导入导出） ---------------- */
const routeEditorVisible = ref(false);
const routeEditorPlan = ref<MagPlan | null>(null);
const routeSaving = ref(false);

function openRouteEditor(row: MagPlan) {
  routeEditorPlan.value = row;
  routeEditorVisible.value = true;
}

async function saveRoute(payload: { routeJson: string; waypoints: number }) {
  const target = routeEditorPlan.value;
  if (!target) return;
  routeSaving.value = true;
  try {
    await updatePlan({ id: target.id, routeJson: payload.routeJson, waypoints: payload.waypoints });
    ElMessage.success(`航线已保存（${payload.waypoints} 个航点）`);
    routeEditorVisible.value = false;
    await load();
    if (detail.value?.id === target.id) {
      detail.value = rows.value.find((r) => r.id === target.id) ?? detail.value;
    }
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '保存航线失败');
  } finally {
    routeSaving.value = false;
  }
}

function openRouteFromDetail() {
  const id = detail.value?.id;
  if (id == null) return;
  const fresh = rows.value.find((r) => r.id === id) ?? detail.value;
  if (fresh) openRouteEditor(fresh);
}
</script>

<template>
  <div class="admin-page">
    <PageHead :stats="stats">
      <template #actions>
        <el-button v-if="selected.length" type="danger" plain @click="removeBatch">批量删除（{{ selected.length }}）</el-button>
        <el-button type="primary" @click="openAdd">新建规划</el-button>
      </template>
    </PageHead>

    <el-card shadow="never">
      <el-form class="admin-search" inline @submit.prevent>
        <el-form-item label="规划名称">
          <el-input v-model="query.planName" clearable placeholder="模糊匹配" style="width: 180px" @keyup.enter="search" />
        </el-form-item>
        <el-form-item label="类型">
          <el-select v-model="query.missionType" clearable placeholder="全部" style="width: 130px">
            <el-option v-for="(v, k) in MISSION_TYPE" :key="k" :label="v" :value="k" />
          </el-select>
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="query.status" clearable placeholder="全部" style="width: 130px">
            <el-option v-for="(v, k) in PLAN_STATUS" :key="k" :label="v.label" :value="k" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="search">搜索</el-button>
          <el-button @click="reset">重置</el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <div class="task-split">
    <el-card shadow="never" class="task-list">
      <template #header>
        <div class="admin-card-head">
          <span>规划清单</span>
          <span class="summary">共 <b>{{ total }}</b> 项 · 点一行，场景定位航线</span>
        </div>
      </template>

      <el-table
        v-loading="loading"
        :data="rows"
        stripe
        row-key="id"
        highlight-current-row
        :current-row-key="activeId ?? undefined"
        @selection-change="(v: MagPlan[]) => (selected = v)"
        @row-click="pickPlan"
      >
        <el-table-column type="selection" width="44" />
        <el-table-column prop="id" label="ID" width="70" />
        <el-table-column prop="planName" label="规划名称" min-width="180" />
        <el-table-column label="类型" width="100">
          <template #default="{ row }">{{ textOf(MISSION_TYPE, row.missionType) }}</template>
        </el-table-column>
        <el-table-column prop="scanPattern" label="扫描模式" width="100">
          <template #default="{ row }">{{ row.scanPattern || '—' }}</template>
        </el-table-column>
        <el-table-column label="航点" width="80">
          <template #default="{ row }">{{ row.waypoints ?? '—' }}</template>
        </el-table-column>
        <el-table-column label="高度/重叠" width="120">
          <template #default="{ row }">
            {{ row.heightLayer || '—' }} / {{ row.overlapPct != null ? row.overlapPct + '%' : '—' }}
          </template>
        </el-table-column>
        <el-table-column label="航线校验" width="100">
          <template #default="{ row }">
            <el-tag v-if="row.routeValid === true" size="small" type="success" effect="plain">通过</el-tag>
            <el-tag v-else-if="row.routeValid === false" size="small" type="danger" effect="plain">未通过</el-tag>
            <span v-else class="muted">未校验</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="106">
          <template #default="{ row }">
            <el-tag size="small" :type="dictOf(PLAN_STATUS, row.status).tag" effect="light">
              {{ dictOf(PLAN_STATUS, row.status).label }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="createdAt" label="创建时间" min-width="160">
          <template #default="{ row }">{{ row.createdAt || '—' }}</template>
        </el-table-column>
        <el-table-column label="操作" width="290" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openDetail(row)">详情</el-button>
            <el-button link type="primary" :loading="acting === row.id" @click="runAction(row, '生成航线', generateRoute)">生成航线</el-button>
            <el-button link type="primary" :loading="acting === row.id" @click="runAction(row, '校验', validatePlan)">校验</el-button>
            <el-button link type="warning" :loading="acting === row.id" @click="checkPlanAirspace(row)">空域核查</el-button>
            <el-button v-if="!row.missionId" link type="success" :loading="acting === row.id" @click="runAction(row, '提交', submitPlan, '提交后将转为飞行任务，确定继续？')">提交</el-button>
            <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button link type="danger" @click="removeOne(row)">删除</el-button>
          </template>
        </el-table-column>
        <template #empty>暂无规划</template>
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
      :items="sceneItems"
      :selected-id="activeId"
      title="规划场景"
      empty-text="点左侧规划，或点地图上的航线。生成航线后，二维和三维会画出这条航线。"
      @select="activeId = $event"
    >
      <template #actions>
        <el-button size="small" :disabled="!activePlan" @click="activePlan && openDetail(activePlan)">详情</el-button>
        <el-button size="small" type="primary" plain :disabled="!activePlan" @click="activePlan && openRouteEditor(activePlan)">编辑航线</el-button>
        <el-button size="small" type="warning" plain :disabled="!activePlan" :loading="acting === activePlan?.id" @click="activePlan && checkPlanAirspace(activePlan)">空域核查</el-button>
        <el-button size="small" :disabled="!activePlan" :loading="acting === activePlan?.id" @click="activePlan && runAction(activePlan, '生成航线', generateRoute)">生成航线</el-button>
        <el-button size="small" :disabled="!activePlan" :loading="acting === activePlan?.id" @click="activePlan && runAction(activePlan, '校验', validatePlan)">校验</el-button>
        <el-button
          v-if="activePlan && !activePlan.missionId"
          size="small"
          type="success"
          :loading="acting === activePlan.id"
          @click="runAction(activePlan, '提交', submitPlan, '提交后将转为飞行任务，确定继续？')"
        >提交</el-button>
      </template>
    </TaskGisScene>
    </div>

    <!-- 详情抽屉 -->
    <el-drawer v-model="drawer" title="规划详情" size="560px">
      <template v-if="detail">
        <el-descriptions :column="1" border>
          <el-descriptions-item label="ID">{{ detail.id }}</el-descriptions-item>
          <el-descriptions-item label="规划名称">{{ detail.planName || '—' }}</el-descriptions-item>
          <el-descriptions-item label="任务类型">{{ textOf(MISSION_TYPE, detail.missionType) }}</el-descriptions-item>
          <el-descriptions-item label="状态">
            <el-tag size="small" :type="dictOf(PLAN_STATUS, detail.status).tag">
              {{ dictOf(PLAN_STATUS, detail.status).label }}
            </el-tag>
          </el-descriptions-item>
          <el-descriptions-item label="关联任务">{{ detail.missionId ?? '—' }}</el-descriptions-item>
          <el-descriptions-item label="航点数">{{ waypointCount || detail.waypoints || '—' }}</el-descriptions-item>
          <el-descriptions-item label="禁飞冲突">{{ detail.nfzConflict ? '有' : '无' }}</el-descriptions-item>
          <el-descriptions-item label="创建时间">{{ detail.createdAt || '—' }}</el-descriptions-item>
        </el-descriptions>

        <div v-if="waypointCount" class="detail-block">
          <div class="db-title">航线轨迹（{{ waypointCount }} 航点）</div>
          <LineChart :series="routeChart.series" :labels="routeChart.labels" :height="200" unit="" />
        </div>

        <div v-if="detailSensors" class="detail-block">
          <div class="db-title">传感器配置</div>
          <div class="tag-row">
            <el-tag v-for="(v, k) in detailSensors" :key="k" :type="v ? 'success' : 'info'" size="small" effect="plain">
              {{ k }}：{{ v ? '开' : '关' }}
            </el-tag>
          </div>
        </div>

        <div v-if="detailValidation" class="detail-block">
          <div class="db-title">校验明细</div>
          <div class="tag-row">
            <el-tag v-for="(v, k) in detailValidation" :key="k" :type="v ? 'success' : 'danger'" size="small" effect="plain">
              {{ k }}：{{ v ? '通过' : '未过' }}
            </el-tag>
          </div>
        </div>
      </template>
      <template #footer>
        <el-button @click="drawer = false">关闭</el-button>
        <el-button type="primary" @click="openRouteFromDetail">编辑航线</el-button>
      </template>
    </el-drawer>

    <!-- 新增/编辑 -->
    <el-dialog v-model="formVisible" :title="formMode === 'add' ? '新建航线规划' : '编辑航线规划'" width="560px">
      <el-form ref="formRef" :model="form" :rules="rules" label-width="100px">
        <el-form-item label="规划名称" prop="planName">
          <el-input v-model="form.planName" placeholder="请输入规划名称" />
        </el-form-item>
        <el-form-item label="任务类型" prop="missionType">
          <el-select v-model="form.missionType" style="width: 100%">
            <el-option v-for="(v, k) in MISSION_TYPE" :key="k" :label="v" :value="k" />
          </el-select>
        </el-form-item>
        <el-form-item label="扫描模式">
          <el-select v-model="form.scanPattern" style="width: 100%">
            <el-option label="手动布点" value="manual" />
            <el-option label="蛇形扫描" value="serpentine" />
            <el-option label="平行线" value="parallel" />
            <el-option label="网格" value="grid" />
          </el-select>
        </el-form-item>
        <el-form-item label="高度层">
          <el-select v-model="form.heightLayer" style="width: 100%" allow-create filterable>
            <el-option label="50m" value="50m" />
            <el-option label="100m" value="100m" />
            <el-option label="150m" value="150m" />
          </el-select>
        </el-form-item>
        <el-form-item label="重叠率(%)">
          <el-input-number v-model="form.overlapPct" :min="0" :max="90" :step="5" style="width: 100%" />
        </el-form-item>
        <el-form-item label="飞行速度(m/s)">
          <el-input-number v-model="form.speedMs" :min="1" :max="30" style="width: 100%" />
        </el-form-item>
        <el-form-item label="采样率(Hz)">
          <el-input-number v-model="form.sampleRateHz" :min="1" :max="1000" :step="10" style="width: 100%" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="formVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submitForm">保存</el-button>
      </template>
    </el-dialog>

    <!-- 航线编辑：航点增删/拖动/高度 + KML/GeoJSON/CSV 导入导出 -->
    <el-dialog
      v-model="routeEditorVisible"
      title="航线编辑（航点 / 高度 / 导入导出）"
      width="1120px"
      top="5vh"
      destroy-on-close
    >
      <RouteEditor
        v-if="routeEditorPlan"
        :initial-route="routeEditorPlan.routeJson"
        :height-layer="routeEditorPlan.heightLayer"
        :speed-ms="routeEditorPlan.speedMs"
        :saving="routeSaving"
        @save="saveRoute"
        @cancel="routeEditorVisible = false"
      />
    </el-dialog>
  </div>
</template>

<style scoped>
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
.detail-block {
  margin-top: 16px;
}
.db-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--el-text-color-regular);
  margin-bottom: 8px;
}
.tag-row {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}
</style>
