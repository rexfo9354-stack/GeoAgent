package org.mag.device.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.mag.device.service.MagDeviceGroupService;
import org.mag.common.core.PageResult;
import org.mag.common.core.R;
import org.mag.device.entity.MagDeviceGroup;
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
 * 设备分组域（移植 ruoyi-mag MagController 设备分组段；契约 /mag/group/*）。
 */
@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/mag/group")
@ConditionalOnProperty(prefix = "mag.device", name = "api-enabled", havingValue = "true", matchIfMissing = true)
public class MagDeviceGroupController {

    private final MagDeviceGroupService deviceGroupService;

    @GetMapping("/list")
    public R<PageResult<MagDeviceGroup>> list(MagDeviceGroup query, @Validated PageQuery pageQuery) {
        return R.ok(deviceGroupService.list(query, pageQuery));
    }

    @GetMapping("/{id}")
    public R<MagDeviceGroup> info(@PathVariable Long id) {
        return R.ok(deviceGroupService.info(id));
    }

    @PostMapping
    public R<MagDeviceGroup> add(@Valid @RequestBody MagDeviceGroup bo) {
        return R.ok(deviceGroupService.add(bo));
    }

    @PutMapping
    public R<Void> edit(@Valid @RequestBody MagDeviceGroup bo) {
        deviceGroupService.edit(bo);
        return R.ok();
    }

    @DeleteMapping("/{ids}")
    public R<Void> remove(@PathVariable Long[] ids) {
        deviceGroupService.remove(ids);
        return R.ok();
    }
}
