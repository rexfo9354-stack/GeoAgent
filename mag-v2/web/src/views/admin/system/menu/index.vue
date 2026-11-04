<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue';
import { listMenu, getMenu, addMenu, updateMenu, delMenu, menuTreeselect } from '@/api/system/menu';
import type { SysMenu, TreeNode } from '@/api/system/types';
import { confirmDelete, toastErr, toastOk } from '@/utils/admin';

const loading = ref(false);
const rows = ref<SysMenu[]>([]);
const query = reactive({ menuName: '', status: '' });
const parentOptions = ref<TreeNode[]>([]);

async function load() {
  loading.value = true;
  try {
    const res = await listMenu({ ...query });
    rows.value = res.data ?? [];
  } finally {
    loading.value = false;
  }
}

async function loadParentOptions() {
  const res = await menuTreeselect();
  parentOptions.value = [{ id: '0', label: '主类目', children: res.data ?? [] } as TreeNode];
}

/* ---- 表单 ---- */
const dialogVisible = ref(false);
const dialogTitle = ref('新增菜单');
const isEdit = ref(false);
const formRef = ref();
const form = reactive<SysMenu>({
  menuId: undefined,
  menuName: '',
  parentId: 0,
  orderNum: 0,
  path: '',
  component: '',
  queryParam: '',
  isFrame: '1',
  isCache: '1',
  menuType: 'M',
  visible: '0',
  status: '0',
  perms: '',
  icon: '',
  activeMenu: '',
  remark: ''
});

const isDir = computed(() => form.menuType === 'M');
const isMenu = computed(() => form.menuType === 'C');
const isButton = computed(() => form.menuType === 'F');

const rules = computed(() => ({
  menuName: [{ required: true, message: '请输入菜单名称', trigger: 'blur' }],
  orderNum: [{ required: true, message: '请输入显示排序', trigger: 'blur' }],
  path: isButton.value ? [] : [{ required: true, message: '请输入路由地址', trigger: 'blur' }]
}));

function resetForm() {
  Object.assign(form, {
    menuId: undefined,
    menuName: '',
    parentId: 0,
    orderNum: 0,
    path: '',
    component: '',
    queryParam: '',
    isFrame: '1',
    isCache: '1',
    menuType: 'M',
    visible: '0',
    status: '0',
    perms: '',
    icon: '',
    activeMenu: '',
    remark: ''
  });
  formRef.value?.clearValidate();
}

function onAdd(parentId: string | number = 0) {
  resetForm();
  form.parentId = parentId;
  isEdit.value = false;
  dialogTitle.value = '新增菜单';
  dialogVisible.value = true;
}

async function onEdit(row: SysMenu) {
  resetForm();
  isEdit.value = true;
  dialogTitle.value = '修改菜单';
  const res = await getMenu(row.menuId!);
  const d = res.data;
  Object.assign(form, d, { parentId: d.parentId ?? 0 });
  dialogVisible.value = true;
}

async function onSubmit() {
  await formRef.value?.validate();
  try {
    if (isEdit.value) await updateMenu(form);
    else await addMenu(form);
    toastOk();
    dialogVisible.value = false;
    await load();
    await loadParentOptions();
  } catch (e) {
    toastErr(e);
  }
}

async function onDelete(row: SysMenu) {
  if (!(await confirmDelete('确认删除该菜单？若存在子菜单请先删除子菜单。'))) return;
  await delMenu(row.menuId!);
  toastOk();
  await load();
  await loadParentOptions();
}

onMounted(async () => {
  await Promise.all([load(), loadParentOptions()]);
});
</script>

<template>
  <div class="admin-page">
    <el-card shadow="never">
      <el-form class="admin-search" inline :model="query" @submit.prevent="load">
        <el-form-item label="菜单名称">
          <el-input v-model="query.menuName" placeholder="请输入" clearable style="width: 160px" />
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="query.status" placeholder="全部" clearable style="width: 100px">
            <el-option label="正常" value="0" />
            <el-option label="停用" value="1" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="load">搜索</el-button>
          <el-button
            @click="
              query.menuName = '';
              query.status = '';
              load();
            "
            >重置</el-button
          >
        </el-form-item>
      </el-form>
    </el-card>

    <el-card shadow="never">
      <div class="admin-toolbar">
        <el-button v-has-perm="'system:menu:add'" type="primary" @click="onAdd()">新增</el-button>
        <el-button @click="load">刷新</el-button>
      </div>

      <el-table
        v-loading="loading"
        :data="rows"
        row-key="menuId"
        :tree-props="{ children: 'children' }"
        default-expand-all
        style="margin-top: 12px"
      >
        <el-table-column prop="menuName" label="菜单名称" min-width="200" />
        <el-table-column label="类型" width="80">
          <template #default="{ row }">
            <el-tag v-if="row.menuType === 'M'" size="small">目录</el-tag>
            <el-tag v-else-if="row.menuType === 'C'" type="success" size="small">菜单</el-tag>
            <el-tag v-else type="info" size="small">按钮</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="orderNum" label="排序" width="70" />
        <el-table-column prop="perms" label="权限标识" min-width="160" show-overflow-tooltip />
        <el-table-column prop="path" label="路由地址" min-width="140" show-overflow-tooltip />
        <el-table-column prop="component" label="组件路径" min-width="170" show-overflow-tooltip />
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag :type="row.status === '0' ? 'success' : 'danger'" size="small">
              {{ row.status === '0' ? '正常' : '停用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="190" fixed="right">
          <template #default="{ row }">
            <el-link v-has-perm="'system:menu:edit'" type="primary" @click="onEdit(row)">修改</el-link>
            <el-link
              v-if="row.menuType !== 'F'"
              v-has-perm="'system:menu:add'"
              type="success"
              style="margin-left: 10px"
              @click="onAdd(row.menuId!)"
              >新增子项</el-link
            >
            <el-link v-has-perm="'system:menu:remove'" type="danger" style="margin-left: 10px" @click="onDelete(row)"
              >删除</el-link
            >
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <el-dialog v-model="dialogVisible" :title="dialogTitle" width="700px" append-to-body>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="100px">
        <el-form-item label="上级菜单">
          <el-tree-select
            v-model="form.parentId"
            :data="parentOptions"
            :props="{ label: 'label', children: 'children' }"
            node-key="id"
            check-strictly
            :render-after-expand="false"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="菜单类型">
          <el-radio-group v-model="form.menuType">
            <el-radio value="M">目录</el-radio>
            <el-radio value="C">菜单</el-radio>
            <el-radio value="F">按钮</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="菜单名称" prop="menuName">
          <el-input v-model="form.menuName" placeholder="请输入菜单名称" />
        </el-form-item>
        <el-form-item label="显示排序" prop="orderNum">
          <el-input-number v-model="form.orderNum" :min="0" />
        </el-form-item>
        <el-form-item v-if="!isButton" label="菜单图标">
          <el-input v-model="form.icon" placeholder="如 system / user（可留空）" />
        </el-form-item>
        <el-form-item v-if="!isButton" label="路由地址" prop="path">
          <el-input v-model="form.path" placeholder="如 system / user" />
        </el-form-item>
        <el-form-item v-if="isMenu" label="组件路径">
          <el-input v-model="form.component" placeholder="如 system/user/index" />
        </el-form-item>
        <el-form-item v-if="isMenu" label="路由参数">
          <el-input v-model="form.queryParam" placeholder='如 {"id": 1, "name": "ry"}' />
        </el-form-item>
        <el-form-item v-if="!isDir" label="权限字符">
          <el-input v-model="form.perms" placeholder="如 system:user:list" />
        </el-form-item>
        <el-form-item v-if="isMenu" label="是否外链">
          <el-radio-group v-model="form.isFrame">
            <el-radio value="0">是</el-radio>
            <el-radio value="1">否</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item v-if="isMenu" label="是否缓存">
          <el-radio-group v-model="form.isCache">
            <el-radio value="0">缓存</el-radio>
            <el-radio value="1">不缓存</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item v-if="!isButton" label="显示状态">
          <el-radio-group v-model="form.visible">
            <el-radio value="0">显示</el-radio>
            <el-radio value="1">隐藏</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="菜单状态">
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
