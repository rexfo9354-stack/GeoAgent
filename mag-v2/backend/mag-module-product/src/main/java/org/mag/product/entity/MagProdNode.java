package org.mag.product.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("prod_node")
public class MagProdNode {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long tenantId;
    private String addr;
    private Integer capacity;
    @TableField("`load`")
    private Integer load;
    private String health;
    private LocalDateTime lastHeartbeat;
    private LocalDateTime registeredAt;
}
