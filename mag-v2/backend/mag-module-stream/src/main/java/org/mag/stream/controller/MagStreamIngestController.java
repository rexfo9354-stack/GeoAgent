package org.mag.stream.controller;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.mag.common.core.R;
import org.mag.stream.model.IngestRequest;
import org.mag.stream.service.MagStreamIngestService;
import org.mag.stream.support.GatewayAccessGuard;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 设备网关回传入口（移植自旧栈 MagStreamIngestController，逐语义对齐）：
 *
 * <p>校验源 IP 白名单（mag.stream.ingest-allowed-ips，默认仅回环）+ X-Mag-Gateway-Key
 * （mag.stream.gateway-key，与网关 config.yaml platform.gatewayKey 同值）→ 归一化入队
 * （R3 起落库由 MagIngestWriter 独立线程池批量完成，见 mag.stream.ingest.*）。该路径为匿名入口（SaTokenWebConfig AUTH_EXCLUDES），
 * 其余 /mag/** 照常鉴权；弱默认密钥 mag-gateway-dev 已移除，改用强密钥并支持
 * MAG_STREAM_GATEWAY_KEY 环境变量覆盖与轮换。</p>
 *
 * @author mag-v2
 */
@RestController
@RequestMapping("/mag/stream")
@ConditionalOnProperty(prefix = "mag.stream", name = "api-enabled", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
public class MagStreamIngestController {

    private final MagStreamIngestService ingestService;

    @Value("${mag.stream.ingest-key:${mag.stream.gateway-key:}}")
    private String gatewayKey;

    @Value("${mag.stream.ingest-allowed-ips:127.0.0.1,::1}")
    private String allowedIps;

    @PostMapping("/ingest")
    public R<Void> ingest(@RequestHeader(value = "X-Mag-Gateway-Key", required = false) String key,
                          @RequestBody IngestRequest body,
                          HttpServletRequest request) {
        if (!GatewayAccessGuard.ipAllowed(allowedIps, request.getRemoteAddr())) {
            ingestService.markRejected();
            return R.fail("source ip not allowed");
        }
        if (!StringUtils.hasText(gatewayKey) || !gatewayKey.equals(key)) {
            ingestService.markRejected();
            return R.fail("invalid gateway key");
        }
        if (body == null || body.getMessages() == null || body.getMessages().isEmpty()) {
            return R.ok();
        }
        // R3：归一化入队即返回（落库由独立线程池批量完成）；仅背压丢弃时回错。
        if (!ingestService.ingest(body)) {
            return R.fail("ingest overloaded");
        }
        return R.ok();
    }
}
