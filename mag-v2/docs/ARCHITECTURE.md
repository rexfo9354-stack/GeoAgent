# 地磁平台架构说明（mag-v2 单栈）

> 更新：2026-10-25  
> 关联文档：`ARCHITECTURE_REVIEW.md`、`API_INVENTORY.md`、`FRONTEND_STRATEGY.md`  
> **微服务演进（权威）**：`MICROSERVICE_EVOLUTION.md`、`PHASE0_NOTES.md`  
> 仓库根运行态拓扑：`../../ARCHITECTURE.md`

---

## 1. 目标与边界

地磁导航综合管理平台覆盖：**终端接入 → 飞行任务与航线 → 磁测数据采集 → 磁图生产与产品库 → GIS/覆盖分析 → 实时监控与回放 → 告警与审计 → 对外开放 API**。

当前仓库为 **mag-v2 单栈 · 模块化单体 + 按需 Worker**（阶段 0 完成；阶段1 #5 已拆产品 Worker）：领域 Maven 模块打进 `mag-server.jar`；`mag-product-worker` 为第二 Java 进程（认领 `prod_job`）。设备网关独立。不是全量领域微服务。

| 项 | 选型 |
|---|---|
| 用户入口 | `mag-front` nginx，`127.0.0.1:8092` |
| 业务 API | `mag-server` Spring Boot，`127.0.0.1:8083`（在线 API） |
| 产品算法 | `mag-product-worker` Spring Boot，`127.0.0.1:8085`（认领 `prod_job`） |
| 遥测落库 | `mag-telemetry-worker` Spring Boot，`127.0.0.1:8086`（Outbox→`sys_device_telemetry`） |
| 设备接入 | `device-gateway` Go，`127.0.0.1:8000`（派单 HTTP；`:9090` gRPC 遗留） |
| 主数据 | MySQL 8.4，库 `ry-vue`；运行时 `mag_app`，Flyway `mag_migrator` |
| 会话 | Redis 7，database **8** |
| 空间 | PostGIS `mag_gis`（`:5433`），由 `mag-module-spatial` 同步 |
| 地图服务 | GeoServer `:8081`，数据目录 `geoserver_data/` |

**已废弃（默认不运行）**：`ruoyi-server :8080`、`mag-proxy :81`（compose `profile=legacy`；旧 jar 源码已从仓库删除，legacy 仅作 compose 骨架，需自备 jar 才能拉起）。

**未启用中间件**：Kafka / TDengine / EMQX（见 `script/docker/docker-compose.mag-infra.yml`，生产清单明确不使用）。

---

## 2. 系统架构

### 2.1 运行时拓扑

```mermaid
flowchart TB
    subgraph Client["客户端"]
        Browser["浏览器 :8092"]
        Dev["Vite 开发 :5199"]
        Terminal["地磁终端"]
    end

    subgraph Edge["边缘"]
        Nginx["mag-front nginx"]
        GW["device-gateway :8000"]
        MQTT["mqtt-broker :18831"]
    end

    subgraph App["应用"]
        MS["mag-server :8083"]
        PW["mag-product-worker :8085"]
    end

    subgraph Data["数据与地图"]
        MY["MySQL ry-vue"]
        RD["Redis db8"]
        PG["PostGIS mag_gis"]
        GS["GeoServer"]
    end

    Browser --> Nginx
    Dev --> MS
    Nginx -->|/dev-api /admin-api| MS
    Nginx -->|/geoserver| GS
    Terminal --> MQTT --> GW
    GW -->|/mag/stream/* ingest 密钥| MS
    MS -->|HTTP /api/mission/dispatch| GW
    Browser -.->|WS 可选| GW
    MS --> MY & RD & PG
    PW -->|认领 prod_job| MY
    PW --> RD
    MS --> GS
```

### 2.2 主数据流

1. 终端 MQTT 上行 → `device-gateway` 按 `points.yml` 归一化。  
2. 网关异步 POST → `mag-server` `/mag/stream/ingest`（及 mission/reply、transfer/progress），携带 **ingest 密钥**。  
3. 任务下发：控制台 → `MagMissionStateService` 同事务写 `DISPATCHING` + `mission_dispatch_item` → `MagMissionDispatchWorker` 事务外 **HTTP POST `/api/mission/dispatch`**（dispatch 密钥）→ 网关发 MQTT `mission/down`。  
4. 回执：设备 `mission/up` → 网关 → `MagMissionReceiptController`（`/mag/stream/mission/reply` 或 `/mag/mission/receipt`）。  
5. 浏览器：REST + 可选 WS（`/ws/telemetry` 经 nginx 到网关）。

### 2.3 仓库目录

| 路径 | 说明 |
|------|------|
| `mag-v2/backend` | Maven 多模块；可执行 jar：`mag-boot`（mag-server）+ `mag-product-worker` |
| `mag-v2/web` | mag-web 前端 |
| `device-gateway` | 设备网关 |
| `script/docker` | `docker-compose.mag-stack.yml` 等 |
| `scripts` | 启停、nginx、GeoServer 同步、验收 |
| `geoserver_data` | GeoServer 持久化 |
| `GoManege` | 可选宿主运维面板 `:8090` |
| `sql` | 按域分目录的种子/补丁（`sql/README.md`） |

---

## 3. 技术架构（后端）

### 3.1 模块分层（阶段 0 后）

```mermaid
flowchart TB
    BOOT[mag-boot · MagApplication · mag-server.jar]
    SEC[mag-security · /auth]
    DEV[mag-module-device]
    MIS[mag-module-mission]
    PROD[mag-module-product]
    SP[mag-module-spatial]
    STR[mag-module-stream]
    BIZ[mag-module-biz 聚合壳]
    SYS[mag-module-system]
    WF[mag-module-workflow]
    OAPI[mag-module-openapi]
    INF[mag-infra]
    COM[mag-common]

    BOOT --> SEC & DEV & MIS & PROD & SP & STR & BIZ & SYS & WF & OAPI
    DEV & SP & PROD --> INF --> COM
    MIS --> DEV & SP & INF
    STR --> DEV
    BIZ --> DEV & MIS & PROD & SP & STR
```

依赖红线：`stream` 不依赖 `biz`；`stream`/`mission` 不 import 设备 Mapper（走 `MagDeviceQueryService`）。`biz` 保留 alarm/audit/bootstrap/dashboard/series（跨域只读聚合，写入已在各域闭环）。

端点清单由 `backend/scripts/api_inventory_scan.py` 生成（见 `API_INVENTORY.md` / `api_inventory.json`，`--check` 供 CI）。2026-10-25 重扫：372 端点；任务回执归属 `MagMissionReceiptController`。

技术栈：Spring Boot 3.3.5、Java 17、MyBatis-Plus、Sa-Token、Hutool、Warm-Flow 1.8.9、LiteFlow。

### 3.2 安全模型（摘要）

- **控制台 API**：Sa-Token，`Authorization` 裸 token（nginx 可剥 `Bearer`）。  
- **网关密钥三分**：`MAG_GW_INGEST_KEY`（回传）、`MAG_GW_DISPATCH_KEY`（派单，空则 503）、`MAG_AGENT_TOOL_KEY`（预留）；均可回退旧 `MAG_STREAM_GATEWAY_KEY`。  
- **Stream / 回执**：匿名 + `X-Mag-Gateway-Key` + 源 IP 白名单（`mag.stream.ingest-allowed-ips`）。  
- **开放 API**：`/open-api/mag/**` 独立签名鉴权。  
- **OSS**：`/resource/oss/file/**` 不再匿名。  
- **Actuator**：仅 `/actuator/health` 匿名。  
- **数据权限 / 多租户 / 异步**：R4/R6/R7 已装配（详见 `ARCHITECTURE_REVIEW.md`）。  
- **任务 / 终端**：`mission`/`device` 的 `dept_id` + Scoped Mapper；网关回传走无登录态 BaseMapper。

### 3.3 数据架构

- **主库**：MySQL `ry-vue`，运行时 `mag_app`；Flyway V1 基线 + V2 Outbox 表。  
- **遥测**：`sys_device_telemetry` + `MagIngestWriter` 背压（有界队列 / 批量写 / 队满丢弃）。  
- **任务 Outbox**：`mission_dispatch_item`（PENDING → GATEWAY_ACCEPTED → ACKED；失败/超时可重试）。  
- **PostGIS**：`mag-module-spatial` 同步；断点续跑 `POST /mag/infra/postgis/sync-resume`。  
- **连接池**：Hikari `MAG_DB_POOL_*`。

---

## 4. 技术架构（前端 mag-web）

| 路由 | 内容 |
|------|------|
| `/pp/*` | 20 个业务页（`prototype-nav.ts`） |
| `/admin/system/*`、`/admin/monitor/*` | 8 个管理页（`admin-nav.ts`） |
| `/login` | 登录 |

- 生产：nginx `front.docker.conf`（容器）或 `front.conf`（宿主挂载）→ `mag-server:8083`。  
- 开发：Vite `:5199`，`VITE_APP_BACKEND` 默认 `http://127.0.0.1:8083`。  
- **地图资产**：`public/pp`（Cesium/OpenLayers 等）构建至 `dist/pp`；`/pp/gis-map` 以 iframe 嵌入 `public/pp` 做 2D/3D 可视化，业务 CRUD 在 `/pp/gis` 等原生页。

API 封装：RuoYi 风格 `{ code, msg, data }`，列表 `{ rows, total }`；大量页面使用 **`/mag/*/bootstrap`** 聚合首屏（BFF 风格）。

---

## 5. 业务架构

### 5.1 能力域与 API 映射

| 能力域 | 典型实体/能力 | 主要 API 前缀 |
|--------|----------------|---------------|
| 任务作业 | Mission、Plan、Review、状态机 | `/mag/mission`、`/mag/plan` |
| 终端 | Device、Group、Cert、Transfer | `/mag/device`、`/mag/group` |
| 磁图产品 | MapProduct、publish/gray/deprecate | `/mag/mapprod` |
| 导航 | NavResult | `/mag/nav` |
| 覆盖 | CoverageCell | `/mag/coverage` |
| 数据源 | DataSource | `/mag/datasource` |
| 空间/GIS | SpatialObject、类型树、冲突检测 | `/mag/spatial`、`/mag/gis` |
| 生产/算法 | ProdJob、Algo、Python 调度 | `/mag/prod`、`/mag/algo`、bootstrap `/mag/python` |
| 监控 | Telemetry、Positions、Gateway live | `/mag/monitor/*`、`/mag/stream/*` |
| 治理 | Alarm、Audit、ApiClient、Infra 探活 | `/mag/alarm`、`/mag/audit`、`/mag/infra` |
| 横切 | 系统管理、工作流、开放 API | `/system/*`、`/workflow/*`、`/open-api/mag/*` |

### 5.2 业务页面与侧栏（mag-web）

| 分组 | 页面（路由 `/pp/…`） |
|------|----------------------|
| 概览 | dashboard |
| 业务 | gis、gis-map、tasks、mission-plan、devices、data、curves |
| 生产 | mag-production、magmap、algo、python、datasource |
| 监控 | live-monitor、replay、gateway、alerts |
| 系统 | audit、api、ops、gaps |

管理端（`/admin/…`）：用户、角色、菜单、字典、参数、在线用户、操作日志、登录日志。

需求对照：页面 **gaps** 读取库表 `gap_checklist`、`rf_route_index`（种子见 `sql/_bootstrap/seed_v6_pages.sql`），用于跟踪原型需求落地状态。

---

## 6. 部署

### 6.1 默认 Compose 服务链

`script/docker/docker-compose.mag-stack.yml`：

`ruoyi-mysql` · `ruoyi-redis` · `mqtt-broker` · `mag-postgis` · `geoserver` · **mag-server** · **mag-product-worker** · **mag-front** · **device-gateway`

一键：`scripts/stack_up.ps1`；全栈脚本：`scripts/start_all.ps1`。

### 6.2 端口速查

见仓库根 **`端口与凭证清单.md`**（8092 入口、8083 API、8000 网关、8081 GeoServer、5433 PostGIS 等）。

### 6.3 可选运维

**GoManege**（`:8090`）：探活 8083/8092/8000，托管 gateway 与 mag-server jar（宿主路径见 `GoManege/manifest/config/config.yaml`）。未纳入 compose。

---

## 7. 业务满足度评估（2026-10-12）

### 7.1 地磁主链路：基本满足「试点 / 内网演示」

| 业务环节 | 后端 | 前端 | 判断 |
|----------|------|------|------|
| 任务与航线 | 完整 CRUD + plan/validate | tasks、mission-plan 原生 REST | 满足主流程 |
| 终端注册与分组 | device/group/cert | devices | 满足 |
| 遥测接入 | stream ingest + 网关（R3 背压：有界队列 + 独立线程池 + 批量写） | gateway、live-monitor | 满足；高采样依赖 MySQL 容量策略 |
| 磁图生产与产品 | prod/mapprod 状态机 | mag-production、magmap | 满足 |
| GIS 与 2D/3D | spatial/gis + GeoServer | gis 原生 + gis-map（业务图层/监控 2D 原生，dual/replay/dash 三维仍 pp iframe） | 功能有；三维 Cesium bundle 化列入 P3 评估 |
| 数据检索与曲线 | data catalog、series | data、curves | 满足 |
| 算法与调度 | algo 任务表 + bootstrap | algo、python | 满足演示；Worker 真实调度深度依赖环境 |
| 回放 | replay meta/series | replay | 满足 |
| 告警/审计/API | alarm/audit/client | alerts、audit、api | 满足 |
| 运维探活 | infra probe | ops | 满足 |
| 需求跟踪 | gap_checklist | gaps | 满足过程管理 |

### 7.2 尚未满足或仅部分满足「生产级地磁平台」

1. **多项目 / 多部门隔离**：后端**数据权限拦截器已装配**（R4，系统系表生效）且**租户行级隔离已装配**（R6，2026-10-14，SQL 层强制）；`mission`/`device` 无部门列暂未纳入；前端无「租户/项目切换」产品形态 → 多租户**隔离层已达成，管理面仍部分满足**。  
2. **工作流与审批**：待办页可办理（通过 `completeTask`、驳回 `backProcess`）。流程设计器仍缺。  
3. **系统管理完整性**：admin 已扩至 dept/post/notice/oss + 原 8 页；代码生成、缓存监控、工作流设计等仍无界面。  
4. **GIS 产品化**：`gis-map` 默认「业务图层」用 Vue 绘制 `/mag/spatial/export` 的 GeoJSON；**监控视图已原生 2D**（`/mag/monitor/positions` + WS 帧驱动刷新，2026-10-22）；双屏 / 回放 / 总览（依赖 Cesium 3D）仍走 `public/pp` iframe。`gis` 已支持 **user_pattern**（TM-01）。  
5. **多租户 / 数据权限**：数据权限（系统系表）与租户行级隔离（R6，SQL 层）均已装配且经实机复验（2026-10-22 发现装配点被编码乱码吞行导致静默失效，已修复并 13/13 回归）；**租户管理 UI、登录租户选择与顶栏切换已上线（实机冒烟通过）**，`mag_tenant` 现为 2 租户试点（default + pilot-b），`verify_multi_tenant.py` 11 PASS / 0 FAIL，见 §3.3、`ARCHITECTURE_REVIEW.md` §7。

---

## 8. 架构缺口与解决步骤

> **2026-10-12 落地**：P0 与 P1（本表）已在仓库内实施；P2/P3 部分落地（2026-10-22 专项见 §8 表内标注）。

### P0 — 生产安全与运维真相 ✅

| 步骤 | 状态 | 说明 |
|------|------|------|
| P0-1 | ✅ | 强密钥默认值 + `script/docker/.env.example`；compose / gateway yaml 对齐 |
| P0-2 | ✅ | compose 默认 IP 白名单收窄为 `172.17–172.19/16` + 回环 |
| P0-3 | ✅ | 已从 `docker-compose.mag-stack.yml` **删除** ruoyi-server / mag-proxy |
| P0-4 | ✅ | `front.docker.conf` 全量 8083；`front.conf` 注释与端口清单一致 |

### P1 — 数据与实时容量 ✅

| 步骤 | 状态 | 说明 |
|------|------|------|
| P1-1 | ✅ | `scripts/run_telemetry_retention.ps1` |
| P1-2 | ✅ | `mag-v2/docs/TELEMETRY_SLA.md` |
| P1-3 | ✅ | 明确 MySQL 单表方案（未启 Kafka/TDengine） |
| P1-4 | ✅ | `GET /mag/infra/postgis/sync-status` + ops 页告警 + 探活卡片文案；**R2b'（2026-10-14）**：单元级退避重试 + 断点续跑 `POST /mag/infra/postgis/sync-resume` + 逐单元 `attempts`/`failedUnit` |

### P1 — 业务产品闭环 ✅（最小可用）

| 步骤 | 状态 | 说明 |
|------|------|------|
| P1-5 | ✅ | `/admin/workflow/task-wait`、`/admin/workflow/instance` |
| P1-6 | ✅ | dept / post / notice / oss 管理页 |
| P1-7 | ✅ | GIS `user_pattern` + `sql/spatial/patch-gap-tm01-done.sql` |
| P1-8 | ✅ | `mag-v2/backend/scripts/e2e_single_stack.py`（单栈 8083） |

### P1 — 生产化硬化 ✅（2026-10-14）

| 步骤 | 状态 | 说明 |
|------|------|------|
| R6 | ✅ | 多租户行级隔离：`TenantLineInnerInterceptor` + `MagTenantLineHandler`（忽略表启动期动态探测，顺序 租户→数据权限→分页） |
| R7 | ✅ | 异步执行器：`AsyncConfig`（`@EnableAsync(proxyTargetClass=true)` + 有界 `mag-async` 池） |
| R2b' | ✅ | PostGIS 同步韧性：单元级退避重试 + 断点续跑 + 逐单元状态 |
| — | ✅ | ingest 背压可观测：丢弃/高水位节流告警（10s/次），`dropped` 入 `metrics` |
| — | ✅ | DB 连接池：Hikari `maximum-pool-size=20`/`minimum-idle=5`（`MAG_DB_POOL_*` 可覆盖） |

> 上线前剩余缺口（平台/流程范畴，非本仓库代码可闭合）见 `ARCHITECTURE_REVIEW.md` §7.2 生产化清单。

### P2 — 架构演进（8～12 周）

| 步骤 | 动作 | 验收 |
|------|------|------|
| P2-1 | ✅ **数据权限 + 多租户**：系统系表与 `mission`/`device` 的部门过滤已接上（2026-10-20，补丁 `sql/mission/patch-mission-device-dept.sql`）；租户行隔离 SQL 层装配；登录页多租户可选租户；**2026-10-22 注入第二租户试点 `pilot-b` + 账号 `tenantb`（`sql/identity/patch-tenant-pilot.sql`），docker 栈实机验证 `verify_multi_tenant.py` 11/11 全通（行级隔离/切换/越权拒绝），并修复装配点吞行导致的数据权限+租户过滤静默失效回归（e2e 13/13 复跑佐证）** | 非超管只见本部门数据与目标租户行面（实机已验证）；租户套餐/配额/租户级角色不在范围 |
| P2-2 | **gis-map 去 iframe 化**：业务图层 2D 已 Vue + GeoJSON；**monitor 视图已原生 2D（OpenLayers + `/mag/monitor/positions`，WS 帧节流刷新，2026-10-22）**；dual/replay/dash 依赖 Cesium 3D 仍由 pp iframe 承载 | 业务面（图层/监控）改 2D 无需 rebuild pp；三维待 Cesium bundle 化评估 |
| P2-3 | ✅ **Stream 隔离**：已由 R3 落地（ingest 可选秒窗限流 + 独立线程池 `MagIngestWriter` + 批量多值 INSERT + 队满快速丢弃）；拆 `mag-stream` 独立进程未做（当前不必要） | 大流量 ingest 不拖垮 CRUD —— 实机见 `ARCHITECTURE_REVIEW.md` §4 |
| P2-4 | **实时推送**：live-monitor 订阅网关 `ws://<host>/ws/telemetry`（nginx `/ws/` 反代），断线回退 5 秒 REST；**网关页已接入同一 WS（composable `useTelemetrySocket`，帧驱动节流刷新列表与实时摘要，2026-10-22）**；系统消息 `PushHelper` 仍只落库 | 业务页以推送为主、REST 为兜底 |
| P2-5 | **Bootstrap 瘦身**：✅ **核查结论（2026-10-22）——BFF 聚合面不可瘦**：`/pp` 原型（dual/replay/dash/gap 页等）直接消费全部 16 个域 bootstrap + 全局 `/mag/bootstrap`，属于「双 UI」架构的自洽契约面；✅ 前端死封装已清（`ops.ts` 的 `fetchApiBootstrap/fetchDataBootstrap`）；✅ **OpenAPI↔types 起步**：`gen_ts_types.py` 从 Java VO 生成 `types.generated.ts`（15 接口）+ `--report` 对账（业务 VO 现状多为 `Map<String,Object>` 直出，强契约面限于 bootstrap VO，后续治理方向明确） | BFF 与双 UI 自洽；类型契约有可审计生成链 |

### P3 — 文档与治理（持续）

| 步骤 | 动作 |
|------|------|
| P3-1 | ✅ **每次发版刷新 `API_INVENTORY.md`**（2026-10-22 落地：`backend/scripts/api_inventory_scan.py` 静态扫描生成 §1/§2/§5 与 `api_inventory.json`；`--check` 为 CI 闸门，手工节 §3/§4 原样保留） |
| P3-2 | ✅ **`gap_checklist` 与产品需求单双向同步**（2026-10-22 落地：需求对照页「标记完成/退回」→ `POST /mag/gaps/checklist/{id}/status` 落库（DB 为唯一事实源）；`backend/scripts/gap_sync.py` 将库内状态导出为幂等 `sql/patch-gap-checklist.generated.sql`，`--check` 提醒续提交种子） |
| P3-3 | 本文件 §7～§8 随里程碑更新（2026-10-22 已同步 P2/P3 处置状态） |

> **TODO 清零（2026-10-22）**：后端残留 TODO 全部处置——`SysSocialServiceImpl` 社会化绑定唯一性校验落地（source+authId 查重）；`FlwSpelServiceImpl` 删除校验落地（空批量/不存在记录拦截）；`StartPrepareInstanceComponent.generateBusinessCode` 定案 `WF-yyyyMMddHHmmssSSS-<4位随机>` 编号规则；工作流短信通道定位为「未接入服务商、审计留痕」的显式决策而非占位；`XcxAuthStrategy` 保持等价行为并注明决策依据。
>
> **golden 豁免外置（2026-10-22）**：已从 `golden_diff.py` 内置字典外置为 `backend/scripts/golden/KNOWN_DRIFT.json`（可审计配置）+ `golden_drift_sync.py`（JSON ↔ 内置默认 ↔ `BASELINE.md` §3 三方一致性闸门，当前 7 项 MATCH）。

---

## 9. 修订记录

| 日期 | 说明 |
|------|------|
| 2026-10-12 | 初版：单栈 mag-v2、业务满足度、缺口解决步骤 |
| 2026-10-12 | P0/P1 落地：compose 去 legacy、遥测 SLA、工作流/管理页、PostGIS 同步状态 |
| 2026-10-13 | 运行态唯一真相裁决（compose mag-stack）；新增 `scripts/stack_health.ps1`（27 项确定性断言）、`scripts/backup_data.ps1`（MySQL+PostGIS 备份+旋转）；评审/整改跟踪见 `ARCHITECTURE_REVIEW.md` |
| 2026-10-13 | **R4 数据权限拦截器落地**（系统系表生效，`e2e_single_stack` 13/13）；补鉴权失败信封（403）；`e2e_single_stack.py` 增 5 项权限用例；mission/device 隔离待决策 |
| 2026-10-13 | **R3 ingest 背压落地**（P2-3 达成）：有界队列 + 独立线程池 + 批量多值 INSERT + 队满快速丢弃/可选限流；`e2e_ingest_backpressure` 7/7；golden 基线改「结构闸门 + 7 项已知漂移豁免」35/35（`golden/BASELINE.md`）；详见 `ARCHITECTURE_REVIEW.md` §4/§5 |
| 2026-10-14 | **生产化硬化**：R6 多租户行级隔离、R7 异步执行器、R2b' PostGIS 重试+断点续跑、ingest 丢弃节流告警、Hikari 池；全量回归 27/27、13/13、11/11、7/7、golden 35/35；新增生产化清单 `ARCHITECTURE_REVIEW.md` §7 |
| 2026-10-20 | 任务/终端 `dept_id` 数据权限；待办办理（通过/驳回）；live-monitor 走网关 WebSocket；gis-map 业务图层改为原生 GeoJSON |
| 2026-10-22 | **R4/R6 租户业务化实机闭环**：`pilot-b` 双租户试点注入 + `verify_multi_tenant.py` 11/11；修复 `MybatisPlusConfig` 拦截器装配被编码乱码吞行的静默失效（数据权限+租户过滤恢复，e2e 13/13）与 `switchTenant` 会话上下文污染（免租户豁免精确查询）；gap 清单补"标记完成/退回"（`POST /mag/gaps/checklist/{id}/status`）+ `gap_sync.py` 导出闸门；monitor 视图原生 2D 实机冒烟、网关页 WS 推送标签实机冒烟；API 清单刷新 372 端点/68 Controller |
| 2026-10-25 | **阶段 0 文档对齐**：模块分层改为 device/mission/product/spatial/stream + biz 壳；派单改为 HTTP Outbox（非 gRPC）；密钥三分与 mag_app/mag_migrator；关联 MICROSERVICE_EVOLUTION / PHASE0_NOTES；重扫 API_INVENTORY（回执 → MagMissionReceiptController） |
