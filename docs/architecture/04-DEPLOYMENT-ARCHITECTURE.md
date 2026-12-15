# 部署架构（单机 Docker Compose）

> 版本：V1.1（2026-11-03）· 基线：`script/docker/docker-compose.mag-stack.yml`（`docker compose config` 校验通过）+ `docker ps` 实测
> 相关：`DEPLOY_EXPORT_OPS.md`（离线交付）、`DEPLOY_LINUX_OPS.md`（Linux 目标机）、`scripts/stack_health.*`（健康闸门）

---

## 1. 编排形态

| 项 | 现状 |
|---|---|
| Compose 文件 | 单一 `script/docker/docker-compose.mag-stack.yml`（约 1400 行，注释分区：基础设施 / 领域服务 / AI / 对象存储 / 监控追踪 / DevOps / 前端 / 网关） |
| 项目名 | `mag-stack`（网络 `mag-net`） |
| 网络 | 单 bridge `mag-net`；容器间用服务名互访（禁用 `localhost`） |
| Profiles | `devops`（gitea / runner / registry / registry-ui）；`monitoring` 相关服务当前**随主栈启动** |
| 非默认栈 | `docker-compose.mag-infra.yml`（Kafka / TDengine / EMQX）**不得与主栈混启**，网关 `kafka.enabled=false` |
| 前端外置 dist | `-f script/docker/compose.front-dist.yml` 可把宿主目录挂到 `/usr/share/nginx/html`，改前端免重建镜像 |

---

## 2. 服务与端口（实测）

| 服务 | 容器 | 宿主端口（默认绑 `127.0.0.1`） | 卷 / 挂载 |
|---|---|---|---|
| mag-front | mag-front | 8092→80、8443→443 | 镜像内 dist + 自签证书 |
| mag-server | mag-server | 8083 | `mag-server-logs`、`mag-server-uploads`、`./otel:/otel:ro` |
| mag-device-service | 同名 | 8093 | `mag-device-service-logs`、`./otel` |
| mag-mission-service | 同名 | 8087 | `mag-mission-service-logs`、`./otel` |
| mag-spatial-service | 同名 | 8094 | `mag-spatial-service-logs`、`./otel` |
| mag-alarm-service | 同名 | 8096 | `mag-alarm-service-logs`、`./otel` |
| mag-product-service | 同名 | 8097 | `mag-product-service-logs`、`./otel` |
| mag-stream-service | 同名 | 8098 | `mag-stream-service-logs`、`./otel` |
| mag-product-worker | 同名 | 8085 | `mag-product-worker-logs`、`./otel` |
| mag-telemetry-worker | 同名 | 8086 | `mag-telemetry-worker-logs`、`./otel` |
| mag-agent-service | 同名 | 8088 | `mag-agent-service-logs`、`./otel`、`../marketplace`（工具市场） |
| mag-mcp-server | 同名 | 8090 | `mag-mcp-server-logs`、`./otel` |
| mag-knowledge-service | 同名 | 8089 | `mag-knowledge-service-logs`、`./otel` |
| mag-model-gateway | 同名 | 8091 | `mag-model-gateway-logs`、`./otel` |
| mag-algo-ppigrf | 同名 | 8095（按需） | — |
| device-gateway | 同名 | 容器内 8000 / 9090(gRPC 遗留) / 9100(metrics) | 无持久卷 |
| mqtt-broker | 同名 | 18831→1883、19001→9001(WS) | `mqtt-data`、`mqtt-log`、`scripts/mosquitto/mosquitto.conf`(ro) |
| geoserver | 同名 | 8081→8080 | **宿主 bind `geoserver_data/`** |
| ruoyi-mysql | 同名 | 3306 | `mag-mysql-data` |
| ruoyi-redis | 同名 | 6379 | `mag-redis-data` |
| mag-postgis | 同名 | 5433 | `mag-postgis-data` + `mag-postgis-init.sql`(ro) |
| mag-knowledge-db | 同名 | 5434 | `mag-knowledge-db-data` + `mag-knowledge-db-init.sh`(ro) |
| **mag-minio** | mag-minio | **19000→9000、19002→9001** | **`mag-minio-data`** |
| **mag-minio-init** | mag-minio-init | —（一次性） | 无 |
| prometheus | mag-prometheus | 9091 | `mag-prometheus-data` + `monitoring/prometheus.yml`(ro) |
| grafana | mag-grafana | 3000 | `mag-grafana-data` + provisioning/dashboards(ro) |
| **otel-collector** | mag-otel-collector | **14317→4317（gRPC）、14318→4318（HTTP 联调）** | `monitoring/otel-collector.yaml`(ro) |
| **tempo** | mag-tempo | **13200→3200** | **`mag-tempo-data`** + `monitoring/tempo.yaml`(ro) |
| mag-n8n / mag-n8n-db | 同名 | 内部 | `mag-n8n-data`、`mag-n8n-db-data` |
| devops（profile） | gitea / runner / registry / registry-ui | 3300 / 2222 / 5000 / 5001 | `mag-gitea-data` 等 |

> 端口冲突提示：MinIO 控制台刻意用 **19002**（18831/19001 已被 MQTT 占用）；Tempo 用 **13200**、OTel gRPC 用 **14317**。

---

## 3. 环境变量

| 文件 | 用途 | 是否入库 |
|---|---|---|
| `script/docker/.env.example` | 模板（含 `CHANGE_ME_*`） | 是 |
| `script/docker/.env` | 本机运行值 | **否**（.gitignore） |
| `script/docker/.env.dev` | dev 基线 | 否 |
| `script/docker/.env.target-dind` | 异地演练位模板 | 是 |

必填（空则 compose 拒绝启动）：`MAG_DB_PASSWORD`、`MAG_REDIS_PASSWORD`、`MAG_POSTGIS_PASSWORD`、`MAG_GEOSERVER_PASSWORD`、`MAG_GRAFANA_PASSWORD`、`MAG_GW_INGEST_KEY`、`MAG_GW_DISPATCH_KEY`、`MAG_MISSION_INTERNAL_KEY`、`MAG_AGENT_TOOL_KEY`、**`MAG_MINIO_ROOT_PASSWORD`**、各域 `MAG_*_PASSWORD`。

新增（2026-11-03）：

```dotenv
# MinIO
MAG_MINIO_ROOT_USER=magminio
MAG_MINIO_ROOT_PASSWORD=<强口令>
# MAG_MINIO_PORT=19000
# MAG_MINIO_CONSOLE_PORT=19002

# Trace（默认关闭；见 §6）
MAG_OTEL_JAVA_OPTS=
MAG_ENV=single-host
# MAG_OTEL_GRPC_PORT=14317
# MAG_OTEL_HTTP_PORT=14318
# MAG_TEMPO_PORT=13200
```

---

## 4. 健康检查与闸门

| 层 | 手段 |
|---|---|
| 容器 | compose `healthcheck`：mysql `mysqladmin ping`、redis `redis-cli ping`、postgis/knowledge-db `pg_isready`、各 Java 服务 `bash -c 'echo > /dev/tcp/127.0.0.1/<port>'`、minio `mc ready local`、tempo `/ready` |
| 栈级 | `scripts/stack_health.ps1`（37 项）/ `stack_health.sh`（28 项）= 部署成功的唯一判据 |
| 业务 | `mag-v2/backend/scripts/golden_diff.py --frozen-old`（35 项业务不变量对拍） |
| 端到端 | 冒烟：登录 → 首屏 bootstrap → 设备列表 → 任务创建 → 遥测最近值 |

---

## 5. 监控与追踪

### 5.1 指标

Prometheus（:9091）抓取两个目标：mag-server `/actuator/prometheus`、gateway `:9100/metrics`；Grafana（:3000）provisioning 自动装配 4 块面板（mag-server 总览、gateway 总览、Outbox 可靠性、AI SLO）。

关键指标族：`mag_outbox_*`（积压/重复 commandId/死信）、`mag_agent_*`（调用耗时/失败/Token）、业务面 API 时延与错误率。collector 自身在 `:8889` 暴露 Prometheus 格式（可选接入）。

### 5.2 追踪（新增）

```
Java 服务（javaagent, OTLP gRPC）
        └→ mag-otel-collector:4317 ──batch──→ tempo:4317 ──→ 卷 mag-tempo-data
Go gateway（注入 traceparent）→ 平台 HTTP → MagTraceFilter(MDC)
Grafana → Explore → Tempo（uid=tempo）
```

| 开关 | 值 | 效果 |
|---|---|---|
| `MAG_OTEL_JAVA_OPTS` 空 | 默认 | 不加载 javaagent，行为与改造前完全一致 |
| `MAG_OTEL_JAVA_OPTS=-javaagent:/otel/opentelemetry-javaagent.jar` | 启用 | 13 个 Java 服务全部上报 |

启用步骤：把 `opentelemetry-javaagent.jar`（v2.9.0）放入 `script/docker/otel/`（见该目录 README，含离线方案）→ `.env` 设 `MAG_OTEL_JAVA_OPTS` → `docker compose up -d`（重建容器，不需重打镜像）。

已验证：`mag-mission-service` 启用后 `healthy`，Tempo `/api/search?tags=service.name=mag-mission-service` 返回 `mag_mission` 根 span 与 SQL 子 span；collector 已注入 `deployment.environment=single-host`、`service.namespace=mag-platform`。

---

## 6. 对象存储（新增）

`mag-minio` + `mag-minio-init`：后者 `restart: no`，跑完即 `Exited(0)`；建 4 个私有桶并给 `mag-products` 加 `tmp/` 365 天过期规则。

```bash
docker compose -f script/docker/docker-compose.mag-stack.yml up -d mag-minio mag-minio-init
docker logs mag-minio-init          # 期望：[minio-init] buckets ready: mag-raw mag-products mag-documents mag-attachments
curl -s -o /dev/null -w "%{http_code}\n" http://127.0.0.1:19000/minio/health/live   # 200
```

规范（桶/键/元数据/权限）见 `05-STORAGE-SPEC.md`。

---

## 7. 离线交付与恢复

| 环节 | 脚本 | 说明 |
|---|---|---|
| 构建后端 | `scripts/build_mag_backend.ps1` | `mvnw` 打包 12 个 jar |
| 起栈 | `scripts/stack_up.ps1` / `.sh` | 检查 jar/dist → `compose up -d --build` |
| 导出 | `scripts/export_bundle.ps1` | 镜像 tar + DB dump + 卷快照 + `geoserver_data/` + git bundle + `EXPORT_MANIFEST.json`(SHA256) |
| 部署 | `scripts/deploy_mag_stack.ps1` | 版本化、健康闸门 180s、失败自动回滚、多目标（tcp/ssh/context）、registry 通道 |
| 恢复演练 | `scripts/drill_restore_sidecar.ps1` | 异机恢复演练 |

> **新增镜像必须入包**：`minio/minio`、`minio/mc`、`otel/opentelemetry-collector-contrib`、`grafana/tempo`、`grafana/grafana`。`export_bundle.ps1` 的镜像清单需同步追加（当前 16 个 → 需扩展到 20 个）。

---

## 8. 已知环境问题（实测）

| 问题 | 现象 | 处置 |
|---|---|---|
| MinIO 镜像拉取被镜像源拦截 | `docker.m.daocloud.io` 对 `minio/*` 返回 403 | 已用 `swr.cn-north-4.myhuaweicloud.com/ddn-k8s/docker.io/minio/...` 拉取并 `docker tag` 为 `minio/minio:RELEASE.2024-09-13T20-26-02Z` / `minio/mc:RELEASE.2024-09-16T17-43-14Z`；离线交付以 tar 形式分发 |
| OTel javaagent 下载慢 | GitHub 直连 180s 仅 200KB | 改走 `maven.aliyun.com` 的 `io/opentelemetry/javaagent/opentelemetry-javaagent/2.9.0` |
| `.env.dev` 缺 `MAG_N8N_DB_PASSWORD` | 用该文件 `compose config` 报必填缺失 | 非本次改动引入；使用前补齐 |
| 宿主 8000 端口返回 502 | gateway 容器内 8000 正常，宿主 8000 被其他进程占用 | gateway 不对宿主暴露业务口，前端经 `/ws/` 反代，无需处理 |
| Compose 单文件过大 | 1400 行 | 待办：拆 `compose-infra/app/ai/gis/obs`，当前靠注释分区 |

---

## 9. 变更后的重启范围

| 改动 | 需要重建 | 不需重建 |
|---|---|---|
| compose 增服务 / 改 env | 相关服务 `up -d` | 其他服务 |
| 前端 dist | `mag-front`（或挂载外置 dist 则不重建） | 后端 |
| Java 代码 | 对应服务镜像 | 其他 |
| gateway 代码 | `device-gateway` 镜像 | Java 服务 |
| OTel javaagent 开关 | 13 个 Java 服务容器 | 镜像、数据 |
