<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { ElMessage } from 'element-plus';
import PageHead from '@/components/PageHead.vue';
import LineChart from '@/components/LineChart.vue';
import { fetchCurvesBootstrap, fetchCurveSeries, fetchTelemetrySeries } from '@/api/mag/curves';
import type { MagMission, MagSeries } from '@/api/mag/types';
import { MISSION_STATUS, MISSION_TYPE, dictOf, textOf } from '@/config/biz-dict';

const loading = ref(false);
const missions = ref<MagMission[]>([]);
const devices = ref<{ id: number; label: string }[]>([]);

const missionId = ref<number | undefined>(undefined);
const deviceId = ref<number | undefined>(undefined);
const sampleRate = ref(100);

const series = ref<MagSeries | null>(null);
const chartLoading = ref(false);

const stats = computed(() => {
  const s = series.value?.series ?? {};
  const n = s.mag_x?.length || series.value?.timestamps?.length || 0;
  return [
    { label: '可用任务', value: missions.value.length },
    { label: '可用终端', value: devices.value.length },
    { label: '采样点数', value: n, tone: n ? ('ok' as const) : ('default' as const) },
    { label: '当前任务', value: missionId.value ?? '—' }
  ];
});

async function loadBootstrap() {
  loading.value = true;
  try {
    const res = await fetchCurvesBootstrap();
    const d = (res.data ?? {}) as { missions?: MagMission[]; devices?: unknown[] };
    missions.value = d.missions ?? [];
    devices.value = (d.devices ?? []).map((x) => {
      const o = x as { id?: number; sn?: string; model?: string };
      return { id: Number(o.id), label: `${o.sn ?? '设备'} · ${o.model ?? ''}` };
    });
    if (missions.value.length && !missionId.value) {
      missionId.value = missions.value[0].id;
    }
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '加载失败');
  } finally {
    loading.value = false;
  }
}

async function loadSeries() {
  if (!missionId.value && !deviceId.value) {
    ElMessage.warning('请先选择任务或终端');
    return;
  }
  chartLoading.value = true;
  try {
    let res;
    if (deviceId.value) {
      res = await fetchTelemetrySeries({ missionId: missionId.value, deviceId: deviceId.value });
    } else {
      res = await fetchCurveSeries({ missionId: missionId.value, sampleRateHz: sampleRate.value });
    }
    series.value = res.data ?? null;
  } catch (e) {
    series.value = null;
    ElMessage.error(e instanceof Error ? e.message : '加载曲线失败');
  } finally {
    chartLoading.value = false;
  }
}

/* 图表数据：三分量 + 合量 */
const magSeries = computed(() => {
  const s = series.value?.series ?? {};
  const out: { name: string; color?: string; values: number[] }[] = [];
  if (s.mag_x?.length) out.push({ name: 'Bx (nT)', color: '#1677ff', values: s.mag_x });
  if (s.mag_y?.length) out.push({ name: 'By (nT)', color: '#52c41a', values: s.mag_y });
  if (s.mag_z?.length) out.push({ name: 'Bz (nT)', color: '#faad14', values: s.mag_z });
  if (!out.length && series.value?.mag?.length) {
    out.push({ name: '磁场强度 (nT)', color: '#1677ff', values: series.value.mag });
  }
  return out;
});
const labels = computed(() => {
  const ts = series.value?.timestamps ?? [];
  return ts.map((t) => {
    const s = String(t);
    return s.length > 8 ? s.slice(-8) : s;
  });
});
const hasData = computed(() => magSeries.value.some((s) => s.values.length > 0));

const currentMission = computed(() => missions.value.find((m) => m.id === missionId.value));

onMounted(async () => {
  await loadBootstrap();
  await loadSeries();
});
</script>

<template>
  <div class="admin-page">
    <PageHead :stats="stats">
      <template #actions>
        <el-button :loading="loading" @click="loadBootstrap">刷新数据源</el-button>
        <el-button type="primary" :loading="chartLoading" @click="loadSeries">查询曲线</el-button>
      </template>
    </PageHead>

    <el-card shadow="never">
      <el-form inline @submit.prevent>
        <el-form-item label="飞行任务">
          <el-select v-model="missionId" clearable filterable placeholder="选择任务" style="width: 260px" @change="loadSeries">
            <el-option
              v-for="m in missions"
              :key="m.id"
              :label="`${m.name || m.code}（${textOf(MISSION_TYPE, m.missionType)}）`"
              :value="m.id"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="终端设备">
          <el-select v-model="deviceId" clearable filterable placeholder="可选，按设备取遥测" style="width: 220px" @change="loadSeries">
            <el-option v-for="d in devices" :key="d.id" :label="d.label" :value="d.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="降采样(Hz)">
          <el-input-number v-model="sampleRate" :min="1" :max="1000" :step="10" style="width: 140px" />
        </el-form-item>
      </el-form>
    </el-card>

    <el-card shadow="never" v-loading="chartLoading">
      <template #header>
        <div class="admin-card-head">
          <span>磁力三分量曲线</span>
          <span class="summary">
            <template v-if="currentMission">
              {{ currentMission.name || currentMission.code }} ·
              <el-tag size="small" :type="dictOf(MISSION_STATUS, currentMission.status).tag" effect="plain">
                {{ dictOf(MISSION_STATUS, currentMission.status).label }}
              </el-tag>
            </template>
          </span>
        </div>
      </template>
      <LineChart
        v-if="hasData"
        :series="magSeries"
        :labels="labels"
        :height="320"
        unit="nT"
      />
      <el-empty v-else description="该任务/设备暂无采样数据（新栈尚未接入时序库，可按需接入 TDengine）" />
    </el-card>
  </div>
</template>

<style scoped>
.summary {
  font-size: 12px;
  color: var(--el-text-color-secondary);
  display: inline-flex;
  align-items: center;
  gap: 6px;
}
</style>
