package org.mag.mission.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.mag.mission.MagMissionStamper;
import org.mag.common.core.PageResult;
import org.mag.common.core.StringUtils;
import org.mag.mission.entity.MagMission;
import org.mag.mission.entity.MagMissionTransitionRequest;
import org.mag.mission.mapper.MagMissionMapper;
import org.mag.domain.page.PageQuery;
import org.mag.mission.vo.MagMissionValidateRouteRequest;
import org.mag.common.core.exception.ServiceException;
import org.mag.mission.vo.MagPlanValidateVo;
import org.mag.mission.support.MagRouteGeometry;
import org.mag.spatial.api.SpatialConflictClient;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "mag.mission", name = "api-enabled", havingValue = "true", matchIfMissing = true)
public class MagMissionService {

    /** 与 mission.chk_mission_type 一致 */
    private static final Set<String> MISSION_TYPES = Set.of(
        "mapping", "recheck", "gnss_denied_nav", "calibration");

    private final MagMissionMapper missionMapper;
    private final MagMissionStateService missionStateService;
    private final SpatialConflictClient spatialConflictClient;

    public PageResult<MagMission> list(MagMission query, PageQuery pageQuery) {
        Page<MagMission> page = pageQuery.build();
        missionMapper.selectScopedPage(page, missionCondition(query));
        return PageResult.build(page.getRecords(), page.getTotal());
    }

    public MagMission info(Long id) {
        return missionMapper.selectScopedById(id);
    }

    public void add(MagMission bo) {
        prepareNew(bo);
        MagMissionStamper.stamp(bo);
        missionMapper.insert(bo);
    }

    public void edit(MagMission bo) {
        missionMapper.updateScopedById(bo);
    }

    public void remove(Long[] ids) {
        missionMapper.deleteScopedByIds(Arrays.stream(ids).toList());
    }

    public MagMission transition(Long id, MagMissionStateService.Action action, MagMissionTransitionRequest req) {
        return missionStateService.transition(id, action, req);
    }

    public MagPlanValidateVo validateRoute(MagMissionValidateRouteRequest req) {
        MagPlanValidateVo vo = new MagPlanValidateVo();
        List<double[]> route = MagRouteGeometry.fromGeometry(req.getRoute());
        if (req.getMissionId() != null) {
            MagMission mission = missionMapper.selectScopedById(req.getMissionId());
            if (mission != null && route.isEmpty() && StringUtils.isNotBlank(mission.getRoute())) {
                route = MagRouteGeometry.fromGeoJson(mission.getRoute());
            }
            if (req.getProjectId() == null && mission != null) {
                req.setProjectId(mission.getProjectId());
            }
        }
        boolean coordOk = route.size() >= 4;
        vo.setCoord(coordOk);
        boolean nfzHit = spatialConflictClient.routeHasNfzConflict(req.getProjectId(), route);
        vo.setNfzConflict(nfzHit);
        vo.setNfz(!nfzHit);
        String layer = req.getHeightLayer() != null ? req.getHeightLayer() : "";
        int overlap = req.getOverlapPct() != null ? req.getOverlapPct() : 25;
        boolean clearanceOk = overlap >= 20 && (layer.contains("100") || layer.contains("L80") || layer.contains("80"));
        vo.setClearance(clearanceOk);
        boolean valid = coordOk && !nfzHit && clearanceOk;
        vo.setRouteValid(valid);
        vo.setMessage(valid ? "三重校验通过" : "校验未通过，请修正航线或参数");
        return vo;
    }

    public MagMission saveDraft(MagMission bo) {
        LocalDateTime now = LocalDateTime.now();
        bo.setStatus("DRAFT");
        if (bo.getProgress() == null) {
            bo.setProgress(0);
        }
        if (bo.getVersion() == null) {
            bo.setVersion(1);
        }
        if (bo.getId() == null) {
            prepareNew(bo);
            bo.setCreatedAt(now);
            bo.setUpdatedAt(now);
            MagMissionStamper.stamp(bo);
            missionMapper.insert(bo);
        } else {
            bo.setUpdatedAt(now);
            missionMapper.updateScopedById(bo);
        }
        return bo;
    }

    private LambdaQueryWrapper<MagMission> missionCondition(MagMission q) {
        MagMission probe = q != null ? q : new MagMission();
        return new LambdaQueryWrapper<MagMission>()
            .eq(StringUtils.isNotBlank(probe.getMissionType()), MagMission::getMissionType, probe.getMissionType())
            .eq(StringUtils.isNotBlank(probe.getStatus()), MagMission::getStatus, probe.getStatus())
            .eq(probe.getProjectId() != null, MagMission::getProjectId, probe.getProjectId())
            .like(StringUtils.isNotBlank(probe.getName()), MagMission::getName, probe.getName())
            .orderByDesc(MagMission::getCreatedAt);
    }

    private void prepareNew(MagMission bo) {
        if (bo.getProjectId() == null) {
            throw new ServiceException("请选择所属项目");
        }
        if (StringUtils.isBlank(bo.getName())) {
            throw new ServiceException("请输入任务名称");
        }
        if (!MISSION_TYPES.contains(bo.getMissionType() == null ? "" : bo.getMissionType())) {
            throw new ServiceException("任务类型仅支持磁测建图、复测、拒止导航、磁标定");
        }
        if (StringUtils.isBlank(bo.getCode())) {
            bo.setCode(genDraftCode(bo.getMissionType()));
        }
        if (StringUtils.isBlank(bo.getStatus())) {
            bo.setStatus("DRAFT");
        }
    }

    private String genDraftCode(String missionType) {
        String prefix = switch (missionType != null ? missionType : "mapping") {
            case "calibration" -> "CAL";
            case "recheck" -> "CHK";
            case "gnss_denied_nav" -> "GNSS";
            default -> "MAP";
        };
        int year = LocalDateTime.now().getYear();
        return prefix + "-DRAFT-" + year + "-" + String.format("%04d", (int) (Math.random() * 9000 + 1000));
    }
}
