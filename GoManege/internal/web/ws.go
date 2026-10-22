package web

import (
	"net/http"
	"time"

	"github.com/gorilla/websocket"

	"gomanege/internal/mqttwatch"
)

// wsStream 遥测实时推送：先发快照，再持续推送新消息 / 连接状态。
func (s *Server) wsStream(w http.ResponseWriter, r *http.Request) {
	conn, err := s.upg.Upgrade(w, r, nil)
	if err != nil {
		return
	}
	defer conn.Close()

	ch, unsubscribe := mqttwatch.Default.Subscribe()
	defer unsubscribe()

	_ = conn.WriteJSON(map[string]any{
		"type":    "init",
		"stats":   mqttwatch.Default.Stats(),
		"devices": mqttwatch.Default.Devices(),
		"history": mqttwatch.Default.History(50, ""),
	})

	done := make(chan struct{})
	go func() {
		defer close(done)
		for {
			if _, _, err := conn.ReadMessage(); err != nil {
				return
			}
		}
	}()

	for {
		select {
		case p, ok := <-ch:
			if !ok {
				return
			}
			_ = conn.SetWriteDeadline(time.Now().Add(5 * time.Second))
			if err := conn.WriteMessage(websocket.TextMessage, p); err != nil {
				return
			}
		case <-done:
			return
		case <-time.After(20 * time.Second):
			_ = conn.SetWriteDeadline(time.Now().Add(5 * time.Second))
			if err := conn.WriteMessage(websocket.PingMessage, nil); err != nil {
				return
			}
		}
	}
}