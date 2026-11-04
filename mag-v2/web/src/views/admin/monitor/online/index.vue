<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue';
import { listOnline, forceLogout } from '@/api/system/monitor';
import type { OnlineUser } from '@/api/system/types';
import { confirmDelete, toastOk } from '@/utils/admin';

const loading = ref(false);
const rows = ref<OnlineUser[]>([]);
const query = reactive({ userName: '', ipaddr: '' });
const selected = ref<OnlineUser[]>([]);

async function load() {
  loading.value = true;
  try {
    const res = await listOnline({ ...query });
    rows.value = res.data?.rows ?? [];
  } finally {
    loading.value = false;
  }
}

async function onForce(row: OnlineUser) {
  if (!(await confirmDelete(`确认强退用户「${row.userName}」？`))) return;
  await forceLogout(row.tokenId);
  toastOk('已强退');
  await load();
}

async function onBatchForce() {
  if (!selected.value.length) return;
  if (!(await confirmDelete(`确认强退选中的 ${selected.value.length} 个会话？`))) return;
  for (const r of selected.value) {
    await forceLogout(r.tokenId);
  }
  toastOk('已强退');
  await load();
}

onMounted(load);
</script>

<template>
  <div class="admin-page">
    <el-card shadow="never">
      <el-form class="admin-search" inline :model="query" @submit.prevent="load">
        <el-form-item label="用户账号">
          <el-input v-model="query.userName" placeholder="请输入" clearable style="width: 160px" />
        </el-form-item>
        <el-form-item label="登录地址">
          <el-input v-model="query.ipaddr" placeholder="请输入" clearable style="width: 160px" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="load">搜索</el-button>
          <el-button
            @click="
              query.userName = '';
              query.ipaddr = '';
              load();
            "
            >重置</el-button
          >
        </el-form-item>
      </el-form>
    </el-card>

    <el-card shadow="never">
      <div class="admin-toolbar">
        <el-button
          v-has-perm="'monitor:online:batchLogout'"
          type="danger"
          :disabled="!selected.length"
          @click="onBatchForce"
          >批量强退</el-button
        >
        <div class="spacer" />
        <el-button @click="load">刷新</el-button>
      </div>

      <el-table
        v-loading="loading"
        :data="rows"
        stripe
        style="margin-top: 12px"
        @selection-change="(v: OnlineUser[]) => (selected = v)"
      >
        <el-table-column type="selection" width="46" />
        <el-table-column prop="userName" label="用户账号" min-width="120" />
        <el-table-column prop="deptName" label="部门" min-width="120" />
        <el-table-column prop="ipaddr" label="登录地址" width="140" />
        <el-table-column prop="loginLocation" label="登录地点" width="130" />
        <el-table-column prop="browser" label="浏览器" min-width="120" />
        <el-table-column prop="os" label="操作系统" min-width="120" />
        <el-table-column prop="clientKey" label="客户端" min-width="150" show-overflow-tooltip />
        <el-table-column prop="loginTime" label="登录时间" width="170" />
        <el-table-column label="操作" width="90" fixed="right">
          <template #default="{ row }">
            <el-link v-has-perm="'monitor:online:forceLogout'" type="danger" @click="onForce(row)">强退</el-link>
          </template>
        </el-table-column>
      </el-table>

      <div class="foot">共 {{ rows.length }} 个在线会话</div>
    </el-card>
  </div>
</template>

<style scoped>
.foot {
  margin-top: 12px;
  color: var(--el-text-color-regular);
  font-size: 13px;
}
</style>
