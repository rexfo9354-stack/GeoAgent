package org.mag.framework.social.config;

import me.zhyd.oauth.cache.AuthStateCache;
import org.mag.framework.social.config.properties.SocialProperties;
import org.mag.framework.social.utils.AuthRedisStateCache;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Social 配置属性
 *
 * @author thiszhc
 */
@Configuration
@EnableConfigurationProperties(SocialProperties.class)
public class SocialAutoConfiguration {

    /**
     * 注册第三方授权状态缓存实现。
     *
     * @return 授权状态缓存
     */
    @Bean
    public AuthStateCache authStateCache() {
        return new AuthRedisStateCache();
    }

}
