# mag-stack 企业级微服务架构设计与改造实施方案

> 日期：2026-10-25  
> 范围：`E:\GeoAgent\mag-stack` 当前单机 Docker 栈  
> 依据：`script/docker/docker-compose.mag-stack.yml`、`mag-v2/backend/pom.xml`、领域实体与 `MagMissionStateService`、`MagStreamTransferController`、`MagGatewayMissionClient`  
> 本文把目标架构落到现有仓库。独立进程数量不是验收标准，数据写入权和故障隔离才是。
>
> **执行进度：阶段 0 主体已实施**；**阶段 1 按需拆进程已完成**（2026-10-25）。
> - 已完成：模块边界 + QueryService；`mag-product-worker`、`mag-telemetry-worker`、`mag-mission-service`；
>   产品 `MagAlgoPipelineExecutor`（algo_task 流水线 / 可选外部 HTTP）。
> - **刻意不拆**：身份、工作流、OpenAPI、告警；mag-server 内多数据源。
> - **阶段 2**：可靠事件（Outbox 积压/死信/commandId）已落地；**Kafka 未启**。
> - **阶段 3**：Agent 工具面 + `mag-agent-service` 已落地；**Agent 本地编排（2026-10-26）已完成**——LangChain4j 1.22.0 接入 agent-service（local/platform 双模式、Redis db9 会话记忆、Ollama LLM，见 §8.1/§9）；Generation 仍未做；**知识服务（AI 阶段 2，2026-10-26）已完成**——`mag-knowledge-service`（:8089）+ 独立 pgvector 库 `mag_knowledge`（:5434）+ `KnowledgeProvider` 适配（见 §8.4）。
> - **阶段 4**：入口自签 HTTPS、`X-Mag-Trace` 贯通、Outbox Prometheus 告警、治理验收脚本已落地。
> 实施记录见 **`PHASE0_NOTES.md`**。

## 1. 结论

当前核心业务是**模块化单体**，不是领域微服务。`mag-boot` 把 `security`、`device`、`mission`、`product`、`spatial`、`stream`、`biz`（聚合壳）、`system`、`workflow`、`openapi` 打进同一个 `mag-server.jar`。设备网关、MQTT、GeoServer、Prometheus、Grafana 已经是独立进程。

改造沿现有资产演进，不推倒重来：

1. 先在一个进程里按业务能力切开模块，并规定每张业务表只有一个写入方。
2. 设备和遥测先分成两个模块，仍一起部署。任务、产品和遥测的边界先立住。
3. 身份认证继续用 Sa-Token。工作流继续用 Warm-Flow / LiteFlow。入口继续用现有 Nginx。
4. 消息总线、分库、API Gateway 放到跨进程发布确实出现之后。
5. AI 作为栈外能力域：Agent 与生成服务独立部署，只调用 MAG 的授权 API，不连接 `ry-vue`，不持有网关密钥。

## 2. 当前架构阶段

截图里的分层和仓库一致，有两处需要按源码改口。

| 截图表述 | 源码事实 |
|---|---|
| Redis 8 | Redis 7，使用 **database 8** |
| 网关和 MQTT 画在 `mag-server.jar` 盒子里 | 二者是 compose 里的独立容器；与平台的关系是 HTTP / gRPC，不是 Java 模块 |

### 2.1 已经独立部署的部分

| 进程 | 技术 | 职责 |
|---|---|---|
| mag-front | nginx 1.27，宿主 `:8092` | 静态页面；`/dev-api`、`/admin-api` 转到 mag-server；`/geoserver` 转到 GeoServer；`/ws` 转到网关 |
| mag-server | Spring Boot 3.3.5，Java 17，宿主 `:8083` | 全部业务 API、认证、工作流、遥测入库 |
| device-gateway | Go / GoFrame，`:8000` HTTP/WebSocket，`:9090` gRPC | 设备连接、MQTT 订阅、任务派发执行 |
| mqtt-broker | Eclipse Mosquitto 2，`:18831` | `platform/device/{id}/` 主题 |
| MySQL 8.4 | 库 `ry-vue` | 事务与遥测事实表 |
| Redis 7 | db 8 | 会话与缓存 |
| PostGIS 16 | 库 `mag_gis`，`:5433` | 轨迹、覆盖、空间要素 |
| GeoServer 2.25 | `:8081` | 地图发布 |
| Prometheus / Grafana | monitoring profile | 默认不起 |

宿主上的 GoManege（`:8090`）只做旁路观察和进程托管，不进 compose，也不拥有业务数据。

### 2.2 单体内部的真实依赖

Maven 模块已经按技术目录分开，但依赖方向还不是领域方向。

- `mag-module-stream` 的 `pom.xml` **依赖整个 `mag-module-biz`**。
- 遥测传输回执 `MagStreamTransferController` 直接注入 `MagDeviceMapper`，按 SN 查询 `device` 表。这是跨领域读设备主数据。
- 设备、任务、产品、空间、告警的实体和 Mapper 都放在 `org.mag.domain`，物理上集中在 `mag-module-biz`。任何依赖 biz 的模块都能写这些表。
- 任务下发已经不碰 MQTT。`MagMissionStateService` 在状态从 `PUBLISHED` 变为 `DISPATCHING` 的**同一事务**里调用 `MagGatewayMissionClient`，HTTP POST 网关 `/api/mission/dispatch`，请求头是 `X-Mag-Gateway-Key`。

因此：协议接入已经拆出；业务规则和数据所有权还没有拆开。把每个 Maven 模块改成一个 Spring Boot 进程，会得到一个用网络调用粘在同一套表上的分布式单体。

### 2.3 和四条原则的差距

| 原则 | 现状 |
|---|---|
| 按业务能力划分，而不是按代码目录 | 模块名是 security / biz / stream / system，设备、任务、产品、GIS、告警都堆在 biz |
| 每个领域拥有自己的规则和写入权 | 任务状态机在 `MagMissionStateService`，设备台账在 `MagDeviceService`，但 Mapper 是共享的 |
| 跨领域只走 API 或事件 | 遥测模块直接使用设备 Mapper；没有领域事件 |
| Agent 是编排者，不是超级管理员 | 栈内还没有 Agent。现有网关密钥同时用于回传和派单，不能把这把密钥交给 Agent |

## 3. 目标形态

目标分六层。下表是逻辑目标，不是第一阶段的进程清单。

| 层 | 目标 | 第一阶段在本仓库中的形态 |
|---|---|---|
| 接入 | 浏览器、OpenAPI 客户端、运维台 | 继续 Nginx `:8092`。暂不引入独立 API Gateway / WAF |
| 业务领域 | 设备、任务、遥测、产品、空间、告警 | 仍在 `mag-server` 内，按领域模块隔离 |
| AI | Agent、Dify、ComfyUI | 不进入 `mag-server.jar`。Dify、ComfyUI 在本栈 compose 之外 |
| 异步 | 事件与耗时作业 | 继续进程内队列处理遥测背压。跨进程事件以后再引入 |
| 数据 | 写入权清晰的存储 | 继续一个 MySQL 实例，先分表归属和数据库账号 |
| 治理 | 追踪、SLO、发布与恢复 | 现有 Prometheus / Grafana 保持按 profile 启用。追踪和恢复演练单列 |

保留现有 Nginx、MQTT、Go 网关、PostGIS、GeoServer。

## 4. 哪些拆，哪些先不拆

一个服务对应一组业务能力和一个写入方。下表的「服务」在第一阶段是模块边界。

| 领域 | 现有代码与表 | 第一阶段 | 独立部署 |
|---|---|---|---|
| 身份与权限 | `security` + `system`，表 `sys_user`、`sys_role`、`mag_tenant` 等；Sa-Token | 留在现进程。禁止业务模块直接改用户表 | 暂不拆。出现多应用统一身份后再评估 |
| 设备 | `device`、`device_group`、`device_cert`、`gw_connection`；`MagDeviceService` | 从 biz 划出设备模块。网关继续负责连接和 MQTT | 网关已独立。Java 设备模块暂不单独起进程 |
| 任务 | `mission`、`mission_plan`、`mission_review`；`MagMissionStateService` | 划出任务模块。下发只调网关 HTTP，不持有 MQTT 连接 | 高。等写入边界立住后再考虑单独部署 |
| 遥测 | `sys_device_telemetry`；`mag-module-stream` | 与设备分成两个模块，**仍同一部署单元** | 等高吞吐或独立发布需求出现 |
| 地磁产品 | `prod_job`、`prod_node`、`mag_map_product`、`data_source`、`calib_coeff` | 划出产品模块。耗时算法以后丢给 Worker | 高。在线 API 与 Worker 分离优先于拆成很多服务 |
| 空间与 GIS | `spatial_object`、`nav_result`、`mag_coverage_cell`、`gis_type_dict`；GeoServer 已独立 | 业务规则留在空间模块。地图渲染继续 GeoServer | 中 |
| 监控告警 | `alarm`、`audit_log` | 先分清业务告警和基础设施监控，不合并成一个大服务 | 中，暂不拆成 alarm-service |
| 工作流 | Warm-Flow、LiteFlow，`mag-module-workflow` | 保留。流程定义不搬进各领域 | 暂不拆 |
| OpenAPI | `mag-module-openapi`，`mag_api_client` | 保留为对外适配层 | 暂不拆 |
| common / infra | 技术库、本地 OSS、租户插件 | 只放技术能力。新的业务规则不再放进公共模块 | 不拆成服务 |
| Agent | 栈内不存在 | 新建独立服务 | 独立部署，不进 mag-server |
| 图像生成 | 栈内不存在；OSS 目前是本地磁盘 | Generation Service 调 ComfyUI，文件走受控存储 | 独立运行，GPU 与在线 API 分开 |

设备和遥测的部署单元可以相同。二者的代码、表和数据库账号从第一阶段就分开。`stream` 对整个 `biz` 的 Maven 依赖要去掉。

## 5. 数据所有权

初期继续使用 MySQL `ry-vue`。共享实例不等于共享写入权。

| 数据 | 唯一写入方 | 其他领域允许的做法 | 存储 |
|---|---|---|---|
| `sys_user`、`sys_role`、`sys_menu`、`mag_tenant` | 身份模块 | 读已认证的租户和用户上下文 | MySQL |
| `device`、`device_group`、`device_cert` | 设备模块 | 用 SN 换设备 id 的查询接口 | MySQL |
| `mission`、`mission_plan`、`mission_review` | 任务模块 | 投递「请下发」命令，不改任务行 | MySQL |
| `sys_device_telemetry` | 遥测模块 | 按设备 id 查询曲线 | MySQL。吞吐不够再评估时序库，不在第一阶段更换 |
| `transfer_job` | 遥测/传输模块 | 解析设备时只读设备查询接口 | MySQL |
| `prod_job`、`prod_node`、`mag_map_product` | 产品模块 | 订阅「数据可用」一类事件 | MySQL；大文件走对象存储 |
| `spatial_object`、`nav_result`、`mag_coverage_cell` | 空间模块 | API 或事件获取结果 | 业务表在 MySQL；空间几何在 PostGIS `mag_gis` |
| `alarm`、`audit_log` | 告警/审计模块 | 提交告警命令 | MySQL |
| Agent 会话、工具调用、运行预算 | Agent Service | 无 | Agent 自己的库。第一阶段可以是独立 schema |
| 知识文档、分块与向量（`kb_document`/`kb_chunk`/`kb_ingest_task`） | 知识模块（`mag-knowledge-service`） | 经 `/knowledge/v1/search` 检索（tenantId 必填，SQL 层强制租户过滤） | 独立 PG `mag_knowledge`（pgvector，HNSW cosine，vector(768)） |
| 生成任务与文件元数据 | Generation Service | 无 | 独立逻辑库 + 受控对象存储 |
| 会话与短期状态 | 各模块只写自己的 key 前缀 | 不把业务主数据只放在 Redis | Redis db 8 |

本地 OSS（`LocalOssClientImpl`）在契约上像对象存储，物理上是磁盘目录。产品大文件和生成文件在引入对象存储之前，也必须按租户前缀存放，下载时重新鉴权。

### 5.1 第一阶段要改的依赖

1. 新增薄的设备查询接口，例如按 SN 返回 `deviceId` 与租户。实现留在设备模块。
2. `MagStreamTransferController` 删除对 `MagDeviceMapper` 的依赖，改为调用该接口。
3. `mag-module-stream` 不再依赖整个 `mag-module-biz`。
4. 为设备、任务、遥测、产品、空间分别建立数据库账号，应用账号只有本领域表的写权限。跨领域账号只有明确列出的只读表。
5. 迁移脚本按领域目录拆开，仍打进同一个 MySQL。

在这五步完成之前，不新起 Spring Boot 进程。

## 6. 任务下发：从当前事务到可靠状态机

今天的实现在 `MagMissionStateService.transition`：

- 合法流转：`PENDING_REVIEW → APPROVED → PUBLISHED → DISPATCHING → EXECUTING`，以及暂停、恢复、取消。
- `DISPATCH` 时，在 `@Transactional` 里调用网关，然后 `updateScopedById`，并写 `mission_review`。
- 网关 HTTP 成功被当成进入 `DISPATCHING`。这里没有区分「网关已接收」「设备已收到」「设备已执行」。
- 网关调用发生在数据库事务内。调用成功而提交失败时，设备可能已收到指令，库中的任务仍是旧状态。

第一阶段不引入消息中间件，先把状态说清，并让副作用离开锁表事务：

1. 任务模块校验租户、权限和当前状态。
2. 同一事务里把状态写成 `DISPATCHING`，并插入一条待投递记录（命令 id、任务 id、设备 SN、过期时间、状态 `PENDING`）。此记录就是日后的 Outbox，现在由进程内投递器读取。
3. 事务提交后向调用方返回任务 id。
4. 投递器调用现有 `/api/mission/dispatch`。成功把投递记录改为 `GATEWAY_ACCEPTED`。
5. 网关或设备回执到达后，任务模块把任务改为 `EXECUTING` 或失败。回执处理按命令 id 幂等。
6. 超时进入 `RETRY`、`FAILED` 或待人工处理。禁止把 HTTP 发送成功写成业务完成。

遥测回传继续写 `sys_device_telemetry`，不更新 `mission` 行。若产品需要「已收到首帧遥测」，由遥测模块发出事实，任务模块自己改状态。

跨进程的那天，把进程内投递器换成消息总线，表结构不用再发明一次。

## 7. 通信约定

沿用现有协议。

| 场景 | 现在 | 约定 |
|---|---|---|
| 浏览器访问 MAG | Nginx 后的 REST | 保持。统一认证在 Sa-Token |
| 任务下发到网关 | HTTP + 网关密钥 | 保持协议。命令带 id 和过期时间 |
| 设备接入 | MQTT、WebSocket、gRPC | 只存在于网关和设备之间 |
| 遥测入库 | 网关 POST `/mag/stream/ingest`，进程内有界队列，队满丢弃 | 保持，直到需要跨进程消费 |
| 地图 | `/geoserver/` 反代 | 保持。敏感图层不另开公网端口 |
| Agent 调业务 | 尚无 | 内部 REST，带服务身份、租户和对象权限 |
| 生成图片、长时计算 | 尚无 | 立即返回任务 id |

同步调用补超时、并发上限和有限重试。有副作用的重试必须带命令 id。`tenantId`、`userId` 只从已认证上下文读取，不信任调用方自己填的头。

OpenAPI 契约从领域公开接口开始，而不是从内部 Mapper 开始。任务模块不得引用设备模块的 Mapper。

## 8. AI 融合边界

Dify 与 ComfyUI 位于本栈 compose 之外。融合时新增两个进程，不把提示词、工作流和 GPU 调用写进 `biz`。

### 8.1 Agent Service

负责会话、运行状态、工具注册、参数校验、调用预算和审计。工具背后是设备、任务、遥测、产品的公开 API。

Agent 不配置 `ry-vue` 的数据库账号，不配置 `X-Mag-Gateway-Key`。设备控制类工具单独授权；高风险动作要求人工确认后再调用任务模块的命令接口。

**当前实现（2026-10-26）**：`mag-agent-service`（`:8088`）具备 **local / platform 双编排模式**，由 `MAG_AGENT_MODE` 切换（默认 `platform`，行为与旧版完全一致）：

- `local`：LangChain4j 1.22.0 本地编排——`MagChatModelFactory`（OpenAI 兼容 ChatModel）+ `RedisChatMemoryStore`（Redis db9 会话记忆）+ `MagAiService`（AiServices 组装，中文系统提示 + `@MemoryId` + 工具 + 记忆）；`POST /agent/v1/chat` 返回 `answer/runId/elapsedMs`。
- `platform`：走旧链路转发 mag-server（含 Dify 知识 + AI 审计），行为零变化。
- 工具面 4+1 红线：`PlatformTools` 仅向 LLM 暴露 `listDevices` / `listMissions` / `getMission` / `prepareDispatch` 四个只读/预备工具；副作用 `executeDispatch` **不暴露**给 LLM（确认票人工确认不变）。
- 依赖铁律不变：仅依赖 `mag-common` / `mag-infra`，无 SQL 库（DataSource 自动装配仍 exclude）；LangChain4j 由父 POM `langchain4j-bom` 1.22.0 管理，仅 agent-service 引用，`mag-boot` 不引入。
- `GET /agent/v1/catalog` 返回增加 `orchestration` 字段。

### 8.2 Dify

负责知识库、RAG 和可视化工作流。Dify 的 API Key 不能代替 MAG 的租户和对象权限。MAG 在把工具暴露给 Dify 之前完成授权。

**与 local 模式的关系（2026-10-26 起）**：Dify 仍在 `platform` 模式链路中使用（知识检索 + AI 审计）；`local` 模式（LangChain4j 本地编排）是其**替代路径**，二者并存，由 `MAG_AGENT_MODE` 切换，不因 local 模式下线 Dify。

**阶段 2 起知识检索经 KnowledgeProvider 隔离**（`MagDifyKnowledgeProvider` / `MagHttpKnowledgeProvider` / `MagNoneKnowledgeProvider`，`MAG_AGENT_KNOWLEDGE_PROVIDER=dify|http|none` 装配）：Dify 为默认对照实现（`dify`，零行为变化，审计字段 `difyStatus` 语义不变），可切 `http` 直调 `mag-knowledge-service`。

### 8.3 Generation Service 与 ComfyUI

生成服务校验工作流白名单、输入类型、配额和租户，然后把任务放进队列。ComfyUI 只在内网执行已审核工作流，不对浏览器开放。生成文件按租户隔离，下载时重新鉴权。

### 8.4 知识服务（AI 阶段 2，已完成 2026-10-26）

`mag-knowledge-service` 独立进程（`:8089`）+ 独立向量库 `pgvector/pgvector:pg16`（库 `mag_knowledge`，`:5432`→宿主 `5434`）+ `KnowledgeProvider` 适配器（与 Dify 检索对照）。验收记录：**`mag-v2/docs/PHASE2_KNOWLEDGE_EVAL.md`**（跨租户召回双向 0 泄漏；固定评测集 top1 命中 5/5；knowledge 停止时 chat 仍可用（工具降级）；dify/http 双模式同题对照成立）。

- 边界：独立进程、独立库与独立账号，不进 mag-server；沿用「服务只依赖 mag-common/mag-infra」铁律。`/actuator/**` 放行，业务 API 以 `X-Mag-Knowledge-Key`（`MAG_KNOWLEDGE_KEY`）鉴权，空密钥 fail-closed。
- 存储前提：`postgis/postgis:16-3.4` 已核实**不含 pgvector**，向量检索必须独立 pgvector 实例，不复用 mag-postgis（索引 HNSW cosine，`vector(768)`）。
- 密钥与数据归属：服务间密钥 `MAG_KNOWLEDGE_KEY`（mag-server / mag-agent-service → knowledge-service）；PG 双账号 `mag_knowledge_m`（Flyway DDL、库 owner）+ `mag_knowledge_w`（运行时仅 DML，由 `script/docker/mag-knowledge-db-init.sh` 在数据卷首次初始化时创建），延续六域账号拆分纪律。库 `mag_knowledge` 由 knowledge 服务独占写入，表 `kb_document` / `kb_chunk` / `kb_ingest_task`（Flyway `V1__knowledge_init.sql`，位于 `mag-knowledge-service/src/main/resources/db/migration`）；检索 `tenantId` 必填，租户过滤在 SQL 层强制。
- API 面：`POST /knowledge/v1/documents`（同步入库：分块→向量化→落库，任务表留痕）、`POST /knowledge/v1/search`、`GET /knowledge/v1/documents?tenantId=`、`DELETE /knowledge/v1/documents/{id}?tenantId=`、`GET /knowledge/v1/tasks/{id}`。
- Embedding：宿主 Ollama OpenAI 兼容口（`MAG_KNOWLEDGE_EMBEDDING_*`，默认 `nomic-embed-text` 768 维）。

AI 平台停机时，设备接入、遥测入库和任务状态机仍由现有 mag-server 与网关提供。

## 9. 实施顺序与验收

### 阶段 0：边界立住（仍是一个 mag-server）

- 按第 4 节划出设备、任务、遥测、产品、空间模块的包和表归属。
- 去掉 `stream → biz` 的整模块依赖，传输回执改为设备查询接口。
- 任务下发改为「先提交 `DISPATCHING` 与待投递记录，再调用网关」。
- 五个领域使用不同的数据库账号。
- 验收：遥测代码路径不能 `import` 设备 Mapper；任务代码路径不能写 `device` 表；网关调用失败时任务停留在可重试状态，而不是半提交。

### 阶段 1：发布与扩容按需拆进程

只在出现独立发布或故障隔离需求时拆出进程。优先顺序：产品 Worker、遥测消费、任务服务。身份、工作流、OpenAPI 保持原位。

拆出的进程使用自己的账号和迁移目录。禁止为了编译通过而共享 `org.mag.domain` 里的 Mapper。

**进度（2026-10-25）——产品 Worker 已落地：**

| 项 | 说明 |
| --- | --- |
| 在线 API | 仍在 `mag-server`：`/mag/prod/*`、`/mag/prodjob/*` 只负责投递与查询 |
| 算法进程 | `mag-product-worker`（`:8085`），`MagProdJobWorker` 认领 `prod_job` |
| 表 | Flyway `V3__prod_job_worker.sql`（`next_attempt_at` / `locked_until` / `worker_id`） |
| 账号 | Worker 使用 `mag_prod_w`；mag-server 仍用 `mag_app`；迁移仍只走 `mag_migrator` |
| 防双跑 | compose 中 mag-server `MAG_PRODUCT_WORKER_ENABLED=false`；Worker 进程内恒为 `true` |
| 算法 | `MagAlgoPipelineExecutor`：写 `algo_task`/`algo_task_shard`；可选 `MAG_PRODUCT_ALGO_ENDPOINT` |

**进度（2026-10-25）——遥测消费已落地：**

| 项 | 说明 |
| --- | --- |
| 在线 API | `/mag/stream/ingest` 仍在 mag-server（网关 URL 不变） |
| 落库进程 | `mag-telemetry-worker`（`:8086`），`MagTelemetryOutboxWorker` |
| 表 | Flyway `V4__telemetry_ingest_item.sql`（Outbox） |
| 模式 | compose：`MAG_STREAM_INGEST_MODE=outbox`；本地单 jar 默认仍 `memory` |
| 账号 | Worker 使用 `mag_tele_w`；防双跑：server `WORKER_ENABLED=false` |

**进度（2026-10-25）——任务服务已落地：**

| 项 | 说明 |
| --- | --- |
| 进程 | `mag-mission-service`（`:8087`）：API + DispatchWorker |
| 账号 | `mag_mission_w`；mag-server 关闭 API/Worker 防双跑 |
| 路由 | nginx mission/plan/reply → `:8087`；gateway `missionReplyUrl` 指向 mission-service |
| 刻意不拆 | 身份 / 工作流 / OpenAPI / 告警 |

### 阶段 2：可靠事件

跨进程之后，用阶段 0 的待投递表做 Outbox。消费者按命令 id 幂等。补积压和死信告警。到这一步再评估消息总线，而不是在阶段 0 引入。

**进度（2026-10-25）——可靠事件（无 Kafka）已落地：**

| 项 | 说明 |
| --- | --- |
| 采样 | `MagOutboxMetricsSampler`（mag-server）：mission / telemetry / prod 积压、死信、最老等待年龄 |
| commandId | 重复 command_id 计数 + `GATEWAY_ACCEPTED` 过期未 ACK（stale） |
| 告警 | 超阈打 `RELIABILITY_ALERT` 日志（可配阈值/节流） |
| 运维 API | `GET /mag/infra/outbox/stats`、`/sample` |
| 指标 | `mag_outbox_backlog` / `mag_outbox_dead_letter` / `mag_outbox_events_total` 等 |
| 监控 | Prometheus 抓取四 Java 进程；Grafana 面板 `MAG/Outbox 可靠事件` |
| 未做 | Kafka / 消息总线（仍待积压证据再评估） |

### 阶段 3：AI 能力域

独立部署 Agent Service 与 Generation Service。打通一条只读工具（查设备、查任务）和一条有副作用工具（经任务模块下发，带人工确认）。核心链路在 AI 进程关闭时仍能通过现有界面完成下发和入库。

**进度（2026-10-25）——Agent MVP 已落地：**

| 项 | 说明 |
| --- | --- |
| 平台工具面 | mag-server `/mag/agent/tools/**`，`X-Mag-Agent-Key`（`MAG_AGENT_TOOL_KEY`，fail-closed，不回退网关钥） |
| 只读工具 | `device.list` / `mission.list` / `mission.get` |
| 副作用工具 | `mission.dispatch`：prepare 发确认票 → execute 需 `confirmed=true` |
| Agent 进程 | `mag-agent-service` `:8088`，**无 DataSource**，只调平台工具面 + 运行预算 |
| 提问主链路 | `POST /mag/agent/chat`：规则规划 → 地磁只读工具 → 汇总；表 `mag_agent_run`/`mag_agent_tool_call`；前端 `/pp/agent-chat` |
| Dify | 源码 `E:\GeoAgent\Dify`；适配桩默认 SKIPPED，阶段二再开 HTTP 检索 |
| 未做 | Generation / ComfyUI；Dify 正式检索；Spring AI 全量 ReAct |

**进度（2026-10-26）——LangChain4j 本地编排已落地（Agent 本地编排阶段 1）：**

| 项 | 说明 |
| --- | --- |
| 编排引擎 | LangChain4j 1.22.0（父 POM `langchain4j-bom` import；仅 mag-agent-service 引用 `langchain4j` + `langchain4j-open-ai`，单体 mag-boot 不引入） |
| 新增类 | `org.mag.agentsvc` 下 `llm/MagChatModelFactory`、`memory/RedisChatMemoryStore`、`tools/PlatformTools`、`orchestration/MagAiService` |
| API 双模式 | `POST /agent/v1/chat`：`MAG_AGENT_MODE=local` 走本地编排（返回 `answer/runId/elapsedMs`）；`platform`（默认）走旧链路转发 mag-server（含 Dify 知识 + AI 审计），行为零变化；`/agent/v1/catalog` 增加 `orchestration` 字段 |
| 会话记忆 | Redis db9（复用 ruoyi-redis 实例，独立 db 隔离），key `mag:agent:memory:{memoryId}`，TTL 默认 24h，max-messages 默认 20 |
| LLM | Ollama OpenAI 兼容口 `http://host.docker.internal:11434/v1`，模型 `qwen2.5:7b`，temperature 0.2 |
| 工具面 4+1 | `@Tool` 仅暴露 listDevices / listMissions / getMission / prepareDispatch 四个只读/预备工具；executeDispatch 不暴露给 LLM（确认票红线不变） |
| 依赖铁律 | 不变：只依赖 mag-common/mag-infra，无 SQL 库（DataSource 自动装配仍 exclude） |
| 顺带修复 | mag-infra `MagOutboxMetricsSampler` 改注入主 DataSource 自建 JdbcTemplate（原注入 PostGIS 唯一 JdbcTemplate bean 导致每 15s bad SQL grammar）；修复 mag-infra 测试 `MagTenantLineHandlerTest` 损坏的 package 声明 |
| 未做 | Generation / ComfyUI；知识服务已由 AI 阶段 2 完成（2026-10-26，见 §8.4） |

**进度（2026-10-26）——知识服务已落地（AI 阶段 2）：**

| 项 | 说明 |
| --- | --- |
| 进程 | `mag-knowledge-service`（`:8089`，health `/actuator/health`）+ `mag-knowledge-db`（`pgvector/pgvector:pg16`，库 `mag_knowledge`，宿主 `:5434`，依赖 healthy 起） |
| 表 | Flyway `V1__knowledge_init.sql`：`kb_document` / `kb_chunk` / `kb_ingest_task`（HNSW cosine，vector(768)） |
| 账号 | `mag_knowledge_m`（Flyway DDL/库 owner）+ `mag_knowledge_w`（运行时仅 DML）；沿用「服务只用自己账号」纪律 |
| 密钥 | `MAG_KNOWLEDGE_KEY`（`X-Mag-Knowledge-Key`，fail-closed；`/actuator/**` 放行） |
| API | `POST /knowledge/v1/documents`（入库）/ `POST /knowledge/v1/search`（tenantId 必填）/ `GET /knowledge/v1/documents` / `DELETE /knowledge/v1/documents/{id}` / `GET /knowledge/v1/tasks/{id}` |
| Agent 链路 | mag-server 侧 `MagKnowledgeProvider`（dify 对照/http/none，`MAG_AGENT_KNOWLEDGE_PROVIDER`，默认 dify 零行为变化）；agent-service local 模式新增 `@Tool knowledgeSearch`（knowledge 停止时工具降级返回失败说明，chat 不中断）；工作台 dashboard-chat 仍直连 Dify |
| 租户 | mag-server 控制台 chat 由 `LoginHelper.getTenantId()` 签发租户传入链路；agent local 模式 `MAG_AGENT_KNOWLEDGE_TENANT_ID=1`（仅 local） |
| 验收 | `mag-v2/docs/PHASE2_KNOWLEDGE_EVAL.md`：跨租户双向 0 泄漏 / 评测集 top1 5/5 / dify-http 同题对照成立 |

### 阶段 4：运行治理

与产品边界分开验收：入口 HTTPS、密钥离开仓库默认值、一次真实的异机备份恢复、告警规则、追踪 id 贯穿 Nginx 与 mag-server。多副本和分库不作为本方案的完成条件。

**进度（2026-10-25）——运行治理主体已落地：**

| 项 | 说明 |
| --- | --- |
| HTTPS | `mag-front` `:443` 自签证书（构建生成），宿主 `8443`；HTTP `8092` 保留兼容 |
| 追踪 | nginx `X-Mag-Trace` → `MagTraceFilter` MDC → 出站 RestTemplate；日志 `[trace=…]` |
| 告警 | `prometheus-alerts.yml`：`MagOutboxDeadLetter` / `BacklogHigh` / `DuplicateCommandId` / `StaleAccepted` |
| 备份 | 验收检查 `backup_data.ps1` 产物；异机恢复仍走 `export_bundle` / `RESTORE` 演练单 |
| 密钥 | `.env.example` 占位已有；Git 历史清理 / root·Redis 轮换仍为显式遗留 |
| 验收 | `scripts/phase4_governance_check.ps1` + `stack_health.ps1` 阶段4 项 |
| 未做 | Generation；正式 CA 证书挂载；Vault；多副本 / 分库 |

### 阶段 4 之后：官方姿态（2026-10-25 锁定）

**不再为拆而拆。** 无独立发布 / 扩容证据时保持「单体核心 + 已拆 Worker/任务/Agent」现状。

| 方向 | 姿态 | 触发条件 |
| --- | --- | --- |
| 正式证书 + 强制 HTTPS | 机制已备：挂载覆盖 `/etc/nginx/certs`；`MAG_FORCE_HTTPS=1` + `MAG_HTTPS_EXTERNAL_PORT` | 有域名 / 机构 CA 或 Let's Encrypt 产物时开启 |
| 恢复演练 | `scripts/drill_restore_sidecar.ps1` 旁路导入校验；真异机拷贝 `sql/backup/<stamp>` 后同脚本 | 每次发版或月度至少一次 |
| Kafka / 消息总线 | **默认不上**；`scripts/outbox_kafka_gate.ps1` 瞬时采样 | backlog>2000 或 oldest_age>600s **持续 15m+** 再评估 |
| Generation / ComfyUI | **产品明确需要再开**；不进入 mag-server，不共用 `:8092` 公网入口 | 产品需求单 |
| 继续拆设备/身份/告警 | **不做** | 除非出现独立发布或故障隔离硬需求 |

## 10. 明确不做的事

- 不把每个现有 Maven 模块改成一个 Spring Boot 应用。
- 不在第一阶段更换 Nginx、MQTT、Go 网关、PostGIS、GeoServer。
- 不把 Warm-Flow 拆成独立服务。
- 不把 Sa-Token 重写成另一套身份系统。
- 不让 Agent 连接业务库或持有网关万能密钥。
- 不把 ComfyUI 暴露到与 `:8092` 相同的公网入口。
