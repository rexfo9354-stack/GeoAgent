package org.mag.product.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.mag.common.core.PageResult;
import org.mag.common.core.StringUtils;
import org.mag.product.entity.MagDataSource;
import org.mag.product.mapper.MagDataSourceMapper;
import org.mag.domain.page.PageQuery;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.util.Arrays;

@Service
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "mag.product", name = "api-enabled", havingValue = "true", matchIfMissing = true)
public class MagDataSourceService {

    private final MagDataSourceMapper dataSourceMapper;

    public PageResult<MagDataSource> list(MagDataSource query, PageQuery pageQuery) {
        Page<MagDataSource> page = pageQuery.build();
        dataSourceMapper.selectPage(page, condition(query));
        return PageResult.build(page.getRecords(), page.getTotal());
    }

    public MagDataSource info(Long id) {
        return dataSourceMapper.selectById(id);
    }

    public void add(MagDataSource bo) {
        dataSourceMapper.insert(bo);
    }

    public void edit(MagDataSource bo) {
        dataSourceMapper.updateById(bo);
    }

    public void remove(Long[] ids) {
        dataSourceMapper.deleteByIds(Arrays.stream(ids).toList());
    }

    private LambdaQueryWrapper<MagDataSource> condition(MagDataSource q) {
        MagDataSource probe = q != null ? q : new MagDataSource();
        return new LambdaQueryWrapper<MagDataSource>()
            .eq(StringUtils.isNotBlank(probe.getSourceType()), MagDataSource::getSourceType, probe.getSourceType())
            .eq(StringUtils.isNotBlank(probe.getStatus()), MagDataSource::getStatus, probe.getStatus())
            .like(StringUtils.isNotBlank(probe.getName()), MagDataSource::getName, probe.getName())
            .orderByDesc(MagDataSource::getCreatedAt);
    }
}
