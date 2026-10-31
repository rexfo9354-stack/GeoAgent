package org.mag.spatial.vo;

import lombok.Data;
import org.mag.spatial.entity.MagSpatialObject;

import java.util.List;
import java.util.Map;

/** GIS 页一次性加载：空间对象 + 行政区划树 */
@Data
public class MagGisBootstrapVo {

    private List<MagSpatialObject> spatials;
    /** 与原型 gis-hierarchy.js 结构一致 */
    private List<Map<String, Object>> hierarchy;
}
