# 地磁采集平台(mag-v2)· 完整技术架构

> 单仓全栈交付物 · 数据截至 2026-10-23 · 全部数字均实测/账本在案
> 配套:ARCHITECTURE.md(需求落地对照)、ARCHITECTURE_REVIEW.md(评审与生产化清单)、API_INVENTORY(372 端点)

---

## 1. 总览

### 1.1 系统定位
野外/无人值守场景的地磁采集数据平台:**设备接入(遥测)→ 遥测入库 → GIS 时空数据落库/发布 → 业务管理(Web 多租户)→ 监控可观测**。

### 1.2 顶层拓扑

```
                    ┌────────────────────────────── 采集侧(野外) ──────────────────────────────┐
                    │  地磁采集终端 → MQTT(eclipse-mosquitto:2, 18831/TCP + 19001/WS)          │
                    └───────────────────────────────┬──────────────────────────────────────────┘
                                                    │ 遥测(强密钥 gatewayKey + 白名单 IP + 背压)
                     ┌──────────────────────────────▼──────────────────────────────────────────┐
   Windows/Docker    │  device-gateway (Go 1.25 + GoFrame v2.10 + paho.mqtt)                    │
   单机交付态         │  8000 WS/API、9090 gRPC、9100 promhttp /metrics                        │
                     │  进程内有界队列(背压/丢弃节流) → 批量遥测转发 mag-server                     │
                     └──────────────┬───────────────────────────────────────────────────────────┘
                                    │ HTTP+/admin-api 代理
        ┌───────────────────────────▼──────────────────────────────────────────────┐
        │  mag-server(Spring Boot 3.3.5 / Java 21,多模块 Maven)                    │
        │  8083:REST(/dev-api /admin-api 业务 + /actuator/prometheus 指标)          │
        │  ─ 租户行级隔离(TenantLineInnerInterceptor 自动探测)                       │
        │  ─ 数据权限(dept_id 作用域) + 导入/计划/检测业务域                          │
        │  ─ mag-module-stream:PostGIS 同步(退避重试/断点续跑/逐单元状态)            │
        └─────┬───────────────┬───────────────────────┬────────────────────────────┘
              │               │                       │
   ┌──────────▼─────┐  ┌──────▼────────┐   ┌──────────▼──────────────┐
   │ MySQL 8.4      │  │ Redis 7       │   │ PostgreSQL 16 + PostGIS │
   │ ry-vue 业务库   │  │ db=8 会话/缓存 │   │ mag_gis:覆盖/轨迹/空间   │
   │ utf8mb4        │  │               │   │ 要素(3.4 扩展)          │
   └────────────────┘  └───────────────┘   └────────────┬────────────┘
                                                        │ WFS/WMS 发布
                                             ┌──────────▼──────────────┐
                                             │ GeoServer 2.25(kartoza)│
                                             │ 8081,data_dir 持久卷     │
                                             └─────────────────────────┘

   Web 侧: mag-front(nginx 1.27 + Vue3 dist 镜像, 8092)
           ├─ /           → SPA(index.html + /pp/ 原型与嵌入页双 UI 面板)
           ├─ /dev-api    → mag-server:8083(剥离前缀)
           ├─ /admin-api → mag-server:8083
           ├─ /geoserver  → geoserver:8080(保留上下文)
           └─ /ws         → device-gateway:8000(WebSocket 升级)

   监控面(--profile monitoring): prom/prometheus v2.53(9091,15s 抓取/15d 留存)
                                  grafana 11.1(3000,数据源+8 面板自动装配)
```

### 1.3 关键链路
| 链路 | 路径 | 数据形态 |
|---|---|---|
| 遥测上行 | 终端→MQTT→device-gateway→mag-server(→MySQL) | 进程内有界队列、批量多值 INSERT、快速丢弃+节流告警 |
| 空间同步 | mag-server `mag-module-stream`→PostGIS(mag_gis) | 单元级退避重试+断点续跑+逐单元状态表 |
| 图层消费 | 前端 gis-map→/geoserver→GeoServer→PostGIS | WMS/WFS,CORS 关闭直连 |
| 实时监控 | 前端监控视图→/ws→device-gateway:8000 | WebSocket,3600s 读超时 |
| 业务 API | 前端→/dev-api(剥离)→mag-server | 全经 `/mag/*` 契约(372 端点/68 Controller 库) |

---

## 2. 服务清单与端口(compose 单栈,12 服务)

| 容器 | 镜像 | 宿主端口(默认 127.0.0.1 绑) | 角色/要点 |
|---|---|---|---|
| ruoyi-mysql | mysql:8.4 | 3306 | 业务主库 ry-vue,utf8mb4,空库+手动演进链 |
| ruoyi-redis | redis:7-alpine | 6379 | 会话/缓存,db=8,ruoyi123 |
| mqtt-broker | eclipse-mosquitto:2 | 18831/19001 | 设备遥测 broker,conf 挂载化 |
| mag-postgis | postgis/postgis:16-3.4 | 5433 | mag_gis 时空库,mag/mag123456 |
| geoserver | kartoza/geoserver:2.25.0 | 8081 | 空间服务发布,geoserver_data bind |
| mag-server | mag-stack/mag-server(local/tag) | 8083 | Spring Boot 3.3.5 主服务 |
| mag-front | mag-stack/mag-front(nginx:1.27-alpine+dist) | 8092 | 静态面+反代,**反射为镜像(版次固化)** |
| device-gateway | mag-stack/device-gateway:local(Go) | 8000/9090/9100 | 设备接入网关(9100=Prom metrics) |
| mag-prometheus *(profile)* | prom/prometheus:v2.53.0 | 9091 | 抓 /actuator/prometheus,15s/15d |
| mag-grafana *(profile)* | grafana/grafana:11.1.0 | 3000 | uid=prometheus 数据源+8 面板 |

环境隔离:compose 口令/端口/挂载根全 `${VAR:-默认}` 变量化(`MAG_BIND_HOST/MAG_HOST_ROOT/MAG_IMAGE_PREFIX` 为跨机三件套),`.dev` 基线入库、`.env.prod` 运行态本地。

---

## 3. 后端架构(Spring Boot 3.3.5 / Java 21)

### 3.1 Maven 多模块
```
mag-boot               启动器(含 Dockerfile:JRE21 非 root + MaxRAMPercentage;build: 打镜像)
mag-common             通用工具/常量
mag-security           认证鉴权(RuoYi 体系延续)
mag-infra              基础设施:MyBatis-Plus 3.5.9(jsqlparser)、mysql-connector-j、
                       数据权限拦截链、Hikari(max 20/min idle 5)
mag-module-system      系统/租户/用户域(+ system-api 防环拆分)
mag-module-biz         业务域:设备/任务/计划/导入/检测
mag-module-stream      遥测 stream:背压管线、PostGIS 同步、ingest 告警
mag-module-openapi     对外 API 面(契约清单在 API_INVENTORY)
mag-module-workflow    审批流(轻量)
```

### 3.2 关键横切机制(全部有实机证据)
- **多租户行级隔离**:`TenantLineInnerInterceptor` + 忽略表启动自动探测(仅含 `tenant_id` 的 60 张表生效);租户取值优先级 = TenantContext → 登录态 → 默认;`verify_multi_tenant.py` 实机 **11/11**;配套单测 8/8 锁语义(含故障安全全忽略)
- **数据权限**:拦截器链 + service 层 `selectScoped*`(dept_id 作用域,mission/device 域)
- **异步**:有界线程池 `@EnableAsync(proxyTargetClass=true)`
- **可观测**:`micrometer-registry-prometheus` `/actuator/prometheus`(实测 24KB 指标)+ logback 滚动文件(50MB/份、14 天、1GB 上限,落容器卷)
- **DB 池**:Hikari 可经 `MAG_DB_POOL_*` 覆盖

### 3.3 数据/schema 演进现状
- **schema 归 Flyway(2026-10-23 落地)**:V1__baseline_schema.sql = `mysqldump --no-data` 全量 141 表基线(mag-infra `db/migration/`;再生成:`backend/scripts/gen_flyway_baseline.ps1`,自动排除 `flyway_schema_history`,容器内落盘 + docker cp 保证 byte-exact);`application.yml` `spring.flyway`(`baseline-on-migrate` 兼容既有库:非空无历史只打标不改表)。**双路径已实证**:A 新库 docker 容器空库启动 → V1 全量 MIGRATE 141 表 + history 行 success=1 → `mysqldump --no-create-info` 数据重放 → 141 表按行数对账 diff=0 → 18083/18092/dev-api 三闸门 UP;B 既有库 baseline → 结构零变更、routine/trigger 0、27/27 绿
- 业务数据初始化 = 当前库快照 data-only dump 重放(bootstrap 现行语义);后续结构演进走 V2+ 迁移脚本,不再动 `sql/` schema 链
- 已知存量债(与 Flyway 无关,待专项):26 张表 TABLE_COMMENT 为历史导入期多层编码乱码(如 `algo_*` 族),基线如实镜像;修复需逐表 `ALTER TABLE ... COMMENT` 手工重写

---

## 4. 前端架构(Vue 3.5 + TS 5.8 + Vite 5)

- UI:Element Plus 2.9、Pinia 3、vue-router 4.5、axios 1.8
- 测试:vitest(权限语义 authz 8/8)、`vue-tsc --noEmit` 0 错进 build
- **类型契约链**:`gen_ts_types.py` 从后端 372 端点契约生成 `types.generated.ts`,并已实接 `validate-route`/`validate-plan`/`gis-types`/`dashboard-kpi` 请求层
- **gis-map 原生 2D**:业务图层+监控视图去 Cesium 化;dual/replay/dash 三维页仍 /pp iframe(旧原型,Cesium bundle 化为 P3)
- 双 UI 契约面:/pp 原型页与 SPA 业务页同仓共存(BFF 瘦身核查结论=不可瘦)
- 交付:`Dockerfile.mag-front`(nginx:1.27-alpine + COPY dist + nginx conf)→ 反射为镜像,不再 bind-mount

nginx 反代要点(生产容错):上游一律 **变量转发 + docker resolver 127.0.0.11** 请求时解析——任一上游容器缺席只表现为该路径 502,不拖死启动(静态面保持可用)。

---

## 5. device-gateway(Go 接入网关)

- Go 1.25 + GoFrame v2.10 + paho.mqtt
- 职责:MQTT 订阅→鉴权(platform.gatewayKey 强密钥)+ IP 白名单(MAG_STREAM_INGEST_ALLOWED_IPS)→ 有界队列→批量转发 mag-server;8000 WS/console、9090 gRPC(供 Java 平台)、9100 promhttp /metrics
- 韧性:队满快速丢弃 + 10s 节流告警 + dropped 指标暴露;P2b 重试/断点由 mag-server 承接
- 会话保真(2026-10-23):MQTT 客户端 **CleanSession=false** + 订阅 QoS1(7 主题);broker 侧 persistence(`mqtt-data` 卷 + `max_queued_messages 1000`)——**网关停机或 broker 重启期间的 QoS1 上行不丢**;故障注入实测:停机窗口 10 条排队→回连补投 10/10,再叠 broker 重启(持久化落盘)→ 5/5 零丢失
- 可观测(2026-10-23)::9100 promhttp 标准口(client_golang);`gw_*` 指标=MQTT 收包(按类型)/连接态、gRPC 服务位、平台 ingest 转发 sent/failed、最新值缓存写入、在线设备、WS 订阅者(+Go runtime 过程族);mag-prometheus 抓取 up 且查询命中,Grafana「device-gateway 运行总览」6 块面板自动装配

---

## 6. 数据与空间层

| 存储 | 决策 |
|---|---|
| MySQL 8.4(ry-vue) | 业务主库;租户/权限/业务表;schema 版本化 Flyway(V1 基线,双路径实证) |
| Redis 7(db=8) | 会话/缓存;密码与 db 经 env 变量 |
| PostGIS 16-3.4(mag_gis) | 覆盖范围/mag_coverage、轨迹/mag_track、空间要素/mag_spatial_feature;geom 索引 |
| GeoServer 2.25 | data_dir bind 持久;WMS/WFS 发布给前端 gis-map;口令 MagGeos@2026 |

---

## 7. 工程/交付与运维面

### 7.1 测试与质量闸门(实机全绿)
| 闸门 | 数值 |
|---|---|
| stack_health.ps1 | 27/27 |
| e2e_single_stack.py | 13/13(含 5 项数据权限用例) |
| verify_multi_tenant.py | 11/11 |
| verify_gis_reconcile.py | 5/5(双库对账:imu_gnss ↔ mag_track 分天/分设备;Prom gauge 文本;演练位负例 600↔0 检出→sync 重灌复绿,2026-10-23) |
| 后端单测 MagTenantLineHandlerTest | 8/8 |
| 前端 vitest authz | authz 8/8 |
| golden 冰冻回放 `golden_diff.py --frozen-old` | 35/35(11 豁免三向一致,外置 KNOWN_DRIFT.json) |
| API 契约盘点 `api_inventory_scan.py --check` | 372 端点 MATCH(68 Controller) |
| 漂移闸门 `golden_drift_sync.py --check` | MATCH |

### 7.2 CI/CD
- CI:`.github/workflows/ci.yml`(mvnw test + inventory/golden --check;前端 vue-tsc+build)
- CD:`scripts/deploy_mag_stack.ps1` 版本化 tag 部署 + 健康闸门失败自动回滚 + `-Rollback[-To]` 手动回滚 + deploy_history.jsonl 账目 + `--no-build` 封死现场构建
- **多机交付(DinD 演练位全实证,双通道)**:
  - `bootstrap_target.ps1`:起 DinD daemon→现场 dump→payload tar 分发→全镜像流转(734MB/7 镜像)→上线+baseline 账本
  - `deploy -Target tcp://|ssh://|<context>`:tar 通道(save|load)或 registry 通道(-Push/-Registry)
  - 实证:tar 部署 v-r1→真回滚;registry:2 自建 push→pull 部署 v-r2→真回滚;SSH 真机通道代码在位待真机一次
- 运维:`backup_data.ps1`(每日 03:00 schtasks 一键脚本 install_backup_task.ps1)+ 监控栈 profile 按需拉起

### 7.3 安全现状(诚实声明)
- 网关强密钥 + IP 白名单 + compose 口令变量化;真机/生产仍需:TLS 全链路、Secret 管理、默认口令轮换、等保审计(见 REVIEW §7 清单)

---

## 8. 版本与技术选型速查

| 层 | 技术 | 版本 |
|---|---|---|
| 运行时 | Java 21(JRE)、Go | 1.25 |
| 后端 | Spring Boot | 3.3.5 |
| ORM | MyBatis-Plus(+jsqlparser) | 3.5.9 |
| 数据库 | MySQL / Redis / PostgreSQL+PostGIS | 8.4 / 7 / 16-3.4 |
| 前端 | Vue / TS / Vite / Element Plus / Pinia | 3.5.13 / 5.8 / 5.x / 2.9.7 / 3.0.1 |
| 网关 | GoFrame / paho.mqtt | 2.10.0 / 1.5.0 |
| 空间服务 | GeoServer(kartoza) | 2.25.0 |
| 容器 | Docker Engine / compose / Dockerfile | 27+ |
| 监控 | Prometheus / Grafana | 2.53 / 11.1 |

---

## 9. 已知边界与必须向上讲清的点
1. 单点主机(Windows + Docker Desktop 单机),多副本/HA 超范围——多机是"部署通道已接通",不是"生产集群"
2. TLS 仅留口令,未上 HTTPS 终结;secrets 未上 Vault
3. 遥测队满丢弃策略(有告警),低 SLA 设备可接受,正式产线需书面接受或改 MQ 缓冲;离线/重启窗口已由 broker 持久会话排队兜底(QoS1,max_queued_messages 1000)
4. schema 演进已归 Flyway(V1 基线 2026-10-23);`sql/` 累积链仅作旧 Env 回放存档,V2 起走迁移脚本
5. 三维页 Cesium 外挂(P3)
