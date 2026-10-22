package normalize

import (
	"math"
	"strings"
	"time"

	"github.com/gogf/gf/v2/encoding/gjson"
	"github.com/gogf/gf/v2/util/gconv"

	"device-gateway/internal/model"
	"device-gateway/internal/service/registry"
)

// ExpandTelemetry 将 MQTT JSON 载荷展开为 DeviceMessage 列表
func ExpandTelemetry(deviceID, mqttType string, payload []byte, ts int64) []model.DeviceMessage {
	if ts <= 0 {
		ts = time.Now().UnixMilli()
	}
	pts := registry.Global().PointsForMQTTType(mqttType)
	if len(pts) == 0 {
		return nil
	}
	j := gjson.New(payload)
	if j.IsNil() {
		return nil
	}
	// 常见包装：{"data":{...}} 或扁平 JSON
	root := j
	if j.Get("data").IsMap() {
		root = j.GetJson("data")
	}
	var out []model.DeviceMessage
	for _, pt := range pts {
		v := root.Get(pt.JSONPath)
		if v.IsNil() {
			continue
		}
		val := v.Val()
		switch val.(type) {
		case float64, float32, int, int8, int16, int32, int64, uint, uint8, uint16, uint32, uint64:
			f := gconv.Float64(val)
			if math.IsNaN(f) || math.IsInf(f, 0) {
				continue
			}
			val = f
		}
		out = append(out, model.DeviceMessage{
			DeviceID:  deviceID,
			PointCode: pt.Code,
			PointName: pt.Name,
			Value:     val,
			Timestamp: ts,
			Quality:   "GOOD",
			Type:      strings.ToUpper(mqttType),
			Unit:      pt.Unit,
		})
	}
	return out
}
