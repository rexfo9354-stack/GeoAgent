package cache

import (
	"sync"

	"device-gateway/internal/model"
)

// Latest 设备最新点值缓存（网关侧快照，Java 侧另有 MagLatestValueCache）
type Latest struct {
	mu       sync.RWMutex
	byDevice map[string]map[string]model.DeviceMessage
	writes   int64
}

var Global = &Latest{byDevice: make(map[string]map[string]model.DeviceMessage)}

func (c *Latest) Put(msgs []model.DeviceMessage) {
	if len(msgs) == 0 {
		return
	}
	c.mu.Lock()
	defer c.mu.Unlock()
	for _, msg := range msgs {
		if msg.DeviceID == "" || msg.PointCode == "" {
			continue
		}
		pts, ok := c.byDevice[msg.DeviceID]
		if !ok {
			pts = make(map[string]model.DeviceMessage)
			c.byDevice[msg.DeviceID] = pts
		}
		if old, ok := pts[msg.PointCode]; ok && old.Timestamp > msg.Timestamp {
			continue
		}
		pts[msg.PointCode] = msg
		c.writes++
	}
}

func (c *Latest) ByDevice(deviceID string) map[string]model.DeviceMessage {
	c.mu.RLock()
	defer c.mu.RUnlock()
	src := c.byDevice[deviceID]
	if len(src) == 0 {
		return map[string]model.DeviceMessage{}
	}
	out := make(map[string]model.DeviceMessage, len(src))
	for k, v := range src {
		out[k] = v
	}
	return out
}

func (c *Latest) WriteCount() int64 {
	c.mu.RLock()
	defer c.mu.RUnlock()
	return c.writes
}
