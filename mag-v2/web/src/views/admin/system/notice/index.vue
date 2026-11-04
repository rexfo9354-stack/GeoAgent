<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue';
import { listNotice, getNotice, addNotice, updateNotice, delNotice, type SysNotice } from '@/api/system/notice';
import { usePagedList } from '@/composables/usePagedList';
import { confirmDelete, toastErr, toastOk } from '@/utils/admin';

const { loading, rows, total, query, load, search, reset } = usePagedList<SysNotice>(listNotice, {
  noticeTitle: '',
  noticeType: '',
  createBy: ''
});

const dialogVisible = ref(false);
const dialogTitle = ref('新增公告');
const formRef = ref();
const form = reactive<SysNotice>({ noticeTitle: '', noticeType: '1', noticeContent: '', status: '0' });

const rules = {
  noticeTitle: [{ required: true, message: '请输入标题', trigger: 'blur' }]
};

function onAdd() {
  Object.assign(form, {
    noticeId: undefined,
    noticeTitle: '',
    noticeType: '1',
    noticeContent: '',
    status: '0'
  });
  dialogTitle.value = '新增公告';
  dialogVisible.value = true;
}

async function onEdit(row: SysNotice) {
  const res = await getNotice(row.noticeId!);
  Object.assign(form, res.data);
  dialogTitle.value = '修改公告';
  dialogVisible.value = true;
}

async function onSubmit() {
  await formRef.value?.validate();
  try {
    if (form.noticeId) await updateNotice(form);
    else await addNotice(form);
    toastOk();
    dialogVisible.value = false;
    await load();
  } catch (e) {
    toastErr(e);
  }
}

async function onDelete(row: SysNotice) {
  if (!(await confirmDelete('确认删除该公告？'))) return;
  await delNotice(row.noticeId!);
  toastOk();
  await load();
}

onMounted(load);
</script>

<template>
  <div class="admin-page">
    <el-card shadow="never">
      <el-form class="admin-search" inline :model="query" @submit.prevent="search">
        <el-form-item label="标题">
          <el-input v-model="query.noticeTitle" clearable style="width: 180px" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" native-type="submit">搜索</el-button>
          <el-button @click="reset">重置</el-button>
          <el-button v-has-perm="'system:notice:add'" type="primary" plain @click="onAdd">新增</el-button>
        </el-form-item>
      </el-form>
      <el-table v-loading="loading" :data="rows" border>
        <el-table-column prop="noticeTitle" label="标题" min-width="200" />
        <el-table-column prop="noticeType" label="类型" width="90">
          <template #default="{ row }">{{ row.noticeType === '2' ? '通知' : '公告' }}</template>
        </el-table-column>
        <el-table-column prop="createBy" label="创建者" width="100" />
        <el-table-column prop="createTime" label="创建时间" width="170" />
        <el-table-column label="操作" width="160" fixed="right">
          <template #default="{ row }">
          <el-button v-has-perm="'system:notice:edit'" link type="primary" @click="onEdit(row)">编辑</el-button>
          <el-button v-has-perm="'system:notice:remove'" link type="danger" @click="onDelete(row)">删除</el-button>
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
    <el-dialog v-model="dialogVisible" :title="dialogTitle" width="560px">
      <el-form ref="formRef" :model="form" :rules="rules" label-width="80px">
        <el-form-item label="标题" prop="noticeTitle">
          <el-input v-model="form.noticeTitle" />
        </el-form-item>
        <el-form-item label="类型">
          <el-radio-group v-model="form.noticeType">
            <el-radio value="1">公告</el-radio>
            <el-radio value="2">通知</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="内容">
          <el-input v-model="form.noticeContent" type="textarea" :rows="5" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" @click="onSubmit">确定</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.pager {
  margin-top: 12px;
  justify-content: flex-end;
}
</style>
