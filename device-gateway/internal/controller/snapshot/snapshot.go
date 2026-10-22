package snapshot

import (
	"github.com/gogf/gf/v2/frame/g"
	"github.com/gogf/gf/v2/net/ghttp"

	"device-gateway/internal/service/cache"
	"device-gateway/internal/service/telemetry"
)

// Device GET /api/devices/{deviceId}/snapshot
func Device(r *ghttp.Request) {
	deviceID := r.Get("deviceId").String()
	if deviceID == "" {
		r.Response.WriteStatusExit(400, g.Map{"code": 400, "message": "deviceId required"})
		return
	}
	st, online := telemetry.Global.GetStatus(deviceID)
	r.Response.WriteJson(g.Map{
		"code":    0,
		"deviceId": deviceID,
		"online":  online && st.Online,
		"status":  st,
		"points":  cache.Global.ByDevice(deviceID),
	})
}
