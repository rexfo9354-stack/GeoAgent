package org.mag.mission.vo;

import lombok.Data;
import org.mag.mission.entity.MagWaypointPhoto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 航点照片视图（不暴露磁盘路径，object_key 仅服务端使用）。 */
@Data
public class MagWaypointPhotoVo {

    private Long id;
    private Long missionId;
    private Integer waypointIndex;
    private Long deviceId;
    private String fileName;
    private String contentType;
    private Long fileSize;
    private String sha256;
    private LocalDateTime capturedAt;
    private BigDecimal lon;
    private BigDecimal lat;
    private Double altitude;
    private String remark;
    private String createdBy;
    private LocalDateTime createdAt;

    public static MagWaypointPhotoVo from(MagWaypointPhoto photo) {
        MagWaypointPhotoVo vo = new MagWaypointPhotoVo();
        vo.setId(photo.getId());
        vo.setMissionId(photo.getMissionId());
        vo.setWaypointIndex(photo.getWaypointIndex());
        vo.setDeviceId(photo.getDeviceId());
        vo.setFileName(photo.getFileName());
        vo.setContentType(photo.getContentType());
        vo.setFileSize(photo.getFileSize());
        vo.setSha256(photo.getSha256());
        vo.setCapturedAt(photo.getCapturedAt());
        vo.setLon(photo.getLon());
        vo.setLat(photo.getLat());
        vo.setAltitude(photo.getAltitude());
        vo.setRemark(photo.getRemark());
        vo.setCreatedBy(photo.getCreatedBy());
        vo.setCreatedAt(photo.getCreatedAt());
        return vo;
    }
}
