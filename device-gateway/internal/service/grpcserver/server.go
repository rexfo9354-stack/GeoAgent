package grpcserver

import (
	"context"
	"net"
	"sync/atomic"

	"github.com/gogf/gf/v2/frame/g"
	"google.golang.org/grpc"
	"google.golang.org/grpc/reflection"

	"encoding/json"
	"fmt"
	"time"

	"device-gateway/internal/consts"
	svcmetrics "device-gateway/internal/service/metrics"
	"device-gateway/internal/service/mqtt"
	v1 "device-gateway/manifest/protobuf/v1"
)

// server 实现 gateway.v1.DeviceGatewayServer
type server struct {
	v1.UnimplementedDeviceGatewayServer
}

var serving atomic.Bool

// IsServing 返回 gRPC 服务端是否已在监听并提供服务。
func IsServing() bool { return serving.Load() }

// Start 启动 gRPC 服务端（供 Java 平台调用）
func Start(ctx context.Context) error {
	addr := g.Cfg().MustGet(ctx, "grpc.address").String()
	if addr == "" {
		addr = ":9090"
	}
	lis, err := net.Listen("tcp", addr)
	if err != nil {
		g.Log().Errorf(ctx, "grpc listen %s failed: %+v", addr, err)
		return err
	}
	s := grpc.NewServer()
	v1.RegisterDeviceGatewayServer(s, &server{})
	reflection.Register(s)

	// 供内部 Java 调用方使用的服务发现占位配置
	serviceName := g.Cfg().MustGet(ctx, "grpc.serviceName").String()
	if serviceName == "" {
		serviceName = "device-gateway"
	}
	_ = serviceName
	_ = consts.MQTTTopicPrefix

	go func() {
		g.Log().Infof(ctx, "grpc server listening on %s", addr)
		serving.Store(true)
		svcmetrics.SetGRPCServing(true)
		if err := s.Serve(lis); err != nil {
			serving.Store(false)
			svcmetrics.SetGRPCServing(false)
			g.Log().Errorf(ctx, "grpc serve error: %+v", err)
		}
	}()
	return nil
}

// DeviceReport 平台侧询问设备最近上报（占位：返回 ack，后续接存储）
func (s *server) DeviceReport(ctx context.Context, req *v1.DeviceReportRequest) (*v1.DeviceReportResponse, error) {
	g.Log().Infof(ctx, "grpc DeviceReport device=%s type=%s size=%d", req.GetDeviceId(), req.GetDataType(), len(req.GetData()))
	return &v1.DeviceReportResponse{RequestId: req.GetDeviceId(), Ack: true}, nil
}

// Heartbeat 平台侧查询设备心跳状态（占位：调用遥测 hub）
func (s *server) Heartbeat(ctx context.Context, req *v1.HeartbeatRequest) (*v1.HeartbeatResponse, error) {
	g.Log().Infof(ctx, "grpc Heartbeat device=%s", req.GetDeviceId())
	return &v1.HeartbeatResponse{Ack: true}, nil
}

// TaskDispatchReply 任务回执上报（平台确认任务已执行）
func (s *server) TaskDispatchReply(ctx context.Context, req *v1.DispatchReplyRequest) (*v1.DispatchReplyResponse, error) {
	g.Log().Infof(ctx, "grpc TaskDispatchReply device=%s mission=%s status=%d", req.GetDeviceId(), req.GetMissionId(), req.GetStatus())
	return &v1.DispatchReplyResponse{Ack: true}, nil
}

// TaskDispatch 平台向设备下发任务（占位：后续转为 MQTT 下行 topic:publish）
func (s *server) TaskDispatch(ctx context.Context, req *v1.TaskDispatchRequest) (*v1.TaskDispatchResponse, error) {
	g.Log().Infof(ctx, "grpc TaskDispatch device=%s mission=%s", req.GetDeviceId(), req.GetMissionId())
	topic := fmt.Sprintf("%s/%s/mission/down", consts.MQTTTopicPrefix, req.GetDeviceId())
	payload, _ := json.Marshal(map[string]any{
		"missionId": req.GetMissionId(),
		"config":    req.GetMissionConfig(),
		"ts":        time.Now().UnixMilli(),
	})
	if err := mqtt.Publish(ctx, topic, payload); err != nil {
		return &v1.TaskDispatchResponse{Accepted: false, Message: err.Error()}, nil
	}
	return &v1.TaskDispatchResponse{Accepted: true, Message: "mqtt published"}, nil
}