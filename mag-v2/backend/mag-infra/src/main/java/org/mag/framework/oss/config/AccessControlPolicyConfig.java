package org.mag.framework.oss.config;

import lombok.Builder;
import org.mag.framework.oss.enums.AccessPolicy;

import java.io.Serial;
import java.io.Serializable;

/**
 * 对象存储访问策略配置。
 * <p>
 * mag 本地磁盘实现去掉 AWS S3 ACL 依赖，仅保留策略类型用于判断是否生成临时 URL。
 *
 * @author mag-v2
 */
@Builder
public class AccessControlPolicyConfig implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * 是否启用ACL
     */
    private final boolean enabled;

    /**
     * 访问策略
     */
    private final AccessPolicy accessPolicy;

    /**
     * 默认访问策略配置
     */
    public static final AccessControlPolicyConfig DEFAULT = AccessControlPolicyConfig.builder()
        .enabled(false)
        .accessPolicy(AccessPolicy.PUBLIC_READ_WRITE)
        .build();

    /**
     * 是否启用ACL。
     */
    public boolean enabled() {
        return enabled;
    }

    /**
     * 获取访问策略，未配置时返回默认策略。
     */
    public AccessPolicy accessPolicy() {
        return accessPolicy == null ? AccessPolicy.PUBLIC_READ_WRITE : accessPolicy;
    }

}
