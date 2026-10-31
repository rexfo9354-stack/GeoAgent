package gwconfig

import "testing"

// 密钥取值优先级：env 覆盖 config。拆键（阶段0）的目的就是让运维能轮换单向密钥
// 而不动配置文件，所以 env 必须赢。
func TestIngestKeyEnvOverridesConfig(t *testing.T) {
	t.Setenv("MAG_GW_INGEST_KEY", "from-env")
	if got := IngestKey("from-config"); got != "from-env" {
		t.Errorf("IngestKey()=%q, want from-env（env 应覆盖 config）", got)
	}
}

func TestIngestKeyFallsBackToConfig(t *testing.T) {
	t.Setenv("MAG_GW_INGEST_KEY", "")
	if got := IngestKey("legacy-key"); got != "legacy-key" {
		t.Errorf("env 为空时应回落到 config，实际 %q", got)
	}
}

// 两者皆空返回空串：调用方据此走旧行为（回传不带头 / 派单不验签），不能 panic。
func TestIngestKeyBothEmpty(t *testing.T) {
	t.Setenv("MAG_GW_INGEST_KEY", "")
	if got := IngestKey(""); got != "" {
		t.Errorf("两者皆空应返回空串，实际 %q", got)
	}
}

func TestDispatchKeyEnvOverridesConfig(t *testing.T) {
	t.Setenv("MAG_GW_DISPATCH_KEY", "dispatch-env")
	if got := DispatchKey("legacy-key"); got != "dispatch-env" {
		t.Errorf("DispatchKey()=%q, want dispatch-env", got)
	}
}

func TestDispatchKeyFallsBackToConfig(t *testing.T) {
	t.Setenv("MAG_GW_DISPATCH_KEY", "")
	if got := DispatchKey("legacy-key"); got != "legacy-key" {
		t.Errorf("env 为空时应回落到 config，实际 %q", got)
	}
}

// 两个方向键必须互相独立：设置回传键不得影响派单键（这是拆键的核心约束，
// 混用会导致「回传能用、派单验签失败」这种极难定位的问题）。
func TestKeysAreIndependent(t *testing.T) {
	t.Setenv("MAG_GW_INGEST_KEY", "ingest-only")
	t.Setenv("MAG_GW_DISPATCH_KEY", "")

	if got := IngestKey("cfg"); got != "ingest-only" {
		t.Errorf("IngestKey()=%q, want ingest-only", got)
	}
	if got := DispatchKey("cfg"); got != "cfg" {
		t.Errorf("派单键不应受回传键影响，DispatchKey()=%q, want cfg", got)
	}
}
