import { getToken } from '@/utils/auth';

const baseURL = import.meta.env.VITE_APP_BASE_API || '/dev-api';

export type SseHandler = (name: string, data: any) => void;

/**
 * POST + text/event-stream：用 fetch 读流，按 `event:`/`data:` 解析后回调。
 * 不使用 axios（其 XHR 无法增量读取响应体）。
 */
export async function postSse(
  path: string,
  body: unknown,
  onEvent: SseHandler,
  signal?: AbortSignal
): Promise<void> {
  const token = getToken();
  const resp = await fetch(baseURL + path, {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      'X-Mag-Env': 'v2',
      ...(token ? { Authorization: token } : {})
    },
    body: JSON.stringify(body ?? {}),
    signal
  });
  if (!resp.ok || !resp.body) {
    let msg = `请求失败（HTTP ${resp.status}）`;
    try {
      const text = await resp.text();
      if (text) msg = text.slice(0, 240);
    } catch {
      /* 忽略读取失败 */
    }
    throw new Error(msg);
  }

  const reader = resp.body.getReader();
  const decoder = new TextDecoder('utf-8');
  let buf = '';
  for (;;) {
    const { value, done } = await reader.read();
    if (done) break;
    buf += decoder.decode(value, { stream: true });
    let idx = buf.indexOf('\n\n');
    while (idx >= 0) {
      const chunk = buf.slice(0, idx);
      buf = buf.slice(idx + 2);
      dispatch(chunk, onEvent);
      idx = buf.indexOf('\n\n');
    }
  }
  if (buf.trim()) dispatch(buf, onEvent);
}

function dispatch(chunk: string, onEvent: SseHandler) {
  let name = 'message';
  const dataLines: string[] = [];
  for (const line of chunk.split(/\r?\n/)) {
    if (line.startsWith('event:')) {
      name = line.slice(6).trim();
    } else if (line.startsWith('data:')) {
      dataLines.push(line.slice(5).trim());
    }
  }
  if (!dataLines.length) return;
  const raw = dataLines.join('\n');
  let data: any = raw;
  try {
    data = JSON.parse(raw);
  } catch {
    /* 非 JSON 原样返回 */
  }
  onEvent(name, data);
}
