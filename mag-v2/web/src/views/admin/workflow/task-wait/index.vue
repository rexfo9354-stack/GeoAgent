<script setup lang="ts">
import { onMounted, ref } from 'vue';
import {
  backProcess,
  completeTask,
  getBackTaskNode,
  pageTaskWait,
  type BackNode,
  type FlowTaskRow
} from '@/api/workflow/task';
import { usePagedList } from '@/composables/usePagedList';
import { toastErr, toastOk } from '@/utils/admin';

const { loading, rows, total, query, load, search } = usePagedList<FlowTaskRow>(pageTaskWait, {});

const dialog = ref(false);
const acting = ref(false);
const current = ref<FlowTaskRow | null>(null);
const message = ref('');
const backNodes = ref<BackNode[]>([]);
const backNode = ref('');

function flowTitle(row: FlowTaskRow) {
  return String(row.flowName || row.definitionName || '—');
}

async function openHandle(row: FlowTaskRow) {
  current.value = row;
  message.value = '';
  backNodes.value = [];
  backNode.value = '';
  dialog.value = true;
  const nodeCode = String(row.nodeCode || '');
  if (!row.id || !nodeCode) return;
  try {
    const res = await getBackTaskNode(row.id as string | number, nodeCode);
    backNodes.value = res.data ?? [];
    backNode.value = backNodes.value.find((n) => n.nodeCode)?.nodeCode || '';
  } catch {
    backNodes.value = [];
  }
}

async function pass() {
  if (!current.value?.id) return;
  acting.value = true;
  try {
    await completeTask({ taskId: current.value.id as string | number, message: message.value });
    toastOk('已通过');
    dialog.value = false;
    await load();
  } catch (e) {
    toastErr(e, '办理失败');
  } finally {
    acting.value = false;
  }
}

async function reject() {
  if (!current.value?.id || !backNode.value) return;
  if (!message.value.trim()) {
    toastErr(new Error('驳回必须填写意见'));
    return;
  }
  acting.value = true;
  try {
    await backProcess({
      taskId: current.value.id as string | number,
      nodeCode: backNode.value,
      message: message.value.trim()
    });
    toastOk('已驳回');
    dialog.value = false;
    await load();
  } catch (e) {
    toastErr(e, '驳回失败');
  } finally {
    acting.value = false;
  }
}

onMounted(load);
</script>

<template>
  <div class="admin-page">
    <el-card shadow="never">
      <template #header>
        <div class="card-head">
          <span>待办任务</span>
          <el-button :loading="loading" @click="search">刷新</el-button>
        </div>
      </template>
      <el-table v-loading="loading" :data="rows" border>
        <el-table-column label="流程名称" min-width="140">
          <template #default="{ row }">{{ flowTitle(row) }}</template>
        </el-table-column>
        <el-table-column prop="nodeName" label="当前节点" width="140" />
        <el-table-column prop="flowStatus" label="状态" width="100" />
        <el-table-column prop="businessId" label="业务ID" width="120" />
        <el-table-column prop="createTime" label="创建时间" width="170" />
        <el-table-column label="操作" width="100" fixed="right">
          <template #default="{ row }">
            <el-button v-has-perm="'workflow:task:edit'" link type="primary" @click="openHandle(row)">办理</el-button>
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

    <el-dialog v-model="dialog" title="办理任务" width="480px" destroy-on-close>
      <p v-if="current" class="hint">{{ flowTitle(current) }} · {{ current.nodeName || '当前节点' }}</p>
      <el-input v-model="message" type="textarea" :rows="4" placeholder="办理意见" />
      <template #footer>
        <el-button @click="dialog = false">取消</el-button>
        <el-button
          type="danger"
          :loading="acting"
          :disabled="!backNode"
          @click="reject"
        >
          驳回
        </el-button>
        <el-button type="primary" :loading="acting" @click="pass">通过</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.card-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
}
.pager {
  margin-top: 12px;
  justify-content: flex-end;
}
.hint {
  margin: 0 0 12px;
  color: var(--el-text-color-secondary);
}
</style>
