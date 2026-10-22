package kafka

import (
	"context"
	"encoding/json"
	"sync/atomic"

	"github.com/gogf/gf/v2/frame/g"
	"github.com/segmentio/kafka-go"

	"device-gateway/internal/model"
)

var (
	enabled atomic.Bool
	writer  *kafka.Writer
	topic   string
	sent    atomic.Int64
)

// Configure 启用 Kafka 生产（与 Java mag.stream.kafka-telemetry-topic 对齐）
func Configure(brokers []string, t string) {
	if len(brokers) == 0 || t == "" {
		enabled.Store(false)
		return
	}
	writer = &kafka.Writer{
		Addr:     kafka.TCP(brokers...),
		Topic:    t,
		Balancer: &kafka.LeastBytes{},
	}
	topic = t
	enabled.Store(true)
}

type envelope struct {
	DeviceID string                `json:"deviceId"`
	Messages []model.DeviceMessage `json:"messages"`
}

// PublishAsync 非阻塞写入 Kafka
func PublishAsync(ctx context.Context, deviceID string, messages []model.DeviceMessage) {
	if !enabled.Load() || writer == nil || len(messages) == 0 {
		return
	}
	body, err := json.Marshal(envelope{DeviceID: deviceID, Messages: messages})
	if err != nil {
		return
	}
	go func() {
		if err := writer.WriteMessages(ctx, kafka.Message{Value: body}); err != nil {
			g.Log().Warningf(ctx, "kafka publish failed: %+v", err)
			return
		}
		sent.Add(int64(len(messages)))
	}()
}

func Stats() map[string]any {
	return map[string]any{"enabled": enabled.Load(), "topic": topic, "sent": sent.Load()}
}
