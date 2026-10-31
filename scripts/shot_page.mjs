/**
 * 用 chrome-headless-shell + CDP 截整页图（无需 playwright 包）。
 * 用法：node .shot.mjs <token> <url> <out.png> [width] [height]
 */
import { spawn } from 'node:child_process';
import { mkdtempSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { setTimeout as sleep } from 'node:timers/promises';

const CHROME =
  'C:/Users/Admin/AppData/Local/ms-playwright/chromium_headless_shell-1243/chrome-headless-shell-win64/chrome-headless-shell.exe';
const PORT = 9333 + Math.floor(Math.random() * 200);
const [, , token, url = 'http://127.0.0.1:8092/pp/dashboard', out = 'shot.png', w = '1600', h = '1000', scrollSel = ''] =
  process.argv;

const profile = mkdtempSync(join(tmpdir(), 'cdp-'));
const proc = spawn(
  CHROME,
  [
    `--remote-debugging-port=${PORT}`,
    '--headless',
    '--disable-gpu',
    '--hide-scrollbars',
    '--no-first-run',
    '--no-default-browser-check',
    `--window-size=${w},${h}`,
    `--user-data-dir=${profile}`,
    'about:blank'
  ],
  { stdio: 'ignore' }
);

async function version() {
  for (let i = 0; i < 60; i++) {
    try {
      const r = await fetch(`http://127.0.0.1:${PORT}/json/version`);
      if (r.ok) return r.json();
    } catch {
      /* 还没起来 */
    }
    await sleep(250);
  }
  throw new Error('CDP 未就绪');
}

const json = await version();
const target = await (
  await fetch(`http://127.0.0.1:${PORT}/json/new?about:blank`, { method: 'PUT' })
).json();

const ws = new WebSocket(target.webSocketDebuggerUrl);
await new Promise((res, rej) => {
  ws.onopen = res;
  ws.onerror = rej;
});

let seq = 0;
const pending = new Map();
ws.onmessage = (ev) => {
  const msg = JSON.parse(ev.data);
  if (msg.id && pending.has(msg.id)) {
    const { res, rej } = pending.get(msg.id);
    pending.delete(msg.id);
    msg.error ? rej(new Error(JSON.stringify(msg.error))) : res(msg.result);
  }
};
const send = (method, params = {}) =>
  new Promise((res, rej) => {
    const id = ++seq;
    pending.set(id, { res, rej });
    ws.send(JSON.stringify({ id, method, params }));
  });

const evaluate = async (expression) => {
  const r = await send('Runtime.evaluate', { expression, returnByValue: true, awaitPromise: true });
  return r.result?.value;
};

await send('Page.enable');
await send('Runtime.enable');

// 先去同源页面把令牌塞进 localStorage（应用用 mag_web_token）
await send('Page.navigate', { url });
await sleep(2500);
await evaluate(`localStorage.setItem('mag_web_token', ${JSON.stringify(token)})`);
await send('Page.navigate', { url });
await sleep(9000);

if (scrollSel) {
  await evaluate(
    `(() => { const el = document.querySelector(${JSON.stringify(scrollSel)}); if (el) { el.scrollIntoView({ block: 'start' }); window.scrollBy(0, -70); } return !!el; })()`
  );
  await sleep(1500);
  await send('Emulation.setDeviceMetricsOverride', {
    width: +w,
    height: +h,
    deviceScaleFactor: 2,
    mobile: false
  });
  await sleep(1200);
  const shot2 = await send('Page.captureScreenshot', { format: 'png' });
  writeFileSync(out, Buffer.from(shot2.data, 'base64'));
  console.log(JSON.stringify({ out, scrolledTo: scrollSel }));
  ws.close();
  proc.kill();
  process.exit(0);
}

const dims = await evaluate(
  'JSON.stringify({h: Math.min(document.documentElement.scrollHeight, 8000), w: document.documentElement.clientWidth})'
);
const { h: fullH, w: fullW } = JSON.parse(dims);
await send('Emulation.setDeviceMetricsOverride', {
  width: Math.max(fullW, +w),
  height: fullH,
  deviceScaleFactor: 1,
  mobile: false
});
await sleep(1200);

const shot = await send('Page.captureScreenshot', {
  format: 'png',
  captureBeyondViewport: true,
  optimizeForSpeed: false
});
writeFileSync(out, Buffer.from(shot.data, 'base64'));

const title = await evaluate('document.title + " | cards=" + document.querySelectorAll(".card,.at").length');
console.log(JSON.stringify({ out, fullH, fullW, title, ua: json.Browser }));
ws.close();
proc.kill();
process.exit(0);
