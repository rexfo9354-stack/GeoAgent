<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { useRouter } from 'vue-router';
import request from '@/utils/request';
import type { ApiResult } from '@/types/api';
import { useUserStore } from '@/store/user';
import { Monitor, Promotion, DocumentChecked, Warning, ArrowRight } from '@element-plus/icons-vue';
import type { MagDashboardKpiVo } from '@/api/mag/types.generated';

/* 契约类型：MagDashboardKpiVo（generated）；运行态字段按可空使用 Partial */
type Kpi = Partial<MagDashboardKpiVo>;

const router = useRouter();
const userStore = useUserStore();

const loading = ref(false);
const err = ref('');
const kpi = ref<Kpi>({});

async function load() {
  loading.value = true;
  err.value = '';
  try {
    const res = await request.get<any, ApiResult<Kpi>>('/mag/dashboard/kpi');
    kpi.value = res.data ?? {};
  } catch (e) {
    err.value = e instanceof Error ? e.message : '加载失败';
  } finally {
    loading.value = false;
  }
}

onMounted(load);

const today = new Date().toLocaleDateString('zh-CN', {
  year: 'numeric',
  month: 'long',
  day: 'numeric',
  weekday: 'long'
});

const displayName = computed(
  () => userStore.me?.nickName || userStore.me?.userName || '用户'
);
const roleText = computed(() =>
  userStore.me?.roles?.length ? userStore.me.roles.join(' / ') : '—'
);

const stats = computed(() => [
  {
    key: 'onlineDevices',
    label: '在线设备',
    value: kpi.value.onlineDevices ?? 0,
    unit: '台',
    color: '#00d4ff',
    bg: 'rgba(0,212,255,.10)',
    icon: Monitor,
    to: '/pp/devices',
    hint: '终端在线状态'
  },
  {
    key: 'executingMissions',
    label: '执行中任务',
    value: kpi.value.executingMissions ?? 0,
    unit: '项',
    color: '#00e676',
    bg: 'rgba(0,230,118,.10)',
    icon: Promotion,
    to: '/pp/tasks',
    hint: '正在执行的飞行任务'
  },
  {
    key: 'pendingReview',
    label: '待审核',
    value: kpi.value.pendingReview ?? 0,
    unit: '项',
    color: '#ffc107',
    bg: 'rgba(255,193,7,.12)',
    icon: DocumentChecked,
    to: '/pp/mag-production',
    hint: '磁图产品待审核'
  },
  {
    key: 'openAlarms',
    label: '未处理告警',
    value: kpi.value.openAlarms ?? 0,
    unit: '条',
    color: '#ff5252',
    bg: 'rgba(255,82,82,.10)',
    icon: Warning,
    to: '/pp/alerts',
    hint: '需及时处置'
  }
]);

const shortcuts = [
  { title: 'GIS 资源管理', desc: '空间对象 · 类型目录 · 目录树', path: '/pp/gis', color: '#00d4ff' },
  { title: '终端管控', desc: '无人机终端台账与在线状态', path: '/pp/devices', color: '#00e676' },
  { title: '实时监控', desc: '上行链路指标与最近遥测', path: '/pp/live-monitor', color: '#b388ff' },
  { title: '告警中心', desc: '告警查询 · 确认处置', path: '/pp/alerts', color: '#ff5252' },
  { title: '飞行任务', desc: '任务下发与执行跟踪', path: '/pp/tasks', color: '#00d4ff' },
  { title: '磁图生产', desc: '磁图产品与版本管理', path: '/pp/mag-production', color: '#ff9100' }
];

function go(path: string) {
  router.push(path);
}
</script>

<template>
  <div class="dash" v-loading="loading">
    <el-alert v-if="err" type="error" :title="err" show-icon :closable="false" />

    <!-- 欢迎条 -->
    <div class="hero">
      <div class="hero-left">
        <div class="hero-title">{{ displayName }}，欢迎回来</div>
        <div class="hero-sub">
          地磁导航综合管理平台 · 当前角色 <b>{{ roleText }}</b>
        </div>
      </div>
      <div class="hero-right">
        <div class="hero-date">{{ today }}</div>
        <el-button text class="hero-btn" @click="load">刷新数据</el-button>
      </div>
    </div>

    <!-- KPI 卡片 -->
    <el-row :gutter="16">
      <el-col v-for="s in stats" :key="s.key" :xs="24" :sm="12" :lg="6">
        <div class="kpi" :style="{ '--c': s.color, '--bg': s.bg }" @click="go(s.to)">
          <div class="kpi-head">
            <span class="kpi-label">{{ s.label }}</span>
            <span class="kpi-icon"><el-icon :size="20"><component :is="s.icon" /></el-icon></span>
          </div>
          <div class="kpi-value">
            {{ s.value }}<span class="kpi-unit">{{ s.unit }}</span>
          </div>
          <div class="kpi-hint">{{ s.hint }}</div>
        </div>
      </el-col>
    </el-row>

    <!-- 快捷入口 -->
    <el-card shadow="never" class="mt">
      <template #header>
        <div class="card-head"><span>快捷入口</span></div>
      </template>
      <div class="sc-grid">
        <div v-for="q in shortcuts" :key="q.path" class="sc" @click="go(q.path)">
          <span class="sc-bar" :style="{ background: q.color }" />
          <div class="sc-body">
            <div class="sc-title">{{ q.title }}</div>
            <div class="sc-desc">{{ q.desc }}</div>
          </div>
          <el-icon class="sc-arrow"><ArrowRight /></el-icon>
        </div>
      </div>
    </el-card>
  </div>
</template>

<style scoped>
.dash {
  display: flex;
  flex-direction: column;
  gap: 14px;
}
/* 欢迎条：原型 HUD 横幅（直角 + 青色描边 + 渐变） */
.hero {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 16px 20px;
  border: 1px solid var(--hud-border);
  border-left: 3px solid var(--hud-accent);
  color: var(--hud-text);
  background: linear-gradient(90deg, var(--hud-accent-dim), transparent 55%), var(--hud-panel);
}
.hero-title {
  font-size: 18px;
  font-weight: 700;
  letter-spacing: 0.3px;
}
.hero-sub {
  margin-top: 6px;
  font-size: 12px;
  color: var(--hud-muted);
}
.hero-sub b {
  color: var(--hud-accent);
}
.hero-right {
  text-align: right;
}
.hero-date {
  font-size: 12px;
  font-family: var(--hud-mono);
  letter-spacing: 0.4px;
  color: var(--hud-muted);
}
.hero-btn {
  color: var(--hud-accent);
  margin-top: 4px;
}
.hero-btn:hover {
  color: #fff;
}
/* KPI：原型 .kpi（左青色竖条 hover 显现） */
.kpi {
  position: relative;
  background: var(--hud-panel);
  border: 1px solid var(--hud-border);
  padding: 14px 16px;
  margin-bottom: 14px;
  cursor: pointer;
  transition: border-color 0.15s, box-shadow 0.15s;
}
.kpi::before {
  content: '';
  position: absolute;
  top: 0;
  left: 0;
  width: 3px;
  height: 100%;
  background: var(--c, var(--hud-accent));
  opacity: 0;
  transition: opacity 0.15s;
}
.kpi:hover {
  border-color: var(--c, var(--hud-accent));
  box-shadow: var(--hud-glow);
}
.kpi:hover::before {
  opacity: 1;
}
.kpi-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.kpi-label {
  font-size: 10px;
  color: var(--hud-muted);
  text-transform: uppercase;
  letter-spacing: 0.8px;
  font-family: var(--hud-mono);
}
.kpi-icon {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 34px;
  height: 34px;
  color: var(--c);
  background: var(--bg);
}
.kpi-value {
  margin-top: 8px;
  font-size: 28px;
  font-weight: 700;
  line-height: 1;
  color: var(--c);
  font-family: var(--hud-mono);
}
.kpi-unit {
  margin-left: 4px;
  font-size: 12px;
  font-weight: 400;
  color: var(--hud-muted);
}
.kpi-hint {
  margin-top: 8px;
  font-size: 11px;
  color: var(--hud-muted);
}
.mt {
  margin-top: 0;
}
.card-head {
  font-weight: 600;
  font-size: 11px;
  color: var(--hud-muted);
  text-transform: uppercase;
  letter-spacing: 0.6px;
  font-family: var(--hud-mono);
}
.sc-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(240px, 1fr));
  gap: 10px;
}
.sc {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 12px 14px;
  border: 1px solid var(--hud-border);
  background: var(--hud-panel2);
  cursor: pointer;
  transition: border-color 0.2s, background 0.2s;
}
.sc:hover {
  border-color: var(--hud-accent);
  background: var(--hud-panel);
  box-shadow: var(--hud-glow);
}
.sc-bar {
  width: 3px;
  height: 32px;
}
.sc-body {
  flex: 1;
}
.sc-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--hud-text);
}
.sc-desc {
  margin-top: 2px;
  font-size: 11px;
  color: var(--hud-muted);
}
.sc-arrow {
  color: var(--hud-muted);
}
</style>
