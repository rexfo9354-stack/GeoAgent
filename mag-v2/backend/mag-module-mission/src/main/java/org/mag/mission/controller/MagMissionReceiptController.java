package org.mag.mission.controller;

import jakarta.servlet.http.HttpServletRequest;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.mag.common.core.R;
import org.mag.mission.support.GatewayAccessGuard;
import org.mag.mission.service.MagMissionStateService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 任务回执入口（阶段0 自 stream 模块迁回任务域；见 docs/PHASE0_NOTES.md C3）。
 *
 * <p>兼容双路径登记：旧路径 /mag/stream/mission/reply（device-gateway
 * config.docker.yaml missionReplyUrl 未升级时继续可用）与新路径
 * /mag/mission/receipt。鉴权使用 mag.stream.ingest-key（gateway→platform 方向回传密钥）。
 * 处理按 commandId（可选）与 mission code 幂等。</p>
 */
@Slf4j
@RestController
@RequestMapping
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "mag.mission", name = "api-enabled", havingValue = "true", matchIfMissing = true)
public class MagMissionReceiptController {

    private final MagMissionStateService missionStateService;

    @Value("${mag.stream.ingest-key:${mag.stream.gateway-key:}}")
    private String ingestKey;

    @Value("${mag.stream.ingest-allowed-ips:127.0.0.1,::1}")
    private String allowedIps;

    @PostMapping({"/mag/stream/mission/reply", "/mag/mission/receipt"})
    public R<Void> reply(@RequestHeader(value = "X-Mag-Gateway-Key", required = false) String key,
                         @RequestBody MissionReply body,
                         HttpServletRequest request) {
        if (!GatewayAccessGuard.ipAllowed(allowedIps, request.getRemoteAddr())) {
            return R.fail("source ip not allowed");
        }
        if (!StringUtils.hasText(ingestKey) || !ingestKey.equals(key)) {
            return R.fail("invalid gateway key");
        }
        if (body == null || !StringUtils.hasText(body.getMissionId())) {
            return R.fail("missionId required");
        }
        if (body.getStatus() == 0 || body.getStatus() == 3) {
            missionStateService.receiptAck(body.getMissionId(), body.getCommandId());
        }
        return R.ok();
    }

    @Data
    public static class MissionReply {
        private String deviceId;
        /** 任务 code（旧行为） */
        private String missionId;
        /** 幂等命令 id（新可选字段；网关升级后回传 dispatch 的 commandId） */
        private String commandId;
        /** 0=received 3=started 即 ACK；其他值仅记录 */
        private int status;
    }
}
