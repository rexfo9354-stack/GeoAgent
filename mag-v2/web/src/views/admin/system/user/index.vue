<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue';
import {
  listUser,
  getUser,
  addUser,
  updateUser,
  delUser,
  resetUserPwd,
  changeUserStatus,
  userDeptTree
} from '@/api/system/user';
import { roleOptionselect } from '@/api/system/role';
import { fetchLoginTenants, type TenantLoginOption } from '@/api/system/tenant';
import type { SysRole, SysUser, TreeNode } from '@/api/system/types';
import { usePagedList } from '@/composables/usePagedList';
import { applyDateRange, confirmDelete, toastErr, toastOk } from '@/utils/admin';
import { useUserStore } from '@/store/user';

const userStore = useUserStore();
const tenantOptions = ref<TenantLoginOption[]>([]);

const { loading, rows, total, query, load, search, reset } = usePagedList<SysUser>(listUser, {
  userName: '',
  phoneNumber: '',
  status: ''
});

const deptTreeData = ref<TreeNode[]>([]);
const deptFilter = ref<string>('');
const dateRange = ref<[string, string] | null>(null);
const selected = ref<SysUser[]>([]);

function onDeptClick(node: TreeNode) {
  deptFilter.value = String(node.id);
  query.deptId = node.id;
  search();
}

function onDeptClear() {
  deptFilter.value = '';
  delete query.deptId;
  search();
}

function onSearch() {
  applyDateRange(query, dateRange.value);
  search();
}

function onReset() {
  deptFilter.value = '';
  dateRange.value = null;
  delete query.deptId;
  reset();
}

/* ---- 表单 ---- */
const dialogVisible = ref(false);
const dialogTitle = ref('新增用户');
const isEdit = ref(false);
const formRef = ref();
const roleOptions = ref<SysRole[]>([]);
const form = reactive<SysUser & { password?: string }>({
  userId: undefined,
  userName: '',
  nickName: '',
  deptId: undefined,
  password: '',
  phoneNumber: '',
  email: '',
  gender: '2',
  status: '0',
  roleIds: [],
  tenantId: undefined as number | undefined,
  remark: ''
});

const rules = {
  userName: [{ required: true, message: '请输入用户账号', trigger: 'blur' }],
  nickName: [{ required: true, message: '请输入用户昵称', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }],
  email: [{ type: 'email', message: '邮箱格式不正确', trigger: 'blur' }]
};

async function loadDeptTree() {
  const res = await userDeptTree();
  deptTreeData.value = res.data ?? [];
}

async function loadRoleOptions() {
  const res = await roleOptionselect();
  roleOptions.value = res.data ?? [];
}

function resetForm() {
  Object.assign(form, {
    userId: undefined,
    userName: '',
    nickName: '',
    deptId: undefined,
    password: '',
    phoneNumber: '',
    email: '',
    gender: '2',
    status: '0',
    roleIds: [],
    tenantId: userStore.me?.tenantId,
    remark: ''
  });
  formRef.value?.clearValidate();
}

function onAdd() {
  resetForm();
  isEdit.value = false;
  dialogTitle.value = '新增用户';
  dialogVisible.value = true;
}

async function onEdit(row: SysUser) {
  resetForm();
  isEdit.value = true;
  dialogTitle.value = '修改用户';
  const res = await getUser(row.userId!);
  Object.assign(form, res.data.user, { password: '' });
  form.roleIds = res.data.roleIds ?? [];
  dialogVisible.value = true;
}

async function onSubmit() {
  await formRef.value?.validate();
  try {
    if (isEdit.value) {
      const { password, ...rest } = form;
      void password;
      await updateUser(rest as SysUser);
    } else {
      await addUser(form);
    }
    toastOk();
    dialogVisible.value = false;
    await load();
  } catch (e) {
    toastErr(e);
  }
}

async function onDelete(row?: SysUser) {
  const ids = row ? [row.userId!] : selected.value.map((r) => r.userId!);
  if (!ids.length) return;
  if (!(await confirmDelete(`确认删除选中的 ${ids.length} 个用户？`))) return;
  await delUser(ids);
  toastOk();
  await load();
}

async function onToggleStatus(row: SysUser) {
  const next = row.status === '0' ? '1' : '0';
  await changeUserStatus(row.userId!, next);
  row.status = next;
  toastOk('状态已更新');
}

/* ---- 重置密码 ---- */
const pwdVisible = ref(false);
const pwdForm = reactive({ userId: '', userName: '', password: '' });

function onResetPwd(row: SysUser) {
  pwdForm.userId = row.userId!;
  pwdForm.userName = row.userName;
  pwdForm.password = '';
  pwdVisible.value = true;
}

async function submitPwd() {
  if (!pwdForm.password) {
    toastErr(new Error('请输入新密码'));
    return;
  }
  await resetUserPwd(pwdForm.userId, pwdForm.password);
  toastOk('密码已重置');
  pwdVisible.value = false;
}

onMounted(async () => {
  if (userStore.superAdmin) {
    try {
      const res = await fetchLoginTenants();
      tenantOptions.value = res.data ?? [];
    } catch {
      tenantOptions.value = [];
    }
  }
  await Promise.all([loadDeptTree(), loadRoleOptions()]);
  await load();
});
</script>

<template>
  <div class="admin-page">
    <el-row :gutter="12">
      <el-col :span="5">
        <el-card shadow="never">
          <template #header>
            <div class="admin-card-head">
              <span>部门树</span>
              <el-link type="primary" :disabled="!deptFilter" @click="onDeptClear">清除</el-link>
            </div>
          </template>
          <el-tree
            :data="deptTreeData"
            :props="{ label: 'label', children: 'children' }"
            node-key="id"
            default-expand-all
            highlight-current
            :expand-on-click-node="false"
            @node-click="onDeptClick"
          />
        </el-card>
      </el-col>

      <el-col :span="19">
        <el-card shadow="never" style="margin-bottom: 12px">
          <el-form class="admin-search" inline :model="query" @submit.prevent="onSearch">
            <el-form-item label="用户账号">
              <el-input v-model="query.userName" placeholder="请输入" clearable style="width: 140px" />
            </el-form-item>
            <el-form-item label="手机号">
              <el-input v-model="query.phoneNumber" placeholder="请输入" clearable style="width: 150px" />
            </el-form-item>
            <el-form-item label="状态">
              <el-select v-model="query.status" placeholder="全部" clearable style="width: 100px">
                <el-option label="正常" value="0" />
                <el-option label="停用" value="1" />
              </el-select>
            </el-form-item>
            <el-form-item label="创建时间">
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
            <el-button v-has-perm="'system:user:add'" type="primary" @click="onAdd">新增</el-button>
            <el-button
              v-has-perm="'system:user:remove'"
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
            @selection-change="(v: SysUser[]) => (selected = v)"
          >
            <el-table-column type="selection" width="46" />
            <el-table-column prop="userName" label="账号" min-width="120" />
            <el-table-column prop="nickName" label="昵称" min-width="130" />
            <el-table-column prop="phoneNumber" label="手机号" width="130" />
            <el-table-column label="状态" width="90">
              <template #default="{ row }">
                <el-switch
                  :model-value="row.status === '0'"
                  @change="onToggleStatus(row)"
                />
              </template>
            </el-table-column>
            <el-table-column prop="loginDate" label="最后登录" width="170" />
            <el-table-column prop="createTime" label="创建时间" width="170" />
            <el-table-column label="操作" width="200" fixed="right">
              <template #default="{ row }">
                <el-link v-has-perm="'system:user:edit'" type="primary" @click="onEdit(row)">修改</el-link>
                <el-link
                  v-has-perm="'system:user:resetPwd'"
                  type="warning"
                  style="margin-left: 10px"
                  @click="onResetPwd(row)"
                  >重置密码</el-link
                >
                <el-link v-has-perm="'system:user:remove'" type="danger" style="margin-left: 10px" @click="onDelete(row)"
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
      </el-col>
    </el-row>

    <!-- 用户表单 -->
    <el-dialog v-model="dialogVisible" :title="dialogTitle" width="680px" append-to-body>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="90px">
        <el-row :gutter="12">
          <el-col :span="12">
            <el-form-item label="用户账号" prop="userName">
              <el-input v-model="form.userName" :disabled="isEdit" placeholder="请输入" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="用户昵称" prop="nickName">
              <el-input v-model="form.nickName" placeholder="请输入" />
            </el-form-item>
          </el-col>
          <el-col v-if="userStore.superAdmin && tenantOptions.length" :span="12">
            <el-form-item label="所属租户">
              <el-select v-model="form.tenantId" style="width: 100%" :disabled="isEdit">
                <el-option v-for="t in tenantOptions" :key="t.id" :label="t.tenantName" :value="t.id" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col v-if="!isEdit" :span="12">
            <el-form-item label="密码" prop="password">
              <el-input v-model="form.password" type="password" show-password placeholder="请输入" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="归属部门">
              <el-tree-select
                v-model="form.deptId"
                :data="deptTreeData"
                :props="{ label: 'label', children: 'children' }"
                node-key="id"
                check-strictly
                :render-after-expand="false"
                clearable
                style="width: 100%"
              />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="手机号">
              <el-input v-model="form.phoneNumber" placeholder="请输入" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="邮箱" prop="email">
              <el-input v-model="form.email" placeholder="请输入" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="性别">
              <el-select v-model="form.gender" style="width: 100%">
                <el-option label="男" value="0" />
                <el-option label="女" value="1" />
                <el-option label="未知" value="2" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="状态">
              <el-radio-group v-model="form.status">
                <el-radio value="0">正常</el-radio>
                <el-radio value="1">停用</el-radio>
              </el-radio-group>
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="角色">
              <el-select v-model="form.roleIds" multiple placeholder="请选择角色" style="width: 100%">
                <el-option
                  v-for="r in roleOptions"
                  :key="r.roleId"
                  :label="r.roleName"
                  :value="r.roleId!"
                />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="备注">
              <el-input v-model="form.remark" type="textarea" :rows="2" />
            </el-form-item>
          </el-col>
        </el-row>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" @click="onSubmit">确定</el-button>
      </template>
    </el-dialog>

    <!-- 重置密码 -->
    <el-dialog v-model="pwdVisible" title="重置密码" width="440px" append-to-body>
      <el-form label-width="90px">
        <el-form-item label="用户账号">
          <el-input :model-value="pwdForm.userName" disabled />
        </el-form-item>
        <el-form-item label="新密码">
          <el-input v-model="pwdForm.password" type="password" show-password placeholder="请输入新密码" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="pwdVisible = false">取消</el-button>
        <el-button type="primary" @click="submitPwd">确定</el-button>
      </template>
    </el-dialog>
  </div>
</template>
