<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue';
import { listTenant, getTenant, addTenant, updateTenant, delTenant, type MagTenant } from '@/api/system/tenant';
import { usePagedList } from '@/composables/usePagedList';
import { confirmDelete, toastErr, toastOk } from '@/utils/admin';

const { loading, rows, total, query, load, search, reset } = usePagedList<MagTenant>(listTenant, {
  keyword: '',
  status: ''
});

const dialogVisible = ref(false);
const dialogTitle = ref('新增租户');
const formRef = ref();
const form = reactive<MagTenant>({
  tenantCode: '',
  tenantName: '',
  status: 'active',
  contact: '',
  remark: ''
});

const rules = {
  tenantCode: [{ required: true, message: '请输入租户编码', trigger: 'blur' }],
  tenantName: [{ required: true, message: '请输入租户名称', trigger: 'blur' }],
  status: [{ required: true, message: '请选择状态', trigger: 'change' }]
};

function onAdd() {
  Object.assign(form, {
    id: undefined,
    tenantCode: '',
    tenantName: '',
    status: 'active',
    contact: '',
    remark: ''
  });
  dialogTitle.value = '新增租户';
  dialogVisible.value = true;
}

async function onEdit(row: MagTenant) {
  const res = await getTenant(row.id!);
  Object.assign(form, res.data);
  dialogTitle.value = '修改租户';
  dialogVisible.value = true;
}

async function onSubmit() {
  await formRef.value?.validate();
  try {
    if (form.id) await updateTenant(form);
    else await addTenant(form);
    toastOk();
    dialogVisible.value = false;
    await load();
  } catch (e) {
    toastErr(e);
  }
}

async function onDelete(row: MagTenant) {
  if (row.id === 1) {
    toastErr('默认租户不可删除');
    return;
  }
  if (!(await confirmDelete('确认删除该租户？'))) return;
  await delTenant(row.id!);
  toastOk();
  await load();
}

onMounted(load);
</script>

<template>
  <div class="admin-page">
    <el-card shadow="never">
      <el-form class="admin-search" inline :model="query" @submit.prevent="search">
        <el-form-item label="关键字">
          <el-input v-model="query.keyword" clearable placeholder="编码/名称" style="width: 160px" />
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="query.status" clearable style="width: 120px">
            <el-option label="正常" value="active" />
            <el-option label="停用" value="disabled" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" native-type="submit">搜索</el-button>
          <el-button @click="reset">重置</el-button>
          <el-button v-has-perm="'system:tenant:add'" type="primary" plain @click="onAdd">新增</el-button>
        </el-form-item>
      </el-form>
      <el-table v-loading="loading" :data="rows" border>
        <el-table-column prop="id" label="ID" width="70" />
        <el-table-column prop="tenantCode" label="编码" width="140" />
        <el-table-column prop="tenantName" label="名称" min-width="140" />
        <el-table-column prop="contact" label="联系人" width="120" />
        <el-table-column prop="status" label="状态" width="90">
          <template #default="{ row }">
            <el-tag :type="row.status === 'active' ? 'success' : 'info'" size="small">
              {{ row.status === 'active' ? '正常' : '停用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="remark" label="备注" min-width="120" show-overflow-tooltip />
        <el-table-column label="操作" width="160" fixed="right">
          <template #default="{ row }">
          <el-button v-has-perm="'system:tenant:edit'" link type="primary" @click="onEdit(row)">编辑</el-button>
          <el-button
            v-has-perm="'system:tenant:remove'"
            link
            type="danger"
            :disabled="row.id === 1"
            @click="onDelete(row)"
            >删除</el-button
          >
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

    <el-dialog v-model="dialogVisible" :title="dialogTitle" width="480px" destroy-on-close>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="88px">
        <el-form-item label="租户编码" prop="tenantCode">
          <el-input v-model="form.tenantCode" :disabled="!!form.id" />
        </el-form-item>
        <el-form-item label="租户名称" prop="tenantName">
          <el-input v-model="form.tenantName" />
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-radio-group v-model="form.status">
            <el-radio value="active">正常</el-radio>
            <el-radio value="disabled">停用</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="联系人">
          <el-input v-model="form.contact" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="form.remark" type="textarea" :rows="2" />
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
  margin-top: 16px;
  justify-content: flex-end;
}
</style>
