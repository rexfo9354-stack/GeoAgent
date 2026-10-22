# 遥测数据容量 SLA（MySQL 单表方案）

> 更新：2026-10-12 · 与 `sql/cleanup/sys_device_telemetry_retention.sql` 配套

## 策略

| 项 | 值 |
|---|---|
| 事实表 | `ry-vue.sys_device_telemetry` |
| 写入路径 | 唯一：`device-gateway` → `POST /mag/stream/ingest` |
| 保留天数 | **30 天**（脚本默认 `prune_device_telemetry(30, 50000)`） |
| 行数告警建议 | **> 2000 万行** 或表空间 **> 5GB** 时运维介入 |
| 清理方式 | `scripts/run_telemetry_retention.ps1` 或 cron 执行 SQL |

## 未启用

- Kafka / TDengine：见 `端口与凭证清单.md`；接入时需改 stream 写入链并更新本文档。

## 压测建议（内网验收）

1. 网关模拟 ingest 1k msg/min 持续 1h，观察 MySQL CPU 与 `idx_sdt_ts` 命中。  
2. 清理脚本跑完后确认 `live-monitor` / `replay` 仍可查最近 7 天数据。  
3. 超 SLA 时再评估 TDengine 或分区表，而非提前拆微服务。
