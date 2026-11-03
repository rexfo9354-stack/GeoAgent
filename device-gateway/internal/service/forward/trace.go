package forward

import (
	"context"
	"crypto/rand"
	"encoding/hex"
	"strings"
)

// traceCtxKey 是 gateway 内部传递 W3C trace-id 的 context key。
type traceCtxKey struct{}

// TraceIDFromContext 取出 context 中携带的 trace-id（32 位小写 hex），没有则返回空串。
func TraceIDFromContext(ctx context.Context) string {
	if ctx == nil {
		return ""
	}
	if v, ok := ctx.Value(traceCtxKey{}).(string); ok {
		return v
	}
	return ""
}

// WithTraceID 把 trace-id 放进 context，供后续日志与出站请求复用。
func WithTraceID(ctx context.Context, traceID string) context.Context {
	if ctx == nil {
		ctx = context.Background()
	}
	traceID = normalizeTraceID(traceID)
	if traceID == "" {
		return ctx
	}
	return context.WithValue(ctx, traceCtxKey{}, traceID)
}

// TraceIDFromTraceparent 从 W3C traceparent 头（00-<trace-id>-<span-id>-<flags>）解析 trace-id。
func TraceIDFromTraceparent(v string) string {
	parts := strings.Split(strings.TrimSpace(v), "-")
	if len(parts) != 4 {
		return ""
	}
	return normalizeTraceID(parts[1])
}

// traceparentOf 返回可下发的 traceparent 头与对应 trace-id。
// ctx 已有 trace-id 时复用（同一设备消息的整条链路共用），否则新建一个根 trace-id。
func traceparentOf(ctx context.Context) (header string, traceID string) {
	traceID = TraceIDFromContext(ctx)
	if traceID == "" {
		traceID = newTraceID()
	}
	// span-id 每次出站新建；flags=01 表示采样
	return "00-" + traceID + "-" + randomHex(8) + "-01", traceID
}

func newTraceID() string { return randomHex(16) }

func randomHex(n int) string {
	b := make([]byte, n)
	if _, err := rand.Read(b); err != nil {
		return strings.Repeat("0", n*2)
	}
	return hex.EncodeToString(b)
}

// normalizeTraceID 只接受 32 位 hex，且不允许全 0（W3C 非法值）。
func normalizeTraceID(v string) string {
	v = strings.ToLower(strings.TrimSpace(v))
	if len(v) != 32 {
		return ""
	}
	if strings.Trim(v, "0") == "" {
		return ""
	}
	for _, c := range v {
		if (c < '0' || c > '9') && (c < 'a' || c > 'f') {
			return ""
		}
	}
	return v
}
