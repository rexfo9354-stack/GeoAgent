package telemetry

import (
	"encoding/json"
	"testing"
	"time"

	"github.com/gogf/gf/v2/os/gctx"

	"device-gateway/internal/model"
)

func point(device, code string) model.DeviceMessage {
	return model.DeviceMessage{DeviceID: device, PointCode: code, Value: 1.0, Timestamp: 1}
}

// nil 过滤集合表示「不过滤」，只有显式给出集合时才做白名单——WebSocket 客户端
// 省略 deviceIds 时应当收到全部设备，这是面板默认行为。
func TestSubscribeFilterAllows(t *testing.T) {
	cases := []struct {
		name  string
		f     SubscribeFilter
		msg   model.DeviceMessage
		allow bool
	}{
		{"nil 集合放行全部", SubscribeFilter{}, point("d1", "p1"), true},
		{"设备命中", SubscribeFilter{DeviceIDs: map[string]struct{}{"d1": {}}}, point("d1", "p1"), true},
		{"设备未命中", SubscribeFilter{DeviceIDs: map[string]struct{}{"d2": {}}}, point("d1", "p1"), false},
		{"点位命中", SubscribeFilter{PointCodes: map[string]struct{}{"p1": {}}}, point("d1", "p1"), true},
		{"点位未命中", SubscribeFilter{PointCodes: map[string]struct{}{"p9": {}}}, point("d1", "p1"), false},
		{"两条件均命中", SubscribeFilter{
			DeviceIDs:  map[string]struct{}{"d1": {}},
			PointCodes: map[string]struct{}{"p1": {}},
		}, point("d1", "p1"), true},
		{"设备命中但点位未命中(AND 语义)", SubscribeFilter{
			DeviceIDs:  map[string]struct{}{"d1": {}},
			PointCodes: map[string]struct{}{"p9": {}},
		}, point("d1", "p1"), false},
		{"空集合=全部拒绝", SubscribeFilter{DeviceIDs: map[string]struct{}{}}, point("d1", "p1"), false},
	}
	for _, c := range cases {
		if got := c.f.Allows(c.msg); got != c.allow {
			t.Errorf("%s: Allows()=%v, want %v", c.name, got, c.allow)
		}
	}
}

func TestSubscribeAndUnsubscribe(t *testing.T) {
	h := NewHub()

	_, cancel := h.Subscribe("ws-1", 4, SubscribeFilter{})
	if got := h.SubscriberCount(); got != 1 {
		t.Fatalf("订阅后应为 1，实际 %d", got)
	}
	cancel()
	if got := h.SubscriberCount(); got != 0 {
		t.Fatalf("退订后应为 0，实际 %d", got)
	}
	// WebSocket 断连会触发 defer cancel()，重复调用不能 panic（channel 二次 close）。
	cancel()
	if got := h.SubscriberCount(); got != 0 {
		t.Fatalf("重复退订后仍应为 0，实际 %d", got)
	}
}

func TestSubscribeSameIDReplaces(t *testing.T) {
	h := NewHub()
	_, cancel1 := h.Subscribe("ws-1", 1, SubscribeFilter{})
	defer cancel1()
	_, cancel2 := h.Subscribe("ws-1", 1, SubscribeFilter{})
	defer cancel2()

	if got := h.SubscriberCount(); got != 1 {
		t.Errorf("同一 ID 重复订阅应只保留一个，实际 %d", got)
	}
}

type envelope struct {
	Type     string               `json:"type"`
	Messages []model.DeviceMessage `json:"messages"`
}

// 无过滤订阅者收到全量消息。
func TestPublishPointsBroadcastsAll(t *testing.T) {
	h := NewHub()
	sub, cancel := h.Subscribe("ws-1", 4, SubscribeFilter{})
	defer cancel()

	msgs := []model.DeviceMessage{point("d1", "p1"), point("d2", "p2")}
	h.PublishPoints(gctx.GetInitCtx(), msgs)

	select {
	case raw := <-sub.Send:
		var env envelope
		if err := json.Unmarshal(raw, &env); err != nil {
			t.Fatalf("载荷无法解析: %v", err)
		}
		if env.Type != "device_messages" {
			t.Errorf("type=%q, want device_messages", env.Type)
		}
		if len(env.Messages) != 2 {
			t.Errorf("应收到 2 条消息，实际 %d", len(env.Messages))
		}
	case <-time.After(time.Second):
		t.Fatal("订阅者未收到广播")
	}
}

// 带过滤的订阅者只收到匹配点位；全部不匹配时不下发空包。
func TestPublishPointsRespectsFilter(t *testing.T) {
	h := NewHub()
	sub, cancel := h.Subscribe("ws-1", 4, SubscribeFilter{PointCodes: map[string]struct{}{"p1": {}}})
	defer cancel()

	h.PublishPoints(gctx.GetInitCtx(), []model.DeviceMessage{point("d1", "p1"), point("d1", "p2")})

	select {
	case raw := <-sub.Send:
		var env envelope
		if err := json.Unmarshal(raw, &env); err != nil {
			t.Fatalf("载荷无法解析: %v", err)
		}
		if len(env.Messages) != 1 || env.Messages[0].PointCode != "p1" {
			t.Fatalf("过滤后应只剩 p1，实际 %+v", env.Messages)
		}
	case <-time.After(time.Second):
		t.Fatal("订阅者未收到广播")
	}

	// 再来一批完全不匹配的，不应产生任何下发（否则客户端会收到空 payload）。
	h.PublishPoints(gctx.GetInitCtx(), []model.DeviceMessage{point("d1", "p9")})
	select {
	case raw := <-sub.Send:
		t.Fatalf("全部不匹配时不应下发，却收到 %s", raw)
	case <-time.After(100 * time.Millisecond):
	}
}

func TestPublishPointsEmptyIsNoop(t *testing.T) {
	h := NewHub()
	sub, cancel := h.Subscribe("ws-1", 1, SubscribeFilter{})
	defer cancel()

	h.PublishPoints(gctx.GetInitCtx(), nil)
	select {
	case raw := <-sub.Send:
		t.Fatalf("空消息列表不应广播，却收到 %s", raw)
	case <-time.After(100 * time.Millisecond):
	}
}

// 慢客户端（缓冲满）必须被丢弃而不是阻塞发布方——MQTT 回调不能被单个 WS 拖死。
func TestPublishPointsDropsWhenBufferFull(t *testing.T) {
	h := NewHub()
	_, cancel := h.Subscribe("slow", 1, SubscribeFilter{})
	defer cancel()

	done := make(chan struct{})
	go func() {
		defer close(done)
		for i := 0; i < 5; i++ {
			h.PublishPoints(gctx.GetInitCtx(), []model.DeviceMessage{point("d1", "p1")})
		}
	}()
	select {
	case <-done:
	case <-time.After(2 * time.Second):
		t.Fatal("缓冲满时 PublishPoints 被阻塞")
	}
}

func TestPublishLegacy(t *testing.T) {
	h := NewHub()
	sub, cancel := h.Subscribe("ws-1", 2, SubscribeFilter{})
	defer cancel()

	h.PublishLegacy(gctx.GetInitCtx(), &model.TelemetryMessage{DeviceID: "d1", DataType: "magnetic", Timestamp: 7})

	select {
	case raw := <-sub.Send:
		var got model.TelemetryMessage
		if err := json.Unmarshal(raw, &got); err != nil {
			t.Fatalf("载荷无法解析: %v", err)
		}
		if got.DeviceID != "d1" || got.DataType != "magnetic" || got.Timestamp != 7 {
			t.Errorf("消息字段不符: %+v", got)
		}
	case <-time.After(time.Second):
		t.Fatal("未收到 legacy 广播")
	}
}

func TestUpdateStatusAndOnlineCount(t *testing.T) {
	h := NewHub()

	if _, ok := h.GetStatus("d1"); ok {
		t.Fatal("未上报前不应存在状态")
	}
	h.UpdateStatus(&model.DeviceStatus{DeviceID: "d1", Online: true, Battery: 88})
	h.UpdateStatus(&model.DeviceStatus{DeviceID: "d2", Online: true})

	if got := h.OnlineCount(); got != 2 {
		t.Errorf("OnlineCount()=%d, want 2", got)
	}
	st, ok := h.GetStatus("d1")
	if !ok {
		t.Fatal("d1 状态应存在")
	}
	if st.Battery != 88 || !st.Online {
		t.Errorf("状态字段不符: %+v", st)
	}

	// 同设备心跳覆盖，不重复计数。
	h.UpdateStatus(&model.DeviceStatus{DeviceID: "d1", Online: false})
	if got := h.OnlineCount(); got != 2 {
		t.Errorf("覆盖同设备不应增加计数，实际 %d", got)
	}
	if st, _ := h.GetStatus("d1"); st.Online {
		t.Error("d1 状态应被覆盖为离线")
	}
}

// UpdateStatus 存值、GetStatus 取值断言，两者类型必须一致——
// 曾经存的是 *DeviceStatus 而取的是 DeviceStatus，导致快照接口每次调用都 panic。
func TestUpdateStatusNilAndEmptyIsSafe(t *testing.T) {
	h := NewHub()

	h.UpdateStatus(nil)
	h.UpdateStatus(&model.DeviceStatus{})

	if got := h.OnlineCount(); got != 0 {
		t.Errorf("空设备 ID 不应入表，实际 %d", got)
	}
	// 关键回归点：有状态时必须能取回，且不 panic。
	h.UpdateStatus(&model.DeviceStatus{DeviceID: "d1", Online: true})
	if _, ok := h.GetStatus("d1"); !ok {
		t.Fatal("GetStatus 取不到刚写入的状态（类型断言不一致？）")
	}
}

// 全局单例必须可用（metrics 的 GaugeFunc 会读它，nil 会导致启动即崩）。
func TestGlobalHubIsUsable(t *testing.T) {
	if Global == nil {
		t.Fatal("Global 单例未初始化")
	}
	_ = Global.SubscriberCount()
	_ = Global.OnlineCount()
}
