//go:build windows

package deploy

import (
	"os/exec"
	"strconv"
	"syscall"
)

// prepareProc Windows：隐藏控制台窗口（CREATE_NO_WINDOW）。
func prepareProc(cmd *exec.Cmd) {
	cmd.SysProcAttr = &syscall.SysProcAttr{
		HideWindow:    true,
		CreationFlags: 0x08000000, // CREATE_NO_WINDOW
	}
}

// killTree 终止进程树（taskkill /T 连子进程一起杀）。
func killTree(pid int) error {
	return exec.Command("taskkill", "/T", "/F", "/PID", strconv.Itoa(pid)).Run()
}
