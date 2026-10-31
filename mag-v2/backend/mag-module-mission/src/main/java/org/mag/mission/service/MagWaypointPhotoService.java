package org.mag.mission.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.mag.common.core.StringUtils;
import org.mag.common.core.exception.ServiceException;
import org.mag.mission.api.MagMissionQueryService;
import org.mag.mission.entity.MagMission;
import org.mag.mission.entity.MagWaypointPhoto;
import org.mag.mission.mapper.MagWaypointPhotoMapper;
import org.mag.mission.vo.MagWaypointPhotoVo;
import org.mag.security.MagOperatorContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * 航点照片（上传 / 查询 / 读取 / 删除）。
 *
 * <p>文件落本地卷 {@code mag.upload.waypoint-dir}（容器内默认 /app/uploads/waypoint-photo，compose 用命名卷持久化），
 * 元数据落 {@code mag_waypoint_photo}；访问控制统一经任务域数据权限校验。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MagWaypointPhotoService {

    private static final long MAX_BYTES = 15L * 1024 * 1024;
    private static final int MAX_LIST = 500;
    /** 白名单：MIME → 落盘扩展名（以白名单决定扩展名，避免使用用户文件名中的路径/后缀）。 */
    private static final Map<String, String> ALLOWED_TYPES = Map.of(
        "image/jpeg", "jpg",
        "image/png", "png",
        "image/webp", "webp",
        "image/gif", "gif"
    );
    private static final List<DateTimeFormatter> TIME_FORMATS = List.of(
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"),
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"),
        DateTimeFormatter.ISO_LOCAL_DATE_TIME
    );

    private final MagWaypointPhotoMapper photoMapper;
    private final MagMissionQueryService missionQuery;

    @Value("${mag.upload.waypoint-dir:/app/uploads/waypoint-photo}")
    private String baseDir;

    public MagWaypointPhotoVo upload(MultipartFile file, Long missionId, Integer waypointIndex, Long deviceId,
                                     BigDecimal lon, BigDecimal lat, Double altitude, String capturedAt, String remark) {
        MagMission mission = requireMission(missionId);
        if (file == null || file.isEmpty()) {
            throw new ServiceException("照片文件不能为空");
        }
        String contentType = file.getContentType() == null ? "" : file.getContentType().toLowerCase(Locale.ROOT);
        String ext = ALLOWED_TYPES.get(contentType);
        if (ext == null) {
            throw new ServiceException("仅支持 JPEG/PNG/WEBP/GIF 图片，当前类型：" + contentType);
        }
        if (file.getSize() > MAX_BYTES) {
            throw new ServiceException("图片不能超过 15MB");
        }

        Path missionDir = rootDir().resolve(String.valueOf(missionId));
        Path target = missionDir.resolve(UUID.randomUUID().toString().replace("-", "") + "." + ext);
        String sha256;
        try {
            Files.createDirectories(missionDir);
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (InputStream in = new DigestInputStream(file.getInputStream(), digest)) {
                Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
            }
            sha256 = HexFormat.of().formatHex(digest.digest());
        } catch (IOException | NoSuchAlgorithmException e) {
            deleteQuietly(target);
            throw new ServiceException("照片保存失败：" + e.getMessage());
        }

        MagWaypointPhoto photo = new MagWaypointPhoto();
        photo.setMissionId(missionId);
        photo.setTenantId(mission.getTenantId());
        photo.setWaypointIndex(waypointIndex == null ? 0 : Math.max(0, waypointIndex));
        photo.setDeviceId(deviceId);
        photo.setFileName(StringUtils.substring(safeName(file.getOriginalFilename()), 0, 200));
        photo.setObjectKey(missionId + "/" + target.getFileName());
        photo.setContentType(contentType);
        photo.setFileSize(file.getSize());
        photo.setSha256(sha256);
        photo.setCapturedAt(parseTime(capturedAt));
        photo.setLon(lon);
        photo.setLat(lat);
        photo.setAltitude(altitude);
        photo.setRemark(StringUtils.substring(remark, 0, 255));
        photo.setCreatedBy(MagOperatorContext.current());
        photo.setCreatedAt(LocalDateTime.now());
        try {
            photoMapper.insert(photo);
        } catch (RuntimeException e) {
            deleteQuietly(target);
            throw e;
        }
        return MagWaypointPhotoVo.from(photo);
    }

    public List<MagWaypointPhotoVo> list(Long missionId, Integer waypointIndex) {
        requireMission(missionId);
        List<MagWaypointPhoto> photos = photoMapper.selectList(new LambdaQueryWrapper<MagWaypointPhoto>()
            .eq(MagWaypointPhoto::getMissionId, missionId)
            .eq(waypointIndex != null, MagWaypointPhoto::getWaypointIndex, waypointIndex)
            .orderByAsc(MagWaypointPhoto::getWaypointIndex)
            .orderByDesc(MagWaypointPhoto::getId)
            .last("LIMIT " + MAX_LIST));
        return photos.stream().map(MagWaypointPhotoVo::from).toList();
    }

    /** 鉴权后返回磁盘文件（供 /file/{id} 以内联方式输出）。 */
    public PhotoFile loadFile(Long id) {
        MagWaypointPhoto photo = requirePhoto(id);
        requireMission(photo.getMissionId());
        Path root = rootDir();
        Path path = root.resolve(photo.getObjectKey()).normalize();
        if (!path.startsWith(root)) {
            throw new ServiceException("非法文件路径");
        }
        if (!Files.isRegularFile(path)) {
            throw new ServiceException("照片文件缺失，请重新上传");
        }
        return new PhotoFile(path, photo.getFileName(), photo.getContentType());
    }

    public void delete(Long id) {
        MagWaypointPhoto photo = requirePhoto(id);
        requireMission(photo.getMissionId());
        photoMapper.deleteById(id);
        Path root = rootDir();
        Path path = root.resolve(photo.getObjectKey()).normalize();
        if (path.startsWith(root)) {
            deleteQuietly(path);
        }
    }

    private MagMission requireMission(Long missionId) {
        if (missionId == null) {
            throw new ServiceException("missionId 不能为空");
        }
        return missionQuery.findScopedById(missionId)
            .orElseThrow(() -> new ServiceException("任务不存在或无权访问"));
    }

    private MagWaypointPhoto requirePhoto(Long id) {
        MagWaypointPhoto photo = id == null ? null : photoMapper.selectById(id);
        if (photo == null) {
            throw new ServiceException("照片不存在：" + id);
        }
        return photo;
    }

    private Path rootDir() {
        return Path.of(baseDir).toAbsolutePath().normalize();
    }

    private static String safeName(String originalName) {
        if (StringUtils.isBlank(originalName)) {
            return "photo";
        }
        String name = originalName.replace('\\', '/');
        return name.substring(name.lastIndexOf('/') + 1);
    }

    private static LocalDateTime parseTime(String raw) {
        if (StringUtils.isBlank(raw)) {
            return null;
        }
        String value = raw.trim().replace(' ', 'T');
        for (DateTimeFormatter formatter : TIME_FORMATS) {
            try {
                return LocalDateTime.parse(value, formatter);
            } catch (DateTimeParseException ignored) {
                // try next pattern
            }
        }
        throw new ServiceException("拍摄时间格式不正确：" + raw);
    }

    private static void deleteQuietly(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException e) {
            log.warn("航点照片文件删除失败: {}", path, e);
        }
    }

    /** 照片文件定位结果（控制层据此输出内联资源）。 */
    public record PhotoFile(Path path, String fileName, String contentType) {
    }
}
