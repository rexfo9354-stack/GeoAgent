<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { ElMessage } from 'element-plus';
import PageHead from '@/components/PageHead.vue';

interface Endpoint {
  module: string;
  class: string;
  method: string;
  verb: string;
  path: string;
}

const loading = ref(false);
const endpoints = ref<Endpoint[]>([]);
const keyword = ref('');
const moduleFilter = ref<string | undefined>(undefined);
const verbFilter = ref<string | undefined>(undefined);

const modules = computed(() => Array.from(new Set(endpoints.value.map((e) => e.module))).sort());
const verbs = ['GET', 'POST', 'PUT', 'DELETE'];

const filtered = computed(() =>
  endpoints.value.filter((e) => {
    if (moduleFilter.value && e.module !== moduleFilter.value) return false;
    if (verbFilter.value && e.verb !== verbFilter.value) return false;
    if (keyword.value) {
      const k = keyword.value.toLowerCase();
      if (
        !e.path.toLowerCase().includes(k) &&
        !e.class.toLowerCase().includes(k) &&
        !e.method.toLowerCase().includes(k)
      )
        return false;
    }
    return true;
  })
);

const stats = computed(() => {
  const byVerb: Record<string, number> = {};
  for (const e of endpoints.value) byVerb[e.verb] = (byVerb[e.verb] ?? 0) + 1;
  return [
    { label: '端点总数', value: endpoints.value.length },
    { label: 'GET', value: byVerb.GET ?? 0 },
    { label: 'POST', value: byVerb.POST ?? 0 },
    { label: 'PUT/DELETE', value: (byVerb.PUT ?? 0) + (byVerb.DELETE ?? 0) }
  ];
});

const VERB_COLOR: Record<string, string> = {
  GET: '#52c41a',
  POST: '#1677ff',
  PUT: '#faad14',
  DELETE: '#ff4d4f'
};

async function load() {
  loading.value = true;
  try {
    const res = await fetch('/api-endpoints.json', { cache: 'no-cache' });
    endpoints.value = (await res.json()) as Endpoint[];
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '加载接口清单失败');
  } finally {
    loading.value = false;
  }
}

const detail = ref<Endpoint | null>(null);
const drawer = ref(false);
function openDetail(row: Endpoint) {
  detail.value = row;
  drawer.value = true;
}

onMounted(load);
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
          <el-input v-model="keyword" clearable placeholder="路径 / 控制器 / 方法" style="width: 220px" />
        </el-form-item>
        <el-form-item label="模块">
          <el-select v-model="moduleFilter" clearable placeholder="全部" style="width: 180px">
            <el-option v-for="m in modules" :key="m" :label="m" :value="m" />
          </el-select>
        </el-form-item>
        <el-form-item label="方法">
          <el-select v-model="verbFilter" clearable placeholder="全部" style="width: 120px">
            <el-option v-for="v in verbs" :key="v" :label="v" :value="v" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button @click="() => { keyword=''; moduleFilter=undefined; verbFilter=undefined; }">重置</el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <el-card shadow="never">
      <template #header>
        <div class="admin-card-head">
          <span>端点清单</span>
          <span class="summary">匹配 <b>{{ filtered.length }}</b> / 共 {{ endpoints.length }}</span>
        </div>
      </template>
      <el-table v-loading="loading" :data="filtered" stripe size="small" height="620">
        <el-table-column label="方法" width="90">
          <template #default="{ row }">
            <span class="verb" :style="{ color: VERB_COLOR[row.verb] || '#666', borderColor: VERB_COLOR[row.verb] || '#ccc' }">
              {{ row.verb }}
            </span>
          </template>
        </el-table-column>
        <el-table-column prop="path" label="路径" min-width="320">
          <template #default="{ row }"><span class="path">{{ row.path }}</span></template>
        </el-table-column>
        <el-table-column prop="class" label="控制器" min-width="200" show-overflow-tooltip />
        <el-table-column prop="module" label="模块" width="170">
          <template #default="{ row }"><el-tag size="small" effect="plain" type="info">{{ row.module }}</el-tag></template>
        </el-table-column>
        <el-table-column label="操作" width="80" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openDetail(row)">详情</el-button>
          </template>
        </el-table-column>
        <template #empty>无匹配端点</template>
      </el-table>
    </el-card>

    <el-drawer v-model="drawer" title="端点详情" size="420px">
      <el-descriptions v-if="detail" :column="1" border>
        <el-descriptions-item label="HTTP 方法">
          <el-tag size="small" :color="VERB_COLOR[detail.verb]" style="color: #fff; border: 0">{{ detail.verb }}</el-tag>
        </el-descriptions-item>
        <el-descriptions-item label="请求路径">{{ detail.path }}</el-descriptions-item>
        <el-descriptions-item label="控制器类">{{ detail.class }}</el-descriptions-item>
        <el-descriptions-item label="处理器方法">{{ detail.method }}</el-descriptions-item>
        <el-descriptions-item label="所属模块">{{ detail.module }}</el-descriptions-item>
        <el-descriptions-item label="鉴权">
          <el-tag size="small" type="warning" effect="plain">Sa-Token 受保护</el-tag>
        </el-descriptions-item>
      </el-descriptions>
    </el-drawer>
  </div>
</template>

<style scoped>
.verb {
  display: inline-block;
  min-width: 58px;
  text-align: center;
  font-size: 11px;
  font-weight: 600;
  font-family: ui-monospace, monospace;
  border: 1px solid;
  border-radius: 4px;
  padding: 1px 6px;
}
.path {
  font-family: ui-monospace, monospace;
  font-size: 12px;
  color: var(--hud-text);
}
.summary {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
.summary b {
  color: var(--hud-accent);
}
</style>
