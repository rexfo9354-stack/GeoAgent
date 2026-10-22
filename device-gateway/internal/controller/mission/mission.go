package mission

import (
	"encoding/json"
	"fmt"
	"time"

	"github.com/gogf/gf/v2/frame/g"
	"github.com/gogf/gf/v2/net/ghttp"

	"device-gateway/internal/consts"
	"device-gateway/internal/service/mqtt"
)

type dispatchReq struct {
	DeviceID      string `json:"deviceId"`
	MissionID     string `json:"missionId"`
	MissionConfig string `json:"missionConfig"`
	Timestamp     int64  `json:"timestamp"`
}

// Dispatch POST /api/mission/dispatch — Java 任务闭环 HTTP 入口（与 gRPC TaskDispatch 等价）
func Dispatch(r *ghttp.Request) {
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
		"ts":        time.Now().UnixMilli(),
	})
	if err := mqtt.Publish(r.Context(), topic, payload); err != nil {
		r.Response.WriteJson(g.Map{"code": 500, "accepted": false, "message": err.Error()})
		return
	}
	r.Response.WriteJson(g.Map{"code": 0, "accepted": true, "topic": topic})
}
