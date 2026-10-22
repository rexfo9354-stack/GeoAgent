package org.mag.domain.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@TableName("device_cert")
public class MagDeviceCert {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long tenantId;
    private Long deviceId;
    private String certSn;
    private String certPem;
    private LocalDateTime notBefore;
    private LocalDateTime notAfter;
    private String status;
    private LocalDateTime revokedAt;
    private String revokedReason;
    private LocalDateTime createdAt;
}