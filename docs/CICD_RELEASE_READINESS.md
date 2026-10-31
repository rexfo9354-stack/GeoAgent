# 距离「稳健可控的发布流」还差什么

> 评估时间：2026-10-31 17:45（GMT+8）
> 方法：只承认实测。每条差距都指向具体文件/行号/命令输出，不写"建议加强"这类无落点的话。
> 配套文档：`docs/CICD_MODULE_MAP_AND_RISKS.md`（模块与风险对账）、`cicd/README.md`（链路索引）。

---

## 0. 结论先行

**当前不是"CI 不好"，而是"CD 只完成了前半段"**：构建、测试、闸门、镜像、健康检查、账本都有，而且今天实测全绿；缺的是**发布这件事的后半段**——数据兜底、业务验证、版本语义、失败感知。

**一个反直觉的判断**：你这套是单实例交付栈，**灰度、蓝绿、金丝雀都做不了**（没有第二套资源，也没有流量切分层）。所以"稳健可控"的投资点不在"发布得更平滑"，而在**"回滚得可信"**。把资源投在回滚和验证上，收益远大于投在发布策略上。

### 验收线：满足这 6 条才算"稳健可控"

| # | 验收线 | 当前 | 缺什么 |
|---|---|---|---|
| A1 | 任何时刻能回答「生产跑的是哪个版本、包含哪些改动」 | ❌ | 运行态是 `sha-4e04162`（非 release），`v0.2.0` 落后 3 个提交，无 CHANGELOG |
| A2 | 部署失败后 5 分钟内回到上一个已知良好状态 | ⚠️ 半 | 镜像能回滚（演练过 ✓），但 **schema 回不去**，且**没有任何数据库备份** |
| A3 | 部署后 5 分钟内有业务级证据证明可用 | ❌ | 只有容器 `HEALTHCHECK`，没有业务冒烟 |
| A4 | 无人值守：runner 掉线/部署失败会主动告知 | ❌ | 零通知；runner 是 `LogonType=Interactive`，无人登录即停 |
| A5 | 从仓库 clone 能构建出与生产一致的产物 | ✅ | **2026-10-31 修复**：面板功能已入库（710d3fd），干净 clone + `go build` 后把二进制单独放空目录运行，`/cicd` 返回 200 并含筛选栏，证明页面在 embed 里而不依赖磁盘 |
| A6 | schema 变更与代码绑定，破坏性变更有闸门 | ❌ | `validate-on-migrate: false`；改已执行的迁移脚本不会报错；迁移在应用启动时自动跑 |

~~A5 和 A2 是硬伤~~ → **A5 已于 2026-10-31 18:05 解除**（面板入库至 `710d3fd` 并经干净 clone 验证可复现），**A2 仍是硬伤**：回滚只回镜像，schema 与数据都回不去。

---

## 1. 现状基线（一句话）

`push main` → 四段闸门（25/50/19s）→ 宿主 runner 执行 `deploy_mag_stack.ps1` → build `mag-server` → 打 `sha-xxxxxxx` tag → `up -d --no-build` → 轮容器 `HEALTHCHECK` → 写 6 字段账本。**146 秒，全自动，只覆盖 30 个容器里的 1 个。**

---

## 2. 七层差距

### L1 制品与版本 —— 「知道自己发的是什么」

**现状**
- `main` push 打 `sha-4e04162`，tag push 打 `vX.Y.Z`。当前生产跑 `sha-4e04162`，而 `v0.2.0` 指向 `f0444d0`（落后 3 个提交）→ **生产版本没有 release 语义**。
- 账本只有 6 个字段：`{time, version, action, status, target, note:"git=sha"}`。
- `registry _catalog` 为空，回滚靠本机 7 个残留 tag。
- 无 CHANGELOG / release notes。
- `mag-front` 的 build context 是仓库根 `../..`（compose:1050），**无 `.dockerignore`** → 上下文 1.3GB。
- 基础镜像全部浮标签（`golang:1.25`、`node:20-bookworm`、`mysql:8.4`）。

**差距与工作项**

| 编号 | 工作项 | 落点 | 验收 |
|---|---|---|---|
| W1.1 | 让版本语义成立：`main` push 只做闸门 + 部署到演练位；**生产部署必须基于 tag** | `ci.yml` deploy 的 `if` 收紧为 `refs/tags/v*` | 生产账本里不再出现 `sha-*` 版本 |
| W1.2 | 恢复制品集中：CD 带 `-Push -Registry`，加保留策略 | `ci.yml` deploy 行 + `scripts/registry_retention.ps1` | `_catalog` 至少含 1 个仓库，且能 `pull` 回滚 |
| W1.3 | 账本扩字段：`prevVersion`、`durationSec`、`commitRange`（`git log prev..new --oneline`）、`imageDigest`、`operator` | `deploy_mag_stack.ps1` 写账本处 | 账本能回答"这次带了哪些提交" |
| W1.4 | 加 `.dockerignore`（仓库根），把 `mag-v2/web/node_modules`、`**/target`、`logs`、`geoserver_data` 排出构建上下文 | 新增 `.dockerignore` | `docker build` 上下文 < 100MB |
| W1.5 | 基础镜像锁 digest（至少 mysql/postgis/pgvector/gitea 这类有状态件） | compose | `grep -c "@sha256" compose` 覆盖关键镜像 |
| W1.6 | 自动生成 release notes（tag 时取 `git log prev..HEAD`） | 新增脚本 / deploy step | 每次 tag 部署产生一段变更说明 |

### L2 环境与预演 —— 「先在不重要的地方错一次」

**现状**：只有 `local`（就是生产）和一个 dind 演练位。实测 `mag-target-dind` **Exited (255) 6 days ago** —— 演练位没在跑。`PR` 只做闸门，不部署。

**差距**：没有"类生产预演"。今天所有发布都是**直接第一次在生产上跑**。

| 编号 | 工作项 | 落点 | 验收 |
|---|---|---|---|
| W2.1 | 演练位常驻（dind 或第二台机），`main` push 自动部到演练位 | `ci.yml` 增加 `deploy-staging` job（`-Target tcp://…`） | 每次 main push 演练位有个新版本 |
| W2.2 | 演练位 env 与生产同结构（`.env.target-dind` 已存在，需与 `.env` 做键集合断言） | `deploy_mag_stack.ps1` | 键集合 diff 为空才允许部署 |
| W2.3 | 冒烟通过才允许生产（见 L4） | deploy 顺序 | 冒烟失败即中止，不碰生产 |

> 说明：单机栈的"staging"不等于完整副本，只求**能跑起同一套容器 + 同一套迁移**，用于验证迁移脚本和启动依赖。数据不需要生产量级。

### L3 数据与 schema —— **最大的缺口**

**现状（三条硬事实）**

1. **没有任何定期备份**。`scripts/install_backup_task.ps1` 存在（每日 03:00 触发），但 `Get-ScheduledTask mag-data-backup` → **NOT_FOUND**，任务从未安装。
2. **回滚只回镜像，不回 schema**。`deploy_mag_stack.ps1:190` 回滚是 `compose up -d --no-build mag-server`（旧镜像），而 Flyway 在 `mag-boot` 启动时自动迁移（`application.yml:22-27`），**schema 只会前进**。旧镜像跑在新 schema 上，通常能活（加列/加表是兼容的），但一旦有删列/改类型就是必炸。
3. **迁移脚本可被静默篡改**：`validate-on-migrate: false`。有人改了已执行的 `V5__rag_collections_bm25.sql` 修 typo，Flyway 不报错，数据库与脚本从此不一致。

补充事实（这一点决定回滚的复杂度）：源码侧 **30 个迁移脚本，分布在 9 个独立位置**，每个位置对应一个库：

| 位置 | 脚本数 | 对应库 |
|---|---|---|
| `mag-infra/db/migration` | 11 | ruoyi 主库（含 `V1__baseline_schema.sql` + 一个 `.bak`） |
| `mag-model-gateway/db/migration` | 7 | 模型网关库 |
| `mag-knowledge-service/db/migration` | 5 | knowledge（pgvector） |
| `mag-module-device/db/device` | 1 | `mag_device` |
| `mag-module-mission/db/mission` | 1 | `mag_mission` |
| `mag-module-stream/db/tele` | 1 | `mag_tele` |
| `mag-module-product/db/product` | 1 | `mag_prod` |
| `mag-module-alarm/db/alarm` | 1 | `mag_alarm` |
| `mag-module-spatial/db/spatial` | 1 | `mag_spatial` |

各服务在 `application.yml` 里指自己的 `locations`（如 `classpath:db/device`），脚本由对应 `mag-module-*` 模块打包进 classpath —— 设计是对的，但意味着**一次发布可能同时推进 9 个库的 schema**，"回滚要保证多库一致"不是理论问题。

另外 `mag-infra/src/main/resources/db/migration/` 里混着一个 **`V1__baseline_schema.sql.bak`**（Flyway 忽略 .bak，但人会看错）。

| 编号 | 工作项 | 落点 | 验收 |
|---|---|---|---|
| W3.1 | ✅ **完成 2026-10-31**：deploy 在 `up` 前调 `backup_data.ps1`（9 库，fail-closed，失败即中止且栈未动），账本记录带 `snap=<stamp>` 关联快照目录；实测快照失败路径 = 残缺 env 被 `Assert-EnvComplete` 前置拦截。注意：**数据卷文件未覆盖**（只备库表） | `deploy_mag_stack.ps1` E3.1 段 | 每份账本记录都有对应快照目录 |
| W3.2 | 装上备份任务并**验证一次真恢复**（恢复到临时实例，比对行数） | `install_backup_task.ps1` + 一次手工演练 | 恢复出的库能被 mag-server 读起来 |
| W3.3 | `validate-on-migrate` 改 `true`（生产 profile）；规则：**已执行的迁移一律不改，只能新增** | `application.yml` + CONTRIBUTING | 改动历史脚本时 CI 能拦（加一条 `git diff` 检查） |
| W3.4 | 破坏性迁移闸门：CI 检测迁移文件里的 `DROP COLUMN|DROP TABLE|ALTER COLUMN|RENAME` → 需显式 `--confirm-breaking` 才允许部署 | `backend` job 加一步 | 破坏性变更在 CI 上变成显式决策 |
| W3.5 | expand-contract 规则落到文档：删列/改名必须拆两个 release（先停写、后删） | 新增 CONTRIBUTING 段 | 后续迁移评审有依据 |
| W3.6 | 回滚决策树写进 runbook：schema 兼容 → 回滚镜像；schema 已破坏 → **禁止硬回滚，改前滚修复** | `DEPLOY_EXPORT_OPS.md` | 值班的人不需要猜 |
| W3.7 | 清掉 `V1__baseline_schema.sql.bak` | 删文件 | 迁移目录只有 `V*__*.sql` |

### L4 验证 —— 「容器活着 ≠ 业务能用」

**现状（2026-10-31 更新）**：CI 有单测（backend `mvn -B test`、vitest、Go 5+3 包）、3 个闸门（api_inventory、golden drift、golden drift 三向）；部署后 = 容器 `HEALTHCHECK` + 冒烟 8 条（`scripts/smoke_test.ps1`，W4.1/W4.2）。业务级冒烟（登录/token/设备列表）仍缺。

后果：mag-server 能因某个 Bean 初始化失败而"healthy 却所有接口 500"；迁移跑到一半失败也可能容器仍 UP。

| 编号 | 工作项 | 落点 | 验收 |
|---|---|---|---|
| W4.1 | ✅ **基础版完成 2026-10-31**：`scripts/smoke_test.ps1` 8 条阻塞（mag-server 健康/容器内 actuator UP/front 健康+页面/GeoServer/MQTT 端口/数据层 3 库/Redis）+ 3 条观察项（面板/registry/gitea，WARN 不阻塞）。**业务级冒烟（登录换 token、设备列表、遥测 ingest）仍待做** | 见脚本 | 任一阻塞失败 exit=1（实测假端口命中 FAIL、exit=1） |
| W4.2 | ✅ **完成 2026-10-31**：deploy 健康闸门后跑冒烟，失败走与健康闸门同一条已实测的自动回滚路径；`-SkipSmoke` 可跳过 | `deploy_mag_stack.ps1` | 冒烟 rc!=0 → 自动回滚 |
| W4.3 | 迁移后数据校验：每个库比对 `flyway_schema_history` 最新版本 + 关键表行数 | 冒烟脚本内 | 迁移"看似成功但表空"能被发现 |
| W4.4 | 契约测试：`api_inventory` 现在只校验端点存在，可加关键接口的请求/响应签名断言 | `mag-v2/backend/scripts` | 关键 API 改签名会红 |

### L5 安全与权限

| 编号 | 工作项 | 现状 | 验收 |
|---|---|---|---|
| W5.1 ✅ | Gitea token 外置为 `MAG_GITEA_TOKEN` | **已外置 2026-10-31**：`config.yaml` 留空，值放 `script/docker/.env`（gitignored），`start_all.ps1` 注入 | 全仓 `grep` 仅 `.env` 命中，已测 |
| W5.2 | main 分支保护 + 必需检查 `backend/frontend/go` | `protected: false` | 红灯 push 不进去 |
| W5.3 | runner 改服务账户 + `AtStartup` | `RunAs=Admin, LogonType=Interactive` | 不登录也能跑部署 |
| W5.4 | 部署动作与开发权限分离（可选） | 同一账户全权 | 非必要，但生产写权限应收窄 |

### L6 观测与响应 —— 「出事时有人知道」

**现状**：账本 + 面板（`/cicd`）+ Prometheus/Grafana 都在，**但零通知**：`ci.yml` 里 `notify|webhook|mail|dingtalk|wecom|slack` 匹配数 = 0。

| 编号 | 工作项 | 落点 | 验收 |
|---|---|---|---|
| W6.1 | 失败通知：CI job 失败 / 部署失败 / 冒烟失败，三种都发 | `ci.yml` 加 `if: failure()` step；`deploy_mag_stack.ps1` 失败分支 | 拔掉一个依赖能收到消息 |
| W6.2 | runner 离线探测（5 分钟无心跳告警） | 面板已有 `/api/cicd/overview` 的 runners 数据，加个判断即可 | runner 停掉 5 分钟内可见告警 |
| W6.3 | 部署后观察窗口：5 分钟内的错误日志关键字 + 关键接口失败率 | 冒烟脚本 + 日志 grep | 部署后自动出一行"观察结论" |
| W6.4 | 面板首页显示「当前版本 / 上一版本 / 距上次部署」 | `GoManege/static/index.html` | 一眼看到版本状态 |

### L7 治理与演练 —— 「让流程自己站得住」

**现状**：今天做了一次手动回滚演练（工作区 13 项前后一致 ✓），但**没有常态化**；无审批门；无发布说明。

| 编号 | 工作项 | 验收 |
|---|---|---|
| W7.1 | 分支策略落地：main 只接受 PR（配合 W5.2） | 直推被拒 |
| W7.2 | 生产部署审批（Gitea environment / 手动 approve），或至少在 `deploy` job 前加人工 gate | tag 部署需一次点击 |
| W7.3 | 每季度一次「回滚演练 + 从备份恢复演练」，记录在 `docs/` | 一年 4 条记录 |
| W7.4 | 每次 tag 发布写 release note（可由 W1.6 自动生成） | 版本可查变更 |

---

## 3. 路线图

按「解除阻塞 → 拿到可回滚 → 拿到可追溯 → 制度化」推进。**P0+P1 完成即可称"可控"，P2 才是"稳健"，P3 是"可持续"。**

### P0 · 止血（今天，2–3 小时）

| # | 动作 | 为什么是现在 |
|---|---|---|
| 1 ✅ | ~~token 外置到环境变量~~ **已完成 2026-10-31 17:55** | 见 §P0 执行记录 |
| 2 ✅ | ~~面板功能入库~~ **已完成 2026-10-31 18:00**（`710d3fd`，14 文件 7295 行） | 干净 clone + build 后 `/cicd` 可用，A5 转为 ✔ |
| 3 ✅ | ~~main 加分支保护 + 必需检查~~ **已完成 2026-10-31 18:30** | 见 §P0-3 执行记录 |
| 4 | `.gitignore` 补 `__pycache__/`、`*.pyc`，`git rm --cached` 那 24 个 pyc；删 `device-gateway;C` 空目录 | 仓库卫生，顺手做完 |

**P0-1 执行记录（token 外置）**

改动 4 个文件：

| 文件 | 改动 |
|---|---|
| `GoManege/internal/cfg/config.go` | 新增 `EnvGiteaToken = "MAG_GITEA_TOKEN"`、`applyEnvOverrides()`（环境变量优先、配置文件兜底）、`TokenSource()`；`Masked()` 增加 `cicd` 段，只暴露 `tokenConfigured` 与 `tokenSource`，**不返回 token 的任何片段** |
| `GoManege/main.go` | 启动时打印 `Gitea token 来源: env:MAG_GITEA_TOKEN / file / missing` |
| `GoManege/manifest/config/config.yaml` | `token: ""`，注释指向 `.env` |
| `script/docker/.env`（已 gitignore） | 新增 `MAG_GITEA_TOKEN=<真实值>` |
| `scripts/start_all.ps1` | `[4/7]` 段前读取 `.env` 注入 `$env:MAG_GITEA_TOKEN`，缺失时打印 WARN |

验证（每条都实测）：

- **优先级**：临时实例 + `MAG_GITEA_TOKEN=SENTINEL-ENV-TOKEN-7788` + 配置文件仍含旧 token → `tokenSource = "env:MAG_GITEA_TOKEN"`，哨兵生效、旧 token 不生效。
- **不泄露**：`/api/config` 响应体全文既不含真 token，也不含哨兵值；`tokenConfigured: true` 可用。
- **功能无降级**：重启后 `/api/cicd/overview` 仍返回 **92 条 job**、`configured: true`、两个 runner `online`、首条 `run#28 deploy success`、部署历史 21 条。
- **fail-closed**：`env -u MAG_GITEA_TOKEN` 起实例 → `configured: false`、`runs: 0`、`reason: "not_configured"`，HTTP 仍 200，**部署历史 21 条照常显示**，页面不崩。
- **无残留**：全仓 `grep` 真 token，除 `script/docker/.env` 外无第二处命中。
- **单测**：新增 6 个测试（优先级、兜底、空白视为未设置、`TokenSource` 不泄露、`Masked` 不含前缀），`cfg/logx/mqttwatch` 三包全 `ok`。

仍待处理：`.env` 里的 token 与 Gitea 上的实际凭据没有轮换机制；面板进程目前靠 `run_in_background` 会话托管，重启后须由 `start_all.ps1` 拉起才会自动注入环境变量。

**P0-3 执行记录（main 分支保护）**

`POST /api/v1/repos/mag/mag-stack/branch_protections`，回读结果：

| 字段 | 值 | 说明 |
|---|---|---|
| `enable_push` | `true` | 不限制推送（单人开发，避免自锁）；白名单留空不启用 |
| `enable_status_check` | `true` | 合并前必须有绿检查 |
| `status_check_contexts` | `backend*` / `frontend*` / `go*` | **用 glob 而不是全名**，因为真实 context 带事件后缀：`mag-v2 CI/CD / backend (push)` 与 `(pull_request)` 是两条不同的 context |
| `block_on_outdated_branch` | `true` | 基线分支前进后需重新通过检查 |
| `required_approvals` | `0` | 单账号，强制审批无意义 |

**绝不把 `deploy` 放进必需检查**：它 `if: push && main`，PR 场景恒为 `Blocked by required conditions`（探针 PR 实测确实出现该 pending），加进去会让所有 PR 永久无法合并。

验证方式：用 `git commit-tree` 构造一个不改工作区的探针分支（`probe/bp-check`，HEAD 同树 + 一个 `docs/.bp-probe.md`），开 PR 后在 `frontend`/`go` 仍 `pending` 时调用合并 API：

```
POST /pulls/2/merge → 405 {"message":"Not all required status checks successful"}
```

闸门确实拦住了未全绿的合并。探针 PR 与分支在验证后删除，main 未受影响（仍为 `1e1daac`）。

> 下一步见 `docs/ENTERPRISE_DELIVERY_ROADMAP.md`（E1–E4 阶段）。

### P1 · 让它"可控"（1–2 天）

W3.1 部署前快照 → W3.2 装备份任务 + 验一次恢复 → W4.1 冒烟脚本 → W4.2 冒烟接入部署 → W3.7 清 `.bak`。

**完成标志**：故意部署一个坏版本，能自动冒烟失败并回滚，且数据库有快照可回。这一步做完，A2/A3 从 ❌ 变 ✔。

### P2 · 让它"稳健"（3–5 天）

W1.3 账本扩字段 → W1.1 tag 驱动发布 → W1.2 registry 恢复 + retention → W3.3 `validate-on-migrate: true` → W3.4 破坏性迁移闸门 → W1.4 `.dockerignore` → W1.6 release notes。

**完成标志**：A1 成立——生产版本 = 某个 tag，账本能列出该 tag 包含的提交，制品在 registry 里可拉回。

### P3 · 让它"可持续"（1–2 周，可与日常开发并行）

W2.1 演练位常驻 → W2.3 预演门 → W6.1–6.3 通知与观察窗口 → W5.3 runner 服务账户 → W7.2 审批门 → W7.3 季度演练。

**完成标志**：A4 成立——没人盯着也不会烂在无声处。

---

## 4. 不建议做的事（避免过度工程）

| 不建议 | 原因 |
|---|---|
| Kubernetes / Argo CD | 单机交付栈，运维成本远大于收益；交付形态是 `export_bundle.ps1` 导离线包 |
| 蓝绿 / 金丝雀 | 没有第二套资源，也没有流量切分层。要做，前提是 W2.1 演练位先常驻，且只对"无状态服务"有意义 |
| Service Mesh | 无多团队、多租户流量治理需求 |
| cosign 签名 / SBOM | 内网离线，供应链攻击面小；优先级低于备份与冒烟 |
| 多副本高可用 | 与"单机一体化交付"的产品定位冲突 |
| 引入 Jenkins/GitLab CI | 现有 Gitea Actions 已能覆盖四段闸门，替换成本高、收益低 |

**一句话**：这个项目的"可控"= **快照 + 冒烟 + 5 分钟回滚 + 版本可查**，不靠发布策略的复杂度。

---

## 5. 可勾选清单（贴到 issue / TODO）

```text
P0 止血
[x] W5.1 token 外置，git grep 不到明文（2026-10-31 完成）
[x] A5  面板功能入库（2026-10-31 完成，710d3fd）
[x] W5.2 main 分支保护 + backend/frontend/go 必需检查（2026-10-31 完成，glob 匹配事件后缀，不含 deploy）
[ ] W0   .gitignore 补 pyc；git rm --cached 24 个 .pyc；删设备目录空壳

P1 可控
[ ] W3.1 部署前多库快照，失败即中止
[x] W3.2 mag-data-backup 装上并验一次真恢复（2026-10-31 20:00 完成，Keep=14，每日 03:00）
[ ] W4.1 冒烟脚本 8 条
[ ] W4.2 冒烟接入部署，失败自动回滚
[ ] W3.7 删 V1__baseline_schema.sql.bak

P2 稳健
[ ] W1.3 账本扩字段（prev/duration/commits/digest/operator）
[ ] W1.1 生产部署只接受 tag
[ ] W1.2 registry push 恢复 + retention
[ ] W3.3 validate-on-migrate=true + 迁移脚本不可改规则
[ ] W3.4 破坏性迁移闸门
[ ] W1.4 .dockerignore
[ ] W1.6 自动 release notes

P3 可持续
[ ] W2.1 演练位常驻 + main push 预演
[ ] W2.3 冒烟通过才允许生产
[ ] W6.1 三类失败通知
[ ] W6.2 runner 离线告警
[ ] W6.3 部署后 5 分钟观察窗口
[ ] W5.3 runner 服务账户 + AtStartup
[ ] W7.2 生产部署审批
[ ] W7.3 季度回滚/恢复演练
```
