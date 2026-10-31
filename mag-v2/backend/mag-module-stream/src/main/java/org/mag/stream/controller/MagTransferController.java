package org.mag.stream.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.mag.common.core.PageResult;
import org.mag.common.core.R;
import org.mag.common.core.StringUtils;
import org.mag.stream.domain.entity.MagTransferJob;
import org.mag.stream.domain.mapper.MagTransferJobMapper;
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
 * 传输作业域（移植旧栈 MagController 传输段；契约 /mag/transfer/*）。
 *
 * @author mag-v2
 */
@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/mag/transfer")
@ConditionalOnProperty(prefix = "mag.stream", name = "api-enabled", havingValue = "true", matchIfMissing = true)
public class MagTransferController {

    private final MagTransferJobMapper transferJobMapper;

    @GetMapping("/list")
    public R<PageResult<MagTransferJob>> list(MagTransferJob query, @Validated PageQuery pageQuery) {
        Page<MagTransferJob> page = pageQuery.build();
        transferJobMapper.selectPage(page, condition(query));
        return R.ok(PageResult.build(page.getRecords(), page.getTotal()));
    }

    @GetMapping("/{id}")
    public R<MagTransferJob> info(@PathVariable Long id) {
        return R.ok(transferJobMapper.selectById(id));
    }

    @PostMapping
    public R<Void> add(@Valid @RequestBody MagTransferJob bo) {
        if (bo.getCreatedAt() == null) {
            bo.setCreatedAt(LocalDateTime.now());
        }
        transferJobMapper.insert(bo);
        return R.ok();
    }

    @PutMapping
    public R<Void> edit(@Valid @RequestBody MagTransferJob bo) {
        transferJobMapper.updateById(bo);
        return R.ok();
    }

    @DeleteMapping("/{ids}")
    public R<Void> remove(@PathVariable Long[] ids) {
        transferJobMapper.deleteByIds(Arrays.stream(ids).toList());
        return R.ok();
    }

    private LambdaQueryWrapper<MagTransferJob> condition(MagTransferJob q) {
        return new LambdaQueryWrapper<MagTransferJob>()
            .eq(q.getDeviceId() != null, MagTransferJob::getDeviceId, q.getDeviceId())
            .eq(StringUtils.isNotBlank(q.getStatus()), MagTransferJob::getStatus, q.getStatus())
            .eq(StringUtils.isNotBlank(q.getTransferType()), MagTransferJob::getTransferType, q.getTransferType())
            .orderByDesc(MagTransferJob::getCreatedAt);
    }
}
