package mission

import (
	"encoding/json"
	"fmt"
	"time"

	"github.com/gogf/gf/v2/frame/g"
	"github.com/gogf/gf/v2/net/ghttp"

	"device-gateway/internal/consts"
	"device-gateway/internal/gwconfig"
	"device-gateway/internal/service/mqtt"
)

type dispatchReq struct {
	DeviceID      string `json:"deviceId"`
	MissionID     string `json:"missionId"`
	MissionConfig string `json:"missionConfig"`
	CommandID     string `json:"commandId"`
	Timestamp     int64  `json:"timestamp"`
}

// Dispatch POST /api/mission/dispatch — Java 任务闭环 HTTP 入口（与 gRPC TaskDispatch 等价）
func Dispatch(r *ghttp.Request) {
	ctx := r.Context()
	// 派单入口必须验签（fail-closed）：派单密钥(platform→gateway)未配置时拒绝服务，
	// 不得因缺省而放行；与回传密钥不复用。
	want := gwconfig.DispatchKey(g.Cfg().MustGet(ctx, "platform.dispatchKey").String())
	if want == "" {
		r.Response.WriteStatusExit(503, g.Map{"code": 503, "accepted": false, "message": "dispatch key not configured"})
		return
	}
	if r.Header.Get("X-Mag-Gateway-Key") != want {
		r.Response.WriteStatusExit(401, g.Map{"code": 401, "accepted": false, "message": "invalid dispatch key"})
		return
	}
	var req dispatchReq
	if err := r.Parse(&req); err != nil {
		r.Response.WriteStatusExit(400, g.Map{"code": 400, "message": err.Error()})
		return
	}
	if req.DeviceID == "" || req.MissionID == "" {
		r.Response.WriteStatusExit(400, g.Map{"code": 400, "message": "deviceId and missionId required"})
		return
	}
	topic := fmt.Sprintf("%s/%s/mission/down", consts.MQTTTopicPrefix, req.DeviceID)
	payload, _ := json.Marshal(map[string]any{
		"missionId": req.MissionID,
		"config":    req.MissionConfig,
		"commandId": req.CommandID,
		"ts":        time.Now().UnixMilli(),
	})
	if err := mqtt.Publish(r.Context(), topic, payload); err != nil {
		r.Response.WriteJson(g.Map{"code": 500, "accepted": false, "message": err.Error()})
		return
	}
	r.Response.WriteJson(g.Map{"code": 0, "accepted": true, "topic": topic, "commandId": req.CommandID})
}
