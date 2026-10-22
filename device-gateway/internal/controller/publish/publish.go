package publish

import (
	"github.com/gogf/gf/v2/frame/g"
	"github.com/gogf/gf/v2/net/ghttp"

	"device-gateway/internal/service/mqtt"
)

// PublishReq 遥测发布请求
type PublishReq struct {
	Topic   string `json:"topic"`
	Payload string `json:"payload"`
}

// Publish HTTP 接口：将遥测/心跳消息发布到 MQTT
// POST /api/mqtt/publish  body: {"topic":"platform/device/demo-dev/telemetry","payload":"{\"data\":{\"x\":1}}"}
func Publish(r *ghttp.Request) {
	var req PublishReq
	if err := r.Parse(&req); err != nil {
		r.Response.WriteStatusExit(400, g.Map{"code": 400, "message": "invalid body: " + err.Error()})
		return
	}
	if req.Topic == "" || req.Payload == "" {
		r.Response.WriteStatusExit(400, g.Map{"code": 400, "message": "topic and payload are required"})
		return
	}
	if err := mqtt.Publish(r.Context(), req.Topic, []byte(req.Payload)); err != nil {
		g.Log().Errorf(r.Context(), "mqtt publish error: %+v", err)
		r.Response.WriteStatusExit(500, g.Map{"code": 500, "message": err.Error()})
		return
	}
	r.Response.WriteJson(g.Map{"code": 0, "message": "published", "topic": req.Topic})
}