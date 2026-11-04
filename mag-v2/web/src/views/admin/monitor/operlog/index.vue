<script setup lang="ts">
import { onMounted, ref } from 'vue';
import { listOperlog, delOperlog, cleanOperlog } from '@/api/system/monitor';
import type { OperLog } from '@/api/system/types';
import { usePagedList } from '@/composables/usePagedList';
import { applyDateRange, confirmDelete, toastOk } from '@/utils/admin';

const BUSINESS_TYPES: Record<number, string> = {
  0: '其它',
  1: '新增',
  2: '修改',
  3: '删除',
  4: '授权',
  5: '导出',
  6: '导入',
  7: '强退',
  8: '生成代码',
  9: '清空数据'
};

const { loading, rows, total, query, load, search, reset } = usePagedList<OperLog>(listOperlog, {
  title: '',
  operName: '',
  businessType: undefined,
  status: undefined
});
const selected = ref<OperLog[]>([]);
const dateRange = ref<[string, string] | null>(null);

function onSearch() {
  applyDateRange(query, dateRange.value);
  search();
}

function onReset() {
  dateRange.value = null;
  reset();
}

async function onDelete(row?: OperLog) {
  const ids = row ? [row.operId] : selected.value.map((r) => r.operId);
  if (!ids.length) return;
  if (!(await confirmDelete(`确认删除选中的 ${ids.length} 条操作日志？`))) return;
  await delOperlog(ids);
  toastOk();
  await load();
}

async function onClean() {
  if (!(await confirmDelete('确认清空全部操作日志？此操作不可恢复。'))) return;
  await cleanOperlog();
  toastOk('已清空');
  await search();
}

/* ---- 详情 ---- */
const detailVisible = ref(false);
const detail = ref<OperLog | null>(null);

function onDetail(row: OperLog) {
  detail.value = row;
  detailVisible.value = true;
}

function pretty(v?: string) {
  if (!v) return '';
  try {
    return JSON.stringify(JSON.parse(v), null, 2);
  } catch {
    return v;
  }
}

onMounted(load);
</script>

<template>
  <div class="admin-page">
    <el-card shadow="never">
      <el-form class="admin-search" inline :model="query" @submit.prevent="onSearch">
        <el-form-item label="系统模块">
          <el-input v-model="query.title" placeholder="请输入" clearable style="width: 140px" />
        </el-form-item>
        <el-form-item label="操作人员">
          <el-input v-model="query.operName" placeholder="请输入" clearable style="width: 130px" />
        </el-form-item>
        <el-form-item label="类型">
          <el-select v-model="query.businessType" placeholder="全部" clearable style="width: 120px">
            <el-option v-for="(label, v) in BUSINESS_TYPES" :key="v" :label="label" :value="Number(v)" />
          </el-select>
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="query.status" placeholder="全部" clearable style="width: 110px">
            <el-option label="成功" :value="0" />
            <el-option label="失败" :value="1" />
          </el-select>
        </el-form-item>
        <el-form-item label="操作时间">
          <el-date-picker
            v-model="dateRange"
            type="daterange"
            value-format="YYYY-MM-DD"
            start-placeholder="开始"
            end-placeholder="结束"
            style="width: 240px"
          />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="onSearch">搜索</el-button>
          <el-button @click="onReset">重置</el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <el-card shadow="never">
      <div class="admin-toolbar">
        <el-button v-has-perm="'monitor:operlog:remove'" type="danger" :disabled="!selected.length" @click="onDelete()"
          >删除</el-button
        >
        <el-button v-has-perm="'monitor:operlog:remove'" type="danger" plain @click="onClean">清空</el-button>
        <div class="spacer" />
        <el-button @click="load">刷新</el-button>
      </div>

      <el-table
        v-loading="loading"
        :data="rows"
        stripe
        style="margin-top: 12px"
        @selection-change="(v: OperLog[]) => (selected = v)"
      >
        <el-table-column type="selection" width="46" />
        <el-table-column prop="operId" label="编号" width="200" show-overflow-tooltip />
        <el-table-column prop="title" label="系统模块" min-width="120" show-overflow-tooltip />
        <el-table-column label="操作类型" width="100">
          <template #default="{ row }">{{ BUSINESS_TYPES[row.businessType] ?? row.businessType }}</template>
        </el-table-column>
        <el-table-column prop="operName" label="操作人员" width="110" />
        <el-table-column prop="operIp" label="操作地址" width="140" />
        <el-table-column prop="operLocation" label="操作地点" width="130" />
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag :type="row.status === 0 ? 'success' : 'danger'" size="small">
              {{ row.status === 0 ? '成功' : '失败' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="costTime" label="耗时(ms)" width="100" />
        <el-table-column prop="operTime" label="操作时间" width="170" />
        <el-table-column label="操作" width="110" fixed="right">
          <template #default="{ row }">
            <el-link type="primary" @click="onDetail(row)">详情</el-link>
            <el-link v-has-perm="'monitor:operlog:remove'" type="danger" style="margin-left: 10px" @click="onDelete(row)"
              >删除</el-link
            >
          </template>
        </el-table-column>
      </el-table>

      <div class="admin-pager">
        <el-pagination
          v-model:current-page="query.pageNum"
          v-model:page-size="query.pageSize"
          :total="total"
          :page-sizes="[10, 20, 50, 100]"
          layout="total, sizes, prev, pager, next, jumper"
          @current-change="load"
          @size-change="search"
        />
      </div>
    </el-card>

    <el-dialog v-model="detailVisible" title="操作日志详情" width="700px" append-to-body>
      <el-descriptions v-if="detail" :column="1" border size="small">
        <el-descriptions-item label="系统模块">{{ detail.title }}</el-descriptions-item>
        <el-descriptions-item label="操作类型">
          {{ BUSINESS_TYPES[detail.businessType] ?? detail.businessType }}
        </el-descriptions-item>
        <el-descriptions-item label="操作人员">{{ detail.operName }}</el-descriptions-item>
        <el-descriptions-item label="请求方法">{{ detail.requestMethod }} {{ detail.operUrl }}</el-descriptions-item>
        <el-descriptions-item label="调用方法">{{ detail.method }}</el-descriptions-item>
        <el-descriptions-item label="操作地址">
          {{ detail.operIp }}（{{ detail.operLocation }}）
        </el-descriptions-item>
        <el-descriptions-item label="操作时间">
          {{ detail.operTime }} · 耗时 {{ detail.costTime }}ms
        </el-descriptions-item>
        <el-descriptions-item label="请求参数">
          <pre class="mono">{{ pretty(detail.operParam) }}</pre>
        </el-descriptions-item>
        <el-descriptions-item label="返回结果">
          <pre class="mono">{{ pretty(detail.jsonResult) }}</pre>
        </el-descriptions-item>
        <el-descriptions-item v-if="detail.errorMsg" label="异常信息">
          <pre class="mono err">{{ detail.errorMsg }}</pre>
        </el-descriptions-item>
      </el-descriptions>
    </el-dialog>
  </div>
</template>

<style scoped>
.mono {
  margin: 0;
  max-height: 200px;
  overflow: auto;
  font-family: Consolas, Monaco, monospace;
  font-size: 12px;
  white-space: pre-wrap;
  word-break: break-all;
}
.err {
  color: var(--hud-red);
}
</style>
