<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref } from 'vue';
import { fetchGatewaySummary, fetchMonitorMetrics, fetchTelemetryRecent } from '@/api/mag/monitor';
import { toastErr } from '@/utils/admin';

interface Metrics {
  ingestReceived?: number;
  ingestPersisted?: number;
  ingestRejected?: number;
  ingestFailed?: number;
  dbRows?: number;
  lastDevice?: string | null;
  lastType?: string | null;
  lastTs?: number;
  uptimeSec?: number;
}

interface GatewaySummary {
  onlineConnections?: number;
  totalConnections?: number;
  transferringJobs?: number;
  totalTransferJobs?: number;
  gatewayMetrics?: {
    reachable?: boolean;
    url?: string;
    code?: number;
    latestCacheWrites?: number;
    onlineDevices?: number;
    wsSubscribers?: number;
    platformForward?: { enabled?: boolean; failed?: number; sent?: number; url?: string };
  };
  recentMessages?: TelemetryItem[];
}

interface TelemetryItem {
  deviceId?: string;
  pointCode?: string;
  pointName?: string | null;
  value?: number;
  timestamp?: number;
  type?: string;
  category?: string;
}

const loading = ref(false);
const err = ref('');
const auto = ref(true);
const pushState = ref<'connecting' | 'live' | 'poll'>('connecting');

const metrics = ref<Metrics>({});
const gateway = ref<GatewaySummary>({});
const items = ref<TelemetryItem[]>([]);
const pipelineReceived = ref(0);

let timer: number | null = null;
let socket: WebSocket | null = null;
let reconnectTimer: number | null = null;

function wsUrl() {
  const proto = window.location.protocol === 'https:' ? 'wss:' : 'ws:';
  return `${proto}//${window.location.host}/ws/telemetry`;
}

function pushItems(incoming: TelemetryItem[]) {
  if (!incoming.length) return;
  items.value = [...incoming, ...items.value].slice(0, 50);
  pipelineReceived.value += incoming.length;
}

function onSocketMessage(raw: string) {
  let body: { type?: string; messages?: TelemetryItem[]; device_id?: string; data_type?: string; timestamp?: number };
  try {
    body = JSON.parse(raw);
  } catch {
    return;
  }
  if (body.type === 'device_messages' && Array.isArray(body.messages)) {
    pushItems(body.messages);
    return;
  }
  if (body.type === 'online') return;
  if (body.device_id || body.data_type) {
    pushItems([
      {
        deviceId: body.device_id,
        type: body.data_type,
        timestamp: body.timestamp
      }
    ]);
  }
}

function connectSocket() {
  if (socket) {
    socket.close();
    socket = null;
  }
  pushState.value = 'connecting';
  const ws = new WebSocket(wsUrl());
  socket = ws;
  ws.onopen = () => {
    pushState.value = 'live';
    ws.send(JSON.stringify({ type: 'subscribe', deviceIds: [], pointCodes: [] }));
  };
  ws.onmessage = (ev) => onSocketMessage(String(ev.data));
  ws.onerror = () => {
    pushState.value = 'poll';
  };
  ws.onclose = () => {
    if (socket !== ws) return;
    socket = null;
    pushState.value = 'poll';
    if (reconnectTimer !== null) window.clearTimeout(reconnectTimer);
    reconnectTimer = window.setTimeout(connectSocket, 5000);
  };
}

async function load() {
  loading.value = true;
  try {
    const jobs: Promise<unknown>[] = [fetchMonitorMetrics(), fetchGatewaySummary()];
    const pullTelemetry = pushState.value !== 'live';
    if (pullTelemetry) jobs.push(fetchTelemetryRecent({ limit: 20 }));
    const [m, g, t] = (await Promise.all(jobs)) as [
      { data?: Metrics },
      { data?: GatewaySummary },
      { data?: { items?: TelemetryItem[]; pipelineReceived?: number } } | undefined
    ];
    metrics.value = (m.data as Metrics) ?? {};
    gateway.value = (g.data as GatewaySummary) ?? {};
    if (t) {
      items.value = (t.data?.items as TelemetryItem[]) ?? [];
      pipelineReceived.value = t.data?.pipelineReceived ?? 0;
    }
    err.value = '';
  } catch (e) {
    err.value = e instanceof Error ? e.message : '加载失败';
  } finally {
    loading.value = false;
  }
}

const fwd = computed(() => gateway.value.gatewayMetrics?.platformForward ?? {});

const counters = computed(() => [
  { label: '上行接收', value: metrics.value.ingestReceived ?? 0, color: '#1677ff' },
  { label: '已入库', value: metrics.value.ingestPersisted ?? 0, color: '#52c41a' },
  { label: '已拒绝', value: metrics.value.ingestRejected ?? 0, color: '#faad14' },
  { label: '入库失败', value: metrics.value.ingestFailed ?? 0, color: '#ff4d4f' }
]);

function fmtTime(ts?: number | null) {
  if (!ts) return '—';
  const d = new Date(ts);
  const p = (n: number) => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())} ${p(d.getHours())}:${p(
    d.getMinutes()
  )}:${p(d.getSeconds())}`;
}

function fmtUptime(sec?: number) {
  if (!sec && sec !== 0) return '—';
  const h = Math.floor(sec / 3600);
  const m = Math.floor((sec % 3600) / 60);
  const s = sec % 60;
  if (h > 0) return `${h}h ${m}m ${s}s`;
  if (m > 0) return `${m}m ${s}s`;
  return `${s}s`;
}

function startTimer() {
  stopTimer();
  timer = window.setInterval(() => {
    if (auto.value) load();
  }, 5000);
}
function stopTimer() {
  if (timer !== null) {
    window.clearInterval(timer);
    timer = null;
  }
}

onMounted(() => {
  load();
  startTimer();
  connectSocket();
});
onUnmounted(() => {
  stopTimer();
  if (reconnectTimer !== null) window.clearTimeout(reconnectTimer);
  socket?.close();
  socket = null;
});
</script>

<template>
  <div class="mon-page" v-loading="loading">
    <el-alert v-if="err" type="error" :title="err" show-icon :closable="false" />

    <!-- 上行链路计数 -->
    <el-row :gutter="16">
      <el-col v-for="c in counters" :key="c.label" :xs="12" :sm="12" :lg="6">
        <div class="cnt" :style="{ '--c': c.color }">
          <div class="cnt-label">{{ c.label }}</div>
          <div class="cnt-value">{{ c.value }}</div>
        </div>
      </el-col>
    </el-row>

    <el-row :gutter="16">
      <!-- 入库概览 -->
      <el-col :xs="24" :lg="12">
        <el-card shadow="never">
          <template #header>
            <div class="card-head">入库概览 /mag/monitor/metrics</div>
          </template>
          <el-descriptions :column="2" border>
            <el-descriptions-item label="遥测行数">{{ metrics.dbRows ?? '—' }}</el-descriptions-item>
            <el-descriptions-item label="运行时长">{{ fmtUptime(metrics.uptimeSec) }}</el-descriptions-item>
            <el-descriptions-item label="末端设备">{{ metrics.lastDevice || '—' }}</el-descriptions-item>
            <el-descriptions-item label="末端类型">{{ metrics.lastType || '—' }}</el-descriptions-item>
            <el-descriptions-item label="最后上报" :span="2">{{ fmtTime(metrics.lastTs) }}</el-descriptions-item>
          </el-descriptions>
        </el-card>
      </el-col>

      <!-- 网关摘要 -->
      <el-col :xs="24" :lg="12">
        <el-card shadow="never">
          <template #header>
            <div class="card-head">
              <span>网关摘要 /mag/gateway/live/summary</span>
              <el-tag size="small" :type="gateway.gatewayMetrics?.reachable ? 'success' : 'danger'">
                {{ gateway.gatewayMetrics?.reachable ? '网关可达' : '网关不可达' }}
              </el-tag>
            </div>
          </template>
          <el-descriptions :column="2" border>
            <el-descriptions-item label="在线连接">
              {{ gateway.onlineConnections ?? 0 }} / {{ gateway.totalConnections ?? 0 }}
            </el-descriptions-item>
            <el-descriptions-item label="传输作业">
              {{ gateway.transferringJobs ?? 0 }} / {{ gateway.totalTransferJobs ?? 0 }}
            </el-descriptions-item>
            <el-descriptions-item label="在线设备">{{ gateway.gatewayMetrics?.onlineDevices ?? 0 }}</el-descriptions-item>
            <el-descriptions-item label="WS 订阅">{{ gateway.gatewayMetrics?.wsSubscribers ?? 0 }}</el-descriptions-item>
            <el-descriptions-item label="平台转发">
              <el-tag size="small" :type="fwd.enabled ? 'success' : 'info'">
                {{ fwd.enabled ? '已开启' : '已关闭' }}
              </el-tag>
              <span class="fwd">发送 {{ fwd.sent ?? 0 }} · 失败 {{ fwd.failed ?? 0 }}</span>
            </el-descriptions-item>
            <el-descriptions-item label="缓存写入">{{ gateway.gatewayMetrics?.latestCacheWrites ?? 0 }}</el-descriptions-item>
          </el-descriptions>
        </el-card>
      </el-col>
    </el-row>

    <!-- 最近遥测 -->
    <el-card shadow="never">
      <template #header>
        <div class="card-head">
          <span>最近遥测（pipelineReceived={{ pipelineReceived }}）</span>
          <div class="tools">
            <el-tag size="small" :type="pushState === 'live' ? 'success' : pushState === 'poll' ? 'warning' : 'info'">
              {{ pushState === 'live' ? '网关推送' : pushState === 'poll' ? '轮询兜底' : '连接网关' }}
            </el-tag>
            <el-switch v-model="auto" active-text="自动刷新指标" inline-prompt />
            <el-button size="small" @click="load">立即刷新</el-button>
          </div>
        </div>
      </template>
      <el-table :data="items" stripe max-height="360">
        <el-table-column prop="deviceId" label="设备" width="150">
          <template #default="{ row }">{{ row.deviceId || '—' }}</template>
        </el-table-column>
        <el-table-column prop="pointCode" label="测点编码" width="150" />
        <el-table-column prop="pointName" label="测点名" width="150">
          <template #default="{ row }">{{ row.pointName || '—' }}</template>
        </el-table-column>
        <el-table-column prop="value" label="数值" width="130">
          <template #default="{ row }">
            <b>{{ row.value ?? '—' }}</b>
          </template>
        </el-table-column>
        <el-table-column prop="type" label="类型" width="120">
          <template #default="{ row }">
            <el-tag size="small" effect="plain">{{ row.type || '—' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="category" label="分类" width="120">
          <template #default="{ row }">{{ row.category || '—' }}</template>
        </el-table-column>
        <el-table-column label="时间" min-width="170">
          <template #default="{ row }">{{ fmtTime(row.timestamp) }}</template>
        </el-table-column>
        <template #empty>暂无遥测数据（等待设备上报）</template>
      </el-table>
    </el-card>

    <!-- 网关实时消息 -->
    <el-card shadow="never">
      <template #header>
        <div class="card-head">网关实时消息（recentMessages）</div>
      </template>
      <el-table :data="gateway.recentMessages || []" stripe max-height="300">
        <el-table-column prop="deviceId" label="设备" width="150">
          <template #default="{ row }">{{ row.deviceId || '—' }}</template>
        </el-table-column>
        <el-table-column prop="pointCode" label="测点编码" width="150" />
        <el-table-column prop="pointName" label="测点名" width="150">
          <template #default="{ row }">{{ row.pointName || '—' }}</template>
        </el-table-column>
        <el-table-column prop="value" label="数值" width="130">
          <template #default="{ row }">{{ row.value ?? '—' }}</template>
        </el-table-column>
        <el-table-column prop="category" label="分类" width="120">
          <template #default="{ row }">{{ row.category || '—' }}</template>
        </el-table-column>
        <el-table-column label="时间" min-width="170">
          <template #default="{ row }">{{ fmtTime(row.timestamp) }}</template>
        </el-table-column>
        <template #empty>暂无网关消息</template>
      </el-table>
    </el-card>
  </div>
</template>

<style scoped>
.mon-page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}
.cnt {
  background: var(--hud-panel, #0c1018);
  border: 1px solid var(--hud-border, #1e3a5f);
  border-radius: var(--el-border-radius-base, 0);
  padding: 16px 18px;
  margin-bottom: 16px;
}
.cnt-label {
  font-size: 12px;
  color: var(--hud-muted, #6b8299);
}
.cnt-value {
  margin-top: 8px;
  font-size: 26px;
  font-weight: 700;
  color: var(--c);
  line-height: 1;
}
.card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-weight: 600;
}
.tools {
  display: flex;
  align-items: center;
  gap: 12px;
  font-weight: 400;
}
.fwd {
  margin-left: 8px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
</style>
