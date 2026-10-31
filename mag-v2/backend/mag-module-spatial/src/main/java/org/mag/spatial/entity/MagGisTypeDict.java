package org.mag.spatial.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * GIS 空间对象类型字典 gis_type_dict
 */
@Data
@TableName("gis_type_dict")
public class MagGisTypeDict {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private String category;
    @TableField("category_cn")
    private String categoryCn;
    private String objType;
    private String label;
    private String icon;
    private String geom;
    @TableField("is_demo")
    private Integer isDemo;
    private String color;
    @TableField("is_restrict")
    private Integer isRestrict;
    @TableField("sort_no")
    private Integer sortNo;
    private Integer enabled;
    private String remark;
}
