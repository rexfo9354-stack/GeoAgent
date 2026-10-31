package org.mag.product.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.mag.common.core.PageResult;
import org.mag.common.core.R;
import org.mag.common.core.StringUtils;
import org.mag.product.entity.MagCalibCoeff;
import org.mag.product.mapper.MagCalibCoeffMapper;
import org.mag.domain.page.PageQuery;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.Arrays;

/**
 * 标定系数域（移植旧栈 MagController 标定段；契约 /mag/calib/*）。
 *
 * @author mag-v2
 */
@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/mag/calib")
@ConditionalOnProperty(prefix = "mag.product", name = "api-enabled", havingValue = "true", matchIfMissing = true)
public class MagCalibController {

    private final MagCalibCoeffMapper calibCoeffMapper;

    @GetMapping("/list")
    public R<PageResult<MagCalibCoeff>> list(MagCalibCoeff query, @Validated PageQuery pageQuery) {
        Page<MagCalibCoeff> page = pageQuery.build();
        calibCoeffMapper.selectPage(page, condition(query));
        return R.ok(PageResult.build(page.getRecords(), page.getTotal()));
    }

    @GetMapping("/{id}")
    public R<MagCalibCoeff> info(@PathVariable Long id) {
        return R.ok(calibCoeffMapper.selectById(id));
    }

    @PostMapping
    public R<Void> add(@Valid @RequestBody MagCalibCoeff bo) {
        if (bo.getCreatedAt() == null) {
            bo.setCreatedAt(LocalDateTime.now());
        }
        bo.setUpdatedAt(LocalDateTime.now());
        calibCoeffMapper.insert(bo);
        return R.ok();
    }

    @PutMapping
    public R<Void> edit(@Valid @RequestBody MagCalibCoeff bo) {
        bo.setUpdatedAt(LocalDateTime.now());
        calibCoeffMapper.updateById(bo);
        return R.ok();
    }

    @DeleteMapping("/{ids}")
    public R<Void> remove(@PathVariable Long[] ids) {
        calibCoeffMapper.deleteByIds(Arrays.stream(ids).toList());
        return R.ok();
    }

    private LambdaQueryWrapper<MagCalibCoeff> condition(MagCalibCoeff q) {
        return new LambdaQueryWrapper<MagCalibCoeff>()
            .eq(q.getDeviceId() != null, MagCalibCoeff::getDeviceId, q.getDeviceId())
            .eq(q.getMissionId() != null, MagCalibCoeff::getMissionId, q.getMissionId())
            .eq(StringUtils.isNotBlank(q.getStatus()), MagCalibCoeff::getStatus, q.getStatus())
            .orderByDesc(MagCalibCoeff::getUpdatedAt);
    }
}
