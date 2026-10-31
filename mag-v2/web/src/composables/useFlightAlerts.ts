/**
 * 飞行监控阈值告警：低电量 / 掉高 / 超速 / 遥测断流。
 *
 * - 阈值本地持久化（mag.monitor.alertThresholds.v1），可在面板内即时调整；
 * - 掉高按「近 30 s 高度峰值」计算跌幅，避免单帧抖动误报；
 * - 断流按「最近一次成功收到遥测帧」的时长判定，秒级 tick 驱动；
 * - 告警条目带 since（首次触发时间），条件恢复后自动消失。
 */
import { computed, onUnmounted, ref, watch } from 'vue';
import type { Ref } from 'vue';

export type FlightAlertLevel = 'warning' | 'critical';
export type FlightAlertKey = 'link' | 'battery' | 'alt-drop' | 'overspeed';

export interface FlightAlert {
  key: FlightAlertKey;
  level: FlightAlertLevel;
  title: string;
  detail: string;
  /** 首次触发时间（epoch ms） */
  since: number;
}

export interface FlightAlertThresholds {
  /** 低电量告警（%） */
  batteryWarnPct: number;
  /** 电量严重不足（%） */
  batteryCriticalPct: number;
  /** 掉高：相对近 30 s 峰值下降米数 */
  altDropM: number;
  /** 超速：水平速度阈值（m/s） */
  speedMaxMs: number;
  /** 断流：超过多少秒未收到遥测帧 */
  linkTimeoutSec: number;
}

export interface FlightSample {
  batteryPct?: number | null;
  altitude?: number | null;
  speedMs?: number | null;
  /** 采样时间（epoch ms）；缺省按到达时间 */
  ts?: number | null;
}

export const DEFAULT_THRESHOLDS: FlightAlertThresholds = {
  batteryWarnPct: 30,
  batteryCriticalPct: 15,
  altDropM: 20,
  speedMaxMs: 15,
  linkTimeoutSec: 12
};

const STORE_KEY = 'mag.monitor.alertThresholds.v1';
const ALT_WINDOW_MS = 30_000;

function numOrNull(v: unknown): number | null {
  const n = Number(v);
  return Number.isFinite(n) ? n : null;
}

function clampNum(v: unknown, min: number, max: number, fallback: number): number {
  const n = Number(v);
  return Number.isFinite(n) ? Math.min(max, Math.max(min, n)) : fallback;
}

export function readThresholds(): FlightAlertThresholds {
  try {
    const raw = localStorage.getItem(STORE_KEY);
    const parsed = raw ? (JSON.parse(raw) as Partial<FlightAlertThresholds>) : {};
    return {
      batteryWarnPct: clampNum(parsed.batteryWarnPct, 5, 90, DEFAULT_THRESHOLDS.batteryWarnPct),
      batteryCriticalPct: clampNum(parsed.batteryCriticalPct, 1, 50, DEFAULT_THRESHOLDS.batteryCriticalPct),
      altDropM: clampNum(parsed.altDropM, 1, 500, DEFAULT_THRESHOLDS.altDropM),
      speedMaxMs: clampNum(parsed.speedMaxMs, 1, 120, DEFAULT_THRESHOLDS.speedMaxMs),
      linkTimeoutSec: clampNum(parsed.linkTimeoutSec, 3, 300, DEFAULT_THRESHOLDS.linkTimeoutSec)
    };
  } catch {
    return { ...DEFAULT_THRESHOLDS };
  }
}

/**
 * @param options.sample   当前监控样本（电量/高度/速度/时间戳）
 * @param options.enabled  仅在该视图启用时告警（避免后台页面误报）
 */
export function useFlightAlerts(options: {
  sample: Ref<FlightSample | null>;
  enabled?: Ref<boolean>;
}) {
  const thresholds = ref<FlightAlertThresholds>(readThresholds());
  const now = ref(Date.now());
  const lastFrameAt = ref<number | null>(null);
  const sinceMap = ref<Record<string, number>>({});
  /** 近 30 s 高度序列，用于掉高判定 */
  const altHistory = ref<{ ts: number; alt: number }[]>([]);

  const timer = window.setInterval(() => {
    now.value = Date.now();
  }, 1000);

  watch(
    thresholds,
    (v) => {
      try {
        localStorage.setItem(STORE_KEY, JSON.stringify(v));
      } catch {
        /* 隐私模式忽略 */
      }
    },
    { deep: true }
  );

  watch(
    () => options.sample.value,
    (s) => {
      if (!s) return;
      const alt = numOrNull(s.altitude);
      if (alt == null) return;
      const ts = numOrNull(s.ts) ?? Date.now();
      if (altHistory.value.some((h) => h.ts === ts && h.alt === alt)) return;
      altHistory.value = [...altHistory.value.filter((h) => ts - h.ts <= ALT_WINDOW_MS), { ts, alt }];
    },
    { immediate: true }
  );

  const frameAgeSec = computed<number | null>(() => {
    if (lastFrameAt.value == null) return null;
    return Math.max(0, (now.value - lastFrameAt.value) / 1000);
  });

  const alertsBase = computed<FlightAlert[]>(() => {
    if (options.enabled && !options.enabled.value) return [];
    const t = thresholds.value;
    const out: FlightAlert[] = [];

    const age = frameAgeSec.value;
    if (age != null && age >= t.linkTimeoutSec) {
      out.push({
        key: 'link',
        level: age >= t.linkTimeoutSec * 2 ? 'critical' : 'warning',
        title: '遥测断流',
        detail: `${age.toFixed(0)} s 未收到遥测帧（阈值 ${t.linkTimeoutSec} s）`,
        since: 0
      });
    }

    const s = options.sample.value;
    if (s) {
      const bat = numOrNull(s.batteryPct);
      if (bat != null && bat <= t.batteryWarnPct) {
        const critical = bat <= t.batteryCriticalPct;
        out.push({
          key: 'battery',
          level: critical ? 'critical' : 'warning',
          title: critical ? '电量严重不足' : '低电量',
          detail: `剩余 ${bat.toFixed(0)}%（告警 ${t.batteryWarnPct}% / 严重 ${t.batteryCriticalPct}%）`,
          since: 0
        });
      }

      const spd = numOrNull(s.speedMs);
      if (spd != null && spd > t.speedMaxMs) {
        out.push({
          key: 'overspeed',
          level: spd > t.speedMaxMs * 1.5 ? 'critical' : 'warning',
          title: '超速',
          detail: `${spd.toFixed(1)} m/s（阈值 ${t.speedMaxMs} m/s）`,
          since: 0
        });
      }

      const alt = numOrNull(s.altitude);
      const peak = altHistory.value.length
        ? Math.max(...altHistory.value.map((h) => h.alt))
        : null;
      if (alt != null && peak != null && peak - alt > t.altDropM) {
        out.push({
          key: 'alt-drop',
          level: peak - alt > t.altDropM * 2 ? 'critical' : 'warning',
          title: '掉高',
          detail: `当前 ${alt.toFixed(0)} m，较近 30 s 峰值 ${peak.toFixed(0)} m 下跌 ${(peak - alt).toFixed(0)} m（阈值 ${t.altDropM} m）`,
          since: 0
        });
      }
    }
    return out;
  });

  watch(
    alertsBase,
    (list) => {
      const at = Date.now();
      const next: Record<string, number> = {};
      for (const a of list) next[a.key] = sinceMap.value[a.key] ?? at;
      sinceMap.value = next;
    },
    { immediate: true }
  );

  const alerts = computed<FlightAlert[]>(() =>
    alertsBase.value.map((a) => ({ ...a, since: sinceMap.value[a.key] ?? now.value }))
  );

  /** 收到一帧遥测（或成功拉取一次位置）时调用 */
  function markFrame(at?: number) {
    lastFrameAt.value = at ?? Date.now();
  }

  /** 切换监控对象时清空高度历史与告警状态；数据新鲜度（lastFrameAt）是全局链路状态，保留 */
  function reset() {
    altHistory.value = [];
    sinceMap.value = {};
  }

  onUnmounted(() => window.clearInterval(timer));

  return { thresholds, alerts, frameAgeSec, lastFrameAt, now, markFrame, reset };
}
