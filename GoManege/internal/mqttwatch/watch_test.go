package mqttwatch

import (
	"encoding/json"
	"os"
	"testing"
	"time"

	"gomanege/internal/cfg"
)

// 观察者的 onMessage 会读 cfg.Global.Broker.HistorySize，必须先初始化配置单例。
func TestMain(m *testing.M) {
	if _, err := cfg.Load(""); err != nil {
		panic("初始化默认配置失败: " + err.Error())
	}
	os.Exit(m.Run())
}

// fakeMsg 满足 mqtt.Message 接口，避免单测依赖真实 broker。
type fakeMsg struct {
	topic   string
	payload []byte
}

func (m fakeMsg) Duplicate() bool  { return false }
func (m fakeMsg) Qos() byte        { return 1 }
func (m fakeMsg) Retained() bool   { return false }
func (m fakeMsg) Topic() string    { return m.topic }
func (m fakeMsg) MessageID() uint16 { return 1 }
func (m fakeMsg) Payload() []byte  { return m.payload }
func (m fakeMsg) Ack()             {}

// 主题约定 platform/device/{deviceId}/{msgType...}，解析错位会导致统计与设备列表全错。
func TestOnMessageParsesTopic(t *testing.T) {
	w := New()
	w.onMessage(nil, fakeMsg{topic: "platform/device/dev1/magnetic", payload: []byte(`{"bx":1}`)})

	st := w.Stats()
	if st["msgTotal"].(int64) != 1 {
		t.Errorf("msgTotal=%v, want 1", st["msgTotal"])
	}
	byType := st["byType"].(map[string]int64)
	if byType["magnetic"] != 1 {
		t.Errorf("byType 统计错误: %+v", byType)
	}

	devs := w.Devices()
	if len(devs) != 1 || devs[0].DeviceID != "dev1" {
		t.Fatalf("设备列表解析错误: %+v", devs)
	}
	if devs[0].Count != 1 || devs[0].LastMsgType != "magnetic" || !devs[0].Online {
		t.Errorf("设备状态不符: %+v", devs[0])
	}

	hist := w.History(10, "all")
	if len(hist) != 1 || hist[0].DeviceID != "dev1" || hist[0].MsgType != "magnetic" {
		t.Fatalf("历史记录不符: %+v", hist)
	}
	if string(hist[0].Payload) != `{"bx":1}` {
		t.Errorf("载荷应原样保存，实际 %s", hist[0].Payload)
	}
}

// 多级 msgType（主题后缀带 /）应完整保留，不能只取第一段。
func TestOnMessageNestedMsgType(t *testing.T) {
	w := New()
	w.onMessage(nil, fakeMsg{topic: "platform/device/dev1/file/upload"})

	devs := w.Devices()
	if len(devs) != 1 || devs[0].LastMsgType != "file/upload" {
		t.Errorf("多级主题解析错误: %+v", devs)
	}
}

// 主题层级不足时直接忽略，不能因切片越界 panic（脏主题、保留主题都会进这里）。
func TestOnMessageIgnoresShortTopic(t *testing.T) {
	w := New()
	for _, topic := range []string{"", "platform", "platform/device", "platform/device/"} {
		w.onMessage(nil, fakeMsg{topic: topic})
	}
	if st := w.Stats(); st["msgTotal"].(int64) != 0 {
		t.Errorf("非法主题不应计数，实际 %v", st["msgTotal"])
	}
}

// 历史缓冲按配置上限滚动，防止长时间运行内存无界增长。
func TestOnMessageTrimsHistory(t *testing.T) {
	old := cfg.Global.Broker.HistorySize
	cfg.Global.Broker.HistorySize = 3
	defer func() { cfg.Global.Broker.HistorySize = old }()

	w := New()
	for i := 0; i < 5; i++ {
		w.onMessage(nil, fakeMsg{topic: "platform/device/dev1/magnetic", payload: []byte{byte('0' + i)}})
	}

	hist := w.History(10, "all")
	if len(hist) != 3 {
		t.Fatalf("历史上限为 3，实际保留 %d 条", len(hist))
	}
	// 最新在前
	if string(hist[0].Payload) != "4" || string(hist[2].Payload) != "2" {
		t.Errorf("滚动后应保留最近 3 条，实际 %s/%s/%s", hist[0].Payload, hist[1].Payload, hist[2].Payload)
	}
}

func TestHistoryFilterAndLimit(t *testing.T) {
	w := New()
	w.onMessage(nil, fakeMsg{topic: "platform/device/dev1/magnetic"})
	w.onMessage(nil, fakeMsg{topic: "platform/device/dev1/gnss"})
	w.onMessage(nil, fakeMsg{topic: "platform/device/dev2/magnetic"})

	if got := w.History(10, "magnetic"); len(got) != 2 {
		t.Errorf("按类型过滤应有 2 条，实际 %d", len(got))
	}
	if got := w.History(10, "all"); len(got) != 3 {
		t.Errorf("all 应返回全部 3 条，实际 %d", len(got))
	}
	if got := w.History(2, "all"); len(got) != 2 {
		t.Errorf("limit=2 应返回 2 条，实际 %d", len(got))
	}
	if got := w.History(0, "all"); len(got) != 3 {
		t.Errorf("limit<=0 应返回全部，实际 %d", len(got))
	}
	// 倒序：最后收到的在最前
	if got := w.History(1, "all"); got[0].DeviceID != "dev2" {
		t.Errorf("应按时间倒序，首条实际 %+v", got[0])
	}
}

// 设备列表按最后活跃时间倒序，且超过 30 秒判离线。
func TestDevicesOrderAndOnlineFlag(t *testing.T) {
	w := New()
	w.mu.Lock()
	w.devices["old"] = &DeviceInfo{DeviceID: "old", LastSeen: time.Now().Add(-time.Minute).UnixMilli()}
	w.devices["new"] = &DeviceInfo{DeviceID: "new", LastSeen: time.Now().UnixMilli()}
	w.mu.Unlock()

	devs := w.Devices()
	if len(devs) != 2 {
		t.Fatalf("应有 2 台设备，实际 %d", len(devs))
	}
	if devs[0].DeviceID != "new" {
		t.Errorf("最新活跃设备应排首位，实际 %q", devs[0].DeviceID)
	}
	if !devs[0].Online {
		t.Error("刚上报的设备应在线")
	}
	if devs[1].Online {
		t.Error("超过 30 秒未上报应判离线")
	}
}

// Stats 里的 map 必须是副本，否则前端序列化与内部写入并发会触发 data race。
func TestStatsReturnsCopy(t *testing.T) {
	w := New()
	w.onMessage(nil, fakeMsg{topic: "platform/device/dev1/magnetic"})

	byType := w.Stats()["byType"].(map[string]int64)
	byType["magnetic"] = 999

	if got := w.Stats()["byType"].(map[string]int64)["magnetic"]; got != 1 {
		t.Errorf("Stats 返回值被修改后污染了内部状态: %d", got)
	}
}

// 订阅者应收到底层 JSON（type=msg），退订后不再收到且不 panic。
func TestSubscribeAndBroadcast(t *testing.T) {
	w := New()
	ch, cancel := w.Subscribe()

	w.onMessage(nil, fakeMsg{topic: "platform/device/dev1/magnetic", payload: []byte(`{"bx":1}`)})

	select {
	case raw := <-ch:
		var v map[string]any
		if err := json.Unmarshal(raw, &v); err != nil {
			t.Fatalf("广播载荷无法解析: %v", err)
		}
		if v["type"] != "msg" {
			t.Errorf("广播 type=%v, want msg", v["type"])
		}
	case <-time.After(time.Second):
		t.Fatal("订阅者未收到广播")
	}

	cancel()
	cancel() // 重复退订不能 panic（WS 断连可能触发两次）
	if got := w.Stats()["subscriberCount"].(int); got != 0 {
		t.Errorf("退订后订阅者应为 0，实际 %d", got)
	}
}

// 慢客户端不能阻塞 MQTT 回调线程——缓冲满时直接丢弃。
func TestBroadcastDoesNotBlockOnSlowSubscriber(t *testing.T) {
	w := New()
	_, cancel := w.Subscribe()
	defer cancel()

	done := make(chan struct{})
	go func() {
		defer close(done)
		for i := 0; i < 300; i++ { // 订阅缓冲 256，必然写满
			w.onMessage(nil, fakeMsg{topic: "platform/device/dev1/magnetic"})
		}
	}()
	select {
	case <-done:
	case <-time.After(5 * time.Second):
		t.Fatal("缓冲满时广播被阻塞（慢客户端拖垮 MQTT 回调）")
	}
}

func TestReset(t *testing.T) {
	w := New()
	w.onMessage(nil, fakeMsg{topic: "platform/device/dev1/magnetic"})
	w.Reset()

	st := w.Stats()
	if st["msgTotal"].(int64) != 0 || st["deviceCount"].(int) != 0 || st["historySize"].(int) != 0 {
		t.Errorf("Reset 后统计未清空: %+v", st)
	}
	if len(w.Devices()) != 0 {
		t.Error("Reset 后设备列表应为空")
	}
}

// 速率统计只看最近 60 秒窗口，窗口外的老消息不计入。
func TestRateMinWindow(t *testing.T) {
	w := New()
	now := time.Now().UnixMilli()
	// 2 条在窗口内、2 条在窗口外
	w.times = []int64{now - 120_000, now - 90_000, now - 5_000, now - 1_000}

	if got := w.rateMinLocked(); got != 2 {
		t.Errorf("rateMin 应只统计 60 秒内 2 条，实际 %v", got)
	}

	w.times = nil
	if got := w.rateMinLocked(); got != 0 {
		t.Errorf("无数据时应为 0，实际 %v", got)
	}
}

func TestSortSliceDesc(t *testing.T) {
	list := []DeviceInfo{{DeviceID: "a", LastSeen: 1}, {DeviceID: "c", LastSeen: 3}, {DeviceID: "b", LastSeen: 2}}
	sortSlice(list)
	if list[0].DeviceID != "c" || list[1].DeviceID != "b" || list[2].DeviceID != "a" {
		t.Errorf("排序结果不符: %+v", list)
	}
}

func TestCopyMapIsCopy(t *testing.T) {
	src := map[string]int64{"a": 1}
	out := copyMap(src)
	out["a"] = 2
	if src["a"] != 1 {
		t.Error("copyMap 返回的不是副本")
	}
	if out == nil || len(out) != 1 {
		t.Error("copyMap 结果异常")
	}
}

// 未连接时 Publish 必须返回错误而不是 panic（面板在上游 broker 挂掉时仍要能响应）。
func TestPublishWithoutConnection(t *testing.T) {
	w := New()
	if err := w.Publish("platform/device/dev1/magnetic", []byte(`{}`)); err == nil {
		t.Fatal("未连接时 Publish 应返回错误")
	}
}
