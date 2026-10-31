# 阶段 0 执行说明（PHASE 0 · 边界立住，仍一个 mag-server）

> 状态：**主体已实施，阶段 0 验收未全部达成**（本文档为执行记录与验收清单；理论依据见 `MICROSERVICE_EVOLUTION.md`）。
> 未达成项：**§5.1 第 4 条「各领域使用各自数据库账号」** —— 六域账号已建、权限已用 §VERIFY 验证，但 mag-server 运行时只用 `mag_app`（全库 DML），
> 领域账号未被应用使用，数据库层隔离尚未生效。拆分为运行时多数据源需要复刻 MyBatis-Plus 自动配置（见 §7 说明），
> 本项已**显式记为遗留**，不计入阶段 0 完成。
> 执行日期：2026-10-25。阶段 0 全程未新增 Spring Boot 进程；`mag-server.jar` 为唯一后端进程。
> **2026-10-25 文档对齐**：根 `ARCHITECTURE.md`、`docs/ARCHITECTURE.md`、`TECH_ARCHITECTURE.md`、`ARCHITECTURE_REVIEW.md`、`API_INVENTORY.md`（重扫）已按本说明与源码刷新。
> **阶段1 #5（2026-10-25）**：已拆出第二进程 `mag-product-worker`（认领 `prod_job`）；在线产品 API 仍在 mag-server。compose 中 mag-server 设 `MAG_PRODUCT_WORKER_ENABLED=false`，Worker 用 `mag_prod_w`。详见 `MICROSERVICE_EVOLUTION.md` §9 阶段1 与下文 §8。

## 1. 模块拓扑（阶段0 后）

```
mag-common ──┬── mag-infra（PageQuery / MyBatis 装配 / 统一超时 HTTP 客户端）
             └── mag-security（MagOperatorContext.current()/currentDeptId()）

mag-module-device   （leaf）  device / device_cert / device_group(…) / gw_connection
                              + MagDeviceQueryService（跨域唯一查询门面）
mag-module-spatial  （leaf）  spatial_object(…) / nav_result / coverage / gis 字典
                              + PostGIS 同步 / GeoServer reload（原 biz/infra 迁入）
mag-module-mission            mission / mission_plan / mission_review / mission_dispatch_item
                              （依赖 device · spatial；Outbox 投递器 + 回执控制器）
mag-module-product  （leaf）  prod_job / prod_node / mag_map_product / data_source / calib_coeff
mag-module-stream   (遥测)    sys_device_telemetry / transfer_job（依赖 device，不再依赖 biz）
mag-module-biz      (壳)     alarm / audit / bootstrap / dashboard / series / infra-probe
                              （依赖四个领域模块 + stream；纯聚合面，无新写入方）
mag-module-openapi ──> biz；mag-boot ──> 全部
```

依赖红线（已由编译强制）：
- stream 不再依赖 biz（**C1 拆除**）；
- mission / stream 一律不 `import org.mag.device.mapper.*`（**C2**）；
- 任务回执控制器迁回 mission 模块（**C3**），stream 的回执入口不存在了。

每个新模块的类按 `org.mag.<domain>.{entity,mapper,service,controller,api,infra,vo}` 分包，
`@MapperScan`（`mag-infra ...MybatisPlusConfig`）已登记全部新 mapper 包。

## 2. 关键文件对照（旧 → 新）

| 旧位置（mag-module-biz 除非注明） | 新位置 |
| --- | --- |
| org.mag.domain.entity.{MagDevice, MagDeviceCert, MagDeviceGroup, MagGwConnection} | mag-module-device `org.mag.device.entity` |
| org.mag.domain.mapper.{上述四张表的 Mapper} | mag-module-device `org.mag.device.mapper` |
| MagDeviceService / MagDeviceGroupService | mag-module-device `org.mag.device.service` |
| MagDeviceController / MagDeviceGroupController / MagCertController / MagGwController | mag-module-device `org.mag.device.controller` |
| org.mag.domain.entity.{MagMission, MagMissionPlan, MagMissionReview, MagMissionTransitionRequest} | mag-module-mission |
| MagMissionService / MagMissionStateService | mag-module-mission |
| MagMissionController / MagPlanController | mag-module-mission |
| biz.infra.MagGatewayMissionClient | mag-module-mission `org.mag.mission.infra`（重写） |
| org.mag.domain.entity.{MagProdJob, MagProdNode, MagMapProduct, MagDataSource, MagCalibCoeff} + 5 Mapper | mag-module-product |
| MagProd* / MagMapProd* / MagDataSource* / MagCalib / MagAlgo / MagData 控制器与状态服务 | mag-module-product |
| org.mag.domain.entity.{MagSpatialObject(audit), MagNavResult, MagCoverageCell, MagGisTypeDict} + Mapper | mag-module-spatial |
| MagSpatial* / MagNav* / MagCoverage* / MagGis* 服务与控制器 | mag-module-spatial |
| biz.infra.{MagPostgisConfiguration, MagPostgisSpatialService, MagPostgisSyncService, MagGeoServerReloadService} | mag-module-spatial `org.mag.spatial.infra` |
| biz.security.MagOperatorContext | mag-security `org.mag.security`（只保留 current()/currentDeptId()）；stamp 按域下沉：`org.mag.mission.MagMissionStamper`、MagDeviceService 内部 |
| org.mag.domain.mapper.MagPageMapper | mag-infra `org.mag.framework.mybatis.mapper`（跨域只读分页工具，技术设施） |
| stream 的 org.mag.domain.{SysDeviceTelemetry(+Mapper)} | mag-module-stream `org.mag.stream.domain.*`（**同名包雷已排**） |
| transfer_job 实体/Mapper + MagTransferController | mag-module-stream `org.mag.stream.domain.*` / `org.mag.stream.controller`（遥测域收回） |
| stream.controller.MagStreamMissionReplyController | mission.controller.MagMissionReceiptController（路径兼容 `/mag/stream/mission/reply`，新增别名 `/mag/mission/receipt`） |
| MagDeviceController 的 `/mag/device/bootstrap` | biz `MagDeviceBootstrapController`（跨域聚合视图，URL 不变） |

`biz` 模块保留：MagAlarm*/MagAudit*/MagBootstrap*/MagDashboard*/MagSeries*(curves/replay/telemetry 面板)/MagInfraController(+probe)。
这些是对**已存在事实的跨域只读聚合**，阶段0 不改其读取方式（见 §7 偏差与遗留）。

## 3. 任务下发 Outbox（§5 五步落地）

- 新表 `mission_dispatch_item`（Flyway `V2__mission_dispatch_item.sql`；sql/phase0 同構授权）。
  状态机：`PENDING → GATEWAY_ACCEPTED →(回执) ACKED`；重试超限 `FAILED`；超期 `TIMEOUT`；任务取消级联 `CANCELLED`。
- `MagMissionStateService.transition(DISPATCH)` **同事务内**只做两件事：mission 置 `DISPATCHING` + 落投递记录（含 `commandId`、`expire_at`、`next_attempt_at`）。HTTP 副作用彻底出事务（**C4 半提交修复**）。
- `MagMissionDispatchWorker`（`@Scheduled`，poll `mag.mission.dispatch-poll-ms`，默认 2s）：事务外读 due 记录 → `MagGatewayMissionClient` 调网关 → 置 `GATEWAY_ACCEPTED`；失败按 `dispatch-retry-backoff-ms` 退避重试、超限 FAILED；`GATEWAY_ACCEPTED` 超过 `expire_at` 未回执 → TIMEOUT。
- 回执入口（网关→平台）迁移至 `MagMissionReceiptController`：验 `mag.stream.ingest-key`（回传方向键），按 `commandId`（新，可选）+ mission code 幂等 ACK，与投递记录对账。
- **HTTP 语义变化**：`POST /mag/mission/{id}/dispatch` 现返回 202 语义（状态 DISPATCHING=受理，不再等待网关结果）；golden 基线如断言"dispatch 同步成功"需按仓库自带工具重生成。
- 全部平台侧 `new RestTemplate()`（原 5 处：task 下发/GeoServer reload/infra probe/gateway metrics/stream control）统一注入 `mag-infra` 的 `magRestTemplate`（connect 3s / read 10s，可配 `mag.http.*`）。

## 4. 网关密钥一分为三

| 键 | env（compose/.env 已同步） | 方向 | 消费点 |
| --- | --- | --- | --- |
| `mag.stream.ingest-key` | `MAG_GW_INGEST_KEY` | gateway → platform 回传 | stream ingest / transfer / **mission 回执** 验签 |
| `mag.gw.dispatch-key` | `MAG_GW_DISPATCH_KEY` | platform → gateway 派单 | MagGatewayMissionClient / stream 控制命令携带；**Go 侧 `/api/mission/dispatch` 已加验签**（未配置则不验证，兼容旧部署） |
| （预留）Agent 工具键 | `MAG_AGENT_TOOL_KEY`（阶段3 启用） | agent → platform | 平台工具面 |

- 三个键在 application.yml 中均回退旧 `MAG_STREAM_GATEWAY_KEY`（`mag.stream.gateway-key`），既有 .env 不动也能升；新 .env/.env.dev/.env.example/.env.run 已写入互异的演示值。
- Go 侧新增 `internal/gwconfig`（env > config 取值）；`config.docker.yaml` 增加 `platform.dispatchKey`；compose 给 gateway 传两个键。
- 顺带修两个装配洞：`MAG_STREAM_GATEWAY_BASE_URL` 在容器内默认 `http://device-gateway:8000`（原先 127.0.0.1:8000 在容器语义不通）；Go dispatch 处理器向下传 `commandId` 进 MQTT payload（回执对账键闭环）。

## 5. 数据库账号与 sql/ 目录

- `sql/phase0/db_accounts.sql`：`mag_app`（阶段0 运行时账号，全库 DML、无 DDL）+ 六域账号
  `mag_identity_w / mag_device_w / mag_mission_w / mag_tele_w / mag_prod_w / mag_spatial_w`
  （各自仅本域表 DML；身份域账号覆盖 sys_*/flow_*/alarm/audit，演示密码上线前轮换）。
  文件内含 §VERIFY 拒绝测试清单（验收标准：`mag_mission_w` UPDATE device → denied）。
- `sql/` 目录按域拆分：`_bootstrap/`(schema/seed/编码修复等全库初始化)、`identity/`、`mission/`、
  `product/`、`spatial/`、`phase0/`，全部 `git mv` 保历史;`run_frontend_seed.ps1` 清单已同步;
  `ARCHITECTURE*.md` 的相对路径已更新。结构基线的唯一权威仍是 Flyway
  `mag-infra .../db/migration/`（V1 基线 + V2 outbox）。

## 6. 验收清单（逐条可复核）

1. `mvnw -q -DskipTests compile` → BUILD SUCCESS（15 模块；阶段0 后新增 4 个模块）。
2. `grep -r "org.mag.biz" mag-module-stream/src` → 0 命中（C1）。
3. `grep -r "import org.mag.device.mapper" mag-module-{stream,mission}/src` → 0 命中（C2）。
4. `grep -r "MagStreamMissionReplyController"` → 无；回执 URL `/mag/stream/mission/reply` 由 mission 模块应答（C3）。
5. `grep -rn "new RestTemplate()" mag-v2/backend --include=*.java` → 仅 MagHttpClientConfig 注释命中。
6. DISPATCH 分支：`MagMissionStateService` 无任何 RestTemplate/WebClient 引用；网关调用只在 `MagMissionDispatchWorker`（事务外）。
7. `sql/phase0/db_accounts.sql` §VERIFY 六条：跨域写全部 denied、mag_app DDL denied、DML ok。
   **2026-10-25 已在运行栈实测 PASS**（ruoyi-mysql）：1-4 跨域写 ERROR 1142 denied、5 mag_app CREATE TABLE denied、
   6 mag_app `SELECT COUNT(*) FROM device` 返回 12。执行时发现 `sys_tenant` 表在本库不存在
   （多租户表实为 `mag_tenant`），GRANT 引用不存在表会整脚本中止，已从脚本移除并注释。
8. 旧 .env（仅 MAG_STREAM_GATEWAY_KEY）风机拉升：三键回退同值，现状可用——按 §4 逐键替换后即完成密钥分离。

## 7. 偏差与遗留（记录在案，阶段1 处理）

- ~~**聚合面直读**~~ **2026-10-25 已闭环**：`MagBootstrapService` / `MagDashboardService` / `MagSeriesService` /
  `MagDeviceBootstrapService` / `MagBootstrapController` 跨域只读改走
  `MagDeviceQueryService` / `MagMissionQueryService` / `MagSpatialQueryService` /
  `MagProductQueryService` / `MagStreamQueryService`；biz 模块零 `import org.mag.*.mapper`（领域 Mapper）。
  告警/审计仍属 biz；曲线 mag/imu/gnss 仍经 infra `MagPageMapper`（技术只读设施）。
- ~~**MagDeviceMapper.selectActiveDeviceTasks**~~ **已迁至** `MagMissionMapper#selectActiveDeviceTasks`，
  经 `MagMissionQueryService.mapActiveDeviceTaskCodes()` 对外。
- **MagGisTypeDictSyncService** 仍读 sys_dict（身份域）—— 保留原行为，标注为身份治理项。
- **identity 域账号未覆盖** sj_*(snail-job)/gen_*/py_*/sai_* 表:细化留在阶段1(调度/生成/Agent 各自进程接管时)。
- ~~**golden 基线**~~ **2026-10-25 已闭环**：`--frozen-old` 重放 35/35 PASS（豁免均为既有 known-drift，
  与阶段0 无关）；`e2e_mission.py` 新面 30/30 PASS（dispatch→DISPATCHING 受理语义兼容）。
  重生成前的 golden/new 已备份至 `golden/new_phase0_backup/`。
- ~~**Go 侧编译**~~ **2026-10-25 已闭环**：`docker compose build device-gateway`（Dockerfile.stack 内 `go build`）
  成功，容器启动监听 :8000，`POST /api/mission/dispatch` 路由已注册；派单验签实测三态正确
  （无密钥/错密钥 → 401，正确 `X-Mag-Gateway-Key` → 200 且 commandId 原样回传）。
- **agent 工具键** 已在 .env/compose 预留（`MAG_AGENT_TOOL_KEY`），阶段3 启用前不接线。
- **领域账号运行时隔离（阶段0 未达成，显式遗留）**：
  - 代码层写入归属已核实干净：device/mission/product/spatial/stream 各自的 Mapper 写操作只落在本域表；
    无跨域 Mapper 写入。缺的是运行时强制。
  - 实现它需要多数据源：一个主数据源 + 每个领域一个 DataSource 与 SqlSessionFactory。阻力：
    ① 项目无 dynamic-datasource，仅有单一 DataSource；
    ② MyBatis-Plus 自动配置的 GlobalConfig（`MagMetaObjectHandler` 自动填充）、SqlInjector（mybatis-plus-join）、
       mapper-locations（仓库内 20 个 Mapper XML）需要在手工建的工厂上逐项复刻，漏一项会在运行时静默失效；
    ③ 52 处 `@Transactional` 绑定默认事务管理器，多数据源后需逐处指定；
  - 决定：按文档 §9 阶段 1 的原则（拆出的进程使用自己的账号），**领域账号随进程拆分一并启用**，
    不在单体内做临时多数据源。阶段 1 前不改这一项。
- **密钥治理（2026-10-25）**：
  1. `script/docker/.env`、`.env.dev`、`.env.target-dind` 从 git 索引移除（暂存为删除，未提交），加入 `.gitignore`；
     `.env.example` 改为 UTF-8 占位模板（`CHANGE_ME_*`）。
  2. 网关双键、6 个领域账号、`mag_app`、`mag_migrator` 全部轮换；旧派单密钥实测 401，旧 `mag_app` 密码 access denied。
  3. `db_accounts.sql` 去掉了字面量密码，改为 `@@MAG_*_PASSWORD@@` 占位，由 `sql/phase0/apply_db_accounts.ps1`
     从本地 `.env` 注入后执行；每个账号同时包含 `CREATE USER IF NOT EXISTS` 与 `ALTER USER`，保证改密码后可重放。
  4. **Git 历史中仍保留旧密钥**（已轮换，失效，但历史可见）。清理历史需要改写仓库，影响所有克隆，需单独决定。
  5. **未轮换、需决策**：MySQL root 与 Redis 口令。约 40 个开发脚本（`scripts/*.ps1`、`mag-v2/backend/scripts/*.py`）
     硬编码了 `MagDB@2026` / `ruoyi123`，轮换会让它们失效。另有 `verify_gateway_cutover.py` 等脚本仍写着旧网关键字面量。
  6. ~~HTTPS 入口未做~~ → **阶段4 已用镜像构建自签证书**（`Dockerfile.mag-front` + `:8443`）；生产请挂载正式证书覆盖 `/etc/nginx/certs/`。
- **Outbox 实测修复（2026-10-25）**：运行栈实证发现 `MagMissionDispatchItemMapper.updateProgress`
  成功/终态路径传 null 的 `next_attempt_at` 撞 NOT NULL 约束，worker 每 2s 无限重投同一条且状态永不推进。
  已改为 `COALESCE(#{param}, 原列)`（null = 保持原值），复测：dispatch 后 2s 内推进 GATEWAY_ACCEPTED、
  每条任务只投递一次、无 handling failed。另 `e2e_mission.py` 的 `db_cleanup` 放宽为 `E2E-%` 前缀并先删
  `mission_dispatch_item`（FK），避免探针任务残留。
- ~~**运行时账号未切换**~~ **2026-10-25 已闭环**：mag-server 数据源改为 `mag_app`（仅 DML）；
  Flyway 迁移改由 `mag_migrator`（唯一持 DDL）经 `SPRING_FLYWAY_USER` 执行。运行中连接已确认全部为 mag_app，
  日志权限错误 0；§VERIFY 七项（含 migrator DDL 放行）全部以 mysql 退出码判定通过。
- **架构加固（2026-10-25，按架构分析建议执行）**：
  1. Outbox 多副本互斥：投递前行级 CAS 认领（`MagMissionDispatchItemMapper.claim`，`next_attempt_at` 推为租约），
     租约 `mag.mission.dispatch-lease-ms`（默认 30s）。并发实证 `scripts/phase0/dispatch_claim_race.py`：8 路并发仅 1 胜。
     语义为至少一次投递，靠 commandId 去重；崩溃后租约到期可重新认领。
  2. 凭据去字面量：compose 的 `MAG_GW_INGEST_KEY` / `MAG_GW_DISPATCH_KEY` / `MAG_DB_PASSWORD` / `MAG_REDIS_PASSWORD`
     改为 `:?` 必填；application.yml、config.docker.yaml 不再含密钥字面量。
  3. 派单验签 fail-closed：派单密钥为空返回 503（实测）；此前空密钥会放行，已修正。
  4. `.env.target-dind` 补充随机生成的两把新密钥（**目标环境需同步重部署**，旧 target 若在跑需一并轮换）。
  - **仍待处理**：① `script/docker/.env*` 三个文件已被 git 跟踪，真实密钥在版本库中——需决定是否 `git rm --cached` 并轮换；
    ② 开发脚本（`mag-v2/backend/scripts/*.py`、`scripts/*.ps1`）仍有 `MagDB@2026` / `ruoyi123` 字面量，属工具面，未改。

## 8. 阶段1 #5 产品 Worker（第二进程，2026-10-25）

- **Flyway** `V3__prod_job_worker.sql`：`prod_job` 增 `next_attempt_at` / `locked_until` / `worker_id` + 索引 `idx_pj_worker_due`。
- **认领**：`MagProdJobMapper.selectDue` + `claim`（CAS，对齐 mission Outbox）；`MagProdJobWorker`（`mag.product.worker.enabled=true`）演示推进 stage→SUCCEEDED。
- **投递 API**：`MagProdController` / `MagProdJobController` 创建与 retry 写入 `next_attempt_at`；abort/retry 清租约。
- **进程**：`mag-product-worker` 模块（端口 8085，排除 RestController，`flyway.enabled=false`，默认账号 `mag_prod_w`）。
- **compose**：`mag-product-worker` 服务；`mag-server` 设 `MAG_PRODUCT_WORKER_ENABLED=false` 避免双跑。单 jar 本地默认仍为 `true`。
- **构建**：`scripts/build_mag_backend.ps1` 同时 package `mag-boot` 与 `mag-product-worker`。

## 9. 阶段1 遥测消费（第三进程，2026-10-25）

- **Flyway** `V4__telemetry_ingest_item.sql`：Outbox 表 `telemetry_ingest_item`。
- **分流**：`mag.stream.ingest.mode=memory|outbox`；`MagIngestWriter` 仅 memory；outbox 时 `MagStreamIngestService` 写 Outbox。
- **消费者**：`MagTelemetryOutboxWorker`（`worker-enabled=true`）认领 → `sys_device_telemetry` 批量 INSERT → 删 Outbox 行。
- **进程**：`mag-telemetry-worker`（`:8086`，账号 `mag_tele_w`，无 Flyway，排除 RestController）。
- **compose**：server `MODE=outbox` + `WORKER_ENABLED=false`；telemetry-worker 相反。网关仍打 mag-server `/mag/stream/ingest`。
- **账号**：`db_accounts.sql` 为 `mag_tele_w` 增补 `telemetry_ingest_item` 全 DML（需重放 apply 脚本或手工 GRANT）。

## 10. 阶段1 任务服务 + 产品真实算法（2026-10-25）

- **mag-mission-service**（`:8087`，`mag_mission_w`）：`/mag/mission`、`/mag/plan`、回执 + `MagMissionDispatchWorker`。
- mag-server：`MAG_MISSION_API_ENABLED=false`、`MAG_MISSION_DISPATCH_WORKER_ENABLED=false`；QueryService 仍在 mag-server 供聚合面。
- nginx：`/dev-api|/admin-api` 下 mission/plan/reply 转到 `:8087`；gateway `missionReplyUrl` → mission-service。
- **产品算法**：`MagAlgoPipelineExecutor` 写 `algo_task`/`algo_task_shard`；可选 `MAG_PRODUCT_ALGO_ENDPOINT` 外呼。身份/工作流/OpenAPI/告警**不拆**。

## 11. 阶段2 可靠事件（2026-10-25，无 Kafka）

- `MagOutboxMetricsSampler`：15s 采样三条 Outbox/作业表 → Micrometer Gauge + 超阈 `RELIABILITY_ALERT`。
- commandId：重复键计数；`GATEWAY_ACCEPTED` 且 `expire_at < now` 计为 stale。
- Worker 置 FAILED/TIMEOUT/ACK 时累加 `mag_outbox_events_total`。
- API：`/mag/infra/outbox/stats`；Prometheus 增加 product/telemetry/mission 抓取；Grafana `mag-outbox-reliability`。
- Worker 进程 `mag.reliability.outbox-metrics-enabled=false`，避免与 mag-server 重复时间序列。

## 12. 阶段3 Agent MVP（2026-10-25）

- **平台**：`mag-module-agent` → `/mag/agent/tools/**`（Sa-Token 放行，Agent Key 鉴权）。
- **确认票**：Redis `mag:agent:confirm:*`，派单 prepare/execute 两段。
- **进程**：`mag-agent-service`（`:8088`）无 MySQL/网关钥；`MAG_AGENT_PLATFORM_BASE_URL=http://mag-server:8083`。
- **对外**：`/agent/v1/tools/*` + 运行预算 `X-Mag-Run-Id`。
- **未做**：Generation Service / ComfyUI。

## 13. 阶段4 运行治理（2026-10-25）

- **HTTPS**：`mag-front` 监听 80 + 443；compose 映射 `8092:80`、`8443:443`；`scripts/gen_front_tls.ps1` 预生成 `scripts/nginx/certs/`（gitignore）后 COPY 进镜像。
- **追踪**：nginx `map` → `X-Mag-Trace`（缺省 `$request_id`）；`MagTraceFilter` 写入 MDC `magTrace` 并回写响应头；`magRestTemplate` 出站沿用 MDC；logback 模式含 `[trace=%X{magTrace}]`。
- **告警**：`script/docker/monitoring/prometheus-alerts.yml`（Outbox 死信/积压/重复 commandId/stale）；compose monitoring 挂载 + `rule_files`。
- **备份链**：既有 `scripts/backup_data.ps1` / `export_bundle.ps1`；验收脚本检查最新 `sql/backup/*/ry-vue.sql`。
- **验收**：`scripts/phase4_governance_check.ps1`；`stack_health.ps1` 增补 8443 / HTTPS / trace echo。
- **密钥**：延续阶段0 `.env.example` 占位；本阶段不改 Git 历史清理决策。

## 14. 阶段4 之后姿态（2026-10-25）

- **保持现状**：无独立发布/扩容证据，不再拆设备/身份/告警。
- **正式 HTTPS**：compose `MAG_FORCE_HTTPS=1` + 挂载正式证书目录；本地默认仍双端口 HTTP+HTTPS。
- **恢复演练**：`scripts/drill_restore_sidecar.ps1`（旁路库，不碰生产）。
- **Kafka**：`scripts/outbox_kafka_gate.ps1`；当前采样近空载 → **NO-GO**。
- **Generation**：等产品需求；本阶段不实施。

## 15. Agent 与知识检索当前状态（2026-10-26 更新：本地编排阶段 1 与知识检索 AI 阶段 2 已完成）

- **阶段 1（LangChain4j 本地编排）已完成（2026-10-26）**：`mag-agent-service` 双模式——`MAG_AGENT_MODE=local` 走 LangChain4j 1.22.0 本地编排（Ollama OpenAI 兼容口 `qwen2.5:7b`，Redis db9 会话记忆 max-messages 默认 20、TTL 默认 24h）；`platform`（默认）走原链路转发 mag-server（Dify 知识 + AI 审计），行为零变化；`/agent/v1/catalog` 返回增加 `orchestration` 字段。
- **工具面 4+1**：local 模式 `@Tool` 仅暴露 `listDevices`/`listMissions`/`getMission`/`prepareDispatch` 四个只读/预备工具；`executeDispatch` 不暴露给 LLM（确认票红线不变）。
- **闭环**（既有主链路，platform 模式）：提问 → 规则/可选 LLM 规划 → `device.list`/`mission.list`/`mission.get` → 汇总；**不自动派单**。
- **审计**：Flyway `V5__agent_chat_audit.sql` → `mag_agent_run` / `mag_agent_tool_call`。
- **API**：登录态 `POST /mag/agent/chat`；机器 `POST /mag/agent/tools/chat`；agent-service `POST /agent/v1/chat`（local/platform 双模式）。
- **前端**：`/pp/agent-chat`。
- **Dify**：源码 `E:\GeoAgent\Dify`；`mag.agent.dify.enabled=false` 时审计记 `SKIPPED`；仍在 platform 模式链路使用，local 模式为其替代路径，二者并存由 `MAG_AGENT_MODE` 切换；阶段2 起知识检索经 `MagKnowledgeProvider` 隔离，Dify 为默认对照实现（可切 http）。
- **知识检索（AI 阶段 2，已完成 2026-10-26）**：已落地 `mag-knowledge-service`（`:8089`，`X-Mag-Knowledge-Key` 鉴权 fail-closed，`/actuator/**` 放行）+ 独立 `pgvector/pgvector:pg16` 库 `mag_knowledge`（宿主 `:5434`，双账号 `mag_knowledge_m` Flyway DDL/库 owner + `mag_knowledge_w` 运行时仅 DML；表 `kb_document`/`kb_chunk`/`kb_ingest_task`，Flyway `V1__knowledge_init.sql`，HNSW cosine vector(768)）；`postgis:16-3.4` 已核实不含 pgvector，故用独立 pgvector 实例。`KnowledgeProvider` 三实现按 `MAG_AGENT_KNOWLEDGE_PROVIDER=dify|http|none` 装配（默认 dify=Dify 对照、零行为变化；http 直调 `/knowledge/v1/search`，tenantId 必填、SQL 层强制租户过滤）；agent local 模式新增 `@Tool knowledgeSearch`（knowledge 服务停止时工具降级返回失败说明，chat 不中断）。验收记录 `mag-v2/docs/PHASE2_KNOWLEDGE_EVAL.md`（跨租户双向 0 泄漏、评测集 top1 5/5、dify/http 同题对照成立）。
