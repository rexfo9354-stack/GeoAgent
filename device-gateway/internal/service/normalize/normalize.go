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
// payloadQuality 读取设备上报的质量码（GOOD/SUSPECT/BAD），缺失时按 GOOD 处理。
func payloadQuality(root *gjson.Json) string {
	if q := strings.ToUpper(strings.TrimSpace(root.Get("quality").String())); q != "" {
		return q
	}
	return "GOOD"
}

// magnitudeFallback 设备未直接上报总场 magnitude 时，由 bx/by/bz 计算 |B|（nT）。
func magnitudeFallback(root *gjson.Json, jsonPath string) (float64, bool) {
	if jsonPath != "magnitude" {
		return 0, false
	}
	bx, by, bz := root.Get("bx"), root.Get("by"), root.Get("bz")
	if bx.IsNil() || by.IsNil() || bz.IsNil() {
		return 0, false
	}
	x, y, z := bx.Float64(), by.Float64(), bz.Float64()
	return math.Sqrt(x*x + y*y + z*z), true
}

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
	quality := payloadQuality(root)
	var out []model.DeviceMessage
	for _, pt := range pts {
		v := root.Get(pt.JSONPath)
		var val interface{}
		if v.IsNil() {
			m, ok := magnitudeFallback(root, pt.JSONPath)
			if !ok {
				continue
			}
			val = m
		} else {
			val = v.Val()
		}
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
			Quality:   quality,
			Type:      strings.ToUpper(mqttType),
			Unit:      pt.Unit,
		})
	}
	return out
}
