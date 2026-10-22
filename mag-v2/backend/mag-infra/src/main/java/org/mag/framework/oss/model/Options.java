package org.mag.framework.oss.model;

import lombok.AccessLevel;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;

import java.util.HashMap;
import java.util.Map;

/**
 * 上传可选项。
 * <p>
 * mag 本地磁盘实现去掉 AWS S3 传输监听器等依赖，仅保留文件长度、
 * 内容类型与自定义元数据。
 *
 * @author mag-v2
 */
@Data
@EqualsAndHashCode
@Accessors(chain = true)
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public class Options {

    /**
     * 文件长度
     */
    private Long length;

    /**
     * 文件MD5摘要
     */
    private String md5Digest;

    /**
     * 内容类型
     */
    private String contentType;

    /**
     * 元数据
     */
    private Map<String, String> metadata;

    /**
     * 添加元数据项
     */
    public Options addMetadataItem(String key, String value) {
        if (this.metadata == null) {
            this.metadata = new HashMap<>();
        }
        this.metadata.put(key, value);
        return this;
    }

    /**
     * 创建可选项对象
     */
    public static Options builder() {
        return create();
    }

    /**
     * 创建可选项对象
     */
    public static Options create() {
        return new Options();
    }

}
