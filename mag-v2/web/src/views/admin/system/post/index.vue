<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue';
import { listPost, getPost, addPost, updatePost, delPost } from '@/api/system/post';
import type { SysPost } from '@/api/system/types';
import { usePagedList } from '@/composables/usePagedList';
import { confirmDelete, toastErr, toastOk } from '@/utils/admin';

const { loading, rows, total, query, load, search, reset } = usePagedList<SysPost>(listPost, {
  postCode: '',
  postName: '',
  status: ''
});

const dialogVisible = ref(false);
const dialogTitle = ref('新增岗位');
const formRef = ref();
const form = reactive<SysPost>({ postName: '', postCode: '', postSort: 0, status: '0' });

const rules = {
  postName: [{ required: true, message: '请输入岗位名称', trigger: 'blur' }],
  postCode: [{ required: true, message: '请输入岗位编码', trigger: 'blur' }]
};

function onAdd() {
  Object.assign(form, { postId: undefined, postName: '', postCode: '', postSort: 0, status: '0' });
  dialogTitle.value = '新增岗位';
  dialogVisible.value = true;
}

async function onEdit(row: SysPost) {
  const res = await getPost(row.postId!);
  Object.assign(form, res.data);
  dialogTitle.value = '修改岗位';
  dialogVisible.value = true;
}

async function onSubmit() {
  await formRef.value?.validate();
  try {
    if (form.postId) await updatePost(form);
    else await addPost(form);
    toastOk();
    dialogVisible.value = false;
    await load();
  } catch (e) {
    toastErr(e);
  }
}

async function onDelete(row: SysPost) {
  if (!(await confirmDelete('确认删除该岗位？'))) return;
  await delPost(row.postId!);
  toastOk();
  await load();
}

onMounted(load);
</script>

<template>
  <div class="admin-page">
    <el-card shadow="never">
      <el-form class="admin-search" inline :model="query" @submit.prevent="search">
        <el-form-item label="岗位编码">
          <el-input v-model="query.postCode" clearable style="width: 140px" />
        </el-form-item>
        <el-form-item label="岗位名称">
          <el-input v-model="query.postName" clearable style="width: 140px" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" native-type="submit">搜索</el-button>
          <el-button @click="reset">重置</el-button>
          <el-button v-has-perm="'system:post:add'" type="primary" plain @click="onAdd">新增</el-button>
        </el-form-item>
      </el-form>
      <el-table v-loading="loading" :data="rows" border>
        <el-table-column prop="postCode" label="编码" width="120" />
        <el-table-column prop="postName" label="名称" min-width="140" />
        <el-table-column prop="postSort" label="排序" width="80" />
        <el-table-column prop="status" label="状态" width="90">
          <template #default="{ row }">
            <el-tag :type="row.status === '0' ? 'success' : 'info'" size="small">
              {{ row.status === '0' ? '正常' : '停用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="160" fixed="right">
          <template #default="{ row }">
          <el-button v-has-perm="'system:post:edit'" link type="primary" @click="onEdit(row)">编辑</el-button>
          <el-button v-has-perm="'system:post:remove'" link type="danger" @click="onDelete(row)">删除</el-button>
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
    <el-dialog v-model="dialogVisible" :title="dialogTitle" width="480px">
      <el-form ref="formRef" :model="form" :rules="rules" label-width="90px">
        <el-form-item label="岗位名称" prop="postName">
          <el-input v-model="form.postName" />
        </el-form-item>
        <el-form-item label="岗位编码" prop="postCode">
          <el-input v-model="form.postCode" />
        </el-form-item>
        <el-form-item label="排序">
          <el-input-number v-model="form.postSort" :min="0" />
        </el-form-item>
        <el-form-item label="状态">
          <el-radio-group v-model="form.status">
            <el-radio value="0">正常</el-radio>
            <el-radio value="1">停用</el-radio>
          </el-radio-group>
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
