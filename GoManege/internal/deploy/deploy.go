// Package deploy 提供运维面板的部署流水线引擎：
// 白名单阶段命令、顺序执行、取消、超时、实时日志与 run 账本持久化。
//
// 安全边界：可执行的命令全部硬编码在 plan.go（pipeline/stage 定义），
// API 只接受 pipeline/stage 标识，不接受任意命令行。
package deploy

import (
	"bufio"
	"context"
	"encoding/json"
	"fmt"
	"io"
	"os"
	"os/exec"
	"path/filepath"
	"runtime"
	"strings"
	"sync"
	"sync/atomic"
	"time"

	"gomanege/internal/logx"
)

// StageState 单个阶段的运行状态。
type StageState struct {
	ID       string `json:"id"`
	Name     string `json:"name"`
	Status   string `json:"status"` // pending/running/ok/fail/skipped/cancelled
	StartTs  int64  `json:"startTs,omitempty"`
	EndTs    int64  `json:"endTs,omitempty"`
	DurSec   int64  `json:"durSec,omitempty"`
	ExitCode int    `json:"exitCode,omitempty"`
	Err      string `json:"err,omitempty"`
}

// Run 一次部署流水线执行。
type Run struct {
	ID        string       `json:"id"`
	Pipeline  string       `json:"pipeline"`
	Title     string       `json:"title"`
	Platform  string       `json:"platform"`
	Status    string       `json:"status"` // running/ok/fail/cancelled
	StartedAt int64        `json:"startedAt"`
	EndedAt   int64        `json:"endedAt,omitempty"`
	Stages    []StageState `json:"stages"`

	logMu  sync.Mutex
	logs   []string
	logMax int
	logFh  *os.File
	logDir string

	mu      sync.Mutex
	cancel  atomic.Bool
	curProc *exec.Cmd
}

func (r *Run) logf(format string, a ...any) {
	line := time.Now().Format("15:04:05") + "  " + fmt.Sprintf(format, a...)
	r.logMu.Lock()
	r.logs = append(r.logs, line)
	if len(r.logs) > r.logMax {
		r.logs = r.logs[len(r.logs)-r.logMax:]
	}
	if r.logFh != nil {
		_, _ = r.logFh.WriteString(line + "\n")
	}
	r.logMu.Unlock()
}

// LogTail 返回最近 n 行日志。
func (r *Run) LogTail(n int) []string {
	if n <= 0 {
		n = 200
	}
	r.logMu.Lock()
	defer r.logMu.Unlock()
	if len(r.logs) > n {
		return append([]string{}, r.logs[len(r.logs)-n:]...)
	}
	return append([]string{}, r.logs...)
}

// RunView 对外的 run 状态快照（纯数据，可安全拷贝/序列化）。
type RunView struct {
	ID        string       `json:"id"`
	Pipeline  string       `json:"pipeline"`
	Title     string       `json:"title"`
	Platform  string       `json:"platform"`
	Status    string       `json:"status"`
	StartedAt int64        `json:"startedAt"`
	EndedAt   int64        `json:"endedAt,omitempty"`
	Stages    []StageState `json:"stages"`
}

func (r *Run) snapshot() RunView {
	r.mu.Lock()
	defer r.mu.Unlock()
	v := RunView{
		ID: r.ID, Pipeline: r.Pipeline, Title: r.Title, Platform: r.Platform,
		Status: r.Status, StartedAt: r.StartedAt, EndedAt: r.EndedAt,
		Stages: make([]StageState, len(r.Stages)),
	}
	copy(v.Stages, r.Stages)
	return v
}

// Snapshot 返回 run 状态副本（跨包读取用）。
func (r *Run) Snapshot() RunView { return r.snapshot() }

func (r *Run) setStage(id, status string, exitCode int, errText string) {
	r.mu.Lock()
	defer r.mu.Unlock()
	for i := range r.Stages {
		if r.Stages[i].ID != id {
			continue
		}
		r.Stages[i].Status = status
		r.Stages[i].ExitCode = exitCode
		r.Stages[i].Err = errText
		if status == "running" {
			r.Stages[i].StartTs = time.Now().UnixMilli()
		} else if status != "pending" && status != "skipped" {
			r.Stages[i].EndTs = time.Now().UnixMilli()
			if r.Stages[i].StartTs > 0 {
				r.Stages[i].DurSec = int64(time.Since(time.UnixMilli(r.Stages[i].StartTs)).Seconds())
			}
		}
	}
}

// ------------------------------ 引擎 ------------------------------

type Engine struct {
	mu       sync.Mutex
	cur      *Run
	logDir   string
	history  []RunView
	histFile string
}

var Default = NewEngine(defaultLogDir())

func defaultLogDir() string {
	// 默认 <repo>/logs/deploy；repo 探测失败退回系统临时目录
	if root, err := findRepoRoot(); err == nil {
		return filepath.Join(root, "logs", "deploy")
	}
	return filepath.Join(os.TempDir(), "gomanege-deploy")
}

func NewEngine(logDir string) *Engine {
	e := &Engine{logDir: logDir, histFile: filepath.Join(logDir, "deploy_runs.jsonl")}
	e.loadHistory()
	return e
}

// loadHistory 启动时从 deploy_runs.jsonl 恢复最近 100 条（容忍损坏行）。
func (e *Engine) loadHistory() {
	raw, err := os.ReadFile(e.histFile)
	if err != nil {
		return
	}
	for _, line := range strings.Split(string(raw), "\n") {
		line = strings.TrimSpace(line)
		if line == "" {
			continue
		}
		var v RunView
		if json.Unmarshal([]byte(line), &v) == nil && v.ID != "" {
			e.history = append(e.history, v)
		}
	}
	if len(e.history) > 100 {
		e.history = e.history[len(e.history)-100:]
	}
}

// appendHistory run 结束时追加账本（fail-soft，写失败只打日志）。
func (e *Engine) appendHistory(v RunView) {
	if err := os.MkdirAll(e.logDir, 0o755); err != nil {
		return
	}
	f, err := os.OpenFile(e.histFile, os.O_CREATE|os.O_APPEND|os.O_WRONLY, 0o644)
	if err != nil {
		return
	}
	defer f.Close()
	b, err := json.Marshal(v)
	if err != nil {
		return
	}
	_, _ = f.Write(append(b, '\n'))
}

// Start 启动一条流水线；同时只允许一个 run。
// only 非空时只执行指定 id 的阶段（保持顺序）。
func (e *Engine) Start(pipelineID string, only []string) (RunView, error) {
	p, err := Get(pipelineID)
	if err != nil {
		return RunView{}, err
	}
	if p.Platform != runtime.GOOS {
		return RunView{}, fmt.Errorf("此流程需在 %s 上执行（当前面板运行于 %s）", p.Platform, runtime.GOOS)
	}
	e.mu.Lock()
	if e.cur != nil {
		e.mu.Unlock()
		return RunView{}, fmt.Errorf("已有部署任务运行中（%s），请等待完成或先取消", e.cur.Pipeline)
	}
	e.mu.Unlock()

	root, err := findRepoRoot()
	if err != nil {
		return RunView{}, fmt.Errorf("未找到 mag-stack 仓库根（需含 .git 与 scripts/）: %w", err)
	}

	run := &Run{
		ID:        time.Now().Format("20060102-150405") + "-" + pipelineID,
		Pipeline:  p.ID,
		Title:     p.Title,
		Platform:  p.Platform,
		Status:    "running",
		StartedAt: time.Now().UnixMilli(),
		logMax:    4000,
		logDir:    e.logDir,
	}
	for _, st := range p.Stages {
		s := StageState{ID: st.ID, Name: st.Name, Status: "pending"}
		if len(only) > 0 && !contains(only, st.ID) {
			s.Status = "skipped"
		}
		run.Stages = append(run.Stages, s)
	}

	e.mu.Lock()
	if e.cur != nil { // 双检：等待间隙里被别的请求抢先
		e.mu.Unlock()
		return RunView{}, fmt.Errorf("已有部署任务运行中（%s）", e.cur.Pipeline)
	}
	e.cur = run
	e.mu.Unlock()

	if err := os.MkdirAll(e.logDir, 0o755); err == nil {
		fh, ferr := os.Create(filepath.Join(e.logDir, run.ID+".log"))
		if ferr == nil {
			run.logFh = fh
		}
	}
	run.logf("== %s · %s · 平台 %s ==", p.Title, run.ID, p.Platform)
	run.logf("仓库根: %s", root)

	go func() {
		defer func() {
			run.mu.Lock()
			if run.Status == "running" {
				run.Status = "ok"
			}
			run.EndedAt = time.Now().UnixMilli()
			run.mu.Unlock()
			if run.logFh != nil {
				_ = run.logFh.Close()
				run.logFh = nil
			}
			e.mu.Lock()
			e.cur = nil
			e.history = append(e.history, run.snapshot())
			e.mu.Unlock()
			e.appendHistory(run.snapshot())
			logx.AddSource("info", "deploy", "部署流水线结束: "+run.ID+" status="+run.Status)
		}()

		for i := range p.Stages {
			st := p.Stages[i]
			stState := run.stageState(st.ID)
			if stState == "skipped" {
				continue
			}
			if run.cancel.Load() {
				run.setStage(st.ID, "cancelled", 0, "")
				continue
			}
			run.setStage(st.ID, "running", 0, "")
			run.logf("── [%d/%d] %s (%s)", i+1, len(p.Stages), st.Name, st.ID)
			run.logf("    $ %s", strings.Join(st.Cmd, " "))

			code, errTxt := run.execStage(root, st)
			if errTxt == "" {
				run.setStage(st.ID, "ok", code, "")
				run.logf("    ✓ 完成（%s）", fmtDur(run.stageDur(st.ID)))
			} else if run.cancel.Load() {
				run.setStage(st.ID, "cancelled", code, errTxt)
				run.logf("    ⊘ 已取消: %s", errTxt)
			} else {
				run.setStage(st.ID, "fail", code, errTxt)
				run.logf("    ✕ 失败（exit=%d）: %s", code, errTxt)
				run.mu.Lock()
				run.Status = "fail"
				run.mu.Unlock()
				break // 顺序流水线：失败即止，后续阶段标记 skipped
			}
		}
		// 失败即止后，把剩余 pending 标记 skipped
		run.mu.Lock()
		for i := range run.Stages {
			if run.Stages[i].Status == "pending" {
				run.Stages[i].Status = "skipped"
			}
		}
		run.mu.Unlock()
	}()
	return run.snapshot(), nil
}

// execStage 执行单个阶段命令（阻塞直至退出/超时/取消）。
func (r *Run) execStage(root string, st Stage) (exitCode int, errText string) {
	timeout := time.Duration(st.TimeoutMin) * time.Minute
	if timeout <= 0 {
		timeout = 45 * time.Minute
	}
	ctx, cancel := context.WithTimeout(context.Background(), timeout)
	defer cancel()

	cmd := exec.Command(st.Cmd[0], st.Cmd[1:]...)
	cmd.Dir = root
	cmd.Env = stageEnv(st.Env)
	if len(st.Dir) > 0 {
		cmd.Dir = filepath.Join(root, st.Dir)
	}
	stdout, _ := cmd.StdoutPipe()
	stderr, _ := cmd.StderrPipe()
	prepareProc(cmd)
	if err := cmd.Start(); err != nil {
		return -1, "启动失败: " + err.Error()
	}
	r.mu.Lock()
	r.curProc = cmd
	r.mu.Unlock()

	done := make(chan struct{})
	var wg sync.WaitGroup
	wg.Add(2)
	go func() { defer wg.Done(); scanLines(stdout, func(line string) { r.logf("    %s", line) }) }()
	go func() { defer wg.Done(); scanLines(stderr, func(line string) { r.logf("    [err] %s", line) }) }()
	go func() { wg.Wait(); close(done) }()

	waitCh := make(chan error, 1)
	go func() { waitCh <- cmd.Wait() }()

	var waitErr error
	ticker := time.NewTicker(500 * time.Millisecond)
	defer ticker.Stop()
	for {
		select {
		case waitErr = <-waitCh:
			goto finished
		case <-ctx.Done():
			r.mu.Lock()
			p := r.curProc
			r.mu.Unlock()
			if p != nil && p.Process != nil {
				r.logf("    超时（%s），终止进程树…", fmtDur(int64(timeout.Minutes()*60)))
				killTree(p.Process.Pid)
			}
			waitErr = <-waitCh
			goto finished
		case <-time.After(50 * time.Millisecond):
			if r.cancel.Load() {
				r.mu.Lock()
				p := r.curProc
				r.mu.Unlock()
				if p != nil && p.Process != nil {
					r.logf("    收到取消请求，终止进程树…")
					killTree(p.Process.Pid)
				}
				waitErr = <-waitCh
				goto finished
			}
		}
	}
finished:
	<-done
	r.mu.Lock()
	r.curProc = nil
	r.mu.Unlock()

	code := 0
	if waitErr != nil {
		if ee, ok := waitErr.(*exec.ExitError); ok {
			code = ee.ExitCode()
		} else {
			code = -1
		}
	}
	if r.cancel.Load() && code != 0 {
		return code, "已被用户取消"
	}
	if waitErr != nil && code != 0 {
		return code, fmt.Sprintf("exit=%d", code)
	}
	return code, ""
}

// Cancel 取消当前 run。
func (e *Engine) Cancel() error {
	e.mu.Lock()
	r := e.cur
	e.mu.Unlock()
	if r == nil {
		return fmt.Errorf("当前没有运行中的部署任务")
	}
	r.cancel.Store(true)
	r.mu.Lock()
	r.Status = "cancelled"
	r.mu.Unlock()
	logx.AddSource("info", "deploy", "已请求取消部署任务: "+r.ID)
	return nil
}

// Current 当前运行中的 run（无则 nil）。
func (e *Engine) Current() *Run {
	e.mu.Lock()
	defer e.mu.Unlock()
	return e.cur
}

// Recent 从账本读最近 n 条完成的 run。
func (e *Engine) Recent(n int) []RunView {
	e.mu.Lock()
	defer e.mu.Unlock()
	if n <= 0 {
		n = 20
	}
	if len(e.history) > n {
		return e.history[len(e.history)-n:]
	}
	return append([]RunView{}, e.history...)
}

func (r *Run) stageState(id string) string {
	r.mu.Lock()
	defer r.mu.Unlock()
	for i := range r.Stages {
		if r.Stages[i].ID == id {
			return r.Stages[i].Status
		}
	}
	return ""
}

func (r *Run) stageDur(id string) int64 {
	r.mu.Lock()
	defer r.mu.Unlock()
	for i := range r.Stages {
		if r.Stages[i].ID == id {
			return r.Stages[i].DurSec
		}
	}
	return 0
}

func contains(list []string, s string) bool {
	for _, v := range list {
		if v == s {
			return true
		}
	}
	return false
}

// scanLines 按 \r 或 \n 分行回调（兼容 PowerShell 进度行 \r）。
func scanLines(r io.Reader, fn func(string)) {
	sc := bufio.NewScanner(r)
	sc.Buffer(make([]byte, 0, 64*1024), 1024*1024)
	for sc.Scan() {
		line := strings.TrimRight(sc.Text(), "\r")
		if strings.TrimSpace(line) != "" {
			fn(line)
		}
	}
}

// stageEnv 合并继承环境与 stage 附加环境。
func stageEnv(extra map[string]string) []string {
	env := os.Environ()
	for k, v := range extra {
		env = append(env, k+"="+v)
	}
	return env
}

func fmtDur(sec int64) string {
	if sec < 60 {
		return fmt.Sprintf("%ds", sec)
	}
	return fmt.Sprintf("%dm%02ds", sec/60, sec%60)
}
