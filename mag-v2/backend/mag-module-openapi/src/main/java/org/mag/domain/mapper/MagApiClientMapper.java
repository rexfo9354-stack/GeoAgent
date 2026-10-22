package org.mag.domain.mapper;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.mag.domain.entity.MagApiClient;

@InterceptorIgnore(tenantLine = "true")
@Mapper
public interface MagApiClientMapper extends BaseMapper<MagApiClient> {
}
