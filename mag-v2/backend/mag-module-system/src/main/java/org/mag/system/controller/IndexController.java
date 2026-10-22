package org.mag.system.controller;

import cn.dev33.satoken.annotation.SaIgnore;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 首页引导（移植旧栈 ruoyi-admin IndexController；契约：GET / 返回纯文本提示）。
 *
 * @author mag-v2
 */
@SaIgnore
@RestController
public class IndexController {

    @GetMapping("/")
    public String index() {
        return "欢迎使用mag-v2后台管理框架，请通过前端地址访问。";
    }
}
