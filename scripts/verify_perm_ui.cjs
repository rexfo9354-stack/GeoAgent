const { chromium } = require('playwright');

const BASE = 'https://127.0.0.1:8443';

async function login(username, password, tenantId) {
  const res = await fetch(`${BASE}/dev-api/auth/login`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ username, password, tenantId })
  });
  const body = await res.json();
  if (!body.data || !body.data.access_token) throw new Error(`${username} 登录失败: ${body.msg}`);
  return body.data.access_token;
}

(async () => {
  const browser = await chromium.launch({
    executablePath: 'C:/Users/Admin/AppData/Local/ms-playwright/chromium-1243/chrome-win64/chrome.exe'
  });
  const ctx = await browser.newContext({ ignoreHTTPSErrors: true, viewport: { width: 1440, height: 900 } });
  const results = [];

  for (const acc of [
    { key: 'admin-super', user: 'admin', pass: 'admin123', tenant: 1 },
    { key: 'tenantb-admin', user: 'tenantb', pass: '666666', tenant: 2 },
    { key: 'test2-readonly', user: 'test1', pass: '666666', tenant: 1 }
  ]) {
    const token = await login(acc.user, acc.pass, acc.tenant);
    const page = await ctx.newPage();
    await page.addInitScript((t) => localStorage.setItem('mag_web_token', t), token);
    await page.goto(`${BASE}/admin/system/user`, { waitUntil: 'networkidle', timeout: 45000 }).catch(() => {});
    await page.waitForTimeout(2500);

    const url = page.url();
    const hasToolbar = (await page.locator('.admin-toolbar').count()) > 0;
    const toolbar = hasToolbar ? (await page.locator('.admin-toolbar').innerText()).replace(/\s+/g, ' ').trim() : '(无工具栏/被拦截)';
    let rowOps = [];
    if (hasToolbar) {
      rowOps = (await page.locator('tbody tr').first().locator('.el-link').allInnerTexts()).map((s) => s.trim()).filter(Boolean);
    }

    await page.screenshot({ path: `E:/GeoAgent/mag-stack/tmp_perm_${acc.key}.png` });
    results.push({ account: acc.key, landedUrl: url.replace(BASE, ''), toolbar, rowOps });
    await page.close();
  }

  console.log(JSON.stringify(results, null, 2));
  await browser.close();
})().catch((e) => { console.error('FAIL', e.message); process.exit(1); });
