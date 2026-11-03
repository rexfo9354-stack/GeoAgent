package org.mag.agentsvc.controller;

import lombok.RequiredArgsConstructor;
import org.mag.agentsvc.gis.GisSceneCommandService;
import org.mag.common.core.R;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 受控 GIS 场景命令目录（只读）。
 * 路径沿用现有 /agent/v1/** 风格；与 /agent/v1/mcp/tools 等只读目录端点一致，不计入工具预算。
 * 保留可选 X-Mag-Run-Id 头以兼容现有客户端调用习惯，不要求方法级鉴权头。
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/agent/v1/gis")
public class GisSceneCommandController {

    private final GisSceneCommandService gisSceneCommandService;

    @GetMapping("/commands/catalog")
    public R<Map<String, Object>> catalog(
        @RequestHeader(value = "X-Mag-Run-Id", required = false) String runId) {
        return R.ok(gisSceneCommandService.catalog());
    }
}
