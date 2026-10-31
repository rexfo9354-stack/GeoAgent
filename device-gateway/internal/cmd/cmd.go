package cmd

import (
	"context"

	"github.com/gogf/gf/v2/frame/g"
	"github.com/gogf/gf/v2/net/ghttp"
	"github.com/gogf/gf/v2/os/gcmd"
	"github.com/gogf/gf/v2/os/gtime"

	"device-gateway/internal/controller/control"
	"device-gateway/internal/controller/mission"
	"device-gateway/internal/controller/health"
	"device-gateway/internal/controller/hello"
	"device-gateway/internal/controller/publish"
	"device-gateway/internal/controller/snapshot"
	"device-gateway/internal/controller/trace"
	"device-gateway/internal/controller/ws"
	"device-gateway/internal/service/forward"
	"device-gateway/internal/service/grpcserver"
	"device-gateway/internal/gwconfig"
	"device-gateway/internal/service/kafka"
	"device-gateway/internal/service/metrics"
	"device-gateway/internal/service/mqtt"
	"device-gateway/internal/service/registry"
)

var (
	Main = gcmd.Command{
		Name:  "main",
		Usage: "main",
		Brief: "device gateway server (mqtt + grpc + websocket)",
		Func: func(ctx context.Context, parser *gcmd.Parser) (err error) {
			pointsPath := g.Cfg().MustGet(ctx, "points.path").String()
			if pointsPath == "" {
				pointsPath = "manifest/config/points.yml"
			}
			if err = registry.Global().Load(ctx, pointsPath); err != nil {
				g.Log().Warningf(ctx, "point registry load failed (%s): %+v", pointsPath, err)
			}
			forward.Configure(
				g.Cfg().MustGet(ctx, "platform.ingestUrl").String(),
				gwconfig.IngestKey(g.Cfg().MustGet(ctx, "platform.gatewayKey").String()),
			)
			if g.Cfg().MustGet(ctx, "kafka.enabled").Bool() {
				kafka.Configure(
					g.Cfg().MustGet(ctx, "kafka.brokers").Strings(),
					g.Cfg().MustGet(ctx, "kafka.telemetryTopic").String(),
				)
			}

			// 启动组件服务
			if err = mqtt.Start(ctx); err != nil {
				g.Log().Errorf(ctx, "mqtt start error: %+v", err)
			}
			if err = grpcserver.Start(ctx); err != nil {
				g.Log().Errorf(ctx, "grpc start error: %+v", err)
			}
			if err = metrics.Start(ctx); err != nil {
				g.Log().Errorf(ctx, "promhttp start error: %+v", err)
			}

			// HTTP 服务（含 WebSocket 遥测推送）
			s := g.Server()
			s.AddStaticPath("/demo", "demo")
			s.Group("/", func(group *ghttp.RouterGroup) {
				group.Middleware(ghttp.MiddlewareHandlerResponse)
				group.Bind(
					hello.NewV1(),
				)
				// 遥测 WebSocket
				group.ALL("/ws/telemetry", ws.TelemetryHandler)
			})
			// 发布接口（供 demo 页面发送遥测）
			s.Group("/api", func(group *ghttp.RouterGroup) {
				group.POST("/mqtt/publish", publish.Publish)
				group.GET("/gateway/health", health.Health)
				group.GET("/devices/{deviceId}/snapshot", snapshot.Device)
				group.POST("/control", control.Submit)
				group.GET("/control/audits", control.Audits)
				group.GET("/monitor/metrics", trace.Metrics)
				group.POST("/monitor/trace/send", trace.Send)
				group.POST("/monitor/trace/point", trace.InjectPoint)
				group.POST("/mission/dispatch", mission.Dispatch)
			})
			s.Run()

			// 优雅关闭
			mqtt.Shutdown(ctx)
			g.Log().Infof(ctx, "device gateway exit at %s", gtime.Now().String())
			return nil
		},
	}
)