package telemetry

import (
	"context"
	"encoding/json"
	"sync"

	"github.com/gogf/gf/v2/frame/g"

	"device-gateway/internal/model"
)

// SubscribeFilter WebSocket 订阅过滤
type SubscribeFilter struct {
	DeviceIDs  map[string]struct{}
	PointCodes map[string]struct{}
}

func (f SubscribeFilter) Allows(msg model.DeviceMessage) bool {
	if f.DeviceIDs != nil {
		if _, ok := f.DeviceIDs[msg.DeviceID]; !ok {
			return false
		}
	}
	if f.PointCodes != nil {
		if _, ok := f.PointCodes[msg.PointCode]; !ok {
			return false
		}
	}
	return true
}

// Subscriber 遥测订阅者（WebSocket 客户端等）
type Subscriber struct {
	ID     string
	Filter SubscribeFilter
	Send   chan []byte
}

// Hub 遥测中心：聚合 MQTT 上报并广播给内部订阅者
type Hub struct {
	mu     sync.RWMutex
	subs   map[string]*Subscriber
	online sync.Map // deviceID -> model.DeviceStatus
}

// Global 全局遥测中心单例
var Global = NewHub()

func NewHub() *Hub {
	return &Hub{
		subs: make(map[string]*Subscriber),
	}
}

// Subscribe 注册遥测订阅者，返回退订函数
func (h *Hub) Subscribe(id string, buffer int, filter SubscribeFilter) (*Subscriber, context.CancelFunc) {
	s := &Subscriber{
		ID:     id,
		Filter: filter,
		Send:   make(chan []byte, buffer),
	}
	h.mu.Lock()
	h.subs[id] = s
	h.mu.Unlock()
	return s, func() {
		h.Unsubscribe(id)
	}
}

// Unsubscribe 注销订阅者
func (h *Hub) Unsubscribe(id string) {
	h.mu.Lock()
	if s, ok := h.subs[id]; ok {
		delete(h.subs, id)
		close(s.Send)
	}
	h.mu.Unlock()
}

// PublishLegacy 广播旧版 TelemetryMessage（兼容 demo）
func (h *Hub) PublishLegacy(ctx context.Context, msg *model.TelemetryMessage) {
	payload, err := json.Marshal(msg)
	if err != nil {
		g.Log().Warningf(ctx, "telemetry json marshal error: %+v", err)
		return
	}
	h.mu.RLock()
	defer h.mu.RUnlock()
	for _, s := range h.subs {
		select {
		case s.Send <- payload:
		default:
			g.Log().Warningf(ctx, "telemetry subscriber %s buffer full, dropped", s.ID)
		}
	}
}

// PublishPoints 广播统一点级消息
func (h *Hub) PublishPoints(ctx context.Context, messages []model.DeviceMessage) {
	if len(messages) == 0 {
		return
	}
	envelope, err := json.Marshal(map[string]any{
		"type":     "device_messages",
		"messages": messages,
	})
	if err != nil {
		return
	}
	h.mu.RLock()
	defer h.mu.RUnlock()
	for _, s := range h.subs {
		if s.Filter.DeviceIDs != nil || s.Filter.PointCodes != nil {
			filtered := filterMessages(messages, s.Filter)
			if len(filtered) == 0 {
				continue
			}
			payload, err := json.Marshal(map[string]any{
				"type":     "device_messages",
				"messages": filtered,
			})
			if err != nil {
				continue
			}
			h.trySend(ctx, s, payload)
			continue
		}
		h.trySend(ctx, s, envelope)
	}
}

func filterMessages(in []model.DeviceMessage, f SubscribeFilter) []model.DeviceMessage {
	var out []model.DeviceMessage
	for _, m := range in {
		if f.Allows(m) {
			out = append(out, m)
		}
	}
	return out
}

func (h *Hub) trySend(ctx context.Context, s *Subscriber, payload []byte) {
	select {
	case s.Send <- payload:
	default:
		g.Log().Warningf(ctx, "telemetry subscriber %s buffer full, dropped", s.ID)
	}
}

// UpdateStatus 更新设备在线状态
//
// 存值而非指针：GetStatus 按 model.DeviceStatus 取值断言，存 *model.DeviceStatus
// 会让 /api/devices/{id}/snapshot 直接 panic（interface conversion）。
// 另外心跳包每来一次就替换整份状态，存值也不会让不同 goroutine 共享可变对象。
func (h *Hub) UpdateStatus(st *model.DeviceStatus) {
	if st == nil || st.DeviceID == "" {
		return
	}
	h.online.Store(st.DeviceID, *st)
}

// GetStatus 获取设备在线状态
func (h *Hub) GetStatus(deviceID string) (model.DeviceStatus, bool) {
	v, ok := h.online.Load(deviceID)
	if !ok {
		return model.DeviceStatus{}, false
	}
	return v.(model.DeviceStatus), true
}

// SubscriberCount 当前订阅者数量
func (h *Hub) SubscriberCount() int {
	h.mu.RLock()
	defer h.mu.RUnlock()
	return len(h.subs)
}

// OnlineCount 在线设备数
func (h *Hub) OnlineCount() int {
	n := 0
	h.online.Range(func(_, _ any) bool {
		n++
		return true
	})
	return n
}
