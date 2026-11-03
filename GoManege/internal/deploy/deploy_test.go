package deploy

import (
	"runtime"
	"strings"
	"testing"
)

// TestPipelinesValid 校验流水线定义完整性：ID 唯一、命令非空、平台合法、超时合理。
func TestPipelinesValid(t *testing.T) {
	seen := map[string]bool{}
	for _, p := range All() {
		if p.ID == "" || seen[p.ID] {
			t.Fatalf("pipeline ID 空/重复: %q", p.ID)
		}
		seen[p.ID] = true
		if p.Platform != "windows" && p.Platform != "linux" {
			t.Fatalf("%s 平台非法: %q", p.ID, p.Platform)
		}
		if len(p.Stages) == 0 {
			t.Fatalf("%s 无阶段", p.ID)
		}
		stageIDs := map[string]bool{}
		for _, st := range p.Stages {
			if st.ID == "" || stageIDs[st.ID] {
				t.Fatalf("%s 阶段 ID 空/重复: %q", p.ID, st.ID)
			}
			stageIDs[st.ID] = true
			if len(st.Cmd) == 0 || strings.TrimSpace(st.Cmd[0]) == "" {
				t.Fatalf("%s/%s 命令为空", p.ID, st.ID)
			}
			if st.TimeoutMin < 0 || st.TimeoutMin > 240 {
				t.Fatalf("%s/%s 超时异常: %d", p.ID, st.ID, st.TimeoutMin)
			}
			// PowerShell 流程必须带 -NoProfile/-ExecutionPolicy，防环境注入
			if st.Cmd[0] == "powershell" {
				joined := strings.Join(st.Cmd, " ")
				if !strings.Contains(joined, "-NoProfile") || !strings.Contains(joined, "-ExecutionPolicy") {
					t.Fatalf("%s/%s powershell 调用缺少安全参数: %s", p.ID, st.ID, joined)
				}
			}
		}
	}
	// 每个平台至少一条流水线
	if !seen["win-build"] || !seen["linux-stack"] {
		t.Fatal("缺少关键流水线定义 win-build / linux-stack")
	}
}

// TestGetUnknown 未知流水线报错。
func TestGetUnknown(t *testing.T) {
	if _, err := Get("no-such-pipeline"); err == nil {
		t.Fatal("未知流水线应返回错误")
	}
	if _, err := Get("linux-stack"); err != nil {
		t.Fatalf("已知流水线不应报错: %v", err)
	}
}

// TestStartWrongPlatform 平台不匹配时拒绝执行。
func TestStartWrongPlatform(t *testing.T) {
	e := NewEngine(t.TempDir())
	var crossID string
	if runtime.GOOS == "windows" {
		crossID = "linux-stack"
	} else {
		crossID = "win-build"
	}
	if _, err := e.Start(crossID, nil); err == nil {
		t.Fatalf("在 %s 上启动 %s 应被拒绝", runtime.GOOS, crossID)
	}
}

// TestExecStage 真实执行一个短命令，验证状态与退出码。
func TestExecStage(t *testing.T) {
	r := &Run{logMax: 100}
	var cmd []string
	if runtime.GOOS == "windows" {
		cmd = []string{"cmd", "/c", "echo", "hello"}
	} else {
		cmd = []string{"sh", "-c", "echo hello"}
	}
	code, errText := r.execStage(t.TempDir(), Stage{ID: "t", Name: "test", Cmd: cmd})
	if code != 0 || errText != "" {
		t.Fatalf("期望 exit=0，got code=%d err=%q", code, errText)
	}
	if len(r.LogTail(10)) == 0 {
		t.Fatal("日志未收集到任何行")
	}
}

// TestExecStageFail 失败命令返回非零退出码与错误文本。
func TestExecStageFail(t *testing.T) {
	r := &Run{logMax: 100}
	var cmd []string
	if runtime.GOOS == "windows" {
		cmd = []string{"cmd", "/c", "exit", "3"}
	} else {
		cmd = []string{"sh", "-c", "exit 3"}
	}
	code, errText := r.execStage(t.TempDir(), Stage{ID: "t", Name: "test", Cmd: cmd})
	if code == 0 {
		t.Fatal("期望非零退出码")
	}
	if errText == "" {
		t.Fatal("期望错误文本非空")
	}
}
