// Package web 提供面板 HTTP 服务：路由、JSON API、WebSocket 遥测流与静态资源。
package web

import (
	"encoding/base64"
	"encoding/json"
	"io"
	"io/fs"
	"net/http"
	"os"
	"runtime"
	"strconv"
	"strings"
	"time"

	"github.com/gorilla/websocket"

	"gomanege/internal/cfg"
	"gomanege/internal/logx"
	"gomanege/internal/monitor"
	"gomanege/internal/mqttwatch"
)

var panelStart = time.Now()

type Server struct {
	static fs.FS
	upg    websocket.Upgrader
}

// New 创建面板 HTTP 服务。
func New(static fs.FS) *Server {
	return &Server{
		static: static,
		upg: websocket.Upgrader{
			CheckOrigin: func(*http.Request) bool { return true },
		},
	}
}

// Handler 组装全部路由。
func (s *Server) Handler() http.Handler {
	mux := http.NewServeMux()

	mux.HandleFunc("GET /{$}", s.serveIndex)
	mux.HandleFunc("GET /api/overview", s.apiOverview)
	mux.HandleFunc("GET /api/config", s.apiConfig)
	mux.HandleFunc("GET /api/system", s.apiSystem)
	mux.HandleFunc("GET /api/mqtt/stats", s.apiMQTTStats)
	mux.HandleFunc("GET /api/devices", s.apiDevices)
	mux.HandleFunc("GET /api/history", s.apiHistory)
	mux.HandleFunc("GET /api/events", s.apiEvents)
	mux.HandleFunc("GET /api/services", s.apiServices)
	mux.HandleFunc("GET /api/gateway/status", s.apiGatewayStatus)
	mux.HandleFunc("GET /api/gateway/log", s.apiGatewayLog)
	mux.HandleFunc("GET /api/go/status", s.apiGoStatus)
	mux.HandleFunc("GET /api/java/status", s.apiJavaStatus)
	mux.HandleFunc("GET /api/java/log", s.apiJavaLog)
	mux.HandleFunc("GET /api/vue/log", s.apiVueLog)
	mux.HandleFunc("GET /ws/stream", s.wsStream)

	mux.HandleFunc("POST /api/mqtt/publish", s.postMQTTPublish)
	mux.HandleFunc("POST /api/mqtt/reset", s.postMQTTReset)
	mux.HandleFunc("POST /api/mqtt/reconnect", s.postMQTTReconnect)
	mux.HandleFunc("POST /api/gateway/start", s.postGatewayStart)
	mux.HandleFunc("POST /api/gateway/stop", s.postGatewayStop)
	mux.HandleFunc("POST /api/gateway/restart", s.postGatewayRestart)
	mux.HandleFunc("POST /api/java/control", s.postJavaControl)
	mux.HandleFunc("POST /api/vue/control", s.postVueControl)
	mux.HandleFunc("POST /api/services/start", s.postServiceStart)
	mux.HandleFunc("POST /api/docker/control", s.postDockerControl)
	mux.HandleFunc("POST /api/panel/restart", s.postPanelRestart)

	return logMiddleware(mux)
}

func logMiddleware(next http.Handler) http.Handler {
	return http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		start := time.Now()
		next.ServeHTTP(w, r)
		if r.URL.Path != "/" && !strings.Contains(r.URL.Path, "/static") {
			logx.AddSource("debug", "http", r.Method+" "+r.URL.Path+" "+time.Since(start).String())
		}
	})
}

func (s *Server) serveIndex(w http.ResponseWriter, r *http.Request) {
	b, err := fs.ReadFile(s.static, "static/index.html")
	if err != nil {
		http.Error(w, "index not found", http.StatusInternalServerError)
		return
	}
	w.Header().Set("Content-Type", "text/html; charset=utf-8")
	w.Header().Set("Cache-Control", "no-store, no-cache, must-revalidate")
	_, _ = w.Write(b)
}

func writeJSON(w http.ResponseWriter, code int, v any) {
	w.Header().Set("Content-Type", "application/json; charset=utf-8")
	w.WriteHeader(code)
	_ = json.NewEncoder(w).Encode(v)
}

func writeErr(w http.ResponseWriter, msg string) {
	writeJSON(w, http.StatusOK, map[string]any{"ok": false, "error": msg})
}

// ------------------------------ GET APIs ------------------------------

func (s *Server) apiOverview(w http.ResponseWriter, _ *http.Request) {
	writeJSON(w, http.StatusOK, map[string]any{
		"ok":   true,
		"now":  time.Now().UnixMilli(),
		"panel": panelInfo(),
		"gateway": monitor.GatewayStatus(),
		"broker": map[string]any{
			"ok":   monitor.ProbeTCP(cfg.Global.Probe.MQTT, 400),
			"addr": cfg.Global.Probe.MQTT,
		},
		"java": map[string]any{
			"ok":   monitor.ProbeHTTP(cfg.Global.Probe.Java, 600),
			"url":  cfg.Global.Probe.Java,
		},
		"frontend": map[string]any{
			"ok":   monitor.ProbeHTTP(cfg.Global.Probe.Frontend, 600),
			"url":  cfg.Global.Probe.Frontend,
		},
		"docker": monitor.DockerStatusAll(),
		"mqtt":   mqttwatch.Default.Stats(),
	})
}

func (s *Server) apiConfig(w http.ResponseWriter, _ *http.Request) {
	gwCfg, err := cfg.ReadGatewayConfig(cfg.Global.Gateway.ConfigPath)
	if err != nil {
		gwCfg = map[string]any{"error": err.Error()}
	}
	writeJSON(w, http.StatusOK, map[string]any{
		"ok":              true,
		"gomanege":        cfg.Global.Masked(),
		"device_gateway":  gwCfg,
	})
}

func (s *Server) apiSystem(w http.ResponseWriter, _ *http.Request) {
	var ms runtime.MemStats
	runtime.ReadMemStats(&ms)
	writeJSON(w, http.StatusOK, map[string]any{
		"ok": true,
		"panel": panelInfo(),
		"runtime": map[string]any{
			"goVersion":    runtime.Version(),
			"goos":         runtime.GOOS,
			"goarch":       runtime.GOARCH,
			"numCPU":       runtime.NumCPU(),
			"goroutines":   runtime.NumGoroutine(),
			"memAllocMB":   roundMB(float64(ms.Alloc)),
			"memSysMB":     roundMB(float64(ms.Sys)),
			"gcRuns":       ms.NumGC,
		},
		"pid": os.Getpid(),
	})
}

func (s *Server) apiMQTTStats(w http.ResponseWriter, _ *http.Request) {
	writeJSON(w, http.StatusOK, map[string]any{"ok": true, "stats": mqttwatch.Default.Stats()})
}

func (s *Server) apiDevices(w http.ResponseWriter, _ *http.Request) {
	writeJSON(w, http.StatusOK, map[string]any{"ok": true, "devices": mqttwatch.Default.Devices()})
}

func (s *Server) apiHistory(w http.ResponseWriter, r *http.Request) {
	n, _ := strconv.Atoi(r.URL.Query().Get("n"))
	if n <= 0 || n > 200 {
		n = 80
	}
	t := r.URL.Query().Get("type")
	writeJSON(w, http.StatusOK, map[string]any{"ok": true, "history": mqttwatch.Default.History(n, t)})
}

func (s *Server) apiEvents(w http.ResponseWriter, r *http.Request) {
	n, _ := strconv.Atoi(r.URL.Query().Get("n"))
	if n <= 0 || n > 200 {
		n = 100
	}
	writeJSON(w, http.StatusOK, map[string]any{"ok": true, "events": logx.List(n)})
}

func (s *Server) apiGatewayStatus(w http.ResponseWriter, _ *http.Request) {
	writeJSON(w, http.StatusOK, map[string]any{"ok": true, "gateway": monitor.GatewayStatus()})
}

// apiGoStatus 消费 device-gateway 的 /api/gateway/health，聚合子服务状态 + 托管信息。
func (s *Server) apiGoStatus(w http.ResponseWriter, _ *http.Request) {
	type gwHealth struct {
		Ok        bool           `json:"ok"`
		Name      string         `json:"name"`
		UptimeSec int64          `json:"uptimeSec"`
		HTTP      map[string]any `json:"http"`
		GRPC      map[string]any `json:"grpc"`
		MQTT      map[string]any `json:"mqtt"`
		Hub       map[string]any `json:"hub"`
	}
	var h gwHealth
	resp, err := httpGetHealth("http://127.0.0.1:"+gatewayHTTPPort()+"/api/gateway/health", 800)
	if err != nil {
		writeJSON(w, http.StatusOK, map[string]any{
			"ok":      true,
			"healthy": false,
			"gateway": map[string]any{
				"name":   "device-gateway",
				"health": false,
				"err":    err.Error(),
			},
			"managed": monitor.GatewayStatus(),
		})
		return
	}
	if err := json.Unmarshal(resp, &h); err != nil || h.Name == "" {
		writeJSON(w, http.StatusOK, map[string]any{
			"ok":      true,
			"healthy": false,
			"gateway": map[string]any{"name": "device-gateway", "health": false, "err": "health 响应解析失败"},
			"managed": monitor.GatewayStatus(),
		})
		return
	}
	status := monitor.GatewayStatus()
	hubs := h.Hub
	if hubs == nil {
		hubs = map[string]any{}
	}
	writeJSON(w, http.StatusOK, map[string]any{
		"ok":      true,
		"healthy": h.Ok,
		"gateway": map[string]any{
			"name":      h.Name,
			"uptimeSec": h.UptimeSec,
			"http":      h.HTTP,
			"grpc":      h.GRPC,
			"mqtt":      h.MQTT,
			"hub":       hubs,
			"managed":   status,
		},
	})
}

// gatewayHTTPPort 返回网关 HTTP 探活端口（固定 8000，与 gateway.probePorts 首项一致）。
func gatewayHTTPPort() string {
	ports := cfg.Global.Gateway.ProbePorts
	if len(ports) == 0 {
		return "8000"
	}
	return strconv.Itoa(ports[0])
}

// httpGetHealth GET 拉取 JSON 并返回原文（ms 超时）。
func httpGetHealth(url string, ms int) ([]byte, error) {
	c := &http.Client{Timeout: time.Duration(ms) * time.Millisecond}
	r, err := c.Get(url)
	if err != nil {
		return nil, err
	}
	defer r.Body.Close()
	var buf strings.Builder
	_, _ = io.Copy(&buf, r.Body)
	return []byte(buf.String()), nil
}

func (s *Server) apiGatewayLog(w http.ResponseWriter, r *http.Request) {
	lines, _ := strconv.Atoi(r.URL.Query().Get("lines"))
	if lines <= 0 || lines > 4096 {
		lines = 400
	}
	content, err := logx.TailFile(cfg.Global.Gateway.Log, lines)
	if err != nil {
		writeJSON(w, http.StatusOK, map[string]any{"ok": true, "content": "", "error": err.Error()})
		return
	}
	writeJSON(w, http.StatusOK, map[string]any{"ok": true, "content": content, "path": cfg.Global.Gateway.Log})
}

// apiJavaStatus Java 平台(mag-server)运维聚合状态。
func (s *Server) apiJavaStatus(w http.ResponseWriter, _ *http.Request) {
	pids := monitor.FindPIDsByPorts([]int{8083})
	actStatus, actErr := probeHTTPStatus(
		cfg.Global.Probe.Java+"/actuator/health", 800,
		cfg.Global.Probe.ActuatorUser, cfg.Global.Probe.ActuatorPassword,
	)
	obsStats := mqttwatch.Default.Stats()
	writeJSON(w, http.StatusOK, map[string]any{
		"ok": true,
		"java": map[string]any{
			"ok":    monitor.ProbeHTTP(cfg.Global.Probe.Java, 600),
			"url":   cfg.Global.Probe.Java,
			"pids":  pids,
			"name":  "mag-server (mag-server.jar)",
		},
		"frontend": map[string]any{
			"ok":  monitor.ProbeHTTP(cfg.Global.Probe.Frontend, 600),
			"url": cfg.Global.Probe.Frontend,
		},
		"mysql": map[string]any{
			"ok":    monitor.ProbeTCP(cfg.Global.Probe.MySQL, 500),
			"addr":  cfg.Global.Probe.MySQL,
			"roles": "业务库 ry-vue",
		},
		"redis": map[string]any{
			"ok":   monitor.ProbeTCP(cfg.Global.Probe.Redis, 500),
			"addr": cfg.Global.Probe.Redis,
		},
		"mqtt": map[string]any{
			"ok":          monitor.ProbeTCP(cfg.Global.Probe.MQTT, 400),
			"addr":        cfg.Global.Probe.MQTT,
			"obsConnected": obsStats["connected"],
		},
		"actuator": map[string]any{
			"status":    actStatus,
			"reachable": actErr == nil,
			"err":       errString(actErr),
			"note":      actuatorNote(actStatus, cfg.Global.Probe.ActuatorUser),
		},
		"managed": map[string]any{
			"java": monitor.SvcStatus("java"),
			"vue":  monitor.SvcStatus("vue"),
		},
		"docker": monitor.DockerStatusAll(),
	})
}

// probeHTTPStatus 返回 HTTP 状态码；连不上返回 0 + err。
// user/password 非空时对 Actuator 发送 HTTP Basic（兼容需 Basic 的健康端点）。
func probeHTTPStatus(url string, ms int, user, password string) (int, error) {
	c := &http.Client{Timeout: time.Duration(ms) * time.Millisecond}
	req, err := http.NewRequest(http.MethodGet, url, nil)
	if err != nil {
		return 0, err
	}
	if user != "" && password != "" {
		req.Header.Set("Authorization", "Basic "+base64.StdEncoding.EncodeToString([]byte(user+":"+password)))
	}
	resp, err := c.Do(req)
	if err != nil {
		return 0, err
	}
	_ = resp.Body.Close()
	return resp.StatusCode, nil
}

func actuatorNote(status int, user string) string {
	switch status {
	case 200:
		return "Actuator 健康检查可读（HTTP Basic 鉴权通过）"
	case 401:
		if user == "" {
			return "Actuator 需 HTTP Basic；请在 GoManege config 配置 probe.actuatorUser / actuatorPassword"
		}
		return "HTTP 401：Basic 凭证错误，请核对 probe.actuatorUser/actuatorPassword"
	default:
		if status == 0 {
			return "Actuator 不可达（Java 未启动或端口不通）"
		}
		return "Actuator 返回 HTTP " + strconv.Itoa(status)
	}
}

// apiJavaLog 尾读 Java 日志（file=out|err）。
func (s *Server) apiJavaLog(w http.ResponseWriter, r *http.Request) {
	lines, _ := strconv.Atoi(r.URL.Query().Get("lines"))
	if lines <= 0 || lines > 4096 {
		lines = 400
	}
	which := r.URL.Query().Get("file")
	var path string
	switch which {
	case "err":
		path = cfg.Global.Java.LogErr
	default:
		path = cfg.Global.Java.LogOut
	}
	content, err := logx.TailFile(path, lines)
	if err != nil {
		writeJSON(w, http.StatusOK, map[string]any{"ok": true, "content": "", "error": err.Error(), "path": path})
		return
	}
	writeJSON(w, http.StatusOK, map[string]any{"ok": true, "content": content, "path": path})
}

// apiVueLog 尾读 Vue 日志。
func (s *Server) apiVueLog(w http.ResponseWriter, r *http.Request) {
	lines, _ := strconv.Atoi(r.URL.Query().Get("lines"))
	if lines <= 0 || lines > 4096 {
		lines = 400
	}
	content, err := logx.TailFile(cfg.Global.Vue.Log, lines)
	if err != nil {
		writeJSON(w, http.StatusOK, map[string]any{"ok": true, "content": "", "error": err.Error(), "path": cfg.Global.Vue.Log})
		return
	}
	writeJSON(w, http.StatusOK, map[string]any{"ok": true, "content": content, "path": cfg.Global.Vue.Log})
}

type publishReq struct {
	Topic   string `json:"topic"`
	Payload string `json:"payload"`
}

func (s *Server) postMQTTPublish(w http.ResponseWriter, r *http.Request) {
	var req publishReq
	if err := json.NewDecoder(r.Body).Decode(&req); err != nil {
		writeErr(w, "invalid body")
		return
	}
	if strings.TrimSpace(req.Topic) == "" || strings.TrimSpace(req.Payload) == "" {
		writeErr(w, "topic 与 payload 不能为空")
		return
	}
	if err := mqttwatch.Default.Publish(req.Topic, []byte(req.Payload)); err != nil {
		writeErr(w, "发布失败: "+err.Error())
		return
	}
	logx.AddSource("info", "mqtt", "已发布 -> "+req.Topic)
	writeJSON(w, http.StatusOK, map[string]any{"ok": true, "topic": req.Topic})
}

func (s *Server) postMQTTReset(w http.ResponseWriter, _ *http.Request) {
	mqttwatch.Default.Reset()
	logx.Add("info", "观察者统计已重置")
	writeJSON(w, http.StatusOK, map[string]any{"ok": true})
}

func (s *Server) postMQTTReconnect(w http.ResponseWriter, _ *http.Request) {
	if err := mqttwatch.Default.Reconnect(); err != nil {
		writeErr(w, err.Error())
		return
	}
	logx.Add("info", "观察者重连中…")
	writeJSON(w, http.StatusOK, map[string]any{"ok": true})
}

func (s *Server) postGatewayStart(w http.ResponseWriter, _ *http.Request) {
	if err := monitor.StartGateway(); err != nil {
		writeErr(w, err.Error())
		return
	}
	writeJSON(w, http.StatusOK, map[string]any{"ok": true, "action": "start"})
}

func (s *Server) postGatewayStop(w http.ResponseWriter, _ *http.Request) {
	killed, err := monitor.StopGateway()
	writeJSON(w, http.StatusOK, map[string]any{
		"ok":     err == nil,
		"action": "stop",
		"killed": killed,
		"error":  errString(err),
	})
}

func (s *Server) postGatewayRestart(w http.ResponseWriter, _ *http.Request) {
	err := monitor.RestartGateway()
	if err != nil {
		writeErr(w, err.Error())
		return
	}
	writeJSON(w, http.StatusOK, map[string]any{"ok": true, "action": "restart"})
}

func (s *Server) postJavaControl(w http.ResponseWriter, r *http.Request) {
	var req struct {
		Action string `json:"action"`
	}
	if err := json.NewDecoder(r.Body).Decode(&req); err != nil {
		writeErr(w, "body 解析失败")
		return
	}
	var err error
	switch req.Action {
	case "start":
		_, err = monitor.StartJava()
	case "stop":
		_, err = monitor.StopJava()
	case "restart":
		err = monitor.RestartJava()
	default:
		writeErr(w, "未知动作: "+req.Action)
		return
	}
	writeJSON(w, http.StatusOK, map[string]any{"ok": err == nil, "action": req.Action, "error": errString(err)})
}

func (s *Server) postVueControl(w http.ResponseWriter, r *http.Request) {
	var req struct {
		Action string `json:"action"`
	}
	if err := json.NewDecoder(r.Body).Decode(&req); err != nil {
		writeErr(w, "body 解析失败")
		return
	}
	var err error
	switch req.Action {
	case "start":
		_, err = monitor.StartVue()
	case "stop":
		_, err = monitor.StopVue()
	case "restart":
		err = monitor.RestartVue()
	default:
		writeErr(w, "未知动作: "+req.Action)
		return
	}
	writeJSON(w, http.StatusOK, map[string]any{"ok": err == nil, "action": req.Action, "error": errString(err)})
}

func (s *Server) apiServices(w http.ResponseWriter, _ *http.Request) {
	writeJSON(w, http.StatusOK, monitor.ServiceBoard())
}

func (s *Server) postServiceStart(w http.ResponseWriter, r *http.Request) {
	var req struct {
		Container string `json:"container"`
	}
	if err := json.NewDecoder(r.Body).Decode(&req); err != nil {
		writeErr(w, "body 解析失败")
		return
	}
	out, err := monitor.StartService(req.Container)
	writeJSON(w, http.StatusOK, map[string]any{
		"ok":        err == nil,
		"container": req.Container,
		"output":    out,
		"error":     errString(err),
	})
}

func (s *Server) postDockerControl(w http.ResponseWriter, r *http.Request) {
	var req struct {
		Action    string `json:"action"`
		Container string `json:"container"`
	}
	if err := json.NewDecoder(r.Body).Decode(&req); err != nil {
		writeErr(w, "body 解析失败")
		return
	}
	if req.Container == "" {
		writeErr(w, "container 不能为空")
		return
	}
	out, err := monitor.DockerAction(req.Action, req.Container)
	writeJSON(w, http.StatusOK, map[string]any{
		"ok":        err == nil,
		"action":    req.Action,
		"container": req.Container,
		"output":    out,
		"error":     errString(err),
	})
}

func (s *Server) postPanelRestart(w http.ResponseWriter, _ *http.Request) {
	if err := monitor.RestartPanel(); err != nil {
		writeErr(w, err.Error())
		return
	}
	writeJSON(w, http.StatusOK, map[string]any{"ok": true, "action": "panel-restart"})
}

// ------------------------------ helpers ------------------------------

func errString(err error) string {
	if err == nil {
		return ""
	}
	return err.Error()
}

func roundMB(b float64) float64 {
	r, _ := strconv.ParseFloat(strconv.FormatFloat(b/1024/1024, 'f', 1, 64), 64)
	return r
}

func panelInfo() map[string]any {
	return map[string]any{
		"name":     cfg.Global.Server.Name,
		"pid":      os.Getpid(),
		"uptimeSec": int64(time.Since(panelStart).Seconds()),
		"version":  "1.0.0",
	}
}