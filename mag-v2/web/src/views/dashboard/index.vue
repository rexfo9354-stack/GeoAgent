<script setup lang="ts">
/**
 * 工作台（作业态势）。
 *
 * 设计原则：
 * 1) 一屏回答四个问题——今天飞了几架次 / 现在有没有东西在飞 / 有没有东西坏着 / 最近出了什么图；
 * 2) 所有数字来自 /mag/dashboard/situation 的服务端聚合，前端不做二次统计；
 * 3) 图表只用 SVG + CSS，不引入图表库；
 * 4) 状态分布按业务流转顺序排列，不按计数排序——顺序本身是业务语义。
 */
import { computed, onBeforeUnmount, onMounted, ref } from 'vue';
import { useRouter } from 'vue-router';
import { useUserStore } from '@/store/user';
import {
  ArrowRight,
  Bell,
  Collection,
  Connection,
  Cpu,
  DocumentChecked,
  Grid,
  Histogram,
  Monitor,
  Promotion,
  Refresh,
  Share,
  Warning
} from '@element-plus/icons-vue';
import {
  fetchDashboardSituation,
  type CodeCount,
  type DashboardSituation
} from '@/api/mag/dashboard';
import { fetchAgentOverview, type AgentOverview } from '@/api/mag/agent-overview';
import { GW_STATUS, MAP_PROD_STATUS, PROD_STAGE, PROD_STATUS, MISSION_STATUS, dictOf } from '@/config/biz-dict';

const router = useRouter();
const userStore = useUserStore();

const loading = ref(false);
const err = ref('');
const data = ref<DashboardSituation | null>(null);
const updatedAt = ref('');

/** 智能体平台：跨三套存储，单独取、单独刷（变化比作业态势慢，5 分钟一次够了） */
const agent = ref<AgentOverview | null>(null);
const agentLoading = ref(false);

let timer: number | undefined;
let agentTimer: number | undefined;

async function load(silent = false) {
  if (!silent) loading.value = true;
  err.value = '';
  try {
    const res = await fetchDashboardSituation();
    data.value = res.data ?? null;
    updatedAt.value = new Date().toLocaleTimeString('zh-CN', { hour12: false });
  } catch (e) {
    err.value = e instanceof Error ? e.message : '加载失败';
  } finally {
    loading.value = false;
  }
}

/** 永不抛错：单块失败会落到 overview.failed 里，页面显示「—」而不是 0 */
async function loadAgent() {
  agentLoading.value = true;
  try {
    agent.value = await fetchAgentOverview();
  } finally {
    agentLoading.value = false;
  }
}

function refreshAll() {
  load();
  loadAgent();
}

onMounted(() => {
  load();
  loadAgent();
  timer = window.setInterval(() => load(true), 60_000);
  agentTimer = window.setInterval(() => loadAgent(), 300_000);
});
onBeforeUnmount(() => {
  if (timer) window.clearInterval(timer);
  if (agentTimer) window.clearInterval(agentTimer);
});

const displayName = computed(
  () => userStore.me?.nickName || userStore.me?.userName || '用户'
);
const todayText = new Date().toLocaleDateString('zh-CN', {
  year: 'numeric',
  month: 'long',
  day: 'numeric',
  weekday: 'long'
});

/* ---------------- 态势带 ---------------- */
const today = computed(() => data.value?.today);
const kpi = computed(() => data.value?.kpi);

const freshness = computed(() => {
  const m = today.value?.minutesSinceTelemetry ?? -1;
  if (m < 0) return { text: '无数据', hint: '尚无磁测帧落库', tone: 'bad' };
  if (m < 60) return { text: `${m} 分钟前`, hint: '数据链路正常', tone: 'ok' };
  if (m < 1440) return { text: `${(m / 60).toFixed(1)} 小时前`, hint: '当日已有上行', tone: 'ok' };
  /* 超过一天没有数据不必然是故障：没排班就不该有数据。这里用警示色而不是错误色，
     把「没飞」和「链断了」的判读留给看到设备在线状态的人。 */
  return {
    text: `${(m / 1440).toFixed(1)} 天前`,
    hint: '未排班属正常；设备在线则需排查',
    tone: 'warn'
  };
});

/** 最近一个真正有采集的日期——今日为 0 时用它给出上下文，避免开场只剩三个 0 */
const lastActive = computed(() => {
  const rows = data.value?.trend ?? [];
  for (let i = rows.length - 1; i >= 0; i--) {
    if (rows[i].frames > 0) return rows[i];
  }
  return null;
});

const idleNote = computed(() => {
  const t = today.value;
  if (!t || t.frames > 0) return '';
  const l = lastActive.value;
  if (!l) return '近 7 日无采集记录';
  return `今日尚无作业 · 最近作业 ${l.day.slice(5)}（${l.frames} 帧）`;
});

const lastFrameText = computed(() => fmtTime(today.value?.lastTelemetryAt));

const heroStats = computed(() => [
  {
    key: 'sorties',
    label: '今日架次',
    value: today.value?.sorties ?? 0,
    unit: '架次',
    tone: (today.value?.sorties ?? 0) > 0 ? 'ok' : 'idle',
    hint: '当日有磁测帧落库的 设备·任务'
  },
  {
    key: 'frames',
    label: '今日磁测帧',
    value: today.value?.frames ?? 0,
    unit: '帧',
    tone: (today.value?.frames ?? 0) > 0 ? 'ok' : 'idle',
    hint: 'mag_raw 当日新增'
  },
  {
    key: 'jobs',
    label: '今日完工',
    value: today.value?.jobsDone ?? 0,
    unit: '项',
    tone: (today.value?.jobsDone ?? 0) > 0 ? 'ok' : 'idle',
    hint: '磁图生产作业完成数'
  },
  {
    key: 'freshness',
    label: '数据时效',
    value: freshness.value.text,
    unit: '',
    tone: freshness.value.tone,
    hint: `最近上行 ${lastFrameText.value}`
  }
]);

/* ---------------- KPI ---------------- */
const kpiCards = computed(() => {
  const k = kpi.value;
  return [
    {
      key: 'busy',
      label: '在飞设备',
      value: k?.deviceBusy ?? 0,
      unit: '台',
      sub: `在线可用 ${k?.deviceOnline ?? 0} / ${k?.deviceTotal ?? 0}`,
      tone: (k?.deviceBusy ?? 0) > 0 ? 'ok' : 'idle',
      icon: Monitor,
      to: '/pp/devices'
    },
    {
      key: 'exec',
      label: '执行中任务',
      value: k?.missionExecuting ?? 0,
      unit: '项',
      sub: `任务总数 ${k?.missionTotal ?? 0}`,
      tone: (k?.missionExecuting ?? 0) > 0 ? 'ok' : 'idle',
      icon: Promotion,
      to: '/pp/tasks'
    },
    {
      key: 'fail',
      label: '待处理失败作业',
      value: k?.jobFailed ?? 0,
      unit: '项',
      sub: `运行中 ${k?.jobRunning ?? 0} 项`,
      tone: (k?.jobFailed ?? 0) > 0 ? 'bad' : 'ok',
      icon: Warning,
      to: '/pp/mag-production'
    },
    {
      key: 'review',
      label: '待审核任务',
      value: k?.missionPendingReview ?? 0,
      unit: '项',
      sub: `磁图产品 ${k?.mapProductTotal ?? 0} 个`,
      tone: (k?.missionPendingReview ?? 0) > 0 ? 'warn' : 'ok',
      icon: DocumentChecked,
      to: '/pp/tasks'
    }
  ];
});

/* ---------------- 近 7 日趋势 ---------------- */
const CHART = { w: 860, h: 220, padL: 48, padR: 14, padT: 18, padB: 28 };
const plotW = CHART.w - CHART.padL - CHART.padR;
const plotH = CHART.h - CHART.padT - CHART.padB;

function niceCeil(v: number): number {
  if (v <= 0) return 100;
  const exp = Math.floor(Math.log10(v));
  const base = Math.pow(10, exp);
  const n = v / base;
  const step = n <= 1 ? 1 : n <= 2 ? 2 : n <= 5 ? 5 : 10;
  return step * base;
}

const trend = computed(() => {
  const rows = data.value?.trend ?? [];
  const max = Math.max(...rows.map((r) => r.frames), 1);
  const niceMax = niceCeil(max);
  const slot = plotW / Math.max(rows.length, 1);
  const barW = Math.min(56, slot * 0.38);
  const now = new Date();
  const todayKey = `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}-${String(now.getDate()).padStart(2, '0')}`;

  const bars = rows.map((r, i) => {
    const h = r.frames > 0 ? Math.max(3, (r.frames / niceMax) * plotH) : 2;
    const x = CHART.padL + i * slot + (slot - barW) / 2;
    const y = CHART.padT + plotH - h;
    return {
      day: r.day,
      label: r.day.slice(5),
      frames: r.frames,
      x,
      y,
      w: barW,
      h,
      isToday: r.day === todayKey,
      isMax: r.frames === max && max > 0
    };
  });

  const grid = [0, 0.25, 0.5, 0.75, 1].map((p) => ({
    y: CHART.padT + plotH * (1 - p),
    label: Math.round(niceMax * p).toLocaleString()
  }));

  const total = rows.reduce((s, r) => s + r.frames, 0);
  const activeDays = rows.filter((r) => r.frames > 0).length;
  return { bars, grid, niceMax, total, activeDays, slot };
});

/* ---------------- 分布 ---------------- */
function toBars(rows: CodeCount[] | undefined, dict: Record<string, { label: string }>, colorOf: (c: string) => string, maxRows = 6) {
  const list = (rows ?? []).filter((r) => r.cnt > 0);
  const max = Math.max(...list.map((r) => r.cnt), 1);
  return list.slice(0, maxRows).map((r) => ({
    code: r.code,
    label: dictOf(dict as never, r.code).label,
    cnt: r.cnt,
    pct: (r.cnt / max) * 100,
    color: colorOf(r.code)
  }));
}

const MISSION_COLOR: Record<string, string> = {
  DRAFT: '#4a5b6e',
  PENDING_REVIEW: '#ffc107',
  APPROVED: '#00d4ff',
  PUBLISHED: '#00d4ff',
  DISPATCHED: '#b388ff',
  ACKED: '#b388ff',
  EXECUTING: '#00e676',
  SAMPLING: '#5ee0b0',
  PAUSED: '#ff9100',
  COMPLETED: '#2e9e6b',
  REJECTED: '#ff5252',
  CANCELLED: '#4a5b6e',
  FAILED: '#ff5252'
};
const DEVICE_COLOR: Record<string, string> = {
  ONLINE: '#00e676',
  BUSY: '#00d4ff',
  UPDATING: '#ff9100',
  FAULT: '#ff5252',
  OFFLINE: '#4a5b6e',
  REGISTERED: '#6b8299'
};
const JOB_COLOR: Record<string, string> = {
  PENDING: '#4a5b6e',
  QUEUED: '#4a5b6e',
  RUNNING: '#00d4ff',
  RETRYING: '#ffc107',
  SUCCEEDED: '#2e9e6b',
  FAILED: '#ff5252',
  ABORTED: '#ff9100'
};

const missionBars = computed(() =>
  toBars(data.value?.missionStatus, MISSION_STATUS as never, (c) => MISSION_COLOR[c] ?? '#4a5b6e')
);
const jobBars = computed(() =>
  toBars(data.value?.prodJobStatus, PROD_STATUS as never, (c) => JOB_COLOR[c] ?? '#4a5b6e')
);

/* 设备环形图 */
const RING = { size: 158, r: 58, stroke: 16 };
const ringCirc = 2 * Math.PI * RING.r;
const deviceRing = computed(() => {
  const rows = (data.value?.deviceStatus ?? []).filter((r) => r.cnt > 0);
  const total = rows.reduce((s, r) => s + r.cnt, 0);
  let acc = 0;
  const segs = rows.map((r) => {
    const frac = total > 0 ? r.cnt / total : 0;
    const seg = {
      code: r.code,
      label: dictOf(GW_STATUS as never, r.code).label,
      cnt: r.cnt,
      color: DEVICE_COLOR[r.code] ?? '#4a5b6e',
      dash: `${Math.max(frac * ringCirc - 2, 0)} ${ringCirc}`,
      offset: -acc * ringCirc
    };
    acc += frac;
    return seg;
  });
  return { segs, total };
});

/* ---------------- 待办 / 产品 ---------------- */
const todos = computed(() => (data.value?.todos ?? []).slice(0, 6));

const products = computed(() => data.value?.recentProducts ?? []);

function productStatus(code?: string | null) {
  return dictOf(MAP_PROD_STATUS as never, code);
}

function go(path: string) {
  router.push(path);
}

function goTodo(t: { actionView: string; actionFilter?: string }) {
  const map: Record<string, string> = {
    tasks: '/pp/tasks',
    production: '/pp/mag-production',
    alerts: '/pp/alerts'
  };
  go(map[t.actionView] ?? '/pp/dashboard');
}

/* ---------------- 智能体平台 ---------------- */
function pct(a = 0, b = 0) {
  return b > 0 ? (a / b) * 100 : 0;
}

/** 取不到 ≠ 为 0：这个区别必须在界面上看得出来 */
function miss(label: string) {
  return agent.value?.failed.includes(label) ? '接口未响应' : '暂无数据';
}

function kTok(n: number | null | undefined) {
  if (n == null) return '—';
  return n >= 10_000 ? `${(n / 1000).toFixed(1)}K` : n.toLocaleString();
}

const agentTiles = computed(() => {
  const a = agent.value;
  const k = a?.knowledge;
  const w = a?.workflow;
  const p = a?.provider;
  const u = a?.usage;
  const m = a?.mcp;
  const ap = a?.app;

  const okRate = w && w.runs > 0 ? w.ok / w.runs : 0;
  const wfTone = !w ? 'idle' : okRate < 0.7 ? 'bad' : okRate < 0.9 ? 'warn' : 'ok';

  return [
    {
      key: 'kb',
      label: '地磁知识库',
      path: '/pp/knowledge',
      icon: Collection,
      value: k ? k.docs : '—',
      unit: '篇',
      /* 篇数会说谎：切片数才是检索的真实规模 */
      sub: k ? `${fmtNum(k.chunks)} 切片 · ${k.collections} 集合` : miss('知识库'),
      meter: k ? pct(k.ready, k.docs) : 0,
      meterColor: 'var(--hud-green)',
      foot: k ? `已就绪 ${k.ready}/${k.docs}${k.pending ? ` · 处理中 ${k.pending}` : ''}` : '',
      tone: 'ok'
    },
    {
      key: 'wf',
      label: '工作流',
      path: '/pp/workflow',
      icon: Share,
      value: w ? w.total : '—',
      unit: '条',
      sub: w ? `已发布 ${w.published} · 启用 ${w.active}` : miss('工作流'),
      meter: w && w.runs ? okRate * 100 : 0,
      meterColor: wfTone === 'bad' ? 'var(--hud-red)' : wfTone === 'warn' ? 'var(--hud-yellow)' : 'var(--hud-green)',
      foot: w && w.runs ? `近 ${w.runs} 次运行 成功 ${w.ok} · 失败 ${w.failed}` : '暂无运行记录',
      tone: wfTone
    },
    {
      key: 'prov',
      label: '模型供应商',
      path: '/pp/model-provider',
      icon: Cpu,
      value: p ? p.total : '—',
      unit: '家',
      sub: p ? `启用 ${p.enabled} · ${p.mainModel || '未设默认模型'}` : miss('模型供应商'),
      meter: p ? pct(p.enabled, p.total) : 0,
      meterColor: 'var(--hud-accent)',
      foot: p?.disabledNames.length ? `停用：${p.disabledNames.join('、')}` : '全部启用',
      tone: p && p.enabled < p.total ? 'warn' : 'ok'
    },
    {
      key: 'usage',
      label: '模型用量',
      path: '/pp/model-usage',
      icon: Histogram,
      value: u ? fmtNum(u.calls) : '—',
      unit: '次',
      sub: u ? `${kTok(u.tokens)} tokens · 近 7 日` : miss('模型用量'),
      meter: u ? pct(u.todayCalls, u.calls) : 0,
      meterColor: 'var(--hud-accent)',
      foot: u ? `今日 ${u.todayCalls} 次 / ${kTok(u.todayTokens)}` : '',
      tone: 'idle'
    },
    {
      key: 'mcp',
      label: 'MCP 工具',
      path: '/pp/mcp',
      icon: Connection,
      value: m ? m.tools : '—',
      unit: '个',
      sub: m ? `${m.servers} 个服务 · ${m.up} 个在线` : miss('MCP 工具'),
      meter: m ? pct(m.up, m.servers) : 0,
      meterColor: m && m.up < m.servers ? 'var(--hud-red)' : 'var(--hud-green)',
      foot: m ? (m.up === m.servers ? '服务探测全部 UP' : `${m.servers - m.up} 个服务不可达`) : '',
      tone: m && m.up < m.servers ? 'bad' : 'ok'
    },
    {
      key: 'app',
      label: '应用管理',
      path: '/pp/agent-app',
      icon: Grid,
      value: ap ? ap.total : '—',
      unit: '个',
      sub: ap ? `启用 ${ap.active} · 挂知识库 ${ap.withKnowledge}` : miss('应用管理'),
      meter: ap ? pct(ap.active, ap.total) : 0,
      meterColor: 'var(--hud-accent)',
      foot: ap ? `停用 ${ap.total - ap.active}` : '',
      tone: 'idle'
    }
  ];
});

/** 近 7 日模型调用（横轴为服务器返回的日桶） */
const AG = { w: 640, h: 168, padL: 42, padR: 12, padT: 16, padB: 26 };
const agPlotW = AG.w - AG.padL - AG.padR;
const agPlotH = AG.h - AG.padT - AG.padB;

const agentTrend = computed(() => {
  const days = agent.value?.usage?.days ?? [];
  const max = Math.max(...days.map((d) => d.calls), 1);
  const niceMax = niceCeil(max);
  const slot = agPlotW / Math.max(days.length, 1);
  const barW = Math.min(30, slot * 0.5);
  const todayKey = new Date();
  const todayStr = `${todayKey.getFullYear()}-${String(todayKey.getMonth() + 1).padStart(2, '0')}-${String(
    todayKey.getDate()
  ).padStart(2, '0')}`;

  const bars = days.map((d, i) => {
    const h = d.calls > 0 ? Math.max(3, (d.calls / niceMax) * agPlotH) : 2;
    const x = AG.padL + i * slot + (slot - barW) / 2;
    return {
      day: d.day,
      label: d.day.slice(5),
      calls: d.calls,
      tokens: d.tokens,
      x,
      y: AG.padT + agPlotH - h,
      w: barW,
      h,
      isToday: d.day === todayStr,
      isMax: d.calls === max && max > 0
    };
  });

  const grid = [0, 0.5, 1].map((p) => ({
    y: AG.padT + agPlotH * (1 - p),
    label: Math.round(niceMax * p).toLocaleString()
  }));

  return { bars, grid, niceMax, slot };
});

/** 模型消耗分布（按 tokens 占比） */
const modelBars = computed(() => {
  const items = agent.value?.usage?.byModel ?? [];
  const max = Math.max(...items.map((m) => m.tokens), 1);
  return items.map((m) => ({ ...m, pct: (m.tokens / max) * 100 }));
});

const callers = computed(() => agent.value?.usage?.callers ?? []);

/** 工作流运行结果：成功/失败堆叠条 */
const wfRate = computed(() => {
  const w = agent.value?.workflow;
  if (!w || w.runs === 0) return null;
  return {
    ...w,
    okPct: (w.ok / w.runs) * 100,
    failPct: (w.failed / w.runs) * 100,
    rate: Math.round((w.ok / w.runs) * 100)
  };
});

const agentHeadline = computed(() => {
  const a = agent.value;
  const u = a?.usage;
  const w = a?.workflow;
  const parts: string[] = [];
  if (u) parts.push(`近 7 日 ${fmtNum(u.calls)} 次模型调用 · ${kTok(u.tokens)} tokens`);
  if (u) parts.push(`今日 ${u.todayCalls} 次`);
  if (w && w.runs) parts.push(`工作流近期成功率 ${Math.round((w.ok / w.runs) * 100)}%`);
  return parts.join(' · ');
});

/* ---------------- 格式化 ---------------- */
function fmtTime(s?: string | null) {
  if (!s) return '—';
  return s.replace('T', ' ').slice(0, 16);
}

function fmtRatio(v: number | null | undefined) {
  if (v == null) return '—';
  return `${(v * 100).toFixed(0)}%`;
}

function fmtNum(v: number | null | undefined) {
  if (v == null) return '—';
  return v.toLocaleString();
}
</script>

<template>
  <div class="dash" v-loading="loading">
    <el-alert v-if="err" type="error" :title="err" show-icon :closable="false" />

    <!-- ① 作业态势带 -->
    <div class="hero">
      <div class="hero-left">
        <div class="hero-title">作业态势</div>
        <div class="hero-sub">
          {{ displayName }} · {{ todayText }}
          <span v-if="updatedAt" class="hero-tick">数据更新 {{ updatedAt }}</span>
        </div>
        <div v-if="idleNote" class="hero-idle">{{ idleNote }}</div>
      </div>

      <div class="hero-stats">
        <div v-for="s in heroStats" :key="s.key" class="hs" :class="`tone-${s.tone}`">
          <div class="hs-val">
            {{ s.value }}<em v-if="s.unit">{{ s.unit }}</em>
          </div>
          <div class="hs-label">{{ s.label }}</div>
          <div class="hs-hint">{{ s.hint }}</div>
        </div>
      </div>

      <div class="hero-right">
        <div class="alarm-chip" :class="{ hot: (kpi?.openAlarms ?? 0) > 0 }" @click="go('/pp/alerts')">
          <el-icon :size="14"><Bell /></el-icon>
          未处理告警
          <b>{{ kpi?.openAlarms ?? 0 }}</b>
        </div>
        <el-button text class="hero-btn" @click="refreshAll()">
          <el-icon :size="14"><Refresh /></el-icon>
          刷新
        </el-button>
      </div>
    </div>

    <!-- ② KPI -->
    <div class="kpi-row">
      <div
        v-for="c in kpiCards"
        :key="c.key"
        class="kpi"
        :class="`tone-${c.tone}`"
        @click="go(c.to)"
      >
        <div class="kpi-head">
          <span class="kpi-label">{{ c.label }}</span>
          <span class="kpi-icon"><el-icon :size="18"><component :is="c.icon" /></el-icon></span>
        </div>
        <div class="kpi-value">{{ c.value }}<span class="kpi-unit">{{ c.unit }}</span></div>
        <div class="kpi-sub">{{ c.sub }}</div>
      </div>
    </div>

    <!-- 红框：采集 / 任务 / 设备 / 生产，两行两列 -->
    <div class="grid-row quad">
    <section class="card span-12">
        <header class="card-head">
          <span class="card-title">近 7 日采集态势</span>
          <span class="card-meta">
            合计 <b>{{ fmtNum(trend.total) }}</b> 帧 · 有数据 <b>{{ trend.activeDays }}</b>/7 天
          </span>
        </header>

        <div class="trend-frame">
        <svg class="trend" :viewBox="`0 0 ${CHART.w} ${CHART.h}`" preserveAspectRatio="xMidYMid meet">
          <line
            v-for="g in trend.grid"
            :key="`g-${g.y}`"
            :x1="CHART.padL"
            :x2="CHART.w - CHART.padR"
            :y1="g.y"
            :y2="g.y"
            stroke="#1a2c42"
            stroke-width="1"
          />
          <text
            v-for="g in trend.grid"
            :key="`t-${g.y}`"
            :x="CHART.padL - 8"
            :y="g.y + 4"
            text-anchor="end"
            class="axis"
          >
            {{ g.label }}
          </text>

          <g v-for="b in trend.bars" :key="b.day">
            <rect
              :x="b.x"
              :y="b.y"
              :width="b.w"
              :height="b.h"
              :fill="b.frames === 0 ? '#22303f' : b.isMax ? '#00d4ff' : '#1c5f8a'"
            >
              <title>{{ b.day }} · {{ b.frames }} 帧</title>
            </rect>
            <rect v-if="b.frames > 0" :x="b.x" :y="b.y" :width="b.w" height="2" fill="#7fe6ff" />
            <text
              v-if="b.frames > 0"
              :x="b.x + b.w / 2"
              :y="b.y - 6"
              text-anchor="middle"
              class="barval"
            >
              {{ b.frames }}
            </text>
            <text
              :x="b.x + b.w / 2"
              :y="CHART.h - 10"
              text-anchor="middle"
              class="axis"
              :class="{ today: b.isToday }"
            >
              {{ b.isToday ? '今日' : b.label }}
            </text>
          </g>
        </svg>
        </div>

        <div class="chart-note">
          纵轴为当日 <code>mag_raw</code> 落库帧数；空柱表示当日无飞行，或设备未回传——两者需分开排查。
        </div>
    </section>

      <section class="card span-12">
        <header class="card-head">
          <span class="card-title">任务状态分布</span>
          <span class="card-meta">共 {{ kpi?.missionTotal ?? 0 }} 项</span>
        </header>
        <div class="bars">
          <div v-for="b in missionBars" :key="b.code" class="bar-row">
            <span class="bar-label">{{ b.label }}</span>
            <span class="bar-track">
              <span class="bar-fill" :style="{ width: `${b.pct}%`, background: b.color }" />
            </span>
            <span class="bar-cnt">{{ b.cnt }}</span>
          </div>
          <div v-if="!missionBars.length" class="empty">暂无任务</div>
        </div>
      </section>

      <section class="card span-12">
        <header class="card-head">
          <span class="card-title">设备状态分布</span>
          <span class="card-meta">共 {{ deviceRing.total }} 台</span>
        </header>
        <div class="ring-wrap">
          <svg :viewBox="`0 0 ${RING.size} ${RING.size}`" class="ring">
            <circle
              :cx="RING.size / 2"
              :cy="RING.size / 2"
              :r="RING.r"
              fill="none"
              stroke="#16232f"
              :stroke-width="RING.stroke"
            />
            <circle
              v-for="s in deviceRing.segs"
              :key="s.code"
              :cx="RING.size / 2"
              :cy="RING.size / 2"
              :r="RING.r"
              fill="none"
              :stroke="s.color"
              :stroke-width="RING.stroke"
              :stroke-dasharray="s.dash"
              :stroke-dashoffset="s.offset"
              transform="rotate(-90 79 79)"
              stroke-linecap="butt"
            >
              <title>{{ s.label }} {{ s.cnt }} 台</title>
            </circle>
            <text x="79" y="74" text-anchor="middle" class="ring-num">{{ deviceRing.total }}</text>
            <text x="79" y="94" text-anchor="middle" class="axis">台设备</text>
          </svg>

          <ul class="legend">
            <li v-for="s in deviceRing.segs" :key="s.code">
              <i :style="{ background: s.color }" />
              <span>{{ s.label }}</span>
              <b>{{ s.cnt }}</b>
            </li>
          </ul>
        </div>
        <div class="fault-line" :class="{ hot: (kpi?.deviceFault ?? 0) > 0 }">
          故障 {{ kpi?.deviceFault ?? 0 }} 台 · 在线可用 {{ kpi?.deviceOnline ?? 0 }} 台
        </div>
      </section>

      <section class="card span-12">
        <header class="card-head">
          <span class="card-title">生产作业</span>
          <span class="card-meta">失败 {{ kpi?.jobFailed ?? 0 }}</span>
        </header>
        <div class="bars tight">
          <div v-for="b in jobBars" :key="b.code" class="bar-row">
            <span class="bar-label">{{ b.label }}</span>
            <span class="bar-track">
              <span class="bar-fill" :style="{ width: `${b.pct}%`, background: b.color }" />
            </span>
            <span class="bar-cnt">{{ b.cnt }}</span>
          </div>
          <div v-if="!jobBars.length" class="empty">暂无作业</div>
        </div>
        <div v-for="j in (data?.failedJobs ?? []).slice(0, 2)" :key="j.id" class="job-err">
          <span class="job-stage">{{ j.sourceBatch || `#${j.id}` }} · {{ PROD_STAGE[j.stage || ''] || j.stage || '—' }}</span>
          <span class="job-msg" :title="j.errorMsg || ''">{{ j.errorMsg || '无错误信息' }}</span>
        </div>
      </section>
    </div>

    <!-- ⑤ 待办与出图并排，避免待办被拉成一条空带 -->
    <div class="grid-row">
      <section class="card span-12">
        <header class="card-head">
          <span class="card-title">作业待办</span>
          <span class="card-meta">{{ todos.length }} 条</span>
        </header>
        <ul class="todo">
          <li v-for="t in todos" :key="t.id" @click="goTodo(t)">
            <span class="dot" :style="{ background: t.color }" />
            <span class="todo-text">{{ t.text }}</span>
            <el-icon class="todo-arrow"><ArrowRight /></el-icon>
          </li>
          <li v-if="!todos.length" class="empty">全部处理完毕</li>
        </ul>
      </section>

      <section class="card span-12">
      <header class="card-head">
        <span class="card-title">最近出图产品</span>
        <span class="card-meta">
          当前发布 <b>{{ kpi?.mapProductCurrent ?? 0 }}</b> / 共 {{ kpi?.mapProductTotal ?? 0 }} 个
        </span>
      </header>
      <el-table :data="products" size="small" class="prod-table">
        <el-table-column prop="mapCode" label="产品编号" min-width="140" />
        <el-table-column label="名称" min-width="180">
          <template #default="{ row }">{{ row.name || '—' }}</template>
        </el-table-column>
        <el-table-column prop="version" label="版本" min-width="72" />
        <el-table-column label="状态" min-width="96">
          <template #default="{ row }">
            <el-tag :type="productStatus(row.status).tag" size="small" effect="plain">
              {{ productStatus(row.status).label }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="覆盖率" min-width="84" align="right">
          <template #default="{ row }">{{ fmtRatio(row.coverageRatio) }}</template>
        </el-table-column>
        <el-table-column label="分辨率" min-width="88" align="right">
          <template #default="{ row }">{{ row.resolutionM != null ? `${row.resolutionM} m` : '—' }}</template>
        </el-table-column>
        <el-table-column label="发布时间" min-width="148">
          <template #default="{ row }">{{ fmtTime(row.publishedAt || row.createdAt) }}</template>
        </el-table-column>
        <el-table-column label="" width="48" align="right">
          <template #default>
            <el-icon class="row-go" @click="go('/pp/magmap')"><ArrowRight /></el-icon>
          </template>
        </el-table-column>
      </el-table>
      <div v-if="!products.length" class="empty pad">暂无磁图产品</div>
      </section>
    </div>

    <!-- ⑥ 智能体平台：与上面两条业务线物理隔开，避免 AI 指标抢作业态势的视线 -->
    <div class="sec-band">
      <span class="sec-title">智能体平台</span>
      <span class="sec-rule" />
      <span v-if="agentHeadline" class="sec-meta">{{ agentHeadline }}</span>
      <span v-if="agent?.failed.length" class="sec-flag">部分取数失败：{{ agent.failed.join('、') }}</span>
    </div>

    <div class="at-row" v-loading="agentLoading">
      <div
        v-for="t in agentTiles"
        :key="t.key"
        class="at"
        :class="`tone-${t.tone}`"
        @click="go(t.path)"
      >
        <div class="at-head">
          <span class="at-label">{{ t.label }}</span>
          <el-icon :size="15" class="at-icon"><component :is="t.icon" /></el-icon>
        </div>
        <div class="at-val">{{ t.value }}<em v-if="t.unit">{{ t.unit }}</em></div>
        <div class="at-sub">{{ t.sub }}</div>
        <div class="at-meter">
          <i :style="{ width: `${Math.min(t.meter, 100)}%`, background: t.meterColor }" />
        </div>
        <div class="at-foot">{{ t.foot }}</div>
      </div>
    </div>

    <div class="agent-charts">
      <section class="card">
        <header class="card-head">
          <span class="card-title">近 7 日模型调用</span>
          <span class="card-meta">
            合计 <b>{{ fmtNum(agent?.usage?.calls ?? 0) }}</b> 次 ·
            {{ kTok(agent?.usage?.tokens) }} tokens
          </span>
        </header>
        <div class="trend-frame sm">
        <svg class="trend" :viewBox="`0 0 ${AG.w} ${AG.h}`" preserveAspectRatio="xMidYMid meet">
          <line
            v-for="g in agentTrend.grid"
            :key="`ag-${g.y}`"
            :x1="AG.padL"
            :x2="AG.w - AG.padR"
            :y1="g.y"
            :y2="g.y"
            stroke="#1a2c42"
            stroke-width="1"
          />
          <text
            v-for="g in agentTrend.grid"
            :key="`agt-${g.y}`"
            :x="AG.padL - 8"
            :y="g.y + 4"
            text-anchor="end"
            class="axis"
          >
            {{ g.label }}
          </text>

          <g v-for="b in agentTrend.bars" :key="b.day">
            <rect
              :x="b.x"
              :y="b.y"
              :width="b.w"
              :height="b.h"
              :fill="b.calls === 0 ? '#22303f' : b.isToday ? '#00d4ff' : '#2a6d94'"
            >
              <title>{{ b.day }} · {{ b.calls }} 次 · {{ b.tokens }} tokens</title>
            </rect>
            <rect v-if="b.calls > 0" :x="b.x" :y="b.y" :width="b.w" height="2" fill="#7fe6ff" />
            <text
              v-if="b.calls > 0"
              :x="b.x + b.w / 2"
              :y="b.y - 6"
              text-anchor="middle"
              class="barval"
            >
              {{ b.calls }}
            </text>
            <text
              :x="b.x + b.w / 2"
              :y="AG.h - 8"
              text-anchor="middle"
              class="axis"
              :class="{ today: b.isToday }"
            >
              {{ b.isToday ? '今日' : b.label }}
            </text>
          </g>
        </svg>
        </div>
        <div class="chart-note">
          纵轴为模型网关记录的调用次数；日桶按本地自然日对齐，首末桶可能是不完整日。
        </div>
      </section>

      <section class="card">
        <header class="card-head">
          <span class="card-title">模型消耗分布</span>
          <span class="card-meta">近 7 日 · 按 tokens</span>
        </header>
        <div class="bars wide">
          <div v-for="m in modelBars" :key="m.name" class="bar-row">
            <span class="bar-label" :title="m.name">{{ m.name }}</span>
            <span class="bar-track">
              <span class="bar-fill" :style="{ width: `${m.pct}%`, background: m.name.includes('embed') ? '#00e676' : '#00d4ff' }" />
            </span>
            <span class="bar-cnt">{{ kTok(m.tokens) }}</span>
          </div>
          <div v-if="!modelBars.length" class="empty">暂无用量记录</div>
        </div>
        <div v-if="callers.length" class="caller-line">
          <span class="caller-label">近 24h 调用方</span>
          <span v-for="c in callers.slice(0, 3)" :key="c.name" class="caller-chip">
            {{ c.name }} <b>{{ c.calls }}</b>
          </span>
        </div>
        <div class="chart-note">embedding 与对话模型的 token 不可直接相加比较——检索量大不代表对话量大。</div>
      </section>

      <section class="card">
        <header class="card-head">
          <span class="card-title">工作流运行</span>
          <span class="card-meta">最近 {{ wfRate?.runs ?? 0 }} 次</span>
        </header>
        <template v-if="wfRate">
          <div class="wf-rate">
            <span
              class="wf-num"
              :class="wfRate.rate >= 90 ? 'ok' : wfRate.rate >= 70 ? 'warn' : 'bad'"
            >
              {{ wfRate.rate }}<em>%</em>
            </span>
            <span class="wf-desc">成功率 · 平均耗时 {{ wfRate.avgMs }} ms</span>
          </div>
          <div class="wf-stack">
            <i class="ok" :style="{ width: `${wfRate.okPct}%` }" />
            <i class="fail" :style="{ width: `${wfRate.failPct}%` }" />
          </div>
          <div class="wf-legend">
            <span><i class="ok" />成功 {{ wfRate.ok }}</span>
            <span><i class="fail" />失败 {{ wfRate.failed }}</span>
          </div>
          <ul class="wf-fails">
            <li v-for="f in wfRate.recentFails" :key="`${f.key}-${f.at}`">
              <span class="wf-key">{{ f.key }}</span>
              <span class="wf-msg" :title="f.msg">{{ f.msg }}</span>
            </li>
            <li v-if="!wfRate.recentFails.length" class="empty">近期无失败运行</li>
          </ul>
        </template>
        <div v-else class="empty">暂无运行记录</div>
      </section>
    </div>
  </div>
</template>

<style scoped>
.dash {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

/* ---------- ① 态势带 ---------- */
.hero {
  display: flex;
  align-items: center;
  gap: 20px;
  flex-wrap: wrap;
  padding: 14px 18px;
  border: 1px solid var(--hud-border);
  border-left: 3px solid var(--hud-accent);
  background: linear-gradient(90deg, var(--hud-accent-dim), transparent 45%), var(--hud-panel);
}
.hero-left {
  min-width: 210px;
}
.hero-title {
  font-size: 17px;
  font-weight: 700;
  letter-spacing: 0.4px;
  color: var(--hud-text);
}
.hero-sub {
  margin-top: 5px;
  font-size: 11px;
  color: var(--hud-muted);
}
.hero-tick {
  margin-left: 8px;
  padding-left: 8px;
  border-left: 1px solid var(--hud-border);
  font-family: var(--hud-mono);
}
.hero-idle {
  margin-top: 4px;
  font-size: 10px;
  font-family: var(--hud-mono);
  color: #d5a64a;
  letter-spacing: 0.2px;
}
.hero-stats {
  display: flex;
  gap: 10px;
  flex: 1;
  flex-wrap: wrap;
}
.hs {
  min-width: 128px;
  padding: 6px 12px;
  border-left: 2px solid #2b3d52;
  background: rgba(255, 255, 255, 0.015);
}
.hs-val {
  font-family: var(--hud-mono);
  font-size: 22px;
  font-weight: 700;
  line-height: 1.15;
  color: #8fa4b8;
}
.hs-val em {
  margin-left: 3px;
  font-size: 11px;
  font-style: normal;
  font-weight: 400;
  color: var(--hud-muted);
}
.hs-label {
  margin-top: 2px;
  font-size: 11px;
  color: var(--hud-text);
  letter-spacing: 0.3px;
}
.hs-hint {
  margin-top: 2px;
  font-size: 10px;
  color: var(--hud-muted);
  font-family: var(--hud-mono);
}
.hs.tone-ok {
  border-left-color: var(--hud-green);
}
.hs.tone-ok .hs-val {
  color: var(--hud-green);
}
.hs.tone-warn {
  border-left-color: var(--hud-yellow);
}
.hs.tone-warn .hs-val {
  color: var(--hud-yellow);
}
.hs.tone-bad {
  border-left-color: var(--hud-red);
}
.hs.tone-bad .hs-val {
  color: var(--hud-red);
}
.hero-right {
  display: flex;
  align-items: center;
  gap: 8px;
}
.alarm-chip {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 6px 10px;
  border: 1px solid var(--hud-border);
  font-size: 11px;
  color: var(--hud-muted);
  cursor: pointer;
  transition: border-color 0.15s, color 0.15s;
}
.alarm-chip b {
  font-family: var(--hud-mono);
  font-size: 13px;
  color: var(--hud-text);
}
.alarm-chip.hot {
  border-color: rgba(255, 82, 82, 0.5);
  color: #ff8b8b;
}
.alarm-chip.hot b {
  color: var(--hud-red);
}
.alarm-chip:hover {
  border-color: var(--hud-accent);
}
.hero-btn {
  color: var(--hud-accent);
  font-size: 12px;
}

/* ---------- ② KPI ---------- */
.kpi-row {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
}
@media (max-width: 1180px) {
  .kpi-row {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
.kpi {
  position: relative;
  padding: 12px 14px 11px;
  border: 1px solid var(--hud-border);
  background: var(--hud-panel);
  cursor: pointer;
  transition: border-color 0.15s, box-shadow 0.15s;
}
.kpi::before {
  content: '';
  position: absolute;
  inset: 0 auto 0 0;
  width: 3px;
  background: var(--tone, var(--hud-accent));
  opacity: 0.65;
}
.kpi:hover {
  border-color: var(--tone, var(--hud-accent));
  box-shadow: var(--hud-glow);
}
.kpi.tone-ok {
  --tone: var(--hud-green);
}
.kpi.tone-warn {
  --tone: var(--hud-yellow);
}
.kpi.tone-bad {
  --tone: var(--hud-red);
}
.kpi.tone-idle {
  --tone: #4a5b6e;
}
.kpi-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.kpi-label {
  font-size: 11px;
  letter-spacing: 0.5px;
  color: var(--hud-muted);
}
.kpi-icon {
  color: var(--tone, var(--hud-muted));
  opacity: 0.85;
}
.kpi-value {
  margin-top: 6px;
  font-family: var(--hud-mono);
  font-size: 26px;
  font-weight: 700;
  line-height: 1.05;
  color: var(--tone, var(--hud-text));
}
.kpi-unit {
  margin-left: 4px;
  font-size: 11px;
  font-weight: 400;
  color: var(--hud-muted);
}
.kpi-sub {
  margin-top: 5px;
  font-size: 11px;
  color: var(--hud-muted);
  font-family: var(--hud-mono);
}

/* ---------- 通用卡片 ---------- */
.grid-row {
  display: grid;
  gap: 12px;
  grid-template-columns: repeat(24, minmax(0, 1fr));
}
.span-12 {
  grid-column: span 12;
}
.quad > .card {
  display: flex;
  flex-direction: column;
}
.quad > .card > .bars,
.quad > .card > .ring-wrap {
  flex: 1;
}
.quad .bars {
  justify-content: space-evenly;
}
@media (max-width: 1280px) {
  .span-12 {
    grid-column: span 24;
  }
}
.card {
  padding: 12px 14px 14px;
  border: 1px solid var(--hud-border);
  background: var(--hud-panel);
  min-width: 0;
}
.card-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 10px;
  margin-bottom: 10px;
  padding-bottom: 8px;
  border-bottom: 1px solid rgba(30, 58, 95, 0.55);
}
.card-title {
  font-size: 12px;
  font-weight: 600;
  letter-spacing: 0.6px;
  color: var(--hud-text);
}
.card-meta {
  font-size: 11px;
  color: var(--hud-muted);
  font-family: var(--hud-mono);
}
.card-meta b {
  color: var(--hud-accent);
  font-weight: 600;
}

/* ---------- 趋势图 ---------- */
.trend-frame {
  position: relative;
  width: 100%;
  aspect-ratio: 860 / 220;
}
.trend-frame.sm {
  aspect-ratio: 640 / 168;
}
.trend {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  display: block;
}
.axis {
  font-family: var(--hud-mono);
  font-size: 10px;
  fill: #5c7185;
}
.axis.today {
  fill: var(--hud-accent);
}
.barval {
  font-family: var(--hud-mono);
  font-size: 10px;
  fill: #9fc3d8;
}
.chart-note {
  margin-top: 8px;
  font-size: 10px;
  line-height: 1.5;
  color: var(--hud-muted);
}
.chart-note code {
  padding: 0 3px;
  color: #7fb4cf;
  background: rgba(0, 212, 255, 0.07);
}

/* ---------- 条形分布 ---------- */
.bars {
  display: flex;
  flex-direction: column;
  gap: 9px;
}
.bar-row {
  display: grid;
  grid-template-columns: 64px 1fr 34px;
  align-items: center;
  gap: 8px;
}
.bar-label {
  font-size: 11px;
  color: var(--hud-muted);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.bar-track {
  height: 8px;
  background: #16232f;
  overflow: hidden;
}
.bar-fill {
  display: block;
  height: 100%;
  min-width: 2px;
  transition: width 0.4s ease;
}
.bar-cnt {
  font-family: var(--hud-mono);
  font-size: 12px;
  text-align: right;
  color: var(--hud-text);
}
.bars.tight {
  gap: 7px;
}

/* ---------- 环形图 ---------- */
.ring-wrap {
  display: flex;
  align-items: center;
  justify-content: flex-start;
  gap: 22px;
}
.ring {
  width: 132px;
  height: 132px;
  flex: none;
}
.ring-num {
  font-family: var(--hud-mono);
  font-size: 24px;
  font-weight: 700;
  fill: var(--hud-text);
}
.legend {
  list-style: none;
  margin: 0;
  padding: 0;
  flex: 1;
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 8px 18px;
  align-content: center;
  min-width: 0;
}
.legend li {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 11px;
  color: var(--hud-muted);
}
.legend i {
  width: 7px;
  height: 7px;
  flex: none;
}
.legend b {
  margin-left: 4px;
  font-family: var(--hud-mono);
  color: var(--hud-text);
  font-weight: 500;
}
.fault-line {
  margin-top: 8px;
  padding-top: 8px;
  border-top: 1px solid rgba(30, 58, 95, 0.55);
  font-size: 11px;
  font-family: var(--hud-mono);
  color: var(--hud-muted);
}
.fault-line.hot {
  color: #ff8b8b;
}

/* ---------- 待办 ---------- */
.todo {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
}
.todo li {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 8px 4px;
  border-bottom: 1px dashed rgba(30, 58, 95, 0.5);
  cursor: pointer;
  transition: background 0.15s;
}
.todo li:last-child {
  border-bottom: none;
}
.todo li:hover {
  background: rgba(0, 212, 255, 0.05);
}
.dot {
  width: 6px;
  height: 6px;
  flex: none;
  border-radius: 50%;
}
.todo-text {
  flex: 1;
  font-size: 12px;
  color: var(--hud-text);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.todo-arrow {
  color: var(--hud-muted);
  font-size: 12px;
}

/* ---------- 生产异常 ---------- */
.job-err {
  margin-top: 8px;
  padding: 6px 8px;
  border-left: 2px solid var(--hud-red);
  background: rgba(255, 82, 82, 0.06);
}
.job-stage {
  display: block;
  font-family: var(--hud-mono);
  font-size: 10px;
  color: #ff8b8b;
}
.job-msg {
  display: block;
  margin-top: 2px;
  font-size: 10px;
  line-height: 1.45;
  color: var(--hud-muted);
  white-space: normal;
  overflow-wrap: anywhere;
}

/* ---------- 产品表 ---------- */
.prod-table {
  --el-table-border-color: rgba(30, 58, 95, 0.55);
  width: 100%;
  font-size: 12px;
}
.row-go {
  color: var(--hud-muted);
  cursor: pointer;
}
.row-go:hover {
  color: var(--hud-accent);
}
.empty {
  padding: 14px 0;
  text-align: center;
  font-size: 12px;
  color: var(--hud-muted);
}
.empty.pad {
  padding: 22px 0;
}

/* ---------- ⑥ 智能体平台 ---------- */
.sec-band {
  display: flex;
  align-items: center;
  gap: 10px;
  margin: 6px 0 -2px;
  padding-top: 10px;
  border-top: 1px solid rgba(30, 58, 95, 0.7);
}
.sec-title {
  font-size: 13px;
  font-weight: 700;
  letter-spacing: 1px;
  color: var(--hud-text);
}
.sec-title::before {
  content: '';
  display: inline-block;
  width: 3px;
  height: 11px;
  margin-right: 7px;
  vertical-align: -1px;
  background: var(--hud-accent);
}
.sec-rule {
  flex: 1;
  height: 1px;
  background: linear-gradient(90deg, rgba(0, 212, 255, 0.28), transparent);
}
.sec-meta {
  font-size: 11px;
  font-family: var(--hud-mono);
  color: var(--hud-muted);
}
.sec-flag {
  padding: 2px 7px;
  border: 1px solid rgba(255, 145, 0, 0.4);
  font-size: 10px;
  color: #d5a64a;
}

.at-row {
  display: grid;
  grid-template-columns: repeat(6, minmax(0, 1fr));
  gap: 10px;
}
@media (max-width: 1500px) {
  .at-row {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }
}
@media (max-width: 860px) {
  .at-row {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
.at {
  position: relative;
  display: flex;
  flex-direction: column;
  padding: 10px 12px 9px;
  border: 1px solid var(--hud-border);
  background: var(--hud-panel);
  cursor: pointer;
  transition: border-color 0.15s, box-shadow 0.15s;
}
.at::before {
  content: '';
  position: absolute;
  inset: 0 auto 0 0;
  width: 2px;
  background: var(--tone, #4a5b6e);
  opacity: 0.7;
}
.at.tone-ok {
  --tone: var(--hud-green);
}
.at.tone-warn {
  --tone: var(--hud-yellow);
}
.at.tone-bad {
  --tone: var(--hud-red);
}
.at.tone-idle {
  --tone: #4a5b6e;
}
.at:hover {
  border-color: var(--tone, var(--hud-accent));
  box-shadow: var(--hud-glow);
}
.at-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.at-label {
  font-size: 11px;
  letter-spacing: 0.4px;
  color: var(--hud-muted);
}
.at-icon {
  color: var(--tone, var(--hud-muted));
  opacity: 0.8;
}
.at-val {
  margin-top: 4px;
  font-family: var(--hud-mono);
  font-size: 22px;
  font-weight: 700;
  line-height: 1.1;
  color: var(--hud-text);
}
.at-val em {
  margin-left: 3px;
  font-size: 10px;
  font-style: normal;
  font-weight: 400;
  color: var(--hud-muted);
}
.at-sub {
  margin-top: 3px;
  font-size: 10.5px;
  line-height: 1.35;
  font-family: var(--hud-mono);
  color: #7d93a8;
  white-space: normal;
  overflow-wrap: anywhere;
}
.at-meter {
  height: 3px;
  margin-top: 7px;
  background: #16232f;
  overflow: hidden;
}
.at-meter i {
  display: block;
  height: 100%;
  opacity: 0.85;
  transition: width 0.4s ease;
}
.at-foot {
  margin-top: auto;
  padding-top: 5px;
  font-size: 10px;
  line-height: 1.35;
  color: var(--hud-muted);
  white-space: normal;
  overflow-wrap: anywhere;
}

.agent-charts {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 12px;
  align-items: stretch;
}
.agent-charts > .card {
  display: flex;
  flex-direction: column;
}
.agent-charts .bars {
  flex: 1;
  justify-content: space-evenly;
}
@media (max-width: 1280px) {
  .agent-charts {
    grid-template-columns: 1fr;
  }
}

/* 模型分布：名字比状态名长，标签列要放宽 */
.bars.wide .bar-row {
  grid-template-columns: 116px 1fr 52px;
}
.caller-line {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
  margin-top: 10px;
  padding-top: 8px;
  border-top: 1px dashed rgba(30, 58, 95, 0.6);
}
.caller-label {
  font-size: 10px;
  color: var(--hud-muted);
}
.caller-chip {
  padding: 1px 6px;
  font-size: 10px;
  font-family: var(--hud-mono);
  color: #8fa4b8;
  background: rgba(0, 212, 255, 0.06);
  border: 1px solid rgba(0, 212, 255, 0.16);
}
.caller-chip b {
  color: var(--hud-accent);
}

.wf-rate {
  display: flex;
  align-items: baseline;
  gap: 8px;
}
.wf-num {
  font-family: var(--hud-mono);
  font-size: 30px;
  font-weight: 700;
  line-height: 1;
}
.wf-num.ok {
  color: var(--hud-green);
}
.wf-num.warn {
  color: var(--hud-yellow);
}
.wf-num.bad {
  color: var(--hud-red);
}
.wf-num em {
  font-size: 12px;
  font-style: normal;
  font-weight: 400;
}
.wf-desc {
  font-size: 10.5px;
  color: var(--hud-muted);
  font-family: var(--hud-mono);
}
.wf-stack {
  display: flex;
  height: 8px;
  margin-top: 10px;
  background: #16232f;
  overflow: hidden;
}
.wf-stack i.ok {
  background: #2e9e6b;
}
.wf-stack i.fail {
  background: var(--hud-red);
}
.wf-legend {
  display: flex;
  gap: 14px;
  margin-top: 6px;
  font-size: 10.5px;
  color: var(--hud-muted);
  font-family: var(--hud-mono);
}
.wf-legend span {
  display: inline-flex;
  align-items: center;
  gap: 5px;
}
.wf-legend i {
  width: 7px;
  height: 7px;
}
.wf-legend i.ok {
  background: #2e9e6b;
}
.wf-legend i.fail {
  background: var(--hud-red);
}
.wf-fails {
  list-style: none;
  margin: 8px 0 0;
  padding: 0;
}
.wf-fails li {
  margin-top: 6px;
  padding: 5px 7px;
  border-left: 2px solid rgba(255, 82, 82, 0.55);
  background: rgba(255, 82, 82, 0.05);
}
.wf-fails li.empty {
  border: none;
  background: none;
  padding: 8px 0;
  text-align: center;
  color: var(--hud-muted);
  font-size: 11px;
}
.wf-key {
  display: block;
  font-family: var(--hud-mono);
  font-size: 10px;
  color: #ff8b8b;
}
.wf-msg {
  display: block;
  margin-top: 2px;
  font-size: 10px;
  line-height: 1.45;
  color: var(--hud-muted);
  white-space: normal;
  overflow-wrap: anywhere;
}
</style>
