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
		resp, err := postClient.Do(req)
		if err != nil {
			g.Log().Warningf(ctx, "post %s failed: %+v", url, err)
			return
		}
		_ = resp.Body.Close()
	}()
}
