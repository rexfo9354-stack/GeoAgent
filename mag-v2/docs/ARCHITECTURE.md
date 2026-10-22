# 地磁平台架构说明（mag-v2 单栈）

> 更新：2026-10-13  
> 关联文档：`ARCHITECTURE_REVIEW.md`（评审与整改跟踪）、`端口与凭证清单.md`（运行态与凭证）、`API_INVENTORY.md`（362 REST 端点）、`FRONTEND_STRATEGY.md`（前端约定）

---

## 1. 目标与边界

地磁导航综合管理平台覆盖：**终端接入 → 飞行任务与航线 → 磁测数据采集 → 磁图生产与产品库 → GIS/覆盖分析 → 实时监控与回放 → 告警与审计 → 对外开放 API**。

当前仓库为 **mag-v2 单栈**：

| 项 | 选型 |
|---|---|
| 用户入口 | `mag-front` nginx，`127.0.0.1:8092` |
| 业务 API | `mag-server` Spring Boot，`127.0.0.1:8083` |
| 设备接入 | `device-gateway` Go，`127.0.0.1:8000` |
| 主数据 | MySQL 8.4，库 `ry-vue` |
| 会话 | Redis 7，database **8**（与历史 RuoYi 默认库隔离） |
| 空间 | PostGIS `mag_gis`（`:5433`），MySQL 单向同步 |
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
    GW -->|/mag/stream/*| MS
    Browser -.->|WS 可选| GW
    MS --> MY & RD & PG
    MS --> GS
```

### 2.2 主数据流（设备 → 平台）

1. 终端 MQTT 上行 → `device-gateway` 按 `points.yml` 归一化。  
2. 网关异步 POST → `mag-server` `/mag/stream/ingest`（及 mission/reply、transfer/progress）。  
3. 落库 MySQL（如 `sys_device_telemetry`）；业务页经 REST / bootstrap 查询。  
4. 浏览器实时监控：REST（`/mag/monitor/*`）+ 可选 WS（`ws://127.0.0.1:8000/ws/telemetry`）。

### 2.3 仓库目录

| 路径 | 说明 |
|------|------|
| `mag-v2/backend` | mag-server Maven 多模块 |
| `mag-v2/web` | mag-web 前端 |
| `device-gateway` | 设备网关 |
| `script/docker` | `docker-compose.mag-stack.yml` 等 |
| `scripts` | 启停、nginx、GeoServer 同步、验收 |
| `geoserver_data` | GeoServer 持久化 |
| `GoManege` | 可选宿主运维面板 `:8090` |
| `sql` | 种子、清理、补丁 |

---

## 3. 技术架构（后端）

### 3.1 模块分层

```mermaid
flowchart TB
    BOOT[mag-boot 启动 :8083]
    SEC[mag-security · /auth]
    BIZ[mag-module-biz · /mag/*]
    STR[mag-module-stream · /mag/stream/*]
    SYS[mag-module-system · system/monitor/resource/tool]
    WF[mag-module-workflow · Warm-Flow + LiteFlow]
    OAPI[mag-module-openapi · /open-api/mag/*]
    DOM[mag-domain]
    INF[mag-infra · org.mag.framework.*]
    COM[mag-common]

    BOOT --> SEC & BIZ & STR & SYS & WF & OAPI
    BIZ & STR & SYS & WF & OAPI --> DOM & INF --> COM
```

### 3.2 端点规模（静态扫描，见 API_INVENTORY.md）

| 模块 | 端点数 | 职责 |
|------|--------|------|
| mag-module-system | 146 | 用户/角色/菜单/租户/字典/OSS/代码生成/监控 |
| mag-module-biz | 142 | 地磁六域 + 生产/算法/GIS/bootstrap + 需求跟踪状态 |
| mag-module-workflow | 61 | 流程定义/实例/任务 |
| mag-module-stream | 14 | ingest、监控、控制、指标 |
| mag-module-openapi | 2 | 对外 token/bootstrap |
| mag-security | 6 | 登录/登出/验证码/租户目录与切换/me |
| mag-infra | 1 | GeoServer 同步恢复 |

> 2026-10-22 起上表由 `backend/scripts/api_inventory_scan.py` **自动扫描生成**（372 端点 / 68 Controller；此前手工记账 363 漏记租户 CRUD/租户目录切换/sync-status 共 8 个端点并截短多值映射，2026-10-22 又新增 gap 状态端点）。清单真源：`docs/api_inventory.json` + `API_INVENTORY.md`（`--check` 供 CI）。

技术栈：Spring Boot 3.3.5、MyBatis-Plus、Sa-Token、Hutool、Warm-Flow 1.8.9、LiteFlow（随 workflow 开关）。

### 3.3 安全模型（摘要）

- **控制台 API**：Sa-Token，`Authorization` 裸 token（nginx 可剥 `Bearer` 前缀）。  
- **Stream 回传**：Sa-Token **匿名** + `X-Mag-Gateway-Key` + **源 IP 白名单**（`mag.stream.ingest-allowed-ips`，支持 CIDR；compose 含 Docker 桥 `172.16.0.0/12`）。密钥 env：`MAG_STREAM_GATEWAY_KEY`。  
- **开放 API**：`/open-api/mag/**` 独立签名鉴权。  
- **OSS 文件**：`/resource/oss/file/**` **不再匿名**；展示走鉴权下载或后续签名 URL。  
- **Actuator**：仅 `/actuator/health` 匿名，`show-details=never`。  
- **数据权限**：**已装配拦截器链**（R4，2026-10-13）：`@DataPermission` 切面 → `PlusDataPermissionInterceptor`（置于分页插件前），生效面为系统系表（`sys_user`/`sys_dept`/`sys_role`/`sys_post`）。  
- **多租户行级隔离**：**已装配**（R6，2026-10-14）：`TenantLineInnerInterceptor` + `MagTenantLineHandler`。忽略表在**启动期**由 `information_schema.columns` 动态探测（仅含 `tenant_id` 列的表拼接条件，其余表自动忽略）；租户取值优先级 `TenantContext`（请求级，由 `TenantContextInterceptor` 写入）→ 登录会话 → `mag.tenant.default-tenant-id`（默认 1）。插件顺序 **租户 → 数据权限 → 分页**。开关：`mag.tenant.enabled`（默认 true）。  
- **异步执行**：**已装配**（R7，2026-10-14）：`AsyncConfig`（`@EnableAsync(proxyTargetClass=true)` + 有界 `mag-async` 线程池 + `CallerRunsPolicy`），使操作日志/登录日志/在线清理真正异步。  
- **任务 / 终端数据权限**：`mission.dept_id`、`device.dept_id`（及 `device.created_by`）由 `sql/patch-mission-device-dept.sql` 补齐。控制台列表、详情、改删走 Mapper 上带 `@DataPermission` 的 `selectScoped*` / `updateScoped*` / `deleteScoped*`；新建时 `MagOperatorContext.stamp` 写入当前部门。网关回传（`/mag/stream/*`）仍走无登录态的 BaseMapper 方法，避免匿名请求被滤成空集。超级管理员不过滤。租户管理页与登录租户选择已在前端；仅一个租户时登录页不展示切换。详见 `ARCHITECTURE_REVIEW.md` §7。

### 3.4 数据架构

- **事务与业务主数据**：MySQL `ry-vue`。  
- **遥测事实表**：`sys_device_telemetry`（ingest 唯一落库目标）；**写侧经 R3 背压管线**（`MagIngestWriter`：有界队列 + 独立线程池 + 批量多值 INSERT + 队满快速丢弃，`mag.stream.ingest.*` 可调）；保留策略见 `sql/cleanup/sys_device_telemetry_retention.sql`。  
- **PostGIS**：`mag.stream.postgis-*`，MySQL → PG 单向同步（空间 SQL / 未来 GeoServer PostGIS datastore）；**同步韧性（R2b'）**：单元级退避重试（`mag.stream.postgis-sync.max-attempts/retry-backoff-ms`）+ 断点续跑 `POST /mag/infra/postgis/sync-resume`（三表全量重载，天然幂等）。  
- **连接池**：Hikari（`mag-hikari`，`maximum-pool-size=20`/`minimum-idle=5`，`MAG_DB_POOL_*` 可覆盖）。
- **GeoServer**：Shapefile/脚本发布 + `geoserver_data` 持久化；前端 `/geoserver` 代理。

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

需求对照：页面 **gaps** 读取库表 `gap_checklist`、`rf_route_index`（种子见 `sql/seed_v6_pages.sql`），用于跟踪原型需求落地状态。

---

## 6. 部署

### 6.1 默认 Compose 服务链

`script/docker/docker-compose.mag-stack.yml`：

`ruoyi-mysql` · `ruoyi-redis` · `mqtt-broker` · `mag-postgis` · `geoserver` · **mag-server** · **mag-front** · **device-gateway`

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
| P1-7 | ✅ | GIS `user_pattern` + `sql/patch-gap-tm01-done.sql` |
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
| P2-1 | ✅ **数据权限 + 多租户**：系统系表与 `mission`/`device` 的部门过滤已接上（2026-10-20，补丁 `sql/patch-mission-device-dept.sql`）；租户行隔离 SQL 层装配；登录页多租户可选租户；**2026-10-22 注入第二租户试点 `pilot-b` + 账号 `tenantb`（`sql/patch-tenant-pilot.sql`），docker 栈实机验证 `verify_multi_tenant.py` 11/11 全通（行级隔离/切换/越权拒绝），并修复装配点吞行导致的数据权限+租户过滤静默失效回归（e2e 13/13 复跑佐证）** | 非超管只见本部门数据与目标租户行面（实机已验证）；租户套餐/配额/租户级角色不在范围 |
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
