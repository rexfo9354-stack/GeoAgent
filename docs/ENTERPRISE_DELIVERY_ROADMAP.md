# 企业级工程化交付路线

> 定位：这份文档回答一个问题——**这个项目要满足"企业级工程化部署"，下一步该做什么，按什么顺序做。**
> 上一份 `CICD_RELEASE_READINESS.md` 解决的是"单机能跑、能回滚"；这一份解决的是"能交接、能被审、能兜住"。
> 事实基线：2026-10-31 18:20，HEAD=`1e1daac`，run#30 四段全绿，30 个容器 `replicas: 1`。

---

## 0. 先把"企业级"这个词定义清楚

很多项目做"企业级"最后做成了"组件堆叠"——上 K8s、加 Mesh、引 Argo，结果运维成本翻三倍，可用性没变。

这个项目的形态决定了企业级只能落在三条硬线上：

| 硬线 | 一句话 | 判断标准（不是感觉，是证据） |
|---|---|---|
| **L1 变更准入** | 谁能改主干，改之前必须过什么 | 没有绿的三段闸门，代码进不了 main |
| **L2 版本契约** | 生产上跑的到底是哪份代码 | 给定一个版本号，能列出它包含的提交、能拉回它的镜像 |
| **L3 故障承诺** | 坏了多久能恢复、丢多少数据、谁被告知 | RTO/RPO 是写下来的数字，且有演练记录 |

三条线之外的东西（多副本、服务网格、金丝雀）在当前"单机一体化交付 + 离线导出包"的产品定位下**不是企业级，是负债**。

**一句话结论**：企业级 = 三条硬线各自有"证据"，不是有"文档"。

---

## 1. 现状对账：八个维度，逐条给证据

评分：✅ 达标 / 🟡 有形无实 / ❌ 缺失

| # | 维度 | 现状 | 证据 | 判 |
|---|---|---|---|---|
| 1 | 变更准入 | main 分支保护今日补上，必需检查 = backend / frontend / go | `GET /branch_protections` 回读：`enable_status_check=true`，3 条 context，**不含 deploy**（含则 PR 永久阻塞） | 🟡 |
| 2 | 代码评审 | 单账号 `mag`，`required_approvals=0`，无 PR 模板、无 CODEOWNERS | 仓库 API `allow_merge/squash/rebase` 全 true | ❌ |
| 3 | 制品管理 | `mag-registry` 在跑，但 CI 里 `docker push` 是空操作，`_catalog` 为空；镜像 tag 是 `sha-1e1daac` | `ci.yml:160` 注释自认"等于空操作" | 🟡 |
| 4 | 版本契约 | 部署版本号 = tag 名或 `sha-xxxxxxx`，**从未打过 tag**；账本无 `commits`/`digest` 字段 | `git tag` 空；`deploy_history.jsonl` 字段少 | ❌ |
| 5 | 环境分层 | 只有"local"和"非 local 目标"，两者共用同一份 compose 和同一套库；无 staging | `deploy_mag_stack.ps1` 仅按 `-Target` 分支健康检查 URL | ❌ |
| 6 | 数据变更治理 | Flyway `validate-on-migrate: false`；30 个迁移脚本散落 9 处；`V1__baseline_schema.sql.bak` 还在 | 各服务 `application.yml` | ❌ |
| 7 | 备份恢复 | `backup_data.ps1` + `install_backup_task.ps1` 存在，但**计划任务查询结果为空**——从未安装；RPO/RTO 无定义 | `Get-ScheduledTask *mag*` 返回空 | ❌ |
| 8 | 可观测 | Prometheus + Grafana 在跑，`prometheus-alerts.yml` 有规则，但**没有 Alertmanager**，告警无处投递 | `docker ps` 无 alertmanager | 🟡 |
| 9 | 审计 | 无操作审计；谁在什么时候部署了什么，只有账本里一行 `Version + target` | 同上 | ❌ |
| 10 | 交付物 | `export_bundle.ps1` 能导离线包；缺安装手册、验收清单、SHA256 完整性清单 | `scripts/export_bundle.ps1` 181 行 | 🟡 |

**结论**：现在的状态是"**技术链路通了，管理制度没建**"。10 项里 3 项 🟡、6 项 ❌。继续加技术组件的边际收益已经很低，缺的是**契约和证据**。

---

## 2. 路线：E1 → E4，四段，按"解除阻塞顺序"排

### E1 · 准入与契约（1–2 天）— 让改动有门槛

| 动作 | 具体做法 | 验收证据 |
|---|---|---|
| E1.1 ✅ **已完成 2026-10-31 18:25** | main 保护规则：`enable_status_check=true`，contexts=`backend*`/`frontend*`/`go*`（**glob 通配**，兼容 `(push)` 与 `(pull_request)` 后缀），`block_on_outdated_branch=true`，`required_approvals=0` | API 回读 + 探针 PR 合并门实测 |
| E1.2 PR 模板 | `.gitea/pull_request_template.md`：改了什么 / 影响哪些模块 / 回滚方式 / 是否含 schema 变更 | 新开 PR 自动带出 |
| E1.3 CODEOWNERS | `.gitea/CODEOWNERS`：`script/docker/` `sql/` `.github/workflows/` 归 `mag` 强制 review | 改 CI 配置时提示评审 |
| E1.4 合并策略收敛 | 只允许 squash merge，禁止 merge commit（保持 main 线性，便于 `git bisect` 与回滚定位） | 仓库设置截图 |
| E1.5 部署前置校验 | `deploy` job 第一步断言：`git describe --tags --exact-match` 存在才继续（配合 E2.1） | 非 tag 的 main push 部署失败并给明确原因 |

**为什么 E1 排第一**：零代码风险，且是后面所有工作的前提——没有准入门槛，E2/E3 的"版本可追溯"随时会被一次手滑覆盖。

**红线**：`deploy` 绝不能进必需检查列表。它 `if: push && main`，PR 场景永远不跑，加进去等于永久 pending。

---

### E2 · 版本契约与制品（2–3 天）— 让"生产跑的是什么"可回答

| 动作 | 具体做法 | 验收证据 |
|---|---|---|
| E2.1 语义化 tag | 发布即 `git tag -a v1.2.0 -m "..."`；CI 已支持 `tags: ['v*']` 触发 | `git tag` 有内容；run 由 tag 触发 |
| E2.2 registry 恢复 | 部署时 `docker tag` + `docker push` 到 `mag-registry:5000`，tag 用版本号而非 sha | `_catalog` 非空；能从 registry `pull` 回指定版本 |
| E2.3 retention | `registry_retention.ps1` 已存在，接入计划任务，保留最近 10 个版本 + 所有 tag 版本 | 磁盘不再单调增长 |
| E2.4 账本扩字段 | `deploy_history.jsonl` 增 `prev_version` / `duration` / `commits[]` / `image_digest` / `operator` | 任取一条记录能还原"从哪个版本到哪个版本、含哪些提交、谁操作" |
| E2.5 `.dockerignore` | 每个构建上下文补齐，避免把 `mag-v2/` 的 9794 个文件全塞进 daemon | 构建耗时下降，镜像层可解释 |
| E2.6 release note | tag 触发时按 commit 前缀（feat/fix/chore）生成，落到 Gitea Release | 每个 tag 有变更说明 |

**完成标志**：给定 `v1.2.0`，三条命令内能回答：它包含哪些提交（`git log v1.1.0..v1.2.0`）、镜像 digest（账本）、能否拉回（registry）。

---

### E3 · 可恢复（2–3 天）— 让"坏了能兜住"变成数字

| 动作 | 具体做法 | 验收证据 |
|---|---|---|
| E3.1 ✅ **已完成 2026-10-31 20:13** | deploy 在 `up` 前对 9 库快照（复用 `backup_data.ps1`，fail-closed），账本带 `snap=<stamp>`；E2E 实测：快照 9 库全非空（ry-vue 864KB / mag_knowledge 1.7MB），残缺 env 被前置校验拦截 = 快照失败路径有效。**数据卷文件未覆盖** | 账本 `note` 带 `snap=` |
| E3.2 ✅ **已完成 2026-10-31 20:00** | `mag-data-backup` 计划任务已注册（每日 03:00，`-Keep 14`，State=Ready，NextRun=11-01 03:00）；当日手动备份 9 库全非空（ry-vue 864KB / mag_knowledge 1.7MB / mag_tele 841KB 等），并用 `drill_restore_sidecar.ps1` 验了一次真恢复：MySQL 侧车库 102 表 + sys_user=4，PostGIS 扩展+6 表，演练库已清理，生产未动 | 任务 Ready + 演练 log |
| E3.3 ✅ **基础版完成 2026-10-31 20:10** | `scripts/smoke_test.ps1`：8 条阻塞（服务/前端/GeoServer/MQTT/数据层/Redis）+ 3 条观察（面板/registry/gitea，WARN 不阻塞）；实测 8/8 全绿、假端口命中 FAIL 且 exit=1。**业务级冒烟（登录/token/设备列表/遥测）仍待做** | 一个命令输出 PASS/FAIL，exit code 可进 CI |
| E3.4 ✅ **完成 2026-10-31 20:13** | deploy 健康闸门后跑冒烟，失败走与健康闸门同一条自动回滚路径（回滚代码此前已实测）；`-SkipSmoke`/`-SkipSnapshot` 可跳过；E2E 实测 `sha-9b80c24` 全链路：快照→up→健康→冒烟 8/8→账本 ok | 账本 deploy ok 带 snap= |
| E3.5 RTO/RPO 声明 | 现在可以写实话：RPO=24h（日备份）/ **部署场景 RPO≈0（部署前快照）**、RTO=30min（镜像回滚）+ 快照还原时间未实测 | 文档有数字，演练能对上 |
| E3.6 清 `.bak` | 删 `V1__baseline_schema.sql.bak`，迁移目录只留 Flyway 认识的 | `flyway validate` 干净 |

**完成标志**：故意部署一个坏版本，全流程 10 分钟内自动回到上一版，且数据库有当日快照。A2/A3 由 ❌ 转 ✔。

---

### E4 · 可交付、可运营（1–2 周，与日常开发并行）

| 动作 | 具体做法 | 验收证据 |
|---|---|---|
| E4.1 交付包标准化 | `export_bundle.ps1` 产出：镜像 tar + compose + `.env.template` + `SHA256SUMS` + 安装手册 + 验收清单 | 第三方按手册在干净机器装起来 |
| E4.2 告警闭环 | 加 Alertmanager（或直接让 Prometheus 走 webhook 到企业微信/邮件），先接 3 条：容器 unhealthy / 部署失败 / 磁盘 >85% | 拔一个容器 → 5 分钟内收到通知 |
| E4.3 观察窗口 | 部署后 5 分钟观察期，期间错误率超阈值自动标记"部署可疑"并提示回滚 | 账本记录观察结果 |
| E4.4 权限分层 | 至少两个账号：`ci-bot`（只能跑 CI）、`ops`（能部署）；token 定期轮换 | 用 `ci-bot` 尝试改 main 被拒 |
| E4.5 runner 常驻 | 计划任务 `AtStartup` 托管 runner，落盘日志，离线告警 | 重启机器后 runner 自动 online |
| E4.6 演练制度 | 每季度一次：回滚演练 + 从备份恢复演练 + 记录归档 | 一年 4 条记录 |

**完成标志**：交付方和被交付方能各自独立完成一次"装—验—坏—回—恢复"。

---

## 3. 未来 7 个工作日的执行序（按依赖，不按重要性）

| 天 | 主任务 | 依赖 | 产出 |
|---|---|---|---|
| D1 | E1.2–E1.4（PR 模板 / CODEOWNERS / 合并策略） | E1.1 ✅ | 准入门槛完整 |
| D2 | E2.1 + E2.2（第一个 tag `v1.0.0` + registry push） | 无 | 制品可拉回 |
| D3 | E2.4 + E2.6（账本扩字段 + release note） | D2 | 版本可追溯 |
| D4 | E3.1 + E3.2（部署前快照 + 备份任务装好） | 无 | 数据有退路 |
| D5 | E3.3（冒烟 8 条） | 无 | 有客观判据 |
| D6 | E3.4（冒烟接部署 + 自动回滚） | D4 D5 | A2/A3 转 ✔ |
| D7 | 全链路演练 + 文档收口 | D1–D6 | 验收报告 |

**排期原则**：D2 和 D4 并行度最高且互不依赖，若只有一个人做，先做 D4（数据比版本更不可逆）。

---

## 4. 企业级验收要交什么（交付物清单）

客户/接手方真正会要的东西，按被索要频率排序：

1. **部署手册**：从裸机到可访问，含依赖、端口、目录、账号初始化
2. **验收清单**：可勾选的 30–50 条功能点
3. **版本说明**：每个版本的变更 + 已知问题
4. **备份恢复手册**：备份在哪、怎么恢复、恢复要多久
5. **回滚手册**：一条命令回上一版，以及回不去时怎么办
6. **架构与端口图**：30 个容器谁依赖谁
7. **安全说明**：默认口令、必须改的配置、token 存放位置
8. **SHA256 校验清单**：离线包完整性

现在只有第 6 项（`ARCHITECTURE.md`）和第 1 项的雏形（`DEPLOY_*.md`）。**这是"技术做完了但交付不出去"的典型缺口。**

---

## 5. 红线：这些不要做

| 不要做 | 原因 |
|---|---|
| 上 K8s / Argo CD | 交付形态是离线导出包 + 单机栈，运维成本远超收益 |
| 蓝绿 / 金丝雀 | 无第二套资源、nginx 单地址 upstream，做不了真流量切分 |
| 多副本高可用 | 与产品定位冲突；数据库单份是硬约束，应用多副本只解决"半个问题" |
| 引入 Jenkins / GitLab CI | 现有 Gitea Actions 已覆盖四段闸门，替换是纯成本 |
| cosign / SBOM | 内网离线，供应链攻击面小，优先级低于备份与冒烟 |
| 为了让"看起来企业级"而加中间件 | 每加一个组件，交付现场就多一个故障点和一个要培训的东西 |

---

## 6. 与既有文档的关系

| 文档 | 回答什么 |
|---|---|
| `ARCHITECTURE.md` | 系统长什么样 |
| `CICD_MODULE_MAP_AND_RISKS.md` | 模块与提交的对应关系、R1–R9 风险 |
| `CICD_RELEASE_READINESS.md` | 现在离"可控"还差几步（W1–W7 工作项） |
| **本文** | 从"可控"到"可交接"要补什么（E1–E4 阶段） |

W 编号是**工作项**，E 编号是**阶段**。E1 包含 W5.2，E2 包含 W1.1–W1.6，E3 包含 W3.x + W4.x，E4 包含 W2/W6/W7。
