package org.mag.biz.controller;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import org.mag.biz.infra.MagInfraProbeService;
import org.mag.biz.service.MagBootstrapService;
import org.mag.biz.service.MagSeriesService;
import org.mag.biz.support.Jsons;
import org.mag.common.core.R;
import org.mag.domain.vo.MagBootstrapVo;
import org.mag.framework.mybatis.mapper.MagPageMapper;
import org.mag.remote.DomainReadClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 全局 bootstrap · 各业务页 bootstrap（契约不变）。
 *
 * <p>跨域只读走领域进程。gap、运维台账、工人和接口目录仍经 MagPageMapper，这些表没有领域写入方。</p>
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/mag")
public class MagBootstrapController {

    private final MagBootstrapService bootstrapService;
    private final MagSeriesService seriesService;
    private final MagInfraProbeService infraProbeService;
    private final MagPageMapper pageMapper;
    private final DomainReadClient reads;

    @GetMapping("/bootstrap")
    public R<MagBootstrapVo> bootstrap() {
        return R.ok(bootstrapService.loadBootstrap());
    }

    @GetMapping("/data/bootstrap")
    public R<Map<String, Object>> dataPageBootstrap() {
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("total", reads.longValue("product", "countDataCatalog", Jsons.args()));
        return R.ok(vo);
    }

    @GetMapping("/curves/bootstrap")
    public R<Map<String, Object>> curvesPageBootstrap() {
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("missions", reads.list("mission", "listScopedRecent", Jsons.args("projectId", null, "limit", 50)));
        vo.put("devices", reads.list("device", "listActiveScoped", Jsons.args("limit", 50)));
        return R.ok(vo);
    }

    @GetMapping("/production/bootstrap")
    public R<Map<String, Object>> productionPageBootstrap() {
        Map<String, Object> vo = new LinkedHashMap<>();
        List<JsonNode> jobs = reads.list("product", "listProdJobsByPriority", Jsons.args("limit", 500));
        vo.put("prodJobs", jobs);
        vo.put("prodNodes", reads.list("product", "listProdNodes", Jsons.args("limit", 50)));
        Map<Long, String> missionCodes = new LinkedHashMap<>();
        for (JsonNode job : jobs) {
            Long id = Jsons.lng(job, "missionId");
            if (id == null || missionCodes.containsKey(id)) {
                continue;
            }
            JsonNode mission = reads.one("mission", "findScopedById", Jsons.args("id", id));
            String code = Jsons.text(mission, "code");
            if (code != null) {
                missionCodes.put(id, code);
            }
        }
        vo.put("missionCodes", missionCodes);
        return R.ok(vo);
    }

    @GetMapping("/magmap/bootstrap")
    public R<Map<String, Object>> magmapPageBootstrap() {
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("history", reads.list("product", "listMagMapHistory", Jsons.args()));
        return R.ok(vo);
    }

    @GetMapping("/python/bootstrap")
    public R<Map<String, Object>> pythonPageBootstrap() {
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("algoTasks", reads.list("product", "listAlgoTasks", Jsons.args()));
        vo.put("workers", pageMapper.selectPyWorkers());
        vo.put("instances", pageMapper.selectPyInstances());
        return R.ok(vo);
    }

    @GetMapping("/datasource/bootstrap")
    public R<Map<String, Object>> datasourcePageBootstrap() {
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("connections", pageMapper.selectInfraConnections());
        vo.put("liveProbes", infraProbeService.datasourceCards());
        return R.ok(vo);
    }

    @GetMapping("/replay/bootstrap")
    public R<Map<String, Object>> replayPageBootstrap(@RequestParam(required = false) Long missionId,
                                                      @RequestParam(required = false) String missionCode) {
        return R.ok(seriesService.replayMeta(missionId, missionCode));
    }

    @GetMapping("/gateway/bootstrap")
    public R<Map<String, Object>> gatewayPageBootstrap() {
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("connections", reads.list("device", "listRecentConnections", Jsons.args("limit", 200)));
        vo.put("transferJobs", reads.list("stream", "listTransferJobsRecent", Jsons.args("limit", 200)));
        return R.ok(vo);
    }

    @GetMapping("/alerts/bootstrap")
    public R<Map<String, Object>> alertsPageBootstrap() {
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("alarms", reads.list("alarm", "listRecent", Jsons.args("limit", 500)));
        return R.ok(vo);
    }

    @GetMapping("/audit/bootstrap")
    public R<Map<String, Object>> auditPageBootstrap() {
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("logs", reads.list("alarm", "listRecentAudit", Jsons.args("limit", 500)));
        return R.ok(vo);
    }

    @GetMapping("/api/bootstrap")
    public R<Map<String, Object>> apiPageBootstrap() {
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("endpoints", pageMapper.selectApiEndpoints());
        return R.ok(vo);
    }

    @GetMapping("/ops/bootstrap")
    public R<Map<String, Object>> opsPageBootstrap() {
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("services", pageMapper.selectOpsServices());
        vo.put("metrics", pageMapper.selectOpsMetrics());
        return R.ok(vo);
    }

    @GetMapping("/system/bootstrap")
    public R<Map<String, Object>> systemPageBootstrap() {
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("users", pageMapper.selectProtoSysUsers());
        vo.put("securityBaseline", pageMapper.selectSecurityBaseline());
        return R.ok(vo);
    }

    @GetMapping("/gaps/bootstrap")
    public R<Map<String, Object>> gapsPageBootstrap() {
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("checklist", pageMapper.selectGapChecklist());
        vo.put("routes", pageMapper.selectRfRoutes());
        return R.ok(vo);
    }

    @PostMapping("/gaps/checklist/{id}/status")
    public R<Map<String, Object>> gapChecklistStatus(@PathVariable("id") String id,
                                                     @RequestBody Map<String, String> body) {
        String status = body == null ? null : body.get("status");
        if (status == null || !status.matches("pending|done|deferred")) {
            throw new IllegalArgumentException("不支持的 gap 状态：" + status);
        }
        pageMapper.updateGapChecklistStatus(id, status);
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("id", id);
        vo.put("status", status);
        return R.ok(vo);
    }

    @GetMapping("/monitor/bootstrap")
    public R<Map<String, Object>> monitorPageBootstrap() {
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("connections", reads.list("device", "listConnectionsByHeartbeat", Jsons.args("limit", 100)));
        return R.ok(vo);
    }
}
