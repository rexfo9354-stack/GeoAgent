//go:build !windows

// 平台相关实现（Linux/macOS 等 Unix）：端口反查 PID、结束进程、进程组。
package monitor

import (
	"fmt"
	"os/exec"
	"strconv"
	"strings"
	"syscall"
	"time"

	"gomanege/internal/logx"
)

// goExecName 返回当前平台 go 可执行文件名（GOROOT 兜底探测用）。
func goExecName() string { return "go" }

// findPIDsByPorts 返回监听在指定端口的进程 PID 集合。
//
// 优先 `ss -ltnp`（iproute2，现代发行版默认已装）；ss 不可用时回退 `lsof -t`。
// 注意：非 root 且端口被其他用户进程占用时，内核不会回传 pid=
// （users:(("x",pid=..)) 为空），此时只能靠端口连通性判断「外部进程运行中」。
func findPIDsByPorts(ports []int) []int {
	want := map[int]bool{}
	for _, p := range ports {
		want[p] = true
	}
	out := []int{}
	seen := map[int]bool{}

	b, err := exec.Command("ss", "-ltnp").Output()
	if err != nil {
		return findPIDsByPortsLsof(ports)
	}
	for _, line := range strings.Split(string(b), "\n") {
		port, pids := parseSSLine(line)
		if port == 0 || !want[port] {
			continue
		}
		for _, pid := range pids {
			if pid > 0 && !seen[pid] {
				seen[pid] = true
				out = append(out, pid)
			}
		}
	}
	if len(out) == 0 {
		logx.Add("warn", fmt.Sprintf("ss 未回传端口 %v 的占用进程（多为权限不足，需 root 或用端口探测判断）", ports))
	}
	return out
}

// findPIDsByPortsLsof 逐端口用 lsof 反查（ss 缺失时的兜底）。
func findPIDsByPortsLsof(ports []int) []int {
	out := []int{}
	seen := map[int]bool{}
	for _, p := range ports {
		b, err := exec.Command("lsof", "-nP", "-iTCP:"+strconv.Itoa(p), "-sTCP:LISTEN", "-t").Output()
		if err != nil {
			continue
		}
		for _, f := range strings.Fields(string(b)) {
			pid, _ := strconv.Atoi(f)
			if pid > 0 && !seen[pid] {
				seen[pid] = true
				out = append(out, pid)
			}
		}
	}
	if len(out) == 0 {
		logx.Add("warn", "ss 与 lsof 均不可用/无结果，无法按端口反查进程（安装 iproute2 或 lsof）")
	}
	return out
}

// terminatePID 结束指定进程：先 SIGTERM 等 3s，未退再 SIGKILL。
func terminatePID(pid int) error {
	if pid <= 0 {
		return fmt.Errorf("非法 pid %d", pid)
	}
	if err := syscall.Kill(pid, syscall.SIGTERM); err != nil {
		return err
	}
	for i := 0; i < 30; i++ {
		if !processAlive(pid) {
			return nil
		}
		time.Sleep(100 * time.Millisecond)
	}
	return syscall.Kill(pid, syscall.SIGKILL)
}

// processAlive 判断进程是否仍在（信号 0，EPERM 视为存活）。
func processAlive(pid int) bool {
	err := syscall.Kill(pid, 0)
	return err == nil || err == syscall.EPERM
}

// attachProcGroup 把子进程放进独立进程组。
//
// `go run main.go` 会派生真正的服务子进程；不建进程组时只能杀掉 go 本身，
// 子进程会残留并继续占着 8000/9090，面板随后把它识别成「外部进程运行中」。
func attachProcGroup(cmd *exec.Cmd) {
	if cmd == nil {
		return
	}
	cmd.SysProcAttr = &syscall.SysProcAttr{Setpgid: true}
}

// killProcGroup 向整个进程组发 SIGTERM（负 pid = 进程组）。
func killProcGroup(cmd *exec.Cmd) error {
	if cmd == nil || cmd.Process == nil {
		return nil
	}
	if err := syscall.Kill(-cmd.Process.Pid, syscall.SIGTERM); err != nil {
		// 进程组不存在（例如子进程已被外部接管），退化为单进程强杀
		return cmd.Process.Kill()
	}
	return nil
}

// forceKillProcGroup 向整个进程组发 SIGKILL。
func forceKillProcGroup(cmd *exec.Cmd) error {
	if cmd == nil || cmd.Process == nil {
		return nil
	}
	if err := syscall.Kill(-cmd.Process.Pid, syscall.SIGKILL); err != nil {
		return cmd.Process.Kill()
	}
	return nil
}
