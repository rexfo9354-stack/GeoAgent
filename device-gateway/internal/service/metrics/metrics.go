// Package metrics 暴露 device-gateway 标准化 Prometheus 指标(promhttp,默认 :9100 /metrics)。
//
// 计数源(零侵入):
//   - hub/cache/forward 包级原子计数 → GaugeFunc 惰性读取(无事件接线)
//   - MQTT 上行收包 → 在服务层 onMessage/onConnect/onLost 处调用本包 Inc/Set
//
// 另:go_*/process_* 由 client_golang 默认收集器提供(过程指标)。gRPC 服务可用性
// 读 grpcserver.IsServing()(gRPC 仍在 :9090,与 :9100 分口)。
package metrics

import (
	"context"
	"fmt"
	"net"
	"net/http"

	"github.com/gogf/gf/v2/frame/g"
	"github.com/prometheus/client_golang/prometheus"
	"github.com/prometheus/client_golang/prometheus/promhttp"

	"device-gateway/internal/service/cache"
	"device-gateway/internal/service/forward"
	"device-gateway/internal/service/telemetry"
)

var (
	mqttReceived = prometheus.NewCounterVec(
		prometheus.CounterOpts{
			Name: "gw_mqtt_messages_received_total",
			Help: "MQTT 上行消息计数(按上报类型)",
		}, []string{"type"},
	)
	mqttConnected = prometheus.NewGauge(prometheus.GaugeOpts{
		Name: "gw_mqtt_connected",
		Help: "MQTT 客户端连接状态(1=连接中,0=断开/重连中)",
	})
	grpcServing = prometheus.NewGauge(prometheus.GaugeOpts{
		Name: "gw_grpc_serving",
		Help: "gRPC 服务端 :9090 是否在服务(1=是)",
	})
)

func init() {
	// GaugeFunc 惰性读:hub/cache/forward 包级计数直接映射,无事件接线成本。
	prometheus.MustRegister(mqttReceived, mqttConnected, grpcServing,
		prometheus.NewGaugeFunc(
			prometheus.GaugeOpts{
				Name: "gw_platform_ingest_sent_total",
				Help: "已成功转发至 Java ingest 的遥测点数(累计)",
			},
			func() float64 { return statOf("sent") },
		),
		prometheus.NewGaugeFunc(
			prometheus.GaugeOpts{
				Name: "gw_platform_ingest_failed_total",
				Help: "转发至 Java ingest 失败次数(累计)",
			},
			func() float64 { return statOf("failed") },
		),
		prometheus.NewGaugeFunc(
			prometheus.GaugeOpts{
				Name: "gw_cache_writes_total",
				Help: "最新值缓存写入次数(累计)",
			},
			func() float64 { return float64(cache.Global.WriteCount()) },
		),
		prometheus.NewGaugeFunc(
			prometheus.GaugeOpts{
				Name: "gw_ws_subscribers",
				Help: "当前 WebSocket 遥测订阅者数量",
			},
			func() float64 { return float64(telemetry.Global.SubscriberCount()) },
		),
		prometheus.NewGaugeFunc(
			prometheus.GaugeOpts{
				Name: "gw_online_devices",
				Help: "当前在线设备数量(心跳维护)",
			},
			func() float64 { return float64(telemetry.Global.OnlineCount()) },
		),
	)
}

// statOf 从 forward.Stats() 取 int64 计数(类型兜底转 float)。
func statOf(k string) float64 {
	switch t := forward.Stats()[k].(type) {
	case int64:
		return float64(t)
	case int:
		return float64(t)
	case float64:
		return t
	default:
		return 0
	}
}

// IncMQTTReceived 记录一条 MQTT 上行(按类型)。
func IncMQTTReceived(msgType string) { mqttReceived.WithLabelValues(msgType).Inc() }

// SetMQTTConnected 更新 MQTT 连接状态 gauge。
func SetMQTTConnected(ok bool) {
	if ok {
		mqttConnected.Set(1)
	} else {
		mqttConnected.Set(0)
	}
}

// SetGRPCServing 更新 gRPC 服务状态 gauge(Start/Serve 生命周期回调)。
func SetGRPCServing(ok bool) {
	if ok {
		grpcServing.Set(1)
	} else {
		grpcServing.Set(0)
	}
}

// Start 启动 Prometheus 抓取 HTTP(metrics.address,默认 :9100)。
// 独立于 :8000 业务端口与 :9090 gRPC,标准 /metrics 供 mag-prometheus 抓取。
func Start(ctx context.Context) error {
	addr := g.Cfg().MustGet(ctx, "metrics.address").String()
	if addr == "" {
		addr = ":9100"
	}
	mux := http.NewServeMux()
	mux.Handle("/metrics", promhttp.Handler())
	lis, err := net.Listen("tcp", addr)
	if err != nil {
		return fmt.Errorf("metrics listen %s: %w", addr, err)
	}
	go func() {
		g.Log().Infof(ctx, "promhttp /metrics listening on %s", addr)
		srv := &http.Server{Handler: mux}
		if err := srv.Serve(lis); err != nil && err != http.ErrServerClosed {
			g.Log().Errorf(ctx, "metrics serve error: %+v", err)
		}
	}()
	return nil
}
