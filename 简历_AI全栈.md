# 个人简历 · AI 全栈开发工程师

> 个人信息(姓名/电话/邮箱/城市/年限)按需替换【】;所有数字均可溯源,不虚构。

## 基本信息

**【姓名】** | 电话【 】 | 邮箱【 】 | 城市:【 】 | 【X】年经验
求职意向:**AI 全栈开发工程师** | 期望薪资 15-30K | 到岗:【一周内/随时】
GitHub/作品:【 】(单仓全栈交付:后端+接入网关+前端+运维脚本+自动化测试)

## 核心技能

- **Java / JVM**:Java 21,Spring Boot 3.3.5,Maven 多模块(10 模块防环体系),MyBatis-Plus 3.5.9;容器化 JVM 内存治理(容器感知 `-XX:MaxRAMPercentage=75` 限堆 + `ExitOnOutOfMemoryError` 快速失败、全栈 CPU 配额隔离),堆内存/线程/连接池指标接入 Grafana 面板定位内存与饱和
- **并发编程**:`@Async` 有界线程池(core 4 / max 16 / 队列 2000 + `CallerRunsPolicy` 背压回退 + 优雅停机排空 30s);CGLIB 与 JDK 代理的选型陷阱;三元 CAS 条件更新实现投递租约(多副本互斥);`ConcurrentHashMap + AtomicInteger` 并发安全 RPM 限流窗;Hikari 按角色分级池(server 10 / worker 5)
- **Spring 原理**:IOC/AOP 实战——`AsyncConfigurer` 统一装配异步执行器、`proxyTargetClass` 与代理类型选择、`@Transactional(rollbackFor)` + `@TransactionalEventListener(AFTER_COMMIT)` 事务后事件、MyBatis-Plus 拦截器链(`TenantLineInnerInterceptor` 60 表自动探测)、bean 命名避让(不覆盖默认 `RedisTemplate`,兼容 lock4j)
- **缓存与锁**:`@Cacheable`/`@CacheEvict` 成对失效治理;Caffeine 本地缓存(5min TTL)+ Redis 分布式缓存(Lock4j 8 处分布式锁覆盖流程发起/办理、字典维护、社交注册,acquireTimeout 5–10s);会话/Agent 记忆分 db 隔离
- **消息与可靠性**:MQTT QoS1 + `CleanSession=false` 持久会话 + broker persistence 跨重启保真;Outbox 本地消息表五态机 + 退避重试 + 租约认领幂等;批量多值 INSERT 削峰;可靠性指标 15s 采样 + 超阈告警
- **终端接入**:Go(GoFrame v2.10 + paho.mqtt)编写独立接入网关:强密钥鉴权、IP 白名单、进程内有界队列(批量落地 + 丢弃节流告警)、指数退避重连(5s→30s)
- **数据**:MySQL 8.4(业务库)、PostgreSQL 16 + PostGIS 3.4(时空库)、Redis 7(会话 db8 / 缓存)、GeoServer 2.25 发布 WMS/WFS;Flyway V1–V4 版本化迁移;联合索引按查询形态设计(`status,next_attempt_at` 到期扫描、`ts` 留存清理索引幂等创建);多租户行级隔离(60 表自动探测)
- **服务治理**:模块化单体起步 + 按写入权/故障隔离按需拆进程;限流(客户端 RPM)、有损降级(队满丢弃 + 10s 节流告警)、nginx 上游容错反代(上游缺席仅 502)、健康闸门 ≤180s 失败自动回滚
- **前端**:Vue 3.5 + TypeScript 5.8 + Vite,Element Plus,Pinia,axios;nginx 反代(**启动容错设计**:变量上游 + resolver,任一上游故障不拖死静态面)
- **工程化**:Docker/Compose 12 服务编排,环境全变量化隔离(`MAG_BIND_HOST/MAG_HOST_ROOT/MAG_IMAGE_PREFIX` 跨机三件套);CI(GitHub Actions);CD 版本化部署 + 健康闸门自动回滚;Prometheus 2.53 + Grafana 11.1 监控栈(8 面板自动装配)
- **质量**:JUnit 单测 + 前端 vitest;自动化回归链(27/27 体检、13/13 e2e、11/11 多租户、golden 35/35 结构契约)
- **AI 辅助研发**:以"AI 编码协作 + 工程闸门"驱动全流程——实现→回归→复盘归档,契约先行,缺陷必有可讲记录

## 项目经历

### 地磁采集平台(独立全栈交付,核心项目)

**技术栈**:Spring Boot 3.3.5 多模块单体 + Go 接入网关 + Vue3/TS SPA + MySQL/PostGIS/Redis/GeoServer + Docker/Compose + Prometheus/Grafana + GitHub Actions CI/CD

**项目背景**:野外/无人值守场景的地磁数据采集平台——设备遥测接入 → 空间数据落库发布 → 多租户业务管理 → 监控可观测。单仓交付 372 个 API 端点(68 个 Controller)、12 容器编排、前端业务 SPA 与原型双页面体系。

**核心工作与量化成果**:

1. **遥测接入链路(Go 网关)**:设计 MQTT→HTTP 变形层——强密钥 + IP 白名单 + 进程内有界队列,队满丢弃 + 10s 节流告警(有损降级可预言);批量多值 INSERT 削峰;退避重试 + 断点续跑 + 逐单元状态表,保障 PostGIS 空间同步最终一致。
2. **可观测性**:接入 Prometheus 指标端点(实测 24KB 指标),Grafana 8 面板自动装配(存活/堆内存/吞吐与 5xx/P95·P99/Hikari/线程/CPU);业务日志滚动容器化留存(50MB/份、14 天、1GB 上限)。
3. **多租户与数据权限**:基于 `TenantLineInnerInterceptor` 忽略表自动探测(60 张含 `tenant_id` 业务表),租户取值优先级链(TenantContext→登录态→默认租户),**双租户行级隔离实机验证 11/11**;mission/device 域数据权限(dept_id 作用域);故障安全设计——租户上下文缺失/装配失效时保守拦截而非漏放,**语义以单测锁定(8/8)**。
4. **接口契约治理**:脚本化 API 契约盘点(372 端点/68 Controller 全量 MATCH),驱动 TS 类型自动生成并接入前端请求层(validate-route / validate-plan / gis-types / dashboard-kpi 四个契约点,vue-tsc 0 错);期间发现并修复 2 个**真实接线缺陷**(请求字段错配 `id≠missionId`、JSON 字符串直传致后端绑定失败)。
5. **结构契约回归**:实现"结构 diff + 已知豁免三向一致"的金样本回归机制——`--frozen-old` 冰冻回放(缺失快照显式失败防空目录假绿)、删除/改名拦截、只增键放行、豁免外置 KNOWN_DRIFT.json → **35/35**,漂移闸门与契约盘点 CHECK 进 CI。
6. **质量体系**:后端 MagTenantLineHandlerTest 8/8、前端 vitest authz 8/8、e2e 单栈 13/13(含 5 项数据权限用例)、stack_health 实机体检 **27/27**——全量回归闸门作为交付底线。
7. **CD 交付流水线**:版本化镜像 tag 部署 + `/actuator/health` 健康闸门(≤180s)**失败自动回滚** + `-Rollback[-To]` 手动回滚 + 部署历史 jsonl 账本;修复 3 处真实缺陷(PowerShell 5.1 byte[] 健康响应解析失明、单元素管道坍缩致回滚目标被截断、compose 缺镜像**静默现场重构建**分身——以 `--no-build` 封死)。实测连部署 4 版 + 真回滚,镜像 tag 确切切换。
8. **多机交付通道(独立 Docker daemon 演练实证)**:`bootstrap_target.ps1` 一次性目标机初始化(现场 mysqldump/pg_dump → **幂等重放**→ payload 分发 → 7 镜像全量流转(734MB) → 上线 + baseline 账本);部署双通道:docker save|load **tar 通道**与自建 **registry 通道**(`-Push`/`-Registry`,push/pull 复现本地 tag);`-Target tcp://|ssh://|<context>` 统一通道抽象;nginx 上游改造为启动容错(上游缺席仅 502,静态面可用)。**部署→回滚→再部署→再回滚 6 行账本全实证**。
9. **运维**:compose 口令/端口/挂载根全部 `${VAR:-默认}` 变量化;每日 03:00 自动备份(mysqldump + pg_dump,一键定时注册脚本);恢复快照幂等可重放。
10. **异步执行器治理(并发缺陷修复)**:排查发现全仓缺 `@EnableAsync`,散落的 `@Async`(操作日志、登录日志、在线用户清理)长期**同步空转**、与注解语义不符——统一装配 `AsyncConfigurer` 使异步真正生效;因目标类同时承载 `@EventListener` 且方法未暴露在接口上,以 `@EnableAsync(proxyTargetClass=true)` 强制 CGLIB,规避 JDK 动态代理启动期失败;池策略 core 4 / max 16 / 队列 2000 + `CallerRunsPolicy`(队列满回退调用线程——不丢任务、不无限堆积)+ 停机等待 30s 排空在途任务。
11. **任务下行可靠性(Outbox 状态机 + 幂等)**:`mission_dispatch_item` 五态机 PENDING→GATEWAY_ACCEPTED→ACKED,退避重试至上限置 FAILED、超 `expire_at` 置 TIMEOUT、任务取消置 CANCELLED;**投递前 CAS 认领**——`SET next_attempt_at=租约 WHERE id=? AND status=? AND next_attempt_at=观测值`,更新 1 行才算持有租约,多副本互斥、重放天然幂等;`idx_mdi_due(status,next_attempt_at)` 支撑到期扫描(20 条/轮);确立口径「HTTP 发送成功 ≠ 业务完成,ACK 才代表设备回执」;轮询 worker 与 server 分进程、指标采样单点化,避免重复时间序列。
12. **缓存与分布式锁落地**:流程分类缓存 `@Cacheable`/`@CacheEvict` 成对治理(写即失效);Caffeine 本地缓存(5min TTL)承载字典映射;`@Lock4j` 分布式锁覆盖流程发起/办理(`flowCode+businessId`、`taskId`)、字典维护、社交注册等 **8 处**并发敏感路径,acquireTimeout 5–10s 防重复提交;OpenAPI 客户端 RPM 限流以 `ConcurrentHashMap + AtomicInteger` 原子窗实现(双实例各自计数为已知边界,后续迁 Redis 滑动窗口)。

**可验证数字汇总**:体检 27/27 | e2e 13/13 | 多租户 11/11 | 单测/前端测试各 8/8 | golden 35/35(11 豁免三向一致) | API 盘点 372 MATCH | 部署回滚账本 6 次 | 分布式锁 8 处/6 类并发路径 | Outbox 五态机 + 三元 CAS 认领

### 【可选:其它项目/工作经历】
(按需补充:早期工作经历、Web 管理系统、数据工具等,每条保持"背景—做法—数字"三段式)

---

## 技术纵深速查(面试追问用)

| 维度 | 项目落点 | 一句话口径 |
|------|----------|-----------|
| JVM | compose JVM 参数 + Grafana 堆/线程面板 | 容器感知限堆 + OOM 快速失败 + CPU 配额隔离;以堆/线程/连接池面板定位内存与饱和(**GC 与 dump 排查为待补**) |
| 并发 | AsyncConfig · Outbox CAS · RateLimiter | 有界池 + CallerRuns 背压;三元 CAS 租约互斥;CHM + AtomicInteger 原子窗口 |
| Spring | 异步装配 · 事务后事件 · 租户拦截器 | `@EnableAsync` 缺失修复;代理类型选择;CGLIB vs JDK;`AFTER_COMMIT` 事件解耦 |
| Redis | `@Cacheable`/`@CacheEvict` · Lock4j | 缓存写即失效;8 处分布式锁;单实例限流窗为已知边界 |
| MQ | MQTT QoS1 + 持久会话 · Outbox | 至少一次 + 状态机幂等;网关接收 ≠ 设备回执 |
| 微服务 | 模块化单体 + workers | 按写入权/故障隔离拆进程;以限流/降级/回滚替代重量级治理组件 |
| 数据库 | Flyway · 联合索引 · 批量 INSERT | 版本化迁移;索引按查询形态建;批量削峰 |
| 性能 | 批量写 · 有界队列 · P95/P99 面板 | 削峰 + 可预言降级;**具体优化幅度待压测补齐** |

### 投递前待补数据(当前留白,勿编造)

1. **JVM 排障演练**:制造堆压力 → `jmap -histo` / heap dump + `jstack` + `-Xlog:gc` 记录 Full GC 次数与停顿,写成一条真实排查案例。
2. **压测三组数**:ingest 峰值吞吐(开/关 Outbox 批量的对比)、核心 API P95/P99、队列达阈值时的丢弃率与告警时延。
3. **SQL 优化对比**:取一条慢查询做 `EXPLAIN` before/after(索引命中、扫描行数、耗时)。

---

## 教育背景
【学校 / 专业 / 学位 / 时间】

## 证书 / 奖项
【如有】

## 自我评价

- 以"**可验证数字 + 复盘归档**"为工程习惯:每项产出均以自动化闸门(契约盘点、golden 结构回放、实机体检、e2e)作为交付底线,缺陷与取舍均有记录。
- 全栈(Java / Go / Vue / 数据 / 运维),选型克制、面向生产现实:不做过早拆分,关键路径(背压、回滚、幂等注入)有系统性韧性设计。
- 对并发与可靠性有可讲清的判断:线程池拒绝策略、代理类型与事务边界、消息幂等与租约互斥,均能说明"为什么这么选"及其代价。
- 熟练使用 AI 协作式开发(实现/评审/复盘循环),能把"契约先行 + 闸门兜底"沉淀为可复用的研发流程。
