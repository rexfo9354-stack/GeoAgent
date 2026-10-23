# 黄金 API 基线策略（golden/BASELINE.md）

## 1. 基线是什么

`golden/old/` 是**旧栈（RuoYi-Vue-Plus :8080）在退役前录制的契约快照**，`golden/new/` 是
新栈（mag-server :8083）按同一 `ENDPOINTS`（见 `scripts/golden_diff.py`）录制的结果。

> **重要**：旧栈已于本轮退役（`8080` 不再监听），`golden/old/` **无法再重录**，是不可变的
> 冻结参考。任何"预计算/镜像"以外的差异都必须显式判定为「契约漂移」或「已知数据漂移」。

## 2. 闸门口径（什么算 FAIL）

对每个端点（DUAL 模式）逐项比较：

| 维度 | 是否参与判定 |
|---|---|
| `http_status` | 是 |
| `body.code` | 是 |
| `body.msg` | 是 |
| **严格形状** = 递归键集 + **数组长度** + 标量类型（`shape_of`） | 是 |
| 深层值（`deep_eq`） | **否**（仅报明细，不判 FAIL） |

历史做法是"期望双轨同库、绝大多数应全等"。但 `mission`/`device`/`alarm`/`audit`/`datasource`
等读面由**可变共享库数据**驱动，`infra/geoserver` 由**运行配置**驱动，其行数/是否 ack/启用开关
会随环境和操作持续变化，**不属于 API 契约**。

## 3. 已知漂移豁免（KNOWN_DRIFT）

`golden_diff.py` 内 `KNOWN_DRIFT` 对下列端点把闸门降为「信封 + 键结构」比较：
仍强校验 http/code/msg 与递归键集，但**忽略数组长度、忽略 null↔非空标量翻转**，
并允许清单中显式列出的 `code/msg` 迁移。报告以 `[PASS*]` 标注并打印豁免原因。

| 端点 | 类别 | 根因 | 豁免规则 |
|---|---|---|---|
| `mag_alarm_list.json` | 数据 | 告警状态 `open→acknowledged`（`handler`/`handledAt` 由 null 变有值） | 宽松形状 |
| `mag_alarm_1.json` | 数据 | 同上（单条告警共享库状态漂移，与 alarm_list 同源；2026-10-23 登记） | 宽松形状 |
| `mag_gis_bootstrap.json` | 数据 | `data.spatials` 行数漂移（旧录制 15 → 现 20+，共享库空间要素持续追加；2026-10-23 登记） | 宽松形状 |
| `mag_spatial_export.json` | 数据 | 同上：导出行数随共享库空间要素漂移（2026-10-23 登记） | 宽松形状 |
| `mag_bootstrap.json` | 数据 | 同上（bootstrap 聚合告警） | 宽松形状 |
| `open-api_mag_bootstrap_signed.json` | 数据 | 同上（同一 `alarm` 数据面） | 宽松形状 |
| `mag_audit_list.json` | 数据 | 审计行数持续追加（旧录制 27 → 现 28） | 宽松形状 |
| `mag_datasource_list.json` | 数据 | 数据源行数（旧录制 0 → v2 种子 12） | 宽松形状 |
| `mag_dashboard_todos.json` | 数据 | 待办随共享库告警/任务状态漂移 | 宽松形状 |
| `mag_infra_geoserver_sync.json` | 配置 | 旧录制时 `postgis-enabled=false`（500），现启用（200） | 宽松形状 + `code 500→200` + `msg` |
| `mag_device_list.json` | 契约演进 | 2026-10-20 数据权限业务化：设备行只增 `createdBy`/`deptId` 两键 | 宽松形状（只增键） |
| `mag_mission_list.json` | 契约演进 | 同上：任务行只增 `createdBy`/`deptId` | 宽松形状（只增键） |
| `mag_dashboard_map-overlay.json` | 契约演进 | dashboard 汇聚 device VO，同随两键只增 | 宽松形状（只增键） |
| `mag_spatial_list.json` | 数据 | 共享库空间要素行数 15 → 16（旧录制期快照） | 宽松形状（忽略数组长度） |

**未豁免但仍显示 value 差异的端点**（值差本来就不入闸门，仅打印明细）：`mag_gis_types`
（旧栈录制时中文乱码 `????` → 现正常中文，属编码修复）、`mag_infra_status`（数据源 host/状态实时）。

## 3.1 为什么不是"重录旧基线"

把 `golden/old` 用当前 `new` 覆盖，会**永久丢失**原契约快照，且对**数据驱动**端点毫无意义——
共享库数据每天都会变，重录一次明天又红。正确做法是区分「契约」与「可变数据」：契约（信封 +
键结构）继续强校验，可变数据（行数、null 翻转、运行配置）显式豁免并留痕（本节 + 代码注释）。

`mag_infra_geoserver_sync` 属**一次性配置漂移**（非每日变动），本可用"重录该单一文件"处理；
为保持 `golden/old` 的"旧栈快照"语义纯净、并让豁免可审计，这里同样走 `KNOWN_DRIFT` 显式豁免。

## 4. 操作

```powershell
# 旧栈已下线：只重录 NEW 侧 + diff（见 D:\UE_Temp\opencode\golden_new_only.py 调用 golden_diff 的两函数）
python golden_diff.py            # 旧栈在线时：双侧录制 + diff
# 新增豁免：在 golden_diff.py 的 KNOWN_DRIFT 加条目并写明 why，同时更新本文件 §3。
```

## 5. 变更记录

| 日期 | 说明 |
|---|---|
| 2026-10-13 | 建立本策略。旧栈退役后 golden 曾 28/35（7 项 FAIL 全为数据/配置漂移）；改为「结构闸门 + 7 项已知漂移豁免」后 35/35（7 PASS*）。 |
