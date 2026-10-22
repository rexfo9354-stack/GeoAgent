package org.mag.domain.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.mag.domain.entity.MagAuditLog;

@Mapper
public interface MagAuditLogMapper extends BaseMapper<MagAuditLog> {
}