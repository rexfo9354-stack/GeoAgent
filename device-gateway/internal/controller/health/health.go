// Package health 提供设备网关整体健康/子服务状态接口。
package health

import (
	"time"

	"github.com/gogf/gf/v2/net/ghttp"

	"device-gateway/internal/service/grpcserver"
	"device-gateway/internal/service/mqtt"
	"device-gateway/internal/service/telemetry"
)

var createdAt = time.Now()

// Health 返回网关子服务健康信息：HTTP / gRPC / MQTT 连接 / 遥测 Hub。
// GET /api/gateway/health
func Health(r *ghttp.Request) {
	mqttOK := mqtt.IsConnected()
	hub := map[string]any{
		"onlineDevices": telemetry.Global.OnlineCount(),
		"subscribers":   telemetry.Global.SubscriberCount(),
	}
	if !mqttOK {
		hub["note"] = "mqtt 未连接，遥测 Hub 无新增数据"
	}
	r.Response.WriteJson(map[string]any{
		"ok":        true,
		"name":      "device-gateway",
		"uptimeSec": int64(time.Since(createdAt).Seconds()),
		"http": map[string]any{
			"port": 8000,
			"ok":   true,
		},
		"grpc": map[string]any{
			"port": 9090,
			"ok":   grpcserver.IsServing(),
		},
		"mqtt": map[string]any{
			"ok":       mqttOK,
			"broker":   mqtt.Broker(),
			"clientId": mqtt.ClientID(),
			"started":  true,
		},
		"hub": hub,
	})
}