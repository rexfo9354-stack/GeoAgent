<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { ElMessage } from 'element-plus';
import PageHead from '@/components/PageHead.vue';
import { fetchOpsBootstrap, fetchInfraStatus, syncGeoserver, fetchPostgisSyncStatus } from '@/api/mag/ops';
import { SERVICE_STATUS, PROBE_STATUS, dictOf } from '@/config/biz-dict';

interface OpsService {
  id: number;
  service_name?: string;
  version?: string;
  port?: number | null;
  replicas?: number | null;
  ready_replicas?: number | null;
  status?: string;
  cpu_pct?: string | number | null;
  mem_pct?: string | number | null;
  updated_at?: string;
}

interface OpsMetric {
  id: number;
  name?: string;
  metric_type?: string;
  value?: string | number;
  unit?: string;
  ts?: string;
}

interface Probe {
  name?: string;
  type?: string;
  host?: string;
  status?: string;
  records?: unknown;
}

const loading = ref(false);
const syncing = ref(false);
const services = ref<OpsService[]>([]);
const metrics = ref<OpsMetric[]>([]);
const probes = ref<Probe[]>([]);
const postgisSync = ref<Record<string, unknown>>({});

const stats = computed(() => {
  let healthy = 0;
  let degraded = 0;
  for (const s of services.value) {
    if (s.status === 'healthy') healthy += 1;
    else if (s.status === 'degraded' || s.status === 'down') degraded += 1;
  }
  return [
    { label: '服务总数', value: services.value.length },
    { label: '健康', value: healthy, tone: 'ok' as const },
    { label: '异常', value: degraded, tone: degraded ? ('bad' as const) : ('default' as const) },
    { label: '数据源在线', value: probes.value.filter((p) => p.status === 'online').length }
  ];
});

function pct(v?: string | number | null) {
  if (v == null || v === '') return 0;
  const n = Number(v);
  return Number.isNaN(n) ? 0 : Math.max(0, Math.min(100, n));
}
function barColor(v: number) {
  if (v >= 85) return '#ff4d4f';
  if (v >= 65) return '#faad14';
  return '#52c41a';
}
function recordsText(r: unknown) {
  if (r == null) return '—';
  if (typeof r === 'string') return r;
  return JSON.stringify(r);
}

async function load() {
  loading.value = true;
  try {
    const [ops, infra, pgSync] = await Promise.all([
      fetchOpsBootstrap(),
      fetchInfraStatus().catch(() => null),
      fetchPostgisSyncStatus().catch(() => null)
    ]);
    postgisSync.value = (pgSync?.data ?? {}) as Record<string, unknown>;
    const d = (ops.data ?? {}) as { services?: OpsService[]; metrics?: OpsMetric[] };
    services.value = d.services ?? [];
    metrics.value = d.metrics ?? [];
    probes.value = ((infra?.data as { datasources?: Probe[] })?.datasources ?? []) as Probe[];
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '加载失败');
  } finally {
    loading.value = false;
  }
}

async function doSync() {
  syncing.value = true;
  try {
    await syncGeoserver();
    ElMessage.success('GeoServer 图层同步已触发');
    syncDialog.value = false;
    await load();
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '同步失败');
  } finally {
    syncing.value = false;
  }
}

/** 同步确认弹窗 */
const syncDialog = ref(false);
const geoserverLayers = computed(() =>
  probes.value.filter((p) => /geo|postgis|空间|图层/i.test(`${p.name ?? ''}${p.type ?? ''}`))
);

onMounted(load);
</script>

<template>
  <div class="admin-page">
    <PageHead :stats="stats">
      <template #actions>
        <el-button type="primary" :loading="syncing" @click="syncDialog = true">同步 GeoServer 图层</el-button>
        <el-button :loading="loading" @click="load">刷新</el-button>
      </template>
    </PageHead>

    <el-alert
      v-if="postgisSync.status === 'error'"
      type="error"
      show-icon
      :closable="false"
      class="sync-alert"
      :title="'PostGIS 最近同步失败：' + (postgisSync.message || '未知错误')"
    />
    <el-alert
      v-else-if="postgisSync.status === 'never'"
      type="warning"
      show-icon
      :closable="false"
      class="sync-alert"
      title="尚未执行 MySQL→PostGIS 同步，可在上方触发 GeoServer 图层同步。"
    />

    <!-- 指标卡 -->
    <div v-if="metrics.length" class="metric-strip">
      <div v-for="m in metrics" :key="m.id" class="metric-card">
        <div class="mc-name">{{ m.name }}</div>
        <div class="mc-value">{{ m.value }}<em>{{ m.unit }}</em></div>
        <div class="mc-type">{{ m.metric_type }} · {{ m.ts }}</div>
      </div>
    </div>

    <!-- 服务健康 -->
    <el-card shadow="never">
      <template #header>
        <div class="admin-card-head">
          <span>服务健康</span>
          <span class="summary">共 <b>{{ services.length }}</b> 个服务</span>
        </div>
      </template>
      <el-table v-loading="loading" :data="services" stripe>
        <el-table-column prop="id" label="ID" width="66" />
        <el-table-column prop="service_name" label="服务名" min-width="170">
          <template #default="{ row }"><span class="mono">{{ row.service_name }}</span></template>
        </el-table-column>
        <el-table-column prop="version" label="版本" width="100">
          <template #default="{ row }">{{ row.version || '—' }}</template>
        </el-table-column>
        <el-table-column prop="port" label="端口" width="80">
          <template #default="{ row }">{{ row.port ?? '—' }}</template>
        </el-table-column>
        <el-table-column label="副本" width="100">
          <template #default="{ row }">
            <span :class="{ bad: (row.ready_replicas ?? 0) < (row.replicas ?? 0) }">
              {{ row.ready_replicas ?? 0 }}/{{ row.replicas ?? 0 }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="CPU" width="160">
          <template #default="{ row }">
            <div class="res-cell">
              <el-progress :percentage="pct(row.cpu_pct)" :stroke-width="7" :color="barColor(pct(row.cpu_pct))" :show-text="false" style="flex:1" />
              <span class="res-txt">{{ pct(row.cpu_pct).toFixed(1) }}%</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="内存" width="160">
          <template #default="{ row }">
            <div class="res-cell">
              <el-progress :percentage="pct(row.mem_pct)" :stroke-width="7" :color="barColor(pct(row.mem_pct))" :show-text="false" style="flex:1" />
              <span class="res-txt">{{ pct(row.mem_pct).toFixed(1) }}%</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag size="small" :type="dictOf(SERVICE_STATUS, row.status).tag" effect="light">
              {{ dictOf(SERVICE_STATUS, row.status).label }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="updated_at" label="更新时间" min-width="160">
          <template #default="{ row }">{{ row.updated_at || '—' }}</template>
        </el-table-column>
        <template #empty>暂无服务数据</template>
      </el-table>
    </el-card>

    <!-- 数据源 -->
    <el-card shadow="never" style="margin-top: 12px">
      <template #header>
        <div class="admin-card-head"><span>基础设施数据源</span></div>
      </template>
      <div class="probe-grid">
        <div v-for="(p, i) in probes" :key="i" class="probe-card" :class="`p-${p.status}`">
          <div class="pc-head">
            <span class="pc-name">{{ p.name }}</span>
            <el-tag size="small" :type="dictOf(PROBE_STATUS, p.status).tag" effect="light">
              {{ dictOf(PROBE_STATUS, p.status).label }}
            </el-tag>
          </div>
          <div class="pc-host">{{ p.host }}</div>
          <div class="pc-records">{{ recordsText(p.records) }}</div>
        </div>
        <div v-if="!probes.length" class="probe-empty">暂无数据源</div>
      </div>
    </el-card>

    <!-- GeoServer 同步确认 -->
    <el-dialog v-model="syncDialog" title="同步 GeoServer 图层" width="480px">
      <p class="sync-tip">将向 GeoServer 推送最新空间图层与样式，过程不会中断在线服务。</p>
      <el-descriptions v-if="geoserverLayers.length" :column="1" border size="small">
        <el-descriptions-item v-for="(p, i) in geoserverLayers" :key="i" :label="p.name || '数据源'">
          {{ p.host || '—' }}
        </el-descriptions-item>
      </el-descriptions>
      <el-alert
        v-else
        type="info"
        :closable="false"
        show-icon
        title="未检测到空间数据源探针，将按默认图层清单同步。"
      />
      <template #footer>
        <el-button @click="syncDialog = false">取消</el-button>
        <el-button type="primary" :loading="syncing" @click="doSync">确认同步</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.sync-tip {
  margin: 0 0 12px;
  font-size: 13px;
  color: var(--el-text-color-secondary);
  line-height: 1.6;
}
.metric-strip {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(200px, 1fr));
  gap: 12px;
  margin-bottom: 12px;}
.metric-card {
  border: 1px solid var(--hud-border);
  border-radius: 8px;
  padding: 12px 14px;
  background: var(--hud-panel2);
}
.mc-name {
  font-size: 12px;
  color: var(--hud-muted);
}
.mc-value {
  font-size: 22px;
  font-weight: 700;
  color: var(--hud-text);
  margin: 4px 0;
}
.mc-value em {
  font-size: 12px;
  font-weight: 400;
  font-style: normal;
  color: var(--hud-muted);
  margin-left: 3px;
}
.mc-type {
  font-size: 11px;
  color: var(--hud-muted);
}
.mono {
  font-family: ui-monospace, monospace;
  font-weight: 500;
}
.res-cell {
  display: flex;
  align-items: center;
  gap: 8px;
}
.res-txt {
  font-size: 11px;
  color: var(--el-text-color-regular);
  width: 42px;
  text-align: right;
}
.bad {
  color: var(--hud-red);
  font-weight: 600;
}
.probe-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(260px, 1fr));
  gap: 12px;
}
.probe-card {
  border: 1px solid var(--hud-border, #1e3a5f);
  border-radius: var(--el-border-radius-base, 0);
  padding: 12px 14px;
  background: var(--hud-panel2, #111820);
}
.probe-card.p-offline {
  border-color: var(--el-border-color-light, #16304f);
  background: var(--hud-panel, #0c1018);
}
.probe-card.p-error {
  border-color: var(--hud-red, #ff5252);
  background: rgba(255, 82, 82, 0.08);
}
.pc-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
}
.pc-name {
  font-weight: 600;
  font-size: 13px;
  color: var(--hud-text);
}
.pc-host {
  font-size: 11px;
  color: var(--hud-muted);
  font-family: ui-monospace, monospace;
  margin: 6px 0;
  word-break: break-all;
}
.pc-records {
  font-size: 12px;
  color: var(--el-text-color-secondary);
  max-height: 60px;
  overflow: auto;
}
.probe-empty {
  color: var(--hud-muted);
  font-size: 13px;
  padding: 20px 0;
  text-align: center;
}
.summary {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
.summary b {
  color: var(--hud-accent);
}
</style>
