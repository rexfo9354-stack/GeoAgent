<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue';
import { ElMessage, ElMessageBox } from 'element-plus';
import PageHead from '@/components/PageHead.vue';
import {
  addDataSource,
  delDataSource,
  fetchDatasourceBootstrap,
  getDataSource,
  listDataSources,
  updateDataSource
} from '@/api/mag/datasource';
import type { MagDataSource } from '@/api/mag/types';

const SOURCE_TYPE: Record<string, { label: string; tag: 'primary' | 'success' | 'info' | 'warning' | 'danger' }> = {
  terminal: { label: '终端采集', tag: 'primary' },
  external: { label: '外部接入', tag: 'warning' },
  manual: { label: '手工导入', tag: 'info' },
  // 探针类型（bootstrap.liveProbes.type）
  timeseries: { label: '时序库', tag: 'primary' },
  spatial: { label: '空间库', tag: 'success' },
  geoserver: { label: 'GeoServer', tag: 'success' },
  stream: { label: '消息流', tag: 'warning' },
  gateway: { label: '接入网关', tag: 'primary' },
  cache: { label: '缓存', tag: 'danger' },
  object_storage: { label: '对象存储', tag: 'info' }
};

const STATUS_MAP: Record<string, { label: string; tag: 'primary' | 'success' | 'info' | 'warning' | 'danger' }> = {
  ONLINE: { label: '在线', tag: 'success' },
  ACTIVE: { label: '启用', tag: 'success' },
  READY: { label: '就绪', tag: 'success' },
  INGESTING: { label: '入库中', tag: 'primary' },
  DEGRADED: { label: '降级', tag: 'warning' },
  OFFLINE: { label: '离线', tag: 'info' },
  ERROR: { label: '异常', tag: 'danger' },
  DISABLED: { label: '停用', tag: 'info' }
};

function srcLabel(t?: string) {
  return t ? SOURCE_TYPE[t]?.label ?? t : '—';
}
function srcTag(t?: string) {
  return (t ? SOURCE_TYPE[t]?.tag : 'info') as 'primary' | 'success' | 'info' | 'warning' | 'danger';
}
function stLabel(s?: string) {
  return s ? STATUS_MAP[s]?.label ?? s : '—';
}
function stTag(s?: string) {
  return (s ? STATUS_MAP[s]?.tag : 'info') as 'primary' | 'success' | 'info' | 'warning' | 'danger';
}

const loading = ref(false);
const rows = ref<MagDataSource[]>([]);
const total = ref(0);
const query = reactive<Record<string, any>>({
  pageNum: 1,
  pageSize: 10,
  name: undefined,
  sourceType: undefined,
  status: undefined
});

const probes = ref<Record<string, any>[]>([]);
const bootLoading = ref(false);

const stats = computed(() => {
  const online = rows.value.filter((r) => r.status === 'ONLINE' || r.status === 'ACTIVE').length;
  const probeOk = probes.value.filter((p) => String(p.status ?? '').toLowerCase() === 'online').length;
  return [
    { label: '数据源总数', value: total.value },
    { label: '本页在线', value: online, tone: 'ok' as const },
    { label: '探活通过', value: probeOk, tone: probeOk ? ('ok' as const) : ('warn' as const) }
  ];
});

async function load() {
  loading.value = true;
  try {
    const res = await listDataSources({ ...query });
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
    const res = await fetchDatasourceBootstrap();
    probes.value = ((res.data?.liveProbes as Record<string, any>[]) ?? []).slice(0, 8);
  } catch {
    probes.value = [];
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
  query.name = undefined;
  query.sourceType = undefined;
  query.status = undefined;
  return load();
}

/* ---------------- 新建 / 编辑 ---------------- */
const dialog = ref(false);
const dialogTitle = ref('新建数据源');
const saving = ref(false);
const form = reactive<Partial<MagDataSource>>({
  id: undefined,
  name: '',
  sourceType: 'terminal',
  status: 'ONLINE',
  batchNo: '',
  recordCount: 0,
  totalSize: 0,
  deviceId: undefined,
  taskId: undefined
});

function openAdd() {
  dialogTitle.value = '新建数据源';
  Object.assign(form, {
    id: undefined,
    name: '',
    sourceType: 'terminal',
    status: 'ONLINE',
    batchNo: '',
    recordCount: 0,
    totalSize: 0,
    deviceId: undefined,
    taskId: undefined
  });
  dialog.value = true;
}

async function openEdit(row: MagDataSource) {
  dialogTitle.value = '编辑数据源';
  Object.assign(form, {
    id: row.id,
    name: row.name ?? '',
    sourceType: row.sourceType ?? 'terminal',
    status: row.status ?? 'ONLINE',
    batchNo: row.batchNo ?? '',
    recordCount: row.recordCount ?? 0,
    totalSize: row.totalSize ?? 0,
    deviceId: row.deviceId ?? undefined,
    taskId: row.taskId ?? undefined
  });
  dialog.value = true;
  try {
    const res = await getDataSource(row.id);
    if (res.data) Object.assign(form, res.data);
  } catch {
    /* 保留列表数据 */
  }
}

async function submit() {
  if (!form.name) {
    ElMessage.warning('请填写数据源名称');
    return;
  }
  saving.value = true;
  try {
    const payload = { ...form };
    if (payload.id) await updateDataSource(payload);
    else await addDataSource(payload);
    ElMessage.success(payload.id ? '已更新' : '已创建');
    dialog.value = false;
    await load();
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '保存失败');
  } finally {
    saving.value = false;
  }
}

async function remove(row: MagDataSource) {
  try {
    await ElMessageBox.confirm(`确认删除数据源「${row.name || row.id}」？该操作不可撤销。`, '删除确认', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消'
    });
  } catch {
    return;
  }
  try {
    await delDataSource(row.id);
    ElMessage.success('已删除');
    await load();
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '删除失败');
  }
}

/* ---------------- 详情抽屉 ---------------- */
const drawer = ref(false);
const detail = ref<MagDataSource | null>(null);
async function openDetail(row: MagDataSource) {
  detail.value = row;
  drawer.value = true;
  try {
    const res = await getDataSource(row.id);
    if (res.data) detail.value = res.data;
  } catch {
    /* 保留列表数据 */
  }
}

function fmtNum(v?: number | null) {
  if (v === null || v === undefined) return '—';
  return v.toLocaleString('zh-CN');
}
function fmtSize(v?: number | null) {
  if (v === null || v === undefined) return '—';
  if (v < 1024) return `${v} B`;
  if (v < 1024 * 1024) return `${(v / 1024).toFixed(1)} KB`;
  if (v < 1024 * 1024 * 1024) return `${(v / 1024 / 1024).toFixed(1)} MB`;
  return `${(v / 1024 / 1024 / 1024).toFixed(2)} GB`;
}

onMounted(() => {
  load();
  loadBootstrap();
});
</script>

<template>
  <div class="admin-page">
    <PageHead :stats="stats">
      <template #actions>
        <el-button :loading="loading || bootLoading" @click="load(); loadBootstrap()">刷新</el-button>
        <el-button type="primary" @click="openAdd">新建数据源</el-button>
      </template>
    </PageHead>

    <!-- 实时探活卡片 -->
    <el-card shadow="never" v-loading="bootLoading">
      <template #header>
        <div class="admin-card-head">
          <span>实时探活</span>
          <span class="summary">共 <b>{{ probes.length }}</b> 个探针</span>
        </div>
      </template>
      <div v-if="probes.length" class="probe-grid">
        <div v-for="(p, i) in probes" :key="i" class="probe-card" :class="`s-${String(p.status ?? 'unknown').toLowerCase()}`">
          <div class="pc-top">
            <span class="pc-name">{{ p.name ?? p.key ?? `探针 ${i + 1}` }}</span>
            <el-tag size="small" :type="stTag(String(p.status ?? '').toUpperCase())" effect="light">
              {{ stLabel(String(p.status ?? '').toUpperCase()) }}
            </el-tag>
          </div>
          <div class="pc-meta">
            <span v-if="p.type">{{ srcLabel(String(p.type)) }}</span>
            <span v-if="p.latencyMs !== undefined && p.latencyMs !== null">{{ p.latencyMs }} ms</span>
            <span v-if="p.version">v{{ p.version }}</span>
          </div>
          <div class="pc-host">{{ p.host ?? p.endpoint ?? '—' }}</div>
        </div>
      </div>
      <el-empty v-else description="暂无探针数据" :image-size="60" />
    </el-card>

    <!-- 筛选 -->
    <el-card shadow="never">
      <el-form class="admin-search" inline @submit.prevent>
        <el-form-item label="名称">
          <el-input v-model="query.name" clearable placeholder="数据源名称" style="width: 170px" @keyup.enter="search" />
        </el-form-item>
        <el-form-item label="类型">
          <el-select v-model="query.sourceType" clearable placeholder="全部" style="width: 150px">
            <el-option v-for="(v, k) in SOURCE_TYPE" :key="k" :label="v.label" :value="k" />
          </el-select>
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="query.status" clearable placeholder="全部" style="width: 130px">
            <el-option v-for="(v, k) in STATUS_MAP" :key="k" :label="v.label" :value="k" />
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
          <span>数据源清单</span>
          <span class="summary">共 <b>{{ total }}</b> 条</span>
        </div>
      </template>

      <el-table v-loading="loading" :data="rows" stripe>
        <el-table-column prop="id" label="ID" width="70" />
        <el-table-column prop="name" label="名称" min-width="150" show-overflow-tooltip />
        <el-table-column label="类型" width="120">
          <template #default="{ row }">
            <el-tag size="small" :type="srcTag(row.sourceType)" effect="light">{{ srcLabel(row.sourceType) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag size="small" :type="stTag(row.status)" effect="light">{{ stLabel(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="host" label="记录数" width="110" align="right">
          <template #default="{ row }">{{ fmtNum(row.recordCount) }}</template>
        </el-table-column>
        <el-table-column label="数据量" width="110" align="right">
          <template #default="{ row }">{{ fmtSize(row.totalSize) }}</template>
        </el-table-column>
        <el-table-column prop="batchNo" label="批次" width="140" show-overflow-tooltip>
          <template #default="{ row }">{{ row.batchNo || '—' }}</template>
        </el-table-column>
        <el-table-column prop="createdAt" label="创建时间" min-width="165" />
        <el-table-column label="操作" width="170" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openDetail(row)">详情</el-button>
            <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button link type="danger" @click="remove(row)">删除</el-button>
          </template>
        </el-table-column>
        <template #empty>暂无数据源</template>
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
    <el-dialog v-model="dialog" :title="dialogTitle" width="520px">
      <el-form label-width="90px" @submit.prevent>
        <el-form-item label="名称" required>
          <el-input v-model="form.name" placeholder="如 mag_biz_primary" />
        </el-form-item>
        <el-form-item label="类型">
          <el-select v-model="form.sourceType" style="width: 100%">
            <el-option v-for="(v, k) in SOURCE_TYPE" :key="k" :label="v.label" :value="k" />
          </el-select>
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="form.status" style="width: 100%">
            <el-option v-for="(v, k) in STATUS_MAP" :key="k" :label="v.label" :value="k" />
          </el-select>
        </el-form-item>
        <el-form-item label="批次">
          <el-input v-model="form.batchNo" placeholder="如 BATCH-2026-10" />
        </el-form-item>
        <el-form-item label="关联设备">
          <el-input-number v-model="form.deviceId" :min="0" style="width: 100%" placeholder="设备 ID（可选）" />
        </el-form-item>
        <el-form-item label="关联任务">
          <el-input-number v-model="form.taskId" :min="0" style="width: 100%" placeholder="任务 ID（可选）" />
        </el-form-item>
        <el-form-item label="记录数">
          <el-input-number v-model="form.recordCount" :min="0" :step="1000" style="width: 100%" />
        </el-form-item>
        <el-form-item label="数据量(字节)">
          <el-input-number v-model="form.totalSize" :min="0" :step="1048576" style="width: 100%" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialog = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submit">保存</el-button>
      </template>
    </el-dialog>

    <!-- 详情抽屉 -->
    <el-drawer v-model="drawer" title="数据源详情" size="500px">
      <el-descriptions v-if="detail" :column="1" border>
        <el-descriptions-item label="ID">{{ detail.id }}</el-descriptions-item>
        <el-descriptions-item label="名称">{{ detail.name || '—' }}</el-descriptions-item>
        <el-descriptions-item label="类型">
          <el-tag size="small" :type="srcTag(detail.sourceType)">{{ srcLabel(detail.sourceType) }}</el-tag>
        </el-descriptions-item>
        <el-descriptions-item label="状态">
          <el-tag size="small" :type="stTag(detail.status)">{{ stLabel(detail.status) }}</el-tag>
        </el-descriptions-item>
        <el-descriptions-item label="批次">{{ detail.batchNo || '—' }}</el-descriptions-item>
        <el-descriptions-item label="关联设备">{{ detail.deviceId ?? '—' }}</el-descriptions-item>
        <el-descriptions-item label="关联任务">{{ detail.taskId ?? '—' }}</el-descriptions-item>
        <el-descriptions-item label="记录数">{{ fmtNum(detail.recordCount) }}</el-descriptions-item>
        <el-descriptions-item label="数据量">{{ fmtSize(detail.totalSize) }}</el-descriptions-item>
        <el-descriptions-item label="租户">{{ detail.tenantId ?? '—' }}</el-descriptions-item>
        <el-descriptions-item label="创建时间">{{ detail.createdAt || '—' }}</el-descriptions-item>
      </el-descriptions>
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
  color: var(--hud-accent);
}
.probe-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(200px, 1fr));
  gap: 12px;
}
.probe-card {
  border: 1px solid var(--hud-border);
  border-radius: 8px;
  padding: 10px 12px;
  background: var(--hud-panel2);
}
.probe-card.s-online {
  border-left: 3px solid var(--hud-green);
}
.probe-card.s-degraded {
  border-left: 3px solid var(--hud-yellow);
}
.probe-card.s-error {
  border-left: 3px solid var(--hud-red);
}
.probe-card.s-offline,
.probe-card.s-unknown {
  border-left: 3px solid var(--hud-muted);
}
.pc-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}
.pc-name {
  font-size: 13px;
  font-weight: 600;
  color: var(--hud-text);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.pc-meta {
  display: flex;
  gap: 10px;
  margin-top: 6px;
  font-size: 11px;
  color: var(--hud-muted);
}
.pc-host {
  margin-top: 4px;
  font-size: 11px;
  color: var(--el-text-color-secondary);
  font-family: ui-monospace, monospace;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
</style>
