package org.mag.product.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.mag.product.entity.MagMapProduct;

import java.util.List;
import java.util.Map;

@Mapper
public interface MagMapProductMapper extends BaseMapper<MagMapProduct> {

    @Select("SELECT status AS code, COUNT(*) AS cnt FROM mag_map_product GROUP BY status")
    List<Map<String, Object>> countByStatus();
}