# mag-stack 一键部署 / 一键导出 操作手册

> 适用对象：`E:\GeoAgent\mag-stack`（Git 仓库主体）
> 生成日期：2026-10-24 · 所有命令均在当前机器（Docker Engine 29.6.1，Win11）实测通过
> 验证记录见文末【实测验证记录】

---

## 0. 前置条件（一次性检查）

| 项目 | 要求 | 自检命令 |
|---|---|---|
| Docker Desktop | 已启动，daemon 可达 | `docker info` |
| 仓库根 | 至 `E:\GeoAgent\mag-stack` | `git -C E:\GeoAgent\mag-stack rev-parse HEAD` |
| 端口空闲 | 3306/6379/18831/19001/5433/5434/8081/8083/8085/8086/8087/8088/8089/8092/8000/9090/9100（+可选 9091/3000） | `netstat -ano \| findstr :8083` 等 |
| 只构建场景需要 | JDK 17+ 与 Node（生产部署如用预构建镜像则**不需要**） | `java -version` / `node -v` |

> 端口冲突提示：**如果机器上已有别的 MySQL/Redis/PostgreSQL 服务**（本机就是这样——其他栈共用端口段），先停掉或改 `.env` 里 `MAG_*_PORT`。

---

## 1. 一键部署（Docker，三选一）

所有 Docker 化组件在一个 compose 文件里：
`script/docker/docker-compose.mag-stack.yml`

### 路线 A：完全一键（推荐，CI 已有产物或本地已构建过镜像）

```powershell
cd E:\GeoAgent\mag-stack
powershell -File scripts/deploy_mag_stack.ps1
```

- 自动带版本号部署 + `/actuator/health` 健康闸门（180 秒），失败自动回滚。
- 不触发现场构建（纪律：`--no-build`，杜绝"分身镜像"）。
- 部署历史：`script/docker/deploy_history.jsonl`；回滚：

```powershell
powershell -File scripts/deploy_mag_stack.ps1 -Rollback          # 回上一稳定版
powershell -File scripts/deploy_mag_stack.ps1 -List              # 查历史
```

### 路线 B：首次全量构建 + 起栈（新机器）

```powershell
cd E:\GeoAgent\mag-stack

# 1) 先停掉本机占 8083 的 java 进程（脚本会自动处理）
powershell -File scripts/build_mag_backend.ps1                   # mvnw 打后端 5 个 jar（mag-server + product/telemetry worker + mission/agent 服务，需 JDK 17+）

# 2) 前端产物（需 Node；dist 已存在则会跳过）
cd mag-v2\web; npm ci; npm run build; cd ..\..

# 3) 一键起栈（自建 8 张镜像在容器内构建，Go 不需要本机装）
powershell -File scripts/stack_up.ps1
```

`stack_up.ps1` 会检查 jar/dist 缺失并提示，然后执行 `docker compose up -d --build`（14 容器）。

### 路线 C：仅起存储面 / 调试单服务

```powershell
docker compose --env-file script/docker/.env.dev `
  -f script/docker/docker-compose.mag-stack.yml up -d ruoyi-mysql ruoyi-redis mqtt-broker mag-postgis geoserver
```

### 起监控面（可选，随时加）

```powershell
docker compose --env-file script/docker/.env.dev `
  -f script/docker/docker-compose.mag-stack.yml --profile monitoring up -d
# Prometheus 127.0.0.1:9091   Grafana:3000（admin / mag-admin-2026）
```

### 部署后验证（唯一判据）

```powershell
powershell -File scripts/stack_health.ps1
# 预期: === [6/6] summary ===  PASS=37  FAIL=0   RESULT: ALL GREEN
```

入口地址：

| 面板 | 地址 |
|---|---|
| 前端 mag-front | http://127.0.0.1:8092 |
| 后端 API mag-server | http://127.0.0.1:8083 |
| Agent 服务 mag-agent-service | http://127.0.0.1:8088（探活 `/actuator/health`；`GET /agent/v1/catalog` 返回编排模式） |
| 知识服务 mag-knowledge-service | http://127.0.0.1:8089（探活 `/actuator/health`；业务 API 需 `X-Mag-Knowledge-Key`） |
| 产品/遥测 Worker · 任务服务 | :8085 / :8086 / :8087（Spring Boot actuator） |
| 网关 HTTP device-gateway | http://127.0.0.1:8000 |
| 网关 gRPC / metrics | :9090 / :9100 |
| MQTT（宿主映射） | :18831（WS :19001） |
| GeoServer | http://127.0.0.1:8081 |
| GoManege 管理面板（**宿主运行**，非容器） | http://127.0.0.1:8090（手起 `GoManege\gomanege.exe`） |

---

## 2. 配置说明（改这里就够了）

唯一配置入口：`script/docker/.env.dev`（dev 单机基线）。切环境复制为 `.env.prod` 改值即可：

```powershell
Copy-Item script\docker\.env.dev script\docker\.env.prod
# 改端口/口令后:
powershell -File scripts/deploy_mag_stack.ps1 -EnvFile script/docker/.env.prod
```

**关键联动项（改了 .env 不够）：**

1. **`MAG_STREAM_GATEWAY_KEY`** —— 三处必须一致：
   `script/docker/.env.dev` ↔ compose 透传给 mag-server ↔ `device-gateway/manifest/config/config.docker.yaml` 的 `platform.gatewayKey`。
   改密钥须**重建 device-gateway 镜像**（`stack_up.ps1` 会触发）。
2. **`MAG_STREAM_INGEST_ALLOWED_IPS`** —— 已放行 Docker 桥常见网段（172.17–172.19/16）；**不要**写成 172.16/12 整段。
3. **`MAG_BIND_HOST`** —— 默认 `127.0.0.1`（只本机可达）；要 LAN 暴露才改 `0.0.0.0`。
4. **数据位置** —— mysql/redis/mqtt/postgis/日志进命名卷（随栈常驻）；GeoServer data_dir 是 bind-mount 到仓库根 `geoserver_data/`，可用 `MAG_HOST_ROOT` 改。
5. **PostGIS 初始化** —— `script/docker/mag-postgis-init.sql` 仅在**数据卷首次创建时**执行；已有卷不再重复生效。
6. **`MAG_AGENT_MODE` / `MAG_AGENT_AI_*`** —— `mag-agent-service` 编排模式与 LLM（阶段1 本地编排，2026-10-26）。仓库 `script/docker/.env` 默认 `MAG_AGENT_MODE=local`、`MAG_AGENT_AI_ENABLED=true`（LLM 走宿主 Ollama `:11434/v1`，模型 `qwen2.5:7b`）；compose 缺省值 `platform`/`false`（行为与旧版完全一致）。会话记忆固定 Redis db9（compose 内 `SPRING_DATA_REDIS_DATABASE="9"`，口令复用 `MAG_REDIS_PASSWORD`）。`MAG_AGENT_LLM_*` 三变量语义仍归 mag-server 开放意图功能，勿挪用。
7. **知识服务（阶段2，2026-10-26）** —— `MAG_KNOWLEDGE_*` / `MAG_AGENT_KNOWLEDGE_*`：服务间密钥 `MAG_KNOWLEDGE_KEY`（`X-Mag-Knowledge-Key`，mag-server / agent-service → knowledge-service，空值 fail-closed）；PG 双账号 `MAG_KNOWLEDGE_MIGRATOR_PASSWORD`（Flyway DDL，库 owner `mag_knowledge_m`）/ `MAG_KNOWLEDGE_PASSWORD`（运行时 DML，`MAG_KNOWLEDGE_USER=mag_knowledge_w`）；端口 `MAG_KNOWLEDGE_DB_PORT=5434` / `MAG_KNOWLEDGE_SERVICE_PORT=8089`；Embedding 走宿主 Ollama（`MAG_KNOWLEDGE_EMBEDDING_BASE_URL` 默认 `http://host.docker.internal:11434/v1`、`API_KEY`、`MODEL=nomic-embed-text`、`DIM=768`、`TIMEOUT`）；分块/检索参数 `MAG_KNOWLEDGE_CHUNK_MAX_CHARS=500` / `MAG_KNOWLEDGE_CHUNK_OVERLAP=80` / `MAG_KNOWLEDGE_TOP_K=5`；agent 侧 `MAG_AGENT_KNOWLEDGE_PROVIDER`（dify=默认 Dify 对照 | http=mag-knowledge-service | none）、`MAG_AGENT_KNOWLEDGE_BASE_URL` / `KEY` / `TOP_K` / `TENANT_ID=1`（仅 local 模式）。init 脚本 `script/docker/mag-knowledge-db-init.sh` 仅在**数据卷首次创建时**执行（创建运行时账号），已有卷不再重复生效。

**不入容器的两处：**
- `GoManege`（管理面板）按设计宿主运行——它要托管 device-gateway 进程启停与日志尾部，容器化拿不到宿主进程句柄；
- `script/docker/docker-compose.mag-infra.yml`（Kafka/TDengine/EMQX）为非默认启用件，**勿混用**。

---

## 3. 一键导出（离线交付包）

仓库已内置脚本：`scripts/export_bundle.ps1`（2026-10-24 新增，EXPORT_MANIFEST v1 同构格式）。

```powershell
cd E:\GeoAgent\mag-stack
powershell -File scripts/export_bundle.ps1                        # → E:\GeoAgent\mag-export（默认）
powershell -File scripts/export_bundle.ps1 -OutDir E:\<别的目录>   # 指定目录
powershell -File scripts/export_bundle.ps1 -SkipImages            # 镜像走 registry 通道时不重复导镜像
```

脚本自动做 7 件事（顺序）：

1. 前置断言（daemon 可达、四个存储容器 running）；
2. **在线刷快照**：redis `SAVE`（BGSAVE，不阻塞业务）→ mosquitto `SIGUSR1` flush；
3. `docker save` 16 张镜像（8 自建 + 8 官方，自动跳过本地没有的；阶段1 拆出的 `mag-product-worker` / `mag-telemetry-worker` / `mag-mission-service` / `mag-agent-service` 与阶段2 的 `mag-knowledge-service`、官方 `pgvector/pgvector:pg16` 均已纳入）；
4. mysqldump（容器内落盘再 `docker cp` 出——绕开 Pin 控制台编码损耗）：`db\ry-vue_full.sql`（`--databases` 含建库，结构与 flyway 历史全量）+ `db\mag_gis.dump`（pg_dump 自定义格式）；
5. 数据卷快照：`data\redis-data\dump.rdb`、`data\mqtt-data\mosquitto.db`、GeoServer `data_dir` 整目录拷出（排 logs）；
6. `git bundle create code\mag-repo.bundle --all`（全 refs）；
7. 写 `EXPORT_MANIFEST.json`（SHA256 + size + kind 逐工件登记）+ `RESTORE.md`。

> 已存在的 `E:\GeoAgent\mag-export`（2026-10-24 手工版）与此脚本产物同构；重跑脚本即刷新该目录。导出全程**不影响在跑的栈**。

产物结构（与手工版一致）：

```
<outdir>\
├── EXPORT_MANIFEST.json        # 每个工件的 sha256/size/kind
├── RESTORE.md                  # 还原六步
├── images\ *.tar               # 16 张镜像
├── db\  ry-vue_full.sql  + mag_gis.dump
├── data\ redis-data\ + mqtt-data\ + geoserver_data\
└── code\ mag-repo.bundle
```

---

## 4. 到新机器还原（六步）

目标机只要求 Docker daemon；**JDK/Node/Go 都不需要**（镜像即产物）。

```powershell
# ① 源码
git clone <outdir>\code\mag-repo.bundle E:\GeoAgent\mag-stack ; cd E:\GeoAgent\mag-stack

# ② 镜像 + 存储面
Get-ChildItem <outdir>\images\*.tar | ForEach-Object { docker load -i $_.FullName }
docker compose --env-file script/docker/.env.dev `
  -f script/docker/docker-compose.mag-stack.yml up -d ruoyi-mysql ruoyi-redis mqtt-broker mag-postgis mag-knowledge-db geoserver

# ③ MySQL 回灌（dump 含 CREATE DATABASE）
docker cp <outdir>\db\ry-vue_full.sql ruoyi-mysql:/tmp/r.sql
docker exec ruoyi-mysql sh -c "mysql -uroot -p'<MAG_DB_PASSWORD，见 script/docker/.env>' < /tmp/r.sql"

# ④ PostGIS 回灌
docker cp <outdir>\db\mag_gis.dump mag-postgis:/tmp/m.dump
docker exec mag-postgis sh -c "pg_restore -U mag -d mag_gis --clean --if-exists /tmp/m.dump"

# ⑤ 数据面回放（先停应用面，只留存储面，见 RESTORE.md）
#   geoserver_data → 仓库 bind 源（.env.dev MAG_HOST_ROOT 相对位）
docker cp <outdir>\data\redis-data\. ruoyi-redis:/data/  ;  docker restart ruoyi-redis
docker cp <outdir>\data\mqtt-data\. mqtt-broker:/mosquitto/data/  ;  docker restart mqtt-broker

# ⑥ 起应用面 + 复绿闸门
docker compose --env-file script/docker/.env.dev `
  -f script/docker/docker-compose.mag-stack.yml up -d mag-server mag-product-worker mag-telemetry-worker mag-mission-service mag-device-service mag-spatial-service mag-alarm-service mag-product-service mag-stream-service mag-agent-service mag-knowledge-service mag-front device-gateway
powershell -File scripts/stack_health.ps1        # 预期 PASS=37 FAIL=0 ALL GREEN
python mag-v2\backend\scripts\golden_diff.py --frozen-old  # 沉金基线比对（应急 35/35，可选）
```

口令面（未随包出，见 `.env.dev` / compose 默认值）：

| 组件 | 口令 |
|---|---|
| MySQL root | `<MAG_DB_PASSWORD，见 script/docker/.env>` |
| Redis | `<MAG_REDIS_PASSWORD，见 script/docker/.env>` |
| GeoServer admin | `MagGeos@2026` |
| Grafana admin | `mag-admin-2026` |
| PostGIS mag | 口令登录 `mag123456`（容器内 socket 免密） |
| pgvector mag_knowledge | `MAG_KNOWLEDGE_MIGRATOR_PASSWORD`（mag_knowledge_m）/ `MAG_KNOWLEDGE_PASSWORD`（mag_knowledge_w），见 `.env` |
| 网关回传密钥 | `MAG_STREAM_GATEWAY_KEY`（.env.dev） |

---

## 5. 故障速查

| 现象 | 动作 |
|---|---|
| `stack_up` 提示 jar 缺失 | 跑 `scripts/build_mag_backend.ps1`（或确认走 deploy 镜像通道） |
| health fail: `http:8083-health` | `docker logs --tail 100 mag-server`；看数据库是否 healthy |
| 端口占用 | 改 `.env.dev` 端口段或停宿主侧老服务 |
| 脚本报"字符串缺少终止符"/中文变乱码 | Windows PowerShell 5.1 按 GBK 解析**无 BOM 的 UTF-8 脚本**——给 `.ps1` 补 UTF-8 BOM（本仓库 `export_bundle.ps1` 已带 BOM；新增.ps1 时同样处理） |
| 部署失败自动回滚 | 看 `deploy_history.jsonl`，`-List` 核对版本 |
| GeoServer 图层缺失 | 确认 `geoserver_data/` bind 源与容器映射、`docker restart geoserver` |
| 密钥不匹配(设备超时) | 核对 `.env.dev` 与 `config.docker.yaml` gatewayKey，重建网关镜像 |
| agent-service :8088 不通 | `docker logs --tail 100 mag-agent-service`；`MAG_AGENT_MODE=local` 时需宿主 Ollama `:11434` 可达（容器经 `host.docker.internal`） |
| knowledge-service :8089 不通 | `docker logs --tail 100 mag-knowledge-service`；确认 mag-knowledge-db healthy 与宿主 Ollama `:11434` 可达（Embedding 容器经 `host.docker.internal`） |

---

## 附：实测验证记录（2026-10-24，本机）

| # | 验证点 | 命令/结果 |
|---|---|---|
| 1 | daemon | `docker info` → Engine 29.6.1 ✓ |
| 2 | compose 语法 | `docker compose -f ... --env-file .env.dev config --quiet` → exit 0 ✓ |
| 3 | 栈健康 | `scripts/stack_health.ps1` → **PASS=27 FAIL=0 ALL GREEN** ✓ |
| 4 | mysql 导出 | `docker exec ruoyi-mysql mysqldump --version` → 8.4.11 ✓ |
| 5 | postgis 导出 | `docker exec mag-postgis pg_dump -Fc -f /tmp/m.dump` → 34,039 B ✓ |
| 6 | redis 快照 | `redis-cli SAVE` → OK ✓ |
| 7 | mqtt flush | `kill -USR1 1` → mosquitto.db 刷新写入 ✓ |
| 8 | 镜像导出 | `docker save -o redis.tar redis:7-alpine` → 16 MB tar ✓ |
| 9 | git | 2.54.0 ✓ |
| 10 | **一键导出脚本全跑** | `scripts/export_bundle.ps1 -OutDir E:\GeoAgent\mag-export-verify` → **16 工件**，镜像 tar 与 v1 手工包尺寸逐一相同 ✓ |
| 11 | 导出可复现性 | `redis.tar` SHA256 = `020EB2AA…F69056A2A5`，与 2026-10-24 手工版 manifest **逐字节一致** ✓ |
| 12 | PostGIS 还原回灌校验 | `createdb mag_gis_check` + `pg_restore --clean --if-exists` → **6/6 表** = 生产 mag_gis ✓（校验库已删） |
| 13 | MySQL 还原回灌校验 | dump sed 改库名后导入临时库 → **142/142 表** = 生产 ry-vue（含 flyway 历史）✓（临时库已删） |

> ⚠ 脚本补丁记录：`export_bundle.ps1` 需带 **UTF-8 BOM**（PS 5.1 无 BOM 会把中文当 GBK 解析报错）；`$ErrorActionPreference` 须为 `Continue`（PS 5.1 在 `Stop` 下会把 redis-cli/mysqldump 走 stderr 的密码提示升格成中断错误）。当前仓库内脚本均已按此修好，可直接使用。

**导出产物位置**：`E:\GeoAgent\mag-export-verify`（本次验证产物，与手工版 `mag-export` 同构，可任选一个交付；确认无误后可删其一）。
