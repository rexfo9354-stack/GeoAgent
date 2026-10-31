import { computed, onUnmounted, ref, watch } from 'vue';
import type { ComputedRef, Ref } from 'vue';
import type { MagNavPoint } from '@/api/mag/types';

/** 回放事件标记（pos 为 0..1 进度，index 为对应航迹点下标） */
export type ReplayEventMark = { pos: number; index: number; label: string; type?: string };

/** 可选倍速档位 */
export const REPLAY_SPEED_CHOICES = [0.5, 1, 2, 4, 8] as const;

const SPEED_KEY = 'mag.replay.speed.v1';

function readSpeed(): number {
  try {
    const n = Number(localStorage.getItem(SPEED_KEY));
    return (REPLAY_SPEED_CHOICES as readonly number[]).includes(n) ? n : 1;
  } catch {
    return 1;
  }
}

function writeSpeed(v: number) {
  try {
    localStorage.setItem(SPEED_KEY, String(v));
  } catch {
    /* 隐私模式下忽略 */
  }
}

/**
 * 回放播放器：连续 cursor（浮点下标）+ 整数 index（UI/滑块）。
 * 播放用 rAF 按时间推进，避免 setTimeout 整型跳点造成路径/相机一抖一抖。
 */
export function useReplayPlayback(options: {
  points: Ref<MagNavPoint[]>;
  events?: Ref<unknown[] | undefined> | ComputedRef<unknown[] | undefined>;
  /** 1x 时相邻航点间隔（ms） */
  baseIntervalMs?: number;
}) {
  /** 浮点游标：在 [0, maxIndex] 上连续滑动 */
  const cursor = ref(0);
  const playing = ref(false);
  const speed = ref(readSpeed());
  const base = Math.max(50, options.baseIntervalMs ?? 280);
  let raf = 0;
  let lastTs = 0;

  const total = computed(() => options.points.value.length);
  const maxIndex = computed(() => Math.max(total.value - 1, 0));

  const index = computed({
    get: () => Math.max(0, Math.min(maxIndex.value, Math.floor(cursor.value + 1e-9))),
    set: (v: number) => {
      cursor.value = clampCursor(v);
    }
  });

  const progress = computed(() => (total.value <= 1 ? 0 : cursor.value / (total.value - 1)));

  function clampCursor(i: number) {
    return Math.max(0, Math.min(maxIndex.value, i));
  }

  function stopRaf() {
    if (raf) {
      cancelAnimationFrame(raf);
      raf = 0;
    }
    lastTs = 0;
  }

  function frame(now: number) {
    if (!playing.value) {
      stopRaf();
      return;
    }
    if (total.value < 2) {
      playing.value = false;
      stopRaf();
      return;
    }
    if (!lastTs) lastTs = now;
    const dt = Math.min(0.05, (now - lastTs) / 1000);
    lastTs = now;
    // 1x：约每 base ms 前进 1 个航点
    cursor.value = clampCursor(cursor.value + (dt * 1000 * speed.value) / base);
    if (cursor.value >= maxIndex.value - 1e-6) {
      cursor.value = maxIndex.value;
      playing.value = false;
      stopRaf();
      return;
    }
    raf = requestAnimationFrame(frame);
  }

  function play() {
    if (total.value < 2) return;
    if (cursor.value >= maxIndex.value - 1e-6) cursor.value = 0;
    playing.value = true;
    stopRaf();
    lastTs = 0;
    raf = requestAnimationFrame(frame);
  }

  function pause() {
    playing.value = false;
    stopRaf();
    // 停在整点，方便步进/标注
    cursor.value = clampCursor(Math.round(cursor.value));
  }

  function toggle() {
    if (playing.value) pause();
    else play();
  }

  function stop() {
    pause();
    cursor.value = 0;
  }

  function step(delta: number) {
    pause();
    cursor.value = clampCursor(Math.round(cursor.value) + delta);
  }

  function seek(i: number) {
    cursor.value = clampCursor(i);
  }

  function seekProgress(p: number) {
    const ratio = Number.isFinite(p) ? Math.max(0, Math.min(1, p)) : 0;
    seek(ratio * maxIndex.value);
  }

  watch(speed, (v) => {
    writeSpeed(v);
    if (playing.value) {
      lastTs = 0;
    }
  });

  watch(options.points, () => {
    pause();
    cursor.value = 0;
  });

  const events = computed<ReplayEventMark[]>(() => {
    const raw = options.events?.value;
    if (!Array.isArray(raw) || !total.value) return [];
    return raw
      .map((e) => {
        const row = e as { pos?: number; progress?: number; label?: string; name?: string; type?: string };
        const pos = Number(row.pos ?? row.progress ?? NaN);
        const label = String(row.label || row.name || '');
        if (!Number.isFinite(pos) || !label) return null;
        const p = Math.max(0, Math.min(1, pos));
        return {
          pos: p,
          index: Math.max(0, Math.min(maxIndex.value, Math.round(p * maxIndex.value))),
          label,
          type: row.type
        };
      })
      .filter(Boolean) as ReplayEventMark[];
  });

  onUnmounted(stopRaf);

  return {
    /** 连续游标（插值用） */
    cursor,
    index,
    playing,
    speed,
    speedChoices: REPLAY_SPEED_CHOICES,
    total,
    progress,
    events,
    play,
    pause,
    toggle,
    stop,
    step,
    seek,
    seekProgress
  };
}
