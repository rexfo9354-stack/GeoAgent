package org.mag.product.controller;

import lombok.RequiredArgsConstructor;
import org.mag.common.core.R;
import org.mag.framework.mybatis.mapper.MagPageMapper;
import org.mag.remote.DomainReadClient;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 算法域（移植旧栈 MagController algo 段；契约 /mag/algo/*）。
 *
 * @author mag-v2
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/mag/algo")
@ConditionalOnProperty(prefix = "mag.product", name = "api-enabled", havingValue = "true", matchIfMissing = true)
public class MagAlgoController {

    private final MagPageMapper pageMapper;
    private final DomainReadClient reads;

    @GetMapping("/bootstrap")
    public R<Map<String, Object>> bootstrap() {
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("pipeline", pageMapper.selectAlgoLibrary());
        vo.put("fingerprintLibs", pageMapper.selectFpLibrary());
        vo.put("fusionConfig", pageMapper.selectAlgoFusionConfig());
        vo.put("scenarios", pageMapper.selectAlgoScenarios());
        vo.put("deployTargets", pageMapper.selectAlgoDeployTargets());
        vo.put("simEnvs", pageMapper.selectAlgoSimEnvs());
        vo.put("fieldTests", pageMapper.selectAlgoFieldTests());
        return R.ok(vo);
    }

    @GetMapping("/task/list")
    public R<Map<String, Object>> taskList() {
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("tasks", pageMapper.selectAlgoTasks());
        return R.ok(vo);
    }

    @GetMapping("/task/{id}/shards")
    public R<Map<String, Object>> taskShards(@PathVariable Long id) {
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("taskId", id);
        vo.put("shards", pageMapper.selectAlgoTaskShards(id));
        return R.ok(vo);
    }

    @GetMapping("/task/{id}/quality-report")
    public R<Map<String, Object>> taskQualityReport(@PathVariable Long id) {
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("taskId", id);
        vo.put("report", reads.one("stream", "findQualityReportByTaskId", java.util.Map.of("taskId", id)));
        return R.ok(vo);
    }
}
