package org.mag.device.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@TableName("gw_connection")
public class MagGwConnection {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long tenantId;
    private Long deviceId;
    private String proto;
    private String sessionId;
    private Long rateBps;
    private Long cacheBytes;
    private String serverHost;
    private String status;
    private LocalDateTime connectedAt;
    private LocalDateTime lastHeartbeat;
    private LocalDateTime createdAt;
}
