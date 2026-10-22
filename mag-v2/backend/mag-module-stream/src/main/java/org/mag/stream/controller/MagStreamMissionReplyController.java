package org.mag.stream.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import jakarta.servlet.http.HttpServletRequest;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.mag.biz.service.MagMissionStateService;
import org.mag.common.core.R;
import org.mag.domain.entity.MagMission;
import org.mag.domain.mapper.MagMissionMapper;
import org.mag.stream.support.GatewayAccessGuard;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/mag/stream/mission")
@RequiredArgsConstructor
public class MagStreamMissionReplyController {

    private final MagMissionMapper missionMapper;
    private final MagMissionStateService missionStateService;

    @Value("${mag.stream.gateway-key:}")
    private String gatewayKey;

    @Value("${mag.stream.ingest-allowed-ips:127.0.0.1,::1}")
    private String allowedIps;

    @PostMapping("/reply")
    public R<Void> reply(@RequestHeader(value = "X-Mag-Gateway-Key", required = false) String key,
                         @RequestBody MissionReply body,
                         HttpServletRequest request) {
        if (!GatewayAccessGuard.ipAllowed(allowedIps, request.getRemoteAddr())) {
            return R.fail("source ip not allowed");
        }
        if (!StringUtils.hasText(gatewayKey) || !gatewayKey.equals(key)) {
            return R.fail("invalid gateway key");
        }
        MagMission mission = missionMapper.selectOne(new LambdaQueryWrapper<MagMission>()
            .eq(MagMission::getCode, body.getMissionId())
            .last("LIMIT 1"));
        if (mission == null) {
            return R.fail("mission not found");
        }
        if (body.getStatus() == 0 || body.getStatus() == 3) {
            missionStateService.transition(mission.getId(), MagMissionStateService.Action.ACK, null);
        }
        return R.ok();
    }

    @Data
    public static class MissionReply {
        private String deviceId;
        private String missionId;
        private int status;
    }
}
