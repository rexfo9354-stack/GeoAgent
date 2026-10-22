package org.mag.openapi.controller;

import lombok.RequiredArgsConstructor;
import org.mag.biz.service.MagBootstrapService;
import org.mag.common.core.R;
import org.mag.domain.vo.MagBootstrapVo;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * M1 开放 API 读入口（移植旧 MagOpenApiProxyController——代理只做签名鉴权后的读转发；
 * 鉴权通过的客户端上下文在 MagOpenApiContextHolder，旧栈同样无消费方，逐行一致保留）。
 * 契约不变：GET /open-api/mag/bootstrap（签名头鉴权，无头/坏头 → 拦截器 401 裸信封）。
 *
 * @author mag-v2
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/open-api/mag")
public class MagOpenApiProxyController {

    private final MagBootstrapService bootstrapService;

    @GetMapping("/bootstrap")
    public R<MagBootstrapVo> bootstrap() {
        return R.ok(bootstrapService.loadBootstrap());
    }
}
