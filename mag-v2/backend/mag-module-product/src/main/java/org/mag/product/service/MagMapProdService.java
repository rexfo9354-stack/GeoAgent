package org.mag.product.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.mag.common.core.PageResult;
import org.mag.common.core.StringUtils;
import org.mag.product.entity.MagMapProduct;
import org.mag.product.mapper.MagMapProductMapper;
import org.mag.domain.page.PageQuery;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.util.Arrays;

@Service
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "mag.product", name = "api-enabled", havingValue = "true", matchIfMissing = true)
public class MagMapProdService {

    private final MagMapProductMapper mapProductMapper;

    public PageResult<MagMapProduct> list(MagMapProduct query, PageQuery pageQuery) {
        Page<MagMapProduct> page = pageQuery.build();
        mapProductMapper.selectPage(page, condition(query));
        return PageResult.build(page.getRecords(), page.getTotal());
    }

    public MagMapProduct info(Long id) {
        return mapProductMapper.selectById(id);
    }

    public void add(MagMapProduct bo) {
        mapProductMapper.insert(bo);
    }

    public void edit(MagMapProduct bo) {
        mapProductMapper.updateById(bo);
    }

    public void remove(Long[] ids) {
        mapProductMapper.deleteByIds(Arrays.stream(ids).toList());
    }

    private LambdaQueryWrapper<MagMapProduct> condition(MagMapProduct q) {
        MagMapProduct probe = q != null ? q : new MagMapProduct();
        return new LambdaQueryWrapper<MagMapProduct>()
            .eq(StringUtils.isNotBlank(probe.getMapCode()), MagMapProduct::getMapCode, probe.getMapCode())
            .eq(StringUtils.isNotBlank(probe.getStatus()), MagMapProduct::getStatus, probe.getStatus())
            .eq(probe.getProjectId() != null, MagMapProduct::getProjectId, probe.getProjectId())
            .like(StringUtils.isNotBlank(probe.getName()), MagMapProduct::getName, probe.getName())
            .orderByDesc(MagMapProduct::getUpdatedAt);
    }
}
