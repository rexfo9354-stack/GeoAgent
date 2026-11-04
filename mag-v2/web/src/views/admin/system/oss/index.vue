<script setup lang="ts">
import { onMounted } from 'vue';
import { listOss, delOss, type SysOss } from '@/api/system/oss';
import { usePagedList } from '@/composables/usePagedList';
import { confirmDelete, toastErr, toastOk } from '@/utils/admin';

const { loading, rows, total, query, load, search, reset } = usePagedList<SysOss>(listOss, {
  fileName: '',
  originalName: '',
  service: ''
});

async function onDelete(row: SysOss) {
  if (!(await confirmDelete('确认删除该文件记录？'))) return;
  try {
    await delOss(row.ossId!);
    toastOk();
    await load();
  } catch (e) {
    toastErr(e);
  }
}

onMounted(load);
</script>

<template>
  <div class="admin-page">
    <el-card shadow="never">
      <el-form class="admin-search" inline :model="query" @submit.prevent="search">
        <el-form-item label="文件名">
          <el-input v-model="query.fileName" clearable style="width: 160px" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" native-type="submit">搜索</el-button>
          <el-button @click="reset">重置</el-button>
        </el-form-item>
      </el-form>
      <el-table v-loading="loading" :data="rows" border>
        <el-table-column prop="originalName" label="原始名" min-width="180" />
        <el-table-column prop="fileSuffix" label="后缀" width="80" />
        <el-table-column prop="url" label="URL" min-width="220" show-overflow-tooltip />
        <el-table-column prop="createTime" label="上传时间" width="170" />
        <el-table-column label="操作" width="100" fixed="right">
          <template #default="{ row }">
            <el-button v-has-perm="'system:oss:remove'" link type="danger" @click="onDelete(row)">删除</el-button>
          </template>
        </el-table-column>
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
.pager {
  margin-top: 12px;
  justify-content: flex-end;
}
</style>
