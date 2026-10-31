package org.mag.biz.controller;

import lombok.RequiredArgsConstructor;
import org.mag.biz.service.MagAnalysisService;
import org.mag.common.core.R;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 数据分析域（只读聚合）：覆盖率 / 高度分布 / 航迹偏差。
 *
 * @author mag-v2
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/mag/analysis")
public class MagAnalysisController {

    private final MagAnalysisService analysisService;

    @GetMapping("/missions")
    public R<Map<String, Object>> missions(@RequestParam(defaultValue = "200") int limit) {
        return R.ok(analysisService.missionOptions(limit));
    }

    @GetMapping("/overview")
    public R<Map<String, Object>> overview(@RequestParam(required = false) Long missionId,
                                           @RequestParam(required = false) Double deviationThresholdM) {
        return R.ok(analysisService.overview(missionId, deviationThresholdM));
    }
}
