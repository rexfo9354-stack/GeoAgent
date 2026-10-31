// Package gwconfig 阶段0密钥一分为三的取值入口。
//
// 旧「一钥三用」platform.gatewayKey 拆为两个方向键：
//   - 回传密钥 INGEST：网关→平台（ingest / mission reply / transfer progress 携带）；
//     取值 env MAG_GW_INGEST_KEY > config platform.gatewayKey。
//   - 派单密钥 DISPATCH：平台→网关（/api/mission/dispatch 验签）；
//     取值 env MAG_GW_DISPATCH_KEY > config platform.dispatchKey。
//
// 皆空时调用方按旧行为处理（回传不带头 / 派单不验签）。
package gwconfig

import "os"

// IngestKey returns the gateway→platform ingest key, falling back to the
// legacy aggregated key from config when the dedicated env is absent.
func IngestKey(fallback string) string {
	if v := os.Getenv("MAG_GW_INGEST_KEY"); v != "" {
		return v
	}
	return fallback
}

// DispatchKey returns the platform→gateway dispatch key with the same
// env-over-config precedence.
func DispatchKey(fallback string) string {
	if v := os.Getenv("MAG_GW_DISPATCH_KEY"); v != "" {
		return v
	}
	return fallback
}
