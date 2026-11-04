<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue';
import {
  listRole,
  getRole,
  addRole,
  updateRole,
  delRole,
  changeRoleStatus,
  roleMenuTreeselect,
  updateRolePermission
} from '@/api/system/role';
import type { SysRole, TreeNode } from '@/api/system/types';
import { usePagedList } from '@/composables/usePagedList';
import { confirmDelete, toastErr, toastOk } from '@/utils/admin';

const { loading, rows, total, query, load, search, reset } = usePagedList<SysRole>(listRole, {
  roleName: '',
  roleKey: '',
  status: ''
});
const selected = ref<SysRole[]>([]);

const DATA_SCOPES = [
  { value: '1', label: '全部数据权限' },
  { value: '2', label: '自定数据权限' },
  { value: '3', label: '本部门数据权限' },
  { value: '4', label: '本部门及以下数据权限' },
  { value: '5', label: '仅本人数据权限' }
];

/* ---- 基础表单 ---- */
const dialogVisible = ref(false);
const dialogTitle = ref('新增角色');
const isEdit = ref(false);
const formRef = ref();
const form = reactive<SysRole>({
  roleId: undefined,
  roleName: '',
  roleKey: '',
  roleSort: 0,
  status: '0',
  remark: ''
});
const rules = {
  roleName: [{ required: true, message: '请输入角色名称', trigger: 'blur' }],
  roleKey: [{ required: true, message: '请输入权限字符', trigger: 'blur' }],
  roleSort: [{ required: true, message: '请输入显示顺序', trigger: 'blur' }]
};

function resetForm() {
  Object.assign(form, {
    roleId: undefined,
    roleName: '',
    roleKey: '',
    roleSort: 0,
    status: '0',
    remark: ''
  });
  formRef.value?.clearValidate();
}

function onAdd() {
  resetForm();
  isEdit.value = false;
  dialogTitle.value = '新增角色';
  dialogVisible.value = true;
}

async function onEdit(row: SysRole) {
  resetForm();
  isEdit.value = true;
  dialogTitle.value = '修改角色';
  const res = await getRole(row.roleId!);
  Object.assign(form, res.data);
  dialogVisible.value = true;
}

async function onSubmit() {
  await formRef.value?.validate();
  try {
    if (isEdit.value) await updateRole(form);
    else await addRole(form);
    toastOk();
    dialogVisible.value = false;
    await load();
  } catch (e) {
    toastErr(e);
  }
}

async function onDelete(row?: SysRole) {
  const ids = row ? [row.roleId!] : selected.value.map((r) => r.roleId!);
  if (!ids.length) return;
  if (!(await confirmDelete(`确认删除选中的 ${ids.length} 个角色？`))) return;
  await delRole(ids);
  toastOk();
  await load();
}

async function onToggleStatus(row: SysRole) {
  const next = row.status === '0' ? '1' : '0';
  await changeRoleStatus(row.roleId!, next);
  row.status = next;
  toastOk('状态已更新');
}

/* ---- 权限分配 ---- */
const permVisible = ref(false);
const permLoading = ref(false);
const permRoleId = ref('');
const permRoleName = ref('');
const permDataScope = ref('1');
const permMenuCheckStrictly = ref(true);
const menuTree = ref<TreeNode[]>([]);
const menuTreeRef = ref();
const checkedKeys = ref<string[]>([]);

async function onAssignPerm(row: SysRole) {
  permRoleId.value = row.roleId!;
  permRoleName.value = row.roleName;
  permDataScope.value = row.dataScope ?? '1';
  permMenuCheckStrictly.value = row.menuCheckStrictly ?? true;
  permVisible.value = true;
  permLoading.value = true;
  try {
    const res = await roleMenuTreeselect(row.roleId!);
    menuTree.value = (res.data.menus ?? []) as TreeNode[];
    checkedKeys.value = res.data.checkedKeys ?? [];
    // 待树渲染后回填勾选
    setTimeout(() => menuTreeRef.value?.setCheckedKeys(checkedKeys.value), 0);
  } finally {
    permLoading.value = false;
  }
}

async function submitPerm() {
  const checked = menuTreeRef.value?.getCheckedKeys() ?? [];
  const half = menuTreeRef.value?.getHalfCheckedKeys() ?? [];
  try {
    await updateRolePermission({
      roleId: permRoleId.value,
      roleName: permRoleName.value,
      roleKey: '',
      roleSort: 0,
      dataScope: permDataScope.value,
      menuIds: [...half, ...checked].map(String),
      menuCheckStrictly: permMenuCheckStrictly.value
    } as SysRole);
    toastOk('权限已保存');
    permVisible.value = false;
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
        <el-form-item label="角色名称">
          <el-input v-model="query.roleName" placeholder="请输入" clearable style="width: 160px" />
        </el-form-item>
        <el-form-item label="权限字符">
          <el-input v-model="query.roleKey" placeholder="请输入" clearable style="width: 160px" />
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="query.status" placeholder="全部" clearable style="width: 100px">
            <el-option label="正常" value="0" />
            <el-option label="停用" value="1" />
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
        <el-button v-has-perm="'system:role:add'" type="primary" @click="onAdd">新增</el-button>
        <el-button
          v-has-perm="'system:role:remove'"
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
        @selection-change="(v: SysRole[]) => (selected = v)"
      >
        <el-table-column type="selection" width="46" />
        <el-table-column prop="roleId" label="编号" width="200" show-overflow-tooltip />
        <el-table-column prop="roleName" label="角色名称" min-width="150" />
        <el-table-column prop="roleKey" label="权限字符" min-width="150" />
        <el-table-column prop="roleSort" label="顺序" width="80" />
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-switch :model-value="row.status === '0'" @change="onToggleStatus(row)" />
          </template>
        </el-table-column>
        <el-table-column prop="createTime" label="创建时间" width="170" />
        <el-table-column label="操作" width="230" fixed="right">
          <template #default="{ row }">
            <el-link v-has-perm="'system:role:edit'" type="primary" @click="onEdit(row)">修改</el-link>
            <el-link v-has-perm="'system:role:edit'" type="warning" style="margin-left: 10px" @click="onAssignPerm(row)"
              >权限分配</el-link
            >
            <el-link v-has-perm="'system:role:remove'" type="danger" style="margin-left: 10px" @click="onDelete(row)"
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

    <!-- 角色基础表单 -->
    <el-dialog v-model="dialogVisible" :title="dialogTitle" width="560px" append-to-body>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="90px">
        <el-form-item label="角色名称" prop="roleName">
          <el-input v-model="form.roleName" placeholder="请输入角色名称" />
        </el-form-item>
        <el-form-item label="权限字符" prop="roleKey">
          <el-input v-model="form.roleKey" placeholder="如 admin / common" />
        </el-form-item>
        <el-form-item label="显示顺序" prop="roleSort">
          <el-input-number v-model="form.roleSort" :min="0" />
        </el-form-item>
        <el-form-item label="状态">
          <el-radio-group v-model="form.status">
            <el-radio value="0">正常</el-radio>
            <el-radio value="1">停用</el-radio>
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

    <!-- 权限分配 -->
    <el-dialog v-model="permVisible" :title="`权限分配 · ${permRoleName}`" width="620px" append-to-body>
      <el-form label-width="100px">
        <el-form-item label="数据权限">
          <el-select v-model="permDataScope" style="width: 100%">
            <el-option v-for="s in DATA_SCOPES" :key="s.value" :label="s.label" :value="s.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="菜单权限">
          <el-checkbox v-model="permMenuCheckStrictly">父子联动</el-checkbox>
        </el-form-item>
        <el-form-item label="菜单树">
          <div v-loading="permLoading" style="max-height: 340px; overflow: auto; width: 100%; border: 1px solid #ebeef5; border-radius: 4px; padding: 8px">
            <el-tree
              ref="menuTreeRef"
              :data="menuTree"
              :props="{ label: 'label', children: 'children' }"
              node-key="id"
              show-checkbox
              :check-strictly="!permMenuCheckStrictly"
              :default-expand-all="false"
            />
          </div>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="permVisible = false">取消</el-button>
        <el-button type="primary" @click="submitPerm">确定</el-button>
      </template>
    </el-dialog>
  </div>
</template>
