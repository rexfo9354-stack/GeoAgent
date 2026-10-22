# 后端 REST API 全景清单（mag-v2）
> 生成时间：2026-10-11 01:50 · 来源：静态扫描 `mag-v2/backend/**/*Controller.java`（68 个 Controller，363 个端点）+ 运行态实测
> 增补：2026-10-14 新增 `POST /mag/infra/postgis/sync-resume`（R2b' PostGIS 断点续跑），端点总数 362→363。
## 1. 总量与分布
| 维度 | 数据 |
|---|---|
| Controller | 68 个 |
| 端点总数 | **363**（旧栈 348 → 迁移后 +15：openapi/stream 实时域 +14，R2b' PostGIS 断点续跑 +1） |
| HTTP 动词 | GET 175 · POST 96 · PUT 49 · DELETE 43 |

**按模块：**

| 模块 | 端点数 | 职责 |
|---|---|---|
| `mag-security` | 4 | 认证（login/logout/code/me） |
| `mag-module-system` | 141 | 系统管理 system / 监控 monitor / 资源 resource / 代码生成 tool |
| `mag-module-biz` | 140 | 地磁业务域 mag/*（任务/地图/设备/告警/空间等） |
| `mag-module-workflow` | 61 | 工作流（warm-flow） |
| `mag-module-stream` | 14 | 实时流（设备 ingest/遥测/控制/指标） |
| `mag-module-openapi` | 2 | 对外开放 API（签名鉴权） |
| `mag-infra` | 1 | 本地对象存储文件 |

**按路径前缀 TOP：**

```
system/user                                 20
workflow/task                               16
mag/mission                                 15
system/dict                                 15
system/role                                 15
workflow/definition                         13
workflow/instance                           13
resource/oss                                12
tool/gen                                    12
mag/spatial                                 10
mag/mapprod                                  9
mag/plan                                     9
system/config                                9
system/menu                                  9
system/post                                  8
```
## 2. RESTful 风格画像
| 样式 | 数量 | 评价 |
|---|---|---|
| REST-标准 `资源/{id}` | 84 | ✅ 规范 |
| REST-嵌套（多路径参数，如 `/mag/alarm/{id}/ack`） | 26 | ✅ 规范 |
| 集合资源端点（`POST/PUT /资源/`，同路径双动词） | GET 22 · POST 33 · PUT 30 | ✅ 教科书式集合路由，31 条路径存在多动词复用 |
| RuoYi 查询（`GET /list` + 查询参数） | 40 | ⚠️ 惯例式（过滤条件放 query，非规范但一致） |
| 动作型 RPC 端点（GET 92 / POST 59 / PUT 44 / DELETE 4） | 199 | ⚠️ 主体为 RuoYi 框架惯例 + 业务动作（ack/assign/sync/bootstrap） |
| 文件操作（export/import/template） | 13 | ✅ 惯例 |

**mag-web 专属聚合端点**：`MagBootstrapController` 提供 **20 个 `bootstrap`** 页面聚合端点（每业务页一次拉取首屏数据），属面向前端的 BFF 风格。

## 3. 匿名放行面（安全清单，实测验证）
来源 `SaTokenWebConfig.AUTH_EXCLUDES`：
| 路径 | 用途 | 实测 |
|---|---|---|
| `/auth/login` `/auth/logout` `/auth/code` | 登录面 | 正常 |
| `/mag/stream/ingest` `/mag/stream/mission/reply` `/mag/stream/transfer/progress` | 设备侧遥测上报（device-gateway 专用） | ✅ 有参数校验（空 body → code 400） |
| `/open-api/mag/**` | 开放 API（独立签名鉴权，token 端点另放行） | — |
| `/resource/oss/file/**` | 本地 OSS 文件读取（**通配符**） | 无此文件时 404 |
| `/actuator/**` | 健康检查 | ✅ 仅暴露 health/info（实测确认） |

**鉴权有效性实测**：无 token 请求 `/system/user/list` → body `code:401 未登录`（HTTP 200 为 RuoYi 统一封装惯例，非放行）。

## 4. 发现的瑕疵与建议
1. **`DELETE /system/config/refreshCache`、`DELETE /monitor/{loginInfo,operlog}/clean`** —— 用 DELETE 表达"清缓存/清空"动作，语义勉强（RuoYi 上游惯例），建议改 POST。
2. **`GET /mag/data/`（尾斜杠 search）** —— 尾斜杠路径不规范，建议改 `/mag/data/search` 或 `GET /mag/data`。
3. **重载端点 2 组**：`SysUserController.getInfo` x2、`SysMenuController.remove` x2（一个按 id、一个按路由参数），属合法重载但 Swagger 文档需确认可读性。
4. **`/resource/oss/file/**` 通配符匿名读** —— 建议确认 LocalOssFileController 对 `..` 路径穿越做了防护，且文件名不带权限校验（桶内所有文件匿名可读）是否符合预期。
5. **`/mag/stream/ingest` 匿名** —— 依赖 nginx 层只允许 device-gateway 来源访问，若 8083 直接暴露需加设备签名。

## 5. 全量端点清单

### `mag-security`（4）— 认证（login/logout/code/me）

| 动词 | 路径 | Controller.method |
|---|---|---|
| GET | `/auth/code` | CaptchaController.code |
| POST | `/auth/login` | AuthController.login |
| POST | `/auth/logout` | AuthController.logout |
| GET | `/auth/me` | AuthController.me |

### `mag-module-system`（141）— 系统管理 system / 监控 monitor / 资源 resource / 代码生成 tool

| 动词 | 路径 | Controller.method |
|---|---|---|
| GET | `/` | IndexController.index |
| GET | `/auth/binding/{source}` | AuthExtensionController.authBinding |
| POST | `/auth/register` | AuthExtensionController.register |
| POST | `/auth/social/callback` | AuthExtensionController.socialCallback |
| DELETE | `/auth/unlock/{socialId}` | AuthExtensionController.unlockSocial |
| GET | `/monitor/cache/` | CacheController.getInfo |
| DELETE | `/monitor/loginInfo/clean` | SysLoginInfoController.clean |
| POST | `/monitor/loginInfo/export` | SysLoginInfoController.export |
| GET | `/monitor/loginInfo/list` | SysLoginInfoController.list |
| GET | `/monitor/loginInfo/unlock/{userName}` | SysLoginInfoController.unlock |
| DELETE | `/monitor/loginInfo/{infoIds}` | SysLoginInfoController.remove |
| GET | `/monitor/online/` | SysUserOnlineController.getInfo |
| GET | `/monitor/online/list` | SysUserOnlineController.list |
| DELETE | `/monitor/online/myself/{tokenId}` | SysUserOnlineController.remove |
| DELETE | `/monitor/online/{tokenId}` | SysUserOnlineController.forceLogout |
| DELETE | `/monitor/operlog/clean` | SysOperlogController.clean |
| POST | `/monitor/operlog/export` | SysOperlogController.export |
| GET | `/monitor/operlog/list` | SysOperlogController.list |
| DELETE | `/monitor/operlog/{operIds}` | SysOperlogController.remove |
| GET | `/resource/email/code` | ResourceCodeController.emailCode |
| GET | `/resource/message/box` | SysMessageController.getBox |
| POST | `/resource/oss/` | SysOssController.upload |
| POST | `/resource/oss/config/` | SysOssConfigController.add |
| PUT | `/resource/oss/config/` | SysOssConfigController.edit |
| PUT | `/resource/oss/config/changeStatus` | SysOssConfigController.changeStatus |
| GET | `/resource/oss/config/list` | SysOssConfigController.list |
| DELETE | `/resource/oss/config/{ossConfigIds}` | SysOssConfigController.remove |
| GET | `/resource/oss/config/{ossConfigId}` | SysOssConfigController.getInfo |
| GET | `/resource/oss/download/{ossId}` | SysOssController.download |
| GET | `/resource/oss/list` | SysOssController.list |
| GET | `/resource/oss/listByIds/{ossIds}` | SysOssController.listByIds |
| DELETE | `/resource/oss/{ossIds}` | SysOssController.remove |
| GET | `/resource/sms/code` | ResourceCodeController.smsCode |
| POST | `/system/client/` | SysClientController.add |
| PUT | `/system/client/` | SysClientController.edit |
| PUT | `/system/client/changeStatus` | SysClientController.changeStatus |
| POST | `/system/client/export` | SysClientController.export |
| GET | `/system/client/list` | SysClientController.list |
| DELETE | `/system/client/{ids}` | SysClientController.remove |
| GET | `/system/client/{id}` | SysClientController.getInfo |
| GET | `/system/config/` | SysConfigController.getInfo |
| GET | `/system/config/` | SysConfigController.getConfigKey |
| POST | `/system/config/` | SysConfigController.add |
| PUT | `/system/config/` | SysConfigController.edit |
| POST | `/system/config/export` | SysConfigController.export |
| GET | `/system/config/list` | SysConfigController.list |
| DELETE | `/system/config/refreshCache` | SysConfigController.refreshCache |
| PUT | `/system/config/updateByKey` | SysConfigController.updateByKey |
| DELETE | `/system/config/{configIds}` | SysConfigController.remove |
| GET | `/system/dept/` | SysDeptController.getInfo |
| POST | `/system/dept/` | SysDeptController.add |
| PUT | `/system/dept/` | SysDeptController.edit |
| GET | `/system/dept/list` | SysDeptController.list |
| GET | `/system/dept/list/exclude/{deptId}` | SysDeptController.excludeChild |
| GET | `/system/dept/optionselect` | SysDeptController.optionselect |
| DELETE | `/system/dept/{deptId}` | SysDeptController.remove |
| GET | `/system/dict/data/` | SysDictDataController.getInfo |
| GET | `/system/dict/data/` | SysDictDataController.dictType |
| POST | `/system/dict/data/` | SysDictDataController.add |
| PUT | `/system/dict/data/` | SysDictDataController.edit |
| POST | `/system/dict/data/export` | SysDictDataController.export |
| GET | `/system/dict/data/list` | SysDictDataController.list |
| DELETE | `/system/dict/data/{dictCodes}` | SysDictDataController.remove |
| GET | `/system/dict/type/` | SysDictTypeController.getInfo |
| POST | `/system/dict/type/` | SysDictTypeController.add |
| PUT | `/system/dict/type/` | SysDictTypeController.edit |
| POST | `/system/dict/type/export` | SysDictTypeController.export |
| GET | `/system/dict/type/list` | SysDictTypeController.list |
| GET | `/system/dict/type/optionselect` | SysDictTypeController.optionselect |
| DELETE | `/system/dict/type/refreshCache` | SysDictTypeController.refreshCache |
| DELETE | `/system/dict/type/{dictIds}` | SysDictTypeController.remove |
| GET | `/system/menu/` | SysMenuController.getInfo |
| GET | `/system/menu/` | SysMenuController.roleMenuTreeselect |
| POST | `/system/menu/` | SysMenuController.add |
| PUT | `/system/menu/` | SysMenuController.edit |
| DELETE | `/system/menu/cascade/{menuIds}` | SysMenuController.remove |
| GET | `/system/menu/getRouters` | SysMenuController.getRouters |
| GET | `/system/menu/list` | SysMenuController.list |
| GET | `/system/menu/treeselect` | SysMenuController.treeselect |
| DELETE | `/system/menu/{menuId}` | SysMenuController.remove |
| GET | `/system/notice/` | SysNoticeController.getInfo |
| POST | `/system/notice/` | SysNoticeController.add |
| PUT | `/system/notice/` | SysNoticeController.edit |
| GET | `/system/notice/list` | SysNoticeController.list |
| DELETE | `/system/notice/{noticeIds}` | SysNoticeController.remove |
| GET | `/system/post/` | SysPostController.getInfo |
| POST | `/system/post/` | SysPostController.add |
| PUT | `/system/post/` | SysPostController.edit |
| GET | `/system/post/deptTree` | SysPostController.deptTree |
| POST | `/system/post/export` | SysPostController.export |
| GET | `/system/post/list` | SysPostController.list |
| GET | `/system/post/optionselect` | SysPostController.optionselect |
| DELETE | `/system/post/{postIds}` | SysPostController.remove |
| GET | `/system/role/` | SysRoleController.getInfo |
| GET | `/system/role/` | SysRoleController.roleDeptTreeselect |
| POST | `/system/role/` | SysRoleController.add |
| PUT | `/system/role/` | SysRoleController.edit |
| GET | `/system/role/authUser/allocatedList` | SysRoleController.allocatedList |
| PUT | `/system/role/authUser/cancel` | SysRoleController.cancelAuthUser |
| PUT | `/system/role/authUser/cancelAll` | SysRoleController.cancelAuthUserAll |
| PUT | `/system/role/authUser/selectAll` | SysRoleController.selectAuthUserAll |
| GET | `/system/role/authUser/unallocatedList` | SysRoleController.unallocatedList |
| PUT | `/system/role/changeStatus` | SysRoleController.changeStatus |
| POST | `/system/role/export` | SysRoleController.export |
| GET | `/system/role/list` | SysRoleController.list |
| GET | `/system/role/optionselect` | SysRoleController.optionselect |
| PUT | `/system/role/permission` | SysRoleController.editPermission |
| DELETE | `/system/role/{roleIds}` | SysRoleController.remove |
| GET | `/system/social/list` | SysSocialController.list |
| GET | `/system/user/` | SysUserController.getInfo |
| POST | `/system/user/` | SysUserController.importData |
| POST | `/system/user/` | SysUserController.add |
| PUT | `/system/user/` | SysUserController.edit |
| PUT | `/system/user/authRole` | SysUserController.insertAuthRole |
| GET | `/system/user/authRole/{userId}` | SysUserController.authRole |
| PUT | `/system/user/changeStatus` | SysUserController.changeStatus |
| GET | `/system/user/deptTree` | SysUserController.deptTree |
| POST | `/system/user/export` | SysUserController.export |
| GET | `/system/user/getInfo` | SysUserController.getInfo |
| POST | `/system/user/importTemplate` | SysUserController.importTemplate |
| GET | `/system/user/list` | SysUserController.list |
| GET | `/system/user/list/dept/{deptId}` | SysUserController.listByDept |
| GET | `/system/user/optionselect` | SysUserController.optionselect |
| GET | `/system/user/profile/` | SysProfileController.profile |
| PUT | `/system/user/profile/` | SysProfileController.updateProfile |
| PUT | `/system/user/profile/updatePwd` | SysProfileController.updatePwd |
| PUT | `/system/user/resetPwd` | SysUserController.resetPwd |
| GET | `/system/user/unlock/{userId}` | SysUserController.unlock |
| DELETE | `/system/user/{userIds}` | SysUserController.remove |
| GET | `/tool/gen/` | GenController.getInfo |
| GET | `/tool/gen/` | GenController.columnList |
| GET | `/tool/gen/` | GenController.getCurrentDataSourceNameList |
| PUT | `/tool/gen/` | GenController.editSave |
| GET | `/tool/gen/batchGenCode` | GenController.batchGenCode |
| GET | `/tool/gen/db/list` | GenController.dataList |
| GET | `/tool/gen/download/{tableId}` | GenController.download |
| POST | `/tool/gen/importTable` | GenController.importTableSave |
| GET | `/tool/gen/list` | GenController.genList |
| GET | `/tool/gen/preview/{tableId}` | GenController.preview |
| GET | `/tool/gen/synchDb/{tableId}` | GenController.synchDb |
| DELETE | `/tool/gen/{tableIds}` | GenController.remove |

### `mag-module-biz`（140）— 地磁业务域 mag/*（任务/地图/设备/告警/空间等）

| 动词 | 路径 | Controller.method |
|---|---|---|
| POST | `/mag/alarm/` | MagAlarmController.add |
| PUT | `/mag/alarm/` | MagAlarmController.edit |
| GET | `/mag/alarm/list` | MagAlarmController.list |
| DELETE | `/mag/alarm/{ids}` | MagAlarmController.remove |
| GET | `/mag/alarm/{id}` | MagAlarmController.info |
| POST | `/mag/alarm/{id}/ack` | MagAlarmController.ack |
| POST | `/mag/alarm/{id}/assign` | MagAlarmController.assign |
| GET | `/mag/alerts/bootstrap` | MagBootstrapController.alertsPageBootstrap |
| GET | `/mag/algo/bootstrap` | MagAlgoController.bootstrap |
| GET | `/mag/algo/task/list` | MagAlgoController.taskList |
| GET | `/mag/algo/task/{id}/quality-report` | MagAlgoController.taskQualityReport |
| GET | `/mag/algo/task/{id}/shards` | MagAlgoController.taskShards |
| GET | `/mag/api/bootstrap` | MagBootstrapController.apiPageBootstrap |
| POST | `/mag/audit/` | MagAuditController.add |
| GET | `/mag/audit/bootstrap` | MagBootstrapController.auditPageBootstrap |
| GET | `/mag/audit/list` | MagAuditController.list |
| GET | `/mag/bootstrap` | MagBootstrapController.bootstrap |
| POST | `/mag/calib/` | MagCalibController.add |
| PUT | `/mag/calib/` | MagCalibController.edit |
| GET | `/mag/calib/list` | MagCalibController.list |
| DELETE | `/mag/calib/{ids}` | MagCalibController.remove |
| GET | `/mag/calib/{id}` | MagCalibController.info |
| POST | `/mag/cert/` | MagCertController.add |
| PUT | `/mag/cert/` | MagCertController.edit |
| GET | `/mag/cert/list` | MagCertController.list |
| DELETE | `/mag/cert/{ids}` | MagCertController.remove |
| POST | `/mag/cert/{ids}/revoke` | MagCertController.revoke |
| GET | `/mag/cert/{id}` | MagCertController.info |
| GET | `/mag/coverage/list` | MagCoverageController.list |
| GET | `/mag/coverage/{magMapId}` | MagCoverageController.byMap |
| GET | `/mag/curves/bootstrap` | MagBootstrapController.curvesPageBootstrap |
| GET | `/mag/curves/series` | MagCurvesController.series |
| GET | `/mag/dashboard/kpi` | MagDashboardController.kpi |
| GET | `/mag/dashboard/map-overlay` | MagDashboardController.mapOverlay |
| GET | `/mag/dashboard/todos` | MagDashboardController.todos |
| GET | `/mag/data/` | MagDataController.search |
| GET | `/mag/data/bootstrap` | MagBootstrapController.dataPageBootstrap |
| POST | `/mag/datasource/` | MagDataSourceController.add |
| PUT | `/mag/datasource/` | MagDataSourceController.edit |
| GET | `/mag/datasource/bootstrap` | MagBootstrapController.datasourcePageBootstrap |
| GET | `/mag/datasource/list` | MagDataSourceController.list |
| DELETE | `/mag/datasource/{ids}` | MagDataSourceController.remove |
| GET | `/mag/datasource/{id}` | MagDataSourceController.info |
| POST | `/mag/device/` | MagDeviceController.add |
| PUT | `/mag/device/` | MagDeviceController.edit |
| GET | `/mag/device/bootstrap` | MagDeviceController.bootstrap |
| GET | `/mag/device/list` | MagDeviceController.list |
| DELETE | `/mag/device/{ids}` | MagDeviceController.remove |
| GET | `/mag/device/{id}` | MagDeviceController.info |
| GET | `/mag/gaps/bootstrap` | MagBootstrapController.gapsPageBootstrap |
| GET | `/mag/gateway/bootstrap` | MagBootstrapController.gatewayPageBootstrap |
| GET | `/mag/gis/bootstrap` | MagGisController.gisBootstrap |
| GET | `/mag/gis/tree` | MagGisController.tree |
| GET | `/mag/gis/types` | MagGisController.types |
| POST | `/mag/gis/types/sync-dict` | MagGisController.syncDict |
| POST | `/mag/group/` | MagDeviceGroupController.add |
| PUT | `/mag/group/` | MagDeviceGroupController.edit |
| GET | `/mag/group/list` | MagDeviceGroupController.list |
| DELETE | `/mag/group/{ids}` | MagDeviceGroupController.remove |
| GET | `/mag/group/{id}` | MagDeviceGroupController.info |
| POST | `/mag/gw/` | MagGwController.add |
| PUT | `/mag/gw/` | MagGwController.edit |
| GET | `/mag/gw/list` | MagGwController.list |
| DELETE | `/mag/gw/{ids}` | MagGwController.remove |
| GET | `/mag/gw/{id}` | MagGwController.info |
| POST | `/mag/infra/geoserver/sync` | MagInfraController.geoserverSync |
| POST | `/mag/infra/postgis/sync-resume` | MagInfraController.postgisSyncResume |
| GET | `/mag/infra/status` | MagInfraController.status |
| GET | `/mag/magmap/bootstrap` | MagBootstrapController.magmapPageBootstrap |
| POST | `/mag/mapprod/` | MagMapProdController.add |
| PUT | `/mag/mapprod/` | MagMapProdController.edit |
| GET | `/mag/mapprod/list` | MagMapProdController.list |
| DELETE | `/mag/mapprod/{ids}` | MagMapProdController.remove |
| GET | `/mag/mapprod/{id}` | MagMapProdController.info |
| POST | `/mag/mapprod/{id}/deprecate` | MagMapProdController.deprecate |
| POST | `/mag/mapprod/{id}/gray` | MagMapProdController.gray |
| POST | `/mag/mapprod/{id}/publish` | MagMapProdController.publish |
| POST | `/mag/mapprod/{id}/retest` | MagMapProdController.retest |
| POST | `/mag/mission/` | MagMissionController.add |
| PUT | `/mag/mission/` | MagMissionController.edit |
| POST | `/mag/mission/draft` | MagMissionController.saveDraft |
| GET | `/mag/mission/list` | MagMissionController.list |
| POST | `/mag/mission/validate-route` | MagMissionController.validateRoute |
| DELETE | `/mag/mission/{ids}` | MagMissionController.remove |
| GET | `/mag/mission/{id}` | MagMissionController.info |
| POST | `/mag/mission/{id}/ack` | MagMissionController.ack |
| POST | `/mag/mission/{id}/approve` | MagMissionController.approve |
| POST | `/mag/mission/{id}/cancel` | MagMissionController.cancel |
| POST | `/mag/mission/{id}/dispatch` | MagMissionController.dispatch |
| POST | `/mag/mission/{id}/pause` | MagMissionController.pause |
| POST | `/mag/mission/{id}/publish` | MagMissionController.publish |
| POST | `/mag/mission/{id}/reject` | MagMissionController.reject |
| POST | `/mag/mission/{id}/resume` | MagMissionController.resume |
| GET | `/mag/monitor/bootstrap` | MagBootstrapController.monitorPageBootstrap |
| POST | `/mag/nav/` | MagNavController.add |
| GET | `/mag/nav/list` | MagNavController.list |
| GET | `/mag/nav/{id}` | MagNavController.info |
| GET | `/mag/ops/bootstrap` | MagBootstrapController.opsPageBootstrap |
| POST | `/mag/plan/` | MagPlanController.add |
| PUT | `/mag/plan/` | MagPlanController.edit |
| GET | `/mag/plan/latest` | MagPlanController.latest |
| GET | `/mag/plan/list` | MagPlanController.list |
| DELETE | `/mag/plan/{ids}` | MagPlanController.remove |
| GET | `/mag/plan/{id}` | MagPlanController.info |
| POST | `/mag/plan/{id}/generate-route` | MagPlanController.generateRoute |
| POST | `/mag/plan/{id}/submit` | MagPlanController.submit |
| POST | `/mag/plan/{id}/validate` | MagPlanController.validate |
| POST | `/mag/prod/job` | MagProdController.jobAdd |
| GET | `/mag/prod/job/list` | MagProdController.jobList |
| POST | `/mag/prod/job/{id}/abort` | MagProdController.jobAbort |
| POST | `/mag/prod/job/{id}/retry` | MagProdController.jobRetry |
| GET | `/mag/prod/nodes` | MagProdController.nodes |
| POST | `/mag/prodjob/` | MagProdJobController.add |
| PUT | `/mag/prodjob/` | MagProdJobController.edit |
| GET | `/mag/prodjob/list` | MagProdJobController.list |
| DELETE | `/mag/prodjob/{ids}` | MagProdJobController.remove |
| GET | `/mag/prodjob/{id}` | MagProdJobController.info |
| GET | `/mag/production/bootstrap` | MagBootstrapController.productionPageBootstrap |
| GET | `/mag/python/bootstrap` | MagBootstrapController.pythonPageBootstrap |
| GET | `/mag/replay/bootstrap` | MagBootstrapController.replayPageBootstrap |
| GET | `/mag/replay/meta` | MagReplayController.meta |
| GET | `/mag/replay/nav` | MagReplayController.nav |
| GET | `/mag/replay/series` | MagReplayController.series |
| POST | `/mag/spatial/` | MagSpatialController.add |
| PUT | `/mag/spatial/` | MagSpatialController.edit |
| POST | `/mag/spatial/conflict-check` | MagSpatialController.conflictCheck |
| GET | `/mag/spatial/export` | MagSpatialController.spatialExport |
| POST | `/mag/spatial/import` | MagSpatialController.spatialImport |
| GET | `/mag/spatial/list` | MagSpatialController.list |
| DELETE | `/mag/spatial/{ids}` | MagSpatialController.remove |
| GET | `/mag/spatial/{id}` | MagSpatialController.info |
| GET | `/mag/spatial/{id}/audits` | MagSpatialController.audits |
| POST | `/mag/spatial/{id}/hide` | MagSpatialController.hide |
| GET | `/mag/system/bootstrap` | MagBootstrapController.systemPageBootstrap |
| GET | `/mag/telemetry/series` | MagTelemetryController.series |
| POST | `/mag/transfer/` | MagTransferController.add |
| PUT | `/mag/transfer/` | MagTransferController.edit |
| GET | `/mag/transfer/list` | MagTransferController.list |
| DELETE | `/mag/transfer/{ids}` | MagTransferController.remove |
| GET | `/mag/transfer/{id}` | MagTransferController.info |

### `mag-module-workflow`（61）— 工作流（warm-flow）

| 动词 | 路径 | Controller.method |
|---|---|---|
| POST | `/workflow/category/` | FlwCategoryController.add |
| PUT | `/workflow/category/` | FlwCategoryController.edit |
| GET | `/workflow/category/categoryTree` | FlwCategoryController.categoryTree |
| POST | `/workflow/category/export` | FlwCategoryController.export |
| GET | `/workflow/category/list` | FlwCategoryController.list |
| DELETE | `/workflow/category/{categoryId}` | FlwCategoryController.remove |
| GET | `/workflow/category/{categoryId}` | FlwCategoryController.getInfo |
| GET | `/workflow/definition/` | FlwDefinitionController.getInfo |
| POST | `/workflow/definition/` | FlwDefinitionController.add |
| PUT | `/workflow/definition/` | FlwDefinitionController.edit |
| PUT | `/workflow/definition/active/{id}` | FlwDefinitionController.active |
| POST | `/workflow/definition/copy/{id}` | FlwDefinitionController.copy |
| POST | `/workflow/definition/exportDef/{id}` | FlwDefinitionController.exportDef |
| POST | `/workflow/definition/importDef` | FlwDefinitionController.importDef |
| GET | `/workflow/definition/list` | FlwDefinitionController.list |
| PUT | `/workflow/definition/publish/{id}` | FlwDefinitionController.publish |
| PUT | `/workflow/definition/unPublish/{id}` | FlwDefinitionController.unPublish |
| GET | `/workflow/definition/unPublishList` | FlwDefinitionController.unPublishList |
| GET | `/workflow/definition/xmlString/{id}` | FlwDefinitionController.xmlString |
| DELETE | `/workflow/definition/{ids}` | FlwDefinitionController.remove |
| PUT | `/workflow/instance/active/{id}` | FlwInstanceController.active |
| PUT | `/workflow/instance/cancelProcessApply` | FlwInstanceController.cancelProcessApply |
| DELETE | `/workflow/instance/deleteByBusinessIds/{businessIds}` | FlwInstanceController.deleteByBusinessIds |
| DELETE | `/workflow/instance/deleteByInstanceIds/{instanceIds}` | FlwInstanceController.deleteByInstanceIds |
| DELETE | `/workflow/instance/deleteHisByInstanceIds/{instanceIds}` | FlwInstanceController.deleteHisByInstanceIds |
| GET | `/workflow/instance/flowHisTaskList/{businessId}` | FlwInstanceController.flowHisTaskList |
| GET | `/workflow/instance/getInfo/{businessId}` | FlwInstanceController.getInfo |
| GET | `/workflow/instance/instanceVariable/{instanceId}` | FlwInstanceController.instanceVariable |
| POST | `/workflow/instance/invalid` | FlwInstanceController.invalid |
| GET | `/workflow/instance/pageByCurrent` | FlwInstanceController.selectCurrentInstanceList |
| GET | `/workflow/instance/pageByFinish` | FlwInstanceController.selectFinishInstanceList |
| GET | `/workflow/instance/pageByRunning` | FlwInstanceController.selectRunningInstanceList |
| PUT | `/workflow/instance/updateVariable` | FlwInstanceController.updateVariable |
| POST | `/workflow/leave/` | TestLeaveController.add |
| PUT | `/workflow/leave/` | TestLeaveController.edit |
| POST | `/workflow/leave/export` | TestLeaveController.export |
| GET | `/workflow/leave/list` | TestLeaveController.list |
| POST | `/workflow/leave/submitAndFlowStart` | TestLeaveController.submitAndFlowStart |
| DELETE | `/workflow/leave/{ids}` | TestLeaveController.remove |
| GET | `/workflow/leave/{id}` | TestLeaveController.getInfo |
| POST | `/workflow/spel/` | FlwSpelController.add |
| PUT | `/workflow/spel/` | FlwSpelController.edit |
| GET | `/workflow/spel/list` | FlwSpelController.list |
| DELETE | `/workflow/spel/{ids}` | FlwSpelController.remove |
| GET | `/workflow/spel/{id}` | FlwSpelController.getInfo |
| POST | `/workflow/task/backProcess` | FlwTaskController.backProcess |
| POST | `/workflow/task/completeTask` | FlwTaskController.completeTask |
| GET | `/workflow/task/currentTaskAllUser/{taskId}` | FlwTaskController.currentTaskAllUser |
| GET | `/workflow/task/getBackTaskNode/{taskId}/{nowNodeCode}` | FlwTaskController.getBackTaskNode |
| POST | `/workflow/task/getNextNodeList` | FlwTaskController.getNextNodeList |
| GET | `/workflow/task/getTask/{taskId}` | FlwTaskController.getTask |
| GET | `/workflow/task/pageByAllTaskFinish` | FlwTaskController.pageByAllTaskFinish |
| GET | `/workflow/task/pageByAllTaskWait` | FlwTaskController.pageByAllTaskWait |
| GET | `/workflow/task/pageByTaskCopy` | FlwTaskController.pageByTaskCopy |
| GET | `/workflow/task/pageByTaskFinish` | FlwTaskController.pageByTaskFinish |
| GET | `/workflow/task/pageByTaskWait` | FlwTaskController.pageByTaskWait |
| POST | `/workflow/task/startWorkFlow` | FlwTaskController.startWorkFlow |
| POST | `/workflow/task/taskOperation/{taskOperation}` | FlwTaskController.taskOperation |
| POST | `/workflow/task/terminationTask` | FlwTaskController.terminationTask |
| PUT | `/workflow/task/updateAssignee/{userId}` | FlwTaskController.updateAssignee |
| POST | `/workflow/task/urgeTask` | FlwTaskController.urgeTask |

### `mag-module-stream`（14）— 实时流（设备 ingest/遥测/控制/指标）

| 动词 | 路径 | Controller.method |
|---|---|---|
| POST | `/mag/control/` | MagStreamControlController.submit |
| GET | `/mag/control/audits` | MagStreamControlController.audits |
| GET | `/mag/dashboard/throughput-trend` | MagLiveDataController.dashboardThroughputTrend |
| GET | `/mag/devices/{deviceId}/snapshot` | MagStreamSnapshotController.snapshot |
| GET | `/mag/gateway/live/metrics` | MagLiveDataController.gatewayLiveMetrics |
| GET | `/mag/gateway/live/summary` | MagLiveDataController.gatewayLiveSummary |
| GET | `/mag/monitor/metrics` | MagStreamMetricsController.metrics |
| GET | `/mag/monitor/positions` | MagLiveDataController.monitorPositions |
| GET | `/mag/monitor/snapshot-all` | MagLiveDataController.monitorSnapshotAll |
| GET | `/mag/monitor/telemetry/recent` | MagLiveDataController.monitorTelemetryRecent |
| POST | `/mag/monitor/trace/send` | MagLiveDataController.traceSend |
| POST | `/mag/stream/ingest` | MagStreamIngestController.ingest |
| POST | `/mag/stream/mission/reply` | MagStreamMissionReplyController.reply |
| POST | `/mag/stream/transfer/progress` | MagStreamTransferController.progress |

### `mag-module-openapi`（2）— 对外开放 API（签名鉴权）

| 动词 | 路径 | Controller.method |
|---|---|---|
| GET | `/open-api/mag/bootstrap` | MagOpenApiProxyController.bootstrap |
| POST | `/open-api/mag/token` | MagOpenApiController.token |

### `mag-infra`（1）— 本地对象存储文件

| 动词 | 路径 | Controller.method |
|---|---|---|
| GET | `/resource/oss/file/**` | LocalOssFileController.get |
