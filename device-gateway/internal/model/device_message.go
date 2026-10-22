package model

// DeviceMessage 统一点级遥测（与 Java org.dromara.mag.stream.model 对齐）
type DeviceMessage struct {
	DeviceID   string         `json:"deviceId"`
	PointCode  string         `json:"pointCode"`
	PointName  string         `json:"pointName,omitempty"`
	Value      any            `json:"value"`
	Timestamp  int64          `json:"timestamp"`
	Quality    string         `json:"quality,omitempty"`
	Type       string         `json:"type,omitempty"`
	Unit       string         `json:"unit,omitempty"`
	Attributes map[string]any `json:"attributes,omitempty"`
}
