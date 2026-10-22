package org.mag.biz.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.mag.biz.security.MagOperatorContext;
import org.mag.common.core.StringUtils;
import org.mag.common.core.exception.ServiceException;
import org.mag.domain.entity.MagMapProduct;
import org.mag.domain.mapper.MagMapProductMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Set;

/**
 * 磁图产品 SM-3 状态流转（逐行移植 ruoyi-mag MagMapProdStateService，契约不变）。
 */
@Service
@RequiredArgsConstructor
public class MagMapProdStateService {

    private static final Set<String> PUBLISH_FROM = Set.of("GRAY", "RELEASED", "QUALITY_CHECK", "PROCESSING");
    private static final Set<String> GRAY_FROM = Set.of("RELEASED", "QUALITY_CHECK", "CURRENT", "PROCESSING");
    private static final Set<String> DEPRECATE_FROM = Set.of("CURRENT", "GRAY", "RELEASED");
    private static final Set<String> RETEST_FROM = Set.of("CURRENT", "GRAY", "RELEASED");

    private final MagMapProductMapper mapProductMapper;

    @Transactional(rollbackFor = Exception.class)
    public MagMapProduct publish(Long id) {
        MagMapProduct product = requireProduct(id);
        if (!PUBLISH_FROM.contains(product.getStatus())) {
            throw new ServiceException("当前状态「" + product.getStatus() + "」不允许发布为 CURRENT");
        }
        demoteCurrentOnProject(product.getProjectId(), id);
        product.setStatus("CURRENT");
        product.setPublishedAt(LocalDateTime.now());
        product.setPublishedBy(currentOperator());
        product.setUpdatedAt(LocalDateTime.now());
        mapProductMapper.updateById(product);
        return product;
    }

    @Transactional(rollbackFor = Exception.class)
    public MagMapProduct gray(Long id) {
        MagMapProduct product = requireProduct(id);
        if (!GRAY_FROM.contains(product.getStatus())) {
            throw new ServiceException("当前状态「" + product.getStatus() + "」不允许灰度发布");
        }
        product.setStatus("GRAY");
        product.setUpdatedAt(LocalDateTime.now());
        mapProductMapper.updateById(product);
        return product;
    }

    @Transactional(rollbackFor = Exception.class)
    public MagMapProduct deprecate(Long id) {
        MagMapProduct product = requireProduct(id);
        if (!DEPRECATE_FROM.contains(product.getStatus())) {
            throw new ServiceException("当前状态「" + product.getStatus() + "」不允许失效");
        }
        product.setStatus("DEPRECATED");
        product.setUpdatedAt(LocalDateTime.now());
        mapProductMapper.updateById(product);
        return product;
    }

    @Transactional(rollbackFor = Exception.class)
    public MagMapProduct retest(Long id) {
        MagMapProduct source = requireProduct(id);
        if (!RETEST_FROM.contains(source.getStatus())) {
            throw new ServiceException("当前状态「" + source.getStatus() + "」不允许发起复测");
        }
        MagMapProduct clone = new MagMapProduct();
        clone.setMapCode(source.getMapCode() + "-RT");
        clone.setName(source.getName() + " · 复测");
        clone.setProjectId(source.getProjectId());
        clone.setVersion(nextVersion(source.getVersion()));
        clone.setStatus("PROCESSING");
        clone.setCoverageRatio(source.getCoverageRatio());
        clone.setHeightLayerId(source.getHeightLayerId());
        clone.setResolutionM(source.getResolutionM());
        clone.setUncertaintyM(source.getUncertaintyM());
        clone.setRecheckFromId(source.getId());
        clone.setSourceTaskId(source.getSourceTaskId());
        clone.setCreatedAt(LocalDateTime.now());
        clone.setUpdatedAt(LocalDateTime.now());
        mapProductMapper.insert(clone);
        return clone;
    }

    private void demoteCurrentOnProject(Long projectId, Long exceptId) {
        if (projectId == null) {
            return;
        }
        LambdaQueryWrapper<MagMapProduct> q = new LambdaQueryWrapper<MagMapProduct>()
            .eq(MagMapProduct::getProjectId, projectId)
            .eq(MagMapProduct::getStatus, "CURRENT");
        if (exceptId != null) {
            q.ne(MagMapProduct::getId, exceptId);
        }
        for (MagMapProduct old : mapProductMapper.selectList(q)) {
            old.setStatus("ARCHIVED");
            old.setUpdatedAt(LocalDateTime.now());
            mapProductMapper.updateById(old);
        }
    }

    private MagMapProduct requireProduct(Long id) {
        MagMapProduct product = mapProductMapper.selectById(id);
        if (product == null) {
            throw new ServiceException("磁图产品不存在: " + id);
        }
        return product;
    }

    private String nextVersion(String version) {
        if (StringUtils.isBlank(version)) {
            return "v1.0";
        }
        String num = version.replaceAll("[^0-9.]", "");
        try {
            double v = Double.parseDouble(num);
            return "v" + String.format("%.1f", v + 0.1);
        } catch (NumberFormatException e) {
            return version + "-rt";
        }
    }

    private String currentOperator() {
        return MagOperatorContext.current();
    }
}
