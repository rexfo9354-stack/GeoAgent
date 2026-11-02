package org.mag.product.dto;

import lombok.Data;

/**
 * 磁图产品三维起伏面网格（写入 {@code mag_map_product.meta_json.surfaceGrid}）。
 *
 * <p>与前端 {@code magScene.ts#MagSurfaceGrid} 一一对应：前端 parseSurfaceGrid 直接读这份结构，
 * 不必再按轨迹点临时铺网格。</p>
 */
@Data
public class SurfaceGridPayload {

    /** 网格中心经度（origin=center 时即中心；origin=sw 时为西南角） */
    private Double originLon;
    /** 网格中心纬度 */
    private Double originLat;
    /** center=以中心为原点（默认）；sw=以左下角为原点 */
    private String origin = "center";
    private Integer cols;
    private Integer rows;
    /** 格距（米） */
    private Double cellM;
    /** 行优先（r*cols+c）的场值数组，长度必须等于 cols*rows */
    private double[] values;
    /** deltaF=磁异常；F=总场 */
    private String field = "deltaF";
    private String unit = "nT";
    private String crs = "EPSG:4326";
    private String rampId = "delta-surface";
    /** 稳健色标范围，缺省按 5%/95% 分位算 */
    private Double vMin;
    private Double vMax;
    /** 场值到垂直高度的缩放（米），缺省 80 */
    private Double zScale;
    /** 参考场模型，例如 IGRF-14 */
    private String magFrame;

    /** 追溯信息：数据来源设备 SN、时间窗、参与测点数、生成方式 */
    private String deviceSn;
    private String windowStart;
    private String windowEnd;
    private Integer frameCount;
    private String algorithm;
}
