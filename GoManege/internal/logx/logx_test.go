package logx

import (
	"os"
	"path/filepath"
	"strings"
	"testing"
)

// 环形缓冲写满后必须覆盖最旧的，且 List 仍按时间倒序返回。
func TestRingWrapAround(t *testing.T) {
	r := NewRing(3)
	for _, m := range []string{"e1", "e2", "e3", "e4", "e5"} {
		r.Add("info", m)
	}

	got := r.List(10)
	if len(got) != 3 {
		t.Fatalf("容量 3 应只保留 3 条，实际 %d: %+v", len(got), got)
	}
	want := []string{"e5", "e4", "e3"}
	for i, w := range want {
		if got[i].Message != w {
			t.Errorf("第 %d 条应为 %q，实际 %q（倒序或覆盖逻辑错误）", i, w, got[i].Message)
		}
	}
}

func TestRingListLimits(t *testing.T) {
	r := NewRing(5)
	for i := 0; i < 3; i++ {
		r.Add("info", "x")
	}

	if got := r.List(2); len(got) != 2 {
		t.Errorf("List(2) 应返回 2 条，实际 %d", len(got))
	}
	if got := r.List(0); len(got) != 3 {
		t.Errorf("List(0) 应返回全部 3 条，实际 %d", len(got))
	}
	if got := r.List(-1); len(got) != 3 {
		t.Errorf("List(-1) 应返回全部 3 条，实际 %d", len(got))
	}
	if got := r.List(99); len(got) != 3 {
		t.Errorf("List 超过实际条数时应返回全部，实际 %d", len(got))
	}
	if got := NewRing(4).List(2); len(got) != 0 {
		t.Errorf("空缓冲应返回 0 条，实际 %d", len(got))
	}
}

func TestRingSourceAndLevel(t *testing.T) {
	r := NewRing(4)
	r.Add("warn", "来自面板")
	r.AddSource("error", "gateway", "来自网关")

	got := r.List(2)
	if got[0].Source != "gateway" || got[0].Level != "error" {
		t.Errorf("AddSource 字段丢失: %+v", got[0])
	}
	if got[1].Source != "panel" {
		t.Errorf("Add 的默认 source 应为 panel，实际 %q", got[1].Source)
	}
	if got[0].At == 0 {
		t.Error("时间戳未填充")
	}
}

// 全局缓冲：Add/List/Reset 走同一把锁，Reset 后必须清空。
func TestGlobalRingReset(t *testing.T) {
	Reset()
	Add("info", "a")
	Add("info", "b")

	if got := List(10); len(got) != 2 {
		t.Fatalf("全局缓冲应有 2 条，实际 %d", len(got))
	}
	if got := List(1); got[0].Message != "b" {
		t.Errorf("最新一条应为 b，实际 %q", got[0].Message)
	}

	Reset()
	if got := List(10); len(got) != 0 {
		t.Errorf("Reset 后应为空，实际 %d 条", len(got))
	}
}

func TestTailFile(t *testing.T) {
	dir := t.TempDir()
	path := filepath.Join(dir, "gw.log")
	content := "line1\nline2\nline3\n"
	if err := os.WriteFile(path, []byte(content), 0o600); err != nil {
		t.Fatal(err)
	}

	got, err := TailFile(path, 64)
	if err != nil {
		t.Fatalf("TailFile 失败: %v", err)
	}
	// 当前实现会丢弃读取窗口内的第一行（假设它可能被截断），
	// 因此小文件也会少首行——这是既有行为，改实现时需同步改此断言。
	if strings.Contains(got, "line1") {
		t.Errorf("首行应被丢弃（防截断），实际输出:\n%s", got)
	}
	if !strings.Contains(got, "line2") || !strings.Contains(got, "line3") {
		t.Errorf("后续行应保留，实际输出:\n%s", got)
	}
}

func TestTailFileMissing(t *testing.T) {
	if _, err := TailFile(filepath.Join(t.TempDir(), "nope.log"), 8); err == nil {
		t.Fatal("文件不存在时应返回错误")
	}
}

// maxKB<=0 时应回落到默认 256KB 而不是读不到内容。
func TestTailFileDefaultMaxKB(t *testing.T) {
	path := filepath.Join(t.TempDir(), "gw.log")
	if err := os.WriteFile(path, []byte("a\nb\n"), 0o600); err != nil {
		t.Fatal(err)
	}
	got, err := TailFile(path, 0)
	if err != nil {
		t.Fatalf("TailFile(0) 失败: %v", err)
	}
	if !strings.Contains(got, "b") {
		t.Errorf("默认 maxKB 应读到内容，实际 %q", got)
	}
}
