package org.mag.device.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.mag.device.service.MagDeviceService;
import org.mag.common.core.PageResult;
import org.mag.common.core.R;
import org.mag.device.entity.MagDevice;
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

/**
 * 设备域（移植 ruoyi-mag MagController 设备段；契约 /mag/device/*）。
 */
@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/mag/device")
@ConditionalOnProperty(prefix = "mag.device", name = "api-enabled", havingValue = "true", matchIfMissing = true)
public class MagDeviceController {

    private final MagDeviceService deviceService;

    @GetMapping("/list")
    public R<PageResult<MagDevice>> list(MagDevice query, @Validated PageQuery pageQuery) {
        return R.ok(deviceService.list(query, pageQuery));
    }

    @GetMapping("/{id}")
    public R<MagDevice> info(@PathVariable Long id) {
        return R.ok(deviceService.info(id));
    }

    @PostMapping
    public R<MagDevice> add(@Valid @RequestBody MagDevice bo) {
        return R.ok(deviceService.add(bo));
    }

    @PutMapping
    public R<Void> edit(@Valid @RequestBody MagDevice bo) {
        deviceService.edit(bo);
        return R.ok();
    }

    @DeleteMapping("/{ids}")
    public R<Void> remove(@PathVariable Long[] ids) {
        deviceService.remove(ids);
        return R.ok();
    }
}
