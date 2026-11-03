package forward

import (
	"bytes"
	"context"
	"net/http"
	"time"

	"github.com/gogf/gf/v2/frame/g"
)

var postClient = &http.Client{Timeout: 4 * time.Second}

// PostJSON 通用 JSON POST（ingest / transfer / mission reply）
// 出站请求统一注入 W3C traceparent，便于与 Java 侧 OTel 链路串起来（见 trace.go）。
func PostJSON(ctx context.Context, url, gatewayKey string, body []byte) {
	if url == "" || len(body) == 0 {
		return
	}
	go func() {
		req, err := http.NewRequestWithContext(ctx, http.MethodPost, url, bytes.NewReader(body))
		if err != nil {
			return
		}
		req.Header.Set("Content-Type", "application/json")
		if gatewayKey != "" {
			req.Header.Set("X-Mag-Gateway-Key", gatewayKey)
		}
		traceparent, traceID := traceparentOf(ctx)
		req.Header.Set("traceparent", traceparent)
		req.Header.Set("X-Mag-Trace-Id", traceID)
		resp, err := postClient.Do(req)
		if err != nil {
			g.Log().Warningf(ctx, "post %s failed: %+v traceId=%s", url, err, traceID)
			return
		}
		_ = resp.Body.Close()
		if resp.StatusCode >= http.StatusBadRequest {
			g.Log().Warningf(ctx, "post %s status=%d traceId=%s", url, resp.StatusCode, traceID)
		}
	}()
}
