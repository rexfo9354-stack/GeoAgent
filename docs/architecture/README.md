# 架构文档索引（docs/architecture）

> 建立于 2026-11-03。本目录是**权威架构文档**；`ARCHITECTURE.md`（2026-10-26）保留作为运行时拓扑速查，但服务清单已滞后（写"默认 14 服务"，实际 30 个），以本目录为准。

| 文档 | 内容 | 何时读 |
|---|---|---|
| [01-SYSTEM-ARCHITECTURE.md](./01-SYSTEM-ARCHITECTURE.md) | 架构定位、分层、运行态服务清单、五条数据流、AI 受控链路、技术栈、与建议的偏差 | 新人入门、方案评审 |
| [02-DOMAIN-DESIGN.md](./02-DOMAIN-DESIGN.md) | 部署单元 vs 领域、聚合根、**数据所有权表**、模块依赖规则、Outbox、领域事件、领域风险 | 改表、加服务、判边界 |
| [03-INTERFACE-CONTRACT.md](./03-INTERFACE-CONTRACT.md) | HTTP 面、服务间调用、内部查询 `op`、MQTT 契约、事件/幂等、错误码、Agent 工具、GIS 命令、Trace、gRPC | 联调、改接口、排障 |
| [04-DEPLOYMENT-ARCHITECTURE.md](./04-DEPLOYMENT-ARCHITECTURE.md) | Compose 结构、端口/卷、环境变量、健康闸门、监控追踪、对象存储、离线交付、已知环境问题 | 部署、扩容、故障处置 |
| [05-STORAGE-SPEC.md](./05-STORAGE-SPEC.md) | MinIO 桶/键/元数据/权限/生命周期/迁移 | 上传下载、文件治理 |

## 维护规则

1. **改数据写入方 → 先改 02**；**改接口/主题/密钥头 → 先改 03**；**改端口/服务 → 先改 04**。
2. 文档中的"实测"结论必须能由命令复现（`docker ps`、`docker compose config`、`curl`）。
3. 破坏性接口变更必须同时在 03 §12 登记兼容期。
