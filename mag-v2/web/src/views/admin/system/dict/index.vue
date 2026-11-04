<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue';
import {
  listDictType,
  getDictType,
  addDictType,
  updateDictType,
  delDictType,
  listDictData,
  getDictData,
  addDictData,
  updateDictData,
  delDictData
} from '@/api/system/dict';
import type { SysDictData, SysDictType } from '@/api/system/types';
import { usePagedList } from '@/composables/usePagedList';
import { confirmDelete, toastErr, toastOk } from '@/utils/admin';

/* ================= 字典类型 ================= */
const { loading, rows, total, query, load, search, reset } = usePagedList<SysDictType>(listDictType, {
  dictName: '',
  dictType: ''
});
const selected = ref<SysDictType[]>([]);

const typeDialog = ref(false);
const typeDialogTitle = ref('新增字典类型');
const typeFormRef = ref();
const typeForm = reactive<SysDictType>({
  dictId: undefined,
  dictName: '',
  dictType: '',
  remark: ''
});
const typeRules = {
  dictName: [{ required: true, message: '请输入字典名称', trigger: 'blur' }],
  dictType: [{ required: true, message: '请输入字典类型', trigger: 'blur' }]
};

function resetTypeForm() {
  Object.assign(typeForm, { dictId: undefined, dictName: '', dictType: '', remark: '' });
  typeFormRef.value?.clearValidate();
}

function onAddType() {
  resetTypeForm();
  typeDialogTitle.value = '新增字典类型';
  typeDialog.value = true;
}

async function onEditType(row: SysDictType) {
  resetTypeForm();
  typeDialogTitle.value = '修改字典类型';
  const res = await getDictType(row.dictId!);
  Object.assign(typeForm, res.data);
  typeDialog.value = true;
}

async function onSubmitType() {
  await typeFormRef.value?.validate();
  try {
    if (typeForm.dictId) await updateDictType(typeForm);
    else await addDictType(typeForm);
    toastOk();
    typeDialog.value = false;
    await load();
  } catch (e) {
    toastErr(e);
  }
}

async function onDeleteType(row?: SysDictType) {
  const ids = row ? row.dictId! : selected.value.map((r) => r.dictId!);
  if (!ids.length) return;
  if (!(await confirmDelete(`确认删除选中的 ${ids.length} 个字典类型？（其下字典数据一并删除）`))) return;
  await delDictType(ids);
  toastOk();
  await load();
}

/* ================= 字典数据 ================= */
const dataDrawer = ref(false);
const currentType = ref<SysDictType | null>(null);
const dataList = ref<SysDictData[]>([]);
const dataTotal = ref(0);
const dataLoading = ref(false);
const dataQuery = reactive<Record<string, any>>({ pageNum: 1, pageSize: 10, dictLabel: '' });
const dataSelected = ref<SysDictData[]>([]);

const dataDialog = ref(false);
const dataDialogTitle = ref('新增字典数据');
const dataFormRef = ref();
const dataForm = reactive<SysDictData>({
  dictCode: undefined,
  dictSort: 0,
  dictLabel: '',
  dictValue: '',
  dictType: '',
  listClass: 'default',
  isDefault: 'N',
  remark: ''
});
const dataRules = {
  dictLabel: [{ required: true, message: '请输入字典标签', trigger: 'blur' }],
  dictValue: [{ required: true, message: '请输入字典键值', trigger: 'blur' }]
};

async function loadData() {
  if (!currentType.value) return;
  dataLoading.value = true;
  try {
    const res = await listDictData({ ...dataQuery, dictType: currentType.value.dictType });
    dataList.value = res.data?.rows ?? [];
    dataTotal.value = res.data?.total ?? 0;
  } finally {
    dataLoading.value = false;
  }
}

async function openData(row: SysDictType) {
  currentType.value = row;
  dataQuery.pageNum = 1;
  dataQuery.dictLabel = '';
  dataDrawer.value = true;
  await loadData();
}

function resetDataForm() {
  Object.assign(dataForm, {
    dictCode: undefined,
    dictSort: 0,
    dictLabel: '',
    dictValue: '',
    dictType: currentType.value?.dictType ?? '',
    listClass: 'default',
    isDefault: 'N',
    remark: ''
  });
  dataFormRef.value?.clearValidate();
}

function onAddData() {
  resetDataForm();
  dataDialogTitle.value = '新增字典数据';
  dataDialog.value = true;
}

async function onEditData(row: SysDictData) {
  resetDataForm();
  dataDialogTitle.value = '修改字典数据';
  const res = await getDictData(row.dictCode!);
  Object.assign(dataForm, res.data);
  dataDialog.value = true;
}

async function onSubmitData() {
  await dataFormRef.value?.validate();
  try {
    dataForm.dictType = currentType.value?.dictType ?? dataForm.dictType;
    if (dataForm.dictCode) await updateDictData(dataForm);
    else await addDictData(dataForm);
    toastOk();
    dataDialog.value = false;
    await loadData();
  } catch (e) {
    toastErr(e);
  }
}

async function onDeleteData(row?: SysDictData) {
  const codes = row ? row.dictCode! : dataSelected.value.map((r) => r.dictCode!);
  if (!codes.length) return;
  if (!(await confirmDelete(`确认删除选中的 ${codes.length} 条字典数据？`))) return;
  await delDictData(codes);
  toastOk();
  await loadData();
}

onMounted(load);
</script>

<template>
  <div class="admin-page">
    <el-card shadow="never">
      <el-form class="admin-search" inline :model="query" @submit.prevent="search">
        <el-form-item label="字典名称">
          <el-input v-model="query.dictName" placeholder="请输入" clearable style="width: 160px" />
        </el-form-item>
        <el-form-item label="字典类型">
          <el-input v-model="query.dictType" placeholder="请输入" clearable style="width: 180px" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="search">搜索</el-button>
          <el-button @click="reset">重置</el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <el-card shadow="never">
      <div class="admin-toolbar">
        <el-button v-has-perm="'system:dict:add'" type="primary" @click="onAddType">新增</el-button>
        <el-button v-has-perm="'system:dict:remove'" type="danger" :disabled="!selected.length" @click="onDeleteType()"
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
        @selection-change="(v: SysDictType[]) => (selected = v)"
      >
        <el-table-column type="selection" width="46" />
        <el-table-column prop="dictId" label="编号" width="200" show-overflow-tooltip />
        <el-table-column prop="dictName" label="字典名称" min-width="150" />
        <el-table-column prop="dictType" label="字典类型" min-width="200" show-overflow-tooltip />
        <el-table-column prop="remark" label="备注" min-width="150" show-overflow-tooltip />
        <el-table-column prop="createTime" label="创建时间" width="170" />
        <el-table-column label="操作" width="200" fixed="right">
          <template #default="{ row }">
            <el-link v-has-perm="'system:dict:query'" type="primary" @click="openData(row)">字典数据</el-link>
            <el-link v-has-perm="'system:dict:edit'" type="primary" style="margin-left: 10px" @click="onEditType(row)"
              >修改</el-link
            >
            <el-link v-has-perm="'system:dict:remove'" type="danger" style="margin-left: 10px" @click="onDeleteType(row)"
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

    <!-- 字典类型表单 -->
    <el-dialog v-model="typeDialog" :title="typeDialogTitle" width="560px" append-to-body>
      <el-form ref="typeFormRef" :model="typeForm" :rules="typeRules" label-width="90px">
        <el-form-item label="字典名称" prop="dictName">
          <el-input v-model="typeForm.dictName" placeholder="请输入字典名称" />
        </el-form-item>
        <el-form-item label="字典类型" prop="dictType">
          <el-input v-model="typeForm.dictType" placeholder="请输入字典类型" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="typeForm.remark" type="textarea" :rows="2" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="typeDialog = false">取消</el-button>
        <el-button type="primary" @click="onSubmitType">确定</el-button>
      </template>
    </el-dialog>

    <!-- 字典数据抽屉 -->
    <el-drawer v-model="dataDrawer" size="78%" :title="`字典数据 · ${currentType?.dictName ?? ''}`">
      <div class="admin-toolbar">
        <el-input
          v-model="dataQuery.dictLabel"
          placeholder="按标签搜索"
          clearable
          style="width: 180px"
          @keyup.enter="dataQuery.pageNum = 1; loadData()"
        />
        <el-button type="primary" @click="dataQuery.pageNum = 1; loadData()">搜索</el-button>
        <div class="spacer" />
          <el-button v-has-perm="'system:dict:add'" type="primary" @click="onAddData">新增</el-button>
          <el-button
            v-has-perm="'system:dict:remove'"
            type="danger"
            :disabled="!dataSelected.length"
            @click="onDeleteData()"
            >删除</el-button
          >
      </div>

      <el-table
        v-loading="dataLoading"
        :data="dataList"
        stripe
        style="margin-top: 12px"
        @selection-change="(v: SysDictData[]) => (dataSelected = v)"
      >
        <el-table-column type="selection" width="46" />
        <el-table-column prop="dictSort" label="排序" width="70" />
        <el-table-column prop="dictLabel" label="字典标签" min-width="140" />
        <el-table-column prop="dictValue" label="字典键值" min-width="140" />
        <el-table-column prop="listClass" label="回显样式" width="110" />
        <el-table-column label="默认" width="80">
          <template #default="{ row }">{{ row.isDefault === 'Y' ? '是' : '否' }}</template>
        </el-table-column>
        <el-table-column prop="remark" label="备注" min-width="130" show-overflow-tooltip />
        <el-table-column label="操作" width="130" fixed="right">
          <template #default="{ row }">
            <el-link v-has-perm="'system:dict:edit'" type="primary" @click="onEditData(row)">修改</el-link>
            <el-link v-has-perm="'system:dict:remove'" type="danger" style="margin-left: 10px" @click="onDeleteData(row)"
              >删除</el-link
            >
          </template>
        </el-table-column>
      </el-table>

      <div class="admin-pager">
        <el-pagination
          v-model:current-page="dataQuery.pageNum"
          v-model:page-size="dataQuery.pageSize"
          :total="dataTotal"
          :page-sizes="[10, 20, 50, 100]"
          layout="total, sizes, prev, pager, next"
          @current-change="loadData"
          @size-change="loadData"
        />
      </div>
    </el-drawer>

    <!-- 字典数据表单 -->
    <el-dialog v-model="dataDialog" :title="dataDialogTitle" width="560px" append-to-body>
      <el-form ref="dataFormRef" :model="dataForm" :rules="dataRules" label-width="90px">
        <el-form-item label="字典类型">
          <el-input :model-value="currentType?.dictType" disabled />
        </el-form-item>
        <el-form-item label="数据标签" prop="dictLabel">
          <el-input v-model="dataForm.dictLabel" placeholder="请输入字典标签" />
        </el-form-item>
        <el-form-item label="数据键值" prop="dictValue">
          <el-input v-model="dataForm.dictValue" placeholder="请输入字典键值" />
        </el-form-item>
        <el-form-item label="显示排序">
          <el-input-number v-model="dataForm.dictSort" :min="0" />
        </el-form-item>
        <el-form-item label="回显样式">
          <el-select v-model="dataForm.listClass" style="width: 180px">
            <el-option label="默认（default）" value="default" />
            <el-option label="主要（primary）" value="primary" />
            <el-option label="成功（success）" value="success" />
            <el-option label="信息（info）" value="info" />
            <el-option label="警告（warning）" value="warning" />
            <el-option label="危险（danger）" value="danger" />
          </el-select>
        </el-form-item>
        <el-form-item label="是否默认">
          <el-radio-group v-model="dataForm.isDefault">
            <el-radio value="Y">是</el-radio>
            <el-radio value="N">否</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="dataForm.remark" type="textarea" :rows="2" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dataDialog = false">取消</el-button>
        <el-button type="primary" @click="onSubmitData">确定</el-button>
      </template>
    </el-dialog>
  </div>
</template>
