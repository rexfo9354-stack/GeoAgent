//go:build !windows

package deploy

import (
	"os/exec"
	"syscall"
	"time"
)

// prepareProc Unix：新进程组，便于整组信号。
func prepareProc(cmd *exec.Cmd) {
	cmd.SysProcAttr = &syscall.SysProcAttr{Setpgid: true}
}

// killTree 终止整个进程组：先 SIGTERM 给 3s 退场时间，再 SIGKILL。
func killTree(pid int) error {
	_ = syscall.Kill(-pid, syscall.SIGTERM)
	go func() {
		time.Sleep(3 * time.Second)
		_ = syscall.Kill(-pid, syscall.SIGKILL)
	}()
	return nil
}
