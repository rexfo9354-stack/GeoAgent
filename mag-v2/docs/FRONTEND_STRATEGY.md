# 前端策略：mag-web 单前端

> 更新：2026-10-12。地磁平台仅保留 `mag-v2/web`（mag-web）作为前端。

## 1. 结论

- **mag-web**（`mag-v2/web`）为唯一前端：业务页 `/pp/*`、管理页 `/admin/*`。
- **入口**：`mag-front` 容器 `http://127.0.0.1:8092`；API 前缀 `/dev-api`、`/admin-api` 由 nginx 代理至 **mag-server :8083**（见 `scripts/nginx/front.conf`）。
- **本地开发**：Vite `127.0.0.1:5199`，默认后端 `http://127.0.0.1:8083`（`vite.config.ts`）。

## 2. 路由结构

| 前缀 | 说明 |
|------|------|
| `/pp/*` | 地磁业务（工作台、GIS、任务、磁图、监控等）；导航见 `src/config/prototype-nav.ts` |
| `/admin/system/*`、`/admin/monitor/*`、`/admin/workflow/*` | 系统/监控/工作流（含 dept/post/notice/oss、待办与流程实例） |
| `/` | 重定向至 `/pp/dashboard` |

业务 API：`src/api/mag/*`；管理 API：`src/api/system/*`。鉴权头为裸 token（`Authorization: <token>`，无 `Bearer` 前缀），由 `request.ts` 注入。

## 3. 静态资源与 public/pp 收拢

- `public/pp`：地图与部分可视化原型脚本（含 Cesium/OpenLayers）。Vite 会**原样复制**到 `dist/pp`。
- `public/pp/node_modules`（Cesium/OL/urijs/topojson 等）：是原型页的**运行时依赖**，
  由 `public/pp/index.html`、`public/pp/map-cesium.js` 以相对路径 `./node_modules/...` 加载，
  **不可删除**；会一并进入 `dist/pp`（构建产物体积的主要来源）。
- `scripts/sync-pp.mjs`：构建前校验 `public/pp` 存在性（predev/prebuild），不再从已归档的 plus-ui 同步。

### 收拢路径（降低双栈 UI 成本）

优先级：GIS / 回放等高频页 > 低频演示页。

1. **零风险卫生**：将 Cesium 等改为包管理器依赖 + Vite 打包，去掉 public 目录里的 `node_modules` 运行时加载。
2. **高频页迁移**：`/pp/gis-map`、`/pp/map-replay` 等改用 Vue 组件 + `cesium` npm 依赖，通过 `import` 打包。
3. **低频页**：保留 `public/pp` 直至被 Vue 页覆盖，逐步删减脚本。
4. 迁移期间 dist 仍同时产出 Vue 主包与 `dist/pp`，属过渡态，不应新增依赖 pp 原生脚本的页面。

## 4. 构建与部署

```text
node_modules/.bin/vue-tsc --noEmit
node_modules/.bin/vite build
```

或使用 `scripts/stack_up.ps1 -BuildUi`。生产环境 nginx 挂载 `mag-v2/web/dist` 与 `scripts/nginx/front.conf`。

## 5. 主题（HUD 深色，对齐 `/pp` 原型）

- **目标**：mag-web 全部页面（业务 `/pp/*` 与管理 `/admin/*`）的视觉语言与旧原型 `public/pp/index.html` 统一。
- **令牌来源**：`public/pp/styles.css` 的 `:root`——背景 `#060a0f`、面板 `#0c1018`/`#111820`、
  描边 `#1e3a5f`、强调色 `#00d4ff`、状态色 `#00e676/#ffc107/#ff5252`、直角（radius 0）、
  等宽大写标签（Consolas）、网格底纹与青色发光。
- **实现（不改组件结构，全站一次性生效）**：
  - `src/styles/hud.css`：在 `html.dark` 作用域内覆写 Element Plus 变量。加载顺序不可颠倒：
    `element-plus/dist/index.css` → `theme-chalk/dark/css-vars.css` → `styles/index.css` → `styles/hud.css`。
  - `index.html`：`<html class="dark">` 开启深色；`body` 网格底纹由 `hud.css` 定义。
  - 组件级变量（表格/输入框等，EP 在组件根元素就近声明同名变量）需在 `hud.css` 内**就近再覆写一次**，
    否则会被 EP 的就近声明遮蔽。
  - 页面内 scoped 样式统一改用令牌（`--hud-*` / `--el-*`），不再硬编码浅色字面量。
- **回退**：删除 `main.ts` 中 `styles/hud.css` 的引入 + 去掉 `<html class="dark">`，即回到 Element Plus 默认浅色主题。

## 6. 后端文档

REST 全景见同目录 **`API_INVENTORY.md`**（362 端点）。运行端口与凭证见仓库根 **`端口与凭证清单.md`**。
