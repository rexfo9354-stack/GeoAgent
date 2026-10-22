package org.mag.framework.oss.factory;

import lombok.extern.slf4j.Slf4j;
import org.mag.common.core.StringUtils;
import org.mag.framework.core.constant.CacheNames;
import org.mag.framework.core.utils.SpringUtils;
import org.mag.framework.json.utils.JsonUtils;
import org.mag.framework.oss.client.LocalOssClientImpl;
import org.mag.framework.oss.client.OssClient;
import org.mag.framework.oss.config.LocalOssProperties;
import org.mag.framework.oss.config.OssClientConfig;
import org.mag.framework.oss.constant.OssConstant;
import org.mag.framework.oss.properties.OssProperties;
import org.mag.framework.redis.utils.CacheUtils;
import org.mag.framework.redis.utils.RedisUtils;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

/**
 * 存储客户端工厂（mag 本地磁盘实现）。
 * <p>
 * 保留旧系统 org.dromara.common.oss.factory.OssFactory 的对外语义
 * （instance/instance(configKey)/remove），客户端实现改为本地磁盘。
 *
 * @author mag-v2
 */
@Slf4j
public class OssFactory {

    /**
     * 未配置默认存储时使用的本地配置 key
     */
    private static final String LOCAL_CONFIG_KEY = "local";

    private static final Map<String, OssClient> CLIENT_CACHE = new ConcurrentHashMap<>();
    private static final Map<String, ReentrantLock> CLIENT_LOCKS = new ConcurrentHashMap<>();

    /**
     * 获取默认实例
     */
    public static OssClient instance() {
        // 获取默认配置类型
        String configKey = RedisUtils.getCacheObject(OssConstant.DEFAULT_CONFIG_KEY);
        if (StringUtils.isBlank(configKey)) {
            configKey = LOCAL_CONFIG_KEY;
        }
        return instance(configKey);
    }

    /**
     * 根据类型获取实例
     */
    public static OssClient instance(String configKey) {
        if (StringUtils.isBlank(configKey)) {
            configKey = LOCAL_CONFIG_KEY;
        }
        String json = CacheUtils.get(CacheNames.SYS_OSS_CONFIG, configKey, String.class);
        OssProperties properties = StringUtils.isBlank(json)
            ? new OssProperties()
            : JsonUtils.parseObject(json, OssProperties.class);
        OssClientConfig config = OssClientConfig.formProperties(properties);
        ReentrantLock lock = getClientLock(configKey);
        lock.lock();
        try {
            OssClient client = CLIENT_CACHE.get(configKey);
            if (client != null) {
                if (client.verifyConfig(config)) {
                    return client;
                }
                closeClient(configKey, client);
            }
            OssClient newClient = new LocalOssClientImpl(configKey, config, SpringUtils.getBean(LocalOssProperties.class));
            CLIENT_CACHE.put(configKey, newClient);
            return newClient;
        } finally {
            lock.unlock();
        }
    }

    /**
     * 移除实例
     */
    public static boolean remove(String configKey) {
        if (StringUtils.isBlank(configKey)) {
            return false;
        }
        ReentrantLock lock = getClientLock(configKey);
        lock.lock();
        try {
            OssClient client = CLIENT_CACHE.remove(configKey);
            if (client == null) {
                return false;
            }
            closeClient(configKey, client);
            return true;
        } finally {
            lock.unlock();
        }
    }

    private static ReentrantLock getClientLock(String configKey) {
        return CLIENT_LOCKS.computeIfAbsent(configKey, key -> new ReentrantLock());
    }

    private static void closeClient(String configKey, OssClient client) {
        try {
            client.close();
        } catch (Exception e) {
            log.warn("存储客户端 [{}] 关闭异常，错误信息: {}", configKey, e.getMessage(), e);
        }
    }

}
