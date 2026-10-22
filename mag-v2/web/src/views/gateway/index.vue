<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue';
import { ElMessage, ElMessageBox } from 'element-plus';
import PageHead from '@/components/PageHead.vue';
import { usePagedList } from '@/composables/usePagedList';
import { useTelemetrySocket, useThrottledReload } from '@/composables/useTelemetrySocket';
import {
  listGwConnections,
  addGwConnection,
  updateGwConnection,
  delGwConnection,
  fetchGatewayLiveSummary,
  listTransfers,
  delTransfer
} from '@/api/mag/gw';
import type { MagGwConnection, MagTransfer } from '@/api/mag/types';
import { GW_STATUS, TRANSFER_STATUS, dictOf, textOf } from '@/config/biz-dict';

const { loading, rows, total, query, load, search, reset } = usePagedList<MagGwConnection>(listGwConnections, {
  deviceId: undefined,
  status: undefined,
  proto: undefined,
  orderByColumn: 'id',
  isAsc: 'desc'
});

/* 传输作业 */
const trLoading = ref(false);
const transfers = ref<MagTransfer[]>([]);

/* 实时摘要 */
const live = ref<Record<string, unknown> | null>(null);

const stats = computed(() => {
  let online = 0;
  let busy = 0;
  for (const r of rows.value) {
    if (r.status === 'ONLINE') online += 1;
    else if (r.status === 'BUSY') busy += 1;
  }
  return [
    { label: '连接总数', value: total.value },
    { label: '本页在线', value: online, tone: 'ok' as const },
    { label: '本页繁忙', value: busy, tone: 'warn' as const },
    { label: '传输作业', value: transfers.value.length }
  ];
});

function rateText(bps?: number | null) {
  if (bps == null) return '—';
  if (bps >= 1048576) return (bps / 1048576).toFixed(2) + ' MB/s';
  if (bps >= 1024) return (bps / 1024).toFixed(1) + ' KB/s';
  return bps + ' B/s';
}
function bytesText(b?: number | null) {
  if (b == null) return '—';
  if (b >= 1073741824) return (b / 1073741824).toFixed(2) + ' GB';
  if (b >= 1048576) return (b / 1048576).toFixed(1) + ' MB';
  if (b >= 1024) return (b / 1024).toFixed(1) + ' KB';
  return b + ' B';
}

async function loadAux() {
  trLoading.value = true;
  try {
    const [tr, lv] = await Promise.all([
      listTransfers({ pageNum: 1, pageSize: 20 }),
      fetchGatewayLiveSummary().catch(() => null)
    ]);
    transfers.value = tr.data?.rows ?? [];
    live.value = (lv?.data as Record<string, unknown>) ?? null;
  } catch {
    transfers.value = [];
  } finally {
    trLoading.value = false;
  }
}

/* WS 驱动的实时刷新（P2-2）：网关 WS 推送任何遥测帧时，节流刷新列表与实时摘要 */
const { pushState } = useTelemetrySocket(() => throttledAuxReload());

async function loadAll() {
  await Promise.all([load(), loadAux()]);
}
const throttledAuxReload = useThrottledReload(loadAll, 3000);

/* 新增 / 编辑连接 */
const formVisible = ref(false);
const formMode = ref<'add' | 'edit'>('add');
const formRef = ref();
const form = reactive<Partial<MagGwConnection>>({
  deviceId: undefined,
  proto: 'MQTT/TLS',
  sessionId: '',
  serverHost: '10.0.1.10:1883',
  status: 'ONLINE'
});
const rules = { deviceId: [{ required: true, message: '请输入设备ID', trigger: 'blur' }] };

function openAdd() {
  formMode.value = 'add';
  Object.assign(form, {
    id: undefined,
    deviceId: undefined,
    proto: 'MQTT/TLS',
    sessionId: '',
    serverHost: '10.0.1.10:1883',
    status: 'ONLINE'
  });
  formVisible.value = true;
}
function openEdit(row: MagGwConnection) {
  formMode.value = 'edit';
  Object.assign(form, {
    id: row.id,
    deviceId: row.deviceId,
    proto: row.proto,
    sessionId: row.sessionId,
    serverHost: row.serverHost,
    status: row.status
  });
  formVisible.value = true;
}
async function submitForm() {
  const ok = await formRef.value?.validate().catch(() => false);
  if (!ok) return;
  try {
    if (formMode.value === 'add') {
      await addGwConnection({ ...form });
      ElMessage.success('连接已创建');
    } else {
      await updateGwConnection({ ...form });
      ElMessage.success('连接已更新');
    }
    formVisible.value = false;
    await load();
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '保存失败');
  }
}

async function removeConn(row: MagGwConnection) {
  try {
    await ElMessageBox.confirm(`确定删除会话 ${row.sessionId}？`, '删除确认', { type: 'warning' });
  } catch {
    return;
  }
  try {
    await delGwConnection(row.id);
    ElMessage.success('已删除');
    await load();
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '删除失败');
  }
}

async function removeTransfer(row: MagTransfer) {
  try {
    await ElMessageBox.confirm(`确定删除传输作业「${row.jobCode}」？`, '删除确认', { type: 'warning' });
  } catch {
    return;
  }
  try {
    await delTransfer(row.id);
    ElMessage.success('已删除');
    await loadAux();
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '删除失败');
  }
}

/* 连接详情 */
const detail = ref<MagGwConnection | null>(null);
const drawer = ref(false);
function openDetail(row: MagGwConnection) {
  detail.value = row;
  drawer.value = true;
}

onMounted(() => {
  load();
  loadAux();
});
</script>

<template>
  <div class="admin-page">
    <PageHead :stats="stats">
      <template #actions>
        <el-tag size="small" :type="pushState === 'live' ? 'success' : pushState === 'poll' ? 'info' : 'warning'" style="margin-right: 8px">
          {{ pushState === 'live' ? 'WS 推送' : pushState === 'poll' ? 'WS 离线' : 'WS 连接中' }}
        </el-tag>
        <el-button :loading="loading || trLoading" @click="() => { load(); loadAux(); }">刷新</el-button>
        <el-button type="primary" @click="openAdd">新建会话</el-button>
      </template>
    </PageHead>

    <!-- 实时摘要 -->
    <el-card v-if="live" shadow="never" class="live-card">
      <div class="live-row">
        <div class="live-title">网关实时摘要</div>
        <div class="live-items">
          <div v-for="(v, k) in live" :key="k" class="live-item">
            <span class="li-k">{{ k }}</span>
            <span class="li-v">{{ typeof v === 'object' ? JSON.stringify(v) : String(v) }}</span>
          </div>
        </div>
      </div>
    </el-card>

    <!-- 连接列表 -->
    <el-card shadow="never">
      <template #header>
        <div class="admin-card-head">
          <span>设备链路会话</span>
          <span class="summary">共 <b>{{ total }}</b> 条</span>
        </div>
      </template>

      <el-form class="admin-search" inline @submit.prevent>
        <el-form-item label="设备ID">
          <el-input v-model="query.deviceId" clearable placeholder="如 501" style="width: 130px" @keyup.enter="search" />
        </el-form-item>
        <el-form-item label="协议">
          <el-select v-model="query.proto" clearable placeholder="全部" style="width: 140px">
            <el-option label="MQTT/TLS" value="MQTT/TLS" />
            <el-option label="gRPC" value="gRPC" />
            <el-option label="WebSocket" value="WS" />
          </el-select>
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="query.status" clearable placeholder="全部" style="width: 120px">
            <el-option v-for="(v, k) in GW_STATUS" :key="k" :label="v.label" :value="k" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="search">搜索</el-button>
          <el-button @click="reset">重置</el-button>
        </el-form-item>
      </el-form>

      <el-table v-loading="loading" :data="rows" stripe>
        <el-table-column prop="id" label="ID" width="72" />
        <el-table-column prop="deviceId" label="设备" width="80" />
        <el-table-column prop="sessionId" label="会话" width="110" />
        <el-table-column prop="proto" label="协议" width="110" />
        <el-table-column prop="serverHost" label="网关地址" min-width="150" />
        <el-table-column label="上行速率" width="120">
          <template #default="{ row }">{{ rateText(row.rateBps) }}</template>
        </el-table-column>
        <el-table-column label="缓存占用" width="110">
          <template #default="{ row }">{{ bytesText(row.cacheBytes) }}</template>
        </el-table-column>
        <el-table-column label="状态" width="96">
          <template #default="{ row }">
            <el-tag size="small" :type="dictOf(GW_STATUS, row.status).tag" effect="light">
              {{ dictOf(GW_STATUS, row.status).label }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="lastHeartbeat" label="最近心跳" min-width="160">
          <template #default="{ row }">{{ row.lastHeartbeat || '—' }}</template>
        </el-table-column>
        <el-table-column label="操作" width="150" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openDetail(row)">详情</el-button>
            <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button link type="danger" @click="removeConn(row)">删除</el-button>
          </template>
        </el-table-column>
        <template #empty>暂无网关连接</template>
      </el-table>

      <div class="admin-pager">
        <el-pagination
          v-model:current-page="query.pageNum"
          v-model:page-size="query.pageSize"
          :total="total"
          :page-sizes="[10, 20, 50]"
          layout="total, sizes, prev, pager, next"
          @current-change="load"
          @size-change="search"
        />
      </div>
    </el-card>

    <!-- 传输作业 -->
    <el-card shadow="never">
      <template #header>
        <div class="admin-card-head">
          <span>文件传输作业</span>
          <span class="summary">共 <b>{{ transfers.length }}</b> 项</span>
        </div>
      </template>
      <el-table v-loading="trLoading" :data="transfers" stripe size="small">
        <el-table-column prop="id" label="ID" width="72" />
        <el-table-column prop="jobCode" label="作业编码" min-width="150" />
        <el-table-column prop="transferType" label="类型" width="110">
          <template #default="{ row }">{{ row.transferType || '—' }}</template>
        </el-table-column>
        <el-table-column label="进度" width="180">
          <template #default="{ row }">
            <div class="prog-cell">
              <el-progress
                :percentage="Math.max(0, Math.min(100, Number(row.progress ?? 0)))"
                :stroke-width="8"
                :show-text="false"
                style="flex: 1"
              />
              <span class="prog-txt">{{ row.doneChunks ?? 0 }}/{{ row.totalChunks ?? 0 }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="数据量" width="150">
          <template #default="{ row }">{{ bytesText(row.doneBytes) }} / {{ bytesText(row.totalBytes) }}</template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag size="small" :type="dictOf(TRANSFER_STATUS, row.status).tag" effect="light">
              {{ dictOf(TRANSFER_STATUS, row.status).label }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="80" fixed="right">
          <template #default="{ row }">
            <el-button link type="danger" @click="removeTransfer(row)">删除</el-button>
          </template>
        </el-table-column>
        <template #empty>暂无传输作业</template>
      </el-table>
    </el-card>

    <!-- 新增/编辑 -->
    <el-dialog v-model="formVisible" :title="formMode === 'add' ? '新建网关会话' : '编辑网关会话'" width="500px">
      <el-form ref="formRef" :model="form" :rules="rules" label-width="96px">
        <el-form-item label="设备ID" prop="deviceId">
          <el-input-number v-model="form.deviceId" :min="1" style="width: 100%" />
        </el-form-item>
        <el-form-item label="协议">
          <el-select v-model="form.proto" style="width: 100%">
            <el-option label="MQTT/TLS" value="MQTT/TLS" />
            <el-option label="gRPC" value="gRPC" />
            <el-option label="WebSocket" value="WS" />
          </el-select>
        </el-form-item>
        <el-form-item label="会话ID">
          <el-input v-model="form.sessionId" placeholder="如 S-8821" />
        </el-form-item>
        <el-form-item label="网关地址">
          <el-input v-model="form.serverHost" placeholder="如 10.0.1.10:1883" />
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="form.status" style="width: 100%">
            <el-option v-for="(v, k) in GW_STATUS" :key="k" :label="v.label" :value="k" />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="formVisible = false">取消</el-button>
        <el-button type="primary" @click="submitForm">保存</el-button>
      </template>
    </el-dialog>

    <el-drawer v-model="drawer" title="会话详情" size="440px">
      <el-descriptions v-if="detail" :column="1" border>
        <el-descriptions-item label="ID">{{ detail.id }}</el-descriptions-item>
        <el-descriptions-item label="设备ID">{{ detail.deviceId ?? '—' }}</el-descriptions-item>
        <el-descriptions-item label="会话ID">{{ detail.sessionId || '—' }}</el-descriptions-item>
        <el-descriptions-item label="协议">{{ detail.proto || '—' }}</el-descriptions-item>
        <el-descriptions-item label="网关地址">{{ detail.serverHost || '—' }}</el-descriptions-item>
        <el-descriptions-item label="上行速率">{{ rateText(detail.rateBps) }}</el-descriptions-item>
        <el-descriptions-item label="缓存占用">{{ bytesText(detail.cacheBytes) }}</el-descriptions-item>
        <el-descriptions-item label="状态">
          <el-tag size="small" :type="dictOf(GW_STATUS, detail.status).tag">
            {{ dictOf(GW_STATUS, detail.status).label }}
          </el-tag>
        </el-descriptions-item>
        <el-descriptions-item label="建立时间">{{ detail.connectedAt || '—' }}</el-descriptions-item>
        <el-descriptions-item label="最近心跳">{{ detail.lastHeartbeat || '—' }}</el-descriptions-item>
      </el-descriptions>
    </el-drawer>
  </div>
</template>

<style scoped>
.live-card {
  margin-bottom: 12px;
}
.live-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--el-text-color-regular);
  margin-bottom: 8px;
}
.live-items {
  display: flex;
  flex-wrap: wrap;
  gap: 10px 20px;
}
.live-item {
  display: flex;
  gap: 8px;
  font-size: 12px;
  align-items: center;
}
.li-k {
  color: var(--hud-muted);
}
.li-v {
  color: var(--hud-text);
  font-family: ui-monospace, monospace;
  max-width: 320px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.prog-cell {
  display: flex;
  align-items: center;
  gap: 8px;
}
.prog-txt {
  font-size: 12px;
  color: var(--el-text-color-secondary);
  white-space: nowrap;
}
.summary {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
.summary b {
  color: var(--hud-accent);
}
</style>
