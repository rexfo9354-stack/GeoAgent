# MAG 本地市场（catalog）

本目录为只读元数据市场，**不含 API Key**。

## 目录

| 路径 | 用途 | 「安装」含义 |
|------|------|----------------|
| `providers/<id>/manifest.json` | 模型供应商卡片 | 写入 `model_provider`（可补 Key / 启用） |
| `tools/<id>/manifest.json` | Agent / 算法工具插件卡片 | 注册算法 endpoint 绑定 + `agent_app.tools` 白名单 |
| `index.json` | 模型市场总述 | — |
| `tools/index.json` | 工具市场总述 | — |

运行时读取根目录（compose 挂载 `/app/marketplace` 或 `mag.model.marketplace-dir`）：

- **providers**：`mag-model-gateway` 已实现扫描 / 安装  
- **tools**：`mag-agent-service` 扫描 / 安装（Redis 绑定）；BFF `/mag/model/marketplace/tools`；首包 `tools/ppigrf-reference/`

## providers 范式（已落地）

```
marketplace/providers/<id>/manifest.json
  id, name, vendor, type, baseUrl, defaultModel, models[],
  timeoutSeconds, capabilities[], description, docsUrl, icon, sort
```

## tools 范式（对齐扩展）

```
marketplace/tools/<id>/manifest.json
  id, name, vendor, type=algo-http|http-api|mcp|builtin-mcp|library, category, baseUrl, healthPath,
  timeoutSeconds, auth, capabilities[], tools[{name,bucket,http,...}],
  endpoints[], runtime{}, install{}, description, docsUrl, icon, sort, status
```

- catalog **只读**；密钥只出现在安装请求 / 环境变量  
- LC4j 只挂薄 `@Tool`，重计算进 `runtime.composeService`  
- 工具名进入 `agent_app.tools` 数组（与平台桶 / 知识桶并列）

## 优先插件

| id | 状态 | 说明 |
|----|------|------|
| `ppigrf-reference` | ready | 算法容器 `algo/ppigrf` + Agent `GeomagTools`；契约见 `tools/ppigrf-reference/contract.md` |
| `almanac-wmm` | external | WMM2025 MCP（`magnetic_field`）。官方是 stdio；安装时填 HTTP 端点才会登记，主机须在 MCP 白名单 |
| `noaa-ngdc` | ready | NOAA 计算器 HTTP，`ngdcMagneticField`。安装时填自己的 key，支持 WMM / IGRF / WMMHR |
| `noaa-swpc` | ready | 公开 JSON，`swpcPlanetaryKp` / `swpcKpForecast` / `swpcNoaaScales`。活动指数，不是地壳异常 |
| `mag-mcp-server` | builtin | 本仓业务 MCP（设备/任务/告警/KPI/任务下发确认/值班）。卡片只说明，不重复安装 |
| `geomag-wmm` | catalog | WMM 系数库占位。可调用的 WMM 走 Almanac 或 NGDC |
| `chaosmagpy` | catalog | CHAOS 科研模型，未封运行时 |
| `intermagnet` | catalog | 台站时序，未封运行时，不代理未授权下载 |
| `emag2-wdmam` | catalog | 磁异常网格，GIS 产品，不进对话工具 |
