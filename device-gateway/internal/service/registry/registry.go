package registry

import (
	"context"
	"os"
	"sync"

	"github.com/gogf/gf/v2/encoding/gjson"
	"github.com/gogf/gf/v2/frame/g"
)

// PointDef 点表条目
type PointDef struct {
	Code       string   `json:"code"`
	Name       string   `json:"name"`
	JSONPath   string   `json:"jsonPath"`
	Unit       string   `json:"unit"`
	UpperLimit *float64 `json:"upperLimit"`
	LowerLimit *float64 `json:"lowerLimit"`
}

// Registry MQTT 类型 → 点位列表
type Registry struct {
	mu         sync.RWMutex
	byMQTTType map[string][]PointDef
}

var global = &Registry{byMQTTType: make(map[string][]PointDef)}

// Global 点表单例
func Global() *Registry { return global }

// Load 从 YAML/JSON 文件加载（GoFrame gjson 解析 YAML）
func (r *Registry) Load(ctx context.Context, path string) error {
	raw, err := os.ReadFile(path)
	if err != nil {
		return err
	}
	j, err := gjson.LoadContent(raw)
	if err != nil {
		return err
	}
	types := j.Get("mqttTypes").Map()
	byType := make(map[string][]PointDef, len(types))
	for suffix, node := range types {
		var pts []PointDef
		for _, p := range gjson.New(node).Get("points").Array() {
			var def PointDef
			_ = gjson.New(p).Scan(&def)
			if def.Code != "" && def.JSONPath != "" {
				pts = append(pts, def)
			}
		}
		byType[suffix] = pts
	}
	r.mu.Lock()
	r.byMQTTType = byType
	r.mu.Unlock()
	g.Log().Infof(ctx, "point registry loaded: %d mqtt types from %s", len(byType), path)
	return nil
}

// PointsForMQTTType 如 magnetic / gnss / telemetry
func (r *Registry) PointsForMQTTType(mqttType string) []PointDef {
	r.mu.RLock()
	defer r.mu.RUnlock()
	out := r.byMQTTType[mqttType]
	if len(out) == 0 {
		return nil
	}
	dup := make([]PointDef, len(out))
	copy(dup, out)
	return dup
}
