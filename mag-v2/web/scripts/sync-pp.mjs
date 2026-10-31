/**
 * /pp 原型资源校验（自持）
 *
 * 历史：`public/pp` 原先从 `plus-ui/public/pp` 同步（predev/prebuild 自动执行）。
 * 现状：plus-ui 已退役归档，`public/pp` 改为 **仓库内自持**（mag-web 自身即源头）。
 * 本脚本仅做存在性校验，不再从外部目录拷贝，避免构建期对外部路径的硬依赖。
 *
 * 注意：`public/pp/node_modules`（Cesium/OL 等）是原型页的**运行时依赖**，
 *       由 index.html / map-cesium.js 以相对路径加载，Vite 会随 public 一并复制到
 *       dist/pp；不要删除。收拢方案见 mag-v2/docs/FRONTEND_STRATEGY.md §3。
 */
import { existsSync } from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const here = path.dirname(fileURLToPath(import.meta.url));
const webRoot = path.resolve(here, '..');
const ppDir = path.resolve(webRoot, 'public/pp');

if (!existsSync(ppDir)) {
  console.error('[sync-pp] ERROR: public/pp 缺失（原型资源未随仓库提供）。');
  console.error('           请从备份恢复 mag-v2/web/public/pp 后再构建。');
  process.exit(1);
}

console.log('[sync-pp] ok: public/pp 已自持，无需外部同步');

// Bundle IGRF / field engine for geomag_lab.html
await import('./sync-geomag.mjs');
