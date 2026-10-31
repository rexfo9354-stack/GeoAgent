<script setup lang="ts">
/**
 * 飞行预览 HUD：只展示实际位姿/设备遥测；无数据字段显示「—」。
 */
export type FlightHudTelemetry = {
  model?: string | null;
  controlMode?: string | null;
  lon?: number | null;
  lat?: number | null;
  altitude?: number | null;
  pitch?: number | null;
  yaw?: number | null;
  roll?: number | null;
  verticalSpeed?: number | null;
  horizontalSpeed?: number | null;
  distHome?: number | null;
  batteryPct?: number | null;
  timeLeftSec?: number | null;
  gpsStatus?: string | null;
  satellites?: number | null;
  rtk?: boolean | null;
  source?: string | null;
};

export type FlightHudMission = {
  name?: string | null;
  scene?: string | null;
  positionNote?: string | null;
  altitudeM?: number | null;
  speedMs?: number | null;
  gpsStatus?: string | null;
  satellites?: number | null;
  batteryPct?: number | null;
  batteryTempC?: number | null;
  ambientTempC?: number | null;
  windMs?: number | null;
  visibilityKm?: number | null;
};

withDefaults(
  defineProps<{
    visible?: boolean;
    telemetry: FlightHudTelemetry;
    mission: FlightHudMission;
  }>(),
  { visible: true }
);

const emit = defineEmits<{
  locate: [];
}>();

function dash(v: unknown) {
  if (v == null || v === '') return '—';
  return String(v);
}

function fmtNum(n: number | null | undefined, digits = 2) {
  if (n == null || !Number.isFinite(n)) return '—';
  return n.toFixed(digits);
}

function fmtTimeLeft(sec: number | null | undefined) {
  if (sec == null || !Number.isFinite(sec)) return '—';
  const s = Math.max(0, Math.round(sec));
  const m = Math.floor(s / 60);
  const r = s % 60;
  return `${m}分${String(r).padStart(2, '0')}秒`;
}

function headingLabel(yaw: number | null | undefined) {
  if (yaw == null || !Number.isFinite(yaw)) return '—';
  const dirs = ['北', '东北', '东', '东南', '南', '西南', '西', '西北'];
  const i = Math.round((((yaw % 360) + 360) % 360) / 45) % 8;
  return `${Math.round(((yaw % 360) + 360) % 360)}° ${dirs[i]}`;
}

function batteryWidth(pct: number | null | undefined) {
  if (pct == null || !Number.isFinite(pct)) return 0;
  return Math.max(0, Math.min(100, pct));
}
</script>

<template>
  <div v-if="visible" class="flight-hud" aria-label="飞行预览遥测">
    <div class="hud-card hud-main">
      <header class="hud-top">
        <div class="craft">
          <span class="craft-icon" aria-hidden="true">✈</span>
          <span class="model">{{ dash(telemetry.model) }}</span>
        </div>
        <span class="mode">{{ dash(telemetry.controlMode) }}</span>
        <div class="gps">
          <span v-if="telemetry.rtk" class="rtk">RTK</span>
          <span class="sat">◉ {{ telemetry.satellites != null ? telemetry.satellites : '—' }}</span>
        </div>
      </header>
      <button type="button" class="locate-btn" @click="emit('locate')">定位到航迹</button>
      <div v-if="telemetry.source" class="src">数据源 · {{ telemetry.source }}</div>

      <section class="battery">
        <div class="bat-left">
          <div class="bat-label">电量</div>
          <div class="bat-pct">
            {{ telemetry.batteryPct != null ? Math.round(telemetry.batteryPct) + ' %' : '—' }}
          </div>
        </div>
        <div class="bat-bar">
          <div class="bat-fill" :style="{ width: batteryWidth(telemetry.batteryPct) + '%' }" />
          <span class="bat-mark l" style="left: 18%">低</span>
          <span class="bat-mark ds" style="left: 42%">返</span>
        </div>
        <div class="bat-right">
          <div class="bat-label">剩余时间</div>
          <div class="bat-time">{{ fmtTimeLeft(telemetry.timeLeftSec) }}</div>
        </div>
      </section>

      <section class="metrics">
        <div class="metric">
          <div class="m-label">相对高度</div>
          <div class="m-val">
            <template v-if="telemetry.altitude != null">{{ Math.round(telemetry.altitude) }}<small>m</small></template>
            <template v-else>—</template>
          </div>
        </div>
        <div class="metric">
          <div class="m-label">机体航向</div>
          <div class="m-val">{{ headingLabel(telemetry.yaw) }}</div>
        </div>
        <div class="metric">
          <div class="m-label">距起飞点</div>
          <div class="m-val">
            <template v-if="telemetry.distHome != null">{{ Math.round(telemetry.distHome) }}<small>m</small></template>
            <template v-else>—</template>
          </div>
        </div>
      </section>

      <section class="speeds">
        <div class="spd">
          <span class="spd-ico">↕</span>
          <span>垂直速度</span>
          <b>{{ telemetry.verticalSpeed != null ? telemetry.verticalSpeed.toFixed(1) + ' m/s' : '—' }}</b>
        </div>
        <div class="spd">
          <span class="spd-ico">↔</span>
          <span>水平速度</span>
          <b>{{ telemetry.horizontalSpeed != null ? telemetry.horizontalSpeed.toFixed(2) + ' m/s' : '—' }}</b>
        </div>
      </section>

      <section class="pose">
        <div><span>经度</span><b>{{ fmtNum(telemetry.lon, 6) }}</b></div>
        <div><span>纬度</span><b>{{ fmtNum(telemetry.lat, 6) }}</b></div>
        <div><span>高度</span><b>{{ telemetry.altitude != null ? fmtNum(telemetry.altitude, 1) + ' m' : '—' }}</b></div>
        <div><span>俯仰</span><b>{{ telemetry.pitch != null ? fmtNum(telemetry.pitch, 4) + '°' : '—' }}</b></div>
        <div><span>偏航</span><b>{{ telemetry.yaw != null ? fmtNum(telemetry.yaw, 4) + '°' : '—' }}</b></div>
        <div><span>横滚</span><b>{{ telemetry.roll != null ? fmtNum(telemetry.roll, 4) + '°' : '—' }}</b></div>
      </section>
    </div>

    <div class="hud-card hud-mission">
      <div class="mh">飞行任务状态</div>
      <dl>
        <div><dt>任务名称</dt><dd>{{ dash(mission.name) }}</dd></div>
        <div><dt>任务场景</dt><dd>{{ dash(mission.scene) }}</dd></div>
        <div><dt>飞行器位置</dt><dd>{{ dash(mission.positionNote) }}</dd></div>
        <div><dt>飞行高度</dt><dd>{{ mission.altitudeM != null ? fmtNum(mission.altitudeM, 1) + ' m' : '—' }}</dd></div>
        <div><dt>飞行速度</dt><dd>{{ mission.speedMs != null ? fmtNum(mission.speedMs, 3) + ' m/s' : '—' }}</dd></div>
        <div><dt>GPS 状态</dt><dd :class="{ ok: !!mission.gpsStatus }">{{ dash(mission.gpsStatus) }}</dd></div>
        <div><dt>卫星数量</dt><dd>{{ mission.satellites != null ? mission.satellites : '—' }}</dd></div>
        <div><dt>剩余电量</dt><dd>{{ mission.batteryPct != null ? Math.round(mission.batteryPct) + '%' : '—' }}</dd></div>
        <div><dt>电池温度</dt><dd>{{ mission.batteryTempC != null ? mission.batteryTempC + '°C' : '—' }}</dd></div>
        <div><dt>环境温度</dt><dd>{{ mission.ambientTempC != null ? fmtNum(mission.ambientTempC, 2) + '°C' : '—' }}</dd></div>
        <div><dt>风速</dt><dd>{{ mission.windMs != null ? fmtNum(mission.windMs, 2) + ' m/s' : '—' }}</dd></div>
        <div><dt>能见度</dt><dd>{{ mission.visibilityKm != null ? fmtNum(mission.visibilityKm, 3) + ' km' : '—' }}</dd></div>
      </dl>
    </div>
  </div>
</template>

<style scoped>
.flight-hud {
  pointer-events: none;
  display: flex;
  flex-direction: column;
  gap: 8px;
  max-width: 360px;
  font-family: var(--hud-font, 'Segoe UI', sans-serif);
  color: #f2f5f8;
}
.hud-card {
  background: rgba(12, 16, 24, 0.88);
  border: 1px solid rgba(255, 255, 255, 0.12);
  backdrop-filter: blur(8px);
  box-shadow: 0 8px 24px rgba(0, 0, 0, 0.35);
}
.hud-main {
  padding: 10px 12px 12px;
}
.locate-btn {
  pointer-events: auto;
  display: block;
  width: 100%;
  margin: 0 0 8px;
  padding: 6px 10px;
  border: 1px solid rgba(0, 212, 255, 0.55);
  border-radius: 3px;
  background: rgba(0, 212, 255, 0.16);
  color: #00d4ff;
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
}
.locate-btn:hover {
  background: rgba(0, 212, 255, 0.28);
}
.hud-top {
  display: grid;
  grid-template-columns: 1fr auto 1fr;
  align-items: center;
  gap: 8px;
  margin-bottom: 6px;
}
.src {
  font-size: 10px;
  color: #7f93a8;
  margin-bottom: 8px;
  font-family: var(--hud-mono, monospace);
}
.craft {
  display: flex;
  align-items: center;
  gap: 6px;
}
.craft-icon {
  color: #3ddc84;
  font-size: 14px;
}
.model {
  font-weight: 700;
  font-size: 15px;
  letter-spacing: 0.3px;
}
.mode {
  justify-self: center;
  font-size: 12px;
  color: #d7dee8;
}
.gps {
  justify-self: end;
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 12px;
  font-family: var(--hud-mono, monospace);
}
.rtk {
  color: #f0c14a;
  font-weight: 700;
}
.sat {
  color: #e8f0fe;
}
.battery {
  display: grid;
  grid-template-columns: 72px 1fr 88px;
  gap: 10px;
  align-items: center;
  margin-bottom: 12px;
}
.bat-label {
  font-size: 11px;
  color: #9aabbc;
}
.bat-pct {
  font-size: 22px;
  font-weight: 700;
  line-height: 1.1;
}
.bat-time {
  font-size: 16px;
  font-weight: 600;
  text-align: right;
}
.bat-right {
  text-align: right;
}
.bat-bar {
  position: relative;
  height: 10px;
  border-radius: 999px;
  background: linear-gradient(90deg, #e53935 0%, #fb8c00 28%, #43a047 70%);
  overflow: visible;
}
.bat-fill {
  position: absolute;
  inset: 0 auto 0 0;
  background: transparent;
  border-right: 2px solid #fff;
}
.bat-mark {
  position: absolute;
  top: -16px;
  transform: translateX(-50%);
  font-size: 10px;
  color: #cfd8e3;
}
.bat-mark::after {
  content: '';
  position: absolute;
  left: 50%;
  top: 14px;
  width: 8px;
  height: 8px;
  border: 1.5px solid #fff;
  border-radius: 50%;
  transform: translateX(-50%);
  background: #1a1f28;
}
.metrics {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 8px;
  margin-bottom: 10px;
}
.m-label {
  font-size: 11px;
  color: #9aabbc;
  margin-bottom: 2px;
}
.m-val {
  font-size: 20px;
  font-weight: 700;
  font-family: var(--hud-mono, monospace);
}
.m-val small {
  margin-left: 2px;
  font-size: 12px;
  font-weight: 500;
  color: #b8c6d4;
}
.speeds {
  display: flex;
  flex-direction: column;
  gap: 4px;
  margin-bottom: 10px;
  font-size: 12px;
  color: #c5d2df;
}
.spd {
  display: grid;
  grid-template-columns: 18px 1fr auto;
  gap: 6px;
  align-items: center;
}
.spd b {
  font-family: var(--hud-mono, monospace);
  color: #fff;
}
.spd-ico {
  color: #9aabbc;
}
.pose {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 4px 12px;
  padding-top: 8px;
  border-top: 1px solid rgba(255, 255, 255, 0.08);
  font-size: 11px;
}
.pose div {
  display: flex;
  justify-content: space-between;
  gap: 8px;
}
.pose span {
  color: #8fa3b6;
}
.pose b {
  font-family: var(--hud-mono, monospace);
  font-weight: 600;
  color: #e8f0fe;
}
.hud-mission {
  padding: 10px 12px;
}
.mh {
  font-size: 12px;
  font-weight: 700;
  color: #00d4ff;
  margin-bottom: 8px;
}
.hud-mission dl {
  margin: 0;
  display: flex;
  flex-direction: column;
  gap: 4px;
}
.hud-mission dl > div {
  display: grid;
  grid-template-columns: 84px 1fr;
  gap: 8px;
  font-size: 11px;
  line-height: 1.4;
}
.hud-mission dt {
  color: #8fa3b6;
}
.hud-mission dd {
  margin: 0;
  color: #e8f0fe;
  word-break: break-word;
}
.hud-mission dd.ok {
  color: #3ddc84;
}
</style>
