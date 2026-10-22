package org.mag.security.tenant;

import org.mag.infra.tenant.TenantIdResolver;
import org.mag.security.utils.LoginHelper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 租户解析实现（来自 Sa-Token 登录会话）。
 *
 * <p>未登录场景（匿名流式回传、开放 API、定时任务）返回 {@code null}，
 * 由 {@code MagTenantLineHandler} 回退默认租户。</p>
 *
 * @author mag-v2
 */
@Configuration
public class LoginTenantResolverConfig {

    @Bean
    public TenantIdResolver loginTenantIdResolver() {
        return () -> {
            try {
                return LoginHelper.getTenantId();
            } catch (Exception e) {
                return null;
            }
        };
    }
}
