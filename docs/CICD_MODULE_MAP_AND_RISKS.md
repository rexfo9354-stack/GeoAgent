# mag-stack CI/CD：模块关系 · 提交关系 · 风险对账

> 核对时间：2026-10-31 17:20（GMT+8）
> 核对方式：全部结论来自实测，不采信面板显示值与历史印象。数据源 = `docker ps` / `docker images` / `docker compose config` / `git` / Gitea REST API / `deploy_history.jsonl` / 源码行号。
> 可复现命令见 §4。

---

## 0. 一页结论

**一句话**：CI 四段闸门已全绿（run#28，`4e04162`，端到端 244s），部署指针、镜像标签、运行容器三者一致；但 **CD 的实际覆盖面是 30 个容器里的 1 个**，这是当前最大的结构性缺口，且今天已经真实发生过两次（device-gateway、GoManege 修复没进运行态）。

| 指标 | 实测值 | 含义 |
|---|---|---|
| compose 定义服务 | 30（26 默认 + 4 `devops` profile） | 全部处于运行状态 |
| CD 部署目标 | **1**（`mag-server`） | 覆盖率 3.3% |
| 最新 run | #28 / `4e04162` / main push | backend 25s、frontend 50s、go 19s、deploy 146s |
| 落后最久的镜像 | `mag-mcp-server:local` 3 天前、`mag-agent-service` 43h、`mag-knowledge-service`/`mag-model-gateway` 45h | 代码在 main，运行态停在几天前 |
| CI 失败时段 | 全部集中在今天 12:04–16:18 | 16:20 之后 6 个 job 零失败 |
| 风险条目 | 9 条（高 2 / 中 5 / 低 2） | 上一轮的"高 3 条"已核减为 2 条（R3 降级） |

**三个动作，按性价比排序**：① main 加分支保护（纯后台配置，零代码）→ ② CD 扩容到全部构建产物（改 deploy 脚本目标集合）→ ③ 把 runner 的关键配置从"宿主固定副本"收敛为单一来源。

---

## 1. 模块关系

### 1.1 三个平面

这个仓库不是"一个应用"，而是**三套代码 → 一批镜像 → 一个单机栈**。理解 CI/CD 必须先分清平面，因为 CD 只在一个平面上工作。

```
【代码平面】                     【构建平面】                      【运行平面】
mag-v2/backend (30 Maven 模块) ─► mag-server.jar ──────────────► mag-server:8083  ┐
   ├─ mag-boot (1)                + 12 个 service/worker jar ─► 12 个服务容器     ├ 全在 mag-net 内网
   └─ 12 个可启动服务模块          (单 reactor 统一构建)          :8085-8098       ┘ 唯一入口 mag-front
mag-v2/web (Vue3+vite5) ────────► dist/ ──────────────────────► mag-front:80 ──► 宿主 :8092
device-gateway (Go+GoFrame) ────► 静态二进制 ──────────────────► device-gateway:8000
GoManege (Go, 宿主进程) ────────► gomanege.exe ───────────────► 宿主进程 :8090（不入容器）
algo/ppigrf (Python) ───────────► 镜像 ───────────────────────► mag-algo-ppigrf:8095
geoserver_data/ (配置) ─────────► bind 挂载 ──────────────────► geoserver:8080
```

### 1.2 全量映射表

`CI 闸门` 列的写法：`job 名 : 该 job 实际执行的命令`。空白表示无任何 CI 覆盖。

| 代码位置 | 技术栈 | 构建产物 | 运行时容器 | 容器端口 | CI 闸门 |
|---|---|---|---|---|---|
| `mag-v2/backend/mag-boot` | Java 21 / Spring Boot（RuoYi-Vue 魔改） | `mag-server.jar` → JRE21 镜像 | `mag-server` | 8083 | `backend: mvn -B test` + inventory + golden drift |
| `mag-v2/backend/mag-device-service` | 同上 | jar | `mag-device-service` | 8093 | 同上（Maven reactor 覆盖） |
| `mag-v2/backend/mag-mission-service` | 同上 | jar | `mag-mission-service` | 8087 | 同上 |
| `mag-v2/backend/mag-spatial-service` | 同上（+PostGIS/GeoServer 同步） | jar | `mag-spatial-service` | 8094 | 同上 |
| `mag-v2/backend/mag-stream-service` | 同上（遥测 ingest） | jar | `mag-stream-service` | 8098 | 同上 |
| `mag-v2/backend/mag-product-service` | 同上 | jar | `mag-product-service` | 8097 | 同上 |
| `mag-v2/backend/mag-alarm-service` | 同上 | jar | `mag-alarm-service` | 8096 | 同上 |
| `mag-v2/backend/mag-agent-service` | 同上（LangChain4j 本地编排） | jar | `mag-agent-service` | 8088 | 同上 |
| `mag-v2/backend/mag-knowledge-service` | 同上（Flyway + pgvector） | jar | `mag-knowledge-service` | 8089 | 同上 |
| `mag-v2/backend/mag-model-gateway` | 同上 | jar | `mag-model-gateway` | 8091 | 同上 |
| `mag-v2/backend/mag-mcp-server` | 同上 | jar | `mag-mcp-server` | 8090（容器内） | 同上 |
| `mag-v2/backend/mag-product-worker` | 同上 | jar | `mag-product-worker` | 8085 | 同上 |
| `mag-v2/backend/mag-telemetry-worker` | 同上 | jar | `mag-telemetry-worker` | 8086 | 同上 |
| `mag-v2/backend/mag-common` `mag-infra` `mag-security` `mag-module-*` | 库模块（17 个：3 个基础件 + 14 个 `mag-module-*`） | jar（被依赖，不单独启动） | —（被上面引用） | — | `backend` |
| `mag-v2/web` | Vue 3.5 + element-plus + OpenLayers 10 + pinia + vite5 | `dist/` → nginx 镜像 | `mag-front` | 80 → 宿主 **8092** | `frontend: npm ci + vue-tsc + vitest + build` |
| `device-gateway` | Go + GoFrame v2 | 静态二进制 → alpine:3.20 | `device-gateway` | 8000 / 9090(gRPC) / 9100 | `go: build + vet + test ./...` |
| `GoManege` | Go（paho/ws/yaml）+ `//go:embed static` | `gomanege.exe`（**宿主直跑**） | 无容器 | 宿主 **:8090** | `go: GOOS=windows build + vet + test(cfg/logx/mqttwatch)` |
| `algo/ppigrf` | Python | 镜像 | `mag-algo-ppigrf` | 8095 | **无** |
| `geoserver_data/` | GeoServer data_dir（bind） | — | `geoserver` | 8080 | **无** |
| `sql/` | 41 个 SQL + 初始化脚本 | — | `mag-postgis` / `mag-knowledge-db` 首建库 | — | **无** |
| `script/docker/` | compose + Dockerfile + .env | — | 全部 | — | 被 deploy job 间接调用 |
| `scripts/` | 57 ps1 + 25 py（部署/健康/备份） | — | — | — | 被 deploy job 调用（`deploy_mag_stack.ps1`） |
| `cicd-monitor-dashboard/` | 单文件 HTML 面板 | — | 不部署（GoManege 的前身/对照物） | — | **无** |
| `marketplace/` | JSON 描述（21 个） | — | 不部署 | — | **无** |

### 1.3 运行时拓扑（30 个容器，实测）

```
宿主 (Windows) 外部入口
  ├─ :8092  mag-front            （唯一业务正门，容器 80）
  ├─ :8090  gomanege.exe         （宿主进程，非容器；读账本 + 调 Gitea API）
  ├─ :3300  mag-gitea            （容器 3000；git push / Actions UI / REST API）
  ├─ :5000  mag-registry  :5001 mag-registry-ui
  ├─ :18831 mqtt-broker          （容器 1883；设备接入）
  └─ :3000  grafana  :5678 mag-n8n

mag-net（bridge）内，其余 24 个容器不向宿主发布端口

  【入口层】
    mag-front:80  ── nginx：/api→mag-server，/ws→device-gateway

  【平台层】 mag-server:8083（身份 / RuoYi / Outbox）
    ├─ mag-device-service:8093      ├─ mag-alarm-service:8096
    ├─ mag-mission-service:8087     ├─ mag-agent-service:8088
    ├─ mag-spatial-service:8094     ├─ mag-knowledge-service:8089
    ├─ mag-stream-service:8098      ├─ mag-model-gateway:8091
    ├─ mag-product-service:8097     └─ mag-mcp-server:8090（注意与宿主面板同号）
    └─ 异步：mag-telemetry-worker:8086   mag-product-worker:8085

  【接入层】 device-gateway:8000 ──► mqtt-broker:1883
                                 └─► mag-stream-service  /mag/stream/ingest

  【算法】  mag-algo-ppigrf:8095              【自动化】 mag-n8n:5678
  【存储】  ruoyi-mysql:3306  ruoyi-redis:6379
           mag-postgis:5432  mag-knowledge-db:5432  mag-n8n-db:5432
  【GIS】   geoserver:8080（bind 宿主 geoserver_data/）
  【观测】  prometheus:9090  grafana:3000

devops profile（同一个 compose 文件，CI 自举）
  mag-gitea → mag-gitea-runner（容器 job 执行位：ubuntu-latest / java 标签）
  另有宿主计划任务 mag-act-runner → act_runner host 模式 → deploy 标签
```

**关键观察**：除 `mag-front`（8092）、`mag-gitea`（3300）、registry（5000/5001）、`mqtt-broker`（18831）、`grafana`（3000）、`mag-n8n`（5678）外，**其余 24 个容器都不向宿主发布端口**（`docker port mag-server` / `mag-postgis` / `ruoyi-mysql` 均返回空）。这意味着：

- 外部访问只有一个正门 `mag-front:8092`；
- 服务健康只能靠容器内 `HEALTHCHECK` 或 `docker exec` 探，从宿主 `curl 127.0.0.1:8083` 得到的是反代 502，不是真实状态——CD 健康闸门踩过这个坑（`scripts/deploy_mag_stack.ps1:124` 注释记录）。

### 1.4 依赖方向（`docker compose config` 实测 depends_on）

| 服务 | 依赖 |
|---|---|
| `mag-front` | device-gateway, geoserver, mag-alarm / mag-device / mag-mission / mag-product / mag-spatial / mag-stream-service, mag-server（9 个） |
| `mag-server` | ruoyi-mysql, ruoyi-redis |
| `mag-device-service` / `mag-mission-service` / `mag-spatial-service` / `mag-stream-service` / `mag-product-service` / `mag-alarm-service` / `mag-product-worker` / `mag-telemetry-worker` | mag-server, ruoyi-mysql, ruoyi-redis |
| `mag-spatial-service`（追加） | mag-postgis |
| `mag-knowledge-service` / `mag-model-gateway` | mag-knowledge-db |
| `mag-agent-service` | mag-algo-ppigrf, mag-mcp-server, mag-server, ruoyi-redis |
| `mag-mcp-server` | mag-server |
| `device-gateway` | mag-server, mag-stream-service, mqtt-broker |
| `mag-n8n` | mag-n8n-db |
| `grafana` | prometheus |
| `mag-gitea-runner` | mag-gitea（healthy） |

依赖是**单向星形**：所有业务服务都等 `mag-server` 起，`mag-server` 只等 MySQL/Redis。没有循环依赖，所以启动顺序可控；但也意味着 `mag-server` 是单点——它挂了，整栈一起等。

### 1.5 数据流穿越的模块边界

（与 `ARCHITECTURE.md` §4 一致，这里只标注"跨越了哪个部署单元"，因为这决定了改动的影响半径）

| 流 | 路径 | 跨越的部署单元 |
|---|---|---|
| ① 遥测上行 | 设备 → MQTT → `device-gateway` → HTTP `/mag/stream/ingest`（`MAG_GW_INGEST_KEY` + IP 白名单）→ `mag-stream-service` → MySQL | gateway → stream-service |
| ② 任务下行 | 前端 → `mag-server`（Outbox）→ HTTP `/api/mission/dispatch`（`MAG_GW_DISPATCH_KEY`）→ `device-gateway` → MQTT `mission/down` | server → gateway |
| ③ 控制下行 | `mag-stream-service` → `device-gateway` → MQTT `control/down` | stream → gateway |
| ④ 文件/进度 | 设备 `file/upload` → `device-gateway` → `/mag/stream/transfer/progress` | gateway → stream |
| ⑤ GIS/实时 | 业务 → GeoServer WMS/WMTS；前端 `/ws/` → `device-gateway` WebSocket | front → geoserver / gateway |

**推论**：`device-gateway` 出现在全部 5 条流里（①–④ 完全经过，⑤ 的 WebSocket 实时通道经过），是**耦合度最高的单点**；而它恰好是 CD 不部署的两个产物之一。这就是今天"源码修了、运行态没修"能酿成事故的结构原因。

### 1.6 不参与部署的资产

`geoserver_data/`（132 文件，宿主 bind）、`sql/`（41 个 SQL，仅首建库执行）、`algo/ppigrf`、`cicd-monitor-dashboard/`、`marketplace/`、`docs/` —— 这六处**没有任何 CI 闸门**，改了不会红，也不会部署。

---

## 2. 提交关系

### 2.1 提交链（近 15 条，按意图分组）

```
4e04162  ci(go): go list 因 windows 专用包返回 1，用 || true 兜住     ← 当前 HEAD / 部署指针
224068d  test(go): 补 Go 侧测试骨架并接入 CI，顺带修三个真缺陷        ← 3 个 bug 的修复来源
7c239bc  fix(deploy): env 默认取 MAG_ENV_FILE + 必填变量前置校验       ← 回滚演练发现的坑
f0444d0  docs(cicd): 补触发矩阵                                       ← tag v0.2.0 指向此处
6366c42  ci: 补 Go 服务闸门 + 全部 job 超时/并发取消
67caaea  fix(cd): 本地部署健康闸门改探容器 HEALTHCHECK
5b561c0  ci(deploy): env 文件改由宿主固定位置提供
1eeaca7  ci: 注释对齐现状 + 宿主 runner 改为计划任务托管
07a7118  ci: uses 改为全限定本地 Gitea actions 镜像                   ← 去掉 github.com 依赖
3fc88c7  ci: golden_diff require 移入 login_old()                     ┐
613b99d  ci: api_inventory 按内容确定性排序                            │ 闸门复绿期
5910582  docs: 重生成 api_inventory（564 端点）                        │
0893df5  ci: runner-java 内置 python3                                  │
2aadf99  ci: backend 用镜像内置 mvn                                    │
cd30d85  ci: backend 用 sh mvnw 执行（Windows 无执行位）               ┘
```

三个连续区间，逻辑清晰：**cd30d85–5910582 修闸门本身**（环境/跨平台/离线）→ **07a7118–4e04162 修触发与部署**（URL、runner、健康闸门、env、Go 闸门）→ `224068d` 是唯一一次"因补测试而发现产品缺陷"的提交。

### 2.2 分支与 tag

| 引用 | 指向 | 说明 |
|---|---|---|
| `main`（本地） | `4e04162` | 与 Gitea 远端一致（API 实测 `4e04162c`，16:18:49） |
| `origin/main`（本地缓存） | `f0444d0` | **过时引用**，见 §2.6 |
| `v0.1.0` | `fa0d0379` | 早期版本 |
| `v0.2.0` | `f0444d0` | 当前唯一有效 tag；`v*` push 会触发部署，版本号取 tag 名本身 |
| `cursor/sql-domain-layout-untrack-env` | `6366c42` | 侧分支，落后 main |

### 2.3 一条提交的完整旅程（以 `4e04162` 为例）

这是"提交关系"的核心：一个 commit 要经过 7 个环节才算真正到达运行态。

| # | 环节 | 实测证据 |
|---|---|---|
| 1 | 本地 commit | `git log -1` → `4e04162` |
| 2 | push 到 Gitea main | API `/branches/main` → `4e04162c`，`protected: false` |
| 3 | 触发 run#28（push 事件） | run#28 四个 job 的 `head_sha` 均为 `4e04162c` |
| 4 | 四段闸门并行/串行 | backend 25s → frontend 50s → go 19s → deploy 146s（end-to-end 244s） |
| 5 | deploy 打 tag | `docker images` 有 `mag-server:sha-4e04162` |
| 6 | 写部署账本 | `deploy_history.jsonl` 末条 = `{time:16:25:42, version:sha-4e04162, action:deploy, status:ok, target:local, note:git=4e04162}` |
| 7 | 运行态生效 | `docker ps` → `mag-server` 镜像 `mag-stack/mag-server:sha-4e04162`，Up 55 min (healthy)；指针 `.deploy-current.txt` = `sha-4e04162` |

**7 个环节全部对上，这条提交是完整闭环的。** 但注意第 5–7 步只覆盖 `mag-server` 一个产物；同一个 commit 里对 `device-gateway/`、`GoManege/`、`mag-v2/web/` 的改动，走到第 4 步就停了。

### 2.4 触发器矩阵（`ci.yml:22-26` + deploy job 条件）

| 触发 | backend | frontend | go | deploy | 是否部署 |
|---|---|---|---|---|---|
| `pull_request` | ✔ | ✔ | ✔ | 跳过（`if` 要求 `event_name == 'push'`） | 否 |
| `push` → `main` | ✔ | ✔ | ✔ | ✔ | 是（版本 `sha-xxxxxxx`） |
| `push` → tag `v*` | ✔ | ✔ | ✔ | ✔ | 是（版本 = tag 名） |
| 手动（Gitea UI「Run workflow」） | ✔ | ✔ | ✔ | 跳过 | 否 |
| `schedule` | — | — | — | — | **不存在此触发器** |

> 注：`on:` 段（`ci.yml:22-26`）只声明了 `push` / `pull_request`，没有写 `workflow_dispatch`；但 Gitea 的 UI 仍可直接触发，run#27 就是这种方式跑出来的。也就是说"手动触发"是实际存在但未在配置里显式声明的路径。

### 2.5 提交改动 → 会红哪个 job（覆盖面）

| 改动路径 | backend | frontend | go | deploy 真会应用 |
|---|---|---|---|---|
| `mag-v2/backend/**` | ✔ | | | 仅 `mag-boot`（其余 12 个 service jar **不部署**） |
| `mag-v2/web/**` | | ✔ | | ✘（CI 只验证能 build，不产出 `mag-front` 镜像） |
| `device-gateway/**` | | | ✔ | ✘ |
| `GoManege/**` | | | ✔（交叉编译+vet+3 包测试） | ✘（exe 需手工重建） |
| `algo/ppigrf/**`、`geoserver_data/**`、`sql/**` | | | | ✘（连闸门都没有） |
| `script/docker/**`、`scripts/**` | | | | 间接（deploy 会用到，但改错只能靠部署时暴露） |

这张表就是 R1 的完整表述：**闸门覆盖 5 类改动，部署只覆盖 1 类产物。**

### 2.6 一个必须知道的小陷阱：`git status` 会谎报 ahead 3

```
$ git branch -v
* main  4e04162 [ahead 3] ci(go): go list ...
```

看起来本地领先远端 3 个提交，实际**完全同步**。原因：`origin/main` 是本地缓存引用（停在 `f0444d0`），没有 fetch。判定真实状态必须用远端数据：

```
$ curl -H "Authorization: token ***" /api/v1/repos/mag/mag-stack/branches/main
Gitea main = 4e04162c        ← 与本地 HEAD 相同
```

`git ls-remote origin refs/heads/main` 在本机会超时（Gitea 需认证，且沙箱对出站有限制），所以核对远端一律走 REST API。**别在"ahead N"上做任何判断**，包括决定要不要 push。

---

## 3. 事实与风险对账

### 3.0 先更正上一轮的两处不准

写文档时重新核对，发现上一轮分析有两处表述与事实不符，这里更正，避免后续按错误前提处置：

| 上一轮说法 | 实测事实 | 影响 |
|---|---|---|
| 「Gitea token 明文写在**被 git 跟踪**的 `config.yaml`，任何有读权限的人都能拿到」 | `git show HEAD:GoManege/manifest/config/config.yaml` **没有 `cicd:` 段**（HEAD 102 行 vs 工作区 113 行）。token 只存在于**工作区未提交的 +11 行**里。文件本身未被 gitignore。 | 风险从"已泄露"降为"**待泄露**"：尚未进历史，但下一次 `git add -A` 就会进。处置窗口还在。 |
| 「env 文件有两份，易漂移」隐含"已漂移" | `diff script/docker/.env` vs `C:\ProgramData\mag-act-runner\env\mag-stack.env` → **内容完全一致**（均 6002 字节，键集合相同） | 风险从"已不一致"降为"**无同步机制**"，是机制风险不是现况故障。 |

其余 7 条经复核成立，证据在下面逐条给出。

### 3.1 风险总表

> 等级定义：**高** = 已经造成过实际故障或必然导致错版；**中** = 有条件触发、影响可观测；**低** = 长期债务，短期不痛。

| # | 风险 | 等级 | 一句话事实 |
|---|---|---|---|
| R1 | CD 只部署 `mag-server`，30 个容器覆盖 1 个 | **高** | `deploy_mag_stack.ps1:212,272` 只 build/up `mag-server`；4 个 service 镜像已落后 43h–3d |
| R2 | main 无分支保护，CI 失败仍可 push 并触发部署 | **高** | Gitea API `protected: false` |
| R3 | Gitea token 明文在工作区配置文件里（**待提交状态**） | 中 | `git diff` +11 行含明文 token；HEAD 无此段；文件未被 ignore |
| R4 | 部署用 env 是宿主固定副本，与仓库 `.env` 无同步机制 | 中 | 两份文件当前一致，但靠人工维护 |
| R5 | 无 `schedule` 触发，依赖漂移只能等下次 push 暴露 | 中 | `ci.yml:22-26` 仅 push / pull_request |
| R6 | deploy 依赖单一宿主 runner，掉线即静默停摆 | 中 | `runs-on: deploy` 只有 `mag-runner-host` 一个提供者 |
| R7 | 失败无通知，红灯只能靠人看面板 | 中 | `ci.yml` 中 notify/webhook/mail 匹配数 = 0 |
| R8 | `GoManege/internal/{monitor,web}` 无测试，只靠交叉编译兜底 | 低 | 两包 `_test.go` 计数 = 0；`ci.yml:132` 正则显式排除 |
| R9 | registry 为空，回滚依赖本机残留镜像 tag | 低 | `GET :5000/v2/_catalog` → `{"repositories":[]}` |

### 3.2 逐条：事实 → 风险 → 触发场景 → 处置

#### R1 · CD 覆盖面 = 1/30 【高】

**事实**
- `scripts/deploy_mag_stack.ps1:212`：`docker compose ... build mag-server` —— 全脚本唯一构建目标。
- `:272`：`docker compose ... up -d --no-build mag-server` —— 唯一启动目标。
- `docker ps` 实测在跑 30 个容器，其中 29 个不受 CD 管辖。
- 镜像年龄实证：`mag-mcp-server:local` **3 天前**、`mag-agent-service:local` **43 小时前**、`mag-knowledge-service` / `mag-model-gateway` **45 小时前**；`mag-front:local` 7 小时前。这些镜像的代码版本远早于当前 main。
- 今天两次真实事故：`device-gateway` 容器镜像在修复提交 `224068d` **之前**构建（旧镜像复现了 `interface conversion` panic）；`gomanege.exe` 是 14:16 的旧产物。两者都靠手工重建才生效。

**风险**：代码合入 main ≠ 运行态生效。且失败是**静默**的——CI 全绿、面板全绿、账本写 `ok`，只有功能表现为旧行为。

**触发场景**：任何改动落在 `device-gateway/`、`GoManege/`、`mag-v2/web/` 或 12 个非 `mag-boot` 的 service 模块。这不是低频场景——§1.5 显示 5 条数据流全部经过 `device-gateway`。

**处置**（两档，建议先做 A）
- **A（先能跑起来）**：把 `deploy_mag_stack.ps1` 的构建/启动目标集合从硬编码 `mag-server` 变成参数（默认「compose 里所有带 build 段的服务」），`:212` 与 `:272` 用同一集合。代价：部署时长从 146s 涨到数分钟（Docker 层缓存能吃掉大部分）。
- **B（正确但要动结构）**：按路径把 CD 拆成两条线（`paths:` filter），Java 侧与「前端/Go/网关」侧各自独立部署，避免改一个 Go 文件就重建 13 个 Java 镜像。A 是 B 的前置。
- 无论哪档，`GoManege/gomanege.exe` 都需要单独一步：`go build` + 替换 + 重启宿主进程（它不在 compose 里，docker 管不到）。

#### R2 · main 无分支保护 【高】

**事实**：`GET /api/v1/repos/mag/mag-stack/branch_protections` → `[]`；`/branches/main` → `protected: false`。

**风险**：CI 是"看得见的检查"，不是"拦得住的闸门"。失败后仍可 push，而 push 到 main 会**直接触发 deploy** —— 等于校验失败也能上线。

**触发场景**：任何人（含自动化脚本）在红灯状态下继续 push main。今天 12:04–16:18 的 21 次 main 失败就是这个模式。

**处置**：Gitea 后台 → 仓库设置 → 分支保护 → 勾 `Enable Status Check`，必需检查选 `backend` / `frontend` / `go`（**不要选 deploy**，否则永远等不到状态导致死锁）。零代码，5 分钟。

#### R3 · token 明文待提交 【中，原判"高"已下调】

**事实**
- `git diff GoManege/manifest/config/config.yaml`：新增 11 行，含 `cicd.gitea.token: "8b6055bb…"`。
- `git show HEAD:...`：**不含 `cicd:` 段**（102 vs 113 行）→ 尚未进历史。
- `git check-ignore` → `NOT_IGNORED`：文件没被忽略，`git add -A` 会带走它。
- `git log -- <file>` 仅 2 次提交（`e062096`、`c3e40c1` 全量入库），历史里没有 token 值。

**风险**：一次 `git add -A` 就把凭据写进历史，之后要 `filter-repo` 才能清。Gitea 实例当前只听 `127.0.0.1:3300`，外泄面暂时有限，但历史一旦脏了很难回退。

**处置**（按顺序）
1. 立刻：把 token 从 `config.yaml` 移出，改成读环境变量 `MAG_GITEA_TOKEN`（`internal/cfg` 已有打码逻辑，配置项类型不用变）。
2. 提交前：确认 `git diff` 里无凭据。
3. 可选：给 `config.yaml` 加一条 `.gitignore` 白名单式规则，或改为 `config.yaml.example` + 本地 `config.local.yaml`（不跟踪）。

#### R4 · env 单一来源缺失 【中】

**事实**：`script/docker/.env`（14:35，6002B）与 `C:\ProgramData\mag-act-runner\env\mag-stack.env`（14:51，6002B）**内容完全一致**，键集合 diff 为空。CI 用后者（`ci.yml` 的 `MAG_ENV_FILE`），本地用前者。

**风险**：不是"已漂移"，而是"**没有任何机制保证不漂移**"。症状会很有欺骗性：本地 `compose up` 正常，CI 部署却缺变量；或反之。

**处置**：把 `script/docker/.env` 作为唯一真源，runner 侧的副本改为由脚本同步（部署前 `Copy-Item` + 校验 hash），或在 `deploy_mag_stack.ps1` 里加一句"两份 env 键集合不一致则拒绝部署"的断言（`Assert-EnvComplete` 已有一半能力，只需再比对键集合）。

#### R5 · 无 schedule 触发 【中】

**事实**：`ci.yml:22-26` 只有 `push`（main / `v*`）与 `pull_request`。

**风险**：基础镜像漂移（`golang:1.25`、`node:20-bookworm`、`python3` 上游更新）与依赖更新，只在你下次 push 时才暴露。间隔越久，"红的时候顺带发现 5 个问题"的概率越高。

**处置**：加 `schedule: - cron: '0 2 * * *'`（每日凌晨一次）。注意 Gitea Actions 的 schedule 只在默认分支生效，且需要 runner 在线。

#### R6 · deploy 单点 runner 【中】

**事实**：`ci.yml:139` `runs-on: deploy`；`/actions/runners` 只有 `mag-runner-host`（标签 `deploy`）一个提供者，另一个 `mag-runner` 只提供 `ubuntu-latest` / `java`。宿主 runner 由计划任务 `mag-act-runner` 托管（LogOn 触发）。

**风险**：宿主重启后若无人登录，计划任务不启动 → runner 离线 → deploy 全部排队等待，**且没有任何人被告知**。今天 `install_host_runner.ps1` 从 Startup vbs 改成计划任务就是为这个，但 `AtLogOn` 仍然要求有人登录。

**处置**：改 `Register-ScheduledTask` 的触发器为 `AtStartup` + 用服务账户（`SYSTEM` 或专用账号）运行，脱离登录依赖；再加一个"runner 离线 5 分钟"的外部探测（面板已有 `/api/cicd/overview` 的 runners 数据，可直接复用）。

#### R7 · 失败无通知 【中】

**事实**：`ci.yml` 全文匹配 `notify|webhook|mail|dingtalk|wecom|slack` = **0** 处。

**风险**：故障发现依赖"人主动打开面板"。今天 #26 的失败一度被当成当前状态，就是因为信号只能靠看。

**处置**：最轻量的做法是在 deploy job 末尾加一个 `if: failure()` 的 step，POST 到已有通道（企业微信/邮件皆可）。或利用面板：GoManege 已有 runners 与 runs 数据，加一条"最近失败且未跟进"的告警横幅，成本更低。

#### R8 · 两个包零测试 【低】

**事实**：`GoManege/internal/monitor`、`GoManege/internal/web` 各 0 个 `_test.go`；`ci.yml:132` 的 `grep -v` 正则显式排除它们（理由：直接依赖 `golang.org/x/sys/windows`，Linux 下连编译都不成立）。它们的编译正确性由 `GOOS=windows build + vet` 保证。

**风险**：web 层（路由/模板渲染）与 monitor 层（Windows 事件采集）的逻辑错误无法被 CI 捕获。考虑到面板刚做过"折叠已被覆盖的 run"这类纯逻辑改动，缺测试的位置正好在改动最频繁的层。

**处置**：把 `groupPipelines` 这类**纯函数**从 HTML 内联脚本抽成独立文件 + `node --test`（`frontend` job 可跑），无需解决 Windows 依赖问题即可覆盖。

#### R9 · registry 空 【低】

**事实**：`GET http://127.0.0.1:5000/v2/_catalog` → `{"repositories":[]}`。回滚依赖本机 7 个残留 tag（`sha-4e04162` … `sha-5b561c0`、`v0.2.0`）。deploy 段刻意不带 `-Push -Registry`（注释：本机目标下 push 分支只在 `-Target` 远程时执行，传了等于空操作）。

**风险**：`docker image prune -a` 或换机器后，回滚目标消失。今天做的回滚演练能成功，正是因为本机还留着旧 tag。

**处置**：恢复 `-Push -Registry` 让 CD 顺带推 registry（当前是"代码里支持、CI 里关掉"的状态）；或至少加一个 `registry_retention.ps1` 的定期对账，明确"哪些 tag 必须保留"。

### 3.3 处置顺序

| 顺序 | 动作 | 成本 | 解决 | 为什么排这个位置 |
|---|---|---|---|---|
| 1 | main 加分支保护（Gitea 后台） | 5 分钟，零代码 | R2 | 唯一"零改动即止损"的项；不加它，后面所有闸门都只是建议 |
| 2 | CD 目标集合扩到全部构建产物 | 改 1 个脚本参数 | R1 | 已经造成两次真实事故，是当前唯一"必然复发"的问题 |
| 3 | token 外置到环境变量 | 改 `internal/cfg` + 配置 | R3 | 趁还没进历史，处置窗口现在最便宜 |
| 4 | runner 触发器改 `AtStartup` | 改 `install_host_runner.ps1` | R6 | 避免"重启后静默停摆" |
| 5 | env 单一来源 + 键集合断言 | 改部署脚本 | R4 | 机制治理，不紧急但会咬人 |
| 6 | 失败通知 step | 加 1 个 step | R7 | 让前 5 项的效果可被感知 |
| 7 | schedule 每日构建 | 加 3 行 | R5 | 被动收益，晚做只是晚发现 |
| 8 | 抽纯函数补 node 测试 | 半天 | R8 | 技术债，不影响交付 |
| 9 | 恢复 registry push | 改 1 个参数 | R9 | 有本机 tag 兜底，暂不致命 |

---

## 4. 复现命令清单

本文所有数字都可重跑得到。Windows / Git Bash：

```bash
# 模块与容器
docker compose --env-file script/docker/.env -f script/docker/docker-compose.mag-stack.yml config --format json
docker ps --format "{{.Names}}|{{.Image}}|{{.Status}}|{{.Ports}}"
docker images --format "{{.Repository}}:{{.Tag}}|{{.CreatedSince}}" | grep ^mag-stack/
docker port mag-server            # 空 ⇒ 未向宿主发布

# 提交与部署一致性
curl -s -H "Authorization: token $MAG_GITEA_TOKEN" \
  http://127.0.0.1:3300/api/v1/repos/mag/mag-stack/branches/main   # protected 字段
cat script/docker/.deploy-current.txt
tail -1 script/docker/deploy_history.jsonl

# CI 覆盖面
grep -nE "runs-on:|timeout-minutes|^on:" .github/workflows/ci.yml
grep -nE "build |up -d" scripts/deploy_mag_stack.ps1   # :212 build, :272 up

# 风险证据
curl -s http://127.0.0.1:5000/v2/_catalog                 # R9
git show HEAD:GoManege/manifest/config/config.yaml | grep -c cicd:   # R3 → 0
git check-ignore -v GoManege/manifest/config/config.yaml  # R3 → 未被忽略
diff script/docker/.env /c/ProgramData/mag-act-runner/env/mag-stack.env  # R4
```

**取 job 日志的坑**：`/actions/jobs/{id}/logs` 的 `id` = task id **+1**。要 task 83 的日志，用 `jobs/84`。拿错不会报错，只会返回另一个 job 的日志。
