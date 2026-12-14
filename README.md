<div align="center">

# GeoAgent · 地磁物联网综合管理平台

**设备接入 · 磁测生产 · 3D GIS · AI Agent · 单机离线交付**

[![Java](https://img.shields.io/badge/Java-17%2B-007396?style=flat-square&logo=openjdk&logoColor=white)](#技术栈)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.3.5-6DB33F?style=flat-square&logo=springboot&logoColor=white)](#技术栈)
[![Vue](https://img.shields.io/badge/Vue-3.5-42B883?style=flat-square&logo=vuedotjs&logoColor=white)](#技术栈)
[![Go](https://img.shields.io/badge/Go-1.25-00ADD8?style=flat-square&logo=go&logoColor=white)](#技术栈)
[![Docker](https://img.shields.io/badge/Docker-Compose-2496ED?style=flat-square&logo=docker&logoColor=white)](#快速开始)

[项目简介](#项目简介) · [核心能力](#核心能力) · [界面预览](#界面预览) · [系统架构](#系统架构) · [快速开始](#快速开始) · [文档索引](#文档索引)

</div>

## 项目简介

GeoAgent（内部代号 **mag-stack**）是面向野外、无人值守地磁探测场景的**单机一体化交付平台**。它把地磁/GNSS 设备接入、遥测治理、任务派发、磁测生产、GIS 发布、多租户管理与 AI Agent 收敛到一套 Docker Compose 栈里，目标是在**没有公网、没有 K8s、没有专职运维**的现场机柜中稳定运行。

平台有两条业务线，共用同一个数据底座：

- **磁测制图线**：设备 → MQTT → 网关规约 → 结构化落库 → 改正/平差 → 网格化/延拓 → 磁图产品 → GIS 发布。
- **地磁导航线**：磁测基准图 + 惯导/磁力计 → 滤波定位 → 位置与保护级输出。

底座是同一套设备台账、任务状态机、原始事实表、质量码体系与租户/审计。核心目标可以概括为一个词：**可复现**——同一个作业换个人跑，产出应一致；同一份交付包换台机器，应能复活出同样拓扑。

> AI 在平台中的定位是**运维助手**，不是磁异常提取或网格化参数的决策者。Agent 独立部署、不持有业务库账号、不持有网关密钥，只通过授权工具面访问平台。

## 核心能力

| 能力域 | 说明 |
|---|---|
| **设备接入** | Go + GoFrame 网关；MQTT QoS1、持久会话、离线排队、重连退避；ingest / dispatch 双密钥分离、IP 白名单、有界队列背压 |
| **任务闭环** | 任务状态机 `PENDING → GATEWAY_ACCEPTED → ACKED`，本地消息表 + Outbox 投递，超时/重试/取消可追踪；设备控制类操作保留人工确认 |
| **磁测数据** | 原始报文与 GNSS 同帧归并、`deviceId + ts` 幂等、质量码取最差、时钟偏差告警；支持主场/日变/平台干扰改正、交叉点平差、网格化、位场延拓等工序 |
| **GIS 与三维** | PostGIS 空间入库、GeoServer 发布 WMS/WMTS、OpenLayers 2D 编辑、Cesium 三维场景；轨迹回放、覆盖热力、走廊挤出、禁飞冲突等专题 |
| **AI Agent** | LangChain4j 本地编排 / 平台转发双模式；Ollama 本地模型；模型网关统一密钥、限流与用量；知识服务支持 dense / sparse / hybrid 检索与租户过滤 |
| **平台治理** | 多租户行级隔离、RBAC、审计、告警、开放 API、工作流与任务编排 |
| **交付运维** | 单机 Compose、37 项健康闸门、35 项业务不变量黄金对拍、离线镜像包、升级失败自动回滚 |

## 界面预览

### 工作台

运营总览、任务待办、设备在线率、测线进度、磁图产品库与智能体运行态集中在一个页面。

![工作台](docs/images/ui-dashboard.png)

### 3D GIS 空间可视化

Cesium 三维场景叠加磁测成果、航线、建筑白膜与空间约束，右侧联动实时遥测与任务状态。

![3D GIS](docs/images/ui-gis-3d.jpg)

### 模型供应商与 Agent 工具

统一管理 OpenAI 兼容供应商、本地 Ollama、模型目录与 Agent 工具；密钥由服务端托管，页面只展示脱敏信息。

![模型供应商](docs/images/ui-model-providers.png)

### 工作流

面向磁测生产与运维的 LLM 工作流：知识入库、质检、报告生成、异常研判等节点可按需编排。

![工作流](docs/images/ui-workflows.png)

### 应用市场

Agent 应用、工具与行业模板的统一入口，支持安装、启停与权限绑定。

![应用市场](docs/images/ui-marketplace.png)

> 完整长截图见 [`docs/images/overview.jpg`](docs/images/overview.jpg)。

## 系统架构

### 总体拓扑

```mermaid
flowchart LR
  subgraph EDGE["现场设备"]
    DEV["地磁 / GNSS 采集设备"]
  end

  subgraph STACK["单机 Docker Compose"]
    MQTT["Mosquitto<br/>MQTT :18831"]
    GW["device-gateway<br/>Go :8000"]
    FE["mag-front<br/>nginx :8092"]
    API["mag-server<br/>Spring Boot :8083"]
    AGENT["mag-agent-service<br/>:8088"]
    KNOW["mag-knowledge-service<br/>:8089"]
    MG["mag-model-gateway<br/>:8091"]
    MCP["mag-mcp-server<br/>:8090"]
    GS["GeoServer<br/>:8081"]
    MYSQL[("MySQL 8.4")]
    REDIS[("Redis 7")]
    PG[("PostGIS 16")]
    VEC[("pgvector")]
  end

  BROWSER["浏览器 / 大屏"]

  DEV -->|"遥测上行"| MQTT
  MQTT <--> GW
  GW -->|"ingest 回传"| API
  API -->|"Outbox 派单"| GW
  GW -->|"任务下行"| MQTT
  BROWSER --> FE
  FE -->|"/dev-api"| API
  FE -->|"/geoserver"| GS
  FE -->|"/ws"| GW
  API --> MYSQL
  API --> REDIS
  API --> PG
  GS --> PG
  AGENT -->|"授权工具 API"| API
  AGENT --> MG
  AGENT --> KNOW
  KNOW --> VEC
  KNOW -->|"Embedding"| MG
  API -.->|"知识检索"| KNOW
```

### 运行形态

- **模块化单体为核**：`mag-server` 是 Spring Boot 3.3.5 的 Maven 多模块单体，按领域拆分为 system / device / mission / product / spatial / stream / biz / openapi 等模块。
- **按负载与故障边界拆进程**：算法 Worker、遥测 Worker、任务服务、设备/空间/告警/产品/流服务、Agent、知识服务、模型网关、MCP Server 独立部署；身份、工作流、OpenAPI 等保持单体。
- **同步通信，无注册中心**：进程间以 HTTP + 共享密钥直调，不引入服务发现与消息总线；单机场景下这层基础设施是纯负担。
- **最终一致**：任务下发使用**本地消息表 + Outbox 投递器**，业务写库与消息落表同事务，投递器异步发送并失败重投；不使用分布式事务。
- **数据所有权**：每张业务表只有一个写入方；跨域读取走 Query 门面，避免模块间直接捅 Mapper。
- **AI 栈外隔离**：Agent 不直连业务库、不持有网关密钥；所有事实经工具 API 获取，副作用工具不暴露给模型。

### 核心服务与端口

| 服务 | 技术 | 默认端口 | 职责 |
|---|---|---|---|
| `mag-front` | nginx + Vue 3 dist | `8092` | Web 入口、静态资源与反向代理 |
| `mag-server` | Spring Boot 3.3.5 | `8083` | 业务 API、认证、任务、GIS 同步、审计 |
| `device-gateway` | Go + GoFrame v2 | `8000` / `9100` | MQTT ↔ HTTP 变形层、任务下发、指标 |
| `mqtt-broker` | Eclipse Mosquitto 2 | `18831`（WS `19001`） | 设备上行/下行主题 |
| `mag-agent-service` | Spring Boot + LangChain4j | `8088` | Agent 编排、会话记忆、工具调用 |
| `mag-knowledge-service` | Spring Boot + pgvector | `8089` | 文档入库、租户过滤检索 |
| `mag-mcp-server` | Spring Boot | `8090` | MCP Server / 工具路由 |
| `mag-model-gateway` | Spring Boot | `8091` | 模型统一入口、密钥、限流、计量 |
| `geoserver` | GeoServer 2.25 | `8081` | WMS / WMTS 空间服务 |
| `ruoyi-mysql` | MySQL 8.4 | 内部 `3306` | 业务库 `ry-vue` |
| `ruoyi-redis` | Redis 7 | 内部 `6379` | 缓存 `db8`、Agent 会话 `db9` |
| `mag-postgis` | PostGIS 16 | `5433` | 空间库 `mag_gis` |
| `mag-knowledge-db` | pgvector / PG16 | `5434` | 知识库 `mag_knowledge` |
| `mag-minio` | MinIO | `19000` / `19002` | 对象存储（可选） |
| `prometheus` / `grafana` | Prometheus / Grafana | `9091` / `3000` | 监控面（`monitoring` profile） |

> 默认所有宿主端口绑定 `127.0.0.1`，需要通过 `MAG_BIND_HOST=0.0.0.0` 显式开放到局域网。

### 关键设计取舍

| 决策 | 选择 | 原因 |
|---|---|---|
| 交付形态 | 单机 Docker Compose，而非 K8s | 现场无公网、无集群、无专职运维；Compose 是可交付、可复现的最小单元 |
| 后端形态 | 模块化单体 + 按需拆进程 | 避免微服务的运维成本，同时让计算密集、写入密集、AI 发版互不拖累 |
| 服务通信 | HTTP + 共享密钥，不用注册中心/消息总线 | 单机规模下注册中心是纯负担；密钥 fail-closed，边界清晰 |
| 一致性 | 本地消息表 + Outbox，不用分布式事务 | 设备下行必须可追踪、可重投；最终一致足够，且故障模式简单 |
| AI 边界 | 独立进程 + 工具白名单 + 人工确认 | 模型不碰业务库和高风险设备控制；AI 故障不阻断采集与派单主链路 |
| 安全默认值 | 空密钥拒绝、默认回环绑定、容器非 root | 现场部署最常见的错误是"为了调试先放开"，默认值必须是安全的那一侧 |

## 技术栈

| 层次 | 技术 |
|---|---|
| 后端 | Spring Boot 3.3.5、Java 17 编译 / JRE 21 运行、Maven 多模块、MyBatis-Plus、Sa-Token、Flyway、Micrometer |
| 设备接入 | Go 1.25、GoFrame v2、paho.mqtt、MQTT QoS1 + 持久会话 |
| 前端 | Vue 3.5、TypeScript 5.8、Vite 6、Element Plus、Pinia、OpenLayers 10、Cesium |
| AI | LangChain4j 1.22、Ollama `qwen2.5:7b`、OpenAI 兼容模型网关、pgvector HNSW + `pg_trgm` |
| 数据 | MySQL 8.4、Redis 7、PostGIS 16-3.4、pgvector PG16、MinIO |
| GIS | GeoServer 2.25、WMS / WMTS、OpenLayers / Cesium |
| 观测 | Prometheus、Grafana、OpenTelemetry Collector、Tempo |
| 交付 | Docker Compose、离线镜像 tar、SHA256 manifest、健康闸门与自动回滚 |

## 仓库结构

```text
.
├── mag-v2/
│   ├── backend/            # Spring Boot Maven 多模块（30 个模块）
│   ├── web/                # Vue 3 + TypeScript 前端
│   └── docs/               # 技术架构、微服务演进、API 清单
├── device-gateway/         # Go MQTT 设备网关
├── algo/ppigrf/            # IGRF 算法侧车
├── GoManege/               # 宿主管理面板（Go，Windows/Linux）
├── marketplace/            # 工具契约与市场条目
├── script/docker/          # Compose、env 模板、Dockerfile
├── scripts/                # 构建、部署、健康闸门、离线导出
├── sql/                    # 数据库初始化与迁移
├── docs/                   # 架构、交付、接口与领域文档
├── geoserver_data/         # GeoServer 数据目录（bind mount）
└── ...
```

## 快速开始

### 前置条件

| 依赖 | 版本 | 说明 |
|---|---|---|
| Docker Engine | 24+ | 含 Compose v2 插件 |
| JDK | 17+ | 仅构建后端需要；运行镜像使用 JRE 21 |
| Node.js | 18+（推荐 20） | 仅构建前端需要 |
| 内存 / 磁盘 | 建议 16 GB / 20 GB+ | GeoServer、MySQL、PostGIS 与多个 JVM 同机 |
| 端口 | 8092 / 8083 / 8000 / 18831 / 8081 / 5433 / 5434 等 | 冲突时改 `script/docker/.env` |

### 1. 克隆仓库

```bash
git clone https://github.com/rexfo9354-stack/GeoAgent.git
cd GeoAgent
```

### 2. 准备环境变量

```bash
# Linux / macOS
cp script/docker/.env.example script/docker/.env

# Windows PowerShell
Copy-Item script/docker/.env.example script/docker/.env
```

打开 `script/docker/.env`，替换所有 `CHANGE_ME_*`。Compose 对必填变量使用 `:?` 校验，缺失会直接拒绝启动；`.env` 已被 `.gitignore` 排除，请勿提交。

### 3. 构建后端

```bash
cd mag-v2/backend

# Linux / macOS
chmod +x mvnw
./mvnw -B -DskipTests package

# Windows PowerShell
.\mvnw.cmd -B -DskipTests package

cd ../..
```

> 该命令会构建全部模块（含 `mag-server`、各领域服务、Agent、知识服务、模型网关、MCP Server）。首次构建需要下载依赖，时间取决于网络。

### 4. 构建前端

```bash
cd mag-v2/web
npm ci
npm run build
cd ../..
```

### 5. 启动栈

```bash
docker compose \
  --env-file script/docker/.env \
  -f script/docker/docker-compose.mag-stack.yml \
  up -d --build
```

首次启动会初始化 MySQL、PostGIS、pgvector 并执行 Flyway 迁移。等待所有容器健康后继续。

### 6. 部署验证

```powershell
# Windows
powershell -File scripts/stack_health.ps1
```

```bash
# Linux / macOS
bash scripts/stack_health.sh
```

预期结果：

```text
PASS=37  FAIL=0  RESULT: ALL GREEN
```

### 7. 访问入口

| 入口 | 地址 |
|---|---|
| Web 管理台 | <http://127.0.0.1:8092> |
| 后端 API | <http://127.0.0.1:8083> |
| 设备网关 | <http://127.0.0.1:8000> |
| GeoServer | <http://127.0.0.1:8081/geoserver> |
| MQTT | `tcp://127.0.0.1:18831` |
| Agent / 知识 / 模型网关 | `8088` / `8089` / `8091` |
| Grafana（可选） | <http://127.0.0.1:3000> |

> 管理员账号由数据库初始化脚本创建。首次登录后请立即修改密码，并按 `.env.example` 的说明执行数据库账号初始化脚本。

### 一键脚本

Windows 下可使用封装脚本：

```powershell
# 起栈（自动检查 jar / 前端 dist）
powershell -File scripts/stack_up.ps1

# 版本化部署 + 健康闸门 + 失败自动回滚
powershell -File scripts/deploy_mag_stack.ps1

# 查看 / 回滚部署历史
powershell -File scripts/deploy_mag_stack.ps1 -List
powershell -File scripts/deploy_mag_stack.ps1 -Rollback
```

Linux 侧推荐先按上面的手动步骤构建，再执行 `bash scripts/stack_up.sh --no-build`；生产交付优先使用离线包，见下文。

### 离线交付

```powershell
# 在构建机导出：镜像 tar + DB dump + 卷快照 + SHA256 manifest
powershell -File scripts/export_bundle.ps1
```

目标机只需 Docker：

```bash
for t in images/*.tar; do docker load -i "$t"; done
cd mag-stack
bash scripts/stack_up.sh --no-build --skip-jar --skip-ui
bash scripts/stack_health.sh
```

更多细节见 [`DEPLOY_EXPORT_OPS.md`](DEPLOY_EXPORT_OPS.md) 与 [`DEPLOY_LINUX_OPS.md`](DEPLOY_LINUX_OPS.md)。

## 配置说明

| 变量 | 作用 | 默认 |
|---|---|---|
| `MAG_BIND_HOST` | 宿主端口绑定地址 | `127.0.0.1` |
| `MAG_FRONT_PORT` | Web 入口端口 | `8092` |
| `MAG_SERVER_PORT` | 后端 API 端口 | `8083` |
| `MAG_GW_INGEST_KEY` | 网关 → 平台回传密钥 | 必填 |
| `MAG_GW_DISPATCH_KEY` | 平台 → 网关派单密钥 | 必填 |
| `MAG_MISSION_INTERNAL_KEY` | 任务服务内部派单密钥 | 必填 |
| `MAG_AGENT_MODE` | Agent 编排模式：`local` / `platform` | `platform` |
| `MAG_AGENT_AI_ENABLED` | 是否启用本地 LLM 编排 | `false` |
| `MAG_KNOWLEDGE_KEY` | 知识服务间密钥 | 必填 |
| `MAG_MODEL_KEY` | 模型网关服务间密钥 | 必填 |
| `MAG_DB_PASSWORD` / `MAG_REDIS_PASSWORD` | 数据库与缓存口令 | 必填 |
| `MAG_POSTGIS_PASSWORD` / `MAG_GEOSERVER_PASSWORD` | 空间库与 GeoServer 口令 | 必填 |

完整变量、密钥轮换与故障处置见 [`docs/architecture/04-DEPLOYMENT-ARCHITECTURE.md`](docs/architecture/04-DEPLOYMENT-ARCHITECTURE.md) 和 `.env.example` 注释。

## AI 能力域

```text
前端 / API ──► mag-agent-service ──► mag-model-gateway ──► Ollama / 外部 OpenAI 兼容服务
                    │
                    ├──► mag-knowledge-service ──► pgvector（租户过滤检索）
                    └──► mag-server /mag/agent/tools/**（授权工具面）
```

- **双模式编排**：`local` 使用 LangChain4j 在 Agent 进程内编排；`platform` 转发到平台侧。
- **知识检索**：dense / sparse / hybrid 三种模式，hybrid 使用 RRF 融合；SQL 层强制 `tenant_id`，文档权限在检索前过滤。
- **工具治理**：工具白名单、返回值按不可信数据处理、副作用工具不暴露给模型；任务派发保留人工确认。
- **模型治理**：模型网关统一密钥、限流、用量计量；供应商密钥不出服务端。
- **边界**：AI 只做运维与检索助手，不替代磁异常提取、网格化参数等确定性计算。

## 质量与验收

- **健康闸门**：37 项部署检查是"部署成功"的唯一判据，覆盖容器、端口、数据库、MQTT、GeoServer、前端与关键 API。
- **黄金对拍**：35 项业务不变量做结构级对拍，防止重构导致隐性漂移。
- **接口清单**：Controller 端点自动盘点，CI 校验 `api_inventory.json` 与文档一致。
- **CI**：后端 `mvn -B test`、前端 `vue-tsc + vitest + build`、Go 服务构建与检查。
- **回滚**：部署脚本带健康闸门，失败自动回滚到上一稳定版本；离线包带 SHA256 manifest。

> 以上数字来自仓库内脚本与交付文档；复跑结果以目标机器为准。

## 已知边界

- 单机交付，**不是集群高可用**；共享 MySQL 主库，无服务发现。
- Kafka / TDengine 默认未启用（单机规模不需要，刻意关闭）。
- 领域数据库账号的运行时隔离仍有遗留项。
- 知识检索评测目前以 top1 命中率与冒烟用例为主，尚未接入 RAGAS 类 LLM-as-judge。
- MCP 目前以 Client 为主，量化推理未纳入。
- 本地 Embedding 使用 7B 模型，检索质量受模型规模限制。

## 文档索引

| 文档 | 内容 |
|---|---|
| [`docs/architecture/01-SYSTEM-ARCHITECTURE.md`](docs/architecture/01-SYSTEM-ARCHITECTURE.md) | 系统架构、服务清单、数据流、AI 受控链路 |
| [`docs/architecture/02-DOMAIN-DESIGN.md`](docs/architecture/02-DOMAIN-DESIGN.md) | 领域边界、聚合根、数据所有权、Outbox |
| [`docs/architecture/03-INTERFACE-CONTRACT.md`](docs/architecture/03-INTERFACE-CONTRACT.md) | HTTP / MQTT / 事件 / 工具契约 |
| [`docs/architecture/04-DEPLOYMENT-ARCHITECTURE.md`](docs/architecture/04-DEPLOYMENT-ARCHITECTURE.md) | Compose、端口、卷、环境变量、监控 |
| [`docs/architecture/05-STORAGE-SPEC.md`](docs/architecture/05-STORAGE-SPEC.md) | MinIO 桶、键、权限与生命周期 |
| [`ARCHITECTURE.md`](ARCHITECTURE.md) | 运行时拓扑速查 |
| [`DEPLOY_EXPORT_OPS.md`](DEPLOY_EXPORT_OPS.md) | Windows 一键部署 / 导出 |
| [`DEPLOY_LINUX_OPS.md`](DEPLOY_LINUX_OPS.md) | Linux 部署、离线包与 CD |
| [`docs/磁测报文约定_v1.md`](docs/磁测报文约定_v1.md) | 磁测报文、质量码、时间对齐 |
| [`mag-v2/docs/TECH_ARCHITECTURE.md`](mag-v2/docs/TECH_ARCHITECTURE.md) | 后端技术架构详版 |

## License

本项目为内部交付项目，仓库未附带开源许可证。未经授权，请勿分发或用于商业用途；如需授权请联系维护者。
