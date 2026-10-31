package org.mag.agent.controller;

import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.mag.agent.service.MagDifySsoService;
import org.mag.common.core.R;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 门户 → Dify 控制台换票（写入同源 Cookie 后跳转 /dify）。
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/mag/dify")
public class MagDifySsoController {

    private final MagDifySsoService ssoService;

    @PostMapping("/sso")
    public R<Map<String, Object>> sso(HttpServletResponse response) {
        return R.ok(ssoService.openSession(response));
    }

    @PostMapping("/logout")
    public R<Void> logout(HttpServletResponse response) {
        ssoService.clearSession(response);
        return R.ok();
    }
}
