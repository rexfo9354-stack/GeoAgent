package org.mag.biz.controller;

import lombok.RequiredArgsConstructor;
import org.mag.biz.infra.MagInfraProbeService;
import org.mag.common.core.R;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 基础设施探活。PostGIS 全量同步在 {@code MagInfraSyncController}，随空间写面走。
 */
@RestController
@RequestMapping("/mag/infra")
@RequiredArgsConstructor
public class MagInfraController {

    private final MagInfraProbeService probeService;

    @GetMapping("/status")
    public R<Map<String, Object>> status() {
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("datasources", probeService.datasourceCards());
        return R.ok(vo);
    }
}
