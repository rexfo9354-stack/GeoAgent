//go:build windows

// 平台相关实现（Windows）：端口反查 PID、结束进程、进程组。
//
// 拆分原因：原先这些实现直接写在 monitor.go 里并 import golang.org/x/sys/windows，
// 没有 build tag，导致 GOOS=linux 连编译都不成立（该包的 windows 目录被 build
// constraints 全部排除）。拆到本文件后，Linux 构建走 pid_unix.go。
package monitor

import (
	"bufio"
	"os/exec"
	"regexp"
	"strconv"
	"strings"

	"golang.org/x/sys/windows"

	"gomanege/internal/logx"
)

// goExecName 返回当前平台 go 可执行文件名（GOROOT 兜底探测用）。
func goExecName() string { return "go.exe" }

var netstatLine = regexp.MustCompile(`\bTCP\s+[^:]+:(\d+)\s+\S+\s+LISTENING\s+(\d+)`)

// findPIDsByPorts 返回监听在指定端口的进程 PID 集合（Windows netstat -ano）。
func findPIDsByPorts(ports []int) []int {
	want := map[int]bool{}
	for _, p := range ports {
		want[p] = true
	}
	out := []int{}
	cmd := exec.Command("netstat", "-ano", "-p", "tcp")
	b, err := cmd.Output()
	if err != nil {
		logx.Add("warn", "netstat 执行失败: "+err.Error())
		return nil
	}
	seen := map[int]bool{}
	sc := bufio.NewScanner(strings.NewReader(string(b)))
	for sc.Scan() {
		m := netstatLine.FindStringSubmatch(sc.Text())
		if len(m) != 3 {
			continue
		}
		p, _ := strconv.Atoi(m[1])
		pid, _ := strconv.Atoi(m[2])
		if want[p] && pid > 0 && !seen[pid] {
			seen[pid] = true
			out = append(out, pid)
		}
	}
	return out
}

// terminatePID 结束指定进程（TerminateProcess，避免依赖 taskkill 子进程）。
func terminatePID(pid int) error {
	h, err := windows.OpenProcess(windows.PROCESS_TERMINATE, false, uint32(pid))
	if err != nil {
		return err
	}
	defer windows.CloseHandle(h)
	return windows.TerminateProcess(h, 1)
}

// attachProcGroup Windows 无进程组语义，保持默认启动方式。
func attachProcGroup(cmd *exec.Cmd) {}

// killProcGroup 结束托管进程（Windows 直接 Kill 进程本身）。
func killProcGroup(cmd *exec.Cmd) error {
	if cmd == nil || cmd.Process == nil {
		return nil
	}
	return cmd.Process.Kill()
}

// forceKillProcGroup 同 killProcGroup（Windows 上没有「温和 → 强杀」两段式）。
func forceKillProcGroup(cmd *exec.Cmd) error { return killProcGroup(cmd) }
