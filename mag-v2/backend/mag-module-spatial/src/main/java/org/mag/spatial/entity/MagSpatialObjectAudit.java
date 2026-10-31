package org.mag.spatial.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("spatial_object_audit")
public class MagSpatialObjectAudit {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long tenantId;
    private Long objId;
    private String objType;
    private String action;
    private Integer version;
    private String oldSnapshot;
    private String newSnapshot;
    private String operator;
    private LocalDateTime createdAt;
}
