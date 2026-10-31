package org.mag.stream.support;

import org.mag.infra.web.IpAllowlist;

/**
 * 网关回传入口的访问守卫（安全加固，非业务逻辑）。
 *
 * <p>网关回调（/mag/stream/ingest、/mission/reply、/transfer/progress）在 Sa-Token 层
 * 匿名放行，仅靠共享密钥 {@code X-Mag-Gateway-Key} 鉴权。本守卫在密钥之外再叠加
 * <b>源 IP 白名单</b>，避免平台一旦对 LAN/公网暴露后共享口令被直接复用。</p>
 *
 * <p>白名单来自 {@code mag.stream.ingest-allowed-ips}（逗号分隔，默认回环）。
 * 支持 IPv4 精确地址与 CIDR（如 {@code 172.16.0.0/12}，用于 Docker 桥接网段），
 * 以及 IPv6 / IPv4-mapped IPv6（{@code ::ffff:127.0.0.1}）与方括号写法。</p>
 *
 * @author mag-v2
 */
public final class GatewayAccessGuard {

    private GatewayAccessGuard() {
    }

    /**
     * 判断源地址是否命中白名单。
     *
     * @param allowedCsv 逗号分隔的白名单（精确 IP 或 IPv4 CIDR）；为空表示未配置（不限制，保持兼容）
     * @param remoteAddr 请求源地址（{@code request.getRemoteAddr()}）
     * @return true 命中或未配置
     */
    public static boolean ipAllowed(String allowedCsv, String remoteAddr) {
        return IpAllowlist.allowed(allowedCsv, remoteAddr);
    }
}
