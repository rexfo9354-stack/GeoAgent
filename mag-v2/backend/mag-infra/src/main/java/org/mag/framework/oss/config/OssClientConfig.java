package org.mag.framework.oss.config;

import lombok.Builder;
import lombok.EqualsAndHashCode;
import org.mag.common.core.StringUtils;
import org.mag.framework.core.constant.SystemConstants;
import org.mag.framework.oss.constant.OssConstant;
import org.mag.framework.oss.enums.AccessPolicy;
import org.mag.framework.oss.properties.OssProperties;

import java.io.Serial;
import java.io.Serializable;
import java.util.Optional;

/**
 * 存储客户端配置（mag 本地磁盘实现）。
 * <p>
 * 保留旧系统 org.dromara.common.oss.config.OssClientConfig 的外部语义：
 * {@code formProperties(OssProperties)} 与 {@code accessControlPolicyConfig()}，
 * 但去掉 AWS Region / S3 相关字段。
 *
 * @author mag-v2
 */
@Builder
@EqualsAndHashCode
public class OssClientConfig implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * 访问端点（本地实现可存放根目录提示，仅作展示/兼容）
     */
    private final String endpoint;

    /**
     * 自定义域名
     */
    private final String domain;

    /**
     * 前缀
     */
    private final String prefix;

    /**
     * 存储桶
     */
    private final String bucket;

    /**
     * 是否使用HTTPS协议
     */
    private final boolean useHttps;

    /**
     * ACL访问策略配置
     */
    private final AccessControlPolicyConfig accessControlPolicyConfig;

    public Optional<String> endpoint() {
        return Optional.ofNullable(endpoint);
    }

    public Optional<String> domain() {
        return Optional.ofNullable(domain);
    }

    public Optional<String> prefix() {
        return Optional.ofNullable(prefix);
    }

    public Optional<String> bucket() {
        return Optional.ofNullable(bucket);
    }

    public boolean useHttps() {
        return useHttps;
    }

    /**
     * ACL访问策略配置。
     */
    public AccessControlPolicyConfig accessControlPolicyConfig() {
        return accessControlPolicyConfig == null ? AccessControlPolicyConfig.DEFAULT : accessControlPolicyConfig;
    }

    /**
     * 根据 OSS 配置属性构建客户端配置。
     *
     * @param properties OSS 配置属性
     * @return 客户端配置
     */
    public static OssClientConfig formProperties(OssProperties properties) {
        return builder()
            .endpoint(properties.getEndpoint())
            .domain(properties.getDomainUrl())
            .prefix(properties.getPrefix())
            .bucket(properties.getBucketName())
            .useHttps(SystemConstants.YES.equals(properties.getIsHttps()))
            .accessControlPolicyConfig(resolveAccessControlPolicy(properties.getAccessPolicy()))
            .build();
    }

    /**
     * 解析 ACL 访问策略配置。
     *
     * @param accessPolicyString 访问策略字符串
     * @return ACL 访问策略配置
     */
    private static AccessControlPolicyConfig resolveAccessControlPolicy(String accessPolicyString) {
        // 绝大多数云厂商不允许操作 ACL，默认禁用；当前业务只用访问策略判断是否生成预签名 URL。
        if (StringUtils.isBlank(accessPolicyString)) {
            return AccessControlPolicyConfig.DEFAULT;
        }
        return AccessControlPolicyConfig.builder()
            .enabled(true)
            .accessPolicy(AccessPolicy.formType(accessPolicyString))
            .build();
    }

    /**
     * 兼容旧配置：CLOUD_SERVICE 常量保留（本地实现不再据此推断路径风格）。
     */
    public static String[] cloudServices() {
        return OssConstant.CLOUD_SERVICE;
    }

}
