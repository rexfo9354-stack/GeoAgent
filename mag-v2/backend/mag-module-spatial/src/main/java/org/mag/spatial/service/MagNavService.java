package org.mag.spatial.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.mag.common.core.PageResult;
import org.mag.spatial.entity.MagNavResult;
import org.mag.spatial.mapper.MagNavResultMapper;
import org.mag.domain.page.PageQuery;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "mag.spatial", name = "api-enabled", havingValue = "true", matchIfMissing = true)
public class MagNavService {

    private final MagNavResultMapper navResultMapper;

    public PageResult<MagNavResult> list(MagNavResult query, PageQuery pageQuery) {
        Page<MagNavResult> page = pageQuery.build();
        navResultMapper.selectPage(page, condition(query));
        return PageResult.build(page.getRecords(), page.getTotal());
    }

    public MagNavResult info(Long id) {
        return navResultMapper.selectById(id);
    }

    public void add(MagNavResult bo) {
        navResultMapper.insert(bo);
    }

    private LambdaQueryWrapper<MagNavResult> condition(MagNavResult q) {
        MagNavResult probe = q != null ? q : new MagNavResult();
        return new LambdaQueryWrapper<MagNavResult>()
            .eq(probe.getTaskId() != null, MagNavResult::getTaskId, probe.getTaskId())
            .eq(probe.getDeviceId() != null, MagNavResult::getDeviceId, probe.getDeviceId())
            .orderByDesc(MagNavResult::getTs);
    }
}
