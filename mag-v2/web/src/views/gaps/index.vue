<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { ElMessage } from 'element-plus';
import PageHead from '@/components/PageHead.vue';
import { fetchGapsBootstrap, updateGapStatus } from '@/api/mag/ops';
import { GAP_STATUS, dictOf } from '@/config/biz-dict';

interface GapItem {
  id: string;
  sort_no?: number;
  demo_view?: string;
  module?: string;
  name?: string;
  priority?: string;
  status?: string;
  fn_name?: string;
}

interface GapRoute {
  id: number;
  path?: string;
  sort_no?: number;
  view_id?: string;
  label?: string;
  status?: string;
}

const loading = ref(false);
const checklist = ref<GapItem[]>([]);
const routes = ref<GapRoute[]>([]);
const keyword = ref('');
const statusFilter = ref<string | undefined>(undefined);
const priorityFilter = ref<string | undefined>(undefined);

const filteredChecklist = computed(() =>
  checklist.value.filter((c) => {
    if (statusFilter.value && c.status !== statusFilter.value) return false;
    if (priorityFilter.value && c.priority !== priorityFilter.value) return false;
    if (keyword.value) {
      const k = keyword.value.toLowerCase();
      if (
        !(c.name ?? '').toLowerCase().includes(k) &&
        !(c.module ?? '').toLowerCase().includes(k) &&
        !(c.id ?? '').toLowerCase().includes(k)
      )
        return false;
    }
    return true;
  })
);

const stats = computed(() => {
  let done = 0;
  let pending = 0;
  for (const c of checklist.value) {
    if (c.status === 'done') done += 1;
    else pending += 1;
  }
  const pct = checklist.value.length ? Math.round((done / checklist.value.length) * 100) : 0;
  return [
    { label: '对照项', value: checklist.value.length },
    { label: '已完成', value: done, tone: 'ok' as const },
    { label: '待实现', value: pending, tone: pending ? ('warn' as const) : ('default' as const) },
    { label: '完成度', value: pct + '%', tone: pct === 100 ? ('ok' as const) : ('default' as const) }
  ];
});

const PRIORITY_TAG: Record<string, string> = { P0: 'danger', P1: 'warning', P2: 'info' };

/* ---------------- 详情抽屉 ---------------- */
const drawer = ref(false);
const detail = ref<GapItem | null>(null);
function openDetail(row: GapItem) {
  detail.value = row;
  drawer.value = true;
}

async function load() {
  loading.value = true;
  try {
    const res = await fetchGapsBootstrap();
    const d = (res.data ?? {}) as { checklist?: GapItem[]; routes?: GapRoute[] };
    checklist.value = d.checklist ?? [];
    routes.value = d.routes ?? [];
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '加载失败');
  } finally {
    loading.value = false;
  }
}

onMounted(load);

/* P3-2 双向同步：页面状态变更 → POST 落库（DB 为唯一事实源，gap_sync.py 沉淀 SQL） */
const savingId = ref<string | null>(null);

async function markStatus(row: GapItem, status: 'pending' | 'done' | 'deferred') {
  savingId.value = row.id;
  try {
    await updateGapStatus(row.id, status);
    row.status = status;
    ElMessage.success('已更新数据库');
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '更新失败');
  } finally {
    savingId.value = null;
  }
}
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
        <el-form-item label="关键字">
          <el-input v-model="keyword" clearable placeholder="名称 / 模块 / 编号" style="width: 200px" />
        </el-form-item>
        <el-form-item label="优先级">
          <el-select v-model="priorityFilter" clearable placeholder="全部" style="width: 120px">
            <el-option label="P0" value="P0" />
            <el-option label="P1" value="P1" />
            <el-option label="P2" value="P2" />
          </el-select>
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="statusFilter" clearable placeholder="全部" style="width: 130px">
            <el-option v-for="(v, k) in GAP_STATUS" :key="k" :label="v.label" :value="k" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button @click="() => { keyword=''; statusFilter=undefined; priorityFilter=undefined; }">重置</el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <el-row :gutter="12">
      <el-col :span="15">
        <el-card shadow="never">
          <template #header>
            <div class="admin-card-head">
              <span>需求落地清单</span>
              <span class="summary">匹配 <b>{{ filteredChecklist.length }}</b> / {{ checklist.length }}</span>
            </div>
          </template>
          <el-table v-loading="loading" :data="filteredChecklist" stripe size="small" height="600">
            <el-table-column prop="sort_no" label="#" width="52" />
            <el-table-column prop="id" label="编号" width="96">
              <template #default="{ row }"><span class="mono">{{ row.id }}</span></template>
            </el-table-column>
            <el-table-column prop="name" label="需求项" min-width="200" />
            <el-table-column prop="module" label="模块" width="110">
              <template #default="{ row }"><el-tag size="small" type="info" effect="plain">{{ row.module }}</el-tag></template>
            </el-table-column>
            <el-table-column label="优先级" width="80">
              <template #default="{ row }">
                <el-tag size="small" :type="(PRIORITY_TAG[row.priority] || 'info') as any" effect="plain">{{ row.priority }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="状态" width="96">
              <template #default="{ row }">
                <el-tag size="small" :type="dictOf(GAP_STATUS, row.status).tag" effect="light">
                  {{ dictOf(GAP_STATUS, row.status).label }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="demo_view" label="所属视图" width="110">
              <template #default="{ row }">{{ row.demo_view || '—' }}</template>
            </el-table-column>
            <el-table-column label="操作" width="140" fixed="right">
              <template #default="{ row }">
                <el-button link type="primary" @click="openDetail(row)">详情</el-button>
                <el-button
                  v-if="row.status !== 'done'"
                  link
                  type="success"
                  :loading="savingId === row.id"
                  @click="markStatus(row, 'done')"
                >标记完成</el-button>
                <el-button
                  v-else
                  link
                  type="warning"
                  :loading="savingId === row.id"
                  @click="markStatus(row, 'pending')"
                >退回</el-button>
              </template>
            </el-table-column>
            <template #empty>无匹配需求项</template>
          </el-table>
        </el-card>
      </el-col>

      <el-col :span="9">
        <el-card shadow="never">
          <template #header>
            <div class="admin-card-head">
              <span>前端路由对照</span>
              <span class="summary">共 <b>{{ routes.length }}</b> 条</span>
            </div>
          </template>
          <el-table v-loading="loading" :data="routes" stripe size="small" height="600">
            <el-table-column prop="sort_no" label="#" width="52" />
            <el-table-column prop="label" label="名称" min-width="100" />
            <el-table-column prop="path" label="路径" min-width="130">
              <template #default="{ row }"><span class="mono">{{ row.path }}</span></template>
            </el-table-column>
            <el-table-column label="状态" width="90">
              <template #default="{ row }">
                <el-tag size="small" :type="dictOf(GAP_STATUS, row.status).tag" effect="light">
                  {{ dictOf(GAP_STATUS, row.status).label }}
                </el-tag>
              </template>
            </el-table-column>
            <template #empty>暂无路由映射</template>
          </el-table>
        </el-card>
      </el-col>
    </el-row>

    <el-drawer v-model="drawer" title="需求项详情" size="480px">
      <el-descriptions v-if="detail" :column="1" border>
        <el-descriptions-item label="编号"><span class="mono">{{ detail.id }}</span></el-descriptions-item>
        <el-descriptions-item label="需求项">{{ detail.name || '—' }}</el-descriptions-item>
        <el-descriptions-item label="模块">{{ detail.module || '—' }}</el-descriptions-item>
        <el-descriptions-item label="优先级">
          <el-tag size="small" :type="(PRIORITY_TAG[detail.priority || ''] || 'info') as any" effect="plain">
            {{ detail.priority || '—' }}
          </el-tag>
        </el-descriptions-item>
        <el-descriptions-item label="状态">
          <el-tag size="small" :type="dictOf(GAP_STATUS, detail.status).tag" effect="light">
            {{ dictOf(GAP_STATUS, detail.status).label }}
          </el-tag>
        </el-descriptions-item>
        <el-descriptions-item label="所属视图">{{ detail.demo_view || '—' }}</el-descriptions-item>
        <el-descriptions-item label="功能函数">{{ detail.fn_name || '—' }}</el-descriptions-item>
        <el-descriptions-item label="排序号">{{ detail.sort_no ?? '—' }}</el-descriptions-item>
      </el-descriptions>
      <template #footer>
        <el-button @click="drawer = false">关闭</el-button>
      </template>
    </el-drawer>
  </div>
</template>

<style scoped>
.mono {
  font-family: ui-monospace, monospace;
  color: var(--hud-accent);
  font-size: 12px;
}
.summary {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
.summary b {
  color: var(--hud-accent);
}
</style>
