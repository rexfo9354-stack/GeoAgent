package mqtt

import (
	"context"
	"crypto/tls"
	"crypto/x509"
	"errors"
	"os"
	"strings"
	"time"

	"github.com/eclipse/paho.mqtt.golang"
	"github.com/gogf/gf/v2/encoding/gjson"
	"github.com/gogf/gf/v2/frame/g"
	"github.com/gogf/gf/v2/os/gctx"

	"device-gateway/internal/consts"
	"device-gateway/internal/model"
	"device-gateway/internal/gwconfig"
	svcmetrics "device-gateway/internal/service/metrics"
	"device-gateway/internal/service/cache"
	"device-gateway/internal/service/forward"
	"device-gateway/internal/service/normalize"
	"device-gateway/internal/service/telemetry"
	"device-gateway/internal/service/upload"
)

type Service struct {
	client mqtt.Client
}

var (
	shared           *Service
	started          bool
	configuredBroker string
	configuredCID    string
)

// IsConnected 返回当前 MQTT 客户端是否已连接 Broker。
func IsConnected() bool {
	return shared != nil && shared.client != nil && shared.client.IsConnected()
}

// Broker 返回配置的 broker 地址。
func Broker() string { return configuredBroker }

// ClientID 返回配置的 clientId。
func ClientID() string { return configuredCID }

// Start 启动 MQTT 接入服务（连接失败时由 paho 自动重连，不阻塞进程）
func Start(ctx context.Context) error {
	cfg := g.Cfg().MustGet(ctx, "mqtt").Map()
	_ = cfg
	broker := g.Cfg().MustGet(ctx, "mqtt.broker").String()
	if broker == "" {
		broker = "tcp://127.0.0.1:18831"
	}
	clientID := g.Cfg().MustGet(ctx, "mqtt.clientId").String()
	if clientID == "" {
		clientID = "device-gateway"
	}
	username := g.Cfg().MustGet(ctx, "mqtt.username").String()
	password := g.Cfg().MustGet(ctx, "mqtt.password").String()
	// 环境变量优先（MAG_MQTT_USERNAME/MAG_MQTT_PASSWORD）：
	// 镜像内 config 只留默认值，真实凭据由 compose env 注入，避免字面量入库。
	if v := os.Getenv("MAG_MQTT_USERNAME"); v != "" {
		username = v
	}
	if v := os.Getenv("MAG_MQTT_PASSWORD"); v != "" {
		password = v
	}
	_ = cfg

	svc := &Service{}
	opts := mqtt.NewClientOptions()
	opts.AddBroker(broker)
	opts.SetClientID(clientID)
	opts.SetUsername(username)
	opts.SetPassword(password)
	applyMqttTLS(ctx, opts)
	// 持久会话(CleanSession=false):网关离线期间 broker 为其排队 QoS1 上行,
	// 会话与消息队列由 broker persistence(mosquitto.conf + mqtt-data 卷)跨重启保真。
	opts.SetCleanSession(false)
	opts.SetAutoReconnect(true)
	opts.SetConnectRetry(true)
	opts.SetConnectRetryInterval(5 * time.Second)
	opts.SetMaxReconnectInterval(30 * time.Second)
	opts.SetOnConnectHandler(svc.onConnect)
	opts.SetConnectionLostHandler(svc.onLost)
	opts.SetDefaultPublishHandler(svc.onMessage)

	client := mqtt.NewClient(opts)
	svc.client = client
	shared = svc
	configuredBroker = broker
	configuredCID = clientID

	// 非阻塞连接：paho 在后台自动重连，成功后再触发 onConnect 订阅。
	// 不调用 tok.Wait()，避免 broker 未就绪时阻塞服务启动。
	tok := client.Connect()
	_ = tok
	started = true
	return nil
}

// Publish 向 MQTT Broker 发布消息（QoS1，供 HTTP/下行通道调用）
func Publish(ctx context.Context, topic string, payload []byte) error {
	if shared == nil || shared.client == nil || !shared.client.IsConnected() {
		return errors.New("mqtt client not connected")
	}
	tok := shared.client.Publish(topic, 1, false, payload)
	if !tok.WaitTimeout(3 * time.Second) {
		return errors.New("mqtt publish timeout")
	}
	if tok.Error() != nil {
		return tok.Error()
	}
	g.Log().Infof(ctx, "mqtt published topic=%s size=%d", topic, len(payload))
	return nil
}

// Shutdown 优雅关闭
func Shutdown(ctx context.Context) {
	if shared != nil && shared.client != nil && shared.client.IsConnected() {
		shared.client.Disconnect(1000)
		g.Log().Infof(ctx, "mqtt client disconnected")
	}
}

// onConnect 连接成功后订阅主题
func (s *Service) onConnect(client mqtt.Client) {
	ctx := gctx.GetInitCtx()
	topics := make(map[string]byte)
	for _, t := range consts.SubscribeTopics {
		topics[t] = 1
	}
	if tok := client.SubscribeMultiple(topics, nil); tok.Wait() && tok.Error() != nil {
		g.Log().Errorf(ctx, "mqtt subscribe failed: %+v", tok.Error())
		return
	}
	g.Log().Infof(ctx, "mqtt connected, subscribed %d topics", len(topics))
	svcmetrics.SetMQTTConnected(true)
}

func (s *Service) onLost(client mqtt.Client, err error) {
	g.Log().Warningf(gctx.GetInitCtx(), "mqtt connection lost: %+v", err)
	svcmetrics.SetMQTTConnected(false)
}

// onMessage 解析上行消息并分发
func (s *Service) onMessage(client mqtt.Client, msg mqtt.Message) {
	ctx := gctx.GetInitCtx()
	topic := msg.Topic()
	parts := strings.Split(topic, "/")
	if len(parts) < 3 {
		return
	}
	deviceID := parts[2]
	msgType := strings.Join(parts[3:], "/")
	svcmetrics.IncMQTTReceived(msgType)

	switch msgType {
	case consts.MQTTTopicHeartbeat:
		s.handleHeartbeat(ctx, deviceID, msg.Payload())
	case consts.MQTTTopicTelemetry, consts.MQTTTopicMagnetic, consts.MQTTTopicGnss:
		s.handleTelemetry(ctx, deviceID, msgType, msg.Payload())
	case consts.MQTTTopicMissionUp:
		s.handleMissionUp(ctx, deviceID, msg.Payload())
	case consts.MQTTTopicFileUpload:
		s.handleFileUpload(ctx, deviceID, msg.Payload())
	case consts.MQTTTopicFileProgress:
		s.handleFileProgress(ctx, deviceID, msg.Payload())
	default:
		g.Log().Infof(ctx, "mqtt unhandled topic %s", topic)
	}
}

func (s *Service) handleHeartbeat(ctx context.Context, deviceID string, payload []byte) {
	st := &model.DeviceStatus{
		DeviceID:  deviceID,
		Online:    true,
		LastSeen:  time.Now().UnixMilli(),
	}
	if len(payload) > 0 {
		if err := gjson.Unmarshal(payload, st); err != nil {
			g.Log().Warningf(ctx, "heartbeat parse error device=%s: %+v", deviceID, err)
		}
	}
	telemetry.Global.UpdateStatus(st)
	g.Log().Infof(ctx, "heartbeat device=%s online", deviceID)
}

func (s *Service) handleTelemetry(ctx context.Context, deviceID, dataType string, payload []byte) {
	ts := deviceSampleTs(ctx, deviceID, payload)
	msg := &model.TelemetryMessage{
		DeviceID:  deviceID,
		DataType:  dataType,
		Data:      payload,
		Timestamp: ts,
	}
	telemetry.Global.PublishLegacy(ctx, msg)

	points := normalize.ExpandTelemetry(deviceID, dataType, payload, ts)
	if len(points) > 0 {
		cache.Global.Put(points)
		telemetry.Global.PublishPoints(ctx, points)
		forward.PublishAsync(ctx, deviceID, points)
	}
	g.Log().Infof(ctx, "telemetry device=%s type=%s points=%d raw=%d bytes", deviceID, dataType, len(points), len(payload))
}

func (s *Service) handleMissionUp(ctx context.Context, deviceID string, payload []byte) {
	g.Log().Infof(ctx, "mission reply device=%s payload=%s", deviceID, string(payload))
	url := g.Cfg().MustGet(ctx, "platform.missionReplyUrl").String()
	if url == "" {
		url = "http://127.0.0.1:8083/mag/stream/mission/reply"
	}
	key := gwconfig.IngestKey(g.Cfg().MustGet(ctx, "platform.gatewayKey").String())
	body := payload
	if len(body) == 0 {
		body = []byte(`{"deviceId":"` + deviceID + `","missionId":"","status":0}`)
	}
	forward.PostJSON(ctx, url, key, body)
}

func (s *Service) handleFileUpload(ctx context.Context, deviceID string, payload []byte) {
	upload.HandleChunk(ctx, deviceID, payload)
}

func (s *Service) handleFileProgress(ctx context.Context, deviceID string, payload []byte) {
	upload.HandleChunk(ctx, deviceID, payload)
}

// deviceSampleTs 优先采用设备上报的采样时间 ts（毫秒 UTC）；缺失或不合理时回退到网关接收时间。
// 与接收时间偏差超过 5 分钟时告警，便于排查设备时钟或时间基准问题。
func deviceSampleTs(ctx context.Context, deviceID string, payload []byte) int64 {
	now := time.Now().UnixMilli()
	if j := gjson.New(payload); !j.IsNil() {
		if v := j.Get("ts").Int64(); v >= 1_000_000_000_000 {
			if skew := now - v; skew > 300_000 || skew < -300_000 {
				g.Log().Warningf(ctx, "device clock skew device=%s ts=%d recv=%d skewMs=%d", deviceID, v, now, now-v)
			}
			return v
		}
	}
	return now
}

func applyMqttTLS(ctx context.Context, opts *mqtt.ClientOptions) {
	if !g.Cfg().MustGet(ctx, "mqtt.tls.enabled").Bool() {
		return
	}
	tlsCfg := &tls.Config{
		MinVersion: tls.VersionTLS12,
	}
	if g.Cfg().MustGet(ctx, "mqtt.tls.insecureSkipVerify").Bool() {
		tlsCfg.InsecureSkipVerify = true
	}
	caFile := g.Cfg().MustGet(ctx, "mqtt.tls.caFile").String()
	if caFile != "" {
	 pool := x509.NewCertPool()
	 if b, err := os.ReadFile(caFile); err == nil {
		 pool.AppendCertsFromPEM(b)
		 tlsCfg.RootCAs = pool
	 }
	}
	certFile := g.Cfg().MustGet(ctx, "mqtt.tls.certFile").String()
	keyFile := g.Cfg().MustGet(ctx, "mqtt.tls.keyFile").String()
	if certFile != "" && keyFile != "" {
	 if cert, err := tls.LoadX509KeyPair(certFile, keyFile); err == nil {
		 tlsCfg.Certificates = []tls.Certificate{cert}
	 }
	}
	opts.SetTLSConfig(tlsCfg)
}