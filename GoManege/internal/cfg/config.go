// Package cfg 负责加载面板自身配置，并读取被管理的 device-gateway 配置（只读+打码）。
package cfg

import (
	"os"
	"path/filepath"
	"strings"

	"gopkg.in/yaml.v3"
)

// Probe 其它平台服务探活配置（仅展示）。
type Probe struct {
	Java             string `yaml:"java"`
	Frontend         string `yaml:"frontend"`
	MQTT             string `yaml:"mqtt"`
	MySQL            string `yaml:"mysql"`
	Redis            string `yaml:"redis"`
	ActuatorUser     string `yaml:"actuatorUser"`
	ActuatorPassword string `yaml:"actuatorPassword"`
}

// Java Java 平台(RuoYi)启停控制与日志配置。
type Java struct {
	LogOut  string   `yaml:"logOut"`
	LogErr  string   `yaml:"logErr"`
	Jar     string   `yaml:"jar"`
	Dir     string   `yaml:"dir"`
	JavaExe string   `yaml:"javaExe"`
	Args    []string `yaml:"args"`
	Port    int      `yaml:"port"`
}

// Vue Vue 管理台启停控制配置。
type Vue struct {
	Dir      string   `yaml:"dir"`
	Exe      string   `yaml:"exe"`
	Args     []string `yaml:"args"`
	Log      string   `yaml:"log"`
	Port     int      `yaml:"port"`
	ProbeURL string   `yaml:"probeUrl"`
}

// DockerCtl docker 容器启停控制配置。
type DockerCtl struct {
	Containers []string `yaml:"containers"`
}

// Service 一个微服务的展示与启动项。状态来自容器健康检查，不探测宿主机端口。
type Service struct {
	Name      string `yaml:"name"`
	Title     string `yaml:"title"`
	Container string `yaml:"container"`
	Port      int    `yaml:"port"`
	Role      string `yaml:"role"`
	Group     string `yaml:"group"`
}

// Gateway 设备网关(Go 业务)管理配置。
type Gateway struct {
	Dir        string   `yaml:"dir"`
	ConfigPath string   `yaml:"configPath"`
	Log        string   `yaml:"log"`
	GoExe      string   `yaml:"goExe"`
	RunArgs    []string `yaml:"runArgs"`
	ProbePorts []int    `yaml:"probePorts"`
}

// Broker MQTT 观察者配置。
type Broker struct {
	URL            string `yaml:"url"`
	Username       string `yaml:"username"`
	Password       string `yaml:"password"`
	ClientID       string `yaml:"clientId"`
	SubscribeTopic string `yaml:"subscribeTopic"`
	HistorySize    int    `yaml:"historySize"`
}

// Server 面板自身 HTTP 服务配置。
type Server struct {
	Address string `yaml:"address"`
	Name    string `yaml:"name"`
}

// Cicd CI/CD 流水线监控配置。
type Cicd struct {
	History string `yaml:"history"` // deploy_history.jsonl 路径（相对或绝对）
	Gitea   struct {
		BaseURL string `yaml:"baseUrl"` // Gitea API 基址（可选，留空时跳过 Actions 拉取）
		Token   string `yaml:"token"`   // Gitea 个人 Access Token（只读）；建议留空，改用 MAG_GITEA_TOKEN
		Owner   string `yaml:"owner"`
		Repo    string `yaml:"repo"`

		// TokenFromEnv 记录 token 是否来自环境变量（仅用于启动日志判断，不落 yaml）。
		TokenFromEnv bool `yaml:"-"`
		// TokenFromFile 记录 token 回退读取到的 .env 路径（环境变量没注入时的兜底）。
		TokenFromFile string `yaml:"-"`
	} `yaml:"gitea"`
}

// EnvGiteaToken 承载 Gitea Access Token 的环境变量名。
const EnvGiteaToken = "MAG_GITEA_TOKEN"

// TokenSource 返回 token 的来源，用于启动日志（永不返回 token 本身）。
func (c *Config) TokenSource() string {
	switch {
	case c.Cicd.Gitea.TokenFromEnv:
		return "env:" + EnvGiteaToken
	case c.Cicd.Gitea.TokenFromFile != "":
		return "envfile:" + c.Cicd.Gitea.TokenFromFile
	case c.Cicd.Gitea.Token != "":
		return "file（明文，建议迁移到 " + EnvGiteaToken + "）"
	default:
		return "missing"
	}
}

// Config 面板总配置。
type Config struct {
	Server  Server     `yaml:"server"`
	Gateway Gateway    `yaml:"gateway"`
	Broker  Broker     `yaml:"broker"`
	Probe   Probe      `yaml:"probe"`
	Java     Java       `yaml:"java"`
	Vue      Vue        `yaml:"vue"`
	Docker   DockerCtl  `yaml:"docker"`
	Services []Service  `yaml:"services"`
	Cicd     Cicd       `yaml:"cicd"`

	// 加载来源（用于展示）
	Source string `yaml:"-"`
}

// Global 全局面板配置（启动时初始化）。
var Global *Config

// Load 读取 yaml 配置并填充默认值。
func Load(path string) (*Config, error) {
	c := &Config{Source: path}
	// 默认值
	c.Server.Address = ":8090"
	c.Server.Name = "GoManege"
	c.Gateway.Dir = "."
	c.Broker.URL = "tcp://127.0.0.1:18831"
	c.Broker.ClientID = "gomanege-observer"
	c.Broker.SubscribeTopic = "platform/device/#"
	c.Broker.HistorySize = 500
	c.Probe.Java = "http://127.0.0.1:8083"
	c.Probe.Frontend = "http://127.0.0.1:8092"
	c.Probe.MQTT = "tcp://127.0.0.1:18831"
	c.Probe.MySQL = "127.0.0.1:3306"
	c.Probe.Redis = "127.0.0.1:6379"
	c.Probe.ActuatorUser = ""
	c.Probe.ActuatorPassword = ""
	c.Java.LogOut = "E:/项目/地磁/logs/mag8083.out.log"
	c.Java.LogErr = "E:/项目/地磁/logs/mag8083.err.log"
	c.Java.Jar = "E:/项目/地磁/mag-v2/backend/mag-boot/target/mag-server.jar"
	c.Java.Dir = "E:/项目/地磁/mag-v2/backend"
	c.Java.Args = []string{}
	c.Java.Port = 8083
	c.Vue.Dir = "E:/项目/地磁/mag-v2/web"
	c.Vue.Exe = "npm"
	c.Vue.Args = []string{"run", "dev"}
	c.Vue.Log = "E:/项目/地磁/logs/vue5199.out.log"
	c.Vue.Port = 5199
	c.Vue.ProbeURL = "http://127.0.0.1:5199"
	c.Docker.Containers = []string{"ruoyi-mysql", "ruoyi-redis", "mqtt-broker", "mag-postgis", "geoserver", "mag-server", "mag-front"}
	c.Cicd.History = "script/docker/deploy_history.jsonl"
	c.Cicd.Gitea.BaseURL = "http://127.0.0.1:3300"

	if path == "" {
		c.applyEnvOverrides()
		Global = c
		return c, nil
	}
	data, err := os.ReadFile(path)
	if err != nil {
		return nil, err
	}
	if err := yaml.Unmarshal(data, c); err != nil {
		return nil, err
	}
	c.applyEnvOverrides()
	Global = c
	return c, nil
}

// applyEnvOverrides 用环境变量覆盖敏感配置项。
//
// 凭据不应落在被 git 跟踪的 config.yaml 里：MAG_GITEA_TOKEN 非空时优先生效，
// 配置文件中的 token 因此可以留空，仓库里就不含任何真实的 Gitea 密钥。
// 保留「配置文件兜底」是为了兼容尚未注入环境变量的旧启动方式，不制造断链。
func (c *Config) applyEnvOverrides() {
	if v := strings.TrimSpace(os.Getenv(EnvGiteaToken)); v != "" {
		c.Cicd.Gitea.Token = v
		c.Cicd.Gitea.TokenFromEnv = true
	}
	// 兜底：计划任务 / 双击 exe 启动时不会注入环境变量，直接读仓库的
	// script/docker/.env（该文件已 gitignore），否则 /cicd 的 CI 视图会整块空掉。
	if c.Cicd.Gitea.Token == "" {
		wd, err := os.Getwd()
		if err == nil {
			if v, src := ReadTokenFromEnvFile(wd); v != "" {
				c.Cicd.Gitea.Token = v
				c.Cicd.Gitea.TokenFromFile = src
			}
		}
	}
	// MQTT 观察器凭据：broker 已启用认证（mosquitto passwd + ACL），
	// 优先取环境变量，缺省回退读仓库 .env 的网关服务账号，与 device-gateway 同源。
	if v := strings.TrimSpace(os.Getenv("MAG_MQTT_USERNAME")); v != "" {
		c.Broker.Username = v
	}
	if v := strings.TrimSpace(os.Getenv("MAG_MQTT_PASSWORD")); v != "" {
		c.Broker.Password = v
	}
	if c.Broker.Password == "" {
		if wd, err := os.Getwd(); err == nil {
			if v, _ := readEnvFileKey(wd, "MAG_MQTT_GATEWAY_PASSWORD"); v != "" {
				c.Broker.Username = "device-gateway"
				c.Broker.Password = v
			}
		}
	}
}

// ReadTokenFromEnvFile 从 startDir 向上最多 6 层查找 script/docker/.env 并取 MAG_GITEA_TOKEN。
// 返回 (token, 命中的文件路径)；找不到 token 时 token 为空。
func ReadTokenFromEnvFile(startDir string) (string, string) {
	return readEnvFileKey(startDir, EnvGiteaToken)
}

// readEnvFileKey 从 startDir 向上最多 6 层查找 script/docker/.env 并取指定键。
// 返回 (值, 命中的文件路径)；找不到时值与路径均为空。
func readEnvFileKey(startDir, key string) (string, string) {
	dir := startDir
	for i := 0; i < 6; i++ {
		if dir == "" {
			break
		}
		p := filepath.Join(dir, "script", "docker", ".env")
		if data, err := os.ReadFile(p); err == nil {
			for _, line := range strings.Split(string(data), "\n") {
				line = strings.TrimSpace(strings.TrimPrefix(line, "\ufeff"))
				if line == "" || strings.HasPrefix(line, "#") {
					continue
				}
				k, v, ok := strings.Cut(line, "=")
				if !ok || strings.TrimSpace(k) != key {
					continue
				}
				if v = strings.Trim(strings.TrimSpace(v), `"'`); v != "" {
					return v, p
				}
			}
			return "", p
		}
		parent := filepath.Dir(dir)
		if parent == dir {
			break
		}
		dir = parent
	}
	return "", ""
}

// Masked 返回脱敏后的配置视图（用于 /api/config）。
func (c *Config) Masked() map[string]any {
	return map[string]any{
		"server":  c.Server,
		"gateway": c.Gateway.View(),
		"java": map[string]any{
			"logOut":  c.Java.LogOut,
			"logErr":  c.Java.LogErr,
			"jar":     c.Java.Jar,
			"dir":     c.Java.Dir,
			"javaExe": c.Java.JavaExe,
			"args":    c.Java.Args,
			"port":    c.Java.Port,
		},
		"vue": map[string]any{
			"dir":      c.Vue.Dir,
			"exe":      c.Vue.Exe,
			"args":     c.Vue.Args,
			"log":      c.Vue.Log,
			"port":     c.Vue.Port,
			"probeUrl": c.Vue.ProbeURL,
		},
		"docker": map[string]any{
			"containers": c.Docker.Containers,
		},
		"broker": map[string]any{
			"url":             c.Broker.URL,
			"username":        c.Broker.Username,
			"password":        mask(c.Broker.Password),
			"clientId":        c.Broker.ClientID,
			"subscribeTopic":  c.Broker.SubscribeTopic,
			"history_size_cap": c.Broker.HistorySize,
		},
		// 直接透传 Probe 会把 actuator 口令明文吐给 /api/config。
		// 前端只用它做展示，探活是服务端自己带凭据发起的，故此处打码即可。
		"probe": map[string]any{
			"java":             c.Probe.Java,
			"frontend":         c.Probe.Frontend,
			"mqtt":             c.Probe.MQTT,
			"mysql":            c.Probe.MySQL,
			"redis":            c.Probe.Redis,
			"actuatorUser":     c.Probe.ActuatorUser,
			"actuatorPassword": mask(c.Probe.ActuatorPassword),
		},
		// cicd 段只暴露 token 是否存在及其来源，不返回任何片段。
		// 前端拿它判断「要不要提示去配 MAG_GITEA_TOKEN」，无需看到 token 本身。
		"cicd": map[string]any{
			"history": c.Cicd.History,
			"gitea": map[string]any{
				"baseUrl":         c.Cicd.Gitea.BaseURL,
				"owner":           c.Cicd.Gitea.Owner,
				"repo":            c.Cicd.Gitea.Repo,
				"tokenConfigured": c.Cicd.Gitea.Token != "",
				"tokenSource":     c.TokenSource(),
			},
		},
		"source": c.Source,
	}
}

// View 网关管理段脱敏视图。
func (g Gateway) View() map[string]any {
	return map[string]any{
		"dir":          g.Dir,
		"configPath":   g.ConfigPath,
		"log":          g.Log,
		"goExe":        g.GoExe,
		"runArgs":      g.RunArgs,
		"probePorts":   g.ProbePorts,
	}
}

// ReadGatewayConfig 读取 device-gateway 配置并递归打码敏感字段。
func ReadGatewayConfig(path string) (map[string]any, error) {
	data, err := os.ReadFile(path)
	if err != nil {
		return nil, err
	}
	var raw map[string]any
	if err := yaml.Unmarshal(data, &raw); err != nil {
		return nil, err
	}
	return maskMap(raw), nil
}

var sensitiveKeys = map[string]bool{
	"password": true, "passwd": true, "token": true, "secret": true, "pwd": true,
}

func maskMap(m map[string]any) map[string]any {
	out := make(map[string]any, len(m))
	for k, v := range m {
		if sensitiveKeys[strings.ToLower(k)] {
			out[k] = mask(toString(v))
			continue
		}
		out[k] = maskValue(v)
	}
	return out
}

// maskValue 递归处理嵌套结构。
//
// 列表也要进：maskMap 原先只递归 map，写成 [{password: xxx}] 的配置会原样透出到
// /api/config（面板前端可见），是个静默的凭据泄露口子。
func maskValue(v any) any {
	switch t := v.(type) {
	case map[string]any:
		return maskMap(t)
	case map[any]any:
		mm := make(map[string]any, len(t))
		for kk, vv := range t {
			mm[toString(kk)] = vv
		}
		return maskMap(mm)
	case []any:
		out := make([]any, len(t))
		for i, e := range t {
			out[i] = maskValue(e)
		}
		return out
	default:
		return v
	}
}

func mask(s string) string {
	if s == "" {
		return ""
	}
	if len(s) <= 4 {
		return "****"
	}
	return s[:2] + strings.Repeat("*", 6) + s[len(s)-2:]
}

func toString(v any) string {
	switch t := v.(type) {
	case string:
		return t
	case nil:
		return ""
	default:
		return ""
	}
}