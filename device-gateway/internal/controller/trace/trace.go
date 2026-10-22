package trace

import (
	"time"

	"github.com/gogf/gf/v2/frame/g"
	"github.com/gogf/gf/v2/net/ghttp"

	"device-gateway/internal/model"
	"device-gateway/internal/service/cache"
	"device-gateway/internal/service/forward"
	"device-gateway/internal/service/normalize"
	"device-gateway/internal/service/telemetry"
)

type traceSendReq struct {
	DeviceID  string `json:"deviceId"`
	MqttType  string `json:"mqttType"`
	Payload   string `json:"payload"`
	FromLayer string `json:"fromLayer"`
}

// Metrics GET /api/monitor/metrics
func Metrics(r *ghttp.Request) {
	r.Response.WriteJson(g.Map{
		"code":              0,
		"wsSubscribers":     telemetry.Global.SubscriberCount(),
		"onlineDevices":     telemetry.Global.OnlineCount(),
		"latestCacheWrites": cache.Global.WriteCount(),
		"platformForward":   forward.Stats(),
	})
}

// Send POST /api/monitor/trace/send — 逐层注入（message 层：展开点表并走真实 Hub/转发）
func Send(r *ghttp.Request) {
	var req traceSendReq
	if err := r.Parse(&req); err != nil {
		r.Response.WriteStatusExit(400, g.Map{"code": 400, "message": err.Error()})
		return
	}
	if req.DeviceID == "" {
		req.DeviceID = "trace-dev"
	}
	if req.MqttType == "" {
		req.MqttType = "magnetic"
	}
	ts := time.Now().UnixMilli()
	points := normalize.ExpandTelemetry(req.DeviceID, req.MqttType, []byte(req.Payload), ts)
	layers := []g.Map{
		{"layer": "device", "ok": true, "detail": "模拟终端 JSON 载荷"},
		{"layer": "access", "ok": true, "detail": "MQTT 解析 → ExpandTelemetry"},
	}
	if len(points) == 0 {
		layers = append(layers, g.Map{"layer": "message", "ok": false, "detail": "点表未匹配或 JSON 无字段"})
		r.Response.WriteJson(g.Map{"code": 0, "at": ts, "points": 0, "layers": layers})
		return
	}
	cache.Global.Put(points)
	telemetry.Global.PublishPoints(r.Context(), points)
	forward.PublishAsync(r.Context(), req.DeviceID, points)
	layers = append(layers,
		g.Map{"layer": "message", "ok": true, "detail": "LatestValue + Hub WS + platform ingest", "count": len(points)},
		g.Map{"layer": "service", "ok": true, "detail": "Java MessageBus 消费（需平台 ingest 可达）"},
	)
	r.Response.WriteJson(g.Map{
		"code":     0,
		"at":       ts,
		"points":   len(points),
		"sample":   points[0],
		"messages": points,
		"layers":   layers,
	})
}

// InjectPoint POST /api/monitor/trace/point — 直接注入 DeviceMessage（对齐 Java trace）
func InjectPoint(r *ghttp.Request) {
	var msg model.DeviceMessage
	if err := r.Parse(&msg); err != nil {
		r.Response.WriteStatusExit(400, g.Map{"code": 400, "message": err.Error()})
		return
	}
	if msg.Timestamp <= 0 {
		msg.Timestamp = time.Now().UnixMilli()
	}
	if msg.Quality == "" {
		msg.Quality = "GOOD"
	}
	if msg.Type == "" {
		msg.Type = "TELEMETRY"
	}
	msgs := []model.DeviceMessage{msg}
	cache.Global.Put(msgs)
	telemetry.Global.PublishPoints(r.Context(), msgs)
	forward.PublishAsync(r.Context(), msg.DeviceID, msgs)
	r.Response.WriteJson(g.Map{"code": 0, "message": msg})
}
