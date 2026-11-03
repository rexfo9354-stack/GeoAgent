package org.mag.spatial.vo;

import java.math.BigDecimal;

import lombok.Data;

@Data
public class MagSpatialConflictItemVo {

    private Long objectId;
    private String objType;
    private String name;
    private String intersectType;
    /** 空域高度下限（米），null 表示贴地 */
    private BigDecimal altitudeMin;
    /** 空域高度上限（米），null 表示无限高 */
    private BigDecimal altitudeMax;
    /** 本次判定是否做了高度维过滤（false 表示未提供高度、退化为平面判定） */
    private Boolean altitudeChecked;
}
