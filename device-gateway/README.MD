# device-gateway（地磁设备网关）

MQTT 接入 + WebSocket 推送 + 点表归一化（移植 power-iot 接入语义）。

## 启动

```bash
go run main.go
```

默认 HTTP `:8000`，配置见 `manifest/config/config.yaml`。

## 阶段 1–3 能力

| 能力 | 接口 |
|------|------|
| 点表 | `manifest/config/points.yml` |
| 网关快照 | `GET /api/devices/{deviceId}/snapshot` |
| 下行控制+审计 | `POST /api/control`，`GET /api/control/audits` |
| 链路指标 | `GET /api/monitor/metrics` |
| 逐层注入 | `POST /api/monitor/trace/send`，`POST /api/monitor/trace/point` |
| WS 过滤 | `ws://host/ws/telemetry?device_id=xxx&point_codes=mag-bx,mag-by` 或 JSON `{"type":"subscribe","deviceIds":[],"pointCodes":[]}` |

MQTT 上行 `magnetic/gnss/telemetry` 会展开为 `DeviceMessage`，写入本地 LatestValue，并异步 POST 至 Java：

`platform.ingestUrl`（`http://127.0.0.1:8083/mag/stream/ingest`，2026-10-09 已随网关回传 URL 整体切 8083，不再有 8080 默认值；missionReplyUrl / transferUrl 同切），请求头 `X-Mag-Gateway-Key`。

## 测试 MQTT 载荷示例

Topic: `platform/device/demo-01/magnetic`

```json
{"data":{"bx":12000,"by":-3000,"bz":45000,"magnitude":48000}}
```

Topic: `platform/device/demo-01/telemetry`

```json
{"battery":42,"signal":-65,"map_version":"v1.2.0"}
```
