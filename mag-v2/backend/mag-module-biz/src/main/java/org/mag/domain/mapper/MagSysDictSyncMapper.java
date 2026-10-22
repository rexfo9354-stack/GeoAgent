package org.mag.domain.mapper;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * GIS 类型字典同步至 sys_dict（绕过租户插件）
 */
@InterceptorIgnore(tenantLine = "true")
@Mapper
public interface MagSysDictSyncMapper {

    @Delete("DELETE FROM sys_dict_data WHERE dict_type LIKE 'mag_gis_%'")
    int deleteGisDictData();

    @Delete("DELETE FROM sys_dict_type WHERE dict_type LIKE 'mag_gis_%'")
    int deleteGisDictTypes();

    @Insert("""
        INSERT INTO sys_dict_type (dict_id, dict_name, dict_type, create_dept, create_by, create_time, remark) VALUES
        (1773000000000000001, 'GIS类型-空域管控',     'mag_gis_airspace_control', 1761000000000000103, 1761100000000000001, NOW(), '{"category":"airspace_control","icon":"⛔","categoryCn":"空域管控"}'),
        (1773000000000000002, 'GIS类型-飞行保障设施', 'mag_gis_flight_facility',  1761000000000000103, 1761100000000000001, NOW(), '{"category":"flight_facility","icon":"🛬","categoryCn":"飞行保障设施"}'),
        (1773000000000000003, 'GIS类型-低空交通网络', 'mag_gis_traffic_network',  1761000000000000103, 1761100000000000001, NOW(), '{"category":"traffic_network","icon":"🛤","categoryCn":"低空交通网络"}'),
        (1773000000000000004, 'GIS类型-环境与风险',   'mag_gis_env_risk',         1761000000000000103, 1761100000000000001, NOW(), '{"category":"env_risk","icon":"⚡","categoryCn":"环境与风险"}'),
        (1773000000000000005, 'GIS类型-基础地理底座', 'mag_gis_geo_base',         1761000000000000103, 1761100000000000001, NOW(), '{"category":"geo_base","icon":"🗺","categoryCn":"基础地理底座"}'),
        (1773000000000000006, 'GIS类型-运营与监管',   'mag_gis_ops_regulatory',   1761000000000000103, 1761100000000000001, NOW(), '{"category":"ops_regulatory","icon":"📋","categoryCn":"运营与监管"}'),
        (1773000000000000007, 'GIS类型-行业应用专题', 'mag_gis_industry_topic',   1761000000000000103, 1761100000000000001, NOW(), '{"category":"industry_topic","icon":"🏷","categoryCn":"行业应用专题"}')
        """)
    int insertGisDictTypes();

    @Insert("""
        INSERT INTO sys_dict_data (dict_code, dict_sort, dict_label, dict_value, dict_type, css_class, list_class, is_default, create_dept, create_by, create_time, remark)
        SELECT
          1773000000000010000 + id,
          sort_no,
          label,
          obj_type,
          CONCAT('mag_gis_', category),
          COALESCE(color, ''),
          CASE WHEN is_restrict = 1 THEN 'danger' WHEN is_demo = 1 THEN 'success' ELSE 'default' END,
          'N',
          1761000000000000103,
          1761100000000000001,
          NOW(),
          CONCAT('{"geom":"', IFNULL(geom, ''), '","demo":', IF(is_demo = 1, 'true', 'false'), ',"restrict":', IF(is_restrict = 1, 'true', 'false'),
                 IF(color IS NULL, '', CONCAT(',"color":"', color, '"')), IF(icon IS NULL, '', CONCAT(',"icon":"', icon, '"')),
                 IF(category_cn IS NULL, '', CONCAT(',"categoryCn":"', category_cn, '"')), '}')
        FROM gis_type_dict
        WHERE enabled = 1
        """)
    int insertGisDictDataFromCatalog();

    @Insert("""
        INSERT INTO sys_dict_data (dict_code, dict_sort, dict_label, dict_value, dict_type, css_class, list_class, is_default, create_dept, create_by, create_time, remark)
        VALUES (#{dictCode}, #{dictSort}, #{dictLabel}, #{dictValue}, #{dictType}, #{cssClass}, #{listClass}, 'N', 1761000000000000103, 1761100000000000001, NOW(), #{remark})
        ON DUPLICATE KEY UPDATE
          dict_sort = VALUES(dict_sort),
          dict_label = VALUES(dict_label),
          css_class = VALUES(css_class),
          list_class = VALUES(list_class),
          remark = VALUES(remark),
          update_time = NOW()
        """)
    int upsertDictData(@Param("dictCode") long dictCode,
                       @Param("dictSort") int dictSort,
                       @Param("dictLabel") String dictLabel,
                       @Param("dictValue") String dictValue,
                       @Param("dictType") String dictType,
                       @Param("cssClass") String cssClass,
                       @Param("listClass") String listClass,
                       @Param("remark") String remark);
}
