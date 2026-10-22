package org.mag.domain.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 用户信息表 sys_user（沿用 ry-vue 原表，DDL 冻结）。
 *
 * @author mag-v2
 */
@Data
@TableName("sys_user")
public class SysUser implements Serializable {

    @TableId(value = "user_id", type = IdType.ASSIGN_ID)
    private Long userId;

    private Long deptId;

    private String userName;

    private String nickName;

    private String userType;

    /** 头像地址（OSS 资源 id，bigint） */
    private Long avatar;

    private String password;

    /** 账号状态：0 正常 1 停用 */
    private String status;

    /** 删除标志：0 存在 1 删除 */
    private String delFlag;

    private String loginIp;

    private LocalDateTime loginDate;

    private Long tenantId;

    private Long createBy;

    private Long updateBy;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    private String remark;
}