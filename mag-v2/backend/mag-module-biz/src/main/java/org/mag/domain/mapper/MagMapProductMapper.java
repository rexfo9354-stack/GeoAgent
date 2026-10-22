package org.mag.domain.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.mag.domain.entity.MagMapProduct;

@Mapper
public interface MagMapProductMapper extends BaseMapper<MagMapProduct> {
}