# 地磁采集平台(mag-v2)· 完整技术架构

> 单仓全栈交付物 · 数据截至 2026-10-25 · 全部数字均实测/账本在案
> 配套:`ARCHITECTURE.md`、`ARCHITECTURE_REVIEW.md`、`API_INVENTORY.md`、`MICROSERVICE_EVOLUTION.md`、`PHASE0_NOTES.md`
> **形态**：模块化单体 + 独立 device-gateway；非领域微服务

---

## 1. 总览

### 1.1 系统定位
野外/无人值守场景的地磁采集数据平台:**设备接入(遥测)→ 遥测入库 → GIS 时空数据落库/发布 → 业务管理(Web 多租户)→ 监控可观测**。

### 1.2 顶层拓扑

```
                    ┌────────────────────────────── 采集侧(野外) ──────────────────────────────┐
                    │  地磁采集终端 → MQTT(eclipse-mosquitto:2, 18831/TCP + 19001/WS)          │
                    └───────────────────────────────┬──────────────────────────────────────────┘
                                                    │ 遥测(ingest 密钥 + IP 白名单 + 背压)
                     ┌──────────────────────────────▼──────────────────────────────────────────┐
   Windows/Docker    │  device-gateway (Go 1.25 + GoFrame v2.10 + paho.mqtt)                    │
   单机交付态         │  8000 HTTP/WS · 9090 gRPC(遗留) · 9100 /metrics                          │
                     │  上行 ingest；下行 /api/mission/dispatch → MQTT mission/down               │
                     └──────────────┬───────────────────────────────────────────────────────────┘
                                    │ HTTP（反代 / 双密钥）
        ┌───────────────────────────▼──────────────────────────────────────────────┐
        │  mag-server(Spring Boot 3.3.5 / Java 17 · 模块化单体 · 唯一业务 JVM)        │
        │  8083 REST + prometheus；账号 mag_app；Flyway mag_migrator                 │
        │  ─ device/mission/product/spatial/stream + biz 聚合壳                      │
        │  ─ 任务 Outbox；密钥三分；租户/数据权限                                     │
        │  ─ spatial→PostGIS 同步(退避重试/断点续跑)                                 │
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
| 空间同步 | mag-server `mag-module-spatial`→PostGIS(mag_gis) | 单元级退避重试+断点续跑 |
| 图层消费 | 前端 gis-map→/geoserver→GeoServer→PostGIS | WMS/WFS,CORS 关闭直连 |
| 实时监控 | 前端监控视图→/ws→device-gateway:8000 | WebSocket,3600s 读超时 |
| 业务 API | 前端→/dev-api→mag-server | /mag/* 等(见 API_INVENTORY) |
| 任务下行 | mag-server Outbox→HTTP /api/mission/dispatch→gateway→MQTT mission/down | 非 gRPC；dispatch 密钥 |

---

## 2. 服务清单与端口(compose 单栈,12 服务)

| 容器 | 镜像 | 宿主端口(默认 127.0.0.1 绑) | 角色/要点 |
|---|---|---|---|
| ruoyi-mysql | mysql:8.4 | 3306 | 业务主库 ry-vue,utf8mb4,空库+手动演进链 |
| ruoyi-redis | redis:7-alpine | 6379 | 会话/缓存,db=8,<MAG_REDIS_PASSWORD，见 script/docker/.env> |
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

### 3.1 Maven 多模块（阶段 0 · 15 模块 · 一个可执行 jar）
```
mag-boot               唯一 Spring Boot 启动器 → mag-server.jar（Dockerfile JRE21 非 root）
mag-common / mag-infra / mag-security
mag-module-system(+api)  系统/租户/用户
mag-module-device        设备域 + MagDeviceQueryService（跨域唯一读门面）
mag-module-mission       任务状态机 + Outbox 投递 + MagMissionReceiptController
mag-module-product       产品/磁图/数据源/标定
mag-module-spatial       空间/导航/覆盖 + PostGIS/GeoServer 同步
mag-module-stream        遥测 ingest/transfer（依赖 device，不依赖 biz）
mag-module-biz           聚合壳：alarm/audit/bootstrap/dashboard/series/infra
mag-module-openapi / mag-module-workflow
```
红线：stream↛biz；stream/mission 不 import 设备 Mapper。详见 `PHASE0_NOTES.md`。

### 3.2 关键横切机制(全部有实机证据)
- **多租户行级隔离**:`TenantLineInnerInterceptor` + 忽略表启动自动探测(仅含 `tenant_id` 的 60 张表生效);租户取值优先级 = TenantContext → 登录态 → 默认;`verify_multi_tenant.py` 实机 **11/11**;配套单测 8/8 锁语义(含故障安全全忽略)
- **数据权限**:拦截器链 + service 层 `selectScoped*`(dept_id 作用域,mission/device 域)
- **异步**:有界线程池 `@EnableAsync(proxyTargetClass=true)`
- **可观测**:`micrometer-registry-prometheus` `/actuator/prometheus`(实测 24KB 指标)+ logback 滚动文件(50MB/份、14 天、1GB 上限,落容器卷)
- **DB 池**:Hikari 可经 `MAG_DB_POOL_*` 覆盖

### 3.3 数据/schema 演进现状
- **schema 归 Flyway**：V1 全量基线 + **V2 `mission_dispatch_item`（任务 Outbox）**；运行时 DML 用 `mag_app`，迁移用 `mag_migrator`
- `sql/` 按域拆分（identity/mission/product/spatial/phase0/_bootstrap），见仓库 `sql/README.md`
- 已知存量债：部分表 TABLE_COMMENT 历史乱码；领域 DB 账号已建但 mag-server 仍用 mag_app（阶段 1 随拆进程启用）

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
- **上行**：MQTT 订阅 → ingest 密钥 + IP 白名单 → HTTP POST mag-server `/mag/stream/*`
- **下行**：平台 **HTTP** `POST /api/mission/dispatch`（dispatch 密钥，空则 503）→ MQTT `mission/down`；控制命令走 `control/down`
- **:9090 gRPC**：仍监听（遗留 TaskDispatch），**Java 侧无客户端**；平台派单以 HTTP 为准
- `kafka.enabled=false`（默认栈不启 Kafka）
- 会话保真：CleanSession=false + QoS1 + broker persistence（停机/重启窗口实测零丢失）
- 可观测：`:9100/metrics`，`gw_*` 指标；Grafana「device-gateway 运行总览」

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
1. **不是微服务**：业务在一个 JVM；拆进程须有独立发布/故障隔离需求（见 MICROSERVICE_EVOLUTION 阶段 1）
2. 单点主机,多副本/HA 超范围——多机是部署通道已接通,不是生产集群
3. TLS：compose 入口已自签 HTTPS 终结（`:8443`）；secrets 未上 Vault；Git 历史可能残留已轮换旧密钥
4. 遥测队满丢弃(有告警);离线窗口由 MQTT 持久会话兜底
5. 领域 DB 账号运行时隔离未启用(故意遗留,随拆进程启用)
6. 三维页 Cesium 仍 /pp iframe(P3)
