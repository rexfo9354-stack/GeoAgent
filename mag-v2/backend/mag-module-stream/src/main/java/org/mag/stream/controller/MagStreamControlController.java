package org.mag.stream.controller;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.mag.common.core.R;
import org.mag.stream.model.MagControlResult;
import org.mag.stream.service.MagControlAuditService;
import org.mag.stream.service.MagStreamControlService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/mag/control")
@ConditionalOnProperty(prefix = "mag.stream", name = "api-enabled", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
public class MagStreamControlController {

    private final MagStreamControlService controlService;
    private final MagControlAuditService auditService;

    @PostMapping
    public R<MagControlResult> submit(@RequestBody ControlRequest req) {
        MagControlResult result = controlService.submit(
            req.getDeviceId(), req.getPointCode(), req.getValue(), req.getOperator(), req.getBizNo());
        if (result.isSuccess()) {
            return R.ok(result);
        }
        R<MagControlResult> body = R.fail(result.getMessage());
        body.setData(result);
        return body;
    }

    @GetMapping("/audits")
    public R<List<Map<String, Object>>> audits() {
        return R.ok(auditService.list());
    }

    @Data
    public static class ControlRequest {
        @NotBlank
        private String deviceId;
        @NotBlank
        private String pointCode;
        private Object value;
        @NotBlank
        private String operator;
        private String bizNo;
    }
}
