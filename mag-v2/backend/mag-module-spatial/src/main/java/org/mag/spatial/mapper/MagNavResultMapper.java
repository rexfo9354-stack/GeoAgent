package org.mag.spatial.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.mag.spatial.entity.MagNavResult;

import java.util.List;
import java.util.Map;

@Mapper
public interface MagNavResultMapper extends BaseMapper<MagNavResult> {

    /** 各任务航迹点统计（数据分析页任务下拉的“有数据/区域”标记，单条聚合查询）。 */
    @Select("""
        SELECT task_id AS taskId, COUNT(*) AS pointCount, MIN(ts) AS minTs, MAX(ts) AS maxTs,
               MIN(lat) AS minLat, MAX(lat) AS maxLat, MIN(lon) AS minLon, MAX(lon) AS maxLon
        FROM nav_result GROUP BY task_id
        """)
    List<Map<String, Object>> selectTaskNavStats();
}