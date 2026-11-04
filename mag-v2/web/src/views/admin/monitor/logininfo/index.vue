<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue';
import { listLoginInfo, delLoginInfo, cleanLoginInfo } from '@/api/system/monitor';
import type { LoginInfo } from '@/api/system/types';
import { usePagedList } from '@/composables/usePagedList';
import { applyDateRange, confirmDelete, toastOk } from '@/utils/admin';

const { loading, rows, total, query, load, search, reset } = usePagedList<LoginInfo>(listLoginInfo, {
  userName: '',
  ipaddr: '',
  status: ''
});
const selected = ref<LoginInfo[]>([]);
const dateRange = ref<[string, string] | null>(null);

function onSearch() {
  applyDateRange(query, dateRange.value);
  search();
}

function onReset() {
  dateRange.value = null;
  reset();
}

async function onDelete(row?: LoginInfo) {
  const ids = row ? [row.infoId] : selected.value.map((r) => r.infoId);
  if (!ids.length) return;
  if (!(await confirmDelete(`确认删除选中的 ${ids.length} 条登录日志？`))) return;
  await delLoginInfo(ids);
  toastOk();
  await load();
}

async function onClean() {
  if (!(await confirmDelete('确认清空全部登录日志？此操作不可恢复。'))) return;
  await cleanLoginInfo();
  toastOk('已清空');
  await search();
}

onMounted(load);
</script>

<template>
  <div class="admin-page">
    <el-card shadow="never">
      <el-form class="admin-search" inline :model="query" @submit.prevent="onSearch">
        <el-form-item label="用户账号">
          <el-input v-model="query.userName" placeholder="请输入" clearable style="width: 150px" />
        </el-form-item>
        <el-form-item label="登录地址">
          <el-input v-model="query.ipaddr" placeholder="请输入" clearable style="width: 150px" />
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="query.status" placeholder="全部" clearable style="width: 110px">
            <el-option label="成功" value="0" />
            <el-option label="失败" value="1" />
          </el-select>
        </el-form-item>
        <el-form-item label="登录时间">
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
        <el-button v-has-perm="'monitor:logininfo:remove'" type="danger" :disabled="!selected.length" @click="onDelete()"
          >删除</el-button
        >
        <el-button v-has-perm="'monitor:logininfo:remove'" type="danger" plain @click="onClean">清空</el-button>
        <div class="spacer" />
        <el-button @click="load">刷新</el-button>
      </div>

      <el-table
        v-loading="loading"
        :data="rows"
        stripe
        style="margin-top: 12px"
        @selection-change="(v: LoginInfo[]) => (selected = v)"
      >
        <el-table-column type="selection" width="46" />
        <el-table-column prop="infoId" label="编号" width="200" show-overflow-tooltip />
        <el-table-column prop="userName" label="用户账号" min-width="120" />
        <el-table-column prop="ipaddr" label="登录地址" width="140" />
        <el-table-column prop="loginLocation" label="登录地点" width="130" />
        <el-table-column prop="browser" label="浏览器" min-width="110" />
        <el-table-column prop="os" label="操作系统" min-width="110" />
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag :type="row.status === '0' ? 'success' : 'danger'" size="small">
              {{ row.status === '0' ? '成功' : '失败' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="msg" label="操作信息" min-width="140" show-overflow-tooltip />
        <el-table-column prop="loginTime" label="登录时间" width="170" />
        <el-table-column label="操作" width="80" fixed="right">
          <template #default="{ row }">
            <el-link v-has-perm="'monitor:logininfo:remove'" type="danger" @click="onDelete(row)">删除</el-link>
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
  </div>
</template>
