package org.mag.biz.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.mag.domain.entity.MagAlarm;
import org.mag.domain.entity.MagCoverageCell;
import org.mag.domain.entity.MagDevice;
import org.mag.domain.entity.MagMission;
import org.mag.domain.entity.MagProdJob;
import org.mag.domain.entity.MagSpatialObject;
import org.mag.domain.mapper.MagAlarmMapper;
import org.mag.domain.mapper.MagCoverageCellMapper;
import org.mag.domain.mapper.MagDeviceMapper;
import org.mag.domain.mapper.MagMissionMapper;
import org.mag.domain.mapper.MagProdJobMapper;
import org.mag.domain.mapper.MagSpatialObjectMapper;
import org.mag.domain.vo.MagDashboardKpiVo;
import org.mag.domain.vo.MagDashboardTodoVo;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 工作台指标/待办/地图叠加（移植 ruoyi-mag MagDashboardService，逻辑逐行一致）。
 *
 * @author mag-v2
 */
@Service
@RequiredArgsConstructor
public class MagDashboardService {

    private static final Set<String> ONLINE = Set.of("ONLINE", "BUSY", "UPDATING", "FAULT");

    private final MagDeviceMapper deviceMapper;
    private final MagMissionMapper missionMapper;
    private final MagAlarmMapper alarmMapper;
    private final MagSpatialObjectMapper spatialObjectMapper;
    private final MagCoverageCellMapper coverageCellMapper;
    private final MagProdJobMapper prodJobMapper;

    public MagDashboardKpiVo loadKpi(Long projectId) {
        MagDashboardKpiVo vo = new MagDashboardKpiVo();
        vo.setProjectId(projectId);

        LambdaQueryWrapper<MagDevice> devQ = new LambdaQueryWrapper<>();
        if (projectId != null) {
            devQ.eq(MagDevice::getTenantId, projectId);
        }
        List<MagDevice> devices = deviceMapper.selectScopedList(devQ);
        vo.setOnlineDevices((int) devices.stream()
            .filter(d -> d.getOnlineStatus() != null && ONLINE.contains(d.getOnlineStatus()))
            .count());

        LambdaQueryWrapper<MagMission> misQ = new LambdaQueryWrapper<>();
        if (projectId != null) {
            misQ.eq(MagMission::getProjectId, projectId);
        }
        List<MagMission> missions = missionMapper.selectScopedList(misQ);
        vo.setExecutingMissions((int) missions.stream().filter(m -> "EXECUTING".equals(m.getStatus())).count());
        vo.setPendingReview((int) missions.stream().filter(m -> "PENDING_REVIEW".equals(m.getStatus())).count());

        LambdaQueryWrapper<MagAlarm> alarmQ = new LambdaQueryWrapper<MagAlarm>().eq(MagAlarm::getStatus, "open");
        vo.setOpenAlarms((int) (long) alarmMapper.selectCount(alarmQ));
        return vo;
    }

    public List<MagDashboardTodoVo> loadTodos(Long projectId) {
        List<MagDashboardTodoVo> todos = new ArrayList<>();

        LambdaQueryWrapper<MagMission> reviewQ = new LambdaQueryWrapper<MagMission>()
            .eq(MagMission::getStatus, "PENDING_REVIEW")
            .orderByDesc(MagMission::getUpdatedAt)
            .last("LIMIT 5");
        if (projectId != null) {
            reviewQ.eq(MagMission::getProjectId, projectId);
        }
        for (MagMission m : missionMapper.selectScopedList(reviewQ)) {
            MagDashboardTodoVo t = new MagDashboardTodoVo();
            t.setId("review-" + m.getId());
            t.setText("审核任务 " + m.getCode() + " · " + m.getName());
            t.setColor("var(--yellow)");
            t.setActionView("tasks");
            t.setActionFilter("待审核");
            t.setDone(false);
            todos.add(t);
        }

        LambdaQueryWrapper<MagProdJob> failQ = new LambdaQueryWrapper<MagProdJob>()
            .eq(MagProdJob::getStatus, "FAILED")
            .orderByDesc(MagProdJob::getUpdatedAt)
            .last("LIMIT 3");
        for (MagProdJob job : prodJobMapper.selectList(failQ)) {
            MagDashboardTodoVo t = new MagDashboardTodoVo();
            t.setId("prod-" + job.getId());
            t.setText("生产任务 " + (job.getSourceBatch() != null ? job.getSourceBatch() : job.getId()) + " 处理失败");
            t.setColor("var(--red)");
            t.setActionView("production");
            t.setDone(false);
            todos.add(t);
        }

        LambdaQueryWrapper<MagAlarm> alarmQ = new LambdaQueryWrapper<MagAlarm>()
            .eq(MagAlarm::getStatus, "open")
            .orderByDesc(MagAlarm::getCreatedAt)
            .last("LIMIT 3");
        for (MagAlarm a : alarmMapper.selectList(alarmQ)) {
            MagDashboardTodoVo t = new MagDashboardTodoVo();
            t.setId("alarm-" + a.getId());
            t.setText("处理告警 · " + a.getMessage());
            t.setColor("critical".equals(a.getLevel()) ? "var(--red)" : "var(--yellow)");
            t.setActionView("alerts");
            t.setDone(false);
            todos.add(t);
        }
        return todos;
    }

    public Map<String, Object> loadMapOverlay(Long projectId) {
        Map<String, Object> vo = new LinkedHashMap<>();

        LambdaQueryWrapper<MagSpatialObject> spatialQ = new LambdaQueryWrapper<MagSpatialObject>()
            .ne(MagSpatialObject::getStatus, "deleted")
            .orderByAsc(MagSpatialObject::getObjType)
            .last("LIMIT 500");
        if (projectId != null) {
            spatialQ.eq(MagSpatialObject::getProjectId, projectId);
        }
        vo.put("spatials", spatialObjectMapper.selectList(spatialQ));

        LambdaQueryWrapper<MagMission> routeQ = new LambdaQueryWrapper<MagMission>()
            .isNotNull(MagMission::getRoute)
            .in(MagMission::getStatus, "EXECUTING", "PUBLISHED", "DISPATCHING", "PAUSED")
            .last("LIMIT 100");
        if (projectId != null) {
            routeQ.eq(MagMission::getProjectId, projectId);
        }
        vo.put("activeRoutes", missionMapper.selectScopedList(routeQ));

        LambdaQueryWrapper<MagDevice> devQ = new LambdaQueryWrapper<MagDevice>()
            .in(MagDevice::getOnlineStatus, ONLINE)
            .last("LIMIT 100");
        vo.put("onlineDevices", deviceMapper.selectScopedList(devQ));

        vo.put("coverageCells", coverageCellMapper.selectList(new LambdaQueryWrapper<MagCoverageCell>()
            .orderByAsc(MagCoverageCell::getMagMapId)
            .last("LIMIT 2000")));
        return vo;
    }
}