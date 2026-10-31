// Package mqttwatch 实现 MQTT 旁路观察者：订阅设备上行主题，统计计数、维护设备列表与历史环形缓冲，并向 Web 客户端广播。
package mqttwatch

import (
	"encoding/json"
	"errors"
	"strings"
	"sync"
	"time"

	mqtt "github.com/eclipse/paho.mqtt.golang"

	"gomanege/internal/cfg"
)

// Msg 观察到的遥测消息。
type Msg struct {
	Topic     string          `json:"topic"`
	DeviceID  string          `json:"device_id"`
	MsgType   string          `json:"msg_type"`
	DataType  string          `json:"data_type"`
	Payload   json.RawMessage `json:"data"`
	Timestamp int64           `json:"timestamp"`
	At        int64           `json:"at"`
}

// DeviceInfo 设备活动信息。
type DeviceInfo struct {
	DeviceID    string `json:"device_id"`
	Count       int64  `json:"count"`
	LastMsgType string `json:"last_msg_type"`
	LastSeen    int64  `json:"last_seen"`
	Online      bool   `json:"online"`
}

// Watch MQTT 观察者。
type Watch struct {
	mu sync.RWMutex

	client mqtt.Client
	conn   bool
	connAt time.Time

	total     int64
	byType    map[string]int64
	byTopic   map[string]int64
	times     []int64 // 最近接收时间（用于速率统计）
	devices   map[string]*DeviceInfo
	history   []Msg

	subs   map[int64]chan []byte
	nextID int64
}

// Default 全局观察者单例。
var Default = New()

// New 创建观察者。
func New() *Watch {
	return &Watch{
		byType:  map[string]int64{},
		byTopic: map[string]int64{},
		devices: map[string]*DeviceInfo{},
		history: make([]Msg, 0, 64),
		subs:    map[int64]chan []byte{},
	}
}

// Start 建立观察者连接（非阻塞，paho 自动重连）。
func (w *Watch) Start() error {
	b := cfg.Global.Broker
	opts := mqtt.NewClientOptions()
	opts.AddBroker(b.URL)
	opts.SetClientID(b.ClientID)
	if b.Username != "" {
		opts.SetUsername(b.Username)
		opts.SetPassword(b.Password)
	}
	opts.SetCleanSession(true)
	opts.SetAutoReconnect(true)
	opts.SetConnectRetry(true)
	opts.SetConnectRetryInterval(5 * time.Second)
	opts.SetMaxReconnectInterval(30 * time.Second)
	opts.SetOnConnectHandler(func(_ mqtt.Client) {
		topic := b.SubscribeTopic
		if topic == "" {
			topic = "platform/device/#"
		}
		if tok := w.client.Subscribe(topic, 1, nil); tok.WaitTimeout(5*time.Second) && tok.Error() != nil {
			return
		}
		w.mu.Lock()
		w.conn = true
		w.connAt = time.Now()
		w.mu.Unlock()
		w.broadcastJSON(map[string]any{"type": "conn", "connected": true, "at": time.Now().UnixMilli()})
	})
	opts.SetConnectionLostHandler(func(_ mqtt.Client, err error) {
		w.mu.Lock()
		w.conn = false
		w.mu.Unlock()
		w.broadcastJSON(map[string]any{"type": "conn", "connected": false, "err": err.Error()})
	})
	opts.SetDefaultPublishHandler(w.onMessage)

	client := mqtt.NewClient(opts)
	w.client = client
	tok := client.Connect()
	_ = tok
	return nil
}

// ProxyClose 断开观察者连接。
func (w *Watch) Stop() {
	if w.client != nil && w.client.IsConnected() {
		w.client.Disconnect(250)
	}
}

// Reconnect 强制重连观察者。
func (w *Watch) Reconnect() error {
	w.Stop()
	return w.Start()
}

// Reset 清空全部统计与历史。
func (w *Watch) Reset() {
	w.mu.Lock()
	w.total = 0
	w.byType = map[string]int64{}
	w.byTopic = map[string]int64{}
	w.times = nil
	w.devices = map[string]*DeviceInfo{}
	w.history = make([]Msg, 0, 64)
	w.mu.Unlock()
}

// Publish 发布消息到 broker（QoS1）。
func (w *Watch) Publish(topic string, payload []byte) error {
	if w.client == nil || !w.client.IsConnected() {
		return errors.New("mqtt observer not connected")
	}
	tok := w.client.Publish(topic, 1, false, payload)
	if !tok.WaitTimeout(5 * time.Second) {
		return errors.New("publish timeout")
	}
	if tok.Error() != nil {
		return tok.Error()
	}
	return nil
}

func (w *Watch) onMessage(_ mqtt.Client, msg mqtt.Message) {
	topic := msg.Topic()
	parts := strings.Split(topic, "/")
	// deviceID 为空的主题（如 "platform/device/"）会以 "" 为键污染设备列表并虚增计数，
	// 层级够但段为空同样要丢弃。
	if len(parts) < 3 || parts[2] == "" {
		return
	}
	deviceID := parts[2]
	msgType := strings.Join(parts[3:], "/")

	w.mu.Lock()
	w.total++
	w.times = append(w.times, time.Now().UnixMilli())
	w.byType[msgType]++
	w.byTopic[topic]++
	d := w.devices[deviceID]
	if d == nil {
		d = &DeviceInfo{DeviceID: deviceID}
		w.devices[deviceID] = d
	}
	d.Count++
	d.LastMsgType = msgType
	d.LastSeen = time.Now().UnixMilli()
	d.Online = true
	rec := Msg{
		Topic:    topic,
		DeviceID: deviceID,
		MsgType:  msgType,
		DataType: msgType,
		Payload:  append(json.RawMessage{}, msg.Payload()...),
		At:       time.Now().UnixMilli(),
	}
	w.history = append(w.history, rec)
	if cap(w.history) > cfg.Global.Broker.HistorySize && len(w.history) > cfg.Global.Broker.HistorySize {
		keep := w.history[len(w.history)-cfg.Global.Broker.HistorySize:]
		w.history = append([]Msg(nil), keep...)
	}
	w.mu.Unlock()

	payload, _ := json.Marshal(map[string]any{
		"type": "msg",
		"msg":  rec,
	})
	w.broadcast(payload)
}

// Stats 返回观察者统计。
func (w *Watch) Stats() map[string]any {
	w.mu.RLock()
	defer w.mu.RUnlock()
	return map[string]any{
		"connected":  w.conn,
		"connectedAt": w.connAt.UnixMilli(),
		"msgTotal":   w.total,
		"byType":     copyMap(w.byType),
		"byTopic":    copyMap(w.byTopic),
		"deviceCount": len(w.devices),
		"historySize": len(w.history),
		"rateMin":    w.rateMinLocked(),
		"subscriberCount": len(w.subs),
	}
}

// Devices 返回设备活动列表（按最近更新倒序）。
func (w *Watch) Devices() []DeviceInfo {
	w.mu.RLock()
	defer w.mu.RUnlock()
	out := make([]DeviceInfo, 0, len(w.devices))
	now := time.Now().UnixMilli()
	for _, d := range w.devices {
		cp := *d
		cp.Online = now-cp.LastSeen <= 30_000
		out = append(out, cp)
	}
	// 倒序（最新在前）
	sortSlice(out)
	return out
}

// History 返回历史消息（可选类型过滤）。
func (w *Watch) History(n int, typeFilter string) []Msg {
	w.mu.RLock()
	defer w.mu.RUnlock()
	if n <= 0 || n > len(w.history) {
		n = len(w.history)
	}
	out := make([]Msg, 0, n)
	for i := len(w.history) - 1; i >= 0 && len(out) < n; i-- {
		m := w.history[i]
		if typeFilter != "" && typeFilter != "all" && m.MsgType != typeFilter {
			continue
		}
		out = append(out, m)
	}
	return out
}

func (w *Watch) rateMinLocked() float64 {
	if len(w.times) == 0 {
		return 0
	}
	cut := time.Now().Add(-60 * time.Second).UnixMilli()
	n := 0
	for i := len(w.times) - 1; i >= 0; i-- {
		if w.times[i] >= cut {
			n++
		} else {
			break
		}
	}
	return float64(n)
}

// Subscribe 注册广播客户端，返回 chan 与退订函数。
func (w *Watch) Subscribe() (<-chan []byte, func()) {
	w.mu.Lock()
	w.nextID++
	id := w.nextID
	ch := make(chan []byte, 256)
	w.subs[id] = ch
	w.mu.Unlock()
	return ch, func() {
		w.mu.Lock()
		if c, ok := w.subs[id]; ok {
			delete(w.subs, id)
			close(c)
		}
		w.mu.Unlock()
	}
}

func (w *Watch) broadcast(payload []byte) {
	w.mu.RLock()
	chans := make([]chan []byte, 0, len(w.subs))
	for _, c := range w.subs {
		chans = append(chans, c)
	}
	w.mu.RUnlock()
	for _, c := range chans {
		select {
		case c <- payload:
		default:
		}
	}
}

func (w *Watch) broadcastJSON(v any) {
	b, _ := json.Marshal(v)
	w.broadcast(b)
}

func copyMap(m map[string]int64) map[string]int64 {
	out := make(map[string]int64, len(m))
	for k, v := range m {
		out[k] = v
	}
	return out
}

func sortSlice(list []DeviceInfo) {
	for i := 1; i < len(list); i++ {
		for j := i; j > 0 && list[j-1].LastSeen < list[j].LastSeen; j-- {
			list[j-1], list[j] = list[j], list[j-1]
		}
	}
}