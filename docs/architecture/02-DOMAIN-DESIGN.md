# 领域设计与数据所有权

> 版本：V1.1（2026-11-03）· 依据：`mag-v2/backend/pom.xml` 聚合模块、各模块 `db/*/V1__baseline.sql`、`Mag*Controller`、`MagMissionStateService`、`MagTelemetryOutboxWorker` 直读
> 本文是四份架构文档中**最需要长期维护**的一份：任何"谁能写这张表"的改动都必须先改这里。

---

## 1. 部署单元 vs 领域模块

一个部署单元（容器）承载一到多个领域模块；**模块边界 ≠ 容器边界**。拆分容器的唯一理由是资源特征或发布节奏，而不是领域新鲜感。

| 部署单元 | 承载领域模块 | 说明 |
|---|---|---|
| mag-server :8083 | system、biz（bootstrap/dashboard/series）、openapi、workflow、agent（BFF 侧）、infra | 组合与读取面；其余域的服务在此仅作**远程客户端** |
| mag-device-service :8093 | device | 设备写面 |
| mag-mission-service :8087 | mission | 任务状态机 + 派单 Outbox + 回执 |
| mag-spatial-service :8094 | spatial | 空间对象/轨迹/覆盖 + PostGIS/GeoServer 同步 |
| mag-alarm-service :8096 | alarm + audit | 告警与审计 |
| mag-product-service :8097 | product | 产品元数据、算法任务、数据源、标定 |
| mag-stream-service :8098 | stream | 遥测 ingest、文件传输、设备控制、实时监控 |
| mag-product-worker :8085 | product（算法执行侧） | 无 HTTP 业务面，只消费产品任务 |
| mag-telemetry-worker :8086 | stream（落库侧） | 只消费 `telemetry_ingest_item` |
| mag-agent-service :8088 | agent（编排侧） | 无业务库，工具面调用 |
| mag-knowledge-service :8089 | knowledge | 独占 `mag_knowledge` 库写入 |
| mag-model-gateway :8091 | model | Provider/Prompt/App + 计量表 |
| mag-mcp-server :8090 | agent（工具侧） | 只读工具代理 |
| device-gateway（Go） | 接入边界 | **不拥有**任何业务事实表 |

---

## 2. 领域清单与聚合根

| 领域 | 聚合根 | 主要实体 / 值对象 | 关键不变量 |
|---|---|---|---|
| system | `SysUser` | 角色、菜单、部门、租户（`mag_tenant`） | 用户名唯一；角色-菜单授权；租户隔离字段必填 |
| device | `Device` | 设备组 `DeviceGroup`、证书 `DeviceCert`、网关连接 `gw_connection` | `uk_device_sn(sn)`；SN 全局唯一；证书与设备一一对应 |
| mission | `Mission` | 航点 `waypoint`、派单项 `MissionDispatchItem`、任务事件 `mission_event` | 状态机单向推进；`uk_mission_code(code)`；`uk_mdi_command(command_id)` |
| stream | `TelemetryIngestItem` | 遥测点值、`transfer_job`/`transfer_chunk`、控制指令 `control` | ingest 幂等依赖网关侧消息（当前无 DB 唯一约束，见 §7 风险） |
| product | `ProdJob` | 产品元数据 `prod`、`mapprod`、`datasource`、`calib` | 任务状态机 `PENDING→RUNNING→SUCCESS/FAILED/ABORTED`；成果文件与元数据 1:1 |
| spatial | `SpatialFeature` | 轨迹 `mag_track`、覆盖 `mag_coverage`、导航点 `nav`、`coverage` | 几何类型与图层定义一致；PostGIS 与 GeoServer 同步状态可对账 |
| alarm | `Alarm` | 审计记录 `audit` | 告警可 ack/assign；审计只追加不改写 |
| knowledge | `KbDocument` | `kb_chunk`、`kb_ingest_task`、`rag_collections` | 文档-切片版本一致；检索必须带 tenant 过滤 |
| model | `ModelProvider` | Prompt 版本、App（appKey）、`model_usage` 计量 | appKey 唯一；计量只追加；Prompt 版本可回滚 |
| agent | `AgentRun` | 会话记忆（Redis db9）、审批单 `DispatchApproval`、运行日志 | 工具调用必须带 `X-Mag-Agent-Key`；派发必须 HITL |

---

## 3. 数据所有权（唯一写入责任方）

> 铁律：**一张表只有一个写入责任方**。跨域读走 `/internal/{domain}/query` 或领域 HTTP API；禁止直接连其他域的库、禁止跨模块 Mapper。

| 数据 | 唯一写入方 | 存放 | 读取方 |
|---|---|---|---|
| 用户/角色/菜单/租户 | mag-server（system） | MySQL `ry-vue`（`sys_*`、`mag_tenant`） | 各域只读 token 校验 |
| 设备台账/分组/证书 | mag-device-service | `mag_device` | mag-server（`DomainReadClient` → `device`）、stream/gateway 经 SN 查询 |
| 网关连接状态 | device-gateway（内存/Redis）+ `gw_connection`（device-service 落库） | MySQL `mag_device` | mag-server 设备状态页 |
| 任务/状态机/派单项 | mag-mission-service | `mag_mission`（`mission`/`mission_dispatch_item`/`mission_event`） | mag-server 列表只读；agent 经工具面 |
| 遥测原始点值 | mag-telemetry-worker | `mag_tele`（`telemetry_ingest_item` → `sys_device_telemetry`） | stream-service 查询接口 |
| 文件传输任务 | mag-stream-service | `mag_stream`（`transfer_job`/`transfer_chunk`） | mag-server 进度查询 |
| 产品元数据/算法任务 | mag-product-service | `mag_product` | mag-server 产品页 |
| 产品成果文件 | mag-product-worker → 对象存储 | MinIO `mag-products` | 前端经签名 URL |
| 空间对象/轨迹 | mag-spatial-service | PostGIS `mag_gis` | GeoServer（只读）、mag-server |
| 告警/审计 | mag-alarm-service | `mag_alarm` | mag-server 看板 |
| 知识文档/切片/向量 | mag-knowledge-service | `mag_knowledge`（pgvector） | agent（检索 API） |
| Provider/Prompt/App/计量 | mag-model-gateway | `mag_knowledge` 库内 `model_*` 表（`flyway_history_model_gateway` 独立历史表） | agent、前端 BFF |
| Agent 会话记忆 | mag-agent-service | Redis db9 `mag:agent:memory:{id}` | 仅自身 |
| 原始文件/附件 | 各上传入口 → MinIO | `mag-raw`/`mag-attachments`/`mag-documents` | 各域按权限取签名 URL |

**反例（禁止）**：worker 直接 UPDATE `mission` 表；agent-service 直连 MySQL；spatial-service 写 `mag_mission` 的状态字段；mag-server 绕过 `/internal/*/query` 直读 `mag_device` 的表。

---

## 4. 模块依赖规则

| 规则 | 实现手段 |
|---|---|
| 模块间只走公开接口 | `mag-module-domain-api`（接口 + DTO）；`mag-module-remote` 里的 `DomainReadClient` |
| 跨域读统一入口 | `POST /internal/{domain}/query`，body `{op, args}`，`X-Mag-Internal-Key`（有登录态则转发 `Authorization`） |
| 禁止直读他域 Mapper | 门面示例：`MagDeviceQueryService`（stream 查设备只经它） |
| 禁止循环依赖 | `mag-module-*` 单向依赖 `mag-common`/`mag-infra`；域之间不互相依赖，仅依赖 `domain-api` |
| `common` 不堆业务 | `mag-common` 仅 `R`、异常、工具、常量；业务归各 `mag-module-*` |
| 服务拆分时的隔离 | 各 `*ServiceApplication` 用 `@ComponentScan(excludeFilters=…)` 排除外域 Controller，只保留本域 |

---

## 5. 可靠异步：Outbox 模式

两个 Outbox，语义不同：

| Outbox | 表 | 生产者 | 消费者 | 关键字段 |
|---|---|---|---|---|
| 任务下行 | `mag_mission.mission_dispatch_item` | mission-service（状态机 `DISPATCHING`） | `MagMissionDispatchWorker`（同进程 `@Scheduled`） | `command_id`（`uk_mdi_command`，`cmd-<uuid>`）、`status`（PENDING/GATEWAY_ACCEPTED/ACKED/FAILED/TIMEOUT/CANCELLED）、`retry_count`、`next_attempt_at`、`expire_at` |
| 遥测落库 | `mag_tele.telemetry_ingest_item` | stream-service（ingest 接口） | `MagTelemetryOutboxWorker` | `status`（PENDING/RUNNING/RETRYING/SUCCEEDED/FAILED）、`locked_until`、`worker_id`、`retry_count` |

共同机制：

1. **CAS 认领租约**（`locked_until`），多副本安全。
2. **指数/固定退避**重试，`max-retries` 默认 5（派单 `retry-backoff-ms=5000`）。
3. **超限转死信**：`deadLetter(domain, reason)` → `MagReliabilityEventCounters` 计数，Prometheus 暴露 `mag_outbox_*`；`GET /mag/infra/outbox/stats|sample` 可查。
4. **对账键**：派单用 `commandId`，遥测用行 `id`。

---

## 6. 领域事件（当前形态）

| 事件 | 载体 | 说明 |
|---|---|---|
| `MISSION_CREATED / APPROVED / PUBLISHED / DISPATCHED / ACKED / PAUSED / RESUMED / CANCELLED / FAILED` | `mission_event(id, mission_id, event_type, payload, operator, created_at)` | 追加式，作为状态机审计轨迹 |
| 派单投递结果 | `mission_dispatch_item.status` 变迁 | 不单独发事件表 |
| 遥测落库结果 | `telemetry_ingest_item.status` | 同上 |
| 告警/审计 | `mag_alarm.audit` | 只追加 |

> 当前**没有**统一 `eventId` 字段，跨服务对账以 `commandId` / 行 `id` 为键。若将来引入 Kafka，需先补 `eventId` + 幂等消费表，见 `03-INTERFACE-CONTRACT.md` §7。

---

## 7. 已知领域风险（必须跟踪）

| 风险 | 事实 | 影响 | 处置建议 |
|---|---|---|---|
| 遥测无 DB 级幂等 | `sys_device_telemetry`、`telemetry_ingest_item` 均无唯一约束 | 网关重发/补传可能产生重复点值 | 增加 `(device_id, data_type, ts)` 唯一索引或 ingest 侧 `messageId` 去重；先在网关侧保证 |
| 分片无唯一约束 | `transfer_chunk` 仅普通索引 | 并发补传可能重复行 | 依赖网关文件名覆盖幂等，DB 侧待补 `(device_id, task_id, chunk_no)` 唯一化 |
| 语言/编译版本漂移 | 父 POM `maven.compiler.release=17`，运行 JRE21 | 新代码若用 21 语法会在编译期失败 | 文档统一按 17 语法约束，或显式升 release |
| 库账号切换 | 六域写账号已建，部分服务仍用统一账号 | 数据所有权在账号层未强制 | 逐域切 `mag_*_w` 并回收 `mag_app` |
