<script setup lang="ts">
import { onMounted } from 'vue';
import { pageInstanceRunning, type FlowInstanceRow } from '@/api/workflow/task';
import { usePagedList } from '@/composables/usePagedList';

const { loading, rows, total, query, load, search } = usePagedList<FlowInstanceRow>(
  pageInstanceRunning,
  {}
);

onMounted(load);
</script>

<template>
  <div class="admin-page">
    <el-card shadow="never">
      <template #header>
        <div class="card-head">
          <span>运行中流程实例</span>
          <el-button :loading="loading" @click="search">刷新</el-button>
        </div>
      </template>
      <el-table v-loading="loading" :data="rows" border>
        <el-table-column prop="definitionName" label="流程名称" min-width="160" />
        <el-table-column prop="flowStatus" label="状态" width="100" />
        <el-table-column prop="businessId" label="业务ID" width="120" />
        <el-table-column prop="createTime" label="发起时间" width="170" />
      </el-table>
      <el-pagination
        v-model:current-page="query.pageNum"
        v-model:page-size="query.pageSize"
        class="pager"
        layout="total, prev, pager, next"
        :total="total"
        @current-change="load"
      />
    </el-card>
  </div>
</template>

<style scoped>
.card-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
}
.pager {
  margin-top: 12px;
  justify-content: flex-end;
}
</style>
