package org.mag.framework.oss.client;

import cn.hutool.core.util.IdUtil;
import lombok.extern.slf4j.Slf4j;
import org.mag.framework.oss.config.LocalOssProperties;
import org.mag.framework.oss.config.OssClientConfig;
import org.mag.framework.oss.exception.S3StorageException;
import org.mag.framework.oss.model.GetObjectResult;
import org.mag.framework.oss.model.Options;
import org.mag.framework.oss.model.PutObjectResult;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URLConnection;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.Function;

/**
 * 本地磁盘对象存储客户端。
 * <p>
 * 与旧系统 S3 客户端保持相同的对外行为契约：上传返回 URL/Key/ETag/大小，
 * 下载按 Key 读取并回传内容类型与大小，删除按 Key 移除。文件落在
 * {@code mag.oss.local-path} 目录，URL 为 {@code mag.oss.url-prefix + "/" + key}。
 *
 * @author mag-v2
 */
@Slf4j
public class LocalOssClientImpl implements OssClient {

    private final String clientId;

    private final OssClientConfig config;

    private final Path basePath;

    private final String urlPrefix;

    public LocalOssClientImpl(String clientId, OssClientConfig config, LocalOssProperties local) {
        this.clientId = clientId;
        this.config = config;
        this.basePath = Paths.get(local.getLocalPath()).toAbsolutePath().normalize();
        String prefix = local.getUrlPrefix();
        this.urlPrefix = prefix != null && prefix.endsWith("/") ? prefix.substring(0, prefix.length() - 1) : prefix;
    }

    @Override
    public String clientId() {
        return clientId;
    }

    @Override
    public String buildPathKey(String fileName) {
        String ext = "";
        if (fileName != null) {
            int dot = fileName.lastIndexOf('.');
            if (dot >= 0) {
                ext = fileName.substring(dot);
            }
        }
        String prefix = config.prefix().orElse("");
        if (!prefix.isEmpty() && !prefix.endsWith("/")) {
            prefix = prefix + "/";
        }
        while (prefix.startsWith("/")) {
            prefix = prefix.substring(1);
        }
        String datePath = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy/MM/dd"));
        return prefix + datePath + "/" + IdUtil.fastSimpleUUID() + ext;
    }

    @Override
    public PutObjectResult upload(String key, InputStream in, long contentLength, Options options) {
        Path target = resolveKey(key);
        try {
            Files.createDirectories(target.getParent());
            long size;
            try (OutputStream os = Files.newOutputStream(target, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING)) {
                size = in.transferTo(os);
            }
            return PutObjectResult.form(urlForKey(key), key, md5(target), size);
        } catch (IOException e) {
            throw S3StorageException.form("本地存储写入失败: " + key, e);
        }
    }

    @Override
    public PutObjectResult upload(String key, File file, Options options) {
        Path target = resolveKey(key);
        try {
            Files.createDirectories(target.getParent());
            Files.copy(file.toPath(), target, StandardCopyOption.REPLACE_EXISTING);
            return PutObjectResult.form(urlForKey(key), key, md5(target), Files.size(target));
        } catch (IOException e) {
            throw S3StorageException.form("本地存储写入失败: " + key, e);
        }
    }

    @Override
    public <T> T download(String key, BiFunction<GetObjectResult, InputStream, T> downloadTransformer) {
        Path target = resolveKey(key);
        if (!Files.isRegularFile(target)) {
            throw S3StorageException.form("文件不存在: " + key);
        }
        try (InputStream in = Files.newInputStream(target)) {
            GetObjectResult result = GetObjectResult.form(
                key,
                md5(target),
                LocalDateTime.now(),
                Files.size(target),
                mimeType(target),
                null, null, null, null,
                Map.of()
            );
            return downloadTransformer.apply(result, in);
        } catch (IOException e) {
            throw S3StorageException.form("本地存储读取失败: " + key, e);
        }
    }

    @Override
    public boolean delete(String key) {
        try {
            return Files.deleteIfExists(resolveKey(key));
        } catch (IOException e) {
            throw S3StorageException.form("本地存储删除失败: " + key, e);
        }
    }

    @Override
    public boolean verifyConfig(Function<OssClientConfig, Boolean> verifyConfigAction) {
        return Boolean.TRUE.equals(verifyConfigAction.apply(config));
    }

    @Override
    public boolean verifyConfig(OssClientConfig verifyConfig) {
        return config.equals(verifyConfig);
    }

    @Override
    public String presignGetUrl(String key, Duration expiredTime) {
        // 本地磁盘不做签名，直接返回访问地址
        return urlForKey(key);
    }

    @Override
    public void close() {
        // 本地实现无需释放资源
    }

    /**
     * 将 Key 解析为本地绝对路径，并防止路径穿越。
     */
    private Path resolveKey(String key) {
        Path target = basePath.resolve(key).normalize();
        if (!target.startsWith(basePath)) {
            throw S3StorageException.form("非法的存储路径: " + key);
        }
        return target;
    }

    private String urlForKey(String key) {
        return urlPrefix + "/" + key;
    }

    private static String mimeType(Path path) {
        String type = URLConnection.guessContentTypeFromName(path.getFileName().toString());
        return type == null ? "application/octet-stream" : type;
    }

    private static String md5(Path path) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("MD5");
            try (InputStream in = Files.newInputStream(path)) {
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) != -1) {
                    digest.update(buf, 0, n);
                }
            }
            StringBuilder sb = new StringBuilder();
            for (byte b : digest.digest()) {
                sb.append(String.format(Locale.ROOT, "%02x", b));
            }
            return sb.toString();
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException(e);
        }
    }

}
