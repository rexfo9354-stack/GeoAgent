package control

import (
	"encoding/json"
	"fmt"
	"sync"
	"time"

	"github.com/gogf/gf/v2/frame/g"
	"github.com/gogf/gf/v2/net/ghttp"

	"device-gateway/internal/consts"
	"device-gateway/internal/service/mqtt"
)

type controlReq struct {
	DeviceID   string `json:"deviceId"`
	PointCode  string `json:"pointCode"`
	Value      any    `json:"value"`
	Operator   string `json:"operator"`
	BizNo      string `json:"bizNo"`
}

type auditEntry struct {
	At        int64  `json:"at"`
	DeviceID  string `json:"deviceId"`
	PointCode string `json:"pointCode"`
	Operator  string `json:"operator"`
	BizNo     string `json:"bizNo"`
	Topic     string `json:"topic"`
	Status    string `json:"status"`
	Message   string `json:"message"`
}

var (
	auditMu sync.Mutex
	audits  []auditEntry
)

// Submit POST /api/control — 下行 MQTT 控制并记审计
func Submit(r *ghttp.Request) {
	var req controlReq
	if err := r.Parse(&req); err != nil {
		r.Response.WriteStatusExit(400, g.Map{"code": 400, "message": err.Error()})
		return
	}
	if req.DeviceID == "" || req.PointCode == "" {
		r.Response.WriteStatusExit(400, g.Map{"code": 400, "message": "deviceId and pointCode required"})
		return
	}
	if req.Operator == "" {
		r.Response.WriteStatusExit(400, g.Map{"code": 400, "message": "operator required"})
		return
	}
	topic := fmt.Sprintf("%s/%s/control/down", consts.MQTTTopicPrefix, req.DeviceID)
	payload, _ := json.Marshal(map[string]any{
		"pointCode": req.PointCode,
		"value":     req.Value,
		"bizNo":     req.BizNo,
		"ts":        time.Now().UnixMilli(),
	})
	entry := auditEntry{
		At:        time.Now().UnixMilli(),
		DeviceID:  req.DeviceID,
		PointCode: req.PointCode,
		Operator:  req.Operator,
		BizNo:     req.BizNo,
		Topic:     topic,
	}
	if err := mqtt.Publish(r.Context(), topic, payload); err != nil {
		entry.Status = "FAILED"
		entry.Message = err.Error()
		appendAudit(entry)
		r.Response.WriteJson(g.Map{"code": 500, "success": false, "message": err.Error(), "audit": entry})
		return
	}
	entry.Status = "PUBLISHED"
	entry.Message = "mqtt published"
	appendAudit(entry)
	r.Response.WriteJson(g.Map{"code": 0, "success": true, "topic": topic, "audit": entry})
}

// Audits GET /api/control/audits
func Audits(r *ghttp.Request) {
	auditMu.Lock()
	defer auditMu.Unlock()
	out := make([]auditEntry, len(audits))
	copy(out, audits)
	r.Response.WriteJson(g.Map{"code": 0, "rows": out})
}

func appendAudit(e auditEntry) {
	auditMu.Lock()
	defer auditMu.Unlock()
	audits = append(audits, e)
	if len(audits) > 500 {
		audits = audits[len(audits)-500:]
	}
}
