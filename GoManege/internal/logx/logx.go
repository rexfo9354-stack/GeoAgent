// Package logx 提供面板自身的事件环形日志与网关日志文件读取。
package logx

import (
	"bufio"
	"os"
	"sync"
	"time"
)

// Event 面板事件。
type Event struct {
	Level   string `json:"level"`
	Message string `json:"message"`
	At      int64  `json:"at"`
	Source  string `json:"source,omitempty"`
}

// Ring 线程安全环形事件缓冲。
type Ring struct {
	mu    sync.Mutex
	buf   []Event
	cap   int
	next  int
	count int
}

var (
	mu  sync.Mutex
	evs = NewRing(200)
)

// NewRing 创建环形缓冲。
func NewRing(cap int) *Ring {
	return &Ring{buf: make([]Event, cap), cap: cap}
}

// Add 追加一条事件（线程安全）。
func Add(level, message string) {
	mu.Lock()
	defer mu.Unlock()
	evs.Add(level, message)
}

// AddSource 追加一条带来源的事件。
func AddSource(level, source, message string) {
	mu.Lock()
	defer mu.Unlock()
	evs.AddSource(level, source, message)
}

// List 按时间倒序返回最近 n 条事件。
func List(n int) []Event {
	mu.Lock()
	defer mu.Unlock()
	return evs.List(n)
}

// Reset 清空事件缓冲。
func Reset() {
	mu.Lock()
	defer mu.Unlock()
	evs = NewRing(200)
}

func (r *Ring) Add(level, message string) {
	r.AddSource(level, "panel", message)
}

func (r *Ring) AddSource(level, source, message string) {
	r.buf[r.next] = Event{Level: level, Message: message, At: time.Now().UnixMilli(), Source: source}
	r.next = (r.next + 1) % r.cap
	if r.count < r.cap {
		r.count++
	}
}

// List 倒序返回（最新在前）。
func (r *Ring) List(n int) []Event {
	if n <= 0 || n > r.count {
		n = r.count
	}
	out := make([]Event, 0, n)
	for i := 0; i < n; i++ {
		idx := (r.next - 1 - i + r.count) % r.count
		if r.buf[idx].At == 0 {
			continue
		}
		out = append(out, r.buf[idx])
	}
	return out
}

// TailFile 返回文件末尾最多 maxKB 的内容（UTF-8 字符串）。
func TailFile(path string, maxKB int) (string, error) {
	if maxKB <= 0 {
		maxKB = 256
	}
	f, err := os.Open(path)
	if err != nil {
		return "", err
	}
	defer f.Close()
	st, err := f.Stat()
	if err != nil {
		return "", err
	}
	chunk := int64(maxKB * 1024)
	start := st.Size() - chunk
	if start < 0 {
		start = 0
	}
	if _, err := f.Seek(start, 0); err != nil {
		return "", err
	}
	// 丢弃第一行可能被截断的部分
	sc := bufio.NewScanner(f)
	sc.Buffer(make([]byte, 64*1024), 1024*1024)
	first := true
	var out []byte
	for sc.Scan() {
		line := sc.Bytes()
		if first {
			first = false
			continue
		}
		out = append(out, line...)
		out = append(out, '\n')
	}
	return string(out), sc.Err()
}