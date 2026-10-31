# sql/ 目录结构（阶段0 起按数据所有权分域）

> 原则：**表跟随领域**。每个领域一个目录，谁拥有表谁维护脚本；跨域读不产生写脚本。
> 全量结构基线由 Flyway 管理（`mag-v2/backend/mag-infra/src/main/resources/db/migration/`），
> 本目录的 patch/seed 脚本用于既有库的手工对齐与演示数据灌入。

| 目录 | 领域 | 内容（表归属） |
| --- | --- | --- |
| `_bootstrap/` | 全栈初始化 | `schema(_v2).sql`、`seed*`、`m1-platform`、`fix-schema-comments`、`fix-encoding.*`、`run_frontend_seed.ps1`（一次灌入全库演示数据） |
| `identity/` | 身份/系统域 | `mag-tenant-rbac`、`patch-tenant-pilot`、菜单同步（`sys_*`、`mag_tenant`; 告警/审计后续并入本域账号） |
| `mission/` | 任务域 | `patch-mission-device-dept`、`patch_mission_plan_regions`（`mission*`、`mission_dispatch_item`） |
| `product/` | 产品域 | `patch-algo-seed`、`patch-datasource-seed`、`seed_curves_map0401`（`prod_job/prod_node`、`mag_map_product`、`data_source/calib_coeff`、`algo_*`、`data_catalog`） |
| `spatial/` | 空间域 | GIS 字典/目录迁移、gap/coverage 脚本（`spatial_object*`、`nav_result`、`mag_coverage_cell`、`gis_type_dict`、`gap_checklist`、`rf_route_index`） |
| `telemetry/` | 遥测域 | （暂无独立脚本；`sys_device_telemetry`/`mag_raw`/`imu_gnss`/`transfer_job`/`transfer_chunk` 随 V1 基线建表） |
| `phase0/` | 阶段0 改造 | 六域数据库账号 + 最小权限授权 + 验证脚本（见 `db_accounts.sql`） |

历史文件移动使用 `git mv`，引用已同步：`mag-v2/docs/ARCHITECTURE*.md` 中的相对路径已更新。
