/* 检测 file:// 协议 — Cesium/OL 必须通过 HTTP 访问 */
(function () {
  if (location.protocol !== 'file:') return;

  function showGuard() {
    if (document.getElementById('fileProtocolGuard')) return;
    const el = document.createElement('div');
    el.id = 'fileProtocolGuard';
    el.innerHTML = [
      '<div style="position:fixed;inset:0;z-index:99999;background:rgba(10,14,20,.97);display:flex;align-items:center;justify-content:center;padding:24px">',
      '<div style="max-width:520px;background:#161b22;border:1px solid #30363d;border-radius:12px;padding:28px;font-family:Segoe UI,Microsoft YaHei,sans-serif">',
      '<h2 style="margin:0 0 12px;color:#f85149;font-size:18px">⚠ 无法使用 file:// 打开</h2>',
      '<p style="color:#8b949e;font-size:13px;line-height:1.6;margin:0 0 16px">',
      '当前页面通过本地文件协议打开（origin 为 <code style="color:#d29922">null</code>），浏览器会拦截 Cesium 加载 ',
      '<code>approximateTerrainHeights.json</code> 等资源的 XHR 请求（CORS 策略）。',
      '<br><br>请改用 <b style="color:#58a6ff">HTTP 服务器</b> 访问。',
      '</p>',
      '<pre style="background:#0a0e14;border:1px solid #30363d;border-radius:8px;padding:14px;font-size:12px;color:#3fb950;margin:0 0 16px;overflow:auto">cd prototype\nnpm install\nnpm start</pre>',
      '<p style="color:#8b949e;font-size:12px;margin:0">或直接双击同目录下的 <b style="color:#58a6ff">start.bat</b>，会自动打开 http://localhost:8765</p>',
      '</div></div>',
    ].join('');
    document.body.appendChild(el);
  }

  if (document.body) showGuard();
  else document.addEventListener('DOMContentLoaded', showGuard);
})();
