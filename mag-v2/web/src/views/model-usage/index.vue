<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { useRoute } from 'vue-router';
import { modelUsage, modelUsageBreakdown, modelUsageTimeseries } from '@/api/mag/model';
import type {
  UsageBreakdownItem, UsageOverview, UsagePoint, UsageTimeseries
} from '@/api/mag/model';
import { toastErr } from '@/utils/admin';
import { useAgentLineage } from '@/composables/useAgentLineage';

const route = useRoute();
const lineage = useAgentLineage();
const filterCaller = ref('');
const filterModel = ref('');

/** 时间范围：1 / 24 / 168 / 720 小时 */
const RANGES = [
  { label: '近 1 小时', hours: 1, bucket: 'hour' as const },
  { label: '近 24 小时', hours: 24, bucket: 'hour' as const },
  { label: '近 7 天', hours: 168, bucket: 'day' as const },
  { label: '近 30 天', hours: 720, bucket: 'day' as const }
];

const rangeIdx = ref(1);
const dim = ref<'model' | 'caller' | 'provider'>('model');

const loading = ref(false);
const overview = ref<UsageOverview | null>(null);
const trend = ref<UsageTimeseries | null>(null);
const breakdown = ref<{ dim: string; hours: number; items: UsageBreakdownItem[] } | null>(null);

const current = computed(() => RANGES[rangeIdx.value]);

// ---------- 趋势柱状 ----------

const points = computed<UsagePoint[]>(() => trend.value?.points || []);
const maxTokens = computed(() => Math.max(1, ...points.value.map((p) => p.totalTokens)));

const windowCalls = computed(() => points.value.reduce((s, p) => s + p.calls, 0));
const windowTokens = computed(() => points.value.reduce((s, p) => s + p.totalTokens, 0));

const avgTokensPerCall = computed(() => {
  const c = windowCalls.value;
  return c ? Math.round(windowTokens.value / c) : 0;
});

const filteredBreakdown = computed(() => {
  let items = breakdown.value?.items || [];
  const c = filterCaller.value.trim().toLowerCase();
  const m = filterModel.value.trim().toLowerCase();
  if (dim.value === 'caller' && c) items = items.filter((i) => (i.name || '').toLowerCase().includes(c));
  if (dim.value === 'model' && m) items = items.filter((i) => (i.name || '').toLowerCase().includes(m));
  return items;
});

const topItem = computed(() => filteredBreakdown.value?.[0]?.name || '—');

const dimLabel = computed(() =>
  dim.value === 'model' ? '模型' : dim.value === 'caller' ? '调用方' : 'Provider'
);

function barHeight(p: UsagePoint) {
  const ratio = p.totalTokens / maxTokens.value;
  return `${Math.max(p.totalTokens ? 3 : 0, Math.round(ratio * 100))}%`;
}

function barTitle(p: UsagePoint) {
  return `${fmtBucket(p.bucket)}\n调用 ${p.calls} 次 · Prompt ${p.promptTokens} · Completion ${p.completionTokens} · 合计 ${p.totalTokens}`;
}

const axis = computed(() => {
  const arr = points.value;
  if (!arr.length) return ['', ''];
  const step = Math.max(1, Math.floor(arr.length / 4));
  const labels: string[] = [];
  for (let i = 0; i < arr.length; i += step) labels.push(fmtBucket(arr[i].bucket, true));
  return labels;
});

const pad2 = (n: number) => String(n).padStart(2, '0');

/** 后端返回 ISO(UTC) 时间串，统一按浏览器本地时区展示 */
function fmtBucket(s: string, short = false) {
  if (!s) return '';
  const d = new Date(s);
  if (Number.isNaN(d.getTime())) return s;
  const day = `${pad2(d.getMonth() + 1)}-${pad2(d.getDate())}`;
  const hm = `${pad2(d.getHours())}:${pad2(d.getMinutes())}`;
  if (short) return hm === '00:00' ? day : `${day} ${hm}`;
  return `${d.getFullYear()}-${day} ${hm}`;
}

function fmtTime(iso: string) {
  if (!iso) return '';
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return iso;
  return `${d.getFullYear()}-${pad2(d.getMonth() + 1)}-${pad2(d.getDate())} ` +
    `${pad2(d.getHours())}:${pad2(d.getMinutes())}:${pad2(d.getSeconds())}`;
}

function fmtNum(n?: number) {
  if (n == null) return '0';
  return n >= 10000 ? (n / 1000).toFixed(1) + 'k' : String(n);
}

// ---------- 分布 ----------

const breakdownTotal = computed(() =>
  (breakdown.value?.items || []).reduce((s, i) => s + i.totalTokens, 0)
);

function share(item: UsageBreakdownItem) {
  const total = breakdownTotal.value;
  return total ? Math.round((item.totalTokens / total) * 1000) / 10 : 0;
}

async function load() {
  loading.value = true;
  const { hours, bucket } = current.value;
  try {
    const [ov, ts, bd] = await Promise.all([
      modelUsage(),
      modelUsageTimeseries(bucket, hours),
      modelUsageBreakdown(dim.value, hours)
    ]);
    overview.value = ov.data || null;
    trend.value = ts.data || null;
    breakdown.value = bd.data || null;
  } catch (e) {
    toastErr(e, '加载用量失败');
  } finally {
    loading.value = false;
  }
}

async function loadBreakdown() {
  const { hours } = current.value;
  try {
    const bd = await modelUsageBreakdown(dim.value, hours);
    breakdown.value = bd.data || null;
  } catch (e) {
    toastErr(e, '加载分布失败');
  }
}

function onRange(i: number) {
  rangeIdx.value = i;
  load();
}

function onDim() {
  loadBreakdown();
}

onMounted(async () => {
  if (typeof route.query.caller === 'string' && route.query.caller) {
    filterCaller.value = route.query.caller;
    dim.value = 'caller';
  }
  if (typeof route.query.model === 'string' && route.query.model) {
    filterModel.value = route.query.model;
    dim.value = 'model';
  }
  await load();
});
</script>

<template>
  <div class="admin-page">
    <el-card shadow="never">
      <div class="dif-head">
        <div class="dif-head-main">
          <div class="dif-title">模型用量</div>
          <div class="dif-desc">
            统计所有经模型网关的调用：次数、Prompt / Completion Tokens 与按模型、调用方、Provider 的分布。
          </div>
        </div>
        <div class="dif-head-actions">
          <el-input v-model="filterCaller" size="small" clearable placeholder="筛选 caller" style="width: 140px" />
          <el-input v-model="filterModel" size="small" clearable placeholder="筛选 model" style="width: 140px" />
          <el-button size="small" @click="lineage.toApp()">应用管理</el-button>
          <el-radio-group :model-value="rangeIdx" size="small" @change="(v: any) => onRange(Number(v))">
            <el-radio-button v-for="(r, i) in RANGES" :key="r.label" :value="i">{{ r.label }}</el-radio-button>
          </el-radio-group>
          <el-button size="small" :loading="loading" @click="load">刷新</el-button>
        </div>
      </div>
    </el-card>

    <el-card shadow="never" v-loading="loading">
      <div class="dif-stats">
        <div class="dif-stat">
          <div class="dif-stat-label">{{ current.label }} · 调用次数</div>
          <div class="dif-stat-value">{{ fmtNum(windowCalls) }}</div>
          <div class="dif-stat-ext">累计 {{ fmtNum(overview?.totals?.calls ?? 0) }} 次</div>
        </div>
        <div class="dif-stat">
          <div class="dif-stat-label">{{ current.label }} · 总 Tokens</div>
          <div class="dif-stat-value">{{ fmtNum(windowTokens) }}</div>
          <div class="dif-stat-ext">
            Prompt {{ fmtNum(overview?.totals?.promptTokens ?? 0) }} · Completion
            {{ fmtNum(overview?.totals?.completionTokens ?? 0) }}（累计）
          </div>
        </div>
        <div class="dif-stat">
          <div class="dif-stat-label">平均 Tokens / 次</div>
          <div class="dif-stat-value">{{ fmtNum(avgTokensPerCall) }}</div>
          <div class="dif-stat-ext">{{ current.label }}</div>
        </div>
        <div class="dif-stat">
          <div class="dif-stat-label">用量最高{{ dimLabel }}</div>
          <div class="dif-stat-value" style="font-size: 15px">{{ topItem }}</div>
          <div class="dif-stat-ext">按{{ dimLabel }}维度统计</div>
        </div>
      </div>
    </el-card>

    <el-card shadow="never" v-loading="loading">
      <template #header>
        <div class="admin-card-head">
          <span>用量趋势（{{ current.label }} · 按{{ current.bucket === 'hour' ? '小时' : '天' }}聚合）</span>
          <span class="dif-desc">柱高 = 总 Tokens，悬停查看明细</span>
        </div>
      </template>
      <div v-if="!points.length" class="dif-empty">该时间范围内无调用记录</div>
      <template v-else>
        <div class="dif-chart">
          <div v-for="p in points" :key="p.bucket" class="dif-bar-item" :title="barTitle(p)">
            <div class="dif-bar-fill" :style="{ height: barHeight(p) }"></div>
          </div>
        </div>
        <div class="dif-chart-axis">
          <span v-for="(a, i) in axis" :key="i">{{ a }}</span>
        </div>
      </template>
    </el-card>

    <el-card shadow="never" v-loading="loading">
      <template #header>
        <div class="admin-card-head">
          <span>用量的分布（{{ current.label }}）</span>
          <el-radio-group v-model="dim" size="small" @change="onDim">
            <el-radio-button value="model">按模型</el-radio-button>
            <el-radio-button value="caller">按调用方</el-radio-button>
            <el-radio-button value="provider">按 Provider</el-radio-button>
          </el-radio-group>
        </div>
      </template>
      <el-table :data="filteredBreakdown" stripe max-height="360">
        <el-table-column :label="dim === 'model' ? '模型' : dim === 'caller' ? '调用方' : 'Provider'" min-width="180"
                         show-overflow-tooltip>
          <template #default="{ row }">
            <span style="font-family: Consolas, Monaco, monospace">{{ row.name }}</span>
            <el-button
              v-if="dim === 'caller'"
              link
              type="primary"
              size="small"
              @click="lineage.toApp({ appKey: row.name })"
            >应用</el-button>
          </template>
        </el-table-column>
        <el-table-column prop="calls" label="次数" width="100" />
        <el-table-column prop="promptTokens" label="Prompt" width="120" />
        <el-table-column prop="completionTokens" label="Completion" width="130" />
        <el-table-column prop="totalTokens" label="总 Tokens" width="120" />
        <el-table-column label="占比" width="200">
          <template #default="{ row }">
            <div class="dif-bar">
              <el-progress
                :percentage="share(row)"
                :stroke-width="8"
                :show-text="false"
                style="flex: 1"
              />
              <span style="font-size: 12px; width: 44px; text-align: right">{{ share(row) }}%</span>
            </div>
          </template>
        </el-table-column>
        <template #empty>暂无分布数据</template>
      </el-table>
    </el-card>

    <el-card shadow="never">
      <template #header>
        <div class="admin-card-head">
          <span>最近调用明细（100 条）</span>
          <el-button size="small" :loading="loading" @click="load">刷新</el-button>
        </div>
      </template>
      <el-table
        v-loading="loading"
        :data="(overview?.recent || []).filter((r) => {
          const c = filterCaller.trim().toLowerCase();
          const m = filterModel.trim().toLowerCase();
          if (c && !(r.caller || '').toLowerCase().includes(c)) return false;
          if (m && !(r.model || '').toLowerCase().includes(m)) return false;
          return true;
        })"
        stripe
        max-height="480"
      >
        <el-table-column prop="id" label="ID" width="80" />
        <el-table-column label="时间" width="180">
          <template #default="{ row }">{{ fmtTime(row.createdAt) }}</template>
        </el-table-column>
        <el-table-column prop="caller" label="调用方" min-width="150" show-overflow-tooltip />
        <el-table-column prop="provider" label="Provider" width="100" />
        <el-table-column prop="model" label="模型" min-width="140" show-overflow-tooltip />
        <el-table-column prop="promptTokens" label="Prompt" width="90" />
        <el-table-column prop="completionTokens" label="Completion" width="100" />
        <el-table-column prop="totalTokens" label="总 Tokens" width="90" />
        <template #empty>暂无调用记录</template>
      </el-table>
    </el-card>
  </div>
</template>

<style scoped>
.dif-chart-axis span {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  white-space: nowrap;
}
</style>
