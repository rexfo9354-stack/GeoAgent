# 个人简历 · AI 全栈开发工程师

> 个人信息(姓名/电话/邮箱/城市/年限)按需替换【】;所有数字均可溯源,不虚构。

## 基本信息

**【姓名】** | 电话【 】 | 邮箱【 】 | 城市:【 】 | 【X】年经验
求职意向:**AI 全栈开发工程师** | 期望薪资 15-30K | 到岗:【一周内/随时】
GitHub/作品:【 】(单仓全栈交付:后端+接入网关+前端+运维脚本+自动化测试)

## 核心技能

- **后端**:Java 21,Spring Boot 3.3.5,Maven 多模块(10 模块防环体系),MyBatis-Plus 3.5.9,多租户行级隔离与数据权限拦截链,Hikari 连接池调优;异步任务、限流与背压设计
- **终端接入**:MQTT 协议域;Go(GoFrame v2.10 + paho.mqtt)编写独立接入网关:强密钥鉴权、IP 白名单、进程内有界队列(批量落地 + 丢弃节流告警)
- **数据**:MySQL 8.4(业务库)、PostgreSQL 16 + PostGIS 3.4(时空库)、Redis 7(会话/缓存);GeoServer 2.25 发布 WMS/WFS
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

**可验证数字汇总**:体检 27/27 | e2e 13/13 | 多租户 11/11 | 单测/前端测试各 8/8 | golden 35/35(11 豁免三向一致) | API 盘点 372 MATCH | 部署回滚账本 6 次

### 【可选:其它项目/工作经历】
(按需补充:早期工作经历、Web 管理系统、数据工具等,每条保持"背景—做法—数字"三段式)

## 教育背景
【学校 / 专业 / 学位 / 时间】

## 证书 / 奖项
【如有】

## 自我评价

- 以"**可验证数字 + 复盘归档**"为工程习惯:每项产出均以自动化闸门(契约盘点、golden 结构回放、实机体检、e2e)作为交付底线,缺陷与取舍均有记录。
- 全栈(Java / Go / Vue / 数据 / 运维),选型克制、面向生产现实:不做过早拆分,关键路径(背压、回滚、幂等注入)有系统性韧性设计。
- 熟练使用 AI 协作式开发(实现/评审/复盘循环),能把"契约先行 + 闸门兜底"沉淀为可复用的研发流程。
