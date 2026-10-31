package org.mag.product.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import org.mag.remote.DomainReadClient;
import org.mag.security.MagOperatorContext;
import org.mag.common.core.StringUtils;
import org.mag.common.core.exception.ServiceException;
import org.mag.product.entity.MagMapProduct;
import org.mag.product.mapper.MagMapProductMapper;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Set;

/**
 * 磁图产品 SM-3 状态流转（逐行移植 ruoyi-mag MagMapProdStateService，契约不变）。
 * Stage C：发布/灰度依赖上游算法质检门禁 PASS。
 */
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "mag.product", name = "api-enabled", havingValue = "true", matchIfMissing = true)
public class MagMapProdStateService {

    private static final Set<String> PUBLISH_FROM = Set.of("GRAY", "RELEASED", "QUALITY_CHECK", "PROCESSING");
    private static final Set<String> GRAY_FROM = Set.of("RELEASED", "QUALITY_CHECK", "CURRENT", "PROCESSING");
    private static final Set<String> DEPRECATE_FROM = Set.of("CURRENT", "GRAY", "RELEASED");
    private static final Set<String> RETEST_FROM = Set.of("CURRENT", "GRAY", "RELEASED");

    private final MagMapProductMapper mapProductMapper;
    private final DomainReadClient reads;

    @Transactional(rollbackFor = Exception.class)
    public MagMapProduct publish(Long id) {
        MagMapProduct product = requireProduct(id);
        if (!PUBLISH_FROM.contains(product.getStatus())) {
            throw new ServiceException("当前状态「" + product.getStatus() + "」不允许发布为 CURRENT");
        }
        assertQcGatePass(product, "发布");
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
        assertQcGatePass(product, "灰度");
        product.setStatus("GRAY");
        product.setUpdatedAt(LocalDateTime.now());
        mapProductMapper.updateById(product);
        return product;
    }

    /**
     * 若产品绑定了上游算法任务，则要求 quality_report.gate = PASS。
     * 未绑定 sourceTaskId 时放行（兼容手工录入产品）。
     */
    private void assertQcGatePass(MagMapProduct product, String action) {
        Long taskId = product.getSourceTaskId();
        if (taskId == null) {
            return;
        }
        JsonNode report = reads.one("stream", "findQualityReportByTaskId", java.util.Map.of("taskId", taskId));
        if (report == null || report.isNull() || !report.isObject()) {
            throw new ServiceException(action + "被拒绝：上游算法任务 #" + taskId + " 无质检报告");
        }
        String gate = report.path("gate").asText("").trim().toUpperCase(Locale.ROOT);
        if (gate.isBlank()) {
            gate = report.path("GATE").asText("").trim().toUpperCase(Locale.ROOT);
        }
        if (!"PASS".equals(gate) && !"PASSED".equals(gate) && !"OK".equals(gate)) {
            throw new ServiceException(action + "被拒绝：质检门禁为「" + (gate.isEmpty() ? "未知" : gate)
                + "」（算法任务 #" + taskId + "），仅 PASS 可发布");
        }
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
