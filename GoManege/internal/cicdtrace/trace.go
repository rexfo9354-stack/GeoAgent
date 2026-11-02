// Package cicdtrace 把仓库最新一次提交收成 CI/CD 拓扑要高亮的模块和闸门。
// 服务名单与 scripts/resolve_release_services.ps1 保持一致。
package cicdtrace

import (
	"context"
	"os/exec"
	"strings"
	"time"
)

// Trace 是面板拓扑的一次提交引导。
type Trace struct {
	Available bool     `json:"available"`
	Reason    string   `json:"reason,omitempty"`
	SHA       string   `json:"sha,omitempty"`
	Short     string   `json:"short,omitempty"`
	Subject   string   `json:"subject,omitempty"`
	Branch    string   `json:"branch,omitempty"`
	Deploy    bool     `json:"deploy"`
	FileCount int      `json:"fileCount"`
	Files     []string `json:"files,omitempty"`
	Services  []string `json:"services"`
	Jobs      []string `json:"jobs"`
	Modules   []string `json:"modules"`
}

// ResolveServices 按路径前缀收成要重建的应用服务。
func ResolveServices(files []string) []string {
	java := []string{
		"mag-server", "mag-product-worker", "mag-telemetry-worker",
		"mag-mission-service", "mag-device-service", "mag-spatial-service",
		"mag-alarm-service", "mag-product-service", "mag-stream-service",
		"mag-agent-service", "mag-mcp-server", "mag-knowledge-service", "mag-model-gateway",
	}
	rules := []struct {
		prefix   string
		services []string
	}{
		{"mag-v2/backend/mag-boot/", []string{"mag-server"}},
		{"mag-v2/backend/mag-module-agent/", []string{"mag-server", "mag-agent-service", "mag-model-gateway"}},
		{"mag-v2/backend/mag-module-workflow/", []string{"mag-server"}},
		{"mag-v2/backend/mag-module-system/", []string{"mag-server"}},
		{"mag-v2/backend/mag-module-system-api/", []string{"mag-server"}},
		{"mag-v2/backend/mag-module-biz/", []string{"mag-server"}},
		{"mag-v2/backend/mag-module-openapi/", []string{"mag-server"}},
		{"mag-v2/backend/mag-module-device/", []string{"mag-server", "mag-device-service"}},
		{"mag-v2/backend/mag-module-mission/", []string{"mag-server", "mag-mission-service"}},
		{"mag-v2/backend/mag-module-alarm/", []string{"mag-server", "mag-alarm-service"}},
		{"mag-v2/backend/mag-module-spatial/", []string{"mag-server", "mag-spatial-service"}},
		{"mag-v2/backend/mag-module-product/", []string{"mag-server", "mag-product-service", "mag-product-worker"}},
		{"mag-v2/backend/mag-module-stream/", []string{"mag-server", "mag-stream-service", "mag-telemetry-worker"}},
		{"mag-v2/backend/mag-device-service/", []string{"mag-device-service"}},
		{"mag-v2/backend/mag-mission-service/", []string{"mag-mission-service"}},
		{"mag-v2/backend/mag-alarm-service/", []string{"mag-alarm-service"}},
		{"mag-v2/backend/mag-spatial-service/", []string{"mag-spatial-service"}},
		{"mag-v2/backend/mag-product-service/", []string{"mag-product-service"}},
		{"mag-v2/backend/mag-product-worker/", []string{"mag-product-worker"}},
		{"mag-v2/backend/mag-stream-service/", []string{"mag-stream-service"}},
		{"mag-v2/backend/mag-telemetry-worker/", []string{"mag-telemetry-worker"}},
		{"mag-v2/backend/mag-agent-service/", []string{"mag-agent-service", "mag-model-gateway"}},
		{"mag-v2/backend/mag-mcp-server/", []string{"mag-mcp-server"}},
		{"mag-v2/backend/mag-knowledge-service/", []string{"mag-knowledge-service"}},
		{"mag-v2/backend/mag-model-gateway/", []string{"mag-model-gateway", "mag-agent-service"}},
		{"mag-v2/web/", []string{"mag-front"}},
		{"device-gateway/", []string{"device-gateway"}},
		{"algo/ppigrf/", []string{"mag-algo-ppigrf"}},
		{"script/docker/Dockerfile.mag-front", []string{"mag-front"}},
		{"script/docker/nginx/", []string{"mag-front"}},
	}
	found := make([]string, 0)
	has := map[string]bool{}
	add := func(name string) {
		if has[name] {
			return
		}
		has[name] = true
		found = append(found, name)
	}
	for _, raw := range files {
		path := strings.TrimSpace(strings.ReplaceAll(raw, "\\", "/"))
		if path == "" {
			continue
		}
		shared := strings.HasPrefix(path, "mag-v2/backend/mag-common/") ||
			strings.HasPrefix(path, "mag-v2/backend/mag-infra/") ||
			strings.HasPrefix(path, "mag-v2/backend/mag-security/") ||
			strings.HasPrefix(path, "mag-v2/backend/mag-module-domain-api/") ||
			strings.HasPrefix(path, "mag-v2/backend/mag-module-remote/") ||
			path == "mag-v2/backend/pom.xml"
		if shared {
			for _, name := range java {
				add(name)
			}
			continue
		}
		for _, rule := range rules {
			if strings.HasPrefix(path, rule.prefix) {
				for _, name := range rule.services {
					add(name)
				}
			}
		}
	}
	if has["mag-server"] {
		ordered := []string{"mag-server"}
		for _, name := range found {
			if name != "mag-server" {
				ordered = append(ordered, name)
			}
		}
		return ordered
	}
	return found
}

// CIJobs 返回这次提交会真正编译到的闸门：backend、frontend、go。
func CIJobs(files []string) []string {
	var backend, frontend, golang bool
	for _, raw := range files {
		path := strings.TrimSpace(strings.ReplaceAll(raw, "\\", "/"))
		switch {
		case strings.HasPrefix(path, "mag-v2/backend/"):
			backend = true
		case strings.HasPrefix(path, "mag-v2/web/") || strings.HasPrefix(path, "script/docker/nginx/") || path == "script/docker/Dockerfile.mag-front":
			frontend = true
		case strings.HasPrefix(path, "device-gateway/") || strings.HasPrefix(path, "GoManege/"):
			golang = true
		}
	}
	out := make([]string, 0, 3)
	if backend {
		out = append(out, "backend")
	}
	if frontend {
		out = append(out, "frontend")
	}
	if golang {
		out = append(out, "go")
	}
	return out
}

// Modules 是拓扑上要点亮的模块节点：发布服务，再加上只走 go 闸门的 GoManege。
func Modules(files []string, services []string) []string {
	out := append([]string{}, services...)
	hasPanel := false
	for _, raw := range files {
		path := strings.TrimSpace(strings.ReplaceAll(raw, "\\", "/"))
		if strings.HasPrefix(path, "GoManege/") {
			hasPanel = true
			break
		}
	}
	if hasPanel {
		out = append(out, "GoManege")
	}
	return out
}

// WillDeploy 与 ci.yml 一致：main 或 v* tag 才会进入 deploy。
func WillDeploy(branch string, tags []string) bool {
	if branch == "main" {
		return true
	}
	for _, tag := range tags {
		if strings.HasPrefix(strings.TrimSpace(tag), "v") {
			return true
		}
	}
	return false
}

// ReadHead 读取 root 仓库 HEAD。合并提交用相对第一父提交的差异，这样能看到合进来的文件。
func ReadHead(root string) (Trace, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 4*time.Second)
	defer cancel()
	sha, err := git(ctx, root, "rev-parse", "HEAD")
	if err != nil {
		return Trace{Available: false, Reason: "git rev-parse 失败"}, err
	}
	branch, _ := git(ctx, root, "rev-parse", "--abbrev-ref", "HEAD")
	subject, _ := git(ctx, root, "log", "-1", "--pretty=%s")
	tagOut, _ := git(ctx, root, "tag", "--points-at", "HEAD")
	var tags []string
	if tagOut != "" {
		tags = strings.Split(tagOut, "\n")
	}
	parents, _ := git(ctx, root, "rev-list", "--parents", "-n", "1", "HEAD")
	fields := strings.Fields(parents)
	var fileOut string
	if len(fields) >= 3 {
		fileOut, err = git(ctx, root, "diff", "--name-only", fields[1], sha)
	} else {
		fileOut, err = git(ctx, root, "diff-tree", "--no-commit-id", "--name-only", "-r", sha)
	}
	if err != nil {
		return Trace{Available: false, Reason: "读取提交文件失败", SHA: sha}, err
	}
	var files []string
	if fileOut != "" {
		files = strings.Split(fileOut, "\n")
	}
	services := ResolveServices(files)
	jobs := CIJobs(files)
	modules := Modules(files, services)
	shown := files
	if len(shown) > 40 {
		shown = shown[:40]
	}
	short := sha
	if len(short) > 7 {
		short = short[:7]
	}
	if services == nil {
		services = []string{}
	}
	if jobs == nil {
		jobs = []string{}
	}
	if modules == nil {
		modules = []string{}
	}
	return Trace{
		Available: true,
		SHA:       sha,
		Short:     short,
		Subject:   subject,
		Branch:    branch,
		Deploy:    WillDeploy(branch, tags),
		FileCount: len(files),
		Files:     shown,
		Services:  services,
		Jobs:      jobs,
		Modules:   modules,
	}, nil
}

func git(ctx context.Context, root string, args ...string) (string, error) {
	cmd := exec.CommandContext(ctx, "git", append([]string{"-C", root}, args...)...)
	out, err := cmd.Output()
	if err != nil {
		return "", err
	}
	return strings.TrimSpace(string(out)), nil
}
