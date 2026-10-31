package org.mag.device.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.mag.common.core.PageResult;
import org.mag.common.core.R;
import org.mag.common.core.StringUtils;
import org.mag.device.entity.MagDeviceCert;
import org.mag.device.mapper.MagDeviceCertMapper;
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
import java.util.Map;

/**
 * 设备证书域（移植旧栈 MagController 证书段；契约 /mag/cert/*）。
 *
 * @author mag-v2
 */
@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/mag/cert")
@ConditionalOnProperty(prefix = "mag.device", name = "api-enabled", havingValue = "true", matchIfMissing = true)
public class MagCertController {

    private final MagDeviceCertMapper deviceCertMapper;

    @GetMapping("/list")
    public R<PageResult<MagDeviceCert>> list(MagDeviceCert query, @Validated PageQuery pageQuery) {
        Page<MagDeviceCert> page = pageQuery.build();
        deviceCertMapper.selectPage(page, condition(query));
        return R.ok(PageResult.build(page.getRecords(), page.getTotal()));
    }

    @GetMapping("/{id}")
    public R<MagDeviceCert> info(@PathVariable Long id) {
        return R.ok(deviceCertMapper.selectById(id));
    }

    @PostMapping
    public R<Void> add(@Valid @RequestBody MagDeviceCert bo) {
        deviceCertMapper.insert(bo);
        return R.ok();
    }

    @PutMapping
    public R<Void> edit(@Valid @RequestBody MagDeviceCert bo) {
        deviceCertMapper.updateById(bo);
        return R.ok();
    }

    @DeleteMapping("/{ids}")
    public R<Void> remove(@PathVariable Long[] ids) {
        deviceCertMapper.deleteByIds(Arrays.stream(ids).toList());
        return R.ok();
    }

    @PostMapping("/{ids}/revoke")
    public R<MagDeviceCert> revoke(@PathVariable Long[] ids,
                                   @RequestBody(required = false) Map<String, Object> body) {
        LocalDateTime now = LocalDateTime.now();
        String reason = body == null ? null : String.valueOf(body.get("reason"));
        for (Long id : ids) {
            MagDeviceCert c = deviceCertMapper.selectById(id);
            if (c != null && !"revoked".equals(c.getStatus())) {
                c.setStatus("revoked");
                c.setRevokedAt(now);
                c.setRevokedReason(reason);
                deviceCertMapper.updateById(c);
            }
        }
        return R.ok(deviceCertMapper.selectById(ids[0]));
    }

    private LambdaQueryWrapper<MagDeviceCert> condition(MagDeviceCert q) {
        return new LambdaQueryWrapper<MagDeviceCert>()
            .eq(q.getDeviceId() != null, MagDeviceCert::getDeviceId, q.getDeviceId())
            .eq(StringUtils.isNotBlank(q.getStatus()), MagDeviceCert::getStatus, q.getStatus())
            .eq(StringUtils.isNotBlank(q.getCertSn()), MagDeviceCert::getCertSn, q.getCertSn())
            .orderByAsc(MagDeviceCert::getDeviceId);
    }
}
