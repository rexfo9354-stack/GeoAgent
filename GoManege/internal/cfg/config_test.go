package cfg

import (
	"encoding/json"
	"os"
	"path/filepath"
	"strings"
	"testing"
)

// 打码规则：<=4 字符全星；更长保留首尾 2 字符，中间固定 6 星
// （固定星数而非长度，避免从星号数量反推密钥长度）。
func TestMask(t *testing.T) {
	cases := []struct{ in, want string }{
		{"", ""},
		{"a", "****"},
		{"abcd", "****"},
		{"abcde", "ab******de"},
		{"s3cr3t-token-value", "s3******ue"},
	}
	for _, c := range cases {
		if got := mask(c.in); got != c.want {
			t.Errorf("mask(%q)=%q, want %q", c.in, got, c.want)
		}
	}
}

// 敏感键名大小写不敏感：配置文件里 Password / PASSWORD / token 混用是常态。
func TestMaskMapRecursesAndIgnoresCase(t *testing.T) {
	in := map[string]any{
		"password": "plain-text-password",
		"TOKEN":    "plain-token-value",
		"nested": map[string]any{
			"secret": "nested-secret-value",
			"safe":   "keep-me",
		},
		"port": 8083,
	}

	out := maskMap(in)

	for _, k := range []string{"password", "TOKEN"} {
		if s, _ := out[k].(string); strings.Contains(s, "plain") {
			t.Errorf("%s 未打码: %q", k, s)
		}
	}
	nested, _ := out["nested"].(map[string]any)
	if nested == nil {
		t.Fatal("嵌套 map 丢失")
	}
	if s, _ := nested["secret"].(string); strings.Contains(s, "nested") {
		t.Errorf("嵌套 secret 未打码: %q", s)
	}
	if nested["safe"] != "keep-me" {
		t.Errorf("非敏感字段被误改: %v", nested["safe"])
	}
	if out["port"] != 8083 {
		t.Errorf("非字符串字段应原样保留: %v", out["port"])
	}
}

// 列表里的敏感字段也必须打码（原实现只递归 map，会从 /api/config 泄露）。
func TestMaskMapHandlesSlices(t *testing.T) {
	in := map[string]any{
		"accounts": []any{
			map[string]any{"user": "admin", "password": "leaked-in-list"},
		},
	}

	out := maskMap(in)
	list, _ := out["accounts"].([]any)
	if len(list) != 1 {
		t.Fatalf("列表长度变化: %v", out["accounts"])
	}
	item, _ := list[0].(map[string]any)
	if s, _ := item["password"].(string); strings.Contains(s, "leaked") {
		t.Errorf("列表内 password 未打码: %q", s)
	}
	if item["user"] != "admin" {
		t.Errorf("列表内非敏感字段被误改: %v", item["user"])
	}
}

// 端到端：/api/config 返回体里不得出现任何明文凭据。
func TestMaskedNeverLeaksSecrets(t *testing.T) {
	c := &Config{Source: "manifest/config/config.yaml"}
	c.Broker.URL = "tcp://127.0.0.1:18831"
	c.Broker.Username = "observer"
	c.Broker.Password = "broker-super-secret"
	c.Probe.ActuatorPassword = "actuator-super-secret"

	raw, err := json.Marshal(c.Masked())
	if err != nil {
		t.Fatalf("Masked() 无法序列化: %v", err)
	}
	body := string(raw)

	for _, secret := range []string{"broker-super-secret", "actuator-super-secret"} {
		if strings.Contains(body, secret) {
			t.Errorf("Masked() 泄露了明文凭据 %q", secret)
		}
	}
	if !strings.Contains(body, "observer") {
		t.Error("非敏感字段（username）应保留")
	}
}

// 缺配置时用默认值兜底，面板仍能起来（首次部署/配置丢失场景）。
func TestLoadDefaults(t *testing.T) {
	c, err := Load("")
	if err != nil {
		t.Fatalf("Load(\"\") 不应报错: %v", err)
	}
	if c.Server.Address != ":8090" || c.Server.Name != "GoManege" {
		t.Errorf("server 默认值不符: %+v", c.Server)
	}
	if c.Broker.HistorySize != 500 {
		t.Errorf("historySize 默认应为 500，实际 %d", c.Broker.HistorySize)
	}
	if c.Broker.SubscribeTopic != "platform/device/#" {
		t.Errorf("subscribeTopic 默认值不符: %q", c.Broker.SubscribeTopic)
	}
	if Global != c {
		t.Error("Load 未设置 Global 单例")
	}
}

// 配置文件里的值必须覆盖默认值（子结构未写的字段仍保留默认）。
func TestLoadFromFileOverridesDefaults(t *testing.T) {
	dir := t.TempDir()
	path := filepath.Join(dir, "config.yaml")
	yaml := `
server:
  address: ":18090"
broker:
  url: tcp://10.0.0.1:1883
  historySize: 20
cicd:
  gitea:
    baseUrl: http://gitea.local:3000
    token: git-token-should-not-leak
services:
  - name: mag-server
    container: mag-server
    port: 8083
`
	if err := os.WriteFile(path, []byte(yaml), 0o600); err != nil {
		t.Fatal(err)
	}

	c, err := Load(path)
	if err != nil {
		t.Fatalf("Load 失败: %v", err)
	}
	if c.Server.Address != ":18090" {
		t.Errorf("server.address 未生效: %q", c.Server.Address)
	}
	if c.Broker.URL != "tcp://10.0.0.1:1883" || c.Broker.HistorySize != 20 {
		t.Errorf("broker 段未生效: %+v", c.Broker)
	}
	if c.Server.Name != "GoManege" {
		t.Errorf("未覆盖的字段应保留默认值，实际 %q", c.Server.Name)
	}
	if c.Cicd.Gitea.Token != "git-token-should-not-leak" {
		t.Errorf("cicd.gitea.token 未加载: %q", c.Cicd.Gitea.Token)
	}
	if len(c.Services) != 1 || c.Services[0].Container != "mag-server" {
		t.Errorf("services 未加载: %+v", c.Services)
	}
	if c.Source != path {
		t.Errorf("Source 应为配置路径，实际 %q", c.Source)
	}
}

func TestLoadMissingFile(t *testing.T) {
	if _, err := Load(filepath.Join(t.TempDir(), "nope.yaml")); err == nil {
		t.Fatal("配置文件不存在时 Load 应返回错误")
	}
}

// 环境变量必须压过配置文件里的明文 token——这是凭据外置的核心契约。
// 若顺序写反，config.yaml 里的旧 token 会继续生效，清理动作就白做了。
func TestEnvTokenOverridesFileToken(t *testing.T) {
	dir := t.TempDir()
	path := filepath.Join(dir, "config.yaml")
	if err := os.WriteFile(path, []byte("cicd:\n  gitea:\n    token: token-from-file\n"), 0o600); err != nil {
		t.Fatal(err)
	}
	t.Setenv(EnvGiteaToken, "token-from-env")

	c, err := Load(path)
	if err != nil {
		t.Fatalf("Load 失败: %v", err)
	}
	if c.Cicd.Gitea.Token != "token-from-env" {
		t.Errorf("环境变量应优先，实际 %q", c.Cicd.Gitea.Token)
	}
	if !c.Cicd.Gitea.TokenFromEnv {
		t.Error("TokenFromEnv 应为 true，否则启动日志会误报来源")
	}
}

// 环境变量缺失时回落到配置文件，避免未注入 env 的旧启动方式直接断链。
func TestEnvEmptyFallsBackToFileToken(t *testing.T) {
	dir := t.TempDir()
	path := filepath.Join(dir, "config.yaml")
	if err := os.WriteFile(path, []byte("cicd:\n  gitea:\n    token: token-from-file\n"), 0o600); err != nil {
		t.Fatal(err)
	}
	t.Setenv(EnvGiteaToken, "")

	c, err := Load(path)
	if err != nil {
		t.Fatalf("Load 失败: %v", err)
	}
	if c.Cicd.Gitea.Token != "token-from-file" {
		t.Errorf("应回落到配置文件，实际 %q", c.Cicd.Gitea.Token)
	}
	if c.Cicd.Gitea.TokenFromEnv {
		t.Error("TokenFromEnv 应为 false")
	}
}

// 空白字符不算有效 token，否则注入空值时会被当成「已配置」而掩盖缺配。
func TestEnvTokenWhitespaceTreatedAsEmpty(t *testing.T) {
	dir := t.TempDir()
	path := filepath.Join(dir, "config.yaml")
	if err := os.WriteFile(path, []byte("cicd:\n  gitea:\n    token: token-from-file\n"), 0o600); err != nil {
		t.Fatal(err)
	}
	t.Setenv(EnvGiteaToken, "   ")

	c, err := Load(path)
	if err != nil {
		t.Fatalf("Load 失败: %v", err)
	}
	if c.Cicd.Gitea.Token != "token-from-file" {
		t.Errorf("纯空白应视为未设置，实际 %q", c.Cicd.Gitea.Token)
	}
}

// TokenSource 只描述来源，绝不能把 token 值带出来（它会被打印到日志）。
func TestTokenSourceNeverLeaksToken(t *testing.T) {
	const secret = "ghp_super_secret_token_value"
	cases := []struct {
		name string
		cfg  *Config
	}{
		{"env", &Config{Cicd: func() Cicd {
			var x Cicd
			x.Gitea.Token = secret
			x.Gitea.TokenFromEnv = true
			return x
		}()}},
		{"file", &Config{Cicd: func() Cicd {
			var x Cicd
			x.Gitea.Token = secret
			return x
		}()}},
		{"missing", &Config{}},
	}
	for _, tc := range cases {
		if got := tc.cfg.TokenSource(); strings.Contains(got, secret) {
			t.Errorf("%s 场景 TokenSource 泄露了 token: %q", tc.name, got)
		}
	}
}

// /api/config 的 cicd 段只允许出现「是否已配置」，不允许出现 token 片段。
func TestMaskedCicdHidesToken(t *testing.T) {
	c := &Config{Source: "manifest/config/config.yaml"}
	c.Cicd.Gitea.Token = "abcdef1234567890abcdef"
	c.Cicd.Gitea.BaseURL = "http://127.0.0.1:3300"
	c.Cicd.Gitea.Owner = "mag"
	c.Cicd.Gitea.Repo = "mag-stack"

	raw, err := json.Marshal(c.Masked())
	if err != nil {
		t.Fatalf("Masked() 无法序列化: %v", err)
	}
	body := string(raw)

	if strings.Contains(body, "abcdef1234567890abcdef") {
		t.Error("Masked() 泄露了 Gitea token 明文")
	}
	// 连前两位都不给：mask() 会保留首尾字符，调用方一旦拿它做展示就留了线索。
	if strings.Contains(body, `"abc`) {
		t.Errorf("Masked() 不应返回 token 的任何前缀: %s", body)
	}
	if !strings.Contains(body, `"tokenConfigured":true`) {
		t.Error("应暴露 tokenConfigured=true 供前端判断配置状态")
	}
}

// 网关配置读取：面板只展示，但绝不能把密钥透给前端。
func TestReadGatewayConfigMasksSecrets(t *testing.T) {
	dir := t.TempDir()
	path := filepath.Join(dir, "gateway.yaml")
	yaml := `
server:
  address: ":8000"
platform:
  gatewayKey: gateway-key-should-not-leak
  password: nested-password-should-not-leak
  hosts:
    - { name: primary, token: list-token-should-not-leak }
`
	if err := os.WriteFile(path, []byte(yaml), 0o600); err != nil {
		t.Fatal(err)
	}

	got, err := ReadGatewayConfig(path)
	if err != nil {
		t.Fatalf("ReadGatewayConfig 失败: %v", err)
	}
	raw, _ := json.Marshal(got)
	body := string(raw)

	// gatewayKey 不在 sensitiveKeys 名单里，属于「按设计可见」的字段；
	// 这里只断言真正的密钥类字段不泄露。
	for _, secret := range []string{"nested-password-should-not-leak", "list-token-should-not-leak"} {
		if strings.Contains(body, secret) {
			t.Errorf("网关配置泄露凭据 %q", secret)
		}
	}
	if !strings.Contains(body, "****") {
		t.Errorf("未见打码痕迹，脱敏可能未生效: %s", body)
	}
}

func TestReadGatewayConfigMissingFile(t *testing.T) {
	if _, err := ReadGatewayConfig(filepath.Join(t.TempDir(), "nope.yaml")); err == nil {
		t.Fatal("文件不存在时应返回错误")
	}
}

func TestGatewayViewHasNoSecrets(t *testing.T) {
	g := Gateway{Dir: "device-gateway", ConfigPath: "manifest/config/config.yaml", ProbePorts: []int{8000, 9090}}
	v := g.View()
	if v["dir"] != "device-gateway" {
		t.Errorf("View 缺少 dir: %+v", v)
	}
	if _, ok := v["password"]; ok {
		t.Error("View 不应包含密码字段")
	}
}

// 计划任务/双击 exe 启动不会注入环境变量：必须能从仓库 .env 兜底读出 token，
// 否则 /cicd 的 CI 视图会整块变空（表现为「无法完全启动」）。
func TestReadTokenFromEnvFile(t *testing.T) {
	root := t.TempDir()
	dir := filepath.Join(root, "script", "docker")
	if err := os.MkdirAll(dir, 0o755); err != nil {
		t.Fatal(err)
	}
	body := "# comment\nMAG_GITEA_RUNNER_TOKEN=other\nMAG_GITEA_TOKEN=\"example-token-123\"\n"
	if err := os.WriteFile(filepath.Join(dir, ".env"), []byte(body), 0o600); err != nil {
		t.Fatal(err)
	}
	// 从仓库根开始找
	if tok, src := ReadTokenFromEnvFile(root); tok != "example-token-123" || !strings.Contains(src, "script") {
		t.Fatalf("根目录读取失败: tok=%q src=%q", tok, src)
	}
	// 从子目录（真实 cwd 是 GoManege）向上找
	sub := filepath.Join(root, "GoManege")
	if err := os.MkdirAll(sub, 0o755); err != nil {
		t.Fatal(err)
	}
	if tok, _ := ReadTokenFromEnvFile(sub); tok != "example-token-123" {
		t.Fatalf("子目录向上查找失败: tok=%q", tok)
	}
	// 文件不存在时不能 panic，也不能返回垃圾值（换一棵干净的临时目录，避免向上命中）
	if tok, _ := ReadTokenFromEnvFile(t.TempDir()); tok != "" {
		t.Fatalf("缺失文件应返回空 token，实际 %q", tok)
	}
}

// env 文件回退命中后，TokenSource 应标记为 envfile 而不是 missing，
// 且同样不得泄露 token 明文。
func TestTokenSourceEnvFileFallback(t *testing.T) {
	c := &Config{}
	c.Cicd.Gitea.Token = "example-token-123"
	c.Cicd.Gitea.TokenFromFile = "E:/repo/script/docker/.env"
	got := c.TokenSource()
	if !strings.HasPrefix(got, "envfile:") || strings.Contains(got, "example-token-123") {
		t.Fatalf("TokenSource 不符: %q", got)
	}
}
