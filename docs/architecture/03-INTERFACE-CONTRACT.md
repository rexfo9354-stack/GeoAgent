# 接口契约（HTTP / MQTT / 事件 / 工具 / 追踪）

> 版本：V1.1（2026-11-03）· 依据：Controller 直读、`device-gateway/internal/consts/mqtt.go`、`manifest.json`、`sql/` 与 Flyway 基线
> 变更纪律：任何**破坏性**改动（改字段语义、删端点、改主题、改密钥头）必须同步本文 + 通知全部调用方；新增字段默认向后兼容。

---

## 1. 通用约定

| 项 | 约定 |
|---|---|
| 响应包体 | `R<T>` = `{ code:int, msg:string, data:T }`；**HTTP 状态恒 200**，业务码在 body |
| 状态码 | 200 SUCCESS / 400 BAD_REQUEST / 401 / 403 / 404 / 405 / 500 FAIL |
| 前端标识 | 请求头 `X-Mag-Env: v2`（`web/src/utils/request.ts`、`sse.ts` 固定注入） |
| 追踪 | 请求头 `X-Mag-Trace`（nginx `$request_id` 生成）→ `MagTraceFilter` 写 MDC；响应回写；W3C `traceparent` 用于跨进程链路（§11） |
| 时间 | 报文时间统一 ISO-8601 UTC（`2026-11-03T08:00:00Z`），DB 内 `datetime` 按 `Asia/Shanghai` 解释 |
| 分页 | `pageNum`/`pageSize`，返回 `{ rows, total }`（RuoYi 习惯） |
| 幂等 | 见 §7；写操作必须能接受重复请求 |
| 字符集 | UTF-8；JSON `Content-Type: application/json` |

### 1.1 鉴权矩阵

| 场景 | 机制 |
|---|---|
| 用户态 API | Sa-Token（`@SaCheckPermission`），`Authorization: <token>`；nginx 将 `Bearer x` 改写为裸 token |
| 内部域查询 | `X-Mag-Internal-Key`（无登录态时）+ 源 IP 白名单；有登录态则透传 `Authorization` |
| 网关→平台 | `X-Mag-Gateway-Key = MAG_GW_INGEST_KEY` + `MAG_STREAM_INGEST_ALLOWED_IPS` |
| 平台→网关 | `X-Mag-Gateway-Key = MAG_GW_DISPATCH_KEY`（空密钥 fail-closed → 503） |
| Agent→平台工具面 | `X-Mag-Agent-Key = MAG_AGENT_TOOL_KEY`（空 → 抛「工具面未启用」） |
| Agent→知识 | `X-Mag-Knowledge-Key = MAG_KNOWLEDGE_KEY`（空配置 503 / 错误 401 / `actuator` 放行） |
| Agent/知识→模型网关 | `X-Mag-Model-Key = MAG_MODEL_KEY`（空或错 401） |
| 开放 API | `X-Mag-Client-Id` + `X-Mag-Timestamp` + `X-Mag-Signature` |
| MCP | 服务端聚合，出站沿用 `X-Mag-Agent-Key` |

---

## 2. HTTP 面（按运行服务）

### 2.1 mag-server :8083（无 context-path）

| 前缀 | 代表端点 |
|---|---|
| `/mag/bootstrap`、`/mag/monitor/bootstrap`、`/mag/data/bootstrap` | 首屏聚合 |
| `/mag/agent/**` | `POST /chat`、`/chat/stream`(SSE)、`/dashboard-chat`、`/gis-ask` |
| `/mag/agent/tools/**` | `GET /catalog`、`/devices`、`/missions`、`/kpi`、`/alarms`、`/duty-briefing`；`POST /missions/{id}/dispatch/prepare`、`/missions/dispatch/execute` |
| `/mag/infra/outbox/**` | `GET /stats`、`/sample` |
| `/mag/knowledge/**`、`/mag/model/**` | BFF 代理（密钥仅服务端持有） |
| `/system/**`、`/monitor/**`、`/resource/**`、`/auth/**`、`/workflow/**` | RuoYi 体系 |
| `/open-api/mag/**` | 第三方接入（签名鉴权） |

### 2.2 领域服务

| 服务 | 前缀 | 代表端点 |
|---|---|---|
| mission :8087 | `/mag/mission`、`/mag/plan`、`/mag/waypoint-photo`、`/internal/mission` | CRUD；状态机 `POST /mag/mission/{id}/{approve\|reject\|publish\|dispatch\|ack\|pause\|resume\|cancel}`；回执 `POST /mag/mission/receipt`（旧 `/mag/stream/mission/reply`） |
| device :8093 | `/mag/device`、`/mag/group`、`/mag/gw`、`/mag/cert`、`/internal/device` | CRUD 同构；`POST /internal/device/query` |
| spatial :8094 | `/mag/spatial`、`/mag/gis`、`/mag/nav`、`/mag/coverage`、`/mag/infra`、`/internal/spatial` | `GET /mag/gis/tree\|types\|bootstrap`；`POST /mag/spatial/conflict-check`；`POST /mag/infra/geoserver/sync`、`/postgis/sync-resume`、`GET /mag/infra/postgis/sync-status` |
| alarm :8096 | `/mag/alarm`、`/mag/audit`、`/internal/alarm` | CRUD；`POST /mag/alarm/{id}/ack\|assign` |
| product :8097 | `/mag/prod`、`/mag/prodjob`、`/mag/data`、`/mag/datasource`、`/mag/algo`、`/mag/calib`、`/mag/mapprod`、`/internal/product` | `GET /mag/prod/job/list`、`POST /mag/prod/job`、`POST /mag/prod/job/{id}/retry\|abort`、`GET /mag/prod/nodes` |
| stream :8098 | `/mag/stream`、`/mag/transfer`、`/mag/control`、`/mag/monitor`、`/internal/stream` | `POST /mag/stream/ingest`、`/mag/stream/transfer/progress`；`GET /mag/monitor/telemetry/recent\|positions\|snapshot-all`；`POST /mag/control` |
| agent :8088 | `/agent/v1` | `GET /catalog`；`POST /chat`、`/chat/stream`、`/duty/briefing`、`/dispatch/run`、`/dispatch/decision`、`/multi/run`、`/mcp/call`；`POST /tools/geomag/point\|grid`、`/tools/missions/{id}/dispatch/prepare`；**新增** `GET /agent/v1/gis/commands/catalog` |
| knowledge :8089 | `/knowledge/v1` | `POST /documents`、`/documents/async`、`/documents/upload`、`/search`、`/search/debug`、`/collections`、`/eval/run` |
| model-gateway :8091 | `/model/v1` | `POST /chat`；`/providers`、`/prompts/{code}`、`/apps/{appKey}`、`/marketplace` |
| mcp-server :8090 | `POST /mcp` | Streamable HTTP MCP；`POST /mcp-workflows/reload` |

---

## 3. 服务间同步调用

| 调用方 | 被调方 | 契约 |
|---|---|---|
| mission-service | device-gateway | `POST {gw}/api/mission/dispatch`，body `{deviceId, missionId, missionConfig, commandId, timestamp}` |
| mag-server / 各域 | 领域进程 | `POST {base}/internal/{domain}/query`，body `{op, args}` |
| mag-server | knowledge | `POST /knowledge/v1/search`，body `{tenantId, query, topK, mode, collectionCodes}` |
| agent-service | mag-server 工具面 | §2.1 `/mag/agent/tools/**` |
| agent-service / mcp-server | mag-server | 同上（`X-Mag-Agent-Key`） |
| agent-service / knowledge | model-gateway | `POST /model/v1/chat`、`GET /model/v1/apps/{appKey}` |
| agent-service | ppigrf | `POST /v1/igrf/point`、`/v1/igrf/grid` |

### 3.1 内部查询协议（`op` 约定）

```json
POST /internal/device/query
X-Mag-Internal-Key: ***
{ "op": "findBySn", "args": { "sn": "MAG-001" } }
```

已知 `op`：device `findBySn|findById|findBySns`；mission `get|list`；spatial `conflict-check` 等。**新增 `op` 视为契约变更**，需同步本文与调用方。

---

## 4. MQTT 契约

Broker：`mqtt-broker`（Eclipse Mosquitto 2），网关账号；`CleanSession=false`；订阅 QoS1；发布 QoS1、`retain=false`。

| 方向 | 主题 | Payload 关键字段 |
|---|---|---|
| 上行 | `platform/device/{deviceId}/heartbeat` | `device_id, online, firmware_version, map_version, battery, last_seen` |
| 上行 | `platform/device/{deviceId}/telemetry` | `device_id, data_type, data, timestamp` |
| 上行 | `platform/device/{deviceId}/magnetic` | 同上（磁数据） |
| 上行 | `platform/device/{deviceId}/gnss` | 同上（定位） |
| 上行 | `platform/device/{deviceId}/mission/up` | `deviceId, missionId, commandId, status`（0=received，3=started/ACK） |
| 上行 | `platform/device/{deviceId}/file/upload` | `jobCode, deviceId, transferType, chunkIndex, data` |
| 上行 | `platform/device/{deviceId}/file/progress` | `jobCode, totalChunks, doneChunks, totalBytes, doneBytes, progress, completed` |
| 下行 | `platform/device/{deviceId}/mission/down` | `missionId, config, commandId, ts` |
| 下行 | `platform/device/{deviceId}/control/down` | 控制指令（与派单分主题） |

平台侧归一后结构（`internal/model/device_message.go`）：`deviceId, pointCode, pointName, value, timestamp, quality, type, unit, attributes`。

### 4.1 网关 → 平台 HTTP

| 端点 | body | 头 |
|---|---|---|
| `POST /mag/stream/ingest` | `{deviceId, messages:[…]}` | `X-Mag-Gateway-Key`、`traceparent`、`X-Mag-Trace-Id` |
| `POST /mag/stream/mission/reply` | `{deviceId, missionId, commandId, status}` | 同上 |
| `POST /mag/stream/transfer/progress` | `{jobCode, deviceId, …progress}` | 同上 |

网关侧 HTTP 客户端超时 4s，失败**只记日志不重投**（可观测指标计数）；因此平台侧必须容忍重复与丢失，关键链路靠设备重传。

---

## 5. 事件与 Outbox

| 项 | 契约 |
|---|---|
| 派单事件 | `mission_dispatch_item`：`command_id`（`cmd-<uuid>`，唯一）、`status`、`retry_count`、`next_attempt_at`、`expire_at`、`last_error` |
| 遥测事件 | `telemetry_ingest_item`：`status`、`locked_until`、`worker_id`、`retry_count`、`error_msg` |
| 任务事件流 | `mission_event(id, mission_id, event_type, payload, operator, created_at)` 追加式 |
| 死信 | `deadLetter(domain, reason)` → 计数器 + 指标；`GET /mag/infra/outbox/stats` 可查积压/死信 |

> **演进约束**：将来引入 Kafka/RocketMQ 前，必须先补统一信封 `{eventId, eventType, tenantId, deviceId, occurredAt, traceId, version, payload}` 与消费幂等表；当前**没有** `eventId`，不要假设存在。

---

## 6. 幂等键一览

| 场景 | 键 | 约束 |
|---|---|---|
| 任务派单 | `mission_dispatch_item.command_id` | `UNIQUE uk_mdi_command` |
| 任务编码 | `mission.code` | `UNIQUE uk_mission_code` |
| 任务回执 | `commandId` / `mission.code` | 已 ACK/EXECUTING 的重复回执忽略 |
| 设备 | `device.sn` | `UNIQUE uk_device_sn` |
| 文件任务 | `transfer_job.job_code` | `UNIQUE uk_tj_code` |
| 文件分片 | `(device_id, task_id, chunk_no)` | **非唯一**；网关按 `{jobCode}/{chunkIndex}.part` 覆盖实现幂等 |
| 遥测点值 | 无 | **无 DB 唯一约束**（已知风险，见 02 §7） |
| 知识集合 | `(tenant_id, code)` | `UNIQUE` |

---

## 7. 错误处理

`GlobalExceptionHandler` 统一映射（HTTP 200 + body code）：

| 异常 | code / msg |
|---|---|
| `NotLoginException` | 401「未登录或登录已过期」 |
| `NotPermissionException`/`NotRoleException` | 403「没有访问权限，请联系管理员授权」 |
| `ServiceException` | 原 code + msg |
| 参数校验失败 | 500 + 首条字段消息 |
| `HttpMessageNotReadableException` | 400「请求参数格式错误」 |
| 兜底 `Exception` | 500「系统异常，请稍后重试」 |

非 `R` 信封：device-gateway `{code, accepted, message, topic, commandId}`（成功 `code:0`）；MCP/模型网关按各自协议。

---

## 8. Agent 工具契约

| 工具 | 类型 | sideEffect | 说明 |
|---|---|---|---|
| `kpi_snapshot`、`device_list`、`mission_list`、`mission_get`、`alarm_list`、`duty_briefing`、`device_inspect` | MCP 只读 | false | 业务事实只经平台 API |
| `mission_dispatch_prepare` | MCP | **true** | 只生成确认单，推进状态 `AWAITING_CONFIRM`，不派发 |
| `gis_scene_command` | MCP/**新增** | false | 只生成受控地图命令（§9） |
| `listDevices`、`listMissions`、`getMission`、`prepareDispatch` | LangChain4j `@Tool` | false/true | 同上能力的内嵌版本 |
| `executeDispatch` | **不暴露给模型** | — | 只能由前端/人工经业务页触发 |
| `geomagReferenceField`、`geomagGridExport`、`ngdcMagneticField`、`swpcPlanetaryKp`、`swpcKpForecast`、`swpcNoaaScales` | `@Tool` | false | 外部参考数据，答案必须标注"参考场，非实测" |
| `knowledgeSearch` | `@Tool` | false | 混合检索 + 强制 `[n]` 引用 |

HITL：`/dispatch/prepare` → 前端展示 → 人工确认 → `/dispatch/execute`（`MagAgentKeyGuard` + 审批单校验，`MAG_AGENT_DISPATCH_CONFIRM_TIMEOUT_SEC` 默认 300s，超时自动拒绝）。

---

## 9. GIS 场景命令契约（2026-11-03 新增）

**唯一合法命令集**（`GisSceneCommandType`）：`LOCATE_DEVICE`、`LOCATE_MISSION`、`SET_MAP_LAYER`、`SWITCH_BASEMAP`、`SET_MAP_VIEW`、`QUERY_SPATIAL_OBJECT`、`CLEAR_SELECTION`。

允许的 payload 键：`deviceId`、`missionId`、`layerId`、`visible`(boolean)、`basemap`、`center`(数值二元组)、`zoom`(0–28)、`bbox`(数值四元组)、`objectId`。其余键一律拒绝。

```json
{ "command": "SET_MAP_LAYER", "payload": { "layerId": "device-layer", "visible": true } }
```

| 环节 | 行为 |
|---|---|
| 生成 | Agent 调 `gis_scene_command` → 后端 `GisSceneCommandValidator` fail-closed 校验 → 返回规范化命令 JSON，或 `{"ok":false,"reason":"…"}` |
| 目录 | `GET /agent/v1/gis/commands/catalog` 返回命令、payload Schema、`zoomRange` |
| 执行 | 前端 `useGisSceneCommand(mapRef).execute(raw)` **独立二次校验**；非法命令仅 `console.warn` + toast，不触碰地图 |
| 禁止 | 任何 `eval`/`Function` 构造；任何绕过白名单的地图对象直操作 |

---

## 10. 追踪契约（2026-11-03 新增）

| 项 | 约定 |
|---|---|
| 标准 | W3C Trace Context：`traceparent: 00-<32hex>-<16hex>-01` |
| Java 侧 | `JAVA_TOOL_OPTIONS=-javaagent:/otel/opentelemetry-javaagent.jar`；`OTEL_EXPORTER_OTLP_ENDPOINT=http://mag-otel-collector:4317`；`OTEL_EXPORTER_OTLP_PROTOCOL=grpc`；`OTEL_METRICS_EXPORTER=none`（指标仍走 actuator/Prometheus）；`OTEL_LOGS_EXPORTER=none`（暂不接日志后端） |
| Go 侧 | 出站统一注入 `traceparent` + `X-Mag-Trace-Id`（`forward/trace.go`）；同一 ctx 内复用一个 trace-id |
| 平台侧 | `MagTraceFilter` 读 `X-Mag-Trace` 写 MDC，日志行带 `traceId` |
| 采集 | collector 补 `deployment.environment`、`service.namespace=mag-platform` 资源标签 → Tempo |
| 采样 | 默认父级采样；高流量用 `-Dotel.traces.sampler=parentbased_traceidratio -Dotel.traces.sampler.arg=0.2` |
| 查询 | Grafana → Explore → Tempo（uid `tempo`）；`http://127.0.0.1:13200/api/traces/{traceId}` |

---

## 11. gRPC 现状

| 项 | 事实 |
|---|---|
| 定义 | `device-gateway/manifest/protobuf/v1/gateway.proto`（`gateway.v1.DeviceGateway`：`DeviceReport`、`Heartbeat`、`TaskDispatch`、`TaskDispatchReply`） |
| 端口 | `:9090` |
| 实现 | 全部占位（仅日志 + ack）；`TaskDispatch` 直接发 MQTT，payload **不含 `commandId`** |
| 使用 | Java 侧不调用；任务下发走 HTTP `/api/mission/dispatch` |

**结论**：gRPC 目前**不是契约**，不得新增依赖。若将来启用，必须先对齐 `commandId` 与错误码，否则两条下行通道会产生不一致。

---

## 12. 版本与兼容

| 变更类型 | 要求 |
|---|---|
| 加字段 | 允许，消费方必须忽略未知字段 |
| 改字段语义/删字段 | 视为破坏变更：新增版本或并行期（旧字段保留 ≥1 个发布周期） |
| 新增 `op` / 新增 MQTT 主题 / 新增密钥头 | 必须更新本文；密钥头必须 fail-closed |
| 新增工具 | 必须在 `manifest.json` 标注 `sideEffect`，有副作用的必须走 HITL |
