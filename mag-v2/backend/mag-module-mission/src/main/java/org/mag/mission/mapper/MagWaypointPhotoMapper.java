package org.mag.mission.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.mag.mission.entity.MagWaypointPhoto;

/**
 * 航点照片。访问控制由任务域校验（mission 数据权限）后按 mission_id 读取。
 */
@Mapper
public interface MagWaypointPhotoMapper extends BaseMapper<MagWaypointPhoto> {
}
