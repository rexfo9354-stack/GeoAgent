package org.mag.product.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.mag.product.service.MagProdJobActionService;
import org.mag.common.core.PageResult;
import org.mag.common.core.R;
import org.mag.common.core.StringUtils;
import org.mag.product.entity.MagProdJob;
import org.mag.product.entity.MagProdNode;
import org.mag.product.mapper.MagProdJobMapper;
import org.mag.product.mapper.MagProdNodeMapper;
import org.mag.domain.page.PageQuery;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 生产作业高级路径（移植旧栈 MagProdController；契约 /mag/prod/job/*、/mag/prod/nodes）。
 *
 * @author mag-v2
 */
@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/mag/prod")
@ConditionalOnProperty(prefix = "mag.product", name = "api-enabled", havingValue = "true", matchIfMissing = true)
public class MagProdController {

    private final MagProdJobMapper prodJobMapper;
    private final MagProdNodeMapper prodNodeMapper;
    private final MagProdJobActionService prodJobActionService;

    @GetMapping("/job/list")
    public R<PageResult<MagProdJob>> jobList(MagProdJob query, @Validated PageQuery pageQuery) {
        Page<MagProdJob> page = pageQuery.build();
        LambdaQueryWrapper<MagProdJob> q = new LambdaQueryWrapper<>();
        if (query != null && query.getStatus() != null) {
            q.eq(MagProdJob::getStatus, query.getStatus());
        }
        if (query != null && query.getMissionId() != null) {
            q.eq(MagProdJob::getMissionId, query.getMissionId());
        }
        if (query != null && query.getMagMapId() != null) {
            q.eq(MagProdJob::getMagMapId, query.getMagMapId());
        }
        if (query != null && StringUtils.isNotBlank(query.getSourceBatch())) {
            q.eq(MagProdJob::getSourceBatch, query.getSourceBatch());
        }
        if (query != null && StringUtils.isNotBlank(query.getStage())) {
            q.eq(MagProdJob::getStage, query.getStage());
        }
        q.orderByDesc(MagProdJob::getId);
        prodJobMapper.selectPage(page, q);
        return R.ok(PageResult.build(page.getRecords(), page.getTotal()));
    }

    @PostMapping("/job")
    public R<MagProdJob> jobAdd(@Valid @RequestBody MagProdJob bo) {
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
        return R.ok(bo);
    }

    @PostMapping("/job/{id}/retry")
    public R<MagProdJob> jobRetry(@PathVariable Long id) {
        return R.ok(prodJobActionService.retry(id));
    }

    @PostMapping("/job/{id}/abort")
    public R<MagProdJob> jobAbort(@PathVariable Long id) {
        return R.ok(prodJobActionService.abort(id));
    }

    @GetMapping("/nodes")
    public R<List<MagProdNode>> nodes() {
        return R.ok(prodNodeMapper.selectList(new LambdaQueryWrapper<MagProdNode>()
            .orderByAsc(MagProdNode::getId)
            .last("LIMIT 50")));
    }
}
