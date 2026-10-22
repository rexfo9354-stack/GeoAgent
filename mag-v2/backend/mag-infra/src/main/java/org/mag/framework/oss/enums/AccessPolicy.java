package org.mag.framework.oss.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;
import org.mag.framework.oss.exception.S3StorageException;

import java.util.Arrays;

/**
 * 访问策略。
 * <p>
 * mag 本地磁盘实现仅保留策略类型（用于判断是否生成临时 URL），
 * 去掉旧系统依赖的 AWS S3 ACL 枚举。
 *
 * @author mag-v2
 */
@Getter
@AllArgsConstructor
public enum AccessPolicy {

    /**
     * 私有
     */
    PRIVATE(0),

    /**
     * 公有读写
     */
    PUBLIC_READ_WRITE(1),

    /**
     * 公有只读
     */
    PUBLIC_READ(2);

    /**
     * 访问策略类型
     */
    private final Integer type;

    /**
     * 根据策略类型查找访问策略。
     *
     * @param type 策略类型
     * @return 访问策略
     */
    public static AccessPolicy formType(String type) {
        return Arrays.stream(values())
            .filter(policy -> policy.getType().toString().equals(type))
            .findFirst()
            .orElseThrow(() -> S3StorageException.form("'type' not found By " + type));
    }

}
