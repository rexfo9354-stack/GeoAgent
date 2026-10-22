package consts

const (
	// MQTT 设备上行主题前缀
	MQTTTopicPrefix = "platform/device"

	// 心跳主题 platform/device/{deviceId}/heartbeat
	MQTTTopicHeartbeat = "heartbeat"
	// 遥测主题 platform/device/{deviceId}/telemetry
	MQTTTopicTelemetry = "telemetry"
	// 磁数据主题 platform/device/{deviceId}/magnetic
	MQTTTopicMagnetic = "magnetic"
	// GNSS 主题 platform/device/{deviceId}/gnss
	MQTTTopicGnss = "gnss"
	// 任务回执主题 platform/device/{deviceId}/mission/up
	MQTTTopicMissionUp = "mission/up"
	// 文件上传主题 platform/device/{deviceId}/file/upload
	MQTTTopicFileUpload = "file/upload"
	// 文件上传进度主题 platform/device/{deviceId}/file/progress
	MQTTTopicFileProgress = "file/progress"

	// 订阅用通配符主题
	MQTTSubscribeAll = "platform/device/+/+"
)

// SubscribeTopics 默认订阅的主题列表
var SubscribeTopics = []string{
	MQTTTopicPrefix + "/+/" + MQTTTopicHeartbeat,
	MQTTTopicPrefix + "/+/" + MQTTTopicTelemetry,
	MQTTTopicPrefix + "/+/" + MQTTTopicMagnetic,
	MQTTTopicPrefix + "/+/" + MQTTTopicGnss,
	MQTTTopicPrefix + "/+/" + MQTTTopicMissionUp,
	MQTTTopicPrefix + "/+/" + MQTTTopicFileUpload,
	MQTTTopicPrefix + "/+/" + MQTTTopicFileProgress,
}