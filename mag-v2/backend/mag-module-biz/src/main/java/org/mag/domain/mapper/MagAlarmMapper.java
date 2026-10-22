package org.mag.domain.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.mag.domain.entity.MagAlarm;

@Mapper
public interface MagAlarmMapper extends BaseMapper<MagAlarm> {
}