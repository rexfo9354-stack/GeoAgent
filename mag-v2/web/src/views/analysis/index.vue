<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { ElMessage } from 'element-plus';
import PageHead from '@/components/PageHead.vue';
import {
  fetchAnalysisMissions,
  fetchAnalysisOverview,
  type AnalysisMissionOption,
  type AnalysisOverview
} from '@/api/mag/analysis';
import { MISSION_STATUS, MISSION_TYPE, dictOf, textOf } from '@/config/biz-dict';

const loading = ref(false);
const optionsLoading = ref(false);
const missions = ref<AnalysisMissionOption[]>([]);
const missionId = ref<number | undefined>(undefined);
const deviationThreshold = ref(25);
const overview = ref<AnalysisOverview | null>(null);

const selectedMission = computed(() => missions.value.find((m) => m.id === missionId.value) ?? null);
const mission = computed(() => overview.value?.mission ?? null);
const coverage = computed(() => overview.value?.coverage ?? null);
const altitude = computed(() => overview.value?.altitude ?? null);
const track = computed(() => overview.value?.track ?? null);
const deviation = computed(() => track.value?.deviation ?? null);

const stats = computed(() => [
  {
    label: '覆盖率',
    value: coverage.value?.computedRatio != null ? (coverage.value.computedRatio * 100).toFixed(1) : '—',
    unit: coverage.value?.computedRatio != null ? '%' : '',
    tone: 'ok' as const
  },
  {
    label: '覆盖格点',
    value: coverage.value ? `${coverage.value.cellCovered ?? 0}/${coverage.value.cellTotal ?? 0}` : '—'
  },
  {
    label: '平均高度',
    value: altitude.value?.avg ?? '—',
    unit: altitude.value?.available ? 'm' : ''
  },
  {
    label: '航迹长度',
    value: track.value?.lengthM != null ? (track.value.lengthM / 1000).toFixed(2) : '—',
    unit: track.value?.lengthM != null ? 'km' : ''
  },
  {
    label: '偏差 P95',
    value: deviation.value?.p95M ?? '—',
    unit: deviation.value ? 'm' : '',
    tone:
      deviation.value && deviation.value.overLimitCount > 0 ? ('warn' as const) : ('default' as const)
  }
]);

const optionLabel = (m: AnalysisMissionOption) =>
  `${m.code}${m.name ? ` · ${m.name}` : ''}（${m.navPointCount} 点）`;

const altitudeMaxCount = computed(() =>
  Math.max(1, ...(altitude.value?.bins ?? []).map((b) => b.count))
);

/** 规划航线与航迹区域不匹配时隐藏规划折线，避免 SVG 缩放失真。 */
const showPlanned = computed(
  () => !!track.value?.planned?.length && !track.value?.plannedMismatch
);

const trackBounds = computed(() => {
  const pts = [...(showPlanned.value ? (track.value?.planned ?? []) : []), ...(track.value?.actual ?? [])];
  if (!pts.length) return null;
  let minLon = Number.POSITIVE_INFINITY;
  let maxLon = Number.NEGATIVE_INFINITY;
  let minLat = Number.POSITIVE_INFINITY;
  let maxLat = Number.NEGATIVE_INFINITY;
  for (const [lon, lat] of pts) {
    minLon = Math.min(minLon, lon);
    maxLon = Math.max(maxLon, lon);
    minLat = Math.min(minLat, lat);
    maxLat = Math.max(maxLat, lat);
  }
  const padLon = Math.max((maxLon - minLon) * 0.06, 0.0002);
  const padLat = Math.max((maxLat - minLat) * 0.06, 0.0002);
  return {
    minLon: minLon - padLon,
    maxLon: maxLon + padLon,
    minLat: minLat - padLat,
    maxLat: maxLat + padLat
  };
});

const TRACK_W = 800;
const TRACK_H = 380;
const TRACK_PAD = 18;

function project(lon: number, lat: number) {
  const b = trackBounds.value!;
  const x = TRACK_PAD + ((lon - b.minLon) / (b.maxLon - b.minLon)) * (TRACK_W - TRACK_PAD * 2);
  const y = TRACK_H - TRACK_PAD - ((lat - b.minLat) / (b.maxLat - b.minLat)) * (TRACK_H - TRACK_PAD * 2);
  return [x, y] as const;
}

function toPath(coords?: number[][]) {
  if (!trackBounds.value || !coords?.length) return '';
  return coords
    .map(([lon, lat], i) => {
      const [x, y] = project(lon, lat);
      return `${i === 0 ? 'M' : 'L'}${x.toFixed(1)},${y.toFixed(1)}`;
    })
    .join(' ');
}

const plannedPath = computed(() => (showPlanned.value ? toPath(track.value?.planned) : ''));
const actualPath = computed(() => toPath(track.value?.actual));
const startPoint = computed(() => {
  const first = track.value?.actual?.[0];
  return first ? project(first[0], first[1]) : null;
});
const endPoint = computed(() => {
  const list = track.value?.actual ?? [];
  const last = list[list.length - 1];
  return last ? project(last[0], last[1]) : null;
});

async function loadMissions() {
  optionsLoading.value = true;
  try {
    const res = await fetchAnalysisMissions({ limit: 200 });
    missions.value = res.data?.missions ?? [];
    if (!missionId.value || !missions.value.some((m) => m.id === missionId.value)) {
      missionId.value = (
        missions.value.find((m) => m.navPointCount > 0 && m.geoMatchWithTrack) ??
        missions.value.find((m) => m.navPointCount > 0 && m.hasPlannedRoute) ??
        missions.value.find((m) => m.navPointCount > 0) ??
        missions.value[0]
      )?.id;
    }
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '加载任务列表失败');
  } finally {
    optionsLoading.value = false;
  }
}

async function loadOverview() {
  if (!missionId.value) {
    overview.value = null;
    return;
  }
  loading.value = true;
  try {
    const res = await fetchAnalysisOverview({
      missionId: missionId.value,
      deviationThresholdM: deviationThreshold.value
    });
    overview.value = res.data ?? null;
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '加载分析数据失败');
  } finally {
    loading.value = false;
  }
}

async function refreshAll() {
  await loadMissions();
  await loadOverview();
}

const fmtRatio = (v?: number | null) => (v == null ? '—' : `${(v * 100).toFixed(1)}%`);
const fmtDuration = (sec?: number | null) => {
  if (sec == null) return '—';
  if (sec < 60) return `${sec} s`;
  return `${Math.floor(sec / 60)} min ${sec % 60} s`;
};

onMounted(async () => {
  await loadMissions();
  await loadOverview();
});
</script>

<template>
  <div class="admin-page">
    <PageHead :stats="stats">
      <template #actions>
        <el-button :loading="optionsLoading" @click="loadMissions">刷新任务</el-button>
        <el-button type="primary" :loading="loading" @click="loadOverview">加载分析</el-button>
      </template>
    </PageHead>

    <el-card shadow="never">
      <el-form inline @submit.prevent>
        <el-form-item label="飞行任务">
          <el-select
            v-model="missionId"
            filterable
            clearable
            placeholder="选择任务"
            style="width: 360px"
            :loading="optionsLoading"
            @change="loadOverview"
          >
            <el-option v-for="m in missions" :key="m.id" :label="optionLabel(m)" :value="m.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="偏差阈值">
          <el-input-number
            v-model="deviationThreshold"
            :min="1"
            :max="500"
            :step="5"
            controls-position="right"
            style="width: 120px"
            @change="loadOverview"
          />
          <span class="unit-hint">m</span>
        </el-form-item>
        <el-form-item v-if="selectedMission">
          <el-tag size="small" effect="plain">
            {{ textOf(MISSION_TYPE, selectedMission.missionType) }}
          </el-tag>
          <el-tag
            v-if="selectedMission.status"
            size="small"
            effect="plain"
            :type="dictOf(MISSION_STATUS, selectedMission.status).tag"
            style="margin-left: 6px"
          >
            {{ dictOf(MISSION_STATUS, selectedMission.status).label }}
          </el-tag>
        </el-form-item>
      </el-form>
    </el-card>

    <el-alert
      v-if="overview && !overview.available"
      :title="overview.reason || '当前任务暂无分析数据'"
      type="warning"
      :closable="false"
      show-icon
    />

    <el-row :gutter="12" v-loading="loading">
      <el-col :span="16">
        <el-card shadow="never">
          <template #header>
            <div class="admin-card-head">
              <span>覆盖率 · 项目磁图产品</span>
              <span class="summary" v-if="coverage">
                项目 #{{ coverage.projectId ?? '—' }} · {{ coverage.mapProductCount ?? 0 }} 个产品
              </span>
            </div>
          </template>
          <template v-if="coverage?.available">
            <div class="cov-summary">
              <div class="cov-metric">
                <b>{{ fmtRatio(coverage.computedRatio) }}</b>
                <span>综合覆盖率</span>
              </div>
              <div class="cov-metric">
                <b>{{ coverage.cellCovered ?? 0 }} / {{ coverage.cellTotal ?? 0 }}</b>
                <span>已覆盖格点</span>
              </div>
              <div class="cov-metric">
                <b>{{ coverage.coveredAreaKm2 ?? 0 }}</b>
                <span>覆盖面积 (km²)</span>
              </div>
            </div>
            <el-table :data="coverage.mapProducts ?? []" size="small" border>
              <el-table-column prop="mapCode" label="产品编码" min-width="130" />
              <el-table-column prop="name" label="名称" min-width="150" />
              <el-table-column prop="status" label="状态" width="100" />
              <el-table-column prop="resolutionM" label="分辨率 (m)" width="110" align="right" />
              <el-table-column label="格点覆盖" width="120" align="right">
                <template #default="{ row }">{{ row.cellCovered }} / {{ row.cellTotal }}</template>
              </el-table-column>
              <el-table-column label="计算覆盖率" width="110" align="right">
                <template #default="{ row }">{{ fmtRatio(row.computedRatio) }}</template>
              </el-table-column>
              <el-table-column label="声明覆盖率" width="110" align="right">
                <template #default="{ row }">{{ fmtRatio(row.declaredRatio) }}</template>
              </el-table-column>
              <el-table-column label="覆盖面积 (km²)" width="130" align="right">
                <template #default="{ row }">{{ row.coveredAreaKm2 }}</template>
              </el-table-column>
            </el-table>
          </template>
          <el-empty v-else :description="coverage?.reason || '暂无覆盖率数据'" :image-size="70" />
        </el-card>

        <el-card shadow="never" style="margin-top: 12px">
          <template #header>
            <div class="admin-card-head">
              <span>高度分布 · nav_result.altitude</span>
              <span class="summary" v-if="altitude?.available">
                {{ altitude.count }} 点 · min {{ altitude.min }}m / max {{ altitude.max }}m
              </span>
            </div>
          </template>
          <template v-if="altitude?.available">
            <div class="alt-bars">
              <div v-for="bin in altitude.bins ?? []" :key="bin.label" class="alt-col">
                <span class="alt-count">{{ bin.count }}</span>
                <div class="alt-track">
                  <div
                    class="alt-fill"
                    :style="{ height: `${Math.max(2, (bin.count / altitudeMaxCount) * 100)}%` }"
                  />
                </div>
                <span class="alt-label">{{ bin.label }}</span>
              </div>
            </div>
            <div class="alt-stats">
              <span>min <b>{{ altitude.min }}</b> m</span>
              <span>avg <b>{{ altitude.avg }}</b> m</span>
              <span>P50 <b>{{ altitude.p50 }}</b> m</span>
              <span>P95 <b>{{ altitude.p95 }}</b> m</span>
              <span>max <b>{{ altitude.max }}</b> m</span>
            </div>
          </template>
          <el-empty v-else :description="altitude?.reason || '暂无高度数据'" :image-size="70" />
        </el-card>

        <el-card shadow="never" style="margin-top: 12px">
          <template #header>
            <div class="admin-card-head">
              <span>航迹对比 · 规划 vs 实际</span>
              <span class="summary" v-if="track?.available">
                {{ track.pointCount }} 点 · {{ fmtDuration(track.durationSec) }}
              </span>
            </div>
          </template>
          <template v-if="track?.available">
            <svg :viewBox="`0 0 ${TRACK_W} ${TRACK_H}`" class="track-svg">
              <path v-if="plannedPath" :d="plannedPath" class="planned-line" />
              <path v-if="actualPath" :d="actualPath" class="actual-line" />
              <circle v-if="startPoint" :cx="startPoint[0]" :cy="startPoint[1]" r="5" class="start-dot" />
              <circle v-if="endPoint" :cx="endPoint[0]" :cy="endPoint[1]" r="5" class="end-dot" />
            </svg>
            <div class="track-legend">
              <span v-if="showPlanned" class="lg">
                <i class="dot planned" />规划航线（{{ track.plannedSource || '无' }}）
              </span>
              <span class="lg"><i class="dot actual" />实际航迹</span>
              <span class="lg"><i class="dot start" />起点</span>
              <span class="lg"><i class="dot end" />终点</span>
            </div>
            <div v-if="track.plannedMismatch" class="mismatch-note">
              规划航线与航迹中心相距约
              {{ Math.round((track.plannedGapM ?? 0) / 1000) }} km，已隐藏规划折线，请核对任务规划数据
            </div>
          </template>
          <el-empty v-else :description="track?.reason || '暂无航迹数据'" :image-size="70" />
        </el-card>
      </el-col>

      <el-col :span="8">
        <el-card shadow="never">
          <template #header>
            <div class="admin-card-head"><span>任务信息</span></div>
          </template>
          <el-descriptions v-if="mission" :column="1" border size="small">
            <el-descriptions-item label="任务编码">{{ mission.code || '—' }}</el-descriptions-item>
            <el-descriptions-item label="任务名称">{{ mission.name || '—' }}</el-descriptions-item>
            <el-descriptions-item label="任务类型">
              {{ textOf(MISSION_TYPE, mission.missionType) }}
            </el-descriptions-item>
            <el-descriptions-item label="状态">
              {{ dictOf(MISSION_STATUS, mission.status).label }}
            </el-descriptions-item>
            <el-descriptions-item label="高度层">{{ mission.heightLayer || '—' }}</el-descriptions-item>
            <el-descriptions-item label="进度">{{ mission.progress ?? 0 }}%</el-descriptions-item>
            <el-descriptions-item label="生成时间">
              {{ (overview?.generatedAt || '').replace('T', ' ') || '—' }}
            </el-descriptions-item>
          </el-descriptions>
          <el-empty v-else description="请选择任务" :image-size="60" />
        </el-card>

        <el-card shadow="never" style="margin-top: 12px">
          <template #header>
            <div class="admin-card-head"><span>航迹偏差（至规划折线）</span></div>
          </template>
          <template v-if="deviation">
            <div class="dev-grid">
              <div class="dev-item">
                <b>{{ deviation.meanM }}</b><span>平均偏差 (m)</span>
              </div>
              <div class="dev-item">
                <b>{{ deviation.p95M }}</b><span>P95 偏差 (m)</span>
              </div>
              <div class="dev-item">
                <b>{{ deviation.maxM }}</b><span>最大偏差 (m)</span>
              </div>
              <div class="dev-item">
                <b>{{ deviation.overLimitCount }}</b>
                <span>超限点（&gt;{{ deviation.thresholdM }}m）</span>
              </div>
            </div>
            <el-progress
              :percentage="Math.min(100, Number((deviation.overLimitRatio * 100).toFixed(1)))"
              :status="deviation.overLimitCount > 0 ? 'warning' : 'success'"
              :stroke-width="8"
            />
            <div class="dev-note">
              超限占比 {{ (deviation.overLimitRatio * 100).toFixed(1) }}% · 样本
              {{ deviation.sampleCount }} 点
            </div>
          </template>
          <el-empty
            v-else
            :description="track?.deviationReason || '暂无可对比的规划航线'"
            :image-size="60"
          />
        </el-card>

        <el-card shadow="never" style="margin-top: 12px">
          <template #header>
            <div class="admin-card-head"><span>航迹概览</span></div>
          </template>
          <div class="meta-list" v-if="track?.available">
            <div class="ml-row"><span>航迹点数</span><b>{{ track.pointCount ?? 0 }}</b></div>
            <div class="ml-row">
              <span>航迹长度</span>
              <b>{{ track.lengthM != null ? (track.lengthM / 1000).toFixed(2) : '—' }} km</b>
            </div>
            <div class="ml-row"><span>持续时间</span><b>{{ fmtDuration(track.durationSec) }}</b></div>
            <div class="ml-row"><span>开始时间</span><b>{{ track.startTs || '—' }}</b></div>
            <div class="ml-row"><span>结束时间</span><b>{{ track.endTs || '—' }}</b></div>
            <div class="ml-row">
              <span>规划折线</span>
              <b>{{ track.planned?.length ? `${track.planned.length} 点` : '无' }}</b>
            </div>
          </div>
          <el-empty v-else description="暂无航迹数据" :image-size="60" />
        </el-card>
      </el-col>
    </el-row>
  </div>
</template>

<style scoped>
.summary {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
.unit-hint {
  margin-left: 6px;
  font-size: 12px;
  color: var(--hud-muted);
}
.cov-summary {
  display: flex;
  gap: 12px;
  margin-bottom: 12px;
  flex-wrap: wrap;
}
.cov-metric {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 120px;
  padding: 8px 12px;
  border: 1px solid var(--hud-border);
  border-radius: 6px;
  background: var(--hud-panel);
}
.cov-metric b {
  font-size: 18px;
  color: var(--hud-accent);
  font-family: var(--hud-mono);
}
.cov-metric span {
  font-size: 11px;
  color: var(--hud-muted);
}
.alt-bars {
  display: flex;
  align-items: flex-end;
  gap: 8px;
  height: 180px;
  padding: 8px 4px 0;
  border-bottom: 1px solid var(--hud-border);
}
.alt-col {
  flex: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  height: 100%;
}
.alt-count {
  font-size: 11px;
  color: var(--hud-muted);
  margin-bottom: 2px;
}
.alt-track {
  flex: 1;
  width: 100%;
  display: flex;
  align-items: flex-end;
}
.alt-fill {
  width: 100%;
  border-radius: 3px 3px 0 0;
  background: linear-gradient(180deg, var(--hud-accent), rgba(0, 212, 255, 0.25));
}
.alt-label {
  font-size: 10px;
  color: var(--hud-muted);
  margin-top: 4px;
  white-space: nowrap;
}
.alt-stats {
  display: flex;
  flex-wrap: wrap;
  gap: 16px;
  margin-top: 10px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
.alt-stats b {
  color: var(--hud-text);
  font-family: var(--hud-mono);
}
.track-svg {
  width: 100%;
  display: block;
  background: var(--hud-panel);
  border: 1px solid var(--hud-border);
  border-radius: 6px;
}
.planned-line {
  fill: none;
  stroke: var(--hud-muted);
  stroke-width: 1.4;
  stroke-dasharray: 6 5;
}
.actual-line {
  fill: none;
  stroke: var(--hud-accent);
  stroke-width: 2;
  stroke-linejoin: round;
}
.start-dot {
  fill: #00e676;
}
.end-dot {
  fill: #ff5252;
}
.track-legend {
  display: flex;
  flex-wrap: wrap;
  gap: 16px;
  margin-top: 8px;
  font-size: 12px;
  color: var(--el-text-color-regular);
}
.track-legend .lg {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}
.track-legend .dot {
  width: 10px;
  height: 3px;
  border-radius: 2px;
  display: inline-block;
}
.track-legend .dot.planned {
  background: var(--hud-muted);
}
.track-legend .dot.actual {
  background: var(--hud-accent);
}
.track-legend .dot.start {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: #00e676;
}
.track-legend .dot.end {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: #ff5252;
}
.mismatch-note {
  margin-top: 8px;
  padding: 6px 10px;
  font-size: 12px;
  color: var(--el-color-warning);
  border-left: 3px solid var(--el-color-warning);
  background: var(--el-color-warning-light-9);
  border-radius: 4px;
}
.dev-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 10px;
  margin-bottom: 12px;
}
.dev-item {
  display: flex;
  flex-direction: column;
  padding: 8px 10px;
  border: 1px solid var(--hud-border);
  border-radius: 6px;
  background: var(--hud-panel);
}
.dev-item b {
  font-size: 18px;
  color: var(--hud-accent);
  font-family: var(--hud-mono);
}
.dev-item span {
  font-size: 11px;
  color: var(--hud-muted);
}
.dev-note {
  margin-top: 6px;
  font-size: 11px;
  color: var(--hud-muted);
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
  gap: 12px;
}
.ml-row span {
  color: var(--hud-muted);
  flex: none;
}
.ml-row b {
  color: var(--hud-text);
  text-align: right;
  word-break: break-all;
}
</style>
