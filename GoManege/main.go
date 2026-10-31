// GoManege — device-gateway Go 业务管理可视化面板。
//
// 参考 AIUEBridge Web GUI（独立 Web 服务 + 单页控制台）设计：
//   - 服务 / 端口 / 进程健康总览
//   - MQTT 旁路观察（遥测流、设备列表、统计）
//   - 网关配置查看（脱敏）、网关进程启停/重启
//   - 面板自身事件日志与自重启
package main

import (
	"context"
	"embed"
	"flag"
	"fmt"
	"io/fs"
	"log"
	"net/http"
	"os"
	"os/signal"
	"syscall"
	"time"

	"gomanege/internal/cfg"
	"gomanege/internal/mqttwatch"
	"gomanege/internal/web"
)

//go:embed static
var staticFS embed.FS

// staticFiles 开发时优先读磁盘 static/，避免每次改 HTML 都要重新 go build。
func staticFiles() fs.FS {
	if _, err := os.Stat("static/index.html"); err == nil {
		return os.DirFS(".")
	}
	return staticFS
}

func main() {
	configPath := flag.String("config", "manifest/config/config.yaml", "面板配置文件路径")
	addr := flag.String("addr", "", "监听地址（默认取自配置 server.address）")
	flag.Parse()

	c, err := cfg.Load(*configPath)
	if err != nil {
		log.Fatalf("加载配置失败: %+v", err)
	}
	if *addr != "" {
		c.Server.Address = *addr
	}
	// 只打印来源，不打印 token 本身。
	fmt.Printf("  Gitea token 来源: %s\n", c.TokenSource())

	// 启动 MQTT 旁路观察者（非阻塞）
	if err := mqttwatch.Default.Start(); err != nil {
		log.Fatalf("观察者启动失败: %+v", err)
	}

	srv := &http.Server{
		Addr:              c.Server.Address,
		Handler:           web.New(staticFiles()).Handler(),
		ReadHeaderTimeout: 10 * time.Second,
	}

	fmt.Println("============================================================")
	fmt.Println("  GoManege — device-gateway 管理可视化面板 v1.0.0")
	fmt.Println("------------------------------------------------------------")
	fmt.Printf("  面板地址   : http://127.0.0.1%s\n", portLabel(c.Server.Address))
	fmt.Printf("  网关工程   : %s\n", c.Gateway.Dir)
	fmt.Printf("  网关配置   : %s\n", c.Gateway.ConfigPath)
	fmt.Printf("  MQTT 代理  : %s (监听 %s)\n", c.Probe.MQTT, c.Broker.SubscribeTopic)
	fmt.Println("============================================================")

	ctx, stop := signal.NotifyContext(context.Background(), os.Interrupt, syscall.SIGTERM)
	defer stop()

	go func() {
		<-ctx.Done()
		shutdownCtx, cancel := context.WithTimeout(context.Background(), 3*time.Second)
		defer cancel()
		_ = srv.Shutdown(shutdownCtx)
		mqttwatch.Default.Stop()
		fmt.Println("\nGoManege 已退出")
	}()

	if err := srv.ListenAndServe(); err != nil && err != http.ErrServerClosed {
		log.Fatalf("HTTP 服务启动失败: %+v", err)
	}
}

func portLabel(addr string) string {
	for _, r := range addr {
		if r == ':' {
			return addr
		}
	}
	return ":" + addr
}