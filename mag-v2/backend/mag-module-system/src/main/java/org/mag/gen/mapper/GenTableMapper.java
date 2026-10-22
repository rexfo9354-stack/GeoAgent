package org.mag.gen.mapper;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import org.mag.framework.mybatis.core.mapper.BaseMapperPlus;
import org.mag.gen.domain.GenTable;

import java.util.List;

/**
 * 业务 数据层
 *
 * @author Lion Li
 */
@InterceptorIgnore(dataPermission = "true", tenantLine = "true")
public interface GenTableMapper extends BaseMapperPlus<GenTable, GenTable> {

    /**
     * 查询指定数据源下的所有表名列表
     *
     * @param dataName 数据源名称，用于选择不同的数据源
     * @return 当前数据库中的表名列表
     */
    List<String> selectTableNameList(String dataName);
}