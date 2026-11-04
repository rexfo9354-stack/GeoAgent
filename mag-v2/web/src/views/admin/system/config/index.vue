<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue';
import { listConfig, getConfig, addConfig, updateConfig, delConfig } from '@/api/system/config';
import type { SysConfig } from '@/api/system/types';
import { usePagedList } from '@/composables/usePagedList';
import { confirmDelete, toastErr, toastOk } from '@/utils/admin';

const { loading, rows, total, query, load, search, reset } = usePagedList<SysConfig>(listConfig, {
  configName: '',
  configKey: '',
  configType: ''
});

/* ---- 表单 ---- */
const dialogVisible = ref(false);
const dialogTitle = ref('新增参数');
const formRef = ref();
const form = reactive<SysConfig>({
  configId: undefined,
  configName: '',
  configKey: '',
  configValue: '',
  configType: 'N',
  remark: ''
});

const rules = {
  configName: [{ required: true, message: '请输入参数名称', trigger: 'blur' }],
  configKey: [{ required: true, message: '请输入参数键名', trigger: 'blur' }],
  configValue: [{ required: true, message: '请输入参数键值', trigger: 'blur' }]
};

const selected = ref<SysConfig[]>([]);

function resetForm() {
  Object.assign(form, {
    configId: undefined,
    configName: '',
    configKey: '',
    configValue: '',
    configType: 'N',
    remark: ''
  });
  formRef.value?.clearValidate();
}

function onAdd() {
  resetForm();
  dialogTitle.value = '新增参数';
  dialogVisible.value = true;
}

async function onEdit(row: SysConfig) {
  resetForm();
  dialogTitle.value = '修改参数';
  const res = await getConfig(row.configId!);
  Object.assign(form, res.data);
  dialogVisible.value = true;
}

async function onSubmit() {
  await formRef.value?.validate();
  try {
    if (form.configId) await updateConfig(form);
    else await addConfig(form);
    toastOk();
    dialogVisible.value = false;
    await load();
  } catch (e) {
    toastErr(e);
  }
}

async function onDelete(row?: SysConfig) {
  const ids = row ? row.configId! : selected.value.map((r) => r.configId!);
  if (!ids.length) return;
  if (!(await confirmDelete(`确认删除选中的 ${ids.length} 条参数？`))) return;
  await delConfig(ids);
  toastOk();
  await load();
}

onMounted(load);
</script>

<template>
  <div class="admin-page">
    <el-card shadow="never">
      <el-form class="admin-search" inline :model="query" @submit.prevent="search">
        <el-form-item label="参数名称">
          <el-input v-model="query.configName" placeholder="请输入" clearable style="width: 160px" />
        </el-form-item>
        <el-form-item label="参数键名">
          <el-input v-model="query.configKey" placeholder="请输入" clearable style="width: 180px" />
        </el-form-item>
        <el-form-item label="系统内置">
          <el-select v-model="query.configType" placeholder="全部" clearable style="width: 110px">
            <el-option label="是" value="Y" />
            <el-option label="否" value="N" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="search">搜索</el-button>
          <el-button @click="reset">重置</el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <el-card shadow="never">
      <div class="admin-toolbar">
            <el-button v-has-perm="'system:config:add'" type="primary" @click="onAdd">新增</el-button>
            <el-button
              v-has-perm="'system:config:remove'"
              type="danger"
              :disabled="!selected.length"
              @click="onDelete()"
              >删除</el-button
            >
        <div class="spacer" />
        <el-button @click="load">刷新</el-button>
      </div>

      <el-table
        v-loading="loading"
        :data="rows"
        stripe
        style="margin-top: 12px"
        @selection-change="(v: SysConfig[]) => (selected = v)"
      >
        <el-table-column type="selection" width="46" />
        <el-table-column prop="configId" label="编号" width="200" show-overflow-tooltip />
        <el-table-column prop="configName" label="参数名称" min-width="160" show-overflow-tooltip />
        <el-table-column prop="configKey" label="参数键名" min-width="180" show-overflow-tooltip />
        <el-table-column prop="configValue" label="参数键值" min-width="140" show-overflow-tooltip />
        <el-table-column label="内置" width="80">
          <template #default="{ row }">
            <el-tag :type="row.configType === 'Y' ? 'success' : 'info'" size="small">
              {{ row.configType === 'Y' ? '是' : '否' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="remark" label="备注" min-width="140" show-overflow-tooltip />
        <el-table-column prop="createTime" label="创建时间" width="170" />
        <el-table-column label="操作" width="130" fixed="right">
          <template #default="{ row }">
            <el-link v-has-perm="'system:config:edit'" type="primary" @click="onEdit(row)">修改</el-link>
            <el-link v-has-perm="'system:config:remove'" type="danger" style="margin-left: 10px" @click="onDelete(row)"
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

    <el-dialog v-model="dialogVisible" :title="dialogTitle" width="560px" append-to-body>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="90px">
        <el-form-item label="参数名称" prop="configName">
          <el-input v-model="form.configName" placeholder="请输入参数名称" />
        </el-form-item>
        <el-form-item label="参数键名" prop="configKey">
          <el-input v-model="form.configKey" placeholder="请输入参数键名" />
        </el-form-item>
        <el-form-item label="参数键值" prop="configValue">
          <el-input v-model="form.configValue" placeholder="请输入参数键值" />
        </el-form-item>
        <el-form-item label="系统内置">
          <el-radio-group v-model="form.configType">
            <el-radio value="Y">是</el-radio>
            <el-radio value="N">否</el-radio>
          </el-radio-group>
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
