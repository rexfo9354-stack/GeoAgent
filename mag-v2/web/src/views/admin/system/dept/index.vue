<script setup lang="ts">
import { onMounted, ref } from 'vue';
import { listDept } from '@/api/system/dept';
import type { SysDept } from '@/api/system/types';
import { toastErr } from '@/utils/admin';

const loading = ref(false);
const rows = ref<SysDept[]>([]);

async function load() {
  loading.value = true;
  try {
    const res = await listDept();
    rows.value = res.data ?? [];
  } catch (e) {
    toastErr(e);
  } finally {
    loading.value = false;
  }
}

onMounted(load);
</script>

<template>
  <div class="admin-page">
    <el-card shadow="never">
      <template #header>
        <div class="card-head">
          <span>部门列表</span>
          <el-button :loading="loading" @click="load">刷新</el-button>
        </div>
      </template>
      <el-table v-loading="loading" :data="rows" row-key="deptId" default-expand-all border>
        <el-table-column prop="deptName" label="部门名称" min-width="200" />
        <el-table-column prop="orderNum" label="排序" width="80" />
        <el-table-column prop="leader" label="负责人" width="120" />
        <el-table-column prop="phone" label="电话" width="130" />
        <el-table-column prop="status" label="状态" width="90">
          <template #default="{ row }">
            <el-tag :type="row.status === '0' ? 'success' : 'info'" size="small">
              {{ row.status === '0' ? '正常' : '停用' }}
            </el-tag>
          </template>
        </el-table-column>
      </el-table>
    </el-card>
  </div>
</template>

<style scoped>
.card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
}
</style>
