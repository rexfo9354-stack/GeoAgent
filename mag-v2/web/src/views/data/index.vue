<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { ElMessage } from 'element-plus';
import PageHead from '@/components/PageHead.vue';
import request from '@/utils/request';
import type { ApiResult } from '@/types/api';

interface DataFile {
  id: string;
  fileTime?: string;
  missionCode?: string;
  sizeLabel?: string;
  hashStatus?: string;
  dataType?: string;
  deviceSn?: string;
}

interface DataPage {
  total: number;
  page?: number;
  pageSize?: number;
  rows: DataFile[];
}

const loading = ref(false);
const rows = ref<DataFile[]>([]);
const total = ref(0);
const query = ref<Record<string, unknown>>({
  pageNum: 1,
  pageSize: 10,
  missionCode: undefined,
  dataType: undefined,
  hashStatus: undefined
});

const DATA_TYPES = ['地磁原始', '导航结果', '视觉图像', '标定数据', '磁图产品'];

const stats = computed(() => {
  let ok = 0;
  let bad = 0;
  for (const r of rows.value) {
    if (r.hashStatus === 'OK') ok += 1;
    else bad += 1;
  }
  return [
    { label: '文件总数', value: total.value },
    { label: '本页哈希正常', value: ok, tone: 'ok' as const },
    { label: '本页异常', value: bad, tone: bad ? ('bad' as const) : ('default' as const) }
  ];
});

async function load() {
  loading.value = true;
  try {
    const res = await request.get<any, ApiResult<DataPage>>('/mag/data/list', { params: { ...query.value } });
    rows.value = res.data?.rows ?? [];
    total.value = res.data?.total ?? 0;
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '加载失败');
  } finally {
    loading.value = false;
  }
}
function search() {
  query.value.pageNum = 1;
  return load();
}
function reset() {
  query.value = {
    pageNum: 1,
    pageSize: 10,
    missionCode: undefined,
    dataType: undefined,
    hashStatus: undefined
  };
  return load();
}

/* 详情 */
const detail = ref<DataFile | null>(null);
const drawer = ref(false);
function openDetail(row: DataFile) {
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
        <el-form-item label="任务编码">
          <el-input v-model="query.missionCode" clearable placeholder="如 MAP-2026" style="width: 180px" @keyup.enter="search" />
        </el-form-item>
        <el-form-item label="数据类型">
          <el-select v-model="query.dataType" clearable placeholder="全部" style="width: 150px">
            <el-option v-for="t in DATA_TYPES" :key="t" :label="t" :value="t" />
          </el-select>
        </el-form-item>
        <el-form-item label="完整性">
          <el-select v-model="query.hashStatus" clearable placeholder="全部" style="width: 130px">
            <el-option label="正常" value="OK" />
            <el-option label="异常" value="FAIL" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="search">搜索</el-button>
          <el-button @click="reset">重置</el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <el-card shadow="never">
      <template #header>
        <div class="admin-card-head">
          <span>成果文件</span>
          <span class="summary">共 <b>{{ total }}</b> 个文件</span>
        </div>
      </template>

      <el-table v-loading="loading" :data="rows" stripe>
        <el-table-column prop="id" label="文件ID" width="110" />
        <el-table-column prop="missionCode" label="关联任务" min-width="160" />
        <el-table-column prop="dataType" label="数据类型" width="120">
          <template #default="{ row }">
            <el-tag size="small" effect="plain">{{ row.dataType || '—' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="deviceSn" label="来源终端" width="120">
          <template #default="{ row }">{{ row.deviceSn || '—' }}</template>
        </el-table-column>
        <el-table-column prop="sizeLabel" label="大小" width="100">
          <template #default="{ row }">{{ row.sizeLabel || '—' }}</template>
        </el-table-column>
        <el-table-column label="完整性" width="110">
          <template #default="{ row }">
            <el-tag size="small" :type="row.hashStatus === 'OK' ? 'success' : 'danger'" effect="light">
              {{ row.hashStatus === 'OK' ? '校验通过' : '异常' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="fileTime" label="归档时间" min-width="165">
          <template #default="{ row }">{{ row.fileTime || '—' }}</template>
        </el-table-column>
        <el-table-column label="操作" width="90" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openDetail(row)">详情</el-button>
          </template>
        </el-table-column>
        <template #empty>暂无数据文件</template>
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

    <el-drawer v-model="drawer" title="文件详情" size="420px">
      <el-descriptions v-if="detail" :column="1" border>
        <el-descriptions-item label="文件ID">{{ detail.id }}</el-descriptions-item>
        <el-descriptions-item label="关联任务">{{ detail.missionCode || '—' }}</el-descriptions-item>
        <el-descriptions-item label="数据类型">{{ detail.dataType || '—' }}</el-descriptions-item>
        <el-descriptions-item label="来源终端">{{ detail.deviceSn || '—' }}</el-descriptions-item>
        <el-descriptions-item label="文件大小">{{ detail.sizeLabel || '—' }}</el-descriptions-item>
        <el-descriptions-item label="完整性校验">
          <el-tag size="small" :type="detail.hashStatus === 'OK' ? 'success' : 'danger'">
            {{ detail.hashStatus === 'OK' ? '通过' : '异常' }}
          </el-tag>
        </el-descriptions-item>
        <el-descriptions-item label="归档时间">{{ detail.fileTime || '—' }}</el-descriptions-item>
      </el-descriptions>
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
</style>
