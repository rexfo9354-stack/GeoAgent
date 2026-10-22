/**
 * 遥测 WebSocket 订阅（P2-2：SSE/WS 降轮询的可复用封装）。
 *
 * 协议（device-gateway /ws/telemetry）：
 *   open → send {type:'subscribe', deviceIds:[], pointCodes:[]}
 *   message → 上行帧（device_messages / online / 单条 device_id）
 *
 * 断线 5s 自动重连；组件卸载自动清理。
 */
import { onUnmounted, ref } from 'vue';

export type PushState = 'connecting' | 'live' | 'poll';

export function useTelemetrySocket(onMessage: (raw: string) => void) {
  const pushState = ref<PushState>('connecting');

  let socket: WebSocket | null = null;
  let reconnectTimer: number | null = null;

  function wsUrl() {
    const proto = window.location.protocol === 'https:' ? 'wss:' : 'ws:';
    return `${proto}//${window.location.host}/ws/telemetry`;
  }

  function connect() {
    closeSocket(false);
    pushState.value = 'connecting';
    const ws = new WebSocket(wsUrl());
    socket = ws;
    ws.onopen = () => {
      pushState.value = 'live';
      ws.send(JSON.stringify({ type: 'subscribe', deviceIds: [], pointCodes: [] }));
    };
    ws.onmessage = (ev) => onMessage(String(ev.data));
    ws.onerror = () => {
      pushState.value = 'poll';
    };
    ws.onclose = () => {
      if (socket !== ws) return;
      socket = null;
      pushState.value = 'poll';
      if (reconnectTimer !== null) window.clearTimeout(reconnectTimer);
      reconnectTimer = window.setTimeout(connect, 5000);
    };
  }

  function closeSocket(cancelReconnect = true) {
    if (reconnectTimer !== null) {
      window.clearTimeout(reconnectTimer);
      reconnectTimer = null;
    }
    if (cancelReconnect && socket) {
      socket.onclose = null;
      socket.close();
      socket = null;
    }
  }

  connect();

  onUnmounted(() => closeSocket(true));

  return { pushState };
}

/** 节流器：WS 帧驱动的强制刷新，避免每帧一次全量 reload */
export function useThrottledReload(reload: () => void, intervalMs = 3000) {
  let last = 0;
  let timer: number | null = null;
  return () => {
    const now = Date.now();
    if (now - last >= intervalMs) {
      last = now;
      reload();
    } else if (timer === null) {
      timer = window.setTimeout(() => {
        timer = null;
        last = Date.now();
        reload();
      }, intervalMs - (now - last));
    }
  };
}
