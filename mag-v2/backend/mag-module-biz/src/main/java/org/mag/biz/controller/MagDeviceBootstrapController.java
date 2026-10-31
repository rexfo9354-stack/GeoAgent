package org.mag.biz.controller;

import lombok.RequiredArgsConstructor;
import org.mag.biz.service.MagDeviceBootstrapService;
import org.mag.common.core.R;
import org.mag.domain.vo.MagDeviceBootstrapVo;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 设备台账聚合视图（契约 /mag/device/bootstrap，由 biz 跨域读视图层提供；
 * 原位于设备控制器，阶段0 拆分后设备模块不再跨域读表）。
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/mag/device")
public class MagDeviceBootstrapController {

    private final MagDeviceBootstrapService deviceBootstrapService;

    @GetMapping("/bootstrap")
    public R<MagDeviceBootstrapVo> bootstrap() {
        return R.ok(deviceBootstrapService.bootstrap());
    }
}
