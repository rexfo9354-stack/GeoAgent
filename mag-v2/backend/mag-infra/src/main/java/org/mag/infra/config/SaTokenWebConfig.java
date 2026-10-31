package org.mag.infra.config;

import cn.dev33.satoken.interceptor.SaInterceptor;
import cn.dev33.satoken.router.SaRouter;
import cn.dev33.satoken.stp.StpUtil;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.mag.infra.web.MagUnauthenticatedPermit;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Sa-Token 装配：全局限流校验（免登录名单除外）。
 * <p>
 * Redis 会话存储由 sa-token-redis-jackson 1.39 自动装配提供
 * （SaTokenDaoRedisJackson 自身即 AutoConfiguration 入口，无参构造 +
 * init(RedisConnectionFactory) 方法注入）。
 * 与旧系统的隔离策略：独立 Redis database 8（旧系统使用默认库），
 * token 头名称 / 业务 key 前缀全部带 magv2 语义，互不干扰。
 *
 * @author mag-v2
 */
@Configuration
@RequiredArgsConstructor
public class SaTokenWebConfig implements WebMvcConfigurer {

    private final ObjectProvider<MagUnauthenticatedPermit> unauthenticatedPermits;

    /** 免登录路径（/open-api/mag/** 走开放 API 签名鉴权，见 mag-module-openapi） */
    public static final String[] AUTH_EXCLUDES = {
        "/auth/login", "/auth/logout", "/auth/code", "/auth/tenants",
        "/mag/stream/ingest",
        "/mag/stream/mission/reply",
        "/mag/stream/transfer/progress",
        // 阶段3 Agent 工具面：X-Mag-Agent-Key，不走登录态
        "/mag/agent/tools/**",
        "/open-api/mag/**",
        // 本地对象存储（mag.oss.url-prefix /resource/oss/file/**）不再匿名放行：
        // 前端如需直接展示文件，请走已鉴权下载端点 /resource/oss/download/{ossId}
        // 或后续引入签名 URL；避免桶内文件全量匿名可读。
        // Actuator 仅放行 health 探活，其余端点及详情已关闭（show-details: never）。
        "/actuator/health", "/favicon.ico", "/error"
    };

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new SaInterceptor(handle -> SaRouter.match("/**")
                .notMatch(AUTH_EXCLUDES)
                .check(r -> {
                    if (permitUnauthenticated()) {
                        return;
                    }
                    StpUtil.checkLogin();
                })))
            .addPathPatterns("/**");
    }

    private boolean permitUnauthenticated() {
        if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs)) {
            return false;
        }
        HttpServletRequest request = attrs.getRequest();
        for (MagUnauthenticatedPermit permit : unauthenticatedPermits) {
            if (permit.permit(request)) {
                return true;
            }
        }
        return false;
    }
}