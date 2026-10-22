package org.mag.framework.redis.utils;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * Redis 工具（对应旧系统 RedisUtils 子集；monitor/cache 页面使用）。
 *
 * @author mag-v2
 */
@Component
public class RedisUtils {

    private static StringRedisTemplate redisTemplate;

    private static RedisTemplate<String, Object> objectRedisTemplate;

    @Autowired
    public void setRedisTemplate(StringRedisTemplate redisTemplate) {
        RedisUtils.redisTemplate = redisTemplate;
    }

    @Autowired
    public void setObjectRedisTemplate(RedisTemplate<String, Object> objectRedisTemplate) {
        RedisUtils.objectRedisTemplate = objectRedisTemplate;
    }

    public static StringRedisTemplate getRedisTemplate() {
        return redisTemplate;
    }

    public static Set<String> getKeys(String pattern) {
        return redisTemplate.keys(pattern);
    }

    /**
     * 按 pattern 查询 key 集合（对齐旧系统 RedisUtils.keys）
     */
    public static Collection<String> keys(String pattern) {
        return redisTemplate.keys(pattern);
    }

    /**
     * 读取缓存对象（对齐旧系统 RedisUtils.getCacheObject；基于 String 存储）
     */
    @SuppressWarnings("unchecked")
    public static <T> T getCacheObject(String key) {
        return (T) redisTemplate.opsForValue().get(key);
    }

    /**
     * 写入缓存对象（对齐旧系统 RedisUtils.setCacheObject）
     */
    public static void setCacheObject(String key, Object value) {
        redisTemplate.opsForValue().set(key, value == null ? null : String.valueOf(value));
    }

    public static void setCacheObject(String key, Object value, java.time.Duration timeout) {
        if (timeout == null || timeout.isZero() || timeout.isNegative()) {
            setCacheObject(key, value);
        } else {
            redisTemplate.opsForValue().set(key, value == null ? null : String.valueOf(value), timeout);
        }
    }

    public static void setCacheObject(String key, Object value, boolean isSaveTtl) {
        String v = value == null ? null : String.valueOf(value);
        if (isSaveTtl && Boolean.TRUE.equals(redisTemplate.hasKey(key))) {
            Long expire = redisTemplate.getExpire(key, TimeUnit.SECONDS);
            if (expire != null && expire > 0) {
                redisTemplate.opsForValue().set(key, v, expire, TimeUnit.SECONDS);
                return;
            }
        }
        redisTemplate.opsForValue().set(key, v);
    }

    public static void removeKeys(Collection<String> keys) {
        if (keys != null && !keys.isEmpty()) {
            redisTemplate.delete(keys);
        }
    }

    public static void setObject(String key, Object value) {
        redisTemplate.opsForValue().set(key, value == null ? null : String.valueOf(value));
    }

    public static void setObject(String key, Object value, long timeout, TimeUnit unit) {
        redisTemplate.opsForValue().set(key, value == null ? null : String.valueOf(value), timeout, unit);
    }

    public static Object getObject(String key) {
        return redisTemplate.opsForValue().get(key);
    }

    public static boolean hasKey(String key) {
        return Boolean.TRUE.equals(redisTemplate.hasKey(key));
    }

    public static boolean deleteObject(String key) {
        return Boolean.TRUE.equals(redisTemplate.delete(key));
    }

    public static void deleteKeys(String pattern) {
        Collection<String> keys = redisTemplate.keys(pattern);
        if (keys != null && !keys.isEmpty()) {
            redisTemplate.delete(keys);
        }
    }

    /**
     * 读取缓存对象（值类型保真，JSON 序列化；对齐旧系统 RedisUtils.getCacheObject）。
     *
     * @param key 缓存键
     * @param <T> 返回类型
     * @return 缓存值
     */
    @SuppressWarnings("unchecked")
    public static <T> T getObjectCache(String key) {
        return (T) objectRedisTemplate.opsForValue().get(key);
    }

    /**
     * 写入缓存对象（值类型保真，JSON 序列化）。
     *
     * @param key   缓存键
     * @param value 缓存值
     */
    public static void setObjectCache(String key, Object value) {
        objectRedisTemplate.opsForValue().set(key, value);
    }

    /**
     * 写入缓存对象并设置过期时间（值类型保真，JSON 序列化）。
     *
     * @param key     缓存键
     * @param value   缓存值
     * @param timeout 过期时间
     */
    public static void setObjectCache(String key, Object value, java.time.Duration timeout) {
        if (timeout == null || timeout.isZero() || timeout.isNegative()) {
            setObjectCache(key, value);
        } else {
            objectRedisTemplate.opsForValue().set(key, value, timeout);
        }
    }

    /**
     * 删除缓存对象（值类型保真模板）。
     *
     * @param key 缓存键
     * @return 是否删除成功
     */
    public static boolean deleteObjectCache(String key) {
        return Boolean.TRUE.equals(objectRedisTemplate.delete(key));
    }
}