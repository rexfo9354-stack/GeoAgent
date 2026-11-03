# 服务端磁异常判定（P0-3 / P0-4）

> 目标：把「磁异常」从浏览器里的临时判断，变成**服务端可落库、可回溯、可跨设备佐证**的记录。
> 解决的是环境干扰（过车、电缆、钢筋混凝土）与真实目标无法区分、误报漏报无从复查的问题。

## 1. 数据流

```
mag_raw (mag_tele 库)
   │  ① POST /internal/stream/query {op:"listMagWindow", from, to, limit}
   ▼
mag-alarm-service   MagWindowClient
   │  ② 逐设备 MagAnomalyDetector（纯计算，无 DB）
   │  ③ 跨设备 MagAnomalyScanWorker#corroborate（多传感器联合校验）
   ▼
alarm (mag_alarm 库)  ← 规则字段 + 证据 JSON + 抑制窗口去重
```

- 判定跑在**告警服务**，不挂在 ingest 路径上：不依赖 ingest 是 memory 还是 outbox 模式，
  重启、补数、历史回放都能重新判；写面仍只写自己的 `alarm` 表，服务边界不破。
- 跨服务只读走既有内部接口（`X-Mag-Internal-Key`），新增两个 op：
  `listMagWindow`（时间窗磁测帧，含坐标）、`listLatestGnss`（各设备最近定位）。

## 2. 三条规则

| 规则 | 判据 | 用途 |
|---|---|---|
| `MAG_AMP` 幅值偏离 | \|F−baseline\| ≥ `min-amplitude-nt`(15 nT) **且** ≥ `sigma-k`(4σ)，连续 `min-consecutive`(3) 帧 | 主判据。基线=该设备滑动**中位数**，σ=1.4826×MAD（下限 1.5 nT），随日变/温漂缓慢移动，不会像固定阈值那样整体漂移后失效 |
| `MAG_RATE` 变化率 | \|dF/dt\| ≥ `rate-threshold-nt-per-sec`(20 nT/s)，**同向**连续 2 帧 | 抓过车/开关柜类瞬态干扰。单帧毛刺是「猛升+猛降」，方向相反不计入；与幅值簇重叠时只报幅值，不刷两条 |
| `MAG_GRADIENT` 水平梯度 | \|ΔF\|/距离 ≥ `gradient-threshold-nt-per-m`(5 nT/m) | 仅在帧带经纬度时生效；梯度极值对应磁性体边界，定位比峰谷更准 |

补充设计：

- **质量位**：`mag_raw.quality ≥ 2`（BAD）的帧不参与判定，脏数据不再进色面判定链路。
- **采样率自适应**：窗口与聚类间隔按「该设备帧间隔中位数」放大
  （窗口 ≥ 25×间隔、聚类间隔 ≥ 2.5×间隔），1 帧/分钟的地面站不会因为「凑不满连续 3 帧」而永远静默。
- **持续性**：单帧尖峰不告警；`min-duration-sec` 兜低采样率场景。

## 3. 多传感器联合校验（P0-4）

对每条候选，在 `neighbor-radius-m`(300 m) 与 `neighbor-time-tolerance-sec`(120 s) 内找**其他设备**的候选：

- 有邻近佐证（同规则，或幅值/变化率互认）→ 保留 `critical`/`warning`，`evidence.neighbors` 记录佐证设备。
- 无佐证 → 按 `uncorroborated-level` 降级为 `info`（默认）或 `off` 直接丢弃。
  **单节点命中仍是可见事件，但不会被当成确认异常**——这是区分「过车干扰」与「区域异常」的主要手段。

## 4. 落库与去重

`alarm` 表新增字段（迁移 `db/alarm/V2__alarm_anomaly.sql`）：

`rule_code`、`rule_version`、`dedupe_key`(唯一键)、`metric_value`、`lon`、`lat`、
`occurred_at`、`last_seen_at`、`occurrence_count`、`evidence`(JSON)，并加
`(rule_code, occurred_at)`、`(lat, lon)` 索引。

- **抑制窗口**（`suppression-window-min`=15）：`dedupe_key = rule|dev{n}|{15min 桶}`。
  同事件再次命中只累加 `occurrence_count`、推进 `last_seen_at`、保留更大触发值，不新增行。
- **级别只升不降**：后续更严重的命中会把 `info` 升为 `warning`/`critical`。
- **证据可回溯**：`evidence` 存基线、σ、MAD、偏离、得分、阈值快照、样本数、采样间隔、是否佐证、邻设备。
  配合 `rule_version` 可回答「这条告警当时是按什么参数判的」。
- **自动恢复**：实时巡检时，`last_seen_at` 早于 `resolve-after-min`(15) 的 open 告警置 `resolved`；
  历史回放（显式传 `to`）不触发恢复，避免补数把当前告警误关。

## 5. 接口

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/mag/alarm/anomaly/rules` | 当前生效阈值、版本、联合校验参数、运行统计 |
| POST | `/mag/alarm/anomaly/scan` | 手动巡检；`{"to":"2026-10-28T15:20:00","lookbackMin":620}` 即历史回放 |
| GET | `/mag/alarm/anomaly/points?from&to&limit` | 异常点（供地图/时间轴） |
| GET | `/mag/alarm/anomaly/stats?hours=24` | 规则 × 级别 命中分布 |
| GET | `/mag/alarm/list?ruleCode=MAG_AMP` | 既有告警列表，支持新增字段过滤/展示 |

异常本身仍是 `alarm` 行（`alarm_type=mag_anomaly`），既有告警页、确认/指派流程不用改。

## 6. 运维开关（环境变量）

| 变量 | 默认 | 说明 |
|---|---|---|
| `MAG_ALARM_ANOMALY_ENABLED` | true | 关闭后巡检与接口都不生效 |
| `MAG_ALARM_ANOMALY_SCAN_MS` | 60000 | 巡检间隔 |
| `MAG_ALARM_ANOMALY_LOOKBACK_MIN` | 20 | 默认回看时长 |
| `MAG_ALARM_ANOMALY_SIGMA_K` / `MIN_AMPLITUDE_NT` | 4.0 / 15 | 灵敏度主旋钮 |
| `MAG_ALARM_ANOMALY_RATE_NT_PER_SEC` | 20 | 变化率阈值 |
| `MAG_ALARM_ANOMALY_NEIGHBOR_RADIUS_M` / `NEIGHBOR_TIME_SEC` | 300 / 120 | 联合校验时空窗 |
| `MAG_ALARM_ANOMALY_UNCORROBORATED_LEVEL` | info | 单节点命中级别；`off`=丢弃 |
| `MAG_ALARM_ANOMALY_SUPPRESSION_MIN` | 15 | 抑制窗口 |

调参建议：先把 `uncorroborated-level` 保持 `info` 观察一周，统计 `MAG_AMP` 的单节点命中率；
若干扰（过车）集中在 `MAG_RATE`，提高 `rate-threshold-nt-per-sec`；若漏报，先降 `sigma-k` 再降 `min-amplitude-nt`。

## 7. 尚未覆盖（后续）

- 日变改正（基站/NOAA 参考）与调平：当前用设备自身滑动基线近似，跨设备系统性偏差仍会残留。
- 异常点的空间查询（bbox + 时间窗）与地图图层：`alarm.lat/lon` 已落库并有索引，P1 补 PostGIS 副本与查询接口。
- 阈值按区域/设备分组：当前全局一套阈值，多站点差异大时需要 profile。
