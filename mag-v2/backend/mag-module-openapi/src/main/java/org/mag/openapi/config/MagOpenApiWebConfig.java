package org.mag.openapi.config;

import lombok.RequiredArgsConstructor;
import org.mag.openapi.web.MagOpenApiInterceptor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 开放 API 拦截器装配：/open-api/mag/** 全量签名鉴权，/token 端点除外
 * （对齐旧 MagWebMvcConfig 的 openapi 注册面；旧栈同注册的 MagTenantInterceptor
 * 属旧栈租户专属，v2 不承接——tenant 归旧栈既有决策）。
 * Sa-Token 免登录名单见 mag-infra SaTokenWebConfig.AUTH_EXCLUDES（/open-api/mag/**）。
 *
 * @author mag-v2
 */
@Configuration
@RequiredArgsConstructor
public class MagOpenApiWebConfig implements WebMvcConfigurer {

    private final MagOpenApiInterceptor magOpenApiInterceptor;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(magOpenApiInterceptor)
            .addPathPatterns("/open-api/mag/**")
            .excludePathPatterns("/open-api/mag/token");
    }
}
