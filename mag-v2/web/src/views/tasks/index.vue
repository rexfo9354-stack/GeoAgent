<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue';
import { ElMessage, ElMessageBox } from 'element-plus';
import PageHead from '@/components/PageHead.vue';
import { usePagedList } from '@/composables/usePagedList';
import {
  listMissions,
  addMission,
  updateMission,
  delMission,
  validateRoute,
  approveMission,
  rejectMission,
  publishMission,
  dispatchMission,
  pauseMission,
  resumeMission,
  cancelMission
} from '@/api/mag/mission';
import type { MagMission } from '@/api/mag/types';
import { MISSION_STATUS, MISSION_TYPE, MISSION_TYPE_CREATABLE, PRIORITY, dictOf, textOf } from '@/config/biz-dict';
import TaskGisScene, { type GisSceneItem } from './TaskGisScene.vue';
import { useVehicleLineage } from '@/composables/useVehicleLineage';

const vehicleLineage = useVehicleLineage();

const { loading, rows, total, query, load, search, reset } = usePagedList<MagMission>(listMissions, {
  name: undefined,
  code: undefined,
  status: undefined,
  missionType: undefined,
  orderByColumn: 'id',
  isAsc: 'desc'
});

const selected = ref<MagMission[]>([]);
const activeId = ref<number | null>(null);

function missionHasRoute(row: MagMission) {
  if (!row.route) return false;
  try {
    const parsed = JSON.parse(row.route) as { type?: string; coordinates?: unknown[]; geometry?: { type?: string } };
    const type = parsed.type || parsed.geometry?.type;
    const coords = parsed.type === 'LineString' ? parsed.coordinates : undefined;
    return type === 'LineString' && Array.isArray(coords) && coords.length >= 2;
  } catch {
    return false;
  }
}

watch(rows, (list) => {
  if (activeId.value != null && list.some((row) => row.id === activeId.value)) return;
  const hit = list.find(missionHasRoute) ?? list[0];
  activeId.value = hit?.id ?? null;
});

function pickMission(row: MagMission) {
  activeId.value = row.id;
}

const sceneItems = computed<GisSceneItem[]>(() =>
  rows.value.map((row) => ({
    id: row.id,
    title: row.name || '未命名任务',
    code: row.code || '—',
    status: row.status,
    statusLabel: dictOf(MISSION_STATUS, row.status).label,
    statusTag: dictOf(MISSION_STATUS, row.status).tag,
    typeLabel: textOf(MISSION_TYPE, row.missionType),
    heightLayer: row.heightLayer,
    route: row.route,
    meta: `进度 ${row.progress ?? 0}%`,
    missionId: row.id
  }))
);

const activeMission = computed(() => rows.value.find((row) => row.id === activeId.value) ?? null);

const stats = computed(() => {
  let exec = 0;
  let pending = 0;
  let done = 0;
  for (const r of rows.value) {
    if (r.status === 'EXECUTING') exec += 1;
    else if (r.status === 'PENDING_REVIEW' || r.status === 'APPROVED') pending += 1;
    else if (r.status === 'COMPLETED') done += 1;
  }
  return [
    { label: '任务总数', value: total.value },
    { label: '本页执行中', value: exec, tone: 'ok' as const },
    { label: '待审核/待下发', value: pending, tone: 'warn' as const },
    { label: '本页已完成', value: done, tone: 'ok' as const }
  ];
});

/* ---------------- 详情 ---------------- */
const detail = ref<MagMission | null>(null);
const drawer = ref(false);
function openDetail(row: MagMission) {
  detail.value = row;
  drawer.value = true;
}
function parseJson(s?: string | null) {
  if (!s) return null;
  try {
    return JSON.parse(s);
  } catch {
    return null;
  }
}
const detailParams = computed(() => parseJson(detail.value?.paramsSnapshot));
const detailRoute = computed(() => parseJson(detail.value?.route));

/* ---------------- 新增 / 编辑 ---------------- */
const formVisible = ref(false);
const formMode = ref<'add' | 'edit'>('add');
const formRef = ref();
const saving = ref(false);
const PROJECTS = [
  { id: 1, name: '华东试验场' },
  { id: 2, name: '西北管廊区' },
  { id: 3, name: '演示项目' }
];

const form = reactive<Partial<MagMission>>({
  name: '',
  code: '',
  missionType: 'mapping',
  projectId: 1,
  priority: 'normal',
  heightLayer: '100m',
  status: 'DRAFT'
});

const rules = {
  name: [{ required: true, message: '请输入任务名称', trigger: 'blur' }],
  missionType: [{ required: true, message: '请选择任务类型', trigger: 'change' }],
  projectId: [{ required: true, message: '请选择所属项目', trigger: 'change' }]
};

function genMissionCode(missionType?: string) {
  const prefix = missionType === 'calibration' ? 'CAL' : missionType === 'recheck' ? 'CHK' : missionType === 'gnss_denied_nav' ? 'GNSS' : 'MAP';
  const n = Math.floor(1000 + Math.random() * 9000);
  return `${prefix}-${new Date().getFullYear()}-${n}`;
}

function openAdd() {
  formMode.value = 'add';
  Object.assign(form, {
    id: undefined,
    name: '',
    code: '',
    missionType: 'mapping',
    projectId: 1,
    priority: 'normal',
    heightLayer: '100m',
    status: 'DRAFT'
  });
  formVisible.value = true;
}
function openEdit(row: MagMission) {
  formMode.value = 'edit';
  Object.assign(form, {
    id: row.id,
    name: row.name,
    code: row.code,
    missionType: row.missionType,
    projectId: row.projectId ?? 1,
    priority: row.priority,
    heightLayer: row.heightLayer,
    status: row.status
  });
  formVisible.value = true;
}

async function submitForm() {
  const ok = await formRef.value?.validate().catch(() => false);
  if (!ok) return;
  saving.value = true;
  try {
    if (formMode.value === 'add') {
      await addMission({
        ...form,
        projectId: form.projectId ?? 1,
        code: form.code?.trim() || genMissionCode(form.missionType)
      });
      ElMessage.success('任务已创建');
    } else {
      await updateMission({ ...form });
      ElMessage.success('任务已更新');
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
async function removeOne(row: MagMission) {
  try {
    await ElMessageBox.confirm(`确定删除任务「${row.name || row.code}」？`, '删除确认', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消'
    });
  } catch {
    return;
  }
  try {
    await delMission(row.id);
    ElMessage.success('已删除');
    await load();
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '删除失败');
  }
}
async function removeBatch() {
  if (!selected.value.length) return;
  try {
    await ElMessageBox.confirm(`确定删除选中的 ${selected.value.length} 项任务？`, '批量删除', {
      type: 'warning'
    });
  } catch {
    return;
  }
  try {
    await delMission(selected.value.map((r) => r.id).join(','));
    ElMessage.success('已批量删除');
    selected.value = [];
    await load();
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '删除失败');
  }
}

/* ---------------- 业务动作 ---------------- */
const acting = ref(0);
async function runAction(
  row: MagMission,
  label: string,
  fn: (id: number) => Promise<unknown>,
  confirmText?: string
) {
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

/* 驳回：带原因 */
const rejectVisible = ref(false);
const rejectRow = ref<MagMission | null>(null);
const rejectComment = ref('');
function openReject(row: MagMission) {
  rejectRow.value = row;
  rejectComment.value = '';
  rejectVisible.value = true;
}
async function submitReject() {
  if (!rejectRow.value) return;
  try {
    await rejectMission(rejectRow.value.id, { comment: rejectComment.value });
    ElMessage.success('已驳回');
    rejectVisible.value = false;
    await load();
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '驳回失败');
  }
}

/* 下发：选择设备 */
const dispatchVisible = ref(false);
const dispatchRow = ref<MagMission | null>(null);
const dispatchDevice = ref<number | undefined>(undefined);
function openDispatch(row: MagMission) {
  dispatchRow.value = row;
  dispatchDevice.value = undefined;
  dispatchVisible.value = true;
}
async function submitDispatch() {
  if (!dispatchRow.value) return;
  try {
    await dispatchMission(dispatchRow.value.id, { deviceId: dispatchDevice.value });
    ElMessage.success('已下发');
    dispatchVisible.value = false;
    await load();
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '下发失败');
  }
}

/* 航线校验 */
const validateVisible = ref(false);
const validateLoading = ref(false);
const validateResult = ref<Record<string, unknown> | null>(null);
async function openValidate(row: MagMission) {
  validateVisible.value = true;
  validateLoading.value = true;
  validateResult.value = null;
  try {
    // 契约 route 为 GeoJSON Map：库里存的是 JSON 字符串，需先解析（此前直传字符串会让后端 Map 绑定失败）
    let routeBody: Record<string, unknown> | undefined;
    if (typeof row.route === 'string' && row.route.trim()) {
      routeBody = JSON.parse(row.route) as Record<string, unknown>;
    } else if (row.route && typeof row.route === 'object') {
      routeBody = row.route as unknown as Record<string, unknown>;
    }
    const res = await validateRoute({
      projectId: row.projectId ?? undefined,
      missionId: row.id,
      route: routeBody,
      heightLayer: row.heightLayer ?? undefined
    });
    validateResult.value = (res.data as unknown as Record<string, unknown>) ?? {};
  } catch (e) {
    validateResult.value = { error: e instanceof Error ? e.message : '校验失败' };
  } finally {
    validateLoading.value = false;
  }
}

onMounted(load);
</script>

<template>
  <div class="admin-page">
    <PageHead :stats="stats">
      <template #actions>
        <el-button @click="vehicleLineage.toLedger()">载具专题</el-button>
        <el-button v-if="selected.length" type="danger" plain @click="removeBatch">
          批量删除（{{ selected.length }}）
        </el-button>
        <el-button type="primary" @click="openAdd">新建任务</el-button>
      </template>
    </PageHead>

    <el-card shadow="never">
      <el-form class="admin-search" inline @submit.prevent>
        <el-form-item label="任务名称">
          <el-input v-model="query.name" clearable placeholder="模糊匹配" style="width: 170px" @keyup.enter="search" />
        </el-form-item>
        <el-form-item label="任务编码">
          <el-input v-model="query.code" clearable placeholder="如 MAP-2026" style="width: 160px" @keyup.enter="search" />
        </el-form-item>
        <el-form-item label="类型">
          <el-select v-model="query.missionType" clearable placeholder="全部" style="width: 130px">
            <el-option v-for="(v, k) in MISSION_TYPE" :key="k" :label="v" :value="k" />
          </el-select>
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="query.status" clearable placeholder="全部" style="width: 130px">
            <el-option v-for="(v, k) in MISSION_STATUS" :key="k" :label="v.label" :value="k" />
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
          <span>任务清单</span>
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
        @selection-change="(v: MagMission[]) => (selected = v)"
        @row-click="pickMission"
      >
        <el-table-column type="selection" width="44" />
        <el-table-column prop="id" label="ID" width="70" />
        <el-table-column label="任务名称 / 编码" min-width="220">
          <template #default="{ row }">
            <div class="cell-main">{{ row.name || '—' }}</div>
            <div class="cell-sub">{{ row.code || '—' }}</div>
          </template>
        </el-table-column>
        <el-table-column label="类型" width="100">
          <template #default="{ row }">{{ textOf(MISSION_TYPE, row.missionType) }}</template>
        </el-table-column>
        <el-table-column label="优先级" width="86">
          <template #default="{ row }">
            <el-tag size="small" :type="dictOf(PRIORITY, row.priority).tag" effect="plain">
              {{ dictOf(PRIORITY, row.priority).label }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="106">
          <template #default="{ row }">
            <el-tag size="small" :type="dictOf(MISSION_STATUS, row.status).tag" effect="light">
              {{ dictOf(MISSION_STATUS, row.status).label }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="进度" width="150">
          <template #default="{ row }">
            <el-progress
              v-if="row.progress != null"
              :percentage="Math.max(0, Math.min(100, Number(row.progress)))"
              :stroke-width="9"
              :color="row.status === 'FAILED' ? '#ff4d4f' : '#1677ff'"
            />
            <span v-else class="muted">—</span>
          </template>
        </el-table-column>
        <el-table-column prop="heightLayer" label="高度层" width="90">
          <template #default="{ row }">{{ row.heightLayer || '—' }}</template>
        </el-table-column>
        <el-table-column prop="publishTime" label="发布时间" min-width="160">
          <template #default="{ row }">{{ row.publishTime || '—' }}</template>
        </el-table-column>
        <el-table-column label="操作" width="230" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openDetail(row)">详情</el-button>
            <el-button link type="primary" @click="openValidate(row)">校验</el-button>
            <el-button v-if="row.status === 'DRAFT'" link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button v-if="row.status === 'PENDING_REVIEW'" link type="success" :loading="acting === row.id" @click="runAction(row, '审核通过', approveMission)">通过</el-button>
            <el-button v-if="row.status === 'PENDING_REVIEW'" link type="danger" @click="openReject(row)">驳回</el-button>
            <el-button v-if="row.status === 'APPROVED'" link type="primary" @click="runAction(row, '发布', publishMission)">发布</el-button>
            <el-button v-if="row.status === 'PUBLISHED'" link type="primary" @click="openDispatch(row)">下发</el-button>
            <el-button v-if="row.status === 'EXECUTING'" link type="warning" @click="runAction(row, '暂停', pauseMission)">暂停</el-button>
            <el-button v-if="row.status === 'PAUSED'" link type="success" @click="runAction(row, '恢复', resumeMission)">恢复</el-button>
            <el-button
              v-if="['EXECUTING', 'PAUSED', 'PUBLISHED', 'DISPATCHED'].includes(row.status || '')"
              link
              type="danger"
              @click="runAction(row, '取消', cancelMission, '取消后任务将终止，确定继续？')"
            >取消</el-button>
            <el-button v-if="['DRAFT', 'REJECTED', 'CANCELLED'].includes(row.status || '')" link type="danger" @click="removeOne(row)">删除</el-button>
          </template>
        </el-table-column>
        <template #empty>暂无任务</template>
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
      title="任务场景"
      empty-text="点左侧任务，或点地图上的航线，二维和三维会一起飞到该任务。"
      @select="activeId = $event"
    >
      <template #actions>
        <el-button size="small" :disabled="!activeMission" @click="activeMission && openDetail(activeMission)">详情</el-button>
        <el-button size="small" :disabled="!activeMission" @click="activeMission && openValidate(activeMission)">校验航线</el-button>
      </template>
    </TaskGisScene>
    </div>

    <!-- 详情抽屉 -->
    <el-drawer v-model="drawer" title="任务详情" size="480px">
      <template v-if="detail">
        <el-descriptions :column="1" border>
          <el-descriptions-item label="ID">{{ detail.id }}</el-descriptions-item>
          <el-descriptions-item label="任务名称">{{ detail.name || '—' }}</el-descriptions-item>
          <el-descriptions-item label="任务编码">{{ detail.code || '—' }}</el-descriptions-item>
          <el-descriptions-item label="类型">{{ textOf(MISSION_TYPE, detail.missionType) }}</el-descriptions-item>
          <el-descriptions-item label="状态">
            <el-tag size="small" :type="dictOf(MISSION_STATUS, detail.status).tag">
              {{ dictOf(MISSION_STATUS, detail.status).label }}
            </el-tag>
          </el-descriptions-item>
          <el-descriptions-item label="优先级">{{ dictOf(PRIORITY, detail.priority).label }}</el-descriptions-item>
          <el-descriptions-item label="高度层">{{ detail.heightLayer || '—' }}</el-descriptions-item>
          <el-descriptions-item label="进度">{{ detail.progress ?? 0 }}%</el-descriptions-item>
          <el-descriptions-item label="版本">v{{ detail.version ?? 1 }}</el-descriptions-item>
          <el-descriptions-item label="审核人">{{ detail.reviewer || '—' }}</el-descriptions-item>
          <el-descriptions-item label="审核意见">{{ detail.reviewerComment || '—' }}</el-descriptions-item>
          <el-descriptions-item label="发布时间">{{ detail.publishTime || '—' }}</el-descriptions-item>
          <el-descriptions-item label="创建人">{{ detail.createdBy || '—' }}</el-descriptions-item>
          <el-descriptions-item label="创建时间">{{ detail.createdAt || '—' }}</el-descriptions-item>
        </el-descriptions>

        <div v-if="detailParams" class="detail-block">
          <div class="db-title">参数快照</div>
          <el-descriptions :column="2" border size="small">
            <el-descriptions-item label="扫描模式">{{ detailParams.pattern || '—' }}</el-descriptions-item>
            <el-descriptions-item label="速度(m/s)">{{ detailParams.speedMs ?? '—' }}</el-descriptions-item>
            <el-descriptions-item label="重叠率">{{ detailParams.overlapPct != null ? detailParams.overlapPct + '%' : '—' }}</el-descriptions-item>
            <el-descriptions-item label="采样率(Hz)">{{ detailParams.sampleRateHz ?? '—' }}</el-descriptions-item>
            <el-descriptions-item label="航线校验">{{ detailParams.routeValid ? '通过' : '未通过' }}</el-descriptions-item>
            <el-descriptions-item label="禁飞冲突">{{ detailParams.nfzConflict ? '有' : '无' }}</el-descriptions-item>
          </el-descriptions>
        </div>

        <div v-if="detailRoute?.coordinates?.length" class="detail-block">
          <div class="db-title">航线（{{ detailRoute.coordinates.length }} 点）</div>
          <div class="coord-list">
            <span v-for="(c, i) in (detailRoute.coordinates as number[][])" :key="i" class="coord">
              {{ i + 1 }}. {{ c[0].toFixed(5) }}, {{ c[1].toFixed(5) }}
            </span>
          </div>
        </div>
      </template>
    </el-drawer>

    <!-- 新增/编辑 -->
    <el-dialog v-model="formVisible" :title="formMode === 'add' ? '新建任务' : '编辑任务'" width="520px">
      <el-form ref="formRef" :model="form" :rules="rules" label-width="88px">
        <el-form-item label="任务名称" prop="name">
          <el-input v-model="form.name" placeholder="请输入任务名称" />
        </el-form-item>
        <el-form-item label="任务编码">
          <el-input v-model="form.code" placeholder="留空则自动生成" />
        </el-form-item>
        <el-form-item label="所属项目" prop="projectId">
          <el-select v-model="form.projectId" style="width: 100%">
            <el-option v-for="p in PROJECTS" :key="p.id" :label="p.name" :value="p.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="任务类型" prop="missionType">
          <el-select v-model="form.missionType" style="width: 100%">
            <el-option v-for="k in MISSION_TYPE_CREATABLE" :key="k" :label="MISSION_TYPE[k]" :value="k" />
          </el-select>
        </el-form-item>
        <el-form-item label="优先级">
          <el-radio-group v-model="form.priority">
            <el-radio-button v-for="(v, k) in PRIORITY" :key="k" :value="k">{{ v.label }}</el-radio-button>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="高度层">
          <el-select v-model="form.heightLayer" style="width: 100%" allow-create filterable>
            <el-option label="50m" value="50m" />
            <el-option label="100m" value="100m" />
            <el-option label="150m" value="150m" />
            <el-option label="200m" value="200m" />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="formVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submitForm">保存</el-button>
      </template>
    </el-dialog>

    <!-- 驳回 -->
    <el-dialog v-model="rejectVisible" title="驳回任务" width="440px">
      <el-input v-model="rejectComment" type="textarea" :rows="3" placeholder="请输入驳回原因" />
      <template #footer>
        <el-button @click="rejectVisible = false">取消</el-button>
        <el-button type="danger" @click="submitReject">确认驳回</el-button>
      </template>
    </el-dialog>

    <!-- 下发 -->
    <el-dialog v-model="dispatchVisible" title="下发任务" width="440px">
      <el-form label-width="80px">
        <el-form-item label="任务">
          <span>{{ dispatchRow?.name }}（{{ dispatchRow?.code }}）</span>
        </el-form-item>
        <el-form-item label="指定终端">
          <el-input-number v-model="dispatchDevice" :min="1" placeholder="设备ID（可留空自动分配）" style="width: 100%" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dispatchVisible = false">取消</el-button>
        <el-button type="primary" @click="submitDispatch">确认下发</el-button>
      </template>
    </el-dialog>

    <!-- 航线校验 -->
    <el-dialog v-model="validateVisible" title="航线校验结果" width="480px">
      <div v-loading="validateLoading" style="min-height: 100px">
        <template v-if="validateResult">
          <el-alert
            v-if="validateResult.error"
            type="error"
            :title="String(validateResult.error)"
            :closable="false"
          />
          <el-descriptions v-else :column="1" border size="small">
            <el-descriptions-item
              v-for="(v, k) in validateResult"
              :key="k"
              :label="String(k)"
            >
              {{ typeof v === 'object' ? JSON.stringify(v) : String(v) }}
            </el-descriptions-item>
          </el-descriptions>
        </template>
      </div>
      <template #footer>
        <el-button @click="validateVisible = false">关闭</el-button>
      </template>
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
.task-list :deep(.el-card__body) {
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
.cell-main {
  font-weight: 500;
  color: var(--hud-text);
}
.cell-sub {
  font-size: 11px;
  color: var(--hud-muted);
  margin-top: 2px;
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
.coord-list {
  max-height: 200px;
  overflow: auto;
  background: var(--hud-panel);
  border-radius: 6px;
  padding: 8px 10px;
  font-size: 12px;
  color: var(--el-text-color-regular);
  font-family: ui-monospace, monospace;
}
.coord {
  display: block;
  line-height: 1.9;
}
</style>
