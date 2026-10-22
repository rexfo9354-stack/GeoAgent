package model

import "encoding/json"

// TelemetryMessage 遥测消息（内部统一消息体）
type TelemetryMessage struct {
	DeviceID  string          `json:"device_id"`
	DataType  string          `json:"data_type"` // telemetry / magnetic / gnss / imu / image
	Data      json.RawMessage `json:"data"`
	Timestamp int64           `json:"timestamp"`
}

// DeviceStatus 设备在线状态
type DeviceStatus struct {
	DeviceID        string  `json:"device_id"`
	Online          bool    `json:"online"`
	FirmwareVersion string  `json:"firmware_version"`
	MapVersion      string  `json:"map_version"`
	Battery         float32 `json:"battery"`
	LastSeen        int64   `json:"last_seen"`
}

// DispatchReply 任务回执
type DispatchReply struct {
	DeviceID  string `json:"device_id"`
	MissionID string `json:"mission_id"`
	Status    int32  `json:"status"`
}