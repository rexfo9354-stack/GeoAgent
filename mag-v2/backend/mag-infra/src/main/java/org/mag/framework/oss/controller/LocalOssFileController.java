package org.mag.framework.oss.controller;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.mag.framework.oss.config.LocalOssProperties;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * 本地对象存储文件访问控制器。
 * <p>
 * 对应 {@code mag.oss.url-prefix}（默认 {@code /resource/oss/file}）下按 Key 读取本地文件。
 * 该路径在 Sa-Token 免登录名单中（见 SaTokenWebConfig），供前端直接展示/下载已上传文件。
 *
 * @author mag-v2
 */
@RequiredArgsConstructor
@RestController
public class LocalOssFileController {

    private static final String FILE_URI_PREFIX = "/resource/oss/file/";

    private final LocalOssProperties localOssProperties;

    /**
     * 按存储 Key 读取本地文件。
     *
     * @param request 请求对象
     * @return 文件响应
     */
    @GetMapping("/resource/oss/file/**")
    public ResponseEntity<Resource> get(HttpServletRequest request) {
        String uri = request.getRequestURI();
        int idx = uri.indexOf(FILE_URI_PREFIX);
        if (idx < 0) {
            return ResponseEntity.notFound().build();
        }
        String key = URLDecoder.decode(uri.substring(idx + FILE_URI_PREFIX.length()), StandardCharsets.UTF_8);
        Path base = Paths.get(localOssProperties.getLocalPath()).toAbsolutePath().normalize();
        Path target = base.resolve(key).normalize();
        if (!target.startsWith(base) || !Files.isRegularFile(target)) {
            return ResponseEntity.notFound().build();
        }
        FileSystemResource resource = new FileSystemResource(target);
        String contentType = "application/octet-stream";
        try {
            String probed = Files.probeContentType(target);
            if (probed != null) {
                contentType = probed;
            }
        } catch (Exception ignored) {
            // 探测失败时使用默认二进制类型
        }
        return ResponseEntity.ok()
            .header(HttpHeaders.CACHE_CONTROL, "max-age=86400")
            .contentType(MediaType.parseMediaType(contentType))
            .body(resource);
    }

}
