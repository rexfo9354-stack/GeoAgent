# GoManege — device-gateway 管理可视化面板

参考 `E:\AIUEBridge\AIUEBridge` 的 Web GUI 控制台形态，为 Go 业务服务 **device-gateway**
（GoFrame v2：MQTT 接入 + gRPC + WebSocket 遥测）定制的独立管理可视化面板。

```
http://127.0.0.1:8090
```

面板自身是一个轻量 Go 程序（仅依赖：paho MQTT / gorilla websocket / yaml / x/sys，
全部可离线构建），与 device-gateway 解耦、以旁路方式观察和管理。

## 目录结构

```
GoManege/
├── main.go                       # 入口：加载配置、启动观察者、起 HTTP
├── go.mod / go.sum
├── gomanege.exe                  # 已编译产物（go build -o gomanege.exe .）
├── manifest/config/config.yaml   # 面板配置（网关路径 / broker / 探活地址）
├── manifest/config/config.linux.yaml  # Linux 版配置（POSIX 相对路径，见「Linux 运行」）
├── manifest/systemd/gomanege.service  # Linux systemd 单元
├── internal/
│   ├── cfg/       # 面板配置加载 + device-gateway 配置只读展示（自动打码 password）
│   ├── logx/      # 面板事件环形日志 + 文件尾部读取
│   ├── monitor/   # 端口探活、网关进程 启/停/重启、面板自重启
│   ├── mqttwatch/ # MQTT 旁路观察者：订阅 platform/device/#，统计/设备表/历史环形缓冲
│   ├── deploy/    # 部署流水线引擎：白名单阶段命令、取消、日志落盘、run 账本
│   └── web/       # 路由、JSON API、/ws/stream WebSocket、日志中间件
└── static/index.html            # 单页控制台（深色主题，内联 CSS/JS）
```

## 功能

| 标签页 | 内容 |
| --- | --- |
| 总体概览 | 网关 HTTP(:8000)/gRPC(:9090)、MQTT 代理(:18831)、mag-server(:8083)、mag-front(:8092)、观察者状态卡片；网关托管进程 PID/时长；最近活动事件 |
| 实时遥测 | MQTT 上行消息实时流（类型过滤）、消息速率柱状图、发布测试遥测 |
| 设备列表 | 观察到的设备：消息量、最近上报、在线状态 |
| 配置查看 | device-gateway 与 GoManege 配置 JSON 视图（敏感字段已打码） |
| 网关管理 | 网关进程 启动/停止/重启，stdout/stderr 日志实时尾部 |
| CI/CD 监控（/cicd） | Gitea Actions 流水线 + 部署账本 + 部署流水线控制台（见下） |

## 部署流水线控制台（/cicd 页）

按平台展示可直接执行的部署流程，一键触发、实时跟踪：

| 平台 | 流程 | 阶段 |
| --- | --- | --- |
| Windows | 构建与打包 | `build_mag_backend.ps1` → `pack_front.sh`（vite build） |
| Windows | 离线导出包 | `export_bundle.ps1` |
| Windows | 起栈与体检 | `stack_up.ps1` → `stack_health.ps1`；另有 `phase4_governance_check.ps1` |
| Linux | 前端发布（dist 外置） | `pack_front.sh` 构建 → `--skip-build --local-dir /opt/mag-stack/frontend/dist` 发布 |
| Linux | 起栈与体检 | `wsl_linux_prod.sh` → `stack_health.sh` |
| Linux | 数据回灌 | `wsl_restore_data.sh`；另有 `docker compose build mag-front` 镜像重建 |

- 命令白名单硬编码在 `internal/deploy/plan.go`，API 只接受 pipeline/stage 标识
- 阶段顺序执行、失败即止；运行中可终止（进程组整杀）；单阶段超时 10–90 分钟
- 日志实时落盘 `logs/deploy/<run>.log`，run 结果追加 `logs/deploy/deploy_runs.jsonl`（重启后自动恢复最近 100 条）
- 平台不匹配的流程只读展示（灰显），防止在 Windows 面板误触发 Linux 流程
- API：`GET /api/deploy/plan` · `POST /api/deploy/run` · `GET /api/deploy/status?tail=N` · `POST /api/deploy/cancel`
| 事件日志 | 面板自身事件（HTTP / MQTT / 网关管理动作） |

### 核心接口

- `GET /` 控制台页面
- `GET /api/overview` 全量健康总览（网关/代理/平台探活 + 观察者统计）
- `GET /api/config` 配置（脱敏）
- `GET /api/mqtt/stats`、`GET /api/devices`、`GET /api/history?type=&n=`
- `GET /ws/stream` WebSocket 实时推送（init 快照 + msg/conn 增量）
- `POST /api/mqtt/publish {topic,payload}` 发布测试消息（观察者可见环回）
- `POST /api/mqtt/reset`、`POST /api/mqtt/reconnect`
- `POST /api/gateway/start|stop|restart` 网关进程管理
- `GET /api/gateway/log?lines=` 网关日志尾部
- `POST /api/panel/restart` 面板自重启（参考 AIUEBridge 的 bat 延迟自启）

## 构建与运行

```powershell
# 构建（需 Go；网络不可用时依赖本地 GOMODCACHE 即可）
$env:GOPATH='D:\UE_Temp\opencode\gopath'; $env:GOMODCACHE='D:\UE_Temp\opencode\gomodcache'
go build -o gomanege.exe .

# 运行（后台方式，将输出重定向到文件，避免占用终端管道）
Start-Process .\gomanege.exe -WorkingDirectory . -RedirectStandardOutput ..\logs\goman_out.log -RedirectStandardError ..\logs\goman_err.log -WindowStyle Hidden

# 浏览器打开
start http://127.0.0.1:8090
```

> 说明：用 Shell 直接前台运行 `gomanege.exe` 时，子进程会继承终端管道导致命令阻塞，
> 后台方式请务必带 `-RedirectStandardOutput/-RedirectStandardError`（见上）。

### Linux 运行

平台相关代码已按 build tag 拆分（`internal/monitor/pid_windows.go` / `pid_unix.go`），
Linux 可直接构建；进程相关能力在 Linux 上走 `ss -ltnp`（缺失时回退 `lsof`）+ 进程组信号。

```bash
cd GoManege && go build -o gomanege .     # 或 GOOS=linux GOARCH=amd64 go build -trimpath

# cwd 必须是仓库根（配置内路径均为相对仓库根）
cd .. && ./GoManege/gomanege -config GoManege/manifest/config/config.linux.yaml
# 只给本机用：  -addr 127.0.0.1:8090

# systemd 常驻（改 User / WorkingDirectory 为实际值）
sudo cp GoManege/manifest/systemd/gomanege.service /etc/systemd/system/
sudo systemctl daemon-reload && sudo systemctl enable --now gomanege
```

Linux 侧行为差异（详见 `DEPLOY_LINUX_OPS.md` §3）：

- 托管进程以独立进程组启动，停止时对整组发 SIGTERM（3s 未退再 SIGKILL）——覆盖 `go run` 派生的服务子进程
- 按端口反查 PID 依赖 `ss -ltnp`；非 root 且端口属于别的用户时内核不回传 `pid=`，此时只能靠端口探测判断「外部进程运行中」
- `RestartPanel()` 仍只支持 Windows；Linux 上用 `systemctl restart gomanege`
- 面板无鉴权，公网访问需前置认证

> `manifest/config/config.linux.yaml` 的 `probe.java` 指向 mag-front 反代 `http://127.0.0.1:8092/dev-api/`（**结尾斜杠必须保留**，理由见该文件注释）。

## 配置说明（manifest/config/config.yaml）

```yaml
server:
  address: ":8090"                       # 面板监听
gateway:
  dir: "E:/GeoAgent/geomag/device-gateway"      # 网关工程目录（启动 go run 的 cwd）
  configPath: "E:/GeoAgent/geomag/device-gateway/manifest/config/config.yaml"  # 只读展示
  log: "E:/GeoAgent/geomag/logs/gateway.run.log" # 面板托管网关的 stdout/stderr 落盘
  goExe: "D:/UE_Temp/opencode/go/bin/go.exe"  # 为空时自动探测 PATH/GOROOT
  runArgs: ["run", "main.go"]
  probePorts: [8000, 9090]               # 网关 HTTP / gRPC 探活端口
broker:
  url: "tcp://127.0.0.1:18831"           # MQTT 代理（mosquitto，容器内 1883）
  username/password/clientId             # 观察者鉴权
  subscribeTopic: "platform/device/#"    # 旁路监听主题
probe:
  java: "http://127.0.0.1:8083"          # mag-server（mag-v2 单栈，旧栈 :8080 已废弃）
  frontend: "http://127.0.0.1:8092"      # mag-front（nginx 静态前端，旧栈 :81 已废弃）
  mqtt: "tcp://127.0.0.1:18831"
```

## 已适配的关键注意点

- Windows 上避免使用 `tasklist`/`taskkill` 子进程命令（沙箱/管道下可能挂起）；
  进程存活用 `exec.Cmd.ProcessState`，结束进程用 `golang.org/x/sys/windows.TerminateProcess`。
- 网关若由面板启动，视为「托管进程」（PID/时长可见，导出 stdout 日志）；
  若只由外部启动，面板通过端口探测识别为「外部进程运行中」，停止时按端口反查 netstat PID。
- 面板重启后不再持有旧网关进程句柄，会自动降级为「外部进程运行中」。