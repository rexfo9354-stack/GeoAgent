package org.mag.device.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.mag.common.core.PageResult;
import org.mag.common.core.R;
import org.mag.common.core.StringUtils;
import org.mag.device.entity.MagGwConnection;
import org.mag.device.mapper.MagGwConnectionMapper;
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
 * 网关连接域（移植旧栈 MagController 网关段；契约 /mag/gw/*）。
 *
 * @author mag-v2
 */
@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/mag/gw")
@ConditionalOnProperty(prefix = "mag.device", name = "api-enabled", havingValue = "true", matchIfMissing = true)
public class MagGwController {

    private final MagGwConnectionMapper gwConnectionMapper;

    @GetMapping("/list")
    public R<PageResult<MagGwConnection>> list(MagGwConnection query, @Validated PageQuery pageQuery) {
        Page<MagGwConnection> page = pageQuery.build();
        gwConnectionMapper.selectPage(page, condition(query));
        return R.ok(PageResult.build(page.getRecords(), page.getTotal()));
    }

    @GetMapping("/{id}")
    public R<MagGwConnection> info(@PathVariable Long id) {
        return R.ok(gwConnectionMapper.selectById(id));
    }

    @PostMapping
    public R<Void> add(@Valid @RequestBody MagGwConnection bo) {
        if (bo.getConnectedAt() == null) {
            bo.setConnectedAt(LocalDateTime.now());
        }
        if (bo.getCreatedAt() == null) {
            bo.setCreatedAt(LocalDateTime.now());
        }
        gwConnectionMapper.insert(bo);
        return R.ok();
    }

    @PutMapping
    public R<Void> edit(@Valid @RequestBody MagGwConnection bo) {
        gwConnectionMapper.updateById(bo);
        return R.ok();
    }

    @DeleteMapping("/{ids}")
    public R<Void> remove(@PathVariable Long[] ids) {
        gwConnectionMapper.deleteByIds(Arrays.stream(ids).toList());
        return R.ok();
    }

    private LambdaQueryWrapper<MagGwConnection> condition(MagGwConnection q) {
        return new LambdaQueryWrapper<MagGwConnection>()
            .eq(q.getDeviceId() != null, MagGwConnection::getDeviceId, q.getDeviceId())
            .eq(StringUtils.isNotBlank(q.getStatus()), MagGwConnection::getStatus, q.getStatus())
            .orderByDesc(MagGwConnection::getConnectedAt);
    }
}
