package ws

import (
	"context"
	"encoding/json"
	"strings"

	"github.com/gogf/gf/v2/frame/g"
	"github.com/gogf/gf/v2/net/ghttp"
	"github.com/google/uuid"

	"device-gateway/internal/service/telemetry"
)

type subscribeMsg struct {
	Type       string   `json:"type"`
	DeviceIDs  []string `json:"deviceIds"`
	PointCodes []string `json:"pointCodes"`
}

// TelemetryHandler WebSocket 遥测订阅
// 连接后发送 {"type":"subscribe","deviceIds":["d1"],"pointCodes":["mag-bx"]} 过滤推送
func TelemetryHandler(r *ghttp.Request) {
	ctx := context.Background()
	ws, err := r.WebSocket()
	if err != nil {
		g.Log().Errorf(ctx, "ws upgrade error: %+v", err)
		return
	}

	filter := buildFilterFromQuery(r)
	subID := "ws-" + uuid.NewString()
	sub, cancel := telemetry.Global.Subscribe(subID, 256, filter)
	defer cancel()
	defer ws.Close()

	_ = ws.WriteMessage(1, []byte(`{"type":"online","msg":"telemetry subscribed"}`))

	done := make(chan struct{})
	go func() {
		defer close(done)
		for {
			_, data, err := ws.ReadMessage()
			if err != nil {
				return
			}
			var m subscribeMsg
			if json.Unmarshal(data, &m) == nil && m.Type == "subscribe" {
				sub.Filter = toFilter(m.DeviceIDs, m.PointCodes)
			}
		}
	}()

	for {
		select {
		case payload, ok := <-sub.Send:
			if !ok {
				return
			}
			if err := ws.WriteMessage(1, payload); err != nil {
				return
			}
		case <-done:
			return
		}
	}
}

func buildFilterFromQuery(r *ghttp.Request) telemetry.SubscribeFilter {
	dev := r.Get("device_id").String()
	if dev == "" {
		return telemetry.SubscribeFilter{}
	}
	return toFilter([]string{dev}, splitCSV(r.Get("point_codes").String()))
}

func splitCSV(s string) []string {
	if s == "" {
		return nil
	}
	var out []string
	for _, p := range strings.Split(s, ",") {
		p = strings.TrimSpace(p)
		if p != "" {
			out = append(out, p)
		}
	}
	return out
}

func toFilter(deviceIDs, pointCodes []string) telemetry.SubscribeFilter {
	f := telemetry.SubscribeFilter{}
	if len(deviceIDs) > 0 {
		f.DeviceIDs = make(map[string]struct{}, len(deviceIDs))
		for _, d := range deviceIDs {
			f.DeviceIDs[d] = struct{}{}
		}
	}
	if len(pointCodes) > 0 {
		f.PointCodes = make(map[string]struct{}, len(pointCodes))
		for _, p := range pointCodes {
			f.PointCodes[p] = struct{}{}
		}
	}
	return f
}
