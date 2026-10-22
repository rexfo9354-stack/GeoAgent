package org.mag.biz.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.mag.common.core.PageResult;
import org.mag.domain.entity.MagCoverageCell;
import org.mag.domain.mapper.MagCoverageCellMapper;
import org.mag.domain.page.PageQuery;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class MagCoverageService {

    private final MagCoverageCellMapper coverageCellMapper;

    public PageResult<MagCoverageCell> list(MagCoverageCell query, PageQuery pageQuery) {
        Page<MagCoverageCell> page = pageQuery.build();
        coverageCellMapper.selectPage(page, condition(query));
        return PageResult.build(page.getRecords(), page.getTotal());
    }

    public List<MagCoverageCell> byMapId(Long magMapId) {
        return coverageCellMapper.selectList(new LambdaQueryWrapper<MagCoverageCell>()
            .eq(MagCoverageCell::getMagMapId, magMapId)
            .orderByAsc(MagCoverageCell::getCellX)
            .orderByAsc(MagCoverageCell::getCellY));
    }

    private LambdaQueryWrapper<MagCoverageCell> condition(MagCoverageCell q) {
        MagCoverageCell probe = q != null ? q : new MagCoverageCell();
        return new LambdaQueryWrapper<MagCoverageCell>()
            .eq(probe.getMagMapId() != null, MagCoverageCell::getMagMapId, probe.getMagMapId())
            .eq(probe.getCovered() != null, MagCoverageCell::getCovered, probe.getCovered())
            .orderByAsc(MagCoverageCell::getMagMapId)
            .orderByAsc(MagCoverageCell::getCellX)
            .orderByAsc(MagCoverageCell::getCellY);
    }
}
