<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { ElMessage } from 'element-plus';
import PageHead from '@/components/PageHead.vue';
import LineChart from '@/components/LineChart.vue';
import { fetchReplayBootstrap, fetchReplayMeta, fetchReplayNav, fetchReplaySeries } from '@/api/mag/replay';
import { fetchCurvesBootstrap } from '@/api/mag/curves';
import type { MagMission, MagNavPoint, MagReplayMeta, MagSeries } from '@/api/mag/types';
import { MISSION_STATUS, MISSION_TYPE, dictOf, textOf } from '@/config/biz-dict';

const loading = ref(false);
const missions = ref<MagMission[]>([]);
const missionId = ref<number | undefined>(undefined);

const meta = ref<MagReplayMeta | null>(null);
const navPoints = ref<MagNavPoint[]>([]);
const series = ref<MagSeries | null>(null);
const replayLoading = ref(false);

/** 回放游标 0-100 */
const cursor = ref(0);
const playing = ref(false);
let timer: number | null = null;

const stats = computed(() => [
  { label: '可用任务', value: missions.value.length },
  { label: '航迹点', value: navPoints.value.length },
  { label: '事件', value: meta.value?.events?.length ?? 0 },
  { label: '游标', value: cursor.value + '%' }
]);

const maxIdx = computed(() => {
  const s = series.value?.series?.mag_x?.length ?? 0;
  const n = navPoints.value.length;
  return Math.max(s, n) || 0;
});
const cursorIdx = computed(() => Math.round(((maxIdx.value - 1) * cursor.value) / 100));

const chartSeries = computed(() => {
  const s = series.value?.series ?? {};
  const out: { name: string; color?: string; values: number[] }[] = [];
  if (s.mag_x?.length) out.push({ name: 'Bx (nT)', color: '#1677ff', values: s.mag_x });
  if (s.mag_y?.length) out.push({ name: 'By (nT)', color: '#52c41a', values: s.mag_y });
  if (s.mag_z?.length) out.push({ name: 'Bz (nT)', color: '#faad14', values: s.mag_z });
  if (!out.length && navPoints.value.length) {
    out.push({ name: '纬度', color: '#1677ff', values: navPoints.value.map((p) => Number(p.lat ?? 0)) });
    out.push({ name: '经度', color: '#52c41a', values: navPoints.value.map((p) => Number(p.lon ?? 0)) });
  }
  return out;
});
const hasChart = computed(() => chartSeries.value.some((s) => s.values.length > 0));

const navPointSeries = computed(() => {
  if (!navPoints.value.length) return { series: [], labels: [] };
  return {
    series: [
      { name: '纬度', color: '#1677ff', values: navPoints.value.map((p) => Number(p.lat ?? 0)) },
      { name: '经度', color: '#52c41a', values: navPoints.value.map((p) => Number(p.lon ?? 0)) }
    ],
    labels: navPoints.value.map((p) => String(p.ts ?? '').slice(-8) || `#${p.id}`)
  };
});

const currentNav = computed(() => navPoints.value[cursorIdx.value] ?? null);

async function loadBootstrap() {
  loading.value = true;
  try {
    const [bs, cb] = await Promise.all([fetchReplayBootstrap(), fetchCurvesBootstrap()]);
    meta.value = bs.data ?? null;
    missionId.value = meta.value?.missionId ?? undefined;
    missions.value = ((cb.data as { missions?: MagMission[] })?.missions) ?? [];
    if (!missionId.value && missions.value.length) missionId.value = missions.value[0].id;
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '加载失败');
  } finally {
    loading.value = false;
  }
}

async function loadReplay() {
  if (!missionId.value) {
    ElMessage.warning('请先选择任务');
    return;
  }
  replayLoading.value = true;
  try {
    const [m, n, s] = await Promise.all([
      fetchReplayMeta({ missionId: missionId.value }),
      fetchReplayNav({ missionId: missionId.value }).catch(() => null),
      fetchReplaySeries({ missionId: missionId.value }).catch(() => null)
    ]);
    meta.value = m.data ?? null;
    navPoints.value = ((n?.data as unknown as { navResults?: MagNavPoint[] })?.navResults ?? []) as MagNavPoint[];
    series.value = (s?.data as MagSeries) ?? null;
    cursor.value = 0;
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '加载回放数据失败');
  } finally {
    replayLoading.value = false;
  }
}

function togglePlay() {
  if (playing.value) {
    playing.value = false;
    if (timer) window.clearInterval(timer);
    timer = null;
    return;
  }
  if (!maxIdx.value) {
    ElMessage.warning('当前任务暂无可回放数据');
    return;
  }
  playing.value = true;
  timer = window.setInterval(() => {
    cursor.value = Math.min(100, cursor.value + 2);
    if (cursor.value >= 100) {
      playing.value = false;
      if (timer) window.clearInterval(timer);
      timer = null;
    }
  }, 120);
}

onMounted(async () => {
  await loadBootstrap();
  await loadReplay();
});
</script>

<template>
  <div class="admin-page">
    <PageHead :stats="stats">
      <template #actions>
        <el-button :loading="loading" @click="loadBootstrap">刷新任务</el-button>
        <el-button type="primary" :loading="replayLoading" @click="loadReplay">加载回放</el-button>
      </template>
    </PageHead>

    <el-card shadow="never">
      <el-form inline @submit.prevent>
        <el-form-item label="飞行任务">
          <el-select v-model="missionId" clearable filterable placeholder="选择任务" style="width: 300px" @change="loadReplay">
            <el-option
              v-for="m in missions"
              :key="m.id"
              :label="`${m.name || m.code}（${textOf(MISSION_TYPE, m.missionType)}）`"
              :value="m.id"
            />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :disabled="!maxIdx" @click="togglePlay">
            {{ playing ? '暂停' : '播放' }}
          </el-button>
          <el-button @click="cursor = 0">回到起点</el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <el-row :gutter="12">
      <el-col :span="16">
        <el-card shadow="never" v-loading="replayLoading">
          <template #header>
            <div class="admin-card-head">
              <span>遥测时序</span>
              <span class="summary" v-if="meta">
                {{ meta.missionName || meta.missionCode }}
                <el-tag size="small" :type="dictOf(MISSION_STATUS, meta.status).tag" effect="plain">
                  {{ dictOf(MISSION_STATUS, meta.status).label }}
                </el-tag>
              </span>
            </div>
          </template>
          <LineChart v-if="hasChart" :series="chartSeries" :height="280" unit="nT" />
          <el-empty v-else description="该任务暂无可回放遥测序列" />
        </el-card>

        <el-card shadow="never" style="margin-top: 12px">
          <template #header>
            <div class="admin-card-head"><span>航迹经纬度</span></div>
          </template>
          <LineChart
            v-if="navPointSeries.series[0]?.values.length"
            :series="navPointSeries.series"
            :labels="navPointSeries.labels"
            :height="220"
          />
          <el-empty v-else description="暂无航迹点位（nav_result 表为空）" />
        </el-card>
      </el-col>

      <el-col :span="8">
        <el-card shadow="never">
          <template #header>
            <div class="admin-card-head"><span>回放控制</span></div>
          </template>
          <div class="ctrl">
            <div class="ctrl-label">进度游标</div>
            <el-slider v-model="cursor" :max="100" :disabled="!maxIdx" />
            <div class="ctrl-meta">
              <span>点位 {{ maxIdx ? cursorIdx + 1 : 0 }} / {{ maxIdx }}</span>
              <span>{{ cursor }}%</span>
            </div>
          </div>
          <el-divider />
          <div class="meta-list" v-if="meta">
            <div class="ml-row"><span>任务编码</span><b>{{ meta.missionCode || '—' }}</b></div>
            <div class="ml-row"><span>任务名称</span><b>{{ meta.missionName || '—' }}</b></div>
            <div class="ml-row"><span>航迹点数</span><b>{{ meta.navPointCount ?? navPoints.length }}</b></div>
            <div class="ml-row"><span>事件数</span><b>{{ meta.events?.length ?? 0 }}</b></div>
          </div>
        </el-card>

        <el-card shadow="never" style="margin-top: 12px">
          <template #header>
            <div class="admin-card-head"><span>当前点位</span></div>
          </template>
          <el-descriptions v-if="currentNav" :column="1" border size="small">
            <el-descriptions-item label="时间">{{ currentNav.ts || '—' }}</el-descriptions-item>
            <el-descriptions-item label="经度">{{ currentNav.lon ?? '—' }}</el-descriptions-item>
            <el-descriptions-item label="纬度">{{ currentNav.lat ?? '—' }}</el-descriptions-item>
            <el-descriptions-item label="高度">{{ currentNav.altitude ?? '—' }}</el-descriptions-item>
            <el-descriptions-item label="航向">{{ currentNav.heading ?? '—' }}</el-descriptions-item>
            <el-descriptions-item label="导航状态">{{ currentNav.navState || '—' }}</el-descriptions-item>
            <el-descriptions-item label="融合模式">{{ currentNav.fusionMode || '—' }}</el-descriptions-item>
            <el-descriptions-item label="保护级">{{ currentNav.protectionLevel ?? '—' }}</el-descriptions-item>
          </el-descriptions>
          <el-empty v-else description="拖动游标查看点位" :image-size="60" />
        </el-card>
      </el-col>
    </el-row>
  </div>
</template>

<style scoped>
.ctrl-label {
  font-size: 12px;
  color: var(--hud-muted);
  margin-bottom: 4px;
}
.ctrl-meta {
  display: flex;
  justify-content: space-between;
  font-size: 12px;
  color: var(--el-text-color-secondary);
  margin-top: -4px;
}
.meta-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.ml-row {
  display: flex;
  justify-content: space-between;
  font-size: 12px;
}
.ml-row span {
  color: var(--hud-muted);
}
.ml-row b {
  color: var(--hud-text);
}
.summary {
  font-size: 12px;
  color: var(--el-text-color-secondary);
  display: inline-flex;
  align-items: center;
  gap: 6px;
}
</style>
