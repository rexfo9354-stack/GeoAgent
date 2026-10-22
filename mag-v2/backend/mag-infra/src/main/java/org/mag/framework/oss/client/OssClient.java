package org.mag.framework.oss.client;

import org.mag.framework.oss.config.OssClientConfig;
import org.mag.framework.oss.model.GetObjectResult;
import org.mag.framework.oss.model.Options;
import org.mag.framework.oss.model.PutObjectResult;

import java.io.File;
import java.io.InputStream;
import java.time.Duration;
import java.util.function.BiFunction;
import java.util.function.Function;

/**
 * 对象存储客户端接口（mag 本地磁盘实现）。
 * <p>
 * 仅保留旧系统 org.dromara.common.oss.client.OssClient 中被
 * system 业务层实际使用的方法，去掉 AWS S3 专有 API。
 *
 * @author mag-v2
 */
public interface OssClient extends AutoCloseable {

    /**
     * 存储客户端ID
     */
    String clientId();

    /**
     * 根据原始文件名构建存储路径 Key。
     *
     * @param fileName 原始文件名
     * @return 存储路径 Key
     */
    String buildPathKey(String fileName);

    /**
     * 上传文件流。
     *
     * @param key           存储路径 Key
     * @param in            文件输入流
     * @param contentLength 文件长度
     * @param options       可选项
     * @return 上传结果
     */
    PutObjectResult upload(String key, InputStream in, long contentLength, Options options);

    /**
     * 上传本地文件。
     *
     * @param key     存储路径 Key
     * @param file    本地文件
     * @param options 可选项
     * @return 上传结果
     */
    PutObjectResult upload(String key, File file, Options options);

    /**
     * 下载文件并交给转换器处理。
     *
     * @param key                 存储路径 Key
     * @param downloadTransformer 下载转换器
     * @return 转换结果
     */
    <T> T download(String key, BiFunction<GetObjectResult, InputStream, T> downloadTransformer);

    /**
     * 删除文件。
     *
     * @param key 存储路径 Key
     * @return 是否删除成功
     */
    boolean delete(String key);

    /**
     * 校验客户端配置是否匹配配置动作。
     *
     * @param verifyConfigAction 校验动作
     * @return 是否匹配
     */
    boolean verifyConfig(Function<OssClientConfig, Boolean> verifyConfigAction);

    /**
     * 校验客户端配置是否与给定配置一致。
     *
     * @param verifyConfig 待校验配置
     * @return 是否一致
     */
    boolean verifyConfig(OssClientConfig verifyConfig);

    /**
     * 生成临时访问 URL。
     *
     * @param key         存储路径 Key
     * @param expiredTime 过期时长
     * @return 访问 URL
     */
    String presignGetUrl(String key, Duration expiredTime);

    /**
     * 关闭客户端。
     */
    @Override
    void close();

}
