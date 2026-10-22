package org.mag.biz.controller;

import lombok.RequiredArgsConstructor;
import org.mag.biz.service.MagDashboardService;
import org.mag.common.core.R;
import org.mag.domain.vo.MagDashboardKpiVo;
import org.mag.domain.vo.MagDashboardTodoVo;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 工作台域（移植 ruoyi-mag MagDashboardController，契约不变）。
 *
 * @author mag-v2
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/mag/dashboard")
public class MagDashboardController {

    private final MagDashboardService dashboardService;

    @GetMapping("/kpi")
    public R<MagDashboardKpiVo> kpi(@RequestParam(required = false) Long projectId) {
        return R.ok(dashboardService.loadKpi(projectId));
    }

    @GetMapping("/todos")
    public R<List<MagDashboardTodoVo>> todos(@RequestParam(required = false) Long projectId) {
        return R.ok(dashboardService.loadTodos(projectId));
    }

    @GetMapping("/map-overlay")
    public R<Map<String, Object>> mapOverlay(@RequestParam(required = false) Long projectId) {
        return R.ok(dashboardService.loadMapOverlay(projectId));
    }
}