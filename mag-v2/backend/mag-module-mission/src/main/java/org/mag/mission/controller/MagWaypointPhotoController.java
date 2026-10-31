package org.mag.mission.controller;

import lombok.RequiredArgsConstructor;
import org.mag.common.core.R;
import org.mag.mission.service.MagWaypointPhotoService;
import org.mag.mission.vo.MagWaypointPhotoVo;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.util.List;

/**
 * 航点照片：上传 / 按任务（航点）查询 / 内联读取 / 删除。
 *
 * <p>文件读取走已鉴权端点（不走匿名静态目录），前端用带 token 的请求取 Blob 展示。</p>
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/mag/waypoint-photo")
public class MagWaypointPhotoController {

    private final MagWaypointPhotoService photoService;

    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public R<MagWaypointPhotoVo> upload(@RequestPart("file") MultipartFile file,
                                        @RequestParam Long missionId,
                                        @RequestParam(required = false) Integer waypointIndex,
                                        @RequestParam(required = false) Long deviceId,
                                        @RequestParam(required = false) BigDecimal lon,
                                        @RequestParam(required = false) BigDecimal lat,
                                        @RequestParam(required = false) Double altitude,
                                        @RequestParam(required = false) String capturedAt,
                                        @RequestParam(required = false) String remark) {
        return R.ok(photoService.upload(file, missionId, waypointIndex, deviceId, lon, lat, altitude, capturedAt, remark));
    }

    @GetMapping("/list")
    public R<List<MagWaypointPhotoVo>> list(@RequestParam Long missionId,
                                            @RequestParam(required = false) Integer waypointIndex) {
        return R.ok(photoService.list(missionId, waypointIndex));
    }

    @GetMapping("/file/{id}")
    public ResponseEntity<Resource> file(@PathVariable Long id) {
        MagWaypointPhotoService.PhotoFile file = photoService.loadFile(id);
        MediaType mediaType;
        try {
            mediaType = MediaType.parseMediaType(file.contentType());
        } catch (Exception e) {
            mediaType = MediaType.APPLICATION_OCTET_STREAM;
        }
        return ResponseEntity.ok()
            .contentType(mediaType)
            .header(HttpHeaders.CACHE_CONTROL, "private, max-age=3600")
            .body(new FileSystemResource(file.path()));
    }

    @DeleteMapping("/{id}")
    public R<Void> remove(@PathVariable Long id) {
        photoService.delete(id);
        return R.ok();
    }
}
