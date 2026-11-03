# mag-stack 项目架构文档

> 版本：2026-10-26 · 仓库：`E:\GeoAgent\mag-stack`
> 本文所有端口/路径/表名/主题均为仓库与运行态实测核实，非推断；标注 ✓ 的事实来源见文末附录
> 配套文档：`DEPLOY_EXPORT_OPS.md`、`DEPLOY_LINUX_OPS.md`
> 微服务边界（权威）：`mag-v2/docs/MICROSERVICE_EVOLUTION.md`、`mag-v2/docs/PHASE0_NOTES.md`
> **架构四件套（2026-11-03 起为权威，优先阅读）**：`docs/architecture/01~05`（其中 01 已按实测更正服务清单为 30 个 compose 服务）

---

## 1. 项目定位

**地磁平台（MAG Platform）单机交付栈**：面向地磁探测设备的设备接入 + 任务下发 + 遥测数据治理 + GIS 可视化 + 系统管理的**单机一体化 Docker 系统**（compose 默认 14 服务 + 可选 monitoring profile）。

后端形态为**模块化单体 + 按需多进程**：`mag-server`（其余在线 API / `mag_app`）；阶段1 已拆 `mag-product-worker`、`mag-telemetry-worker`、`mag-mission-service`（任务 API+派单）。阶段2 知识检索（AI 阶段 2，2026-10-26）已拆 `mag-knowledge-service`（:8089，文档入库 / 租户过滤向量检索）+ `mag-knowledge-db`（独立 pgvector 实例，库 `mag_knowledge`）。`mag-agent-service`（:8088）为独立 Agent 进程，2026-10-26 起具备 **local/platform 双编排模式**（LangChain4j 本地编排 / 平台转发，`MAG_AGENT_MODE` 切换，详见 §6、§12）。`device-gateway`、`mag-front`、GeoServer 仍独立。无服务发现/配置中心/消息总线/分库。

三条业务主线：
1. **设备面**：地磁/GNSS 设备经 MQTT 上行遥测，经网关清洗回传平台入库
2. **平台面**：Web 管理台（RuoYi 魔改 mag-v2）做任务编排、GIS 数据管理、系统/租户管理
3. **GIS 面**：GeoServer 发布空间图层，前端 OpenLayers 直连渲染

## 2. 运行时拓扑

```mermaid
flowchart LR
  subgraph EDGE[设备面(现场)]
    DEV[地磁/GNSS/采集设备]
  end

  subgraph NET172[容器网络 mag-net (bridge)]
    MQTT[mqtt-broker<br/>eclipse-mosquitto:2<br/>:1883→宿主18831 / :9001→19001]
    GW[device-gateway<br/>GoFrame v2<br/>:8000 HTTP+WS<br/>:9090 gRPC(占位,无 Java 客户端)<br/>:9100 metrics]
    SRV[mag-server<br/>Spring Boot 3.x JRE21<br/>:8083]
    AGENT[mag-agent-service<br/>Spring Boot 3.x JRE21<br/>:8088 local/platform 双编排]
    KNOW[mag-knowledge-service<br/>Spring Boot 3.x JRE21<br/>:8089 知识入库/租户过滤检索]
    KDB[(mag-knowledge-db<br/>pgvector pg16<br/>库 mag_knowledge<br/>:5432→宿主5434)]
    FRONT[mag-front<br/>nginx 1.27 + Vue3 dist<br/>:80→宿主8092]
    GEO[geoserver<br/>kartoza 2.25.0<br/>:8080→宿主8081]
    MYSQL[(ruoyi-mysql<br/>mysql:8.4<br/>库 ry-vue<br/>:3306)]
    REDIS[(ruoyi-redis<br/>redis:7-alpine<br/>db8 / db9 agent记忆)]
    PG[(mag-postgis<br/>postgis 16-3.4<br/>库 mag_gis<br/>:5432→宿主5433)]
  end

  subgraph HOST[宿主(不入容器)]
    GM[GoManege 管理面板<br/>(gomanege.exe)<br/>:8090]
    GSD[(geoserver_data/<br/>bind-mount)]
    MON[prometheus :9091<br/>grafana :3000<br/>(--profile monitoring)]
    OLLAMA[Ollama :11434<br/>OpenAI 兼容 /v1<br/>qwen2.5:7b]
  end

  BROWSER[浏览器用户]

  BROWSER -->|:8092 静态+代理| FRONT
  FRONT -->|/dev-api/,/admin-api/→:8083| SRV
  FRONT -->|/geoserver/→:8080| GEO
  FRONT -->|/ws/→:8000 WebSocket| GW
  BROWSER -.->|WMS/WMTS :8081| GEO

  DEV -->|MQTT 上行主题| MQTT
  MQTT <-->|订阅 platform/device/+/+| GW
  GW -->|POST /mag/stream/ingest<br/>mission/reply · transfer/progress<br/>ingest 密钥| SRV
  SRV -->|HTTP /api/mission/dispatch<br/>Outbox 投递器 · dispatch 密钥| GW
  GW -->|MQTT mission/down · control/down| MQTT
  MQTT -->|下行| DEV

  SRV --> MYSQL
  SRV --> REDIS
  SRV -->|空间同步| PG
  AGENT -->|/mag/agent/tools 工具面（双模式共用）<br/>platform 模式 chat 转发旧链路| SRV
  AGENT -->|local 模式会话记忆 Redis db9| REDIS
  AGENT -.->|OpenAI 兼容 /v1| OLLAMA
  SRV -.->|KnowledgeProvider(dify 对照/http/none) 知识检索| KNOW
  AGENT -.->|local 模式 @Tool knowledgeSearch| KNOW
  KNOW --> KDB
  KNOW -.->|Embedding OpenAI 兼容 /v1| OLLAMA
  GW -.->|文件上传 data/uploads| GW
  GEO <-.->|data_dir bind| GSD
  GM -.->|旁路观察 MQTT + 托管网关进程| GW
  MON -->|scrape actuator + :9100/metrics| SRV
  MON --> GW
```

## 3. 代码树（仓库 → 运行职责）

```
mag-stack/
├── mag-v2/                        # 平台主工程（RuoYi-Vue 魔改，Java 17+）
│   ├── backend/                   # Maven 多模块（mvnw 无需全局 maven）
│   │   ├── mag-boot/              # 启动模块 → target/mag-server.jar → Dockerfile COPY 进 JRE21 镜像
│   │   ├── mag-product-worker/    # 阶段1 产品算法 Worker → :8085
│   │   ├── mag-telemetry-worker/  # 阶段1 遥测 Outbox 消费 → :8086
│   │   ├── mag-mission-service/   # 阶段1 任务 API + DispatchWorker → :8087
│   │   ├── mag-agent-service/    # Agent 进程（无 SQL 库）；2026-10-26 起 LangChain4j 本地编排 → :8088
│   │   ├── mag-knowledge-service/ # 阶段2 知识服务（Flyway V1__knowledge_init：kb_document/kb_chunk/kb_ingest_task）→ :8089
│   │   ├── mag-common/            # 通用件
│   │   ├── mag-infra/             # 基础设施适配
│   │   ├── mag-security/          # 认证/安全（Bearer→平台 token 由 nginx map 预处理）
│   │   ├── mag-module-system/ + mag-module-system-api/   # RuoYi 系统域(sys_user/sys_dept/menu/auth)
│   │   ├── mag-module-workflow/                          # 工作流
│   │   ├── mag-module-device/     # 设备域（device/cert/group/gw_connection + Query 门面）
│   │   ├── mag-module-mission/    # 任务域（状态机 + Outbox 投递 + 回执）
│   │   ├── mag-module-product/    # 产品域（prod/mapprod/datasource/calib）
│   │   ├── mag-module-spatial/    # 空间域（spatial/nav/coverage + PostGIS/GeoServer 同步）
│   │   ├── mag-module-stream/     # 遥测域：ingest 回传 + transfer_job（不依赖 biz）
│   │   ├── mag-module-biz/        # 聚合壳：alarm/audit/bootstrap/dashboard/series/infra
│   │   ├── mag-module-openapi/    # 开放 API（mag_api_client 应用接入）
│   │   ├── golden/                # 黄金基线(golden_diff.py 对拍数据)
│   │   └── scripts/               # run.ps1 / smoke / golden-diff / flyway baseline
│   ├── web/                       # Vue 3.5 + element-plus + OpenLayers 10 + pinia + vite5
│   │                              # /pp 原型面由 sync-pp.mjs 注入; build→dist→nginx 镜像
│   └── docs/                      # MICROSERVICE_EVOLUTION / PHASE0_NOTES / ARCHITECTURE*
├── device-gateway/                # Go + GoFrame v2 设备接入网关
│   ├── main.go + internal/
│   │   ├── controller/            # HTTP:/api/gateway/health · /api/mission/dispatch 等
│   │   ├── consts/mqtt.go         # ⭐ MQTT 主题常量表（见 §5）
│   │   ├── service/               # mqtt 回传、遥测转发；grpcserver 为遗留口（Java 未调用）
│   │   └── ...                    # points(测点表) 上传/任务/审计
│   ├── manifest/config/config.docker.yaml   # 栈内专用配置（ingest/dispatch 双密钥）
│   ├── demo/                      # cmd.go AddStaticPath 必须存在,缺失进程 fatal
│   └── Dockerfile.stack           # golang:1.25-alpine 多阶段 → alpine:3.20(非 root)
├── GoManege/                      # ⚠ 不入容器:宿主运行的网关管理可视化面板(轻量Go,paho/ws/yaml)
│   ├── main.go + internal/{cfg,logx,monitor,mqttwatch,web} + static/index.html
│   └── gomanege.exe               # 已编译产物;Linux 需 go build
├── script/docker/                 # ⭐ 部署编排
│   ├── docker-compose.mag-stack.yml     # 默认单栈 14 服务 + monitoring profile(Prom/Grafana)
│   ├── docker-compose.mag-infra.yml     # 非默认中间件件(Kafka/TDengine/EMQX)勿混启
│   ├── .env.dev / .env.example / .env.target-dind   # 环境基线(端口+口令+密钥)
│   ├── Dockerfile.mag-front       # nginx1.27 + dist → mag-front:local
│   ├── mag-postgis-init.sql       # PostGIS 首建库初始化(extension)
│   ├── mag-knowledge-db-init.sh   # pgvector 首建库初始化(创建运行时账号 mag_knowledge_w)
│   └── monitoring/                # prometheus.yml + grafana provisioning/dashboards
├── scripts/                       # 运维脚本族(ps1 Windows版 + sh Linux版 + sh独立可跑)
│   ├── deploy_mag_stack.ps1       # CD:版本/健康闸门(:180s)/自动回滚/多目标(tcp,ssh)/registry
│   ├── stack_up.ps1 / stack_up.sh         # 一键起栈(检查jar-dist→compose up -d --build)
│   ├── stack_health.ps1 / stack_health.sh # 确定性健康闸门(PS:37项/SH:28项,复绿判据)
│   ├── stack_down.ps1 / probe_all.ps1 / backup_data.ps1 ...
│   ├── bootstrap_target.ps1       # 目标机初始化(等价 save|load 通道)
│   ├── export_bundle.ps1          # 一键导出离线交付包(镜像tar+db+卷+bundle+manifest)
│   ├── build_mag_backend.ps1      # mvnw 打后端 jar
│   ├── mosquitto/mosquitto.conf   # MQTT broker 配置(bind 源)
│   └── nginx/front.docker.conf    # ⭐ mag-front 代理规则(见 §8)
├── sql/                           # 建库/seed/原型同步脚本(sync-prototype-docker.ps1 等)
├── geoserver_data/                # GeoServer data_dir(宿主 bind 源,workspace/图层持久化)
└── DEPLOY_EXPORT_OPS.md / DEPLOY_LINUX_OPS.md / ARCHITECTURE.md
```

## 4. 五条核心数据流

| # | 流 | 路径 | 说明 |
|---|---|---|---|
| ① | 遥测上行 | 设备→MQTT→gateway→**HTTP POST `/mag/stream/ingest`**（`MAG_GW_INGEST_KEY` + 源 IP 白名单）→`mag-module-stream`→MySQL `sys_device_telemetry` 等 | 网关清洗规约后转推；Kafka 默认关闭 |
| ② | 任务下行 | 前端→mag-server（Outbox：`DISPATCHING` + `mission_dispatch_item`）→**HTTP POST `/api/mission/dispatch`**（`MAG_GW_DISPATCH_KEY`）→gateway→MQTT `platform/device/{id}/mission/down` | 回执：`mission/up`→gateway→`/mag/stream/mission/reply` 或 `/mag/mission/receipt`（`MagMissionReceiptController`）。**:9090 gRPC 仍监听，Java 平台未调用** |
| ③ | 控制下行 | mag-server stream 控制命令→gateway→MQTT `platform/device/{id}/control/down` | 与任务派单分主题 |
| ④ | 文件/进度 | 设备 `file/upload`/`file/progress`→gateway→`/mag/stream/transfer/progress` | SN→deviceId 经 `MagDeviceQueryService`，不直读设备 Mapper |
| ⑤ | GIS / 实时 | 业务→GeoServer WMS/WMTS；前端 `/ws/`→gateway WebSocket | 空间规则在 `mag-module-spatial` |

## 5. MQTT 主题体系（`device-gateway/internal/consts/mqtt.go` ✓）

broker：`device-gateway` 账号 @ mqtt-broker:1883；订阅见 `SubscribeTopics`（GoManege 旁路订阅同前缀）

| 主题模板 | 方向 | 内容 |
|---|---|---|
| `platform/device/{id}/heartbeat` | 上行 | 心跳 |
| `platform/device/{id}/telemetry` | 上行 | 遥测 |
| `platform/device/{id}/magnetic` | 上行 | 磁数据 |
| `platform/device/{id}/gnss` | 上行 | GNSS 定位 |
| `platform/device/{id}/mission/up` | 上行 | 任务回执 |
| `platform/device/{id}/file/upload` / `file/progress` | 上行 | 文件上传/进度 |
| `platform/device/{id}/mission/down` | 下行 | 任务派单（HTTP `/api/mission/dispatch` 发布） |
| `platform/device/{id}/control/down` | 下行 | 控制指令 |

## 6. 运行时组件表（`docker-compose.mag-stack.yml` ✓）

| 容器 | 镜像 | 宿主端口（默认 127.0.0.1 绑定） | 数据持久化 | 健康检查 |
|---|---|---|---|---|
| ruoyi-mysql | mysql:8.4 | 3306 | 卷 mag-mysql-data | ✔ mysqladmin ping |
| ruoyi-redis | redis:7-alpine | 6379 | 卷 mag-redis-data | ✔ redis-cli ping |
| mqtt-broker | eclipse-mosquitto:2 | 18831 / 19001(WS) | 卷 mqtt-data/log + 宿主 mosquitto.conf (ro) | — |
| mag-postgis | postgis/postgis:16-3.4 | 5433 | 卷 mag-postgis-data + init.sql(ro) | ✔ pg_isready |
| mag-knowledge-db | pgvector/pgvector:pg16 | 5434 | 卷 mag-knowledge-db-data + init.sh(ro) | ✔ pg_isready |
| geoserver | kartoza/geoserver:2.25.0 | 8081 | **宿主 bind `geoserver_data/`** | — |
| mag-server | mag-stack/mag-server (缺省 local tag) | 8083 | 卷 mag-server-logs（14天/1GB滚动，非root运行） | （依赖上游 healthy 起） |
| mag-product-worker | mag-stack/mag-product-worker (缺省 local tag) | 8085 | 卷 mag-product-worker-logs | — |
| mag-telemetry-worker | mag-stack/mag-telemetry-worker (缺省 local tag) | 8086 | 卷 mag-telemetry-worker-logs | — |
| mag-mission-service | mag-stack/mag-mission-service (缺省 local tag) | 8087 | 卷 mag-mission-service-logs | — |
| mag-agent-service | mag-stack/mag-agent-service (缺省 local tag) | 8088 | 卷 mag-agent-service-logs | —（可探 /actuator/health；/agent/v1/catalog 返回编排模式） |
| mag-knowledge-service | mag-stack/mag-knowledge-service (缺省 local tag) | 8089 | 卷 mag-knowledge-service-logs | （依赖 knowledge-db healthy 起；可探 /actuator/health，X-Mag-Knowledge-Key 鉴权） |
| mag-front | mag-stack/mag-front | **8092 →80（统一入口）+ 8443 →443（HTTPS，阶段4）** | 镜像内置 dist + 自签证书（scripts/nginx/certs，gen_front_tls.ps1 生成，正式 CA 可挂载覆盖）；dist 可外置：`-f script/docker/compose.front-dist.yml` 把宿主目录挂到 `/usr/share/nginx/html`，改前端免重建镜像（见 `DEPLOY_LINUX_OPS.md` §5.1） | — |
| device-gateway | mag-stack/device-gateway | 8000 / 9090(gRPC 遗留) / 9100(metrics) | — | — |
| mag-prometheus | prom/prometheus:v2.53.0 | 9091 | 卷 + prometheus.yml(ro) | profile: monitoring |
| mag-grafana | grafana/grafana:11.1.0 | 3000 | 卷 + provisioning/dashboards(ro) | profile: monitoring |

## 7. 存储面（实测 ✓）

- **MySQL `ry-vue`**：运行时 **`mag_app`（DML）**；Flyway **`mag_migrator`（DDL）**。结构：Flyway V1 基线 + V2 `mission_dispatch_item`。六域写账号已建但应用未切换（见 PHASE0_NOTES）。业务含 `device`/`mission*`/`sys_device_telemetry`/`prod_*`/`spatial_*`/`mag_tenant`/`mag_api_client` 等。
- **PostGIS `mag_gis`**（mag 用户）：`mag_track` / `mag_coverage` / `mag_spatial_feature`；同步由 **`mag-module-spatial`** 完成
- **pgvector `mag_knowledge`**（mag-knowledge-db :5434，双账号：`mag_knowledge_m` Flyway DDL/库 owner + `mag_knowledge_w` 运行时仅 DML）：表 `kb_document` / `kb_chunk` / `kb_ingest_task`（HNSW cosine，vector(768)），由 **`mag-knowledge-service`** 独占写入。Flyway V4 `V4__hybrid_search.sql` 追加 `pg_trgm` 扩展 + `idx_kb_chunk_content_trgm`（GIN gin_trgm_ops）支撑稀疏召回；检索三模式：`dense` = HNSW 余弦（`1-(embedding<=>q)`）、`sparse` = `word_similarity(q, content) >= MAG_KNOWLEDGE_SPARSE_MIN_SCORE`、`hybrid` = 两路候选在应用层 RRF 融合（`Σ 1/(k+rank)`，`k=MAG_KNOWLEDGE_RRF_K`，候选 `candidateK = topK * MAG_KNOWLEDGE_CANDIDATE_MULTIPLIER`）。**缺省 `MAG_KNOWLEDGE_SEARCH_MODE=dense`，零行为变化**；agent 工具与 eval 链路恒走 dense
- **Redis db8**：会话/缓存（口令见 `.env`）
- **Redis db9**：`mag-agent-service` LangChain4j 会话记忆（key `mag:agent:memory:{memoryId}`，TTL 默认 24h，复用 ruoyi-redis 实例独立 db 隔离）
- **GeoServer data_dir**：宿主 bind `geoserver_data/`
- **sql/**：按域目录拆分（`identity/` `mission/` `product/` `spatial/` `phase0/` `_bootstrap/`），见 `sql/README.md`
## 8. 前端统一入口与代理（`front.docker.conf` ✓）

mag-front(:8092) 是**唯一对外 HTTP 面**；阶段4 起同时提供 **HTTPS :8443**（TLSv1.2/1.3 + HSTS，自签证书内置于镜像，`MAG_FORCE_HTTPS=1` 时 :80 全量 301 到 `https://$host:$MAG_FRONT_HTTPS_PORT`，默认 0 保留 HTTP 供健康检查/本地开发）。两套 server 块代理规则一致，WebSocket 前端按 `location.protocol` 自动切换 ws/wss，无混合内容：

| 前缀 | 去向 | 备注 |
|---|---|---|
| `/`、`/pp/` | 本地 dist / SPA fallback | `/pp` 原型面（文件未命中回落 index.html，支持深链） |
| `/dev-api/`、`/admin-api/` | mag-server:8083（去前缀） | `Authorization: Bearer x` 改写为裸 token 再透传 |
| `/geoserver/` | geoserver:8080 | 保留 GeoServer 上下文前缀 |
| `/ws/` | device-gateway:8000 | WebSocket upgrade，读超时 1h |

健壮性设计：上游一律**容器内 DNS 变量转发（`127.0.0.11 valid=30s`）**，任一上游缺席只 502 对应路径，nginx 不崩——静态面永不被上游拖死。

## 9. 安全面

- 默认**所有宿主端口绑 127.0.0.1**（LAN 需显式 `MAG_BIND_HOST=0.0.0.0` + 防火墙）
- **网关密钥一分为三**（阶段 0）：
  - `MAG_GW_INGEST_KEY`：gateway→platform 回传（ingest / transfer / mission 回执）
  - `MAG_GW_DISPATCH_KEY`：platform→gateway 派单（空密钥 fail-closed → 503）
  - `MAG_AGENT_TOOL_KEY`：预留（阶段 3 Agent）；未配置时可回退旧 `MAG_STREAM_GATEWAY_KEY`
- **服务间密钥（阶段 2 知识链路）**：`MAG_KNOWLEDGE_KEY`——mag-server / mag-agent-service → mag-knowledge-service 的 `X-Mag-Knowledge-Key`（空密钥 fail-closed；`/actuator/**` 放行）
- 另加 `MAG_STREAM_INGEST_ALLOWED_IPS`（默认回环 + Docker 桥段，**勿用 172.16/12 整段**）
- mag-server / device-gateway 容器均非 root
- 口令变量化：`.env.example` 为占位模板；真实 `.env*` 勿提交
- `docker-compose.mag-infra.yml`（EMQX/Kafka/TDengine）**不在默认栈**；网关 `kafka.enabled=false`

## 10. 观测面

- **Prometheus :9091**：两个 scrape 目标（mag-server `/actuator/prometheus`、gateway `:9100/metrics`），TSDB 15 天留存
- **Grafana :3000**：provisioning 自动装配“MAG/mag-server 运行总览”，admin/mag-admin-2026，禁自注册
- **GoManege :8090（宿主）**：旁路订阅 MQTT 的实时遥测/设备表 + 网关进程启/停/重启托管 + 日志尾读（不复制业务逻辑，纯运维面）

## 11. 质量与交付链

- **健康闸门**：`stack_health.ps1`（37 项 → PASS=37）/ `stack_health.sh`（28 项 POSIX 版）= “部署成功”唯一判据（容器+端口+HTTP+数据面完整性）
- **黄金对拍**：`mag-v2/backend/scripts/golden_diff.py --frozen-old`（基线 `mag-v2/backend/golden/`，35 项业务不变量）
- **CI/CD**：`deploy_mag_stack.ps1`（版本化、健康闸门失败自动回滚、多目标 tcp/ssh/docker context、registry 通道、`--no-build` 纪律）
- **离线交付**：`export_bundle.ps1`（16 镜像 tar：8 自建 + 8 官方，含阶段1 四个 Java 服务与阶段2 `mag-knowledge-service`、官方 `pgvector/pgvector:pg16`，见 DEPLOY_EXPORT_OPS.md §3 + DB dump + 卷快照 + geoserver_data + git bundle + EXPORT_MANIFEST.json(SHA256)）→ 目标机纯 Docker 复活（Linux 十六步见 DEPLOY_LINUX_OPS.md §2-A）

## 12. 演进阶段速览

| 阶段 | 状态 | 说明 |
|---|---|---|
| 0 边界立住 | **主体完成** | 领域模块 + Outbox + 密钥三分 + mag_app；领域 DB 账号运行时隔离遗留 |
| 1 按需拆进程 | **已完成** | 产品/遥测 Worker + 任务服务已落地；身份/工作流/OpenAPI/告警不拆 |
| 2 可靠事件 | **已完成（无 Kafka）** | Outbox 积压/死信指标 + commandId 对账 + 告警日志；Kafka 仍待评估 |
| 3 Agent | **MVP + 本地编排完成** | `mag-agent-service` + 平台工具面；2026-10-26 LangChain4j 本地编排接入（local/platform 双模式、Redis db9 会话记忆、Ollama LLM、工具面 4+1 红线）；Generation 未做；知识服务（AI 阶段 2）**已完成（2026-10-26，验收见 mag-v2/docs/PHASE2_KNOWLEDGE_EVAL.md）** |
| 4 运行治理 | 进行中 | HTTPS 入口已完成（:8443 + HSTS + 可选强制 301，2026-10-26）；**六项能力补全完成（2026-10-26）**：计量落库 model_usage 异步写库 + 用量页、Provider DB 化（DB 优先 yml 兜底 + 播种 + 管理页）、Prompt/应用管理页（BFF /mag/model/** 密钥仅服务端）、appKey 动态装配（AiServices systemMessageProvider + 工具白名单 + 知识开关生效）、检索评测（eval_case/eval_run + top1 命中率 + 结果页）；**agent-service 默认经 model-gateway 调 LLM**（compose 默认 GATEWAY_URL=http://mag-model-gateway:8091、KEY 回落 MAG_MODEL_KEY；GatewayChatModel 已支持 chat(ChatRequest) 工具调用透传：tools 下发 + tool_calls 解析，agent 流量统一纳入网关计量）；**knowledge-service embedding 亦默认经网关**（MAG_KNOWLEDGE_EMBEDDING_GATEWAY_URL，置空回退直连宿主 Ollama；入库/检索/评测的向量化统一计量，depends_on mag-model-gateway）；mag_knowledge 库 Flyway 历史表两服务拆分（flyway_history_model_gateway / flyway_history_knowledge + baseline-on-migrate，消除共用表 checksum 冲突隐患，遗留公共表已 drop）；异机恢复演练、可观测性补强待续 |

细节与验收清单：`mag-v2/docs/MICROSERVICE_EVOLUTION.md`、`PHASE0_NOTES.md`。

## 附：事实来源（本文依据）

| 类型 | 项 | 来源 |
|---|---|---|
| 代码直读 | MQTT 主题、HTTP 派单、Maven 模块、nginx 代理 | consts/mqtt.go、MagGatewayMissionClient、backend/pom、front.docker.conf（✓） |
| 运行态探查 | 容器清单、health、mag_app / mag_migrator 环境变量 | `docker ps`、actuator、gateway health（2026-10-25 ✓） |
| 部署链验证 | compose / stack_health / export_bundle | 2026-10-24 会话实测，见 DEPLOY_EXPORT_OPS.md 附录 |
| 边界文档 | 模块归属、Outbox、密钥三分 | MICROSERVICE_EVOLUTION.md、PHASE0_NOTES.md（✓） |
