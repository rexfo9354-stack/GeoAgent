package org.mag.domain.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 操作审计（哈希链）
 */
@Data
@TableName("audit_log")
public class MagAuditLog {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long tenantId;
    private String operator;
    private String subjectType;
    private String action;
    private String resource;
    private String detail;
    private String ip;
    private String userAgent;
    private LocalDateTime ts;
    private String prevHash;
    private String hash;
}