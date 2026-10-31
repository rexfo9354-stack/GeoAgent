package normalize

import (
	"math"
	"testing"
	"time"

	"github.com/gogf/gf/v2/os/gctx"

	"device-gateway/internal/model"
	"device-gateway/internal/service/registry"
)

// loadFixture 把单测点表灌进全量 registry 单例。
// 点表是进程级单例（生产里由 mqtt.Start 前加载），单测只能复用同一条路径注入，
// 否则测的就不是线上真正跑的那套展开逻辑。
func loadFixture(t *testing.T) {
	t.Helper()
	if err := registry.Global().Load(gctx.GetInitCtx(), "testdata/points_test.yml"); err != nil {
		t.Fatalf("加载点表失败: %v", err)
	}
}

// byCode 便于按点位断言。
func byCode(msgs []model.DeviceMessage) map[string]model.DeviceMessage {
	m := make(map[string]model.DeviceMessage, len(msgs))
	for _, x := range msgs {
		m[x.PointCode] = x
	}
	return m
}

func TestExpandTelemetryFlatPayload(t *testing.T) {
	loadFixture(t)

	payload := []byte(`{"missionId":"m1","bx":1.5,"by":-2,"bz":3,"magnitude":4.2}`)
	got := ExpandTelemetry("dev1", "magnetic", payload, 1700000000000)

	if len(got) != 5 {
		t.Fatalf("应展开 5 个点位，实际 %d: %+v", len(got), got)
	}
	m := byCode(got)

	if v := m["mag-bx"]; v.Value != 1.5 || v.Unit != "nT" {
		t.Errorf("mag-bx 展开错误: value=%v unit=%q", v.Value, v.Unit)
	}
	// 数值统一转 float64：下游 Java ingest 按 double 接收，int→float 的歧义要在这里抹平。
	if _, ok := m["mag-by"].Value.(float64); !ok {
		t.Errorf("mag-by 应为 float64，实际 %T", m["mag-by"].Value)
	}
	if v := m["mag-|b|"].Value; v != 4.2 {
		t.Errorf("设备直接上报的 magnitude 应优先，实际 %v", v)
	}
	if v := m["mission-id"].Value; v != "m1" {
		t.Errorf("字符串点位应原样透传，实际 %T %v", v, v)
	}
	// 公共字段
	for _, x := range got {
		if x.DeviceID != "dev1" || x.Timestamp != 1700000000000 || x.Type != "MAGNETIC" || x.Quality != "GOOD" {
			t.Errorf("公共字段不符: %+v", x)
		}
	}
}

// 设备只上报三轴时，总场由 |B| 计算补全（否则面板上总场永远是空）。
func TestExpandTelemetryMagnitudeFallback(t *testing.T) {
	loadFixture(t)

	got := byCode(ExpandTelemetry("dev1", "magnetic", []byte(`{"bx":3,"by":4,"bz":0}`), 1))
	mag, ok := got["mag-|b|"]
	if !ok {
		t.Fatalf("缺少由三轴推导的总场，实际点位: %v", keys(got))
	}
	if math.Abs(mag.Value.(float64)-5) > 1e-9 {
		t.Errorf("|B| 应为 5，实际 %v", mag.Value)
	}
}

// 三轴不全时不能硬算总场（缺一轴算出来的值是错的，比没有更糟）。
func TestExpandTelemetryMagnitudeNeedsAllAxes(t *testing.T) {
	loadFixture(t)

	got := byCode(ExpandTelemetry("dev1", "magnetic", []byte(`{"bx":3,"by":4}`), 1))
	if _, ok := got["mag-|b|"]; ok {
		t.Error("缺 bz 时不应推导总场")
	}
	if _, ok := got["mag-bx"]; !ok {
		t.Error("已有的 bx 仍应正常展开")
	}
}

// 常见两种载荷形态都要兼容：扁平 JSON 与 {"data":{...}} 包装。
func TestExpandTelemetryDataWrapper(t *testing.T) {
	loadFixture(t)

	got := byCode(ExpandTelemetry("dev1", "magnetic", []byte(`{"data":{"bx":7,"missionId":"m2"}}`), 1))
	if v, ok := got["mag-bx"]; !ok || v.Value != 7.0 {
		t.Fatalf("data 包装未解开，mag-bx=%v", got["mag-bx"].Value)
	}
	if v := got["mission-id"].Value; v != "m2" {
		t.Errorf("data 包装内字符串点位错误: %v", v)
	}
}

// 质量码归一：大小写/空白必须抹平，否则 Java 侧按枚举匹配会落库成未知值。
func TestExpandTelemetryQualityNormalization(t *testing.T) {
	loadFixture(t)

	cases := []struct{ payload, want string }{
		{`{"bx":1,"quality":"bad"}`, "BAD"},
		{`{"bx":1,"quality":"  Suspect "}`, "SUSPECT"},
		{`{"bx":1}`, "GOOD"},
		{`{"bx":1,"quality":"   "}`, "GOOD"},
	}
	for _, c := range cases {
		got := ExpandTelemetry("dev1", "magnetic", []byte(c.payload), 1)
		if len(got) == 0 {
			t.Fatalf("载荷 %s 未展开出任何点位", c.payload)
		}
		if got[0].Quality != c.want {
			t.Errorf("payload=%s quality=%q, want %q", c.payload, got[0].Quality, c.want)
		}
	}
}

// 点位文件里没有的 mqttType 直接返回 nil，不能 panic 也不能凭空造点。
func TestExpandTelemetryUnknownType(t *testing.T) {
	loadFixture(t)

	if got := ExpandTelemetry("dev1", "unknown-type", []byte(`{"a":1}`), 1); got != nil {
		t.Errorf("未知类型应返回 nil，实际 %+v", got)
	}
}

// 非法 JSON / 空载荷返回 nil。
func TestExpandTelemetryInvalidPayload(t *testing.T) {
	loadFixture(t)

	for _, p := range [][]byte{nil, {}, []byte(`not-json`), []byte(`[1,2,3]`)} {
		if got := ExpandTelemetry("dev1", "magnetic", p, 1); got != nil {
			t.Errorf("载荷 %q 应返回 nil，实际 %d 条", string(p), len(got))
		}
	}
}

// 缺失字段（null）应跳过，不能写入 0 值——0 会被当成真实磁场数据处理。
func TestExpandTelemetrySkipsMissingPoints(t *testing.T) {
	loadFixture(t)

	got := byCode(ExpandTelemetry("dev1", "magnetic", []byte(`{"bx":null,"by":2}`), 1))
	if _, ok := got["mag-bx"]; ok {
		t.Error("null 值的点位不应展开（会被误读为 0 nT）")
	}
	if _, ok := got["mag-by"]; !ok {
		t.Error("by 应正常展开")
	}
}

// ts<=0 时用接收时间兜底，否则会写出一条 1970 年的数据。
func TestExpandTelemetryTimestampFallback(t *testing.T) {
	loadFixture(t)

	before := time.Now().UnixMilli()
	got := ExpandTelemetry("dev1", "magnetic", []byte(`{"bx":1}`), 0)
	after := time.Now().UnixMilli()

	if len(got) == 0 {
		t.Fatal("未展开出点位")
	}
	if ts := got[0].Timestamp; ts < before || ts > after {
		t.Errorf("时间戳兜底失败: %d 不在 [%d,%d]", ts, before, after)
	}
}

// 点表隔离性：多类型共存时互不串点（gnss 不应出现磁场点位）。
func TestExpandTelemetryTypeIsolation(t *testing.T) {
	loadFixture(t)

	got := ExpandTelemetry("dev1", "gnss", []byte(`{"bx":1,"lat":31.2,"fix":1}`), 1)
	m := byCode(got)
	if _, ok := m["mag-bx"]; ok {
		t.Error("gnss 类型不应展开出磁场点位")
	}
	if len(m) != 2 {
		t.Errorf("gnss 应展开 2 个点位，实际 %d: %v", len(m), keys(m))
	}
}

func keys(m map[string]model.DeviceMessage) []string {
	out := make([]string, 0, len(m))
	for k := range m {
		out = append(out, k)
	}
	return out
}
