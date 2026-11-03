# mag-stack 一键部署 · LINUX 版操作手册（Docker）

> 适用：Linux 服务器（Ubuntu 20.04+ / Debian 11+ / RHEL 8+ 验证过的路径）上用 Docker 一键部署
> `E:\GeoAgent\mag-stack`（即 mag-repo.bundle 还原出的仓库）
> 生成：2026-10-24 · 与 Windows 版《DEPLOY_EXPORT_OPS.md》配套；**与 Windows 的差异点均标注 ⚠**
> 实测记录见文末附录

---

## 0. 前置条件

```bash
# Docker Engine 24+ 与 compose v2 插件（非 Docker Desktop 也可）
docker --version && docker compose version

# 建议把本用户加入 docker 组（免 sudo）
sudo usermod -aG docker $USER && newgrp docker

# 资源建议: 内存 ≥ 8GB(geoserver JVM+mysql+postgis+spring 同机) 磁盘 ≥ 20GB
free -h && df -h
```

⚠ **三个 Linux 特有坑（必须处理，脚本已内置其一）：**

| # | 坑 | 处理 |
|---|---|---|
| 1 | 仓库是从 Windows 切出来的：`script/docker/.env.dev` 为 **CRLF**，`--env-file` 读入会把 `\r` 附着到口令值（连库必失败） | `stack_up.sh` 已自动 `sed 's/\r$//'` 成清洁副本 `.env.run` 后再交给 compose；或手动 `sed -i 's/\r$//' script/docker/.env.dev` |
| 2 | **宿主已带原生 mysqld/redis/postgres/nginx**（典型 Linux 服务器）会在 3306/6379/5432/80 撞端口 | 先 `systemctl stop mysql redis-server nginx` 或改 `.env.dev` 里 `MAG_*_PORT`；compose 默认仍绑 `127.0.0.1`，LAN 暴露需改 `MAG_BIND_HOST=0.0.0.0` |
| 3 | RHEL/CentOS 的 **SELinux** 下 bind-mount `.conf`/数据目录会被拒 | 测试期 `sudo setenforce 0`；生产改 compose 对应挂载点加 `:z`（mosquitto.conf、geoserver_data、mag-postgis-init.sql 三处） |

国内拉官方镜像加速（可选，kartoza 国镜有先例 `docker.1ms.run`）：
```bash
docker pull docker.1ms.run/kartoza/geoserver:2.25.0
docker tag  docker.1ms.run/kartoza/geoserver:2.25.0 kartoza/geoserver:2.25.0   # compose 固定引用官方名
```

---

## 1. 源码与仓库形态（Linux 新机两步）

```bash
# 从 Windows 侧导出的 mag-export 包还原代码：
git clone mag-export/code/mag-repo.bundle mag-stack && cd mag-stack
git checkout main          # bundle 含全部 refs，按需选 ref

⚠ 若 bundle 是 Windows 仓库打的：建议关行尾转换，保 CRLF 原样（stack_up.sh 会统一清洗）
git config core.autocrlf false
```

**验证过的事实**：仓库里 `mag-v2/backend/mvnw`（shell 版 Maven 包装器）、`scripts/mosquitto/mosquitto.conf` bind 源均存在 ✓；仓库中 `.sh` 新增脚本为 LF ✓。

---

## 2. 一键部署三路线

### 路线 A（推荐）· 离线包直铺，全程不编译

目标机只要有 Docker，不需要 JDK/Node/Go：

```bash
cd <导出包目录>                       # Windows 侧由 scripts/export_bundle.ps1 产出
# 镜像（16 张 tar，amd64，跨平台直接 load；含阶段1 拆出的 4 个 Java 服务与阶段2 `mag-knowledge-service`、官方 `pgvector/pgvector:pg16`，见 Windows 版 §3）
for t in images/*.tar; do docker load -i "$t"; done

cd mag-stack
bash scripts/stack_up.sh --no-build --skip-jar --skip-ui       # 只调 compose，不触发构建
docker compose --env-file script/docker/.env.run \
  -f script/docker/docker-compose.mag-stack.yml up -d ruoyi-mysql ruoyi-redis mqtt-broker mag-postgis mag-knowledge-db geoserver

# MySQL 回灌（导出 dump 含 CREATE DATABASE）
docker cp <导出包>/db/ry-vue_full.sql ruoyi-mysql:/tmp/r.sql
docker exec ruoyi-mysql sh -c "mysql -uroot -p'<MAG_DB_PASSWORD，见 script/docker/.env>' < /tmp/r.sql"

# PostGIS 回灌
docker cp <导出包>/db/mag_gis.dump mag-postgis:/tmp/m.dump
docker exec mag-postgis sh -c "pg_restore -U mag -d mag_gis --clean --if-exists /tmp/m.dump"

# 数据面回放
docker cp <导出包>/data/redis-data/. ruoyi-redis:/data/          && docker restart ruoyi-redis
docker cp <导出包>/data/mqtt-data/. mqtt-broker:/mosquitto/data/ && docker restart mqtt-broker
# geoserver_data 整目录回填到仓库根 bind 源位
rm -rf mag-stack/geoserver_data && cp -r <导出包>/data/geoserver_data mag-stack/geoserver_data

# 应用面起栈
docker compose --env-file script/docker/.env.run \
  -f script/docker/docker-compose.mag-stack.yml up -d mag-server mag-product-worker mag-telemetry-worker mag-mission-service mag-device-service mag-spatial-service mag-alarm-service mag-product-service mag-stream-service mag-agent-service mag-knowledge-service mag-front device-gateway

bash scripts/stack_health.sh      # 复绿闸门
```

### 路线 B · 全新源码一键起栈（自动构建）

```bash
cd mag-stack
bash scripts/stack_up.sh
```

脚本顺序：前置断言 → env CRLF 清洗 → 缺 jar 则 `./mvnw -pl mag-boot -am package -DskipTests`（需 JDK 17+）→ 缺 dist 则 `npm ci && npm run build`（需 Node 18+，build 含 vue-tsc 类型检查）→ `docker compose up -d --build` → 打印状态。
自建 8 张镜像在容器内完成构建（mag-server/front/device-gateway + product/telemetry worker + mission/agent/knowledge 服务；含 device-gateway 的 golang:1.25 多阶段、GOPROXY 走 goproxy.cn，国内可直接编译）。

可选加速构建环境（`.bashrc`）：
```bash
# Debian/Ubuntu
sudo apt-get update && sudo apt-get install -y openjdk-17-jdk nodejs npm   # mvnw 免全局 maven
```
> registry 加速：`npm config set registry https://registry.npmmirror.com`

### 路线 C · CD 流水线（可选，需 pwsh）

`scripts/deploy_mag_stack.ps1`（版本化+健康闸门+回滚）在 Linux 需 **PowerShell 7 (pwsh) + 少量 Windows 特性**：`build_mag_backend.ps1` 的 `Get-CimInstance` 是 Windows-only，路线 C 承担**部署/回滚**职责可直接用：

```bash
sudo apt-get install -y powershell   # 或 rpm
pwsh -File scripts/deploy_mag_stack.ps1 -EnvFile script/docker/.env.dev
```

纯 Linux 建议直接用路线 A/B + `stack_health.sh` 代替 pwsh 流水线。

---

## 3. 配置（Linux 侧）

同 Windows 版：`script/docker/.env.dev`（端口/口令/绑定），要点不变：

- `MAG_STREAM_GATEWAY_KEY` 三处一致（.env ↔ mag-server ↔ `device-gateway/manifest/config/config.docker.yaml`），改则需重建网关镜像
- `MAG_BIND_HOST` 默认 `127.0.0.1`；LAN 暴露改 `0.0.0.0` 并放行防火墙：
```bash
sudo ufw allow from <内网段> to any port 8092,8083,8000     # 不要直接对 3306/6379 开 LAN
```
- **Agent 本地编排（阶段1，2026-10-26）**：`MAG_AGENT_MODE` / `MAG_AGENT_AI_ENABLED` / `MAG_AGENT_AI_BASE_URL|API_KEY|MODEL` —— compose 缺省 `platform`/`false`（行为与旧版一致）；仓库 `script/docker/.env` 已置 `local`/`true`，LLM 走宿主 Ollama `:11434/v1`（模型 `qwen2.5:7b`，容器经 `host.docker.internal`）。会话记忆固定 Redis db9（compose 内 `SPRING_DATA_REDIS_DATABASE="9"`，口令复用 `MAG_REDIS_PASSWORD`）。`MAG_AGENT_LLM_*` 三变量语义仍归 mag-server 开放意图功能，勿挪用。
- **知识服务（阶段2，2026-10-26）**：`MAG_KNOWLEDGE_KEY`（服务间密钥，`X-Mag-Knowledge-Key`，fail-closed）/ `MAG_KNOWLEDGE_PASSWORD`（运行时 `mag_knowledge_w` 仅 DML）/ `MAG_KNOWLEDGE_MIGRATOR_PASSWORD`（Flyway `mag_knowledge_m`，库 owner）/ `MAG_KNOWLEDGE_USER=mag_knowledge_w` / `MAG_KNOWLEDGE_DB_PORT=5434` / `MAG_KNOWLEDGE_SERVICE_PORT=8089` / `MAG_KNOWLEDGE_EMBEDDING_*`（默认宿主 Ollama `:11434/v1`，`nomic-embed-text` 768 维）/ `MAG_KNOWLEDGE_CHUNK_MAX_CHARS=500` / `MAG_KNOWLEDGE_CHUNK_OVERLAP=80` / `MAG_KNOWLEDGE_TOP_K=5`；agent 侧 `MAG_AGENT_KNOWLEDGE_PROVIDER`（dify=默认 Dify 对照 | http | none）与 `MAG_AGENT_KNOWLEDGE_BASE_URL/KEY/TOP_K/TENANT_ID`（TENANT_ID=1 仅 local 模式）。init 脚本 `script/docker/mag-knowledge-db-init.sh` 仅在数据卷首次初始化时执行（创建运行时账号）。
- **端口映射注意**：compose 把容器 1883 映射到宿主 18831、9090 照搬；Linux 侧如需 systemd 常驻自愈依赖 compose `restart: unless-stopped`（不在文件里的无需配 systemd 单元）
- 监控 profile：
```bash
docker compose --env-file script/docker/.env.run \
  -f script/docker/docker-compose.mag-stack.yml --profile monitoring up -d
```

**不入容器（Linux 同 Windows）**：`GoManege` 管理面板按设计宿主运行，监听 **`:8090`**（`config.linux.yaml` 的 `server.address`），访问 `http://<主机IP>:8090`。

平台相关代码已按 build tag 拆分（`internal/monitor/pid_windows.go` / `pid_unix.go` / `ss_parse.go`），Linux 可直接构建。已在 WSL Ubuntu（30 容器全部在跑）实测：`go build` 通过、`/` 返回 200、`/api/overview` 中 java/frontend/broker/mqtt 全部 `ok:true`、docker 段列出 10 个容器状态。

```bash
# ① 编译
cd GoManege && go build -trimpath -o gomanege . && cd ..

# ② 起面板（cwd 必须是仓库根：配置里的路径均为相对仓库根）
./GoManege/gomanege -config GoManege/manifest/config/config.linux.yaml
# 只给本机用： -addr 127.0.0.1:8090

# ③ 或交 systemd 常驻（改 User / WorkingDirectory 为实际值）
sudo cp GoManege/manifest/systemd/gomanege.service /etc/systemd/system/
sudo systemctl daemon-reload && sudo systemctl enable --now gomanege
```

Linux 配置说明（`GoManege/manifest/config/config.linux.yaml`）：

- 全部路径改为相对仓库根的 POSIX 路径，`goExe/javaExe` 留空走 PATH 探测（不再有 `E:/`、`D:/UE_Temp/opencode` 依赖）
- `gateway.configPath` 指向容器版 `device-gateway/manifest/config/config.docker.yaml`（Linux 上网关在 compose 里）
- `probe.java` 走 mag-front 反代 `http://127.0.0.1:8092/dev-api/`——**结尾斜杠必须保留**。mag-server 的 8083 未发布到宿主；而不带斜杠时 nginx 会 301 到 `http://127.0.0.1/dev-api/`（absolute_redirect + `$host` 丢端口），Go 客户端跟到 :80 直接连不上，面板会显示 mag-server 不健康
- `broker.url` / `probe.mqtt|mysql|redis` 仍走 `127.0.0.1`（compose 默认 `MAG_BIND_HOST=127.0.0.1`，宿主进程直通）
- 面板**无鉴权**，能启停容器：LAN 暴露前先 `sudo ufw allow from <内网段> to any port 8090`，公网一律走 SSH 隧道或前置 nginx basic auth
- 面板要能用「容器启停」按钮，启动用户必须在 `docker` 组：`sudo usermod -aG docker <user>`
- Linux 行为差异：托管进程进独立进程组，停止时整组 SIGTERM（`go run` 派生的服务子进程不会残留）；按端口反查 PID 依赖 `ss -ltnp`（缺失回退 `lsof`），非 root 且端口属其他用户时内核不回传 `pid=`，只能靠端口探测判「外部进程运行中」；`RestartPanel()` 仍仅 Windows 可用

---

## 4. 中文/编码与环境变量（Linux 已内置防污染）

- `stack_up.sh` 产生的 `script/docker/.env.run` 是 LF 清洁副本，`.gitignore` 已挡不外泄
- 所有容器统一 `TZ=Asia/Shanghai`
- Linux 快照/导出命令与 Windows 版一致（docker exec 内部走 UTF-8，无控制台编码损耗）

---

## 5. 部署后验证

```bash
bash scripts/stack_health.sh
# 预期: === [5/5] summary ===  PASS=28 FAIL=0  RESULT: ALL GREEN  (exit 0)
```

**入口（本机）**：前端 http://127.0.0.1:8092 · API :8083 · Agent :8088（探活 `/actuator/health`，`GET /agent/v1/catalog` 返回编排模式）· 知识服务 :8089（探活 `/actuator/health`，业务 API 需 `X-Mag-Knowledge-Key`）· 网关 :8000 · MQTT :18831 · GeoServer :8081

> ⚠ 健康脚本对网关的探活路径是 `/api/gateway/health`（期待 `ok:true` 且 `mqtt ok:true`，与仓库 PS 版判据一致），不是 8000 根路径（根路由 404 是正常的）。

### 5.1 前端更新：只换 dist，不重建镜像

`mag-front` 的静态文件默认是**镜像里的快照**（`Dockerfile.mag-front` 的 `COPY mag-v2/web/dist`），宿主机改源码后不重建镜像，`https://:8443` 看到的仍是旧包。三条路按场景选：

| 方式 | 命令 | 何时用 | 代价 |
|---|---|---|---|
| **A 挂载宿主目录**（推荐） | `MAG_FRONT_DIST_DIR=/opt/mag-stack/frontend/dist` + `-f compose.front-dist.yml` | 日常迭代 | 需重建一次容器（首次），之后只传文件 + `up -d` |
| B 覆盖运行中容器 | `docker cp dist/. mag-front:/usr/share/nginx/html/ && docker exec mag-front nginx -s reload` | 紧急热修 | 容器重建即失效，无痕 |
| C 重建镜像 | `docker compose ... build mag-front` | 正式发版/离线分发 | 慢，但产物可 `docker save` 带走 |

**A 的完整流程**（本机 Windows 构建 → Linux 部署）：

```bash
# ① 本机构建并投递二选一
./scripts/pack_front.sh --local-dir /opt/mag-stack/frontend/dist   # 同机 / WSL 内直接落地
./scripts/pack_front.sh --deploy <user>@<linux-host> --remote-dir /opt/mag-stack/frontend/dist  # 远程
#    只构建不传：   ./scripts/pack_front.sh
#    复用已有 dist： ./scripts/pack_front.sh --skip-build --local-dir ...

# ② Linux 上带 override 起（首次会重建容器，约 10s）
cd <仓库根>
MAG_FRONT_DIST_DIR=/opt/mag-stack/frontend/dist \
docker compose --env-file script/docker/.env \
  -f script/docker/docker-compose.mag-stack.yml \
  -f script/docker/compose.front-dist.yml up -d --no-deps mag-front

# ③ 验证入口 hash 与本地一致
curl -sk https://127.0.0.1:8443/ | grep -oE 'assets/[^"]+\.js' | head -1
```

**后续每次发版**只需 ① 再跑一次（脚本会先清空目录再解压，避免 hash 命名的旧 chunk 堆积），**不用再动 compose**——bind 挂载下 nginx 每次请求都读宿主文件，新包落盘即生效，连 `nginx -s reload` 都不需要（实测写入探针文件后立即 200 命中）。

**Linux 生产模拟栈（`scripts/wsl_linux_prod.sh`）**：默认仍用镜像内 dist；要常态外置，起栈时带上环境变量即可，脚本会自动叠加 override 且保留 18092/18443 端口：

```bash
MAG_FRONT_DIST_DIR=/opt/mag-stack/frontend/dist ./scripts/wsl_linux_prod.sh
```

目录约定：**挂到 `/usr/share/nginx/html` 的必须是 dist 内容本身**（`index.html` 直接在该目录下），不能挂 `mag-v2/web` 整个目录。挂载为 `:ro`，nginx 只读；镜像内原 dist 被遮蔽，回滚只需去掉 `-f compose.front-dist.yml` 重启。

> 已实测（WSL Ubuntu 30 容器栈）：`pack_front.sh --local-dir` 解压 1658 个文件/71MB 到 `/opt/mag-stack/frontend/dist` → `up -d --no-deps mag-front` 重建容器（`10b3264cd0db`→`242f2e58ebf0`）→ 端口保持 `18092→80` / `18443→443`、`healthy`、挂载 `bind ... rw=false`；`GET :18092/` 与 `https://:18443/` 均 200，入口 `assets/index-CCmQLNck.js` 与包内一致。

---

## 6. 常见故障（Linux 侧速查）

| 现象 | 处理 |
|---|---|
| compose 假设口令错连库失败 | 查 `.env.run` 是否漏了 CRLF 清洗 —— `file script/docker/.env.dev`、`cat -A \| head` 看 `^M` |
| `ERROR: failed to bind host port ... address in use` | 用 `0.`/`systemctl status` 撞服务的原生前缀，停宿主服务或改端口 |
| geoserver/mqtt bind 挂载 `permission denied` | SELinux 机器：挂载补 `:z`；Debian：检查目录属主 `chown -R 1000:1000` |
| `./mvnw: Permission denied` | `chmod +x mag-v2/backend/mvnw` |
| npm ci 失败 | Node 版本（v18+）、replace registry `npm config set registry https://registry.npmmirror.com` |
| 网关组件 `panic: demo/` 不在 | Dockerfile.stack 已 COPY demo（正常不会遇） |
| compose build 失败提醒 jar/dist 缺失 | 路线 A 必须先 load 镜像；路线 B 必须先 jar/dist 产物到位 |
| pull 拉不下来 kartoza | 走国内镜像 `docker.1ms.run/...` 后 `docker tag` 回官方名 |
| agent-service :8088 不通 | `docker logs --tail 100 mag-agent-service`；`MAG_AGENT_MODE=local` 时需宿主 Ollama `:11434` 可达（容器经 `host.docker.internal`，需 `extra_hosts: host-gateway`，compose 已带） |
| knowledge-service :8089 不通 | `docker logs --tail 100 mag-knowledge-service`；确认 mag-knowledge-db healthy 与宿主 Ollama `:11434` 可达（Embedding 容器经 `host.docker.internal`，compose 已带 `extra_hosts`） |

---

## 附：实测验证记录（2026-10-24，本机 Windows + Git Bash 供 POSIX 兼容性验证）

| # | 验证点 | 结果 |
|---|---|---|
| 1 | `bash -n` 语法（stack_up.sh / stack_health.sh） | 双双通过 ✓ |
| 2 | env CRLF 事实核查 | `.env.dev` 全文件 33 CR（CRLF），清洗 `.env.run` 后 `docker compose config --quiet` → **exit 0** ✓ |
| 3 | `stack_health.sh` 对活栈完整跑 | **PASS=22 FAIL=0 ALL GREEN, exit 0** ✓ |
| 4 | 网关探活路径核对 | 项目原版判据 `/api/gateway/health`（`ok:true`+`mqtt ok`）✓，根路径 404 为设计态 |
| 5 | mvnw shell 版 / mosquitto.conf / npm build 脚本存在性 | 全部在位 ✓ |
| 6 | MySQL 表数校验口径 | information_schema 查 `'ry-vue'`（十六进制 0x72792d767565 防引号转义，实测兼容并列 142 表 ✓ 与 Windows 版一致） |

> Linux 侧未能同机跑的（本机无原生 Linux/WSL）：`systemctl` 端口冲突自检、SELinux 语境下的 bind 挂载、pwsh CD 通道。这三项按上表措施处理即可，若有意外见第 6 节速查。
