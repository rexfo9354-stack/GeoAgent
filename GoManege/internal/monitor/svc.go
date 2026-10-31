// Package monitor 附加层：Java/Vue 本地进程启停 + Docker 容器启停控制。
package monitor

import (
	"fmt"
	"os"
	"os/exec"
	"path/filepath"
	"strings"
	"sync"
	"time"

	"gomanege/internal/cfg"
	"gomanege/internal/logx"
)

type svcEntry struct {
	proc *exec.Cmd
	pid  int
	up   time.Time
}

var (
	svcMu  sync.Mutex
	svcMap = map[string]*svcEntry{}
)

func svcAlive(name string) bool {
	svcMu.Lock()
	e := svcMap[name]
	svcMu.Unlock()
	return e != nil && e.proc != nil && e.proc.Process != nil && e.proc.ProcessState == nil
}

func svcPID(name string) int {
	svcMu.Lock()
	e := svcMap[name]
	svcMu.Unlock()
	if e == nil || e.proc == nil || e.proc.Process == nil || e.proc.ProcessState != nil {
		return 0
	}
	return e.pid
}

func svcUptimeSec(name string) int64 {
	svcMu.Lock()
	e := svcMap[name]
	svcMu.Unlock()
	if e == nil || e.up.IsZero() {
		return 0
	}
	return int64(time.Since(e.up).Seconds())
}

// startProcess 启动一个托管服务进程，stdout/stderr 重定向到 outFile（异步监控退出）。
func startProcess(name, exe string, args []string, dir, outFile string) (int, error) {
	svcMu.Lock()
	if e := svcMap[name]; e != nil && e.proc != nil && e.proc.Process != nil && e.proc.ProcessState == nil {
		pid := e.pid
		svcMu.Unlock()
		return pid, fmt.Errorf("%s 已在运行 (pid %d)", name, pid)
	}
	cmd := exec.Command(exe, args...)
	if dir != "" {
		cmd.Dir = dir
	}
	if outFile != "" {
		_ = os.MkdirAll(filepath.Dir(outFile), 0o755)
		if f, err := os.OpenFile(outFile, os.O_CREATE|os.O_APPEND|os.O_WRONLY, 0o644); err == nil {
			cmd.Stdout = f
			cmd.Stderr = f
		}
	}
	if err := cmd.Start(); err != nil {
		svcMu.Unlock()
		return 0, err
	}
	pid := cmd.Process.Pid
	svcMap[name] = &svcEntry{proc: cmd, pid: pid, up: time.Now()}
	svcMu.Unlock()

	go func() {
		_ = cmd.Wait()
		svcMu.Lock()
		if svcMap[name] != nil && svcMap[name].proc == cmd {
			svcMap[name] = nil
		}
		svcMu.Unlock()
		logx.AddSource("warn", "svc", name+" 进程已退出")
	}()

	logx.AddSource("info", "svc", fmt.Sprintf("%s 已启动 pid=%d (%s %s)", name, pid, filepath.Base(exe), strings.Join(args, " ")))
	return pid, nil
}

// stopProcess 停止托管进程（含端口残余清扫）；未托管时按监听端口兜底杀进程。
func stopProcess(name string, fallbackPorts []int) ([]int, error) {
	killed := []int{}
	managedKill := false

	svcMu.Lock()
	e := svcMap[name]
	if e != nil && e.proc != nil && e.proc.Process != nil && e.proc.ProcessState == nil {
		pid := e.pid
		svcMap[name] = nil
		svcMu.Unlock()
		if err := e.proc.Process.Kill(); err == nil {
			_, _ = e.proc.Process.Wait()
			killed = append(killed, pid)
			managedKill = true
			logx.AddSource("info", "svc", fmt.Sprintf("%s 托管进程已停止 pid=%d", name, pid))
		}
	} else {
		svcMu.Unlock()
	}
	// 清扫端口残留（如 pnpm→vite node 子进程），避免孤儿占用端口
	rem := FindPIDsByPorts(fallbackPorts)
	for _, p := range rem {
		if killPID(p) == nil {
			killed = append(killed, p)
			logx.AddSource("info", "svc", fmt.Sprintf("%s 端口 %v 残留进程已结束 pid=%d", name, fallbackPorts, p))
		}
	}
	if len(killed) == 0 && len(fallbackPorts) > 0 && !managedKill {
		return killed, fmt.Errorf("%s 未在端口 %v 发现运行进程", name, fallbackPorts)
	}
	return killed, nil
}

// StartJava 启动 mag-server 后端（java -jar）。
func StartJava() (int, error) {
	j := cfg.Global.Java
	if svcAlive("java") {
		return svcPID("java"), fmt.Errorf("Java 已在托管运行 (pid %d)", svcPID("java"))
	}
	if len(FindPIDsByPorts([]int{j.Port})) > 0 {
		return 0, fmt.Errorf("端口 :%d 已被其它进程占用，请先「停止」再启动", j.Port)
	}
	if _, err := os.Stat(j.Jar); err != nil {
		return 0, fmt.Errorf("jar 不存在: %s", j.Jar)
	}
	exe, err := resolveExe("java", j.JavaExe)
	if err != nil {
		return 0, err
	}
	args := append([]string{}, "-jar", j.Jar)
	args = append(args, j.Args...)
	return startProcess("java", exe, args, j.Dir, j.LogOut)
}

// StopJava 停止 mag-server 后端。
func StopJava() ([]int, error) {
	return stopProcess("java", []int{cfg.Global.Java.Port})
}

// RestartJava 重启 mag-server 后端并等待健康。
func RestartJava() error {
	_, _ = StopJava()
	time.Sleep(800 * time.Millisecond)
	if _, err := StartJava(); err != nil {
		return err
	}
	return waitHealth("java", 90*time.Second, func() bool {
		return ProbeHTTP(cfg.Global.Probe.Java, 500)
	})
}

// StartVue 启动 Vue 管理台（pnpm dev → vite serve）。
func StartVue() (int, error) {
	v := cfg.Global.Vue
	if svcAlive("vue") {
		return svcPID("vue"), fmt.Errorf("Vue 已在托管运行 (pid %d)", svcPID("vue"))
	}
	if ProbeHTTP(v.ProbeURL, 500) {
		return 0, fmt.Errorf(":%d 已有服务在响应，请先「停止」再启动", v.Port)
	}
	if _, err := os.Stat(filepath.Join(v.Dir, "package.json")); err != nil {
		return 0, fmt.Errorf("vue 项目目录不含 package.json: %s", v.Dir)
	}
	exe, err := resolveExe(v.Exe, "")
	if err != nil {
		return 0, err
	}
	return startProcess("vue", exe, v.Args, v.Dir, v.Log)
}

// StopVue 停止 Vue 管理台。
func StopVue() ([]int, error) {
	return stopProcess("vue", []int{cfg.Global.Vue.Port})
}

// RestartVue 重启 Vue 管理台并等待健康。
func RestartVue() error {
	_, _ = StopVue()
	time.Sleep(800 * time.Millisecond)
	if _, err := StartVue(); err != nil {
		return err
	}
	return waitHealth("vue", 45*time.Second, func() bool {
		return ProbeHTTP(cfg.Global.Vue.ProbeURL, 500)
	})
}

// DockerContainerStatus 查询单个容器运行状态（docker inspect）。
func DockerContainerStatus(name string) map[string]any {
	out := map[string]any{
		"name":    name,
		"running": false,
		"status":  "unknown",
	}
	cmd := exec.Command("docker", "inspect", "-f", "{{.State.Status}}", name)
	b, err := cmd.CombinedOutput()
	st := strings.TrimSpace(string(b))
	if err != nil {
		low := strings.ToLower(st + " " + err.Error())
		switch {
		case strings.Contains(low, "no such object"), strings.Contains(low, "not found"):
			out["status"] = "not_found"
			out["err"] = "容器不存在"
		case strings.Contains(low, "executable file not found"), strings.Contains(low, "not recognized"):
			out["status"] = "unavailable"
			out["err"] = "docker 未安装或不在 PATH"
		default:
			out["status"] = "error"
			if st != "" {
				out["err"] = st
			} else {
				out["err"] = strings.TrimSpace(err.Error())
			}
		}
		return out
	}
	out["status"] = st
	out["running"] = st == "running"
	return out
}

// DockerStatusAll 返回配置中全部 Docker 容器状态汇总。
func DockerStatusAll() map[string]any {
	containers := cfg.Global.Docker.Containers
	list := make([]map[string]any, 0, len(containers))
	allRunning := len(containers) > 0
	dockerOK := false
	for _, c := range containers {
		info := DockerContainerStatus(c)
		list = append(list, info)
		if info["status"] != "unavailable" {
			dockerOK = true
		}
		if info["running"] != true {
			allRunning = false
		}
	}
	return map[string]any{
		"ok":         allRunning && len(containers) > 0,
		"available":  dockerOK,
		"containers": list,
	}
}

// ServiceBoard 返回微服务清单及容器运行、健康状态。
func ServiceBoard() map[string]any {
	items := cfg.Global.Services
	list := make([]map[string]any, 0, len(items))
	listening := 0
	for _, s := range items {
		info := inspectContainer(s.Container)
		info["name"] = s.Name
		info["title"] = s.Title
		info["container"] = s.Container
		info["port"] = s.Port
		info["role"] = s.Role
		if s.Group == "" {
			info["group"] = "app"
		} else {
			info["group"] = s.Group
		}
		if info["listening"] == true {
			listening++
		}
		list = append(list, info)
	}
	return map[string]any{
		"ok":        true,
		"total":     len(list),
		"listening": listening,
		"services":  list,
	}
}

// StartService 启动清单内的微服务容器。
func StartService(container string) (string, error) {
	if !knownService(container) {
		return "", fmt.Errorf("不在微服务清单里: %s", container)
	}
	return DockerAction("start", container)
}

func knownService(container string) bool {
	for _, s := range cfg.Global.Services {
		if s.Container == container {
			return true
		}
	}
	return false
}

func inspectContainer(name string) map[string]any {
	out := map[string]any{
		"running":   false,
		"listening": false,
		"status":    "unknown",
		"health":    "none",
	}
	cmd := exec.Command("docker", "inspect", "-f", "{{.State.Status}}|{{if .State.Health}}{{.State.Health.Status}}{{else}}none{{end}}", name)
	b, err := cmd.CombinedOutput()
	st := strings.TrimSpace(string(b))
	if err != nil {
		low := strings.ToLower(st + " " + err.Error())
		switch {
		case strings.Contains(low, "no such object"), strings.Contains(low, "not found"):
			out["status"] = "not_found"
		case strings.Contains(low, "executable file not found"), strings.Contains(low, "not recognized"):
			out["status"] = "unavailable"
		default:
			out["status"] = "error"
		}
		return out
	}
	parts := strings.SplitN(st, "|", 2)
	status := parts[0]
	health := "none"
	if len(parts) == 2 && parts[1] != "" {
		health = parts[1]
	}
	out["status"] = status
	out["health"] = health
	out["running"] = status == "running"
	out["listening"] = status == "running" && (health == "healthy" || health == "none")
	return out
}

// DockerAction 执行 docker <action> <container> 并回显输出。
func DockerAction(action, container string) (string, error) {
	if !allowedDockerAction(action) {
		return "", fmt.Errorf("docker 仅允许 start/stop/restart")
	}
	cmd := exec.Command("docker", action, container)
	b, err := cmd.CombinedOutput()
	out := strings.TrimSpace(string(b))
	if err != nil {
		logx.AddSource("warn", "docker", fmt.Sprintf("%s %s 失败: %v %s", action, container, err, out))
		if out != "" {
			return out, fmt.Errorf("%s %s 失败: %v（%s）", action, container, err, out)
		}
		return out, fmt.Errorf("%s %s 失败: %v", action, container, err)
	}
	logx.AddSource("info", "docker", fmt.Sprintf("%s %s 成功", action, container))
	return out, nil
}

func allowedDockerAction(a string) bool {
	switch a {
	case "start", "stop", "restart":
		return true
	}
	return false
}

func waitHealth(name string, timeout time.Duration, probe func() bool) error {
	deadline := time.Now().Add(timeout)
	for time.Now().Before(deadline) {
		if probe() {
			logx.AddSource("info", "svc", name+" 已恢复健康")
			return nil
		}
		time.Sleep(1200 * time.Millisecond)
	}
	return fmt.Errorf("%s 等待健康超时（%s）", name, timeout)
}

// resolveExe 定位可执行文件：优先显式路径，其次 PATH，再按常见安装路径兜底。
func resolveExe(name, explicit string) (string, error) {
	if explicit != "" {
		if p, err := filepath.Abs(explicit); err == nil {
			if _, err := os.Stat(p); err == nil {
				return p, nil
			}
		}
	}
	if p, err := exec.LookPath(name); err == nil {
		return p, nil
	}
	if name == "java" {
		for _, env := range []string{"JAVA_HOME", "JDK_HOME", "JRE_HOME"} {
			if h := os.Getenv(env); h != "" {
				for _, sub := range []string{"bin\\java.exe", "bin\\java"} {
					p := filepath.Join(h, sub)
					if _, err := os.Stat(p); err == nil {
						return p, nil
					}
				}
			}
		}
		for _, root := range []string{
			filepath.Join(os.Getenv("ProgramFiles"), "Java"),
			filepath.Join(os.Getenv("ProgramFiles"), "Eclipse Adoptium"),
			filepath.Join(os.Getenv("ProgramFiles"), "Microsoft"),
			filepath.Join(os.Getenv("ProgramFiles(x86)"), "Java"),
		} {
			ents, err := os.ReadDir(root)
			if err != nil {
				continue
			}
			for _, e := range ents {
				for _, sub := range []string{"bin\\java.exe", "jre\\bin\\java.exe"} {
					p := filepath.Join(root, e.Name(), sub)
					if _, err := os.Stat(p); err == nil {
						return p, nil
					}
				}
			}
		}
	}
	return "", fmt.Errorf("找不到 %s，请设置显式路径或在 PATH 中提供", name)
}

// SvcStatus 供状态接口读取托管信息。
func SvcStatus(name string) map[string]any {
	return map[string]any{
		"managed":    svcAlive(name),
		"managedPid": svcPID(name),
		"uptimeSec":  svcUptimeSec(name),
	}
}
