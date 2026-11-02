# cicd/ — CD 补充产物目录

本目录只放**不进 `.github/workflows/`、也不属于 `scripts/` 既有运维脚本**的 CI/CD 产物。索引如下。

## 全链路一览

| 环节 | 位置 |
|---|---|
| 流水线定义（GitHub/Gitea Actions 通用） | `.github/workflows/ci.yml`（固定约定路径，不可挪） |
| DevOps 容器栈（Gitea / Runner / Registry / UI） | `script/docker/docker-compose.mag-stack.yml` 的 `devops` profile |
| Runner 配置 | `script/docker/gitea/runner-config.yaml` |
| 首次初始化（管理员/仓库/Runner 注册） | `scripts/gitea_init.ps1` |
| 部署 / 回滚 / 部署历史 / 健康闸门 | `scripts/deploy_mag_stack.ps1`（CD 主体，勿在本目录重复实现） |
| 镜像保留策略（tag 清理 + 离线 GC） | `scripts/registry_retention.ps1` |

> 模块映射、提交到运行态的完整链路、风险对账（含证据行号）见 **`docs/CICD_MODULE_MAP_AND_RISKS.md`**。本 README 只讲"东西在哪、怎么用"，那份文档讲"现状是什么、缺口在哪"。

## 本目录内容

| 文件 | 用途 |
|---|---|
| `install_host_runner.ps1` | 安装宿主 act_runner（标签 `deploy`，host 直跑，登录自启）——容器 runner 的 job 是 Linux 容器，没有 docker CLI/PowerShell，无法执行部署脚本；CD 部署位必须宿主直跑 |
| `mirror_actions.ps1` | 离线化：把 workflow 依赖的 action 仓库（checkout/setup-java/setup-node/cache）镜像到本地 Gitea 的 `actions` 组织，并可一键切 `MAG_GITEA_ACTIONS_URL=self` |
| `README.md` | 本索引 |

## 首次启用顺序

```powershell
# 1. 初始化 Gitea + 容器 Runner + Registry（一次性）
powershell -ExecutionPolicy Bypass -File scripts\gitea_init.ps1 -AdminPassword '<强口令>'

# 2. 安装宿主 Runner（CD 部署位，标签 deploy）
powershell -ExecutionPolicy Bypass -File cicd\install_host_runner.ps1

# 3. 推送代码
git remote set-url origin http://127.0.0.1:3300/mag/mag-stack.git
git push -u origin <当前分支>

# 4.（离线环境）镜像 actions 并切 self 模式
powershell -File cicd\mirror_actions.ps1 -AdminPassword '<口令>' -SetSelf
```

之后全自动：PR / push 触发 `.github/workflows/ci.yml` 的三个 CI 闸门（`backend`/`frontend`/`go`，
跑在容器 runner 上）；main 或 `v*` tag push 且闸门全绿后，deploy job（宿主 runner）
自动构建镜像并调 `deploy_mag_stack.ps1` 部署 + 健康闸门。

三个 CI job 各自带 `timeout-minutes` 与按分支的 `concurrency(cancel-in-progress)`
（单 runner `capacity=1`，连续 push 时旧运行直接取消，不排队堆叠）；deploy 用独立
concurrency group 且不取消，部署串行排队、不会被新 push 打断。

CI job 用的自建镜像（需本机先构建一次，镜像不入库）：

| 标签 | 镜像 | 构建命令 |
|---|---|---|
| `java` | `mag-stack/runner-java:local` | `docker build -f script/docker/runner-java.Dockerfile -t mag-stack/runner-java:local .` |
| `ubuntu-latest`（go job） | `mag-stack/runner-go:local` | `docker build -f script/docker/runner-go.Dockerfile -t mag-stack/runner-go:local script/docker` |

两个镜像都必须自带 node20——`actions/checkout` 是 JS action，容器内没有 node 会直接失败。

### 闸门内容（backend / frontend / go）

| job | 检查项 |
|---|---|
| `backend` | `mvn -B test` + 接口清单比对（`564 endpoints`）+ 豁免清单双向一致 |
| `frontend` | `vue-tsc --noEmit` + `vitest` + `vite build` |
| `go` | device-gateway：`go build` + `go vet` + `go test ./...`；GoManege：`GOOS=windows` + `GOOS=linux` 双平台编译 + `go vet` + 可编译包的 `go test` |

GoManege 的 `internal/monitor` 原先把 `golang.org/x/sys/windows` 写在共享文件里，Linux 下连编译都不成立；
现已按 build tag 拆到 `pid_windows.go` / `pid_unix.go`（端口反查：Windows `netstat -ano` vs Linux `ss -ltnp` / `lsof`），
`internal/monitor` 因此进入测试范围（`ss_parse_test.go` 覆盖 `ss` 输出解析）。
`internal/web` 无测试且依赖运行中的 docker，仍排除；CI 里两个平台各编一次，防止 windows 专用调用被写回共享文件。

```powershell
# 日常手动操作仍可用：
powershell -File scripts\deploy_mag_stack.ps1 -Rollback [-To v0.0.9]   # 回滚
powershell -File scripts\registry_retention.ps1 -InstallTask           # 镜像保留策略（一次性）
```

CI 部署位的两条硬约定（run#17/run#18 踩过）：

- `.env` 被 gitignore，CI 工作区里不存在 → deploy job 用 `MAG_ENV_FILE` 指向宿主固定副本
  `C:\ProgramData\mag-act-runner\env\mag-stack.env`（改配置改这份，别改仓库里的 `.env` 期望它生效）。
- 部署账本与当前版本指针都随 `MAG_DEPLOY_HISTORY` 落到仓库 `script/docker/` 下，
  面板才看得见、`-Rollback` 才找得到上一稳定版（工作区是临时的，写里面等于丢）。

## 触发矩阵

| 触发 | CI（backend/frontend/go） | deploy |
|---|---|---|
| `pull_request` | 跑 | **不跑**（`if: github.event_name == 'push'`） |
| push `main` | 跑 | 跑，版本号 = `sha-<7位>` |
| push `v*` tag | 跑 | 跑，版本号 = tag 名（如 `v0.2.0`） |
| 手动 `workflow_dispatch` | 跑 | 不跑 |

PR 只做闸门不做部署——预演生产构建是否可过，合入才上。

## 约定

- 新增 CD 产物默认放本目录；需要被 Actions 直接读取的文件除外（那类仍放 `.github/workflows/`）。
- 部署/回滚逻辑一律收敛到 `scripts/deploy_mag_stack.ps1`，本目录不得出现第二套部署脚本。
