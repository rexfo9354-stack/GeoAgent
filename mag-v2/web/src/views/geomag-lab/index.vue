<script setup lang="ts">
/**
 * 地磁场实验室壳：iframe 承载 IGRF-14 / 偶极预览；
 * 工具条支持从对齐磁测帧只读拉取测点，经 postMessage 交给实验室做主场改正。
 */
import { onMounted, ref } from 'vue';
import { ElMessage } from 'element-plus';
import { fetchCurvesBootstrap } from '@/api/mag/curves';
import { fetchAlignedMagFrames } from '@/api/mag/mag-frames';

const cacheBust = Date.now();
const frameSrc = `/pp/geomag_lab.html?v=${cacheBust}`;
const frameRef = ref<HTMLIFrameElement | null>(null);

const devices = ref<{ id: number; sn: string; label: string }[]>([]);
const deviceSn = ref('');
const hours = ref(1);
const loading = ref(false);

onMounted(async () => {
  try {
    const res = await fetchCurvesBootstrap();
    const d = (res.data ?? {}) as { devices?: { id?: number; sn?: string; model?: string }[] };
    devices.value = (d.devices ?? [])
      .map((x) => ({
        id: Number(x.id),
        sn: String(x.sn ?? ''),
        label: `${x.sn ?? '设备'} · ${x.model ?? ''}`
      }))
      .filter((x) => x.sn);
    if (devices.value.length && !deviceSn.value) deviceSn.value = devices.value[0].sn;
  } catch {
    /* bootstrap 失败时仍可 CSV 导入 */
  }
});

function postToLab(payload: unknown) {
  const win = frameRef.value?.contentWindow;
  if (!win) {
    ElMessage.warning('实验室尚未就绪');
    return;
  }
  win.postMessage({ source: 'mag-web-geomag-lab', ...((payload as object) || {}) }, window.location.origin);
}

/** API 约定为服务端本地时间 yyyy-MM-ddTHH:mm:ss（非 UTC ISO）。 */
function toLocalDateTimeParam(d: Date): string {
  const p = (n: number) => String(n).padStart(2, '0');
  return (
    `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}` +
    `T${p(d.getHours())}:${p(d.getMinutes())}:${p(d.getSeconds())}`
  );
}

function loadHefeiIgrfGrid() {
  postToLab({ type: 'load-igrf-grid', url: '/pp/geomag/hefei_igrf14_grid.csv' });
  ElMessage.success('已请求加载合肥 IGRF-14 网格');
}

async function pullAlignedFrames() {
  if (!deviceSn.value) {
    ElMessage.warning('请选择设备 SN');
    return;
  }
  loading.value = true;
  try {
    const end = new Date();
    const start = new Date(end.getTime() - Math.max(0.1, hours.value) * 3600_000);
    const res = await fetchAlignedMagFrames({
      sn: deviceSn.value,
      start: toLocalDateTimeParam(start),
      end: toLocalDateTimeParam(end),
      limit: 500,
      toleranceMs: 500
    });
    const rows = res.data ?? [];
    // GNSS alt 多为米：|alt|>20 视为米并换算为 km
    const normalized = rows
      .filter((r) => r.lat != null && r.lon != null)
      .map((r) => {
        const altRaw = r.alt != null ? Number(r.alt) : 0;
        const altKm = Math.abs(altRaw) > 20 ? altRaw / 1000 : altRaw;
        return {
          timestamp: r.ts,
          latDeg: Number(r.lat),
          lonDeg: Number(r.lon),
          altKm,
          magX: r.magX != null ? Number(r.magX) : undefined,
          magY: r.magY != null ? Number(r.magY) : undefined,
          magZ: r.magZ != null ? Number(r.magZ) : undefined
        };
      });
    if (!normalized.length) {
      ElMessage.warning('无带 GNSS 位置的磁测帧（请确认时间窗与设备）');
      return;
    }
    postToLab({ type: 'ingest-samples', samples: normalized, frame: 'ned' });
    ElMessage.success(`已推送 ${normalized.length} 个对齐测点到实验室`);
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '拉取磁测帧失败');
  } finally {
    loading.value = false;
  }
}
</script>

<template>
  <div class="geomag-lab-page">
    <div class="lab-toolbar">
      <span class="tb-title">业务测点（只读）</span>
      <el-select v-model="deviceSn" clearable filterable placeholder="设备 SN" style="width: 220px">
        <el-option v-for="d in devices" :key="d.sn" :label="d.label" :value="d.sn" />
      </el-select>
      <el-input-number v-model="hours" :min="0.1" :max="24" :step="0.5" controls-position="right" />
      <span class="tb-hint">近 N 小时</span>
      <el-button type="primary" :loading="loading" @click="pullAlignedFrames">拉取对齐帧并改正</el-button>
      <el-button type="success" plain @click="loadHefeiIgrfGrid">加载合肥 IGRF 网格</el-button>
      <a class="tb-link" href="/pp/geomag/hefei_igrf14_grid.csv" download>合肥网格 CSV</a>
      <a class="tb-link" href="/pp/geomag/sample_mag.csv" download>示例 CSV</a>
      <router-link class="tb-link" to="/pp/formula">公式</router-link>
      <router-link class="tb-link" to="/pp/mag-production">磁图生产</router-link>
    </div>
    <iframe ref="frameRef" class="lab-frame" :src="frameSrc" title="地磁场实验室" />
  </div>
</template>

<style scoped>
.geomag-lab-page {
  margin: -4px;
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.lab-toolbar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
  padding: 8px 10px;
  background: var(--hud-panel, #0c1018);
  border: 1px solid var(--hud-border, #1e3a5f);
}
.tb-title {
  font-size: 12px;
  color: var(--hud-accent, #00d4ff);
  font-weight: 600;
  letter-spacing: 0.4px;
}
.tb-hint {
  font-size: 11px;
  color: var(--hud-muted, #6b8299);
}
.tb-link {
  font-size: 12px;
  color: var(--hud-accent, #00d4ff);
  text-decoration: none;
}
.tb-link:hover {
  text-decoration: underline;
}
.lab-frame {
  display: block;
  width: 100%;
  height: calc(100vh - 150px);
  min-height: 600px;
  border: 0;
  border-radius: 2px;
  background: #0a0e14;
}
</style>
