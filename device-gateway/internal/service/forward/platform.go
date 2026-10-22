package forward

import (
	"bytes"
	"context"
	"encoding/json"
	"net/http"
	"sync/atomic"
	"time"

	"github.com/gogf/gf/v2/frame/g"

	"device-gateway/internal/model"
	"device-gateway/internal/service/kafka"
)

type ingestBody struct {
	DeviceID string               `json:"deviceId"`
	Messages []model.DeviceMessage `json:"messages"`
}

var (
	enabled atomic.Bool
	url     string
	key     string
	client  = &http.Client{Timeout: 3 * time.Second}
	sent    atomic.Int64
	failed  atomic.Int64
)

// Configure 平台 ingest 地址与密钥
func Configure(ingestURL, gatewayKey string) {
	url = ingestURL
	key = gatewayKey
	enabled.Store(ingestURL != "")
}

// PublishAsync 非阻塞转发至 Java /mag/stream/ingest
func PublishAsync(ctx context.Context, deviceID string, messages []model.DeviceMessage) {
	if !enabled.Load() || len(messages) == 0 {
		return
	}
	body, err := json.Marshal(ingestBody{DeviceID: deviceID, Messages: messages})
	if err != nil {
		return
	}
	go func() {
		req, err := http.NewRequestWithContext(ctx, http.MethodPost, url, bytes.NewReader(body))
		if err != nil {
			failed.Add(1)
			return
		}
		req.Header.Set("Content-Type", "application/json")
		if key != "" {
			req.Header.Set("X-Mag-Gateway-Key", key)
		}
		resp, err := client.Do(req)
		if err != nil {
			failed.Add(1)
			g.Log().Warningf(ctx, "platform ingest failed: %+v", err)
			return
		}
		_ = resp.Body.Close()
		if resp.StatusCode >= 300 {
			failed.Add(1)
			return
		}
		sent.Add(int64(len(messages)))
	}()
	kafka.PublishAsync(ctx, deviceID, messages)
}

func Stats() map[string]any {
	return map[string]any{
		"enabled": enabled.Load(),
		"url":     url,
		"sent":    sent.Load(),
		"failed":  failed.Load(),
	}
}
