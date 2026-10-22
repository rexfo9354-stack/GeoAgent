package org.mag.framework.oss.properties;

import lombok.Data;

/**
 * OSS对象存储 配置属性。
 * <p>
 * 与旧系统 org.dromara.common.oss.properties.OssProperties 字段保持一致，
 * 直接由 sys_oss_config 表的 JSON 反序列化得到。
 *
 * @author mag-v2
 */
@Data
public class OssProperties {

    /**
     * 访问站点
     */
    private String endpoint;

    /**
     * 自定义域名
     */
    private String domainUrl;

    /**
     * 前缀
     */
    private String prefix;

    /**
     * ACCESS_KEY
     */
    private String accessKey;

    /**
     * SECRET_KEY
     */
    private String secretKey;

    /**
     * 存储空间名
     */
    private String bucketName;

    /**
     * 存储区域
     */
    private String region;

    /**
     * 是否https（Y=是,N=否）
     */
    private String isHttps;

    /**
     * 桶权限类型(0private 1public 2custom)
     */
    private String accessPolicy;

}
