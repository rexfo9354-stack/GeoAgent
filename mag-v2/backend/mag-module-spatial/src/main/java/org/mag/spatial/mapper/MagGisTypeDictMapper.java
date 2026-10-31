package org.mag.spatial.mapper;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.mag.spatial.entity.MagGisTypeDict;

import java.util.List;
import java.util.Map;

@InterceptorIgnore(tenantLine = "true")
@Mapper
public interface MagGisTypeDictMapper extends BaseMapper<MagGisTypeDict> {

    @Select("""
        SELECT obj_type AS objType, COUNT(*) AS cnt
        FROM spatial_object
        WHERE status NOT IN ('deleted','hidden')
        AND (#{projectId} IS NULL OR project_id = #{projectId})
        GROUP BY obj_type
        """)
    List<Map<String, Object>> countInstancesByObjType(@Param("projectId") Long projectId);
}
