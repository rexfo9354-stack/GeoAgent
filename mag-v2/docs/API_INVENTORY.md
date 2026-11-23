# 后端 REST API 全景清单（mag-v2）
>
  来源：`mag-v2/backend/scripts/api_inventory_scan.py` 静态扫描（P3-1：本文件由脚本生成，勿手改 §1/§2/§5；手写节 §3/§4 原样保留；生成时间以 git 提交为准）

## 1. 总量与分布
| 维度 | 数据 |
|---|---|
| Controller | 101 个 |
| 端点总数 | **585** |
| HTTP 动词 | GET 272 · POST 192 · PUT 70 · DELETE 51 |

**按模块：**

| 模块 | 端点数 |
|---|---|
| `mag-infra` | 3 |
| `mag-module-biz` | 31 |
| `mag-module-openapi` | 2 |
| `mag-module-stream` | 20 |
| `mag-module-system` | 147 |
| `mag-module-workflow` | 61 |
| `mag-security` | 6 |
| `other` | 315 |

**按路径前缀 TOP：**

```
mag/model                                    37
model/v1                                     33
agent/v1                                     30
mag/agent                                    23
knowledge/v1                                 21
system/user                                  20
mag/knowledge                                19
workflow/task                                16
system/dict                                  15
system/role                                  15
mag/mission                                  15
mag/spatial                                  14
```

## 2. RESTful 风格画像（脚本口径：静态可判部分）
| 样式 | 数量 |
|---|---|
| 集合资源（同路径多动词复用） | 52 |
| 动作型/列表型端点（list / export / getInfo / sync…） | 106 |
| 标准资源 路径参数 `{…Id}` 结尾形态估算 | 129 |

> 深度风格评价与瑕疵清单见 §3/§4（手写节，人工维护）。

<!-- ===== 以下 §3/§4 为人工评审节，脚本生成时原样保留 ===== -->
## 3. 匿名放行面（安全清单，实测验证）
来源 `SaTokenWebConfig.AUTH_EXCLUDES`：
| 路径 | 用途 | 实测 |
|---|---|---|
| `/auth/login` `/auth/logout` `/auth/code` | 登录面 | 正常 |
| `/mag/stream/ingest` `/mag/stream/mission/reply`（及别名 `/mag/mission/receipt`）`/mag/stream/transfer/progress` | 网关回传（ingest 密钥）；回执由 `MagMissionReceiptController`（mission 模块） | ✅ 空 body → code 400 |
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

## 5. 全量端点清单（脚本生成）

### `mag-infra`（3）

| 动词 | 路径 | Controller.method |
|---|---|---|
| GET | `/mag/infra/outbox/sample` | MagOutboxReliabilityController.sampleNow |
| GET | `/mag/infra/outbox/stats` | MagOutboxReliabilityController.stats |
| GET | `/resource/oss/file/**` | LocalOssFileController.get |

### `mag-module-biz`（31）

| 动词 | 路径 | Controller.method |
|---|---|---|
| GET | `/mag/alerts/bootstrap` | MagBootstrapController.alertsPageBootstrap |
| GET | `/mag/analysis/missions` | MagAnalysisController.missions |
| GET | `/mag/analysis/overview` | MagAnalysisController.overview |
| GET | `/mag/api/bootstrap` | MagBootstrapController.apiPageBootstrap |
| GET | `/mag/audit/bootstrap` | MagBootstrapController.auditPageBootstrap |
| GET | `/mag/bootstrap` | MagBootstrapController.bootstrap |
| GET | `/mag/curves/bootstrap` | MagBootstrapController.curvesPageBootstrap |
| GET | `/mag/curves/series` | MagCurvesController.series |
| GET | `/mag/dashboard/kpi` | MagDashboardController.kpi |
| GET | `/mag/dashboard/map-overlay` | MagDashboardController.mapOverlay |
| GET | `/mag/dashboard/situation` | MagDashboardController.situation |
| GET | `/mag/dashboard/throughput-trend` | MagDashboardController.throughputTrend |
| GET | `/mag/dashboard/todos` | MagDashboardController.todos |
| GET | `/mag/data/bootstrap` | MagBootstrapController.dataPageBootstrap |
| GET | `/mag/datasource/bootstrap` | MagBootstrapController.datasourcePageBootstrap |
| GET | `/mag/device/bootstrap` | MagDeviceBootstrapController.bootstrap |
| GET | `/mag/gaps/bootstrap` | MagBootstrapController.gapsPageBootstrap |
| POST | `/mag/gaps/checklist/{id}/status` | MagBootstrapController.gapChecklistStatus |
| GET | `/mag/gateway/bootstrap` | MagBootstrapController.gatewayPageBootstrap |
| GET | `/mag/infra/status` | MagInfraController.status |
| GET | `/mag/magmap/bootstrap` | MagBootstrapController.magmapPageBootstrap |
| GET | `/mag/monitor/bootstrap` | MagBootstrapController.monitorPageBootstrap |
| GET | `/mag/ops/bootstrap` | MagBootstrapController.opsPageBootstrap |
| GET | `/mag/production/bootstrap` | MagBootstrapController.productionPageBootstrap |
| GET | `/mag/python/bootstrap` | MagBootstrapController.pythonPageBootstrap |
| GET | `/mag/replay/bootstrap` | MagBootstrapController.replayPageBootstrap |
| GET | `/mag/replay/meta` | MagReplayController.meta |
| GET | `/mag/replay/nav` | MagReplayController.nav |
| GET | `/mag/replay/series` | MagReplayController.series |
| GET | `/mag/system/bootstrap` | MagBootstrapController.systemPageBootstrap |
| GET | `/mag/telemetry/series` | MagTelemetryController.series |

### `mag-module-openapi`（2）

| 动词 | 路径 | Controller.method |
|---|---|---|
| GET | `/open-api/mag/bootstrap` | MagOpenApiProxyController.bootstrap |
| POST | `/open-api/mag/token` | MagOpenApiController.token |

### `mag-module-stream`（20）

| 动词 | 路径 | Controller.method |
|---|---|---|
| POST | `/internal/stream/query` | StreamInternalQueryController.query |
| POST | `/mag/control` | MagStreamControlController.submit |
| GET | `/mag/control/audits` | MagStreamControlController.audits |
| GET | `/mag/devices/{deviceId}/snapshot` | MagStreamSnapshotController.snapshot |
| GET | `/mag/gateway/live/metrics` | MagLiveDataController.gatewayLiveMetrics |
| GET | `/mag/gateway/live/summary` | MagLiveDataController.gatewayLiveSummary |
| GET | `/mag/monitor/metrics` | MagStreamMetricsController.metrics |
| GET | `/mag/monitor/positions` | MagLiveDataController.monitorPositions |
| GET | `/mag/monitor/snapshot-all` | MagLiveDataController.monitorSnapshotAll |
| GET | `/mag/monitor/space-weather` | MagLiveDataController.spaceWeather |
| GET | `/mag/monitor/telemetry/recent` | MagLiveDataController.monitorTelemetryRecent |
| POST | `/mag/monitor/trace/send` | MagLiveDataController.traceSend |
| POST | `/mag/stream/ingest` | MagStreamIngestController.ingest |
| GET | `/mag/stream/mag-frames/magnetic` | MagFrameController.magnetic |
| POST | `/mag/stream/transfer/progress` | MagStreamTransferController.progress |
| POST | `/mag/transfer` | MagTransferController.add |
| PUT | `/mag/transfer` | MagTransferController.edit |
| GET | `/mag/transfer/list` | MagTransferController.list |
| DELETE | `/mag/transfer/{ids}` | MagTransferController.remove |
| GET | `/mag/transfer/{id}` | MagTransferController.info |

### `mag-module-system`（147）

| 动词 | 路径 | Controller.method |
|---|---|---|
| GET | `/` | IndexController.index |
| GET | `/auth/binding/{source}` | AuthExtensionController.authBinding |
| POST | `/auth/register` | AuthExtensionController.register |
| POST | `/auth/social/callback` | AuthExtensionController.socialCallback |
| DELETE | `/auth/unlock/{socialId}` | AuthExtensionController.unlockSocial |
| POST | `/mag/gis/types/sync-dict` | MagGisDictSyncController.syncDict |
| GET | `/monitor/cache` | CacheController.getInfo |
| DELETE | `/monitor/loginInfo/clean` | SysLoginInfoController.clean |
| POST | `/monitor/loginInfo/export` | SysLoginInfoController.export |
| GET | `/monitor/loginInfo/list` | SysLoginInfoController.list |
| GET | `/monitor/loginInfo/unlock/{userName}` | SysLoginInfoController.unlock |
| DELETE | `/monitor/loginInfo/{infoIds}` | SysLoginInfoController.remove |
| GET | `/monitor/online` | SysUserOnlineController.getInfo |
| GET | `/monitor/online/list` | SysUserOnlineController.list |
| DELETE | `/monitor/online/myself/{tokenId}` | SysUserOnlineController.remove |
| DELETE | `/monitor/online/{tokenId}` | SysUserOnlineController.forceLogout |
| DELETE | `/monitor/operlog/clean` | SysOperlogController.clean |
| POST | `/monitor/operlog/export` | SysOperlogController.export |
| GET | `/monitor/operlog/list` | SysOperlogController.list |
| DELETE | `/monitor/operlog/{operIds}` | SysOperlogController.remove |
| GET | `/resource/email/code` | ResourceCodeController.emailCode |
| GET | `/resource/message/box` | SysMessageController.getBox |
| POST | `/resource/oss/config` | SysOssConfigController.add |
| PUT | `/resource/oss/config` | SysOssConfigController.edit |
| PUT | `/resource/oss/config/changeStatus` | SysOssConfigController.changeStatus |
| GET | `/resource/oss/config/list` | SysOssConfigController.list |
| DELETE | `/resource/oss/config/{ossConfigIds}` | SysOssConfigController.remove |
| GET | `/resource/oss/config/{ossConfigId}` | SysOssConfigController.getInfo |
| GET | `/resource/oss/download/{ossId}` | SysOssController.download |
| GET | `/resource/oss/list` | SysOssController.list |
| GET | `/resource/oss/listByIds/{ossIds}` | SysOssController.listByIds |
| POST | `/resource/oss/upload` | SysOssController.upload |
| DELETE | `/resource/oss/{ossIds}` | SysOssController.remove |
| GET | `/resource/sms/code` | ResourceCodeController.smsCode |
| POST | `/system/client` | SysClientController.add |
| PUT | `/system/client` | SysClientController.edit |
| PUT | `/system/client/changeStatus` | SysClientController.changeStatus |
| POST | `/system/client/export` | SysClientController.export |
| GET | `/system/client/list` | SysClientController.list |
| DELETE | `/system/client/{ids}` | SysClientController.remove |
| GET | `/system/client/{id}` | SysClientController.getInfo |
| POST | `/system/config` | SysConfigController.add |
| PUT | `/system/config` | SysConfigController.edit |
| GET | `/system/config/configKey/{configKey}` | SysConfigController.getConfigKey |
| POST | `/system/config/export` | SysConfigController.export |
| GET | `/system/config/list` | SysConfigController.list |
| DELETE | `/system/config/refreshCache` | SysConfigController.refreshCache |
| PUT | `/system/config/updateByKey` | SysConfigController.updateByKey |
| DELETE | `/system/config/{configIds}` | SysConfigController.remove |
| GET | `/system/config/{configId}` | SysConfigController.getInfo |
| POST | `/system/dept` | SysDeptController.add |
| PUT | `/system/dept` | SysDeptController.edit |
| GET | `/system/dept/list` | SysDeptController.list |
| GET | `/system/dept/list/exclude/{deptId}` | SysDeptController.excludeChild |
| GET | `/system/dept/optionselect` | SysDeptController.optionselect |
| DELETE | `/system/dept/{deptId}` | SysDeptController.remove |
| GET | `/system/dept/{deptId}` | SysDeptController.getInfo |
| POST | `/system/dict/data` | SysDictDataController.add |
| PUT | `/system/dict/data` | SysDictDataController.edit |
| POST | `/system/dict/data/export` | SysDictDataController.export |
| GET | `/system/dict/data/list` | SysDictDataController.list |
| GET | `/system/dict/data/type/{dictType}` | SysDictDataController.dictType |
| DELETE | `/system/dict/data/{dictCodes}` | SysDictDataController.remove |
| GET | `/system/dict/data/{dictCode}` | SysDictDataController.getInfo |
| POST | `/system/dict/type` | SysDictTypeController.add |
| PUT | `/system/dict/type` | SysDictTypeController.edit |
| POST | `/system/dict/type/export` | SysDictTypeController.export |
| GET | `/system/dict/type/list` | SysDictTypeController.list |
| GET | `/system/dict/type/optionselect` | SysDictTypeController.optionselect |
| DELETE | `/system/dict/type/refreshCache` | SysDictTypeController.refreshCache |
| DELETE | `/system/dict/type/{dictIds}` | SysDictTypeController.remove |
| GET | `/system/dict/type/{dictId}` | SysDictTypeController.getInfo |
| POST | `/system/menu` | SysMenuController.add |
| PUT | `/system/menu` | SysMenuController.edit |
| DELETE | `/system/menu/cascade/{menuIds}` | SysMenuController.remove |
| GET | `/system/menu/getRouters` | SysMenuController.getRouters |
| GET | `/system/menu/list` | SysMenuController.list |
| GET | `/system/menu/roleMenuTreeselect/{roleId}` | SysMenuController.roleMenuTreeselect |
| GET | `/system/menu/treeselect` | SysMenuController.treeselect |
| DELETE | `/system/menu/{menuId}` | SysMenuController.remove |
| GET | `/system/menu/{menuId}` | SysMenuController.getInfo |
| POST | `/system/notice` | SysNoticeController.add |
| PUT | `/system/notice` | SysNoticeController.edit |
| GET | `/system/notice/list` | SysNoticeController.list |
| DELETE | `/system/notice/{noticeIds}` | SysNoticeController.remove |
| GET | `/system/notice/{noticeId}` | SysNoticeController.getInfo |
| POST | `/system/post` | SysPostController.add |
| PUT | `/system/post` | SysPostController.edit |
| GET | `/system/post/deptTree` | SysPostController.deptTree |
| POST | `/system/post/export` | SysPostController.export |
| GET | `/system/post/list` | SysPostController.list |
| GET | `/system/post/optionselect` | SysPostController.optionselect |
| DELETE | `/system/post/{postIds}` | SysPostController.remove |
| GET | `/system/post/{postId}` | SysPostController.getInfo |
| POST | `/system/role` | SysRoleController.add |
| PUT | `/system/role` | SysRoleController.edit |
| GET | `/system/role/authUser/allocatedList` | SysRoleController.allocatedList |
| PUT | `/system/role/authUser/cancel` | SysRoleController.cancelAuthUser |
| PUT | `/system/role/authUser/cancelAll` | SysRoleController.cancelAuthUserAll |
| PUT | `/system/role/authUser/selectAll` | SysRoleController.selectAuthUserAll |
| GET | `/system/role/authUser/unallocatedList` | SysRoleController.unallocatedList |
| PUT | `/system/role/changeStatus` | SysRoleController.changeStatus |
| GET | `/system/role/deptTree/{roleId}` | SysRoleController.roleDeptTreeselect |
| POST | `/system/role/export` | SysRoleController.export |
| GET | `/system/role/list` | SysRoleController.list |
| GET | `/system/role/optionselect` | SysRoleController.optionselect |
| PUT | `/system/role/permission` | SysRoleController.editPermission |
| DELETE | `/system/role/{roleIds}` | SysRoleController.remove |
| GET | `/system/role/{roleId}` | SysRoleController.getInfo |
| GET | `/system/social/list` | SysSocialController.list |
| POST | `/system/tenant` | MagTenantController.add |
| PUT | `/system/tenant` | MagTenantController.edit |
| GET | `/system/tenant/list` | MagTenantController.list |
| DELETE | `/system/tenant/{ids}` | MagTenantController.remove |
| GET | `/system/tenant/{id}` | MagTenantController.getInfo |
| GET | `/system/user` | SysUserController.getInfo |
| POST | `/system/user` | SysUserController.add |
| PUT | `/system/user` | SysUserController.edit |
| PUT | `/system/user/authRole` | SysUserController.insertAuthRole |
| GET | `/system/user/authRole/{userId}` | SysUserController.authRole |
| PUT | `/system/user/changeStatus` | SysUserController.changeStatus |
| GET | `/system/user/deptTree` | SysUserController.deptTree |
| POST | `/system/user/export` | SysUserController.export |
| GET | `/system/user/getInfo` | SysUserController.getInfo |
| POST | `/system/user/importData` | SysUserController.importData |
| POST | `/system/user/importTemplate` | SysUserController.importTemplate |
| GET | `/system/user/list` | SysUserController.list |
| GET | `/system/user/list/dept/{deptId}` | SysUserController.listByDept |
| GET | `/system/user/optionselect` | SysUserController.optionselect |
| GET | `/system/user/profile` | SysProfileController.profile |
| PUT | `/system/user/profile` | SysProfileController.updateProfile |
| PUT | `/system/user/profile/updatePwd` | SysProfileController.updatePwd |
| PUT | `/system/user/resetPwd` | SysUserController.resetPwd |
| GET | `/system/user/unlock/{userId}` | SysUserController.unlock |
| DELETE | `/system/user/{userIds}` | SysUserController.remove |
| PUT | `/tool/gen` | GenController.editSave |
| GET | `/tool/gen/batchGenCode` | GenController.batchGenCode |
| GET | `/tool/gen/column/{tableId}` | GenController.columnList |
| GET | `/tool/gen/db/list` | GenController.dataList |
| GET | `/tool/gen/download/{tableId}` | GenController.download |
| GET | `/tool/gen/getDataNames` | GenController.getCurrentDataSourceNameList |
| POST | `/tool/gen/importTable` | GenController.importTableSave |
| GET | `/tool/gen/list` | GenController.genList |
| GET | `/tool/gen/preview/{tableId}` | GenController.preview |
| GET | `/tool/gen/synchDb/{tableId}` | GenController.synchDb |
| DELETE | `/tool/gen/{tableIds}` | GenController.remove |
| GET | `/tool/gen/{tableId}` | GenController.getInfo |

### `mag-module-workflow`（61）

| 动词 | 路径 | Controller.method |
|---|---|---|
| POST | `/workflow/category` | FlwCategoryController.add |
| PUT | `/workflow/category` | FlwCategoryController.edit |
| GET | `/workflow/category/categoryTree` | FlwCategoryController.categoryTree |
| POST | `/workflow/category/export` | FlwCategoryController.export |
| GET | `/workflow/category/list` | FlwCategoryController.list |
| DELETE | `/workflow/category/{categoryId}` | FlwCategoryController.remove |
| GET | `/workflow/category/{categoryId}` | FlwCategoryController.getInfo |
| POST | `/workflow/definition` | FlwDefinitionController.add |
| PUT | `/workflow/definition` | FlwDefinitionController.edit |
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
| GET | `/workflow/definition/{id}` | FlwDefinitionController.getInfo |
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
| POST | `/workflow/leave` | TestLeaveController.add |
| PUT | `/workflow/leave` | TestLeaveController.edit |
| POST | `/workflow/leave/export` | TestLeaveController.export |
| GET | `/workflow/leave/list` | TestLeaveController.list |
| POST | `/workflow/leave/submitAndFlowStart` | TestLeaveController.submitAndFlowStart |
| DELETE | `/workflow/leave/{ids}` | TestLeaveController.remove |
| GET | `/workflow/leave/{id}` | TestLeaveController.getInfo |
| POST | `/workflow/spel` | FlwSpelController.add |
| PUT | `/workflow/spel` | FlwSpelController.edit |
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

### `mag-security`（6）

| 动词 | 路径 | Controller.method |
|---|---|---|
| GET | `/auth/code` | CaptchaController.code |
| POST | `/auth/login` | AuthController.login |
| POST | `/auth/logout` | AuthController.logout |
| GET | `/auth/me` | AuthController.me |
| POST | `/auth/switch-tenant` | AuthController.switchTenant |
| GET | `/auth/tenants` | AuthController.tenants |

### `other`（315）

| 动词 | 路径 | Controller.method |
|---|---|---|
| GET | `/agent/v1/catalog` | MagAgentApiController.catalog |
| POST | `/agent/v1/chat` | MagAgentApiController.chat |
| POST | `/agent/v1/chat/stream` | MagAgentApiController.chatStream |
| POST | `/agent/v1/dialog/reset` | MagAgentApiController.dialogReset |
| GET | `/agent/v1/dialog/state` | MagAgentApiController.dialogState |
| POST | `/agent/v1/dispatch/decision` | MagAgentApiController.dispatchDecision |
| POST | `/agent/v1/dispatch/run` | MagAgentApiController.dispatchRun |
| GET | `/agent/v1/dispatch/status` | MagAgentApiController.dispatchStatus |
| POST | `/agent/v1/duty/briefing` | MagAgentApiController.dutyBriefing |
| POST | `/agent/v1/eval/faithfulness` | MagAgentApiController.evalFaithfulness |
| GET | `/agent/v1/gis/commands/catalog` | GisSceneCommandController.catalog |
| GET | `/agent/v1/marketplace/tools` | MagToolMarketplaceController.list |
| GET | `/agent/v1/marketplace/tools/{id}` | MagToolMarketplaceController.get |
| POST | `/agent/v1/marketplace/tools/{id}/install` | MagToolMarketplaceController.install |
| GET | `/agent/v1/mcp/audit` | MagAgentApiController.mcpAudit |
| POST | `/agent/v1/mcp/call` | MagAgentApiController.mcpCall |
| GET | `/agent/v1/mcp/servers` | MagAgentApiController.mcpServers |
| PUT | `/agent/v1/mcp/servers` | MagAgentApiController.mcpUpsertServer |
| POST | `/agent/v1/mcp/servers/sync` | MagAgentApiController.mcpSyncServers |
| DELETE | `/agent/v1/mcp/servers/{name}` | MagAgentApiController.mcpDeleteServer |
| POST | `/agent/v1/mcp/servers/{name}/refresh` | MagAgentApiController.mcpRefreshServer |
| GET | `/agent/v1/mcp/tools` | MagAgentApiController.mcpTools |
| POST | `/agent/v1/multi/run` | MagAgentApiController.multiRun |
| GET | `/agent/v1/tools/devices` | MagAgentApiController.devices |
| POST | `/agent/v1/tools/geomag/grid` | MagAgentApiController.geomagGrid |
| POST | `/agent/v1/tools/geomag/point` | MagAgentApiController.geomagPoint |
| GET | `/agent/v1/tools/missions` | MagAgentApiController.missions |
| POST | `/agent/v1/tools/missions/dispatch/execute` | MagAgentApiController.execute |
| GET | `/agent/v1/tools/missions/{id}` | MagAgentApiController.mission |
| POST | `/agent/v1/tools/missions/{id}/dispatch/prepare` | MagAgentApiController.prepare |
| POST | `/internal/alarm/query` | AlarmInternalQueryController.query |
| POST | `/internal/device/query` | DeviceInternalQueryController.query |
| POST | `/internal/mission/query` | MissionInternalQueryController.query |
| POST | `/internal/product/query` | ProductInternalQueryController.query |
| POST | `/internal/spatial/query` | SpatialInternalQueryController.query |
| GET | `/knowledge/v1/collections` | MagKnowledgeController.collections |
| POST | `/knowledge/v1/collections` | MagKnowledgeController.createCollection |
| GET | `/knowledge/v1/documents` | MagKnowledgeController.list |
| POST | `/knowledge/v1/documents` | MagKnowledgeController.ingest |
| POST | `/knowledge/v1/documents/async` | MagKnowledgeController.ingestAsync |
| POST | `/knowledge/v1/documents/upload` | MagKnowledgeController.upload |
| DELETE | `/knowledge/v1/documents/{id}` | MagKnowledgeController.delete |
| GET | `/knowledge/v1/documents/{id}/chunks` | MagKnowledgeController.chunks |
| POST | `/knowledge/v1/documents/{id}/reembed` | MagKnowledgeController.reembed |
| GET | `/knowledge/v1/eval/cases` | MagEvalController.cases |
| POST | `/knowledge/v1/eval/cases` | MagEvalController.createCase |
| POST | `/knowledge/v1/eval/cases/batch` | MagEvalController.batchCases |
| DELETE | `/knowledge/v1/eval/cases/{id}` | MagEvalController.deleteCase |
| POST | `/knowledge/v1/eval/run` | MagEvalController.run |
| POST | `/knowledge/v1/eval/run/matrix` | MagEvalController.runMatrix |
| GET | `/knowledge/v1/eval/runs` | MagEvalController.runs |
| GET | `/knowledge/v1/eval/runs/batch/{batchId}` | MagEvalController.batch |
| GET | `/knowledge/v1/eval/runs/{id}` | MagEvalController.runDetail |
| POST | `/knowledge/v1/search` | MagKnowledgeController.search |
| POST | `/knowledge/v1/search/debug` | MagKnowledgeController.searchDebug |
| GET | `/knowledge/v1/tasks/{id}` | MagKnowledgeController.task |
| POST | `/mag/agent/chat` | MagAgentChatController.chat |
| POST | `/mag/agent/chat/stream` | MagAgentChatController.chatStream |
| POST | `/mag/agent/dashboard-chat` | MagAgentChatController.dashboardChat |
| POST | `/mag/agent/duty/briefing` | MagAgentChatController.dutyBriefing |
| POST | `/mag/agent/gis-ask` | MagAgentChatController.gisAsk |
| POST | `/mag/agent/multi/run` | MagAgentChatController.multiRun |
| GET | `/mag/agent/runs/recent` | MagAgentChatController.recent |
| GET | `/mag/agent/runs/{runId}` | MagAgentChatController.run |
| GET | `/mag/agent/tools/alarms` | MagAgentToolController.alarms |
| GET | `/mag/agent/tools/catalog` | MagAgentToolController.catalog |
| POST | `/mag/agent/tools/chat` | MagAgentToolController.chat |
| GET | `/mag/agent/tools/device-inspect` | MagAgentToolController.deviceInspect |
| GET | `/mag/agent/tools/devices` | MagAgentToolController.devices |
| GET | `/mag/agent/tools/duty-briefing` | MagAgentToolController.dutyBriefing |
| GET | `/mag/agent/tools/kpi` | MagAgentToolController.kpi |
| GET | `/mag/agent/tools/missions` | MagAgentToolController.missions |
| POST | `/mag/agent/tools/missions/dispatch/execute` | MagAgentToolController.executeDispatch |
| GET | `/mag/agent/tools/missions/{id}` | MagAgentToolController.mission |
| POST | `/mag/agent/tools/missions/{id}/dispatch/prepare` | MagAgentToolController.prepareDispatch |
| POST | `/mag/agent/tools/run-log` | MagAgentToolController.runLog |
| GET | `/mag/agent/tools/spatial` | MagAgentToolController.spatial |
| GET | `/mag/agent/tools/workflows` | MagAgentToolController.workflows |
| POST | `/mag/agent/tools/workflows/run` | MagAgentToolController.runWorkflow |
| POST | `/mag/alarm` | MagAlarmController.add |
| PUT | `/mag/alarm` | MagAlarmController.edit |
| GET | `/mag/alarm/anomaly/points` | MagAnomalyController.points |
| GET | `/mag/alarm/anomaly/rules` | MagAnomalyController.rules |
| POST | `/mag/alarm/anomaly/scan` | MagAnomalyController.scan |
| GET | `/mag/alarm/anomaly/stats` | MagAnomalyController.stats |
| GET | `/mag/alarm/list` | MagAlarmController.list |
| DELETE | `/mag/alarm/{ids}` | MagAlarmController.remove |
| GET | `/mag/alarm/{id}` | MagAlarmController.info |
| POST | `/mag/alarm/{id}/ack` | MagAlarmController.ack |
| POST | `/mag/alarm/{id}/assign` | MagAlarmController.assign |
| GET | `/mag/algo/bootstrap` | MagAlgoController.bootstrap |
| GET | `/mag/algo/task/list` | MagAlgoController.taskList |
| GET | `/mag/algo/task/{id}/quality-report` | MagAlgoController.taskQualityReport |
| GET | `/mag/algo/task/{id}/shards` | MagAlgoController.taskShards |
| POST | `/mag/audit` | MagAuditController.add |
| GET | `/mag/audit/list` | MagAuditController.list |
| POST | `/mag/calib` | MagCalibController.add |
| PUT | `/mag/calib` | MagCalibController.edit |
| GET | `/mag/calib/list` | MagCalibController.list |
| DELETE | `/mag/calib/{ids}` | MagCalibController.remove |
| GET | `/mag/calib/{id}` | MagCalibController.info |
| POST | `/mag/cert` | MagCertController.add |
| PUT | `/mag/cert` | MagCertController.edit |
| GET | `/mag/cert/list` | MagCertController.list |
| DELETE | `/mag/cert/{ids}` | MagCertController.remove |
| POST | `/mag/cert/{ids}/revoke` | MagCertController.revoke |
| GET | `/mag/cert/{id}` | MagCertController.info |
| GET | `/mag/coverage/list` | MagCoverageController.list |
| GET | `/mag/coverage/{magMapId}` | MagCoverageController.byMap |
| GET | `/mag/data/search` | MagDataController.search |
| POST | `/mag/datasource` | MagDataSourceController.add |
| PUT | `/mag/datasource` | MagDataSourceController.edit |
| GET | `/mag/datasource/list` | MagDataSourceController.list |
| DELETE | `/mag/datasource/{ids}` | MagDataSourceController.remove |
| GET | `/mag/datasource/{id}` | MagDataSourceController.info |
| POST | `/mag/device` | MagDeviceController.add |
| PUT | `/mag/device` | MagDeviceController.edit |
| GET | `/mag/device/list` | MagDeviceController.list |
| DELETE | `/mag/device/{ids}` | MagDeviceController.remove |
| GET | `/mag/device/{id}` | MagDeviceController.info |
| POST | `/mag/dify/logout` | MagDifySsoController.logout |
| POST | `/mag/dify/sso` | MagDifySsoController.sso |
| GET | `/mag/gis/bootstrap` | MagGisController.gisBootstrap |
| GET | `/mag/gis/tree` | MagGisController.tree |
| GET | `/mag/gis/types` | MagGisController.types |
| POST | `/mag/group` | MagDeviceGroupController.add |
| PUT | `/mag/group` | MagDeviceGroupController.edit |
| GET | `/mag/group/list` | MagDeviceGroupController.list |
| DELETE | `/mag/group/{ids}` | MagDeviceGroupController.remove |
| GET | `/mag/group/{id}` | MagDeviceGroupController.info |
| POST | `/mag/gw` | MagGwController.add |
| PUT | `/mag/gw` | MagGwController.edit |
| GET | `/mag/gw/list` | MagGwController.list |
| DELETE | `/mag/gw/{ids}` | MagGwController.remove |
| GET | `/mag/gw/{id}` | MagGwController.info |
| POST | `/mag/infra/geoserver/sync` | MagInfraSyncController.geoserverSync |
| POST | `/mag/infra/postgis/sync-resume` | MagInfraSyncController.postgisSyncResume |
| GET | `/mag/infra/postgis/sync-status` | MagInfraSyncController.postgisSyncStatus |
| GET | `/mag/knowledge/collections` | MagKnowledgeBffController.collections |
| POST | `/mag/knowledge/collections` | MagKnowledgeBffController.createCollection |
| GET | `/mag/knowledge/documents` | MagKnowledgeBffController.list |
| POST | `/mag/knowledge/documents` | MagKnowledgeBffController.ingest |
| POST | `/mag/knowledge/documents/upload` | MagKnowledgeBffController.upload |
| DELETE | `/mag/knowledge/documents/{id}` | MagKnowledgeBffController.delete |
| GET | `/mag/knowledge/documents/{id}/chunks` | MagKnowledgeBffController.chunks |
| POST | `/mag/knowledge/documents/{id}/reembed` | MagKnowledgeBffController.reembed |
| GET | `/mag/knowledge/eval/cases` | MagKnowledgeBffController.evalCases |
| POST | `/mag/knowledge/eval/cases` | MagKnowledgeBffController.evalCaseCreate |
| DELETE | `/mag/knowledge/eval/cases/{id}` | MagKnowledgeBffController.evalCaseDelete |
| POST | `/mag/knowledge/eval/run` | MagKnowledgeBffController.evalRun |
| POST | `/mag/knowledge/eval/run/matrix` | MagKnowledgeBffController.evalRunMatrix |
| GET | `/mag/knowledge/eval/runs` | MagKnowledgeBffController.evalRuns |
| GET | `/mag/knowledge/eval/runs/batch/{batchId}` | MagKnowledgeBffController.evalBatch |
| GET | `/mag/knowledge/eval/runs/{id}` | MagKnowledgeBffController.evalRunDetail |
| POST | `/mag/knowledge/search` | MagKnowledgeBffController.search |
| POST | `/mag/knowledge/search/debug` | MagKnowledgeBffController.searchDebug |
| GET | `/mag/knowledge/tasks/{id}` | MagKnowledgeBffController.task |
| POST | `/mag/mapprod` | MagMapProdController.add |
| PUT | `/mag/mapprod` | MagMapProdController.edit |
| GET | `/mag/mapprod/list` | MagMapProdController.list |
| DELETE | `/mag/mapprod/{ids}` | MagMapProdController.remove |
| GET | `/mag/mapprod/{id}` | MagMapProdController.info |
| POST | `/mag/mapprod/{id}/deprecate` | MagMapProdController.deprecate |
| POST | `/mag/mapprod/{id}/gray` | MagMapProdController.gray |
| POST | `/mag/mapprod/{id}/publish` | MagMapProdController.publish |
| POST | `/mag/mapprod/{id}/retest` | MagMapProdController.retest |
| GET | `/mag/mapprod/{id}/surface-grid` | MagMapProdController.getSurfaceGrid |
| PUT | `/mag/mapprod/{id}/surface-grid` | MagMapProdController.saveSurfaceGrid |
| GET | `/mag/mcp/servers` | MagMcpServerController.list |
| POST | `/mag/mcp/servers` | MagMcpServerController.create |
| DELETE | `/mag/mcp/servers/{id}` | MagMcpServerController.delete |
| PUT | `/mag/mcp/servers/{id}` | MagMcpServerController.update |
| PUT | `/mag/mcp/servers/{id}/enabled` | MagMcpServerController.setEnabled |
| POST | `/mag/mcp/servers/{id}/refresh` | MagMcpServerController.refresh |
| POST | `/mag/mcp/sync` | MagMcpServerController.sync |
| POST | `/mag/mission` | MagMissionController.add |
| PUT | `/mag/mission` | MagMissionController.edit |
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
| GET | `/mag/model/apps` | MagModelBffController.appList |
| POST | `/mag/model/apps` | MagModelBffController.appCreate |
| PUT | `/mag/model/apps/{appKey}` | MagModelBffController.appUpdate |
| POST | `/mag/model/apps/{appKey}/debug` | MagModelBffController.appDebug |
| POST | `/mag/model/apps/{appKey}/debug/stream` | MagModelBffController.appDebugStream |
| PUT | `/mag/model/apps/{appKey}/disable` | MagModelBffController.appDisable |
| POST | `/mag/model/apps/{appKey}/freeze-prompt` | MagModelBffController.appFreezePrompt |
| GET | `/mag/model/apps/{appKey}/precheck` | MagModelBffController.appPrecheck |
| POST | `/mag/model/apps/{appKey}/rotate-key` | MagModelBffController.appRotateKey |
| GET | `/mag/model/marketplace` | MagModelBffController.marketplaceList |
| GET | `/mag/model/marketplace/tools` | MagModelBffController.toolMarketplaceList |
| GET | `/mag/model/marketplace/tools/{id}` | MagModelBffController.toolMarketplaceGet |
| POST | `/mag/model/marketplace/tools/{id}/install` | MagModelBffController.toolMarketplaceInstall |
| GET | `/mag/model/marketplace/{id}` | MagModelBffController.marketplaceGet |
| POST | `/mag/model/marketplace/{id}/install` | MagModelBffController.marketplaceInstall |
| POST | `/mag/model/mcp/call` | MagModelBffController.mcpCall |
| GET | `/mag/model/mcp/servers` | MagModelBffController.mcpServers |
| GET | `/mag/model/mcp/tools` | MagModelBffController.mcpTools |
| GET | `/mag/model/prompts` | MagModelBffController.promptList |
| POST | `/mag/model/prompts` | MagModelBffController.promptCreate |
| PUT | `/mag/model/prompts/{code}` | MagModelBffController.promptUpdate |
| PUT | `/mag/model/prompts/{code}/disable` | MagModelBffController.promptDisable |
| POST | `/mag/model/prompts/{code}/run` | MagModelBffController.promptRun |
| GET | `/mag/model/prompts/{code}/versions` | MagModelBffController.promptVersions |
| GET | `/mag/model/prompts/{code}/versions/{version}` | MagModelBffController.promptVersion |
| POST | `/mag/model/prompts/{code}/versions/{version}/restore` | MagModelBffController.promptRestore |
| GET | `/mag/model/providers` | MagModelBffController.providerList |
| POST | `/mag/model/providers` | MagModelBffController.providerCreate |
| PUT | `/mag/model/providers/{name}` | MagModelBffController.providerUpdate |
| GET | `/mag/model/providers/{name}/models` | MagModelBffController.providerModels |
| POST | `/mag/model/providers/{name}/test` | MagModelBffController.providerTest |
| PUT | `/mag/model/providers/{name}/toggle` | MagModelBffController.providerToggle |
| POST | `/mag/model/tools/geomag/grid` | MagModelBffController.geomagGrid |
| POST | `/mag/model/tools/geomag/point` | MagModelBffController.geomagPoint |
| GET | `/mag/model/usage` | MagModelBffController.usage |
| GET | `/mag/model/usage/breakdown` | MagModelBffController.usageBreakdown |
| GET | `/mag/model/usage/timeseries` | MagModelBffController.usageTimeseries |
| POST | `/mag/nav` | MagNavController.add |
| GET | `/mag/nav/list` | MagNavController.list |
| GET | `/mag/nav/{id}` | MagNavController.info |
| POST | `/mag/plan` | MagPlanController.add |
| PUT | `/mag/plan` | MagPlanController.edit |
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
| POST | `/mag/prodjob` | MagProdJobController.add |
| PUT | `/mag/prodjob` | MagProdJobController.edit |
| GET | `/mag/prodjob/list` | MagProdJobController.list |
| DELETE | `/mag/prodjob/{ids}` | MagProdJobController.remove |
| GET | `/mag/prodjob/{id}` | MagProdJobController.info |
| POST | `/mag/spatial` | MagSpatialController.add |
| PUT | `/mag/spatial` | MagSpatialController.edit |
| POST | `/mag/spatial/airspace/conflict-check` | MagAirspaceController.conflictCheck |
| GET | `/mag/spatial/airspace/list` | MagAirspaceController.list |
| GET | `/mag/spatial/airspace/route-check` | MagAirspaceController.routeCheck |
| GET | `/mag/spatial/airspace/stats` | MagAirspaceController.stats |
| POST | `/mag/spatial/conflict-check` | MagSpatialController.conflictCheck |
| GET | `/mag/spatial/export` | MagSpatialController.spatialExport |
| POST | `/mag/spatial/import` | MagSpatialController.spatialImport |
| GET | `/mag/spatial/list` | MagSpatialController.list |
| DELETE | `/mag/spatial/{ids}` | MagSpatialController.remove |
| GET | `/mag/spatial/{id}` | MagSpatialController.info |
| GET | `/mag/spatial/{id}/audits` | MagSpatialController.audits |
| POST | `/mag/spatial/{id}/hide` | MagSpatialController.hide |
| POST | `/mag/stream/mission/reply` | MagMissionReceiptController.reply |
| GET | `/mag/waypoint-photo/file/{id}` | MagWaypointPhotoController.file |
| GET | `/mag/waypoint-photo/list` | MagWaypointPhotoController.list |
| POST | `/mag/waypoint-photo/upload` | MagWaypointPhotoController.upload |
| DELETE | `/mag/waypoint-photo/{id}` | MagWaypointPhotoController.remove |
| POST | `/mag/workflow` | MagLlmWorkflowController.create |
| GET | `/mag/workflow/list` | MagLlmWorkflowController.list |
| GET | `/mag/workflow/runs/recent` | MagLlmWorkflowController.recentRuns |
| GET | `/mag/workflow/runs/{runId}` | MagLlmWorkflowController.runDetail |
| PUT | `/mag/workflow/runs/{runId}/cancel` | MagLlmWorkflowController.cancel |
| GET | `/mag/workflow/{key}` | MagLlmWorkflowController.get |
| PUT | `/mag/workflow/{key}` | MagLlmWorkflowController.update |
| PUT | `/mag/workflow/{key}/disable` | MagLlmWorkflowController.disable |
| PUT | `/mag/workflow/{key}/publish` | MagLlmWorkflowController.publish |
| POST | `/mag/workflow/{key}/run` | MagLlmWorkflowController.run |
| POST | `/mag/workflow/{key}/run-node` | MagLlmWorkflowController.runNode |
| POST | `/mag/workflow/{key}/run/stream` | MagLlmWorkflowController.runStream |
| POST | `/mag/workflow/{key}/validate` | MagLlmWorkflowController.validate |
| POST | `/mcp-workflows/reload` | MagWorkflowMcpController.reload |
| GET | `/model/v1/apps` | MagAgentAppController.list |
| POST | `/model/v1/apps` | MagAgentAppController.create |
| GET | `/model/v1/apps/by-key/{apiKey}` | MagAgentAppController.getByApiKey |
| GET | `/model/v1/apps/{appKey}` | MagAgentAppController.get |
| PUT | `/model/v1/apps/{appKey}` | MagAgentAppController.update |
| PUT | `/model/v1/apps/{appKey}/disable` | MagAgentAppController.disable |
| POST | `/model/v1/apps/{appKey}/freeze-prompt` | MagAgentAppController.freezePrompt |
| GET | `/model/v1/apps/{appKey}/precheck` | MagAgentAppController.precheck |
| POST | `/model/v1/apps/{appKey}/rotate-key` | MagAgentAppController.rotateKey |
| POST | `/model/v1/chat` | MagModelGatewayController.chat |
| POST | `/model/v1/chat/stream` | MagModelGatewayController.chatStream |
| GET | `/model/v1/circuit` | MagModelGatewayController.circuit |
| POST | `/model/v1/embed` | MagModelGatewayController.embed |
| GET | `/model/v1/marketplace` | MagMarketplaceController.list |
| GET | `/model/v1/marketplace/{id}` | MagMarketplaceController.get |
| POST | `/model/v1/marketplace/{id}/install` | MagMarketplaceController.install |
| GET | `/model/v1/prompts` | MagPromptController.list |
| POST | `/model/v1/prompts` | MagPromptController.create |
| GET | `/model/v1/prompts/{code}` | MagPromptController.get |
| PUT | `/model/v1/prompts/{code}` | MagPromptController.update |
| PUT | `/model/v1/prompts/{code}/disable` | MagPromptController.disable |
| GET | `/model/v1/prompts/{code}/versions` | MagPromptController.versions |
| GET | `/model/v1/prompts/{code}/versions/{version}` | MagPromptController.version |
| POST | `/model/v1/prompts/{code}/versions/{version}/restore` | MagPromptController.restore |
| GET | `/model/v1/providers` | MagProviderController.list |
| POST | `/model/v1/providers` | MagProviderController.create |
| PUT | `/model/v1/providers/{name}` | MagProviderController.update |
| GET | `/model/v1/providers/{name}/models` | MagProviderController.models |
| POST | `/model/v1/providers/{name}/test` | MagProviderController.test |
| PUT | `/model/v1/providers/{name}/toggle` | MagProviderController.toggle |
| GET | `/model/v1/usage` | MagModelGatewayController.usage |
| GET | `/model/v1/usage/breakdown` | MagModelGatewayController.usageBreakdown |
| GET | `/model/v1/usage/timeseries` | MagModelGatewayController.usageTimeseries |
