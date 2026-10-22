package org.mag.security.controller;

import cn.dev33.satoken.annotation.SaIgnore;
import lombok.RequiredArgsConstructor;
import org.mag.common.core.R;
import org.mag.security.service.CaptchaService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 验证码接口（免登录）。
 *
 * @author mag-v2
 */
@SaIgnore
@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class CaptchaController {

    private final CaptchaService captchaService;

    @GetMapping("/code")
    public R<Map<String, String>> code() {
        return R.ok(captchaService.generate());
    }
}