package cache

import (
	"fmt"
	"sync"
	"testing"

	"device-gateway/internal/model"
)

// num 取出 DeviceMessage.Value（interface{}）里的数值。
// 直接写 `got.Value != 100` 会把常量当 int 比较，与 float64 永远不等——
// 这是 interface{} 比较的经典陷阱，统一走这里。
func num(t *testing.T, v interface{}) float64 {
	t.Helper()
	f, ok := v.(float64)
	if !ok {
		t.Fatalf("期望 float64，实际 %T (%v)", v, v)
	}
	return f
}

func msg(device, code string, value float64, ts int64) model.DeviceMessage {
	return model.DeviceMessage{
		DeviceID:  device,
		PointCode: code,
		Value:     value,
		Timestamp: ts,
		Quality:   "GOOD",
		Type:      "MAGNETIC",
	}
}

// 空切片、缺 DeviceID、缺 PointCode 都不应进入缓存（否则会产生脏 key）。
func TestPutIgnoresInvalidMessages(t *testing.T) {
	c := &Latest{byDevice: map[string]map[string]model.DeviceMessage{}}

	c.Put(nil)
	c.Put([]model.DeviceMessage{})
	c.Put([]model.DeviceMessage{
		msg("", "mag-bx", 1, 1000),
		msg("dev1", "", 1, 1000),
	})

	if got := len(c.ByDevice("")); got != 0 {
		t.Errorf("空 DeviceID 不应写入，实际 %d 条", got)
	}
	if got := len(c.ByDevice("dev1")); got != 0 {
		t.Errorf("空 PointCode 不应写入，实际 %d 条", got)
	}
	if got := c.WriteCount(); got != 0 {
		t.Errorf("无有效消息时 WriteCount 应为 0，实际 %d", got)
	}
}

// 设备时钟回拨或网络乱序时，旧时间戳不得覆盖新值——这是缓存正确性的核心约束。
func TestPutKeepsNewestTimestamp(t *testing.T) {
	c := &Latest{byDevice: map[string]map[string]model.DeviceMessage{}}

	c.Put([]model.DeviceMessage{msg("dev1", "mag-bx", 100, 2000)})
	c.Put([]model.DeviceMessage{msg("dev1", "mag-bx", 50, 1000)}) // 迟到的旧包

	got := c.ByDevice("dev1")["mag-bx"]
	if num(t, got.Value) != 100 || got.Timestamp != 2000 {
		t.Fatalf("旧时间戳覆盖了新值：got value=%v ts=%d，want value=100 ts=2000", got.Value, got.Timestamp)
	}
	if n := c.WriteCount(); n != 1 {
		t.Errorf("被丢弃的旧包不应计入 WriteCount，实际 %d", n)
	}

	// 等时间戳（同一毫秒内的更新）应生效，否则并发写入会丢数据。
	c.Put([]model.DeviceMessage{msg("dev1", "mag-bx", 300, 2000)})
	if got := c.ByDevice("dev1")["mag-bx"]; num(t, got.Value) != 300 {
		t.Errorf("同时间戳应覆盖为最新值，实际 %v", got.Value)
	}
}

// ByDevice 必须返回副本：调用方（HTTP handler）篡改结果不能污染缓存。
func TestByDeviceReturnsCopy(t *testing.T) {
	c := &Latest{byDevice: map[string]map[string]model.DeviceMessage{}}
	c.Put([]model.DeviceMessage{msg("dev1", "mag-bx", 100, 1000)})

	snapshot := c.ByDevice("dev1")
	snapshot["mag-bx"] = msg("dev1", "mag-bx", -1, 1)
	delete(snapshot, "mag-bx")

	if got := num(t, c.ByDevice("dev1")["mag-bx"].Value); got != 100 {
		t.Errorf("返回值被改写后污染了缓存，实际 %v", got)
	}
}

// 未知设备返回空 map 而非 nil，避免 handler 侧 json.Marshal 出 null。
func TestByDeviceUnknownReturnsEmptyMap(t *testing.T) {
	c := &Latest{byDevice: map[string]map[string]model.DeviceMessage{}}
	got := c.ByDevice("nope")
	if got == nil {
		t.Fatal("未知设备应返回空 map，实际 nil")
	}
	if len(got) != 0 {
		t.Errorf("未知设备应返回空 map，实际 %d 条", len(got))
	}
}

// 设备之间互不干扰。
func TestPutIsolatesDevices(t *testing.T) {
	c := &Latest{byDevice: map[string]map[string]model.DeviceMessage{}}
	c.Put([]model.DeviceMessage{
		msg("dev1", "mag-bx", 1, 1000),
		msg("dev2", "mag-bx", 2, 1000),
	})
	if v := num(t, c.ByDevice("dev1")["mag-bx"].Value); v != 1 {
		t.Errorf("dev1 值被串改：%v", v)
	}
	if v := num(t, c.ByDevice("dev2")["mag-bx"].Value); v != 2 {
		t.Errorf("dev2 值被串改：%v", v)
	}
	if n := c.WriteCount(); n != 2 {
		t.Errorf("WriteCount 应为 2，实际 %d", n)
	}
}

// 并发写入 + 读取：配合 -race 可检出锁使用错误（MQTT 回调与 HTTP handler 会并发至此）。
func TestConcurrentPutAndRead(t *testing.T) {
	c := &Latest{byDevice: map[string]map[string]model.DeviceMessage{}}

	var wg sync.WaitGroup
	for i := 0; i < 8; i++ {
		wg.Add(1)
		go func(i int) {
			defer wg.Done()
			dev := fmt.Sprintf("dev%d", i%4)
			for j := 0; j < 100; j++ {
				c.Put([]model.DeviceMessage{msg(dev, fmt.Sprintf("p%d", j%10), float64(j), int64(j))})
				_ = c.ByDevice(dev)
				_ = c.WriteCount()
			}
		}(i)
	}
	wg.Wait()

	if n := c.WriteCount(); n == 0 {
		t.Fatal("并发写入后 WriteCount 不应为 0")
	}
	if got := len(c.ByDevice("dev0")); got != 10 {
		t.Errorf("dev0 应有 10 个点位，实际 %d", got)
	}
}
