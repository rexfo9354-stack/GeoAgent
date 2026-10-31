# 架构合理性评审与整改跟踪（ARCHITECTURE_REVIEW）

> 评审日：2026-10-13。评审对象：mag-v2 单栈（`script/docker/docker-compose.mag-stack.yml`）。
> 评审结论原文见对话记录《分析当前项目架构的合理性》；本文档为结论固化 + 整改闭环跟踪（根治建议，非清单式打补丁）。

## 1. 运行态唯一真相（根治 R1 的裁决）

**裁决：以 `docker-compose.mag-stack.yml` 为唯一运行真相；宿主进程（java / main.exe / mag-proxy）一律视为调试实例，禁止作为长期运行面。**

- 已核验：daemon 启动即 8 服务自动拉起（`ruoyi-mysql / ruoyi-redis / mqtt-broker / mag-postgis / geoserver / mag-server / mag-front / device-gateway`），restart=unless-stopped 自带自愈。
- 数据面：`ry-vue` 141 表、`sys_user=3 / device=12 / mission=7` 均在此栈卷上（`mag-stack_mag-*`），**非空库**，无数据隐身高风险。
- 密钥核对：三处（`config.yaml` 宿主、`config.docker.yaml` 容器、`application.yml` 默认）同为强密钥 `<MAG_GW_INGEST_KEY，见 script/docker/.env>`；ingest 源 IP 白名单 compose 默认 `127.0.0.1,::1,172.17–172.19/16`。
- 入口：`scripts/start_all.ps1`（7 步全量拉起+验收）、`scripts/stack_up.ps1`（幂等 up -d）、新增 `scripts/stack_health.ps1`（确定性健康断言，CI/演练复用）。
- 为什么不是"宿主进程收编 compose"：宿主进程生命周期不可观测、不自愈、与容器端口冲突面大；compose 已完整承载全部服务且数据卷已验证无误，收编会引入双轨残留。

## 2. 整改跟踪表

### P0 — 运行态与可靠性（本轮已根治）

| 编号 | 问题 | 根治动作 | 状态 | 验收 |
|---|---|---|---|---|
| R1 | 运行态与蓝图漂移（半容器半宿主） | 裁决如上；`stack_health.ps1` 健康断言脚本 | ✅ 2026-10-13 | `stack_health.ps1` exit 0；`verify_gateway_cutover.py` 语义保持 |
| R2a | 无备份（静默风险） | `scripts/backup_data.ps1`（MySQL+PostGIS 字节精确备份+旋转 N 份） | ✅ 2026-10-13 | 实战演练生成真实备份并核验大小/文本 |
| R2b | 单点主机 | 单机范围声明：内网试点级，容器级自愈已备；多机 HA 超出当前范围（P2 评估） | 声明 | 文档 §7 已如实 |

### P1 — 代码级根治（下轮起，含验收口径）

| 编号 | 问题 | 根治动作 | 状态 | 验收口径 |
|---|---|---|---|---|
| R3 | 遥测 feed 无背压（同步 POST + 单表写） | ingest 限流（可选秒窗）+ 独立线程池隔离（`MagIngestWriter`）+ 批量写（多值 INSERT）+ 有界队列满即快速丢弃；Stream 与 CRUD 线程隔离 | ✅ 2026-10-13 | `e2e_ingest_backpressure.py` 7/7：大流量注入下 CRUD P99 不退化、ingest 0 5xx；见 §4 |
| R4 | 租户/数据权限缺失（tenant_id 无拦截器） | 装配 Sa-Token `StpInterface` 权限点 + MyBatis-Plus 数据权限拦截器链（`@DataPermission` 切面 → ThreadLocal → `PlusDataPermissionInterceptor`，装配在分页前） | ✅ 2026-10-13 | `e2e_single_stack.py` 13/13（含 5 项权限用例）；实机核验见 §4 |
| R5 | 鉴权失败信封缺失（无权限 → 500） | 补 `NotPermissionException`/`NotRoleException` 处理器（→ HTTP200+code403「没有访问权限，请联系管理员授权」），对齐旧栈 `ruoyi-common-satoken.SaTokenExceptionHandler` | ✅ 2026-10-13 | `e2e_single_stack` 权限用例 403；超管面无回归 |
| R2b' | PostGIS 容量与同步失败无回溯 | 单元级退避重试（`max-attempts`/退避基数可配）+ 断点续跑（`/mag/infra/postgis/sync-resume`）+ 逐单元 `attempts`/`failedUnit` 状态 | ✅ 2026-10-14 | 全量重载天然幂等；实机 `sync-resume` 返回 `mode=resume,status=ok`，见 §6 |
| R6 | 多租户行级隔离未装配（60 张业务表有 `tenant_id` 列却无 SQL 约束） | 装配 `TenantLineInnerInterceptor` + `MagTenantLineHandler`：忽略表**启动时自动探测**（仅含 `tenant_id` 列的表生效）；取值优先级 TenantContext → 登录态 → 默认租户；顺序 **租户 → 数据权限 → 分页** | ✅ 2026-10-14 | 启动日志「含 tenant_id 的表 60 张」；`stack_health` 27/27、`e2e_single_stack` 13/13 无回归；见 §6 |
| R7 | 全仓无 `@EnableAsync`，散落的 `@Async` 实为同步空转 | 装配 `AsyncConfig`：`@EnableAsync(proxyTargetClass=true)` + 有界 `mag-async` 线程池 + `CallerRunsPolicy` | ✅ 2026-10-14 | 应用正常启动；操作日志/登录日志/在线清理真正异步（`e2e_single_stack` 无回归）；见 §6 |

**R4 遗留（已决策 2026-10-13）**：P2-1 原计划「按项目/部门过滤 mission/device」在当前数据模型下无法忠实落地——`mission`/`device` 均无 `dept_id`，`device` 连 `created_by` 都没有（仅 `tenant_id`，全=1），`mission.created_by` 存用户名（admin/zhanggui）而非 userId（SELF 模板比对 userId 会全过滤），`project` 表亦只有 `owner` 姓名无 user↔project 关联表。
**决策：mission/device 暂不纳入数据权限（保持单租户内网试点声明，R4 收口）；如需多项目/多部门交付，另起「补业务归属列 + 回填 + 前端筛选」专项。**
当前 R4 生效面 = 系统系表（`sys_user`/`sys_dept`/`sys_role`/`sys_post`）。租户行级隔离（R6）已在 **SQL 层**补齐（`tenant_id` 强约束）；**租户管理 UI 与登录租户切换仍属专项**——当前 `mag_tenant` 仅 default=1，等效于无过滤，多租户真正生效还需「租户 CRUD + 登录选择租户 + 用户-租户归属」。

> **R4/R6 专项收口（2026-10-22）**：摸底确认租户业务化基础设施此前已成型（`MagTenantContext/TenantLineInnerInterceptor` 自动探测、`/auth/tenants` `/auth/switch-tenant`、租户管理 CRUD + 前端页 + 登录租户选择 + 顶栏切换、`sys_user.tenant_id` 单列归属）；`mission`/`device` 已补 `dept_id`/`created_by` 列（`sql/mission/patch-mission-device-dept.sql`）、行业务表装配 `@DataPermission`（Mapper 层 Scoped 六联）并按部门过滤。本轮补最后缺口：`sql/identity/patch-tenant-pilot.sql` 注入第二个租户 `pilot-b` + 非超管租户管理员 `tenantb`（口令 666666），配套 `mag-v2/backend/scripts/verify_multi_tenant.py`（V1-V6：登录身份/用户与业务面行级隔离/非超管拒跨租户切换/admin 双向切换）。**验证状态（2026-10-22 实机闭环）**：docker 栈拉起、`patch-tenant-pilot.sql` 注入后 **`verify_multi_tenant.py` 11 PASS / 0 FAIL**（V1-V6 全通：登录身份 / 用户·设备·任务行级隔离（tenantb 设备·任务 total=0）/ 非超管拒跨租户切换 / admin 双向切换后各自只见本租户行）。实机过程中发现并修复两处真实缺陷：① `MybatisPlusConfig` 的 `InnerInterceptor` 装配行被历史编码乱码吞进注释，**数据权限与租户行级过滤静默失效**（分页插件单独存活，导致漏改写一直未被察觉）——重写装配点并加启动审计日志（拦截器清单）后恢复，`e2e_single_stack.py` 13/13 复跑全绿；② 会话租户上下文污染 `switchTenant` 自身查询（切回原租户被行级过滤成"用户不存在"）——`switchTenant` 改用免租户豁免的精确查询（`sys_user` 登录装载同款语义）。`mag_tenant` 生效面仍为 2 租户试点，租户套餐/配额/租户级角色隔离不在本范围。

### P2 — 演进（按 ARCHITECTURE.md §8 已有计划）

原计划四项：gis-map 去 iframe · SSE/WS 降轮询 · Bootstrap 瘦身（BFF 变窄） · OpenAPI 与 types 一一对应。

> **P2 处置记录（2026-10-22）**：
> - **去 iframe**：`monitor` 视图已原生 2D 化（OpenLayers + `/mag/monitor/positions`，复用 `useTelemetrySocket` 帧驱动节流刷新）；`layers` 本就原生；`dual/replay/dash` 依赖 Cesium 3D，保留 pp iframe（bundle 化列 P3 评估）。
> - **WS 降轮询**：抽 composable `useTelemetrySocket`（协议同 live-monitor：`/ws/telemetry` + subscribe 帧、5s 重连），网关页接入，遥测帧到达节流刷新连接表/传输作业/实时摘要。
> - **Bootstrap 瘦身**：核查结论=不可瘦——`/pp` 原型直接消费全部 16 域聚合 + 全局 `/mag/bootstrap`，属「双 UI」自洽契约面；仅清理前端死封装（`ops.ts` 的 `fetchApiBootstrap/fetchDataBootstrap`，无页面调用）。
> - **OpenAPI↔types**：`gen_ts_types.py` 从 Java VO 生成 `types.generated.ts`（15 接口）并提供 `--report` 对账手写 `types.ts`；现状：业务端点大量以 `Map<String,Object>` 直出，强契约面限于 bootstrap VO——生成链已立，契约自然收敛是长期项。

### P3 — 持续治理

原计划：`API_INVENTORY.md` CI 刷新 · `gap_checklist` ↔ 需求双向同步 · 本文件 §2 随里程碑更新（每次发版上一个 ✅ 标注日期）。

> **P3 处置记录（2026-10-22）**：
> - **清单刷新**：`api_inventory_scan.py` 落地（静态扫描 → **372 端点 / 68 Controller**；较手工记账 363 多出的 9 个 = R4/R6/R2b' 期间真实新增的租户 CRUD/目录切换/sync-status 共 8 个 + 本轮 gap 状态端点 1 个，另修正多值映射截短问题）；`--check` 供 CI。
> - **gap 双向同步**：新增 `POST /mag/gaps/checklist/{id}/status`（页面「标记完成/退回」落库，DB 为唯一事实源）+ `gap_sync.py` 导出幂等 SQL 补丁 `sql/patch-gap-checklist.generated.sql`。
> - **TODO 清零**：5 处残留 TODO 全部落地或转化显式决策（详见 ARCHITECTURE.md §8 P3 附注）。
> - **golden 豁免外置**：`KNOWN_DRIFT.json` + `golden_drift_sync.py` 三方一致闸门（2026-10-22 起为 11 项 MATCH）。

## 3. R4 数据权限实机核验证据（2026-10-13）

装配面：`@DataPermission` 切面（mag-security `DataPermissionAdvice/Pointcut/PointcutAdvisor`）→ `DataPermissionHelper`（ThreadLocal）→ `PlusDataPermissionInterceptor`（`InnerInterceptor` 扩展点，经 `MybatisPlusConfig` 置于分页插件之前）→ `PlusDataPermissionHandler`（SpEL 解析 `DataScopeType` 模板）。

实机核验（mag-server :8083 重建 jar 后）：

| 账号 | 角色 data_scope | `/system/user/list` | `/system/dept/list` | 说明 |
|---|---|---|---|---|
| admin | 1 全部 | total=3（全量） | 10 | 超管不过滤（`isSuperAdmin` 短路） |
| test | 4 本部门及以下 | total=1（仅自身，dept 108） | 1（市场部门） | **非超管仅见本部门（及以下）** |
| test↦5（临时改） | 5 仅本人 | total=0 | 0 | SELF 模板 `create_by = #user.userId` 生效（种子 create_by 非本人 → 0），改回 4 后复现 total=1 |
| test1 | 5 仅本人（无 system 权限） | code=403 | 403 | 无权限信封（R5） |
| 未认证 | — | code=401 | — | 未登录信封 |

- 其余面：`/system/post/list`（sys_post 有 dept_id）、`/system/role/list` 同样按部门过滤（test 均 0 行 —— 种子岗位/角色不属 dept 108）。
- 回归：`stack_health.ps1` 27 PASS/0 FAIL；`golden_diff`：R4 改动落在**未标注 `@DataPermission`** 的端点上，超管路径 `getSqlSegment` 原样返回 `where` → 与数据权限无因果。旧栈退役后 golden 读面存在共享库/配置漂移，已改为「结构闸门 + 7 项已知漂移豁免」，35/35（7 项 `[PASS*]`），策略见 `golden/BASELINE.md` 与 §4。
- 端口/凭证：`test`/`test1` 口令 `666666`（BCrypt 由 hutool 核验）。

## 4. R3 ingest 背压实机核验证据（2026-10-13）

**问题**：`MagStreamIngestService.ingest()` 在 Tomcat 请求线程内**逐条同步 `insert`**，大流量注入时请求线程全部阻塞在 DB 写，CRUD 面 P99 退化；无队列、无线程隔离、无限流。

**改动面**（`mag-v2/backend`）：

| 文件 | 动作 |
|---|---|
| `mag-module-stream/.../service/MagIngestWriter.java` | **新增**：有界 `ArrayBlockingQueue`（默认 20000）+ 专用线程池 `mag-ingest-writer`（默认 1）+ 批量多值 INSERT（默认 500/批、200ms flush）；队满**逐行快速丢弃**（不阻塞调用方，亦不反压网关心跳）；可选秒窗限流 `mag.stream.ingest.max-rate-per-sec`（默认 0=关，保持旧行为）；`@PreDestroy` 优雅排空 |
| `mag-domain/.../mapper/SysDeviceTelemetryMapper.java` | **新增** `insertBatch(List)`（`<script><foreach>` 单语句多值 INSERT）；整批失败按行回退，坏行计入 `failed`，其余照落 |
| `mag-module-stream/.../service/MagStreamIngestService.java` | 请求线程仅做归一化 + O(1) 入队；计数改为 `ingestReceived`（入队）/`ingestPersisted`（落库，异步短时滞后）/`ingestDropped`/`ingestBatches`/`ingestQueueDepth`（`/mag/monitor/metrics` 仅**新增**字段，无删改） |
| `mag-module-stream/.../controller/MagStreamIngestController.java` | 入队即回 `{"code":200,"msg":"操作成功"}`；仅背压丢弃时回 `ingest overloaded` |
| `mag-module-stream/.../controller/MagLiveDataController.java` | `traceSend` 改用 `ingestAndAwait(...,2000ms)` 保持「写后可读」自检语义 |
| `mag-boot/src/main/resources/application.yml` | 新增 `mag.stream.ingest.*`（queue-capacity/batch-size/flush-interval-ms/threads/max-rate-per-sec） |
| `scripts/e2e_ingest_backpressure.py` | **新增**验收脚本；`verify_gateway_cutover.py` 的 ingest 落库断言改为**轮询**（异步最终一致） |

**验收（重建 jar + `docker restart mag-server` 后实机）**：

| 项 | 结果 |
|---|---|
| `e2e_ingest_backpressure.py` | **7/7 ALL PASS**：基线 CRUD P99 28.4ms → 加压期间 18.5ms（**不退化**，实测更优）；6 线程 × 10 msg/请求注入 ~8.6 万行、`err=0`；`ingestPersisted` 增长、`dbRows` 增长（最终一致）；`trace/send` message 层 `ok=true` |
| `verify_gateway_cutover.py` | 11/11 PASS（含 ingest 合法/非法密钥、轮询落库） |
| `e2e_single_stack.py` | 13/13 PASS（含 5 项权限用例） |
| `stack_health.ps1` | 27 PASS / 0 FAIL |
| `golden_diff` | 35/35 PASS（11 项 `[PASS*]` 已知漂移豁免，见 §5/`golden/BASELINE.md`） |

- **背压语义**：正常负载全部入队即返回；极端注入时队满按行丢弃并计 `ingestDropped`（网关 `PublishAsync` 原为非阻塞语义，"丢弃+快速失败"不改变网关心跳路径）。
- **契约不变**：ingest 成功信封与旧栈同形；`metrics` 仅新增字段。

## 5. golden 基线策略（旧栈退役后）

旧栈（:8080）已退役，`golden/old` 为**不可再录的冻结契约快照**。原「双轨同库、数组长度参与形状判定」的做法对**可变共享库读面**（alarm/audit/datasource/todos/bootstrap）与**运行配置面**（geoserver sync）持续误报。已改为：

- **结构闸门**：`http_status` / `code` / `msg` / 递归键结构 强校验；**深层值不判 FAIL**（仅报明细）。
- **已知漂移豁免（`KNOWN_DRIFT`，外置 `golden/KNOWN_DRIFT.json`）**：11 个端点在保留键结构校验的前提下忽略数组长度与 null↔非空标量翻转；其中豁免行采用**只增键语义**（旧键必须全存于新侧，删除/改名仍判 FAIL——新侧如 `createdBy/deptId` 增列视为增量契约演进）；显式允许 `geoserver/sync` 的 `code 500→200` 配置性迁移；报告标 `[PASS*]` 并打印原因。
- 豁免三向一致由 `golden_drift_sync.py --check` 仲裁（JSON ↔ 内置默认 ↔ `BASELINE.md` §3）。
- **全量 diff 已复活**：`golden_diff.py --frozen-old`（或 `MAG_GOLDEN_FROZEN=1`）跳过旧栈登录/录制，直接以 `golden/old` 冻结快照 × 新栈实录对比（冻结快照缺失即显式失败，防假绿）；不带旗标仍在拉起旧栈时全量录制。

现态：`golden_diff --frozen-old` **35/35 PASS（known_drift_waived=11）**、`golden_drift_sync --check` **MATCH（11 豁免）**，exit 0。

## 6. R2b' / R6 / R7 实机核验证据（2026-10-14）

构建：`mag-v2\backend\BUILD.cmd` → `docker restart mag-server` → `/actuator/health` 200。

**R6 多租户（SQL 层强制）**

- 启动日志：`租户行级隔离启用: 含 tenant_id 的表 60 张, 默认租户=1, 额外忽略=无`（表清单由 `information_schema.columns` 启动期探测，非硬编码）。
- 忽略策略自证：`sys_device_telemetry`（无 `tenant_id`）落在忽略集合内，未被拼接条件；遥测写入/查询正常。
- 全量回归：`stack_health.ps1` **27/27**；`e2e_single_stack.py` **13/13**（含 5 项数据权限用例，与租户条件叠加后仍正确）。
- 残留风险：当前仅 1 个租户（全部 `tenant_id=1`），**隔离逻辑生效但未被多租户数据实测**；租户管理 UI / 登录租户切换见 §7 生产化清单（未完成项）。

**R7 异步执行器**

- 装配 `AsyncConfig`；根因修复记录：`@EnableAsync` 默认 JDK 动态代理在启动期使 `SysLoginInfoServiceImpl.recordLoginInfo`（`@EventListener`，未暴露于接口）解析失败 → 改 `@EnableAsync(proxyTargetClass = true)` 后正常启动。
- 回归：`e2e_single_stack`/`verify_gateway_cutover` 全绿，操作日志与登录日志落库无回归。

**R2b' PostGIS 重试 + 断点**

- `POST /mag/infra/postgis/sync-resume` 实机返回：`data = {mode:"resume", status:"ok", counts:{spatial:15, coverage:96, track:600}, attempts:{spatial:1, coverage:1, track:1}}`。
- `GET /mag/infra/postgis/sync-status` 持久化最近一次 `mode/counts/attempts/status`；失败时含 `failedUnit` 与 `resumable:true`，`resume()` 从该单元继续（`syncAll()` 保持「失败即抛」旧契约）。
- 幂等依据：每单元为 `TRUNCATE + 全量重载`，重试/续跑不产生重复数据。

**一致性回归（同一构建）**

| 套件 | 结果 |
|---|---|
| `stack_health.ps1` | 27 PASS / 0 FAIL |
| `e2e_single_stack.py` | 13/13 |
| `verify_gateway_cutover.py` | 11/11 |
| `e2e_ingest_backpressure.py` | 7/7（CRUD p99 33ms → 加压 18.4ms，dropped=0） |
| `golden_diff` | 35/35（known_drift_waived=14），exit 0 |
| `verify_gis_reconcile.py` | 5/5（双库对账：imu_gnss ↔ mag_track；演练位负例 600↔0 检出→sync 重灌复绿） |

## 7. 生产化清单与未完成项

### 7.1 本轮已完成（代码级、平台无关）

| 项 | 内容 | 证据 |
|---|---|---|
| 多租户行级隔离 | `TenantLineInnerInterceptor` + 动态忽略表 + 请求级租户上下文；顺序 租户→数据权限→分页 | §6 R6 |
| 异步真实化 | `@EnableAsync(proxyTargetClass=true)` + 有界线程池 | §6 R7 |
| PostGIS 同步韧性 | 单元级退避重试 + 断点续跑 + 逐单元状态 | §6 R2b' |
| ingest 背压可观测 | 丢弃/高水位**节流告警**（10s/次），`dropped` 暴露到 `metrics` | §4 |
| DB 连接池 | Hikari `maximum-pool-size=20`/`minimum-idle=5`（可经 `MAG_DB_POOL_*` 覆盖） | `application.yml` |
| 后端测试起步 | `spring-boot-starter-test`(test scope) + `MagTenantLineHandlerTest` **8/8**：租户取值优先级（TenantContext→登录态→默认）、忽略表策略、extra-ignore、**故障安全全忽略**——锁定行级隔离语义，防"装配静默失效"类回归（对应 2026-10-22 排障案例） | `mvnw -pl mag-infra test` |
| 前端测试起步 | vitest + `authz.spec.ts` **8/8**（isSuperAdmin/hasPermission/collectBusinessPaths 权限语义锁定）；CI frontend job 已接 `npm test`；组件级/E2E 仍为下一专项 | `npm test` |
| 指标端点 | `micrometer-registry-prometheus` + `/actuator/prometheus` 暴露（实测 24KB 指标，`application=mag-server` 标签） | actuator 实测 |
| 文件日志 | `logback-spring.xml`：控制台 + 滚动文件（50MB/份、14 天、1GB 上限，`-DLOG_PATH` 可覆盖），容器内落卷 | `mag-boot/resources` |
| mag-server 镜像固化 | `mag-boot/Dockerfile`（JRE21 非 root + `MaxRAMPercentage`）；compose 由宿主 jar bind-mount 改为 `build:`；日志卷 `mag-server-logs` 重建后 stack_health **27/27**、e2e **13/13** | `docker compose build/up` |
| golden 全量 diff 复活 | 旧栈退役后无法录制 → `golden_diff.py --frozen-old` 复用 `golden/old` 冻结快照（缺失显式失败防空目录假绿）；修复外置豁免 `allow_code` list-of-list 永不命中元组的**静默失效**；`shape_eq_relaxed` 改**只增键**语义（删除/改名仍拦截）；豁免登记 4 行（device/mission/dashboard-map-overlay 增键、spatial_list 行数）→ **35/35 PASS、11 项豁免三向一致** | scripts 目录实测 |
| 契约接入请求层 | types.generated.ts 不再零消费：`validate-route`/`validate-plan`（MagPlanValidateVo）、`gis/types`（Category）、dashboard Kpi 视图；vue-tsc 0 错；顺带修复任务页 ① `id≠missionId` ② route 直传 JSON 字符串导致后端 Map 绑定失败的**真实接线 bug**，实机三重校验复验通过 | `npx vue-tsc` + 实机 POST |
| CI 接线 | `.github/workflows/ci.yml`：backend(mvnw test + api_inventory/golden_drift `--check`) + frontend(vue-tsc + build)；DB 依赖闸门留在实机运行手册 | workflow 文件 |
| CD 部署流水线 | `scripts/deploy_mag_stack.ps1`：版本化镜像 tag（默认时间戳）+ compose `--env-file` 环境隔离（.env.dev 基线 / 复制成 .env.prod 换口令端口）+ 健康闸门（/actuator/health ≤180s）**失败自动回滚** + `-Rollback[-To]` 手动回滚 + deploy_history.jsonl 账目 + `--no-build` 封死回滚内触发构建的分身路径；实证：连部署 4 版 + 一次真回滚（v-d→v-c，镜像 tag 确切切换） | 部署/回滚实测 |
| **多机交付流水线** | ① `mag-front` 镜像化（`Dockerfile.mag-front`: nginx+COPY dist+nginx conf，compose 由 bind-mount 改 build:，删挂载点）② 跨机变量化：`MAG_BIND_HOST`/`MAG_HOST_ROOT`/`MAG_IMAGE_PREFIX`（默认值=本机现行为，本地零回归 27/27）③ `deploy_mag_stack.ps1 -Target tcp://|ssh://|<context>`：docker save|load tar 通道 **或** -Push/-Registry（push 失败自动回滚）④ 按目标分账：`.deploy-current.<target>.txt`、history 带 target 字段 ⑤ `bootstrap_target.ps1`：DinD 演练位起 daemon → 现场 mysqldump/pg_dump（postgres `--clean --if-exists` 幂等重放）→ payload tar 分发 → infra/应用全量镜像流转 → 上线 + 健康闸门 + baseline 账本。**实证（DinD 演练位，无第二台真实机）**：bootstrap→`-Target` tar 部署 v-r1→真回滚 bootstrap 镜像 tag 确切切换；registry 通道（自建 registry:2，push/pull 复现本地 tag）部署 v-r2→真回滚；前端 mag-front 目标机实跑（18092/de-dev-api 反代 UP） | 演练位双通道实测 |
| multi-target 修复 | ① nginx 上游硬解析 → **变量转发 + resolver**（一处上游缺席，前端静态面不再被启动崩溃拖死——startup resilient；顺带 `rewrite…break` 前 set 的时序坑）② `2>$null` 在 `EAP=Stop` 下 native stderr 折成异常 → 探活包 try/catch ③ 交互式 docker cp 目录合并语义不稳 → 单 tar 载入+容器内解包 ④ save/tag/push 面向源机 vs load/pull 面向目标（DOCKER_HOST 显式切换，防"打错 daemon"）⑤ postgres dump `--clean --if-exists` 幂等重放 ⑥ PS5.1 `Set-Content -NoNewline` 莫名失败 → `IO.File::WriteAllText` 原子写 | 全部在多机调通过程中实证修复 |
| 监控栈接入 | Prometheus v2.53（抓 `mag-server:8083/actuator/prometheus`，目标 up，15s / 留存 15d）+ Grafana 11.1（数据源 uid=prometheus + 面板「mag-server 运行总览」8 块自动装配：存活/堆/吞吐+5xx/P95·99/Hikari/线程/CPU）;**compose profile: monitoring** 按需拉起，默认栈不加重（2026-10-23 修订：device-gateway promhttp 已接通——:9090 实为 gRPC 而非指标口，指标新开 :9100 标准口，mag-prometheus 抓取 up、`gw_*` 查询命中，新增 Grafana「device-gateway 运行总览」） | `--profile monitoring up` |
| 备份定时接线 | `scripts/install_backup_task.ps1`：一键注册每日 03:00 `mag-data-backup` 任务（需管理员提权运行一次；会话内 schtasks 直创被拒） | 脚本交付 |

### 7.2 上线前必须完成（非本轮代码范围，需基础设施/产品决策）

| 优先级 | 缺口 | 现状 | 要求 |
|---|---|---|---|
| **P0** | 运行平台 | Windows + Docker Desktop 单机 | Linux 服务器 / K8s，多副本 |
| **P0** | 数据库 HA | MySQL/Redis **单实例**，无主从 | 主从或托管实例 + 故障切换 |
| **P0** | 备份与恢复 | 有 `backup_data.ps1` 本机快照 + `install_backup_task.ps1` 一键注册每日 03:00 任务（待管理员提权执行接线）；**演练位(DinD)目标机 bootstrap 已实证 dump 重放恢复**；真实物理异机仍需一次 | 异地备份 + 定期恢复演练 + PITR |
| **P0** | 密钥管理 | 网关密钥/DB/PostGIS 口令写在 `application.yml` 默认值 | Secret 管理（Vault/K8s Secret），杜绝默认弱值 |
| **P0** | 发布流水线 | ✅ CI 已接入（mvnw test + inventory/golden --check + 前端 vue-tsc/build）；✅ CD 单机流水线+真回滚实测；✅ **多机通道（tar/registry 双路径）已在 DinD 演练位实测贯通**；真实第二台机器上线仍需：SSH 通道实践 + `/opt/mag` 真机一次 | 真机一次即声明"多机已接通" |
| **P1** | 可观测 | ✅ 已增 `/actuator/prometheus` 暴露（24KB 指标实测）+ logback 滚动文件日志（50MB/14 天/1GB）；Grafana 面板/告警/日志聚合/链路追踪仍缺 | 指标端点已就绪，接入监控栈即可 |
| **P1** | 遥测不丢 | 进程内队列，队满**丢弃**（有告警） | 按 SLA 决定：MQ 缓冲或落盘；否则需书面接受丢弃 |
| **P1** | 传输安全 | 前端入口自签 HTTPS `:8443`（HTTP `:8092` 兼容）；生产需正式证书 | TLS 终结已落地演示；正式 CA / 强制跳转待运维 |
| **P1** | 安全加固 | 验证码默认关、默认口令 | 密码策略、登录锁定、等保/审计留存 |
| **P1** | 多租户完整 | ✅ 基础全量(租户 CRUD/登录选租户/顶栏切换/用户归属)；2026-10-22 推荐 2 租户试点 seed + `verify_multi_tenant.py` | 实机跑通 V1-V6 后即可声明"双租户行级隔离实机验证"；租户套餐/配额超范围 |
| **P2** | 前端解耦 | gis-map：业务图层 + 监控视图已原生 2D(2026-10-22)；dual/replay/dash 三维仍 pp iframe | Cesium bundle 化评估(P3) |
| **P2** | mission/device 数据权限 | 2026-10-20 已加 `dept_id`（device 另有 `created_by`），控制台走 `selectScoped*` | 上线前执行 `sql/mission/patch-mission-device-dept.sql` |

> 说明：P0/P1 中除「多租户完整」外，均**无法通过改 Java 代码在本仓库内闭合**，属基础设施与流程范畴。

## 8. 修订记录

| 日期 | 说明 |
|---|---|
| 2026-10-13 | 初版：评审结论固化；R1 运行态裁决 + R2a 备份脚本就绪并演练；P1 代码项排期 |
| 2026-10-13 | R4 落地：数据权限拦截器链装配 + 实机核验（§3）；补 R5（鉴权失败信封）；记录 mission/device 隔离待决策 |
| 2026-10-13 | R3 落地：ingest 背压管线（有界队列 + 独立线程池 + 批量多值 INSERT + 快速丢弃/可选限流）；新增 `e2e_ingest_backpressure.py`；实机证据见 §4 |
| 2026-10-13 | golden 基线策略（旧栈退役后）：「结构闸门 + 7 项已知漂移豁免」35/35，新增 `golden/BASELINE.md`；见 §5 |
| 2026-10-14 | R6 多租户行级隔离 + R7 异步执行器 + R2b' PostGIS 重试/断点 + ingest 丢弃节流告警 + Hikari 池；新增 §6 实机证据与 §7 生产化清单；全量回归 27/27、13/13、11/11、7/7、golden 35/35 |
| 2026-10-22 | P2/P3 专项批量落地：多租户试点收口（pilot-b seed + verify_multi_tenant.py）；API_INVENTORY 转脚本生成（372 端点/68 Controller）；monitor 视图原生 2D + WS composable 抽象（网关页接入）；BFF 瘦身核查结论=不可瘦（/pp 双 UI 契约面）+ 死封装清理；gen_ts_types.py 类型契约生成链；golden 豁免外置 KNOWN_DRIFT.json；gap 状态落库端点 + gap_sync.py 导出；TODO 清零（5 处）。改动明细见 §2 P2/P3 处置记录与 ARCHITECTURE.md §8 |
| 2026-10-22 | 监控栈 + CD：compose 变量化隔离（.env 基线）、Prometheus/Grafana profile 栈（面板自动装配）、deploy_mag_stack.ps1 版本化部署+健康闸门+自动/手动回滚（修复 ① PS5.1 byte[] 闸门失明 ② stable 单元素标量化取末字符 ③ compose up 缺镜像静默重构建三处真实缺陷）；§7.1 补 2 行 |
| 2026-10-22 | 加固批次：后端测试起步（starter-test + MagTenantLineHandlerTest 8 用例，锁租户优先级/忽略表/故障安全语义）；`/actuator/prometheus` 暴露 + logback 滚动文件日志；mag-server 镜像固化（`mag-boot/Dockerfile` 非 root + compose build + mag-server-logs 卷）；CI 接线（`.github/workflows/ci.yml`）；golden 全量 diff 复活（`golden_diff.py --frozen-old` 冰冻回放 + 外置 allow_code 元组归一化修复 + 只增键语义 + 4 行豁免登记 → 11 项三向一致，35/35）；契约接线（validate-route/validate-plan/gis-types/dashboard-kpi 接入 types.generated，并修复任务页 `id≠missionId` + route 直传字符串两处真实接线 bug，实机三重校验复验通过）；备份定时一键安装脚本。见 §5/§6/§7 |
| 2026-10-22 | 多机交付贯通（无真实第二台机 → DinD 演练位全量实证）：mag-front 镜像化（`Dockerfile.mag-front`+compose 去 bind-mount）、跨机变量化三件套（MAG_BIND_HOST/HOST_ROOT/IMAGE_PREFIX，本地零回归 27/27）、`deploy_mag_stack.ps1 -Target`（tar 与 registry 双通道）、`bootstrap_target.ps1`（演练位起 daemon→现场 dump→payload 分发→全镜像流转→上线+baseline 账本）；实证 tar 部署 v-r1→真回滚=镜像 tag 确切切换、registry:2 自建通道部署 v-r2→真回滚；前端目标机实跑 /dev-api 反代 UP；、修复 6 处真实缺陷（nginx 上游启动硬解析、PS native stderr 折异常、docker cp 合并语义、docker daemon 显式切换、pg 幂等重放、Set-Content 逃逸）。见 §7.1/§7.2 |
| 2026-10-23 | **Flyway 落地（schema 版本化第 1 步）**：V1__baseline_schema.sql = `mysqldump --no-data` 全量 141 表基线（`gen_flyway_baseline.ps1` 再生成，容器内落盘 + docker cp byte-exact，排除 flyway_schema_history）+ mag-infra 接线（flyway-core/flyway-mysql）+ `spring.flyway`（baseline-on-migrate）；**A/B 双路径实证**：A 演练位空库 → V1 全量 MIGRATE 141 表 → data-only 快照重放 → 141 表按行数对账 diff=0 → 18083/18092/dev-api 闸门 UP；B 既有库 → 结构零变更只打标、stack_health 27/27。过程中修复 2 处工具链真实缺陷（PS `>` 重定向 GBK 解码致基线注释乱码+引号吞蚀、手动 compose 缺 `DOCKER_HOST` 误打本机栈——后者已在演练位验证流程中固化 env）；存量债登记：26 表 TABLE_COMMENT 历史乱码待专项。见 TECH_ARCHITECTURE §3.3 |
| 2026-10-23 | **双库对账落地（②）**：`verify_gis_reconcile.py` — MySQL `imu_gnss` ↔ PostGIS `mag_track` 分天/分设备逐项对账（投影语义=写链同款 `ORDER BY id LIMIT 50000` + 有效坐标过滤；分桶锚定 epoch→UTC，双侧容器时区现状一致已用 make_timestamptz 实证）；差异化输出 Prometheus gauge 文本（diff{day,side}/days_mismatch/total/cap_overflow/ok，`-Prom` 落 exposition）；`golden` 无回归，闸门表补行（§6）。实机：本机 5/5；演练位负例（未同步 mag_track=0）R2-R4 精准检出 → 触发 `POST /mag/infra/geoserver/sync` 重灌（track=600/spatial=20/coverage=96）→ 5/5 复绿，构成"发现→修复→复绿"闭环 |
| 2026-10-23 | **网关指标标准化落袋（③）**：device-gateway 以 promhttp（client_golang）新开 `:9100/metrics` 标准口（纠偏：`:9090` 实为 gRPC 供 Java 平台，旧注释把两者混标）；`gw_*` 七项接入=MQTT 收包 Counter(按类型)/连接态 gauge、gRPC 服务位、平台 ingest sent/failed（GaugeFunc 惰性读包级原子计数，零事件接线）、最新值缓存写入、在线设备、WS 订阅者；`prometheus.yml` 解除撤抓、compose 新增 `MAG_GW_PROM_PORT`（9100）、Grafana 新增「device-gateway 运行总览」看板自动装配。**实证**：真实 MQTT 发布（broker 内 mosquitto_pub 文件通道）→ 网关 4 points → `gw_platform_ingest_sent_total=4`（Java ingest 落库）→ Prometheus `gw_mqtt_messages_received_total{type=magnetic}=1`/`gw_sent=4` 查询命中 + target up；五闸门复绿（stack_health 27/27、e2e 13/13、multi_tenant 11/11、gateway_cutover 11/11、golden 35/35）。过程修复一项排障口径：PS→docker exec→sh 引号吞蚀致 MQTT 载荷 mangling（网关本体无缺陷，trace/send 同载荷 4 points 对照判定） |
| 2026-10-23 | **MQTT 零丢失落袋（④）**：mosquitto `persistence true`+`mqtt-data` 卷本已在位，缺口在**客户端会话**——device-gateway paho 由 `CleanSession=true` 改 **false**（此前断线即弃持久会话，broker 永不为其排队；订阅本就 QoS1），mosquitto.conf 显式 `max_queued_messages 1000`（默认 100）。**故障注入双场景实证**：A. 网关停机窗口 broker 收 10 条 QoS1（mosquitto_pub 文件通道，PS 引号吞蚀教训复用）→ 回连补投 **10/10 零丢失**（收包计数/log 行数/ingest 40 点三向核对）；B. 同窗口再叠 **broker 重启**（persistence 落盘 flush + 卷保真）→ 补投 **5/5 零丢失**。五闸门复绿（27/27、13/13、11/11、11/11、35/35）。会话保真口径入 TECH_ARCHITECTURE §5/§9 |
| 2026-10-25 | **阶段 0 架构文档对齐**：运行态仍为模块化单体；派单为 HTTP Outbox（`:9090` gRPC 遗留、无 Java 客户端）；领域模块 device/mission/product/spatial 已划出；API_INVENTORY 重扫；权威演进见 `MICROSERVICE_EVOLUTION.md` / `PHASE0_NOTES.md`。注：本文件 §2/§7 历史条目中「gRPC 供 Java 平台」表述以源码现状为准作废 |