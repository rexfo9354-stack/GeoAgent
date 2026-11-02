// Package monitor 负责端口探活、device-gateway 进程启停与面板重启。
package monitor

import (
	"fmt"
	"net"
	"net/http"
	"os"
	"os/exec"
	"path/filepath"
	"runtime"
	"strconv"
	"strings"
	"sync"
	"time"

	"gomanege/internal/cfg"
	"gomanege/internal/logx"
)

// PortStatus 端口探活结果。
type PortStatus struct {
	Port    int    `json:"port"`
	Service string `json:"service"`
	Open    bool   `json:"open"`
}

var (
	mu          sync.Mutex
	gatewayProc *exec.Cmd // 面板托管的网关进程
	gatewayPid  int
	gatewayUp   time.Time
)

// ProbeTCP 尝试 TCP 连接，ms 超时（自动剥离 tcp:// 前缀）。
func ProbeTCP(addr string, ms int) bool {
	if ms <= 0 {
		ms = 300
	}
	addr = strings.TrimPrefix(addr, "tcp://")
	c, err := net.DialTimeout("tcp", addr, time.Duration(ms)*time.Millisecond)
	if err != nil {
		return false
	}
	_ = c.Close()
	return true
}

// ProbeHTTP GET 探活（判断 HTTP 服务是否返回响应）。
func ProbeHTTP(url string, ms int) bool {
	if ms <= 0 {
		ms = 500
	}
	c := &http.Client{Timeout: time.Duration(ms) * time.Millisecond}
	r, err := c.Get(url)
	if err != nil {
		return false
	}
	_ = r.Body.Close()
	return true
}

// ProbePorts 探测一组端口。
func ProbePorts(ports []int) []PortStatus {
	out := make([]PortStatus, 0, len(ports))
	for _, p := range ports {
		out = append(out, PortStatus{
			Port:    p,
			Service: serviceName(p),
			Open:    ProbeTCP(fmt.Sprintf("127.0.0.1:%d", p), 300),
		})
	}
	return out
}

func serviceName(p int) string {
	switch p {
	case 8000:
		return "gateway-http"
	case 9090:
		return "gateway-grpc"
	case 18831:
		return "mqtt-broker"
	case 8083:
		return "mag-server"
	case 8092:
		return "mag-front"
	case 8090:
		return "gomanege"
	case 8080:
		return "ruoyi-server(legacy)"
	case 81:
		return "mag-proxy(legacy)"
	default:
		return "port-" + strconv.Itoa(p)
	}
}

// FindPIDsByPorts 返回监听在指定端口的进程 PID 集合。
//
// 平台实现分在 pid_windows.go（netstat -ano）与 pid_unix.go（ss -ltnp → lsof）。
func FindPIDsByPorts(ports []int) []int {
	return findPIDsByPorts(ports)
}

// GatewayStatus 返回网关运行状态：端口探测 + 托管 PID。
func GatewayStatus() map[string]any {
	mu.Lock()
	pid := gatewayPid
	up := gatewayUp
	proc := gatewayProc
	mu.Unlock()
	alive := procRunning(proc)
	if !alive {
		pid = 0
	}
	ports := ProbePorts(cfg.Global.Gateway.ProbePorts)
	anyOpen := false
	for _, p := range ports {
		if p.Open {
			anyOpen = true
		}
	}
	uptime := int64(0)
	if alive && !up.IsZero() {
		uptime = int64(time.Since(up).Seconds())
	}
	return map[string]any{
		"ports":      ports,
		"listening":  anyOpen,
		"managed":    alive,
		"managedPid": pid,
		"uptimeSec":  uptime,
	}
}

// procRunning 判断进程是否仍在运行（基于 exec.Cmd.ProcessState，未 Wait 返回前为 nil）。
func procRunning(c *exec.Cmd) bool {
	return c != nil && c.Process != nil && c.ProcessState == nil
}

// StartGateway 启动 device-gateway（异步，输出重定向到日志文件）。
func StartGateway() error {
	mu.Lock()
	if procRunning(gatewayProc) {
		mu.Unlock()
		return fmt.Errorf("gateway already running (pid %d)", gatewayProc.Process.Pid)
	}
	gw := cfg.Global.Gateway
	goExe, err := resolveGo()
	if err != nil {
		mu.Unlock()
		return err
	}
	if _, err := os.Stat(filepath.Join(gw.Dir, "main.go")); err != nil {
		mu.Unlock()
		return fmt.Errorf("gateway dir 不含 main.go: %s", gw.Dir)
	}
	args := append([]string{}, gw.RunArgs...)
	if len(args) == 0 {
		args = []string{"run", "main.go"}
	}
	cmd := exec.Command(goExe, args...)
	cmd.Dir = gw.Dir
	// 独立进程组：`go run` 会派生真正的服务子进程，停止时需整组结束（Unix 生效）。
	attachProcGroup(cmd)
	// 清理继承环境里已失效的 GOROOT（例如旧工具链被删除后仍留在系统变量里，
	// 会让 go 直接报 "cannot find GOROOT directory"），改用 go 自身所在工具链。
	env := os.Environ()
	if root := goRootOf(goExe); root != "" {
		env = append(filterEnv(env, "GOROOT"), "GOROOT="+root)
	}
	// 便携工具链目录只存在于 Windows 侧（D:/UE_Temp/opencode）。Linux 的 go 来自系统安装，
	// 照搬这段会把 GOPATH 指到 /usr/gopath、GOTMPDIR 指到 /usr/gotmp（面板以 root 运行时
	// 真会在 /usr 下建目录），因此这条分支只在 Windows 生效。
	if runtime.GOOS == "windows" {
		// Ensure Go work dirs exist (portable toolchain under D:\UE_Temp\opencode).
		goRootHint := filepath.Clean(filepath.Join(filepath.Dir(goExe), "..")) // .../go/bin/go.exe -> .../go
		opencodeRoot := filepath.Clean(filepath.Join(goRootHint, ".."))         // .../opencode
		for _, d := range []string{
			filepath.Join(opencodeRoot, "gotmp"),
			filepath.Join(opencodeRoot, "gopath"),
			filepath.Join(opencodeRoot, "gomodcache"),
		} {
			_ = os.MkdirAll(d, 0o755)
		}
		env = append(env,
			"GOPATH="+pickDir(os.Getenv("GOPATH"), defaultGopath(opencodeRoot)),
			"GOMODCACHE="+pickDir(os.Getenv("GOMODCACHE"), defaultModCache(opencodeRoot)),
			"GOTMPDIR="+filepath.Join(opencodeRoot, "gotmp"),
			"TMP="+filepath.Join(opencodeRoot, "gotmp"),
			"TEMP="+filepath.Join(opencodeRoot, "gotmp"),
			"GOTOOLCHAIN=auto",
		)
	}
	cmd.Env = env
	// Fail fast if gateway HTTP/gRPC probe ports are already taken by foreign processes.
	for _, p := range gw.ProbePorts {
		if ProbeTCP(fmt.Sprintf("127.0.0.1:%d", p), 200) {
			mu.Unlock()
			return fmt.Errorf("端口 :%d 已被占用，无法启动 device-gateway（请先释放该端口或停止占用进程）", p)
		}
	}
	if gw.Log != "" {
		_ = os.MkdirAll(filepath.Dir(gw.Log), 0o755)
		if f, err := os.OpenFile(gw.Log, os.O_CREATE|os.O_APPEND|os.O_WRONLY, 0o644); err == nil {
			cmd.Stdout = f
			cmd.Stderr = f
		}
	}
	if err := cmd.Start(); err != nil {
		mu.Unlock()
		return err
	}
	gatewayProc = cmd
	gatewayPid = cmd.Process.Pid
	gatewayUp = time.Now()
	startedPid := cmd.Process.Pid
	go func() {
		_ = cmd.Wait()
		mu.Lock()
		if gatewayProc == cmd {
			gatewayProc = nil
			gatewayPid = 0
			gatewayUp = time.Time{}
		}
		mu.Unlock()
		logx.Add("warn", "device-gateway 进程已退出")
	}()
	mu.Unlock()
	logx.AddSource("info", "gateway", fmt.Sprintf("device-gateway 已启动 pid=%d (%s %s)", startedPid, filepath.Base(goExe), strings.Join(args, " ")))
	return nil
}

// StopGateway 停止网关：优先杀托管进程树，其次杀监听探活端口的进程。
func StopGateway() ([]int, error) {
	killed := []int{}
	var firstErr error

	mu.Lock()
	proc := gatewayProc
	pid := gatewayPid
	if proc != nil && proc.Process != nil {
		gatewayProc = nil
		gatewayPid = 0
		gatewayUp = time.Time{}
		mu.Unlock()
		if err := killProcGroup(proc); err == nil {
			killed = append(killed, pid)
		}
		// 等 StartGateway 里的 cmd.Wait 协程收尾：这里只轮询状态，
		// 不再对同一个 exec.Cmd 二次 Wait（与协程里的 Wait 竞争会报 wait already called）。
		deadline := time.Now().Add(5 * time.Second)
		for procRunning(proc) && time.Now().Before(deadline) {
			time.Sleep(100 * time.Millisecond)
		}
		if procRunning(proc) {
			_ = forceKillProcGroup(proc)
		}
		logx.AddSource("info", "gateway", fmt.Sprintf("device-gateway 托管进程已停止 pid=%d", pid))
		// `go run` 是父进程，真正的网关二进制是它派生的子进程；父进程被杀后子进程
		// 仍会占着 8000/9090，导致「停不掉 / 再启动报端口占用」→ 按端口兜底清理。
		for _, p := range FindPIDsByPorts(cfg.Global.Gateway.ProbePorts) {
			if p == pid {
				continue
			}
			if killPID(p) == nil {
				killed = append(killed, p)
				logx.AddSource("info", "gateway", fmt.Sprintf("已结束残留网关子进程 pid=%d", p))
			}
		}
	} else {
		mu.Unlock()
		pids := FindPIDsByPorts(cfg.Global.Gateway.ProbePorts)
		for _, p := range pids {
			if killPID(p) == nil {
				killed = append(killed, p)
				logx.AddSource("info", "gateway", fmt.Sprintf("已结束监听网关端口的进程 pid=%d", p))
			} else if firstErr == nil {
				firstErr = fmt.Errorf("kill pid %d failed", p)
			}
		}
	}
	return killed, firstErr
}

// RestartGateway 重启网关。
func RestartGateway() error {
	if _, err := StopGateway(); err != nil {
		return err
	}
	time.Sleep(700 * time.Millisecond)
	return StartGateway()
}

// killPID 结束指定进程。
//
// 平台实现分在 pid_windows.go（TerminateProcess，避免依赖 taskkill）
// 与 pid_unix.go（SIGTERM → 3s → SIGKILL）。
func killPID(pid int) error {
	return terminatePID(pid)
}

// resolveGo 定位 go 可执行文件。
func resolveGo() (string, error) {
	goExe := cfg.Global.Gateway.GoExe
	if goExe != "" {
		if _, err := os.Stat(goExe); err == nil {
			return goExe, nil
		}
	}
	if p, err := exec.LookPath("go"); err == nil {
		return p, nil
	}
	if goroot := os.Getenv("GOROOT"); goroot != "" {
		p := filepath.Join(goroot, "bin", goExecName())
		if _, err := os.Stat(p); err == nil {
			return p, nil
		}
	}
	return "", fmt.Errorf("找不到 go 可执行文件，请在配置中设置 gateway.goExe")
}

// goRootOf 由 go.exe 路径反推 GOROOT（<root>/bin/go.exe 且 <root>/src 存在）。
func goRootOf(goExe string) string {
	binDir := filepath.Dir(goExe)
	if !strings.EqualFold(filepath.Base(binDir), "bin") {
		return ""
	}
	root := filepath.Dir(binDir)
	if st, err := os.Stat(filepath.Join(root, "src")); err == nil && st.IsDir() {
		return root
	}
	return ""
}

// filterEnv 去掉环境列表中以 key= 开头的项（Windows 环境变量名不区分大小写）。
func filterEnv(env []string, key string) []string {
	out := make([]string, 0, len(env))
	prefix := strings.ToLower(key) + "="
	for _, kv := range env {
		if strings.HasPrefix(strings.ToLower(kv), prefix) {
			continue
		}
		out = append(out, kv)
	}
	return out
}

// pickDir 优先沿用环境里已存在目录的配置，否则用 fallback。
func pickDir(v, fallback string) string {
	if v != "" {
		if _, err := os.Stat(v); err == nil {
			return v
		}
	}
	return fallback
}

// defaultGopath 便携工具链旁若已有 gopath 则复用，否则退回 %USERPROFILE%\go。
func defaultGopath(opencodeRoot string) string {
	p := filepath.Join(opencodeRoot, "gopath")
	if _, err := os.Stat(p); err == nil {
		return p
	}
	home, err := os.UserHomeDir()
	if err != nil {
		return p
	}
	return filepath.Join(home, "go")
}

// defaultModCache 同上，模块缓存优先复用便携目录。
func defaultModCache(opencodeRoot string) string {
	p := filepath.Join(opencodeRoot, "gomodcache")
	if _, err := os.Stat(p); err == nil {
		return p
	}
	return filepath.Join(defaultGopath(opencodeRoot), "pkg", "mod")
}

// RestartPanel 重启面板自身（参考 AIUEBridge 的 bat 延迟自启方式）。
func RestartPanel() error {
	exe, err := os.Executable()
	if err != nil {
		return err
	}
	if runtime.GOOS != "windows" {
		return fmt.Errorf("panel restart 目前仅支持 Windows")
	}
	tmp := filepath.Join(os.TempDir(), "_restart_gomanege.bat")
	body := "@echo off\r\n" +
		"rem GoManege panel auto restart\r\n" +
		"ping -n 3 127.0.0.1 >nul\r\n"
	if strings.Contains(strings.ToLower(exe), "go-build") {
		goExe, verr := resolveGo()
		if verr != nil {
			return verr
		}
		cfgPath := cfg.Global.Source
		dir := filepath.Dir(cfgPath)
		body += "cd /d " + fmt.Sprintf(`"%s"`+"\r\n", dir)
		body += fmt.Sprintf(`"%s" run .`+"\r\n", goExe)
	} else {
		body += fmt.Sprintf(`"%s"`+"\r\n", exe)
	}
	if err := os.WriteFile(tmp, []byte(body), 0o644); err != nil {
		return err
	}
	cmd := exec.Command("cmd", "/c", "start", "\"GoManege-Web\"", "cmd", "/c", tmp)
	if err := cmd.Start(); err != nil {
		return err
	}
	logx.Add("info", "面板正在重启…")
	return nil
}