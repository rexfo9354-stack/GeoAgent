package org.mag.openapi.controller;

import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.mag.common.core.R;
import org.mag.domain.entity.MagApiClient;
import org.mag.openapi.service.MagOpenApiAuthService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 开放 API · client_credentials 换票（M1：返回签名说明，业务仍走签名头）。
 * 移植旧 MagOpenApiController——/open-api/mag/token 免签名（拦截器 exclude 本路径）。
 * data 键序逐行一致（LinkedHashMap）；signPayload 为含字面反斜杠 n 的说明串（旧栈 Java 源同款）。
 *
 * @author mag-v2
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/open-api/mag")
public class MagOpenApiController {

    private final MagOpenApiAuthService authService;

    @PostMapping("/token")
    public R<Map<String, Object>> token(@RequestBody TokenRequest req) {
        MagApiClient client = authService.tokenGrant(req.getClientId(), req.getClientSecret());
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("clientId", client.getClientId());
        body.put("tenantId", client.getTenantId());
        body.put("scopes", client.getScopes());
        body.put("rateLimitRpm", client.getRateLimitRpm());
        body.put("signAlgo", "SHA256");
        body.put("signPayload", "clientId\\ntimestamp\\nMETHOD\\npath\\nclientSecret");
        body.put("headers", Map.of(
            "X-Mag-Client-Id", "客户端 ID",
            "X-Mag-Timestamp", "毫秒时间戳",
            "X-Mag-Signature", "SHA256 签名"
        ));
        return R.ok(body);
    }

    @Data
    public static class TokenRequest {
        private String clientId;
        private String clientSecret;
    }
}
