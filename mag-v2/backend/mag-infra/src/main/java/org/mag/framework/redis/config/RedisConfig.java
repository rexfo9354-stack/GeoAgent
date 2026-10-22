package org.mag.framework.redis.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.serializer.GenericJackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.StringRedisSerializer;

/**
 * Redis 配置：提供一个值类型保真的 {@code RedisTemplate<String, Object>}（JSON 序列化）。
 *
 * <p>与旧系统 ruoyi-common-redis 的 RedisUtils 行为对齐：sms4j 的 SmsDao 需要存取
 * {@code Integer} / {@code ArrayList<String>} 等对象，String 模板会丢类型。</p>
 *
 * <p>注意：bean 命名为 {@code objectRedisTemplate}，不覆盖 Spring Boot 默认的
 * {@code redisTemplate}（lock4j 等仍依赖默认模板）。</p>
 *
 * @author mag-v2
 */
@Configuration
public class RedisConfig {

    /**
     * 构建 JSON 序列化的对象 Redis 模板。
     *
     * @param connectionFactory Redis 连接工厂
     * @return 对象 Redis 模板
     */
    @Bean
    public RedisTemplate<String, Object> objectRedisTemplate(RedisConnectionFactory connectionFactory) {
        RedisTemplate<String, Object> template = new RedisTemplate<>();
        template.setConnectionFactory(connectionFactory);
        GenericJackson2JsonRedisSerializer jsonSerializer = new GenericJackson2JsonRedisSerializer();
        StringRedisSerializer stringSerializer = new StringRedisSerializer();
        template.setKeySerializer(stringSerializer);
        template.setHashKeySerializer(stringSerializer);
        template.setValueSerializer(jsonSerializer);
        template.setHashValueSerializer(jsonSerializer);
        template.afterPropertiesSet();
        return template;
    }
}
