package org.mag.product.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.mag.common.core.PageResult;
import org.mag.common.core.R;
import org.mag.common.core.StringUtils;
import org.mag.product.entity.MagProdJob;
import org.mag.product.mapper.MagProdJobMapper;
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
 * 生产作业 CRUD 域（移植旧栈 MagController 生产作业段；契约 /mag/prodjob/*）。
 *
 * @author mag-v2
 */
@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/mag/prodjob")
@ConditionalOnProperty(prefix = "mag.product", name = "api-enabled", havingValue = "true", matchIfMissing = true)
public class MagProdJobController {

    private final MagProdJobMapper prodJobMapper;

    @GetMapping("/list")
    public R<PageResult<MagProdJob>> list(MagProdJob query, @Validated PageQuery pageQuery) {
        Page<MagProdJob> page = pageQuery.build();
        prodJobMapper.selectPage(page, condition(query));
        return R.ok(PageResult.build(page.getRecords(), page.getTotal()));
    }

    @GetMapping("/{id}")
    public R<MagProdJob> info(@PathVariable Long id) {
        return R.ok(prodJobMapper.selectById(id));
    }

    @PostMapping
    public R<Void> add(@Valid @RequestBody MagProdJob bo) {
        LocalDateTime now = LocalDateTime.now();
        if (bo.getCreatedAt() == null) {
            bo.setCreatedAt(now);
        }
        if (StringUtils.isBlank(bo.getStatus())) {
            bo.setStatus("PENDING");
        }
        if (bo.getNextAttemptAt() == null) {
            bo.setNextAttemptAt(now);
        }
        bo.setLockedUntil(null);
        bo.setWorkerId(null);
        bo.setUpdatedAt(now);
        prodJobMapper.insert(bo);
        return R.ok();
    }

    @PutMapping
    public R<Void> edit(@Valid @RequestBody MagProdJob bo) {
        bo.setUpdatedAt(LocalDateTime.now());
        prodJobMapper.updateById(bo);
        return R.ok();
    }

    @DeleteMapping("/{ids}")
    public R<Void> remove(@PathVariable Long[] ids) {
        prodJobMapper.deleteByIds(Arrays.stream(ids).toList());
        return R.ok();
    }

    private LambdaQueryWrapper<MagProdJob> condition(MagProdJob q) {
        return new LambdaQueryWrapper<MagProdJob>()
            .eq(StringUtils.isNotBlank(q.getStage()), MagProdJob::getStage, q.getStage())
            .eq(StringUtils.isNotBlank(q.getStatus()), MagProdJob::getStatus, q.getStatus())
            .eq(q.getMissionId() != null, MagProdJob::getMissionId, q.getMissionId())
            .eq(q.getNodeId() != null, MagProdJob::getNodeId, q.getNodeId())
            .orderByAsc(MagProdJob::getPriority)
            .orderByAsc(MagProdJob::getId);
    }
}
