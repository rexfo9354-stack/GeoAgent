package mqtt

import (
	"strconv"
	"testing"
	"time"

	"github.com/gogf/gf/v2/os/gctx"
)

// 设备上报的采样时间必须是毫秒（>=1e12）。秒级时间戳若被采信会写出一条
// 1970 年的数据，且时序查询全部错乱——所以阈值判断是硬约束。
func TestDeviceSampleTsAcceptsMilliseconds(t *testing.T) {
	now := time.Now().UnixMilli()
	payload := []byte(`{"ts":` + itoa(now) + `,"bx":1}`)

	if got := deviceSampleTs(gctx.GetInitCtx(), "dev1", payload); got != now {
		t.Errorf("deviceSampleTs()=%d, want %d（毫秒时间戳应原样采信）", got, now)
	}
}

func TestDeviceSampleTsRejectsSeconds(t *testing.T) {
	before := time.Now().UnixMilli()
	got := deviceSampleTs(gctx.GetInitCtx(), "dev1", []byte(`{"ts":1700000000}`))
	after := time.Now().UnixMilli()

	if got < before || got > after {
		t.Errorf("秒级时间戳不应被采信，期望回落当前时间，实际 %d", got)
	}
}

func TestDeviceSampleTsFallbacks(t *testing.T) {
	cases := []struct {
		name    string
		payload []byte
	}{
		{"无 ts 字段", []byte(`{"bx":1}`)},
		{"空载荷", nil},
		{"非法 JSON", []byte(`not-json`)},
		{"ts 非数值", []byte(`{"ts":"yesterday"}`)},
		{"ts 为 0", []byte(`{"ts":0}`)},
		{"ts 为负", []byte(`{"ts":-1}`)},
	}
	for _, c := range cases {
		before := time.Now().UnixMilli()
		got := deviceSampleTs(gctx.GetInitCtx(), "dev1", c.payload)
		after := time.Now().UnixMilli()
		if got < before || got > after {
			t.Errorf("%s: 应回落当前时间，实际 %d 不在 [%d,%d]", c.name, got, before, after)
		}
	}
}

// 设备时钟偏差超过 5 分钟只告警、不拒收：拒收会导致整段数据丢失，
// 而偏差仍需人工排查，所以时间戳照样采信。
func TestDeviceSampleTsKeepsSkewedTimestamp(t *testing.T) {
	skewed := time.Now().Add(-2 * time.Hour).UnixMilli()
	payload := []byte(`{"ts":` + itoa(skewed) + `}`)

	if got := deviceSampleTs(gctx.GetInitCtx(), "dev1", payload); got != skewed {
		t.Errorf("时钟偏差时应采信设备时间戳，实际 %d want %d", got, skewed)
	}
}

func itoa(v int64) string { return strconv.FormatInt(v, 10) }
