# 地磁物联网综合管理平台 · 系统架构（现状实测）

> 版本：V1.1（2026-11-03）· 基线：`E:\GeoAgent\mag-stack` 运行态实测（`docker ps` + compose 解析 + 代码直读）
> 前身文档：`ARCHITECTURE.md`（2026-10-26，已滞后：仍写"默认 14 服务"，实际已扩至 30 个 compose 服务）
> 配套：`02-DOMAIN-DESIGN.md`、`03-INTERFACE-CONTRACT.md`、`04-DEPLOYMENT-ARCHITECTURE.md`、`05-STORAGE-SPEC.md`

---

## 1. 架构定位

**模块化单体 + 按需多进程 + 专业技术服务 + AI 能力服务**，单机 Docker Compose 交付。

| 判断 | 结论 |
|---|---|
| 是否上 Spring Cloud / Nacos / K8s | 否，容器 DNS + 环境变量已满足单机服务发现 |
| 是否有消息总线（Kafka/RocketMQ） | 否；可靠异步靠 MySQL Outbox + 定时 Worker；Kafka 镜像仅在 `docker-compose.mag-infra.yml` 备而不用 |
| 是否共享数据库形成隐式耦合 | 已按域拆库账号（`mag_device/mag_spatial/mag_alarm/mag_product/mag_stream/mag_mission/mag_tele/mag_knowledge`），跨域读走 `DomainReadClient` 内部查询口 |
| 是否有全链路 Trace | 有（2026-11-03 补齐）：otel-collector + Tempo，Java 服务 javaagent 无侵入接入，Go 网关注入 `traceparent` |

---

## 2. 逻辑分层

```mermaid
flowchart TB
    U[浏览器 / 运维] --> NG[mag-front<br/>nginx :8092/:8443]
    D[野外设备] --> MQ[mqtt-broker<br/>:1883/:9001]

    subgraph ACCESS[访问层]
        NG
        UI[Vue3 + TS + OpenLayers 10]
    end

    subgraph BIZ[业务主站 mag-server :8083]
        SYS[system / tenant]
        DEV[device]
        MIS[mission]
        TEL[stream 遥测]
        PRO[product]
        SPA[spatial]
        AUD[alarm + audit]
        OPN[openapi / workflow / biz]
    end

    subgraph DOMAIN[领域进程（按写面拆分）]
        DSVC[mag-device-service :8093]
        MSVC[mag-mission-service :8087]
        SSVC[mag-spatial-service :8094]
        ASVC[mag-alarm-service :8096]
        PSVC[mag-product-service :8097]
        STSVC[mag-stream-service :8098]
    end

    subgraph WORKER[异步处理]
        TW[mag-telemetry-worker :8086]
        PW[mag-product-worker :8085]
        DW[mission DispatchWorker<br/>内嵌于 :8087]
    end

    subgraph AI[AI 能力]
        AG[mag-agent-service :8088]
        MCP[mag-mcp-server :8090]
        KS[mag-knowledge-service :8089]
        MG[mag-model-gateway :8091]
        ALG[mag-algo-ppigrf :8095]
    end

    subgraph GIS[GIS]
        GEO[geoserver :8080]
        PG[(PostGIS mag_gis)]
    end

    subgraph DATA[数据与基础设施]
        MYSQL[(MySQL 8.4 ry-vue)]
        REDIS[(Redis 7 db8/db9)]
        KDB[(pgvector mag_knowledge)]
        MINIO[(MinIO :9000)]
    end

    subgraph OBS[可观测]
        PROM[prometheus :9091]
        GRAF[grafana :3000]
        OTEL[otel-collector :4317]
        TEMPO[tempo :3200]
    end

    NG --> BIZ
    NG --> GEO
    NG --> GW2[device-gateway :8000]
    MQ --> GW2
    GW2 -->|HTTP ingest| STSVC
    BIZ -->|DomainReadClient| DOMAIN
    MSVC -->|/api/mission/dispatch| GW2
    GW2 -->|MQTT mission/down| MQ
    BIZ --> MYSQL
    BIZ --> REDIS
    BIZ --> PG
    AG --> MCP
    AG --> MG --> ALG
    AG --> KS --> KDB
    AG -->|平台工具面| BIZ
    PW --> MINIO
    KS --> MINIO
    BIZ -.-> MINIO
    BIZ --> OTEL
    OTEL --> TEMPO
    GRAF --> PROM
    GRAF --> TEMPO
```

---

## 3. 运行态服务清单（`docker ps` 实测，2026-11-03）

### 3.1 平台服务（compose 内，均 `healthy`）

| 服务 | 容器 | 端口（容器→宿主） | 职责 |
|---|---|---|---|
| mag-front | mag-front | 80→8092、443→8443 | 唯一对外 HTTP 面；静态 dist + 反代 API/GeoServer/WS |
| mag-server | mag-server | 8083 | 业务主站（system/biz/openapi/workflow + 多域 Controller 同进程） |
| mag-device-service | 同名 | 8093 | 设备写面：`/mag/device`、`/mag/group`、`/mag/gw`、`/mag/cert` |
| mag-mission-service | 同名 | 8087 | 任务 API + 状态机 + DispatchWorker + 回执 |
| mag-spatial-service | 同名 | 8094 | `/mag/spatial`、`/mag/gis`、`/mag/nav`、`/mag/coverage` + PostGIS/GeoServer 同步 |
| mag-alarm-service | 同名 | 8096 | `/mag/alarm`、`/mag/audit` |
| mag-product-service | 同名 | 8097 | `/mag/prod`、`/mag/datasource`、`/mag/algo`、`/mag/calib` |
| mag-stream-service | 同名 | 8098 | `/mag/stream`（ingest/transfer）、`/mag/control`、`/mag/monitor` |
| mag-product-worker | 同名 | 8085 | 产品生产流水线（栅格/插值/成果文件） |
| mag-telemetry-worker | 同名 | 8086 | 遥测 Outbox 消费 → `sys_device_telemetry` 批量落库 |
| mag-agent-service | 同名 | 8088 | LangChain4j 编排（local/platform 双模式）+ HITL 派发审批 + GIS 命令白名单 |
| mag-mcp-server | 同名 | 8090 | Streamable HTTP MCP，8 个只读/确认单工具 |
| mag-knowledge-service | 同名 | 8089 | 文档入库、pgvector 检索（dense/sparse/hybrid）、评测 |
| mag-model-gateway | 同名 | 8091 | 模型统一入口：Provider/Prompt/App + 计量 |
| mag-algo-ppigrf | 同名 | 8095 | IGRF 参考场算法（Python） |
| device-gateway | 同名 | 8000（容器内）/9090 gRPC 遗留/9100 metrics | MQTT 接入、协议归一、遥测转发、任务下行 |
| mqtt-broker | 同名 | 1883→18831、9001→19001 | Eclipse Mosquitto 2 |
| geoserver | 同名 | 8080→8081 | WMS/WFS/WMTS 发布 |
| mag-minio | mag-minio | 9000→19000、9001→19002 | **新增** 对象存储 |
| mag-minio-init | mag-minio-init | — | **新增** 一次性建桶（`restart: no`，Exited 0 即成功） |

### 3.2 数据与可观测

| 组件 | 容器 | 端口 | 说明 |
|---|---|---|---|
| MySQL 8.4 | ruoyi-mysql | 3306 | 库 `ry-vue`，运行账号 `mag_app`/`mag_server_r`，DDL 走 Flyway `mag_migrator` |
| Redis 7 | ruoyi-redis | 6379 | db8 会话/缓存，db9 Agent 记忆 |
| PostGIS 16-3.4 | mag-postgis | 5433 | 库 `mag_gis`：`mag_track`/`mag_coverage`/`mag_spatial_feature` |
| pgvector pg16 | mag-knowledge-db | 5434 | 库 `mag_knowledge`：`kb_document`/`kb_chunk`/`kb_ingest_task`/`rag_collections` |
| Prometheus | mag-prometheus | 9090→9091 | 抓 mag-server actuator + gateway :9100 |
| Grafana | mag-grafana | 3000 | 数据源：Prometheus + **Tempo（新增）** |
| otel-collector | mag-otel-collector | 4317→14317、4318→14318 | **新增** OTLP 接收 → Tempo |
| tempo | mag-tempo | 3200→13200 | **新增** Trace 存储（local 后端，7 天） |

### 3.3 宿主进程（不入容器）

| 进程 | 端口 | 说明 |
|---|---|---|
| Ollama | 11434 | OpenAI 兼容 `/v1`；经 `mag-model-gateway` 统一调用（可回落直连） |
| GoManege | 8090 | 旁路订阅 MQTT + 网关进程托管（宿主管理面板） |

---

## 4. 五条核心数据流

| # | 流 | 路径 | 关键机制 |
|---|---|---|---|
| ① | 遥测上行 | 设备 → MQTT `platform/device/{id}/telemetry` → gateway 归一 → `POST /mag/stream/ingest`（`X-Mag-Gateway-Key` + IP 白名单 + `traceparent`）→ stream-service → `telemetry_ingest_item` Outbox → telemetry-worker → `sys_device_telemetry` | QoS1、批量、失败重试、死信计数 |
| ② | 任务下行 | 前端 → mission-service（状态机 `DISPATCHING` + `mission_dispatch_item`）→ DispatchWorker → `POST {gw}/api/mission/dispatch` → MQTT `mission/down` → 设备 | `command_id` 幂等（`uk_mdi_command`）、退避重试、超时 TIMEOUT、死信 |
| ③ | 任务回执 | 设备 → MQTT `mission/up` → gateway → `POST /mag/mission/receipt`（或旧 `/mag/stream/mission/reply`）→ 状态推进 | 重复回执按 `commandId` 忽略 |
| ④ | 文件/进度 | 设备 `file/upload`/`file/progress` → gateway → `/mag/stream/transfer/progress` → `transfer_job`/`transfer_chunk` | `uk_tj_code`；分片按文件名覆盖幂等 |
| ⑤ | GIS/实时 | 前端 `/ws/` → gateway WebSocket；GIS 走 GeoServer WMS/WMTS；空间写入由 spatial-service 同步 PostGIS → GeoServer | nginx 变量转发，上游缺席只 502 对应路径 |

---

## 5. AI 链路（受控）

```text
Vue3 智航对话
   ↓ SSE /chat/stream
mag-agent-service  ──工具面──> mag-server /mag/agent/tools/**（X-Mag-Agent-Key）
   │                 └───────> mag-mcp-server /mcp（只读 + dispatch_prepare）
   ├── LLM ──> mag-model-gateway /model/v1/chat（X-Mag-Model-Key，统一计量）
   ├── 知识 ──> mag-knowledge-service /knowledge/v1/search（X-Mag-Knowledge-Key）
   └── GIS ──> gis_scene_command 工具 → 白名单 JSON → 前端 useGisSceneCommand 校验执行
```

红线（代码强制）：

1. Agent 不持有业务库账号；全部业务事实经 `/mag/agent/tools/**`。
2. 任务派发只到 `dispatch/prepare`（`AWAITING_CONFIRM` + HITL 审批，超时 300s 自动拒绝），`executeDispatch` 不对模型暴露。
3. 地图操作只能输出 `GisSceneCommandType` 白名单命令，前端独立二次校验，无 `eval`。
4. 知识检索强制租户 + 文档权限过滤，答案带 `[n]` 引用。

---

## 6. 技术栈（实测版本）

| 层 | 技术 |
|---|---|
| 前端 | Vue 3.5 + TypeScript + element-plus + OpenLayers 10 + pinia + vite 5 |
| 业务后端 | Spring Boot 3.x，`maven.compiler.release=17`，JRE 21 运行 |
| 设备网关 | GoFrame v2（Go 1.25 构建，alpine 3.20 运行，非 root） |
| AI | LangChain4j（本地编排）、Ollama `qwen2.5:7b`、pgvector HNSW + `pg_trgm` |
| 数据 | MySQL 8.4、Redis 7、PostGIS 16-3.4、pgvector pg16、MinIO |
| GIS | GeoServer 2.25.0（kartoza） |
| 观测 | Prometheus 2.53、Grafana 11.1、OTel Collector 0.111、Tempo 2.6.1 |
| 部署 | Docker Compose（bridge `mag-net`），离线镜像 tar 交付 |

---

## 7. 与 2026-10 架构建议的偏差（结论性）

| 建议 | 现状 | 判断 |
|---|---|---|
| Mission 初期并入主站 | 已独立 `:8087` | 保留，理由是状态机与 Outbox 写入边界清晰；但**必须**守住"不共享业务表、只走 HTTP 契约"，否则退化为分布式单体 |
| model-gateway 暂不独立 | 已独立 `:8091` | 保留，收益可计量（统一密钥/限流/用量） |
| 知识服务初期可合并 | 已独立 `:8089` + 独立库 | 保留，隔离 Embedding 与检索负载 |
| 建议补 MinIO | 已补（2026-11-03） | 完成，规范见 `05-STORAGE-SPEC.md` |
| 建议 OTel 全链路 | 已补（2026-11-03） | 完成，Java 侧走 javaagent，Go 侧注入 `traceparent` |
| 建议 GIS 命令白名单 | 已补（2026-11-03） | 完成，见 `03-INTERFACE-CONTRACT.md` §10 |
| 建议 compose 多文件拆分 | 仍单文件（1300+ 行） | 待办；当前以注释分区 + profile 维持可读性 |
| 建议结构化日志 | 部分（`MagTraceFilter` → MDC + `traceId`） | 待办：JSON encoder 未统一 |
