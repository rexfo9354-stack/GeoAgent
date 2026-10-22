package org.mag.framework.redis.utils;

import org.mag.framework.json.utils.JsonUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * 缓存工具（对应旧系统 org.dromara.common.redis.utils.CacheUtils；
 * 基于 StringRedisTemplate，key = cacheName:key）。
 *
 * @author mag-v2
 */
@Component
public class CacheUtils {

    private static StringRedisTemplate redisTemplate;

    @Autowired
    public void setRedisTemplate(StringRedisTemplate redisTemplate) {
        CacheUtils.redisTemplate = redisTemplate;
    }

    private static String buildKey(String cacheName, Object key) {
        return cacheName + ":" + key;
    }

    public static void put(String cacheName, Object key, Object value) {
        redisTemplate.opsForValue().set(buildKey(cacheName, key), JsonUtils.toJsonString(value));
    }

    public static void put(String cacheName, Object key, Object value, long ttl, TimeUnit unit) {
        redisTemplate.opsForValue().set(buildKey(cacheName, key), JsonUtils.toJsonString(value), ttl, unit);
    }

    public static <T> T get(String cacheName, Object key, Class<T> type) {
        String json = redisTemplate.opsForValue().get(buildKey(cacheName, key));
        if (json == null) {
            return null;
        }
        return JsonUtils.parseObject(json, type);
    }

    public static void evict(String cacheName, Object key) {
        redisTemplate.delete(buildKey(cacheName, key));
    }

    public static void evict(String cacheName) {
        clear(cacheName);
    }

    public static void clear(String cacheName) {
        Set<String> keys = redisTemplate.keys(cacheName + ":*");
        if (keys != null && !keys.isEmpty()) {
            redisTemplate.delete(keys);
        }
    }

    public static void evictAll() {
        Set<String> keys = redisTemplate.keys("sys_*");
        if (keys != null && !keys.isEmpty()) {
            redisTemplate.delete(keys);
        }
    }
}