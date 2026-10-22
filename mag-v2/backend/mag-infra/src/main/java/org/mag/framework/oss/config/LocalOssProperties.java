package org.mag.framework.oss.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * mag 本地对象存储配置。
 * <p>
 * 旧系统 OSS 走 S3 云服务端；mag-v2 先落地本地磁盘实现（契约不变），
 * 通过本配置指定落盘根目录与对外访问前缀。后续切换云厂商对象存储时，
 * 仅替换 client 实现，不影响 SysOss 业务层。
 *
 * @author mag-v2
 */
@Data
@Component
@ConfigurationProperties(prefix = "mag.oss")
public class LocalOssProperties {

    /**
     * 本地落盘根目录（相对路径以进程工作目录为基准）
     */
    private String localPath = "./data/oss";

    /**
     * 对外访问 URL 前缀（相对前缀经网关/同源访问，绝对前缀可直接拼接域名）
     */
    private String urlPrefix = "/resource/oss/file";

}
