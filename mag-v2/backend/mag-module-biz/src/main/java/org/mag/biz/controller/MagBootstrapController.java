package org.mag.biz.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.mag.biz.infra.MagInfraProbeService;
import org.mag.biz.service.MagBootstrapService;
import org.mag.biz.service.MagSeriesService;
import org.mag.common.core.R;
import org.mag.domain.entity.MagAlarm;
import org.mag.domain.entity.MagAuditLog;
import org.mag.domain.entity.MagDevice;
import org.mag.domain.entity.MagGwConnection;
import org.mag.domain.entity.MagMission;
import org.mag.domain.entity.MagProdJob;
import org.mag.domain.entity.MagProdNode;
import org.mag.domain.entity.MagTransferJob;
import org.mag.domain.mapper.MagAlarmMapper;
import org.mag.domain.mapper.MagAuditLogMapper;
import org.mag.domain.mapper.MagDeviceMapper;
import org.mag.domain.mapper.MagGwConnectionMapper;
import org.mag.domain.mapper.MagMissionMapper;
import org.mag.domain.mapper.MagPageMapper;
import org.mag.domain.mapper.MagProdJobMapper;
import org.mag.domain.mapper.MagProdNodeMapper;
import org.mag.domain.mapper.MagTransferJobMapper;
import org.mag.domain.vo.MagBootstrapVo;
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
 * 全局 bootstrap · M1 拆域（移植旧 MagBootstrapController + 旧 MagController 各业务页 bootstrap，
 * 契约不变：/mag/bootstrap 及 /mag/{domain}/bootstrap）。
 *
 * @author mag-v2
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/mag")
public class MagBootstrapController {

    private final MagBootstrapService bootstrapService;
    private final MagSeriesService seriesService;
    private final MagInfraProbeService infraProbeService;
    private final MagPageMapper pageMapper;
    private final MagMissionMapper missionMapper;
    private final MagDeviceMapper deviceMapper;
    private final MagProdJobMapper prodJobMapper;
    private final MagProdNodeMapper prodNodeMapper;
    private final MagGwConnectionMapper gwConnectionMapper;
    private final MagTransferJobMapper transferJobMapper;
    private final MagAlarmMapper alarmMapper;
    private final MagAuditLogMapper auditLogMapper;

    @GetMapping("/bootstrap")
    public R<MagBootstrapVo> bootstrap() {
        return R.ok(bootstrapService.loadBootstrap());
    }

    /** 多维数据页 bootstrap：数据编目总数。 */
    @GetMapping("/data/bootstrap")
    public R<Map<String, Object>> dataPageBootstrap() {
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("total", pageMapper.countDataCatalogFiltered(null, null, null, null));
        return R.ok(vo);
    }

    /** 曲线页 bootstrap：任务与设备候选。 */
    @GetMapping("/curves/bootstrap")
    public R<Map<String, Object>> curvesPageBootstrap() {
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("missions", missionMapper.selectScopedList(new LambdaQueryWrapper<MagMission>()
            .orderByDesc(MagMission::getId).last("LIMIT 50")));
        vo.put("devices", deviceMapper.selectScopedList(new LambdaQueryWrapper<MagDevice>()
            .orderByAsc(MagDevice::getSn).last("LIMIT 50")));
        return R.ok(vo);
    }

    /** 生产页 bootstrap：生产作业 + 节点 + 任务号映射。 */
    @GetMapping("/production/bootstrap")
    public R<Map<String, Object>> productionPageBootstrap() {
        Map<String, Object> vo = new LinkedHashMap<>();
        List<MagProdJob> jobs = prodJobMapper.selectList(new LambdaQueryWrapper<MagProdJob>()
            .orderByAsc(MagProdJob::getPriority).orderByAsc(MagProdJob::getId).last("LIMIT 500"));
        vo.put("prodJobs", jobs);
        vo.put("prodNodes", prodNodeMapper.selectList(new LambdaQueryWrapper<MagProdNode>()
            .orderByAsc(MagProdNode::getId).last("LIMIT 50")));
        Map<Long, String> missionCodes = new LinkedHashMap<>();
        jobs.stream().map(MagProdJob::getMissionId).filter(id -> id != null).distinct().forEach(id -> {
            MagMission m = missionMapper.selectScopedById(id);
            if (m != null) {
                missionCodes.put(id, m.getCode());
            }
        });
        vo.put("missionCodes", missionCodes);
        return R.ok(vo);
    }

    /** 磁图页 bootstrap：版本历史。 */
    @GetMapping("/magmap/bootstrap")
    public R<Map<String, Object>> magmapPageBootstrap() {
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("history", pageMapper.selectMagMapHistory());
        return R.ok(vo);
    }

    /** Python 页 bootstrap：算法任务、执行器、实例。 */
    @GetMapping("/python/bootstrap")
    public R<Map<String, Object>> pythonPageBootstrap() {
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("algoTasks", pageMapper.selectAlgoTasks());
        vo.put("workers", pageMapper.selectPyWorkers());
        vo.put("instances", pageMapper.selectPyInstances());
        return R.ok(vo);
    }

    /** 数据源页 bootstrap：连接 + 实时探测。 */
    @GetMapping("/datasource/bootstrap")
    public R<Map<String, Object>> datasourcePageBootstrap() {
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("connections", pageMapper.selectInfraConnections());
        vo.put("liveProbes", infraProbeService.datasourceCards());
        return R.ok(vo);
    }

    /** 回放页 bootstrap（等价 replay/meta）。 */
    @GetMapping("/replay/bootstrap")
    public R<Map<String, Object>> replayPageBootstrap(@RequestParam(required = false) Long missionId,
                                                      @RequestParam(required = false) String missionCode) {
        return R.ok(seriesService.replayMeta(missionId, missionCode));
    }

    /** 网关页 bootstrap：连接 + 传输作业。 */
    @GetMapping("/gateway/bootstrap")
    public R<Map<String, Object>> gatewayPageBootstrap() {
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("connections", gwConnectionMapper.selectList(new LambdaQueryWrapper<MagGwConnection>()
            .orderByDesc(MagGwConnection::getConnectedAt).last("LIMIT 200")));
        vo.put("transferJobs", transferJobMapper.selectList(new LambdaQueryWrapper<MagTransferJob>()
            .orderByDesc(MagTransferJob::getCreatedAt).last("LIMIT 200")));
        return R.ok(vo);
    }

    /** 告警页 bootstrap。 */
    @GetMapping("/alerts/bootstrap")
    public R<Map<String, Object>> alertsPageBootstrap() {
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("alarms", alarmMapper.selectList(new LambdaQueryWrapper<MagAlarm>()
            .orderByDesc(MagAlarm::getId).last("LIMIT 500")));
        return R.ok(vo);
    }

    /** 审计页 bootstrap。 */
    @GetMapping("/audit/bootstrap")
    public R<Map<String, Object>> auditPageBootstrap() {
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("logs", auditLogMapper.selectList(new LambdaQueryWrapper<MagAuditLog>()
            .orderByDesc(MagAuditLog::getTs).last("LIMIT 500")));
        return R.ok(vo);
    }

    /** API 页 bootstrap。 */
    @GetMapping("/api/bootstrap")
    public R<Map<String, Object>> apiPageBootstrap() {
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("endpoints", pageMapper.selectApiEndpoints());
        return R.ok(vo);
    }

    /** 运维页 bootstrap。 */
    @GetMapping("/ops/bootstrap")
    public R<Map<String, Object>> opsPageBootstrap() {
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("services", pageMapper.selectOpsServices());
        vo.put("metrics", pageMapper.selectOpsMetrics());
        return R.ok(vo);
    }

    /** 系统页 bootstrap。 */
    @GetMapping("/system/bootstrap")
    public R<Map<String, Object>> systemPageBootstrap() {
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("users", pageMapper.selectProtoSysUsers());
        vo.put("securityBaseline", pageMapper.selectSecurityBaseline());
        return R.ok(vo);
    }

    /** 缺口页 bootstrap。 */
    @GetMapping("/gaps/bootstrap")
    public R<Map<String, Object>> gapsPageBootstrap() {
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("checklist", pageMapper.selectGapChecklist());
        vo.put("routes", pageMapper.selectRfRoutes());
        return R.ok(vo);
    }

    /** 需求跟踪状态更新（P3-2 双向同步：页面操作落库，DB 为唯一事实源，seed/导出脚本沉淀）。 */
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

    /** 监控页 bootstrap：按心跳排序的连接。 */
    @GetMapping("/monitor/bootstrap")
    public R<Map<String, Object>> monitorPageBootstrap() {
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("connections", gwConnectionMapper.selectList(new LambdaQueryWrapper<MagGwConnection>()
            .orderByDesc(MagGwConnection::getLastHeartbeat).last("LIMIT 100")));
        return R.ok(vo);
    }
}
