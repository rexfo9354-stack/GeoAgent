package org.mag.infra.config;

import com.baomidou.mybatisplus.extension.plugins.inner.InnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import org.mag.infra.tenant.MagTenantLineHandler;
import org.mag.infra.tenant.MagTenantProperties;
import org.mag.infra.tenant.TenantContextInterceptor;
import org.mag.infra.tenant.TenantIdResolver;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import javax.sql.DataSource;

/**
 * 多租户行级隔离装配。
 *
 * <p>对应旧系统（RuoYi-Vue-Plus）{@code MybatisPlusConfig} 中的 {@code TenantLineInnerInterceptor}。
 * 旧栈虽在 60 张业务表上保留了 {@code tenant_id} 列，但从未装配租户拦截器；此处补齐，
 * 使「列存在但无 SQL 约束」变为「按租户隔离」。</p>
 *
 * <p><b>装配顺序</b>：通过 {@code @Order(HIGHEST_PRECEDENCE)} 使租户插件先于数据权限插件
 * （{@code MybatisPlusConfig} 以 {@code ObjectProvider<InnerInterceptor>.orderedStream()} 收集，
 * 分页插件始终最后追加）。顺序：<b>租户 → 数据权限 → 分页</b>，与上游一致。</p>
 *
 * @author mag-v2
 */
@Configuration
@EnableConfigurationProperties(MagTenantProperties.class)
@ConditionalOnProperty(prefix = "mag.tenant", name = "enabled", havingValue = "true", matchIfMissing = true)
public class TenantConfig implements WebMvcConfigurer {

    private final ObjectProvider<TenantIdResolver> resolverProvider;

    public TenantConfig(ObjectProvider<TenantIdResolver> resolverProvider) {
        this.resolverProvider = resolverProvider;
    }

    @Bean
    @Order(Ordered.HIGHEST_PRECEDENCE)
    public InnerInterceptor tenantLineInnerInterceptor(MagTenantProperties properties,
                                                       ObjectProvider<TenantIdResolver> resolverProvider,
                                                       DataSource dataSource) {
        return new TenantLineInnerInterceptor(new MagTenantLineHandler(properties, resolverProvider, dataSource));
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new TenantContextInterceptor(resolverProvider)).addPathPatterns("/**");
    }
}
