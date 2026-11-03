package deploy

import (
	"fmt"
	"os"
	"path/filepath"
	"runtime"
)

// Stage 流水线阶段：一条白名单命令。
type Stage struct {
	ID         string            `json:"id"`
	Name       string            `json:"name"`
	Cmd        []string          `json:"cmd"`
	Dir        string            `json:"dir,omitempty"` // 相对仓库根；空 = 仓库根
	Env        map[string]string `json:"env,omitempty"`
	TimeoutMin int               `json:"timeoutMin,omitempty"`
	Note       string            `json:"note,omitempty"`
}

// Pipeline 一条完整部署流水线（按平台分组）。
type Pipeline struct {
	ID       string  `json:"id"`
	Title    string  `json:"title"`
	Desc     string  `json:"desc,omitempty"`
	Platform string  `json:"platform"` // windows / linux
	Stages   []Stage `json:"stages"`
}

// psWin 组装 Windows PowerShell 调用（-NoProfile 防环境注入，Bypass 允许本地脚本）。
func psWin(script string) []string {
	return []string{"powershell", "-NoProfile", "-ExecutionPolicy", "Bypass", "-File", script}
}

// All 返回全部流水线定义（对齐 2026-11 最新部署方式）。
// Windows 侧：后端 mvnw package → 前端 vite build → export_bundle 导出 → stack_up/health。
// Linux 侧：pack_front.sh dist 外置发布 → wsl_linux_prod.sh 起栈 → wsl_restore_data.sh 回灌 → stack_health.sh。
func All() []Pipeline {
	return []Pipeline{
		{
			ID: "win-build", Title: "构建与打包", Platform: "windows",
			Desc: "后端 mvnw package（boot + agent-service）→ 前端 vite build + tar.gz",
			Stages: []Stage{
				{
					ID: "backend-build", Name: "后端构建 (mvnw package)",
					Cmd: psWin("scripts/build_mag_backend.ps1"), TimeoutMin: 45,
					Note: "产出 mag-v2/backend/*/target/*.jar；改代码必须先 package 再 build 镜像，否则镜像吃旧 jar",
				},
				{
					ID: "front-build", Name: "前端构建 (vite build)",
					Cmd: []string{"bash", "scripts/pack_front.sh"}, TimeoutMin: 20,
					Note: "vue-tsc + vite build → dist-pkg/mag-front-*.tar.gz；需 Git Bash 与 Node >= 20",
				},
			},
		},
		{
			ID: "win-export", Title: "离线导出包", Platform: "windows",
			Desc: "导出镜像 + DB dump + 数据面到导出目录（供 Linux 离线还原）",
			Stages: []Stage{
				{
					ID: "export-bundle", Name: "导出离线包 (export_bundle)",
					Cmd: psWin("scripts/export_bundle.ps1"), TimeoutMin: 90,
					Note: "docker save 全部镜像 + mysqldump/pg_dump + 数据面回放文件",
				},
			},
		},
		{
			ID: "win-stack", Title: "起栈与体检", Platform: "windows",
			Desc: "Windows 本地栈起停 + 健康检查",
			Stages: []Stage{
				{
					ID: "stack-up", Name: "起栈 (stack_up)",
					Cmd: psWin("scripts/stack_up.ps1"), TimeoutMin: 20,
				},
				{
					ID: "stack-health", Name: "健康体检 (stack_health)",
					Cmd: psWin("scripts/stack_health.ps1"), TimeoutMin: 10,
					Note: "PASS=N FAIL=0 视为全绿",
				},
			},
		},
		{
			ID: "win-governance", Title: "治理检查", Platform: "windows",
			Desc: "阶段 4 运行治理验收（HTTPS 入口 / 计量 / Provider DB 化 / 检索评测）",
			Stages: []Stage{
				{
					ID: "phase4-check", Name: "治理验收 (phase4_governance_check)",
					Cmd: psWin("scripts/phase4_governance_check.ps1"), TimeoutMin: 10,
				},
			},
		},
		{
			ID: "linux-front", Title: "前端发布（dist 外置）", Platform: "linux",
			Desc: "vite build → 解压到 /opt/mag-stack/frontend/dist（bind 挂载即生效，免重建镜像）",
			Stages: []Stage{
				{
					ID: "front-build", Name: "前端构建 (vite build)",
					Cmd: []string{"bash", "scripts/pack_front.sh"}, TimeoutMin: 20,
					Note: "需 node >= 20 与 bash",
				},
				{
					ID: "front-deploy", Name: "发布到前端目录 (--local-dir)",
					Cmd:        []string{"bash", "scripts/pack_front.sh", "--skip-build", "--local-dir", "/opt/mag-stack/frontend/dist"},
					TimeoutMin: 10,
					Note:       "清空目录后解压新包；mag-front 以只读 bind 挂载该目录，落盘即生效",
				},
			},
		},
		{
			ID: "linux-stack", Title: "起栈与体检", Platform: "linux",
			Desc: "Linux 生产模拟栈起停 + 健康检查（30 容器，端口错开 18092/18443）",
			Stages: []Stage{
				{
					ID: "stack-up", Name: "起栈 (wsl_linux_prod)",
					Cmd: []string{"bash", "scripts/wsl_linux_prod.sh"}, TimeoutMin: 40,
					Note: "如需 dist 外置：先跑 linux-front 使 /opt/.../dist 就绪，再 MAG_FRONT_DIST_DIR=/opt/mag-stack/frontend/dist 手动起栈（空目录挂载会导致前端 403）",
				},
				{
					ID: "stack-health", Name: "健康体检 (stack_health.sh)",
					Cmd: []string{"bash", "scripts/stack_health.sh"}, TimeoutMin: 10,
				},
			},
		},
		{
			ID: "linux-restore", Title: "数据回灌", Platform: "linux",
			Desc: "MySQL / PostGIS / Redis 数据还原（配合离线导出包）",
			Stages: []Stage{
				{
					ID: "restore-data", Name: "回灌数据 (wsl_restore_data)",
					Cmd: []string{"bash", "scripts/wsl_restore_data.sh"}, TimeoutMin: 40,
					Note: "要求起栈完成且数据库容器 healthy",
				},
			},
		},
		{
			ID: "linux-frontimg", Title: "前端镜像重建", Platform: "linux",
			Desc: "正式发版：把 dist 打进 mag-front 镜像（可 docker save 离线分发）",
			Stages: []Stage{
				{
					ID: "compose-build-front", Name: "重建 mag-front 镜像",
					Cmd: []string{"docker", "compose", "--env-file", "script/docker/.env",
						"-f", "script/docker/docker-compose.mag-stack.yml", "build", "mag-front"},
					TimeoutMin: 30,
					Note:       "使用 mag-v2/web/dist 当前内容；需先跑 front-build",
				},
			},
		},
	}
}

// Get 按 ID 取流水线。
func Get(id string) (Pipeline, error) {
	for _, p := range All() {
		if p.ID == id {
			return p, nil
		}
	}
	return Pipeline{}, fmt.Errorf("未知流水线: %s", id)
}

// Usable 当前面板所在平台是否有可执行的流水线。
func Usable(p Pipeline) bool { return p.Platform == runtime.GOOS }

// findRepoRoot 从 cwd 向上找 mag-stack 仓库根（需同时含 .git 与 scripts/）。
func findRepoRoot() (string, error) {
	cur, err := os.Getwd()
	if err != nil {
		return "", err
	}
	for i := 0; i < 6; i++ {
		if isRepoRoot(cur) {
			return cur, nil
		}
		parent := filepath.Dir(cur)
		if parent == cur {
			break
		}
		cur = parent
	}
	return "", os.ErrNotExist
}

func isRepoRoot(dir string) bool {
	if _, err := os.Stat(filepath.Join(dir, ".git")); err != nil {
		return false
	}
	st, err := os.Stat(filepath.Join(dir, "scripts"))
	return err == nil && st.IsDir()
}
