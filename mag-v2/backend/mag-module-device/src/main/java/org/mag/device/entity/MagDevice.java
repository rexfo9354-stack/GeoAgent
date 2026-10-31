package org.mag.device.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 终端设备台账 SM-2(8态)
 */
@Data
@TableName("device")
public class MagDevice {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long tenantId;
    /** 归属部门，控制台查询按数据权限过滤 */
    private Long deptId;
    /** 创建人用户名 */
    private String createdBy;
    private String sn;
    private String model;
    private String hardwareVersion;
    private String fwVersion;
    private String mapVersion;
    /** {sensors[],protocols[],max_alt,payload} */
    private String capabilities;
    private String certSn;
    private String onlineStatus;
    private BigDecimal battery;
    private Integer signalQuality;
    private LocalDateTime lastSeen;
    private String params;
    private String status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}