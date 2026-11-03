// Package web 提供面板 HTTP 服务：路由、JSON API、WebSocket 遥测流与静态资源。
package web

import (
	"encoding/base64"
	"encoding/json"
	"fmt"
	"io"
	"io/fs"
	"net/http"
	"os"
	"path/filepath"
	"runtime"
	"strconv"
	"strings"
	"time"

	"github.com/gorilla/websocket"

	"gomanege/internal/cfg"
	"gomanege/internal/cicdtrace"
	"gomanege/internal/deploy"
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
	mux.HandleFunc("GET /cicd", s.serveCicdPage)
	mux.HandleFunc("GET /cicd/{$}", s.serveCicdPage)
	mux.HandleFunc("GET /static/", s.serveStatic)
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
	mux.HandleFunc("GET /api/cicd", s.apiCICD)
	mux.HandleFunc("GET /api/cicd/overview", s.apiCICDOverview)
	mux.HandleFunc("GET /api/cicd/deploy-history", s.apiCICDDeployHistory)
	mux.HandleFunc("GET /api/deploy/plan", s.apiDeployPlan)
	mux.HandleFunc("GET /api/deploy/status", s.apiDeployStatus)
	mux.HandleFunc("POST /api/deploy/run", s.postDeployRun)
	mux.HandleFunc("POST /api/deploy/cancel", s.postDeployCancel)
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

// serveCicdPage 提供 CI/CD 监控独立页（static/cicd.html）。
func (s *Server) serveCicdPage(w http.ResponseWriter, _ *http.Request) {
	b, err := fs.ReadFile(s.static, "static/cicd.html")
	if err != nil {
		http.Error(w, "cicd page not found", http.StatusNotFound)
		return
	}
	w.Header().Set("Content-Type", "text/html; charset=utf-8")
	w.Header().Set("Cache-Control", "no-store, no-cache, must-revalidate")
	_, _ = w.Write(b)
}

// serveStatic 暴露 static/ 下的大体积三方库（echarts/mermaid），页面按 /static/<file> 引用。
func (s *Server) serveStatic(w http.ResponseWriter, r *http.Request) {
	name := strings.TrimPrefix(r.URL.Path, "/static/")
	// 仅允许单层文件名，禁止目录穿越与子目录
	if name == "" || strings.ContainsAny(name, `/\`) || strings.Contains(name, "..") {
		http.Error(w, "not found", http.StatusNotFound)
		return
	}
	sub, err := fs.Sub(s.static, "static")
	if err != nil {
		http.Error(w, "static fs error", http.StatusInternalServerError)
		return
	}
	w.Header().Set("Cache-Control", "no-store, no-cache, must-revalidate")
	http.ServeFileFS(w, r, sub, name)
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
		"ok":      true,
		"now":     time.Now().UnixMilli(),
		"panel":   panelInfo(),
		"gateway": monitor.GatewayStatus(),
		"broker": map[string]any{
			"ok":   monitor.ProbeTCP(cfg.Global.Probe.MQTT, 400),
			"addr": cfg.Global.Probe.MQTT,
		},
		"java": map[string]any{
			"ok":  monitor.ProbeHTTP(cfg.Global.Probe.Java, 600),
			"url": cfg.Global.Probe.Java,
		},
		"frontend": map[string]any{
			"ok":  monitor.ProbeHTTP(cfg.Global.Probe.Frontend, 600),
			"url": cfg.Global.Probe.Frontend,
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
		"ok":             true,
		"gomanege":       cfg.Global.Masked(),
		"device_gateway": gwCfg,
	})
}

func (s *Server) apiSystem(w http.ResponseWriter, _ *http.Request) {
	var ms runtime.MemStats
	runtime.ReadMemStats(&ms)
	writeJSON(w, http.StatusOK, map[string]any{
		"ok":    true,
		"panel": panelInfo(),
		"runtime": map[string]any{
			"goVersion":  runtime.Version(),
			"goos":       runtime.GOOS,
			"goarch":     runtime.GOARCH,
			"numCPU":     runtime.NumCPU(),
			"goroutines": runtime.NumGoroutine(),
			"memAllocMB": roundMB(float64(ms.Alloc)),
			"memSysMB":   roundMB(float64(ms.Sys)),
			"gcRuns":     ms.NumGC,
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
			"ok":   monitor.ProbeHTTP(cfg.Global.Probe.Java, 600),
			"url":  cfg.Global.Probe.Java,
			"pids": pids,
			"name": "mag-server (mag-server.jar)",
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
			"ok":           monitor.ProbeTCP(cfg.Global.Probe.MQTT, 400),
			"addr":         cfg.Global.Probe.MQTT,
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

// ------------------------------ CI/CD APIs ------------------------------

// apiCICDOverview 聚合 CI/CD 全链路监控数据（部署账本 + 可选 Gitea Actions + Docker 容器 + 配置）。
// 所有子源 fail-closed，任一项取不到数据都返回 available=false + reason，供前端优雅降级。
func (s *Server) apiCICDOverview(w http.ResponseWriter, _ *http.Request) {
	out := map[string]any{
		"ok": true,
		"config": map[string]any{
			"history": cfg.Global.Cicd.History,
			"gitea": map[string]any{
				"baseUrl":    cfg.Global.Cicd.Gitea.BaseURL,
				"owner":      cfg.Global.Cicd.Gitea.Owner,
				"repo":       cfg.Global.Cicd.Gitea.Repo,
				"configured": cfg.Global.Cicd.Gitea.BaseURL != "" && cfg.Global.Cicd.Gitea.Token != "" && cfg.Global.Cicd.Gitea.Owner != "" && cfg.Global.Cicd.Gitea.Repo != "",
			},
		},
	}

	// 1. deploy_history.jsonl
	history, histErr := readDeployHistory(cfg.Global.Cicd.History, 200)
	if histErr != nil {
		out["history"] = []any{}
		out["historyError"] = histErr.Error()
	} else {
		out["history"] = history
	}

	// 2. Gitea Actions (fail-closed：没 token / repo 不存在 → available=false)
	giteaCfg := out["config"].(map[string]any)["gitea"].(map[string]any)
	if giteaCfg["configured"].(bool) {
		runs, actionsErr := fetchGiteaActionsRuns(cfg.Global.Cicd.Gitea.BaseURL, cfg.Global.Cicd.Gitea.Token, cfg.Global.Cicd.Gitea.Owner, cfg.Global.Cicd.Gitea.Repo)
		if actionsErr != nil {
			out["actions"] = map[string]any{"available": false, "reason": actionsErr.Error()}
		} else {
			out["actions"] = map[string]any{"available": true, "runs": runs}
		}
		runners, runnersErr := fetchGiteaRunners(cfg.Global.Cicd.Gitea.BaseURL, cfg.Global.Cicd.Gitea.Token, cfg.Global.Cicd.Gitea.Owner, cfg.Global.Cicd.Gitea.Repo)
		if runnersErr != nil {
			out["runners"] = map[string]any{"available": false, "reason": runnersErr.Error()}
		} else {
			out["runners"] = map[string]any{"available": true, "list": runners}
		}
	} else {
		out["actions"] = map[string]any{"available": false, "reason": "not_configured"}
		out["runners"] = map[string]any{"available": false, "reason": "not_configured"}
	}

	if root, err := magRepoRoot(); err != nil {
		out["commitTrace"] = cicdtrace.Trace{Available: false, Reason: "找不到 mag-stack 仓库"}
	} else if tr, err := cicdtrace.ReadHead(root); err != nil {
		if tr.Reason == "" {
			tr.Reason = err.Error()
		}
		tr.Available = false
		out["commitTrace"] = tr
	} else {
		out["commitTrace"] = tr
	}

	writeJSON(w, http.StatusOK, out)
}

// magRepoRoot 由部署账本路径回推仓库根（.../script/docker/deploy_history.jsonl）。
func magRepoRoot() (string, error) {
	abs, err := resolvePath(cfg.Global.Cicd.History)
	if err != nil {
		return "", err
	}
	root := filepath.Dir(filepath.Dir(filepath.Dir(abs)))
	if _, err := os.Stat(filepath.Join(root, ".git")); err != nil {
		return "", err
	}
	return root, nil
}

// fetchGiteaActionsRuns 调用 Gitea Actions API 取最近 workflow runs。
func fetchGiteaActionsRuns(baseURL, token, owner, repo string) ([]map[string]any, error) {
	url := strings.TrimRight(baseURL, "/") + "/api/v1/repos/" + owner + "/" + repo + "/actions/tasks?limit=15"
	c := &http.Client{Timeout: 4 * time.Second}
	req, err := http.NewRequest(http.MethodGet, url, nil)
	if err != nil {
		return nil, err
	}
	if token != "" {
		req.Header.Set("Authorization", "token "+token)
	}
	resp, err := c.Do(req)
	if err != nil {
		return nil, err
	}
	defer resp.Body.Close()
	if resp.StatusCode != http.StatusOK {
		return nil, fmt.Errorf("HTTP %d", resp.StatusCode)
	}
	body, err := io.ReadAll(resp.Body)
	if err != nil {
		return nil, err
	}
	var raw map[string]any
	if err := json.Unmarshal(body, &raw); err != nil {
		return nil, err
	}
	var runs []map[string]any
	if rs, ok := raw["workflow_runs"]; ok {
		if arr, ok := rs.([]any); ok {
			for _, e := range arr {
				if m, ok := e.(map[string]any); ok {
					runs = append(runs, m)
				}
			}
		}
	}
	return runs, nil
}

// fetchGiteaRunners 调用 Gitea Actions API 取 repo 级 runners 状态。
func fetchGiteaRunners(baseURL, token, owner, repo string) ([]map[string]any, error) {
	url := strings.TrimRight(baseURL, "/") + "/api/v1/repos/" + owner + "/" + repo + "/actions/runners"
	c := &http.Client{Timeout: 4 * time.Second}
	req, err := http.NewRequest(http.MethodGet, url, nil)
	if err != nil {
		return nil, err
	}
	if token != "" {
		req.Header.Set("Authorization", "token "+token)
	}
	resp, err := c.Do(req)
	if err != nil {
		return nil, err
	}
	defer resp.Body.Close()
	if resp.StatusCode != http.StatusOK {
		return nil, fmt.Errorf("HTTP %d", resp.StatusCode)
	}
	body, err := io.ReadAll(resp.Body)
	if err != nil {
		return nil, err
	}
	var raw map[string]any
	if err := json.Unmarshal(body, &raw); err != nil {
		return nil, err
	}
	var runners []map[string]any
	if rs, ok := raw["runners"]; ok {
		if arr, ok := rs.([]any); ok {
			for _, e := range arr {
				if m, ok := e.(map[string]any); ok {
					runners = append(runners, m)
				}
			}
		}
	}
	return runners, nil
}

// apiCICD 返回 CI/CD 监控聚合数据（部署历史 + Gitea Actions 最近运行）。
// 保留旧路由别名；新前端改用 /api/cicd/overview。
func (s *Server) apiCICD(w http.ResponseWriter, r *http.Request) {
	s.apiCICDOverview(w, r)
}

// apiCICDDeployHistory 仅返回部署历史账本。
func (s *Server) apiCICDDeployHistory(w http.ResponseWriter, r *http.Request) {
	n, _ := strconv.Atoi(r.URL.Query().Get("n"))
	if n <= 0 || n > 500 {
		n = 50
	}
	history, err := readDeployHistory(cfg.Global.Cicd.History, n)
	if err != nil {
		writeJSON(w, http.StatusOK, map[string]any{"ok": true, "history": []any{}, "error": err.Error()})
		return
	}
	writeJSON(w, http.StatusOK, map[string]any{"ok": true, "history": history})
}

// readDeployHistory 读取 deploy_history.jsonl（一行一条 JSON），返回最近 n 条。
func readDeployHistory(path string, n int) ([]map[string]any, error) {
	if path == "" {
		return nil, nil
	}
	abs, err := resolvePath(path)
	if err != nil {
		return nil, err
	}
	raw, err := os.ReadFile(abs)
	if err != nil {
		return nil, err
	}
	lines := strings.Split(string(raw), "\n")
	// 反向取最近 n 条
	start := len(lines) - n
	if start < 0 {
		start = 0
	}
	out := make([]map[string]any, 0, n)
	for _, line := range lines[start:] {
		line = strings.TrimSpace(line)
		if line == "" {
			continue
		}
		var m map[string]any
		if err := json.Unmarshal([]byte(line), &m); err == nil {
			out = append(out, m)
		}
	}
	return out, nil
}

// resolvePath 优先按绝对路径，否则相对 cwd 解析；并尝试向上搜索。
func resolvePath(p string) (string, error) {
	if filepath.IsAbs(p) {
		return p, nil
	}
	if _, err := os.Stat(p); err == nil {
		return p, nil
	}
	// 向上搜索最多 3 层（GoManege/bin/ → GoManege/ → repo root）
	cur, _ := os.Getwd()
	for i := 0; i < 4; i++ {
		candidate := filepath.Join(cur, p)
		if _, err := os.Stat(candidate); err == nil {
			return candidate, nil
		}
		parent := filepath.Dir(cur)
		if parent == cur {
			break
		}
		cur = parent
	}
	return "", os.ErrNotExist
}

// ------------------------------ Deploy APIs ------------------------------

// apiDeployPlan 部署流水线定义（全平台）+ 当前执行状态 + 最近 run 列表。
func (s *Server) apiDeployPlan(w http.ResponseWriter, _ *http.Request) {
	platform := runtime.GOOS
	pipelines := make([]map[string]any, 0, 8)
	for _, p := range deploy.All() {
		stages := make([]map[string]any, 0, len(p.Stages))
		for _, st := range p.Stages {
			stages = append(stages, map[string]any{
				"id": st.ID, "name": st.Name, "note": st.Note,
				"cmd": strings.Join(st.Cmd, " "), "timeoutMin": st.TimeoutMin,
			})
		}
		pipelines = append(pipelines, map[string]any{
			"id": p.ID, "title": p.Title, "desc": p.Desc,
			"platform": p.Platform, "usable": p.Platform == platform,
			"stages": stages,
		})
	}
	var cur *deploy.RunView
	if c := deploy.Default.Current(); c != nil {
		snap := c.Snapshot()
		cur = &snap
	}
	writeJSON(w, http.StatusOK, map[string]any{
		"ok":        true,
		"platform":  platform,
		"pipelines": pipelines,
		"current":   cur,
		"recent":    deploy.Default.Recent(10),
	})
}

// apiDeployStatus 当前 run 状态 + 日志尾部（running 时前端 1-2s 轮询）。
func (s *Server) apiDeployStatus(w http.ResponseWriter, r *http.Request) {
	tail, _ := strconv.Atoi(r.URL.Query().Get("tail"))
	if tail <= 0 || tail > 2000 {
		tail = 200
	}
	var cur *deploy.RunView // 无 run 时序列化为 null
	if c := deploy.Default.Current(); c != nil {
		snap := c.Snapshot()
		logLines := c.LogTail(tail)
		cur = &snap
		writeJSON(w, http.StatusOK, map[string]any{
			"ok": true, "running": true, "run": cur, "log": logLines,
		})
		return
	}
	writeJSON(w, http.StatusOK, map[string]any{
		"ok": true, "running": false, "run": nil,
		"log":    []string{},
		"recent": deploy.Default.Recent(5),
	})
}

// postDeployRun 触发流水线：body {pipeline:"linux-front", stages?:["front-build"]}。
func (s *Server) postDeployRun(w http.ResponseWriter, r *http.Request) {
	var req struct {
		Pipeline string   `json:"pipeline"`
		Stages   []string `json:"stages"`
	}
	if err := json.NewDecoder(r.Body).Decode(&req); err != nil {
		writeErr(w, "body 解析失败")
		return
	}
	if strings.TrimSpace(req.Pipeline) == "" {
		writeErr(w, "pipeline 不能为空")
		return
	}
	run, err := deploy.Default.Start(req.Pipeline, req.Stages)
	if err != nil {
		writeErr(w, err.Error())
		return
	}
	writeJSON(w, http.StatusOK, map[string]any{"ok": true, "run": run})
}

// postDeployCancel 取消当前 run。
func (s *Server) postDeployCancel(w http.ResponseWriter, _ *http.Request) {
	if err := deploy.Default.Cancel(); err != nil {
		writeErr(w, err.Error())
		return
	}
	writeJSON(w, http.StatusOK, map[string]any{"ok": true})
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
		"name":      cfg.Global.Server.Name,
		"pid":       os.Getpid(),
		"uptimeSec": int64(time.Since(panelStart).Seconds()),
		"version":   "1.0.0",
	}
}
