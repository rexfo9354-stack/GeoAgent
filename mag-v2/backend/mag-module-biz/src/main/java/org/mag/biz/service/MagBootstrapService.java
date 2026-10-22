package org.mag.biz.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.mag.domain.entity.MagAlarm;
import org.mag.domain.entity.MagCalibCoeff;
import org.mag.domain.entity.MagCoverageCell;
import org.mag.domain.entity.MagDevice;
import org.mag.domain.entity.MagDeviceCert;
import org.mag.domain.entity.MagDeviceGroup;
import org.mag.domain.entity.MagGwConnection;
import org.mag.domain.entity.MagMapProduct;
import org.mag.domain.entity.MagMission;
import org.mag.domain.entity.MagMissionPlan;
import org.mag.domain.entity.MagProdJob;
import org.mag.domain.entity.MagSpatialObject;
import org.mag.domain.entity.MagTransferJob;
import org.mag.domain.mapper.MagAlarmMapper;
import org.mag.domain.mapper.MagCalibCoeffMapper;
import org.mag.domain.mapper.MagCoverageCellMapper;
import org.mag.domain.mapper.MagDeviceCertMapper;
import org.mag.domain.mapper.MagDeviceGroupMapper;
import org.mag.domain.mapper.MagDeviceMapper;
import org.mag.domain.mapper.MagGwConnectionMapper;
import org.mag.domain.mapper.MagMapProductMapper;
import org.mag.domain.mapper.MagMissionMapper;
import org.mag.domain.mapper.MagMissionPlanMapper;
import org.mag.domain.mapper.MagProdJobMapper;
import org.mag.domain.mapper.MagSpatialObjectMapper;
import org.mag.domain.mapper.MagTransferJobMapper;
import org.mag.domain.vo.MagBootstrapVo;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 全局 bootstrap 数据包（移植旧 MagBootstrapService.loadBootstrap——
 * 13 表查询的排序与条数上限逐行一致：常规表 LIMIT 500、覆盖格点 5000、分组/计划 200）。
 * 消费方：GET /mag/bootstrap 与 /open-api/mag/bootstrap（签名鉴权读面）。
 *
 * @author mag-v2
 */
@Service
@RequiredArgsConstructor
public class MagBootstrapService {

    private final MagMissionMapper missionMapper;
    private final MagDeviceMapper deviceMapper;
    private final MagSpatialObjectMapper spatialObjectMapper;
    private final MagMapProductMapper mapProductMapper;
    private final MagAlarmMapper alarmMapper;
    private final MagCoverageCellMapper coverageCellMapper;
    private final MagProdJobMapper prodJobMapper;
    private final MagCalibCoeffMapper calibCoeffMapper;
    private final MagGwConnectionMapper gwConnectionMapper;
    private final MagTransferJobMapper transferJobMapper;
    private final MagDeviceCertMapper deviceCertMapper;
    private final MagDeviceGroupMapper deviceGroupMapper;
    private final MagMissionPlanMapper missionPlanMapper;
    private final MagDeviceGroupService deviceGroupService;

    public MagBootstrapVo loadBootstrap() {
        MagBootstrapVo vo = new MagBootstrapVo();
        vo.setMissions(missionMapper.selectScopedList(new LambdaQueryWrapper<MagMission>().orderByDesc(MagMission::getId).last("LIMIT 500")));
        vo.setDevices(deviceMapper.selectScopedList(new LambdaQueryWrapper<MagDevice>().orderByDesc(MagDevice::getId).last("LIMIT 500")));
        vo.setSpatials(spatialObjectMapper.selectList(new LambdaQueryWrapper<MagSpatialObject>().orderByDesc(MagSpatialObject::getId).last("LIMIT 500")));
        vo.setMapProducts(mapProductMapper.selectList(new LambdaQueryWrapper<MagMapProduct>().orderByDesc(MagMapProduct::getId).last("LIMIT 500")));
        vo.setAlarms(alarmMapper.selectList(new LambdaQueryWrapper<MagAlarm>().orderByDesc(MagAlarm::getId).last("LIMIT 500")));
        vo.setCoverageCells(coverageCellMapper.selectList(new LambdaQueryWrapper<MagCoverageCell>()
            .orderByAsc(MagCoverageCell::getMagMapId).orderByAsc(MagCoverageCell::getCellX).orderByAsc(MagCoverageCell::getCellY).last("LIMIT 5000")));
        vo.setProdJobs(prodJobMapper.selectList(new LambdaQueryWrapper<MagProdJob>()
            .orderByAsc(MagProdJob::getPriority).orderByAsc(MagProdJob::getId).last("LIMIT 500")));
        vo.setCalibCoeffs(calibCoeffMapper.selectList(new LambdaQueryWrapper<MagCalibCoeff>()
            .orderByDesc(MagCalibCoeff::getUpdatedAt).last("LIMIT 500")));
        vo.setGwConnections(gwConnectionMapper.selectList(new LambdaQueryWrapper<MagGwConnection>()
            .orderByDesc(MagGwConnection::getConnectedAt).last("LIMIT 500")));
        vo.setTransferJobs(transferJobMapper.selectList(new LambdaQueryWrapper<MagTransferJob>()
            .orderByDesc(MagTransferJob::getCreatedAt).last("LIMIT 500")));
        vo.setDeviceCerts(deviceCertMapper.selectList(new LambdaQueryWrapper<MagDeviceCert>()
            .orderByAsc(MagDeviceCert::getDeviceId).last("LIMIT 500")));
        List<MagDeviceGroup> groups = deviceGroupMapper.selectList(new LambdaQueryWrapper<MagDeviceGroup>()
            .orderByAsc(MagDeviceGroup::getId).last("LIMIT 200"));
        deviceGroupService.fillGroupMembers(groups);
        vo.setDeviceGroups(groups);
        vo.setPlans(missionPlanMapper.selectList(new LambdaQueryWrapper<MagMissionPlan>()
            .orderByDesc(MagMissionPlan::getUpdatedAt).last("LIMIT 200")));
        return vo;
    }
}
