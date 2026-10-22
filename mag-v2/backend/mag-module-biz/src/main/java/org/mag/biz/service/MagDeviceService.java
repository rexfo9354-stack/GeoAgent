package org.mag.biz.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.mag.biz.security.MagOperatorContext;
import org.mag.common.core.PageResult;
import org.mag.common.core.StringUtils;
import org.mag.domain.entity.MagCalibCoeff;
import org.mag.domain.entity.MagDevice;
import org.mag.domain.entity.MagDeviceCert;
import org.mag.domain.entity.MagDeviceGroup;
import org.mag.domain.entity.MagMission;
import org.mag.domain.entity.MagTransferJob;
import org.mag.domain.mapper.MagCalibCoeffMapper;
import org.mag.domain.mapper.MagDeviceCertMapper;
import org.mag.domain.mapper.MagDeviceGroupMapper;
import org.mag.domain.mapper.MagDeviceMapper;
import org.mag.domain.mapper.MagMissionMapper;
import org.mag.domain.mapper.MagTransferJobMapper;
import org.mag.domain.page.PageQuery;
import org.mag.domain.vo.MagDeviceBootstrapVo;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class MagDeviceService {

    private final MagDeviceMapper deviceMapper;
    private final MagDeviceCertMapper deviceCertMapper;
    private final MagDeviceGroupMapper deviceGroupMapper;
    private final MagDeviceGroupService deviceGroupService;
    private final MagTransferJobMapper transferJobMapper;
    private final MagCalibCoeffMapper calibCoeffMapper;
    private final MagMissionMapper missionMapper;

    public MagDeviceBootstrapVo bootstrap() {
        MagDeviceBootstrapVo vo = new MagDeviceBootstrapVo();
        vo.setDevices(deviceMapper.selectScopedList(new LambdaQueryWrapper<MagDevice>()
            .ne(MagDevice::getStatus, "deleted")
            .orderByAsc(MagDevice::getSn)
            .last("LIMIT 500")));
        vo.setCerts(deviceCertMapper.selectList(new LambdaQueryWrapper<MagDeviceCert>()
            .orderByAsc(MagDeviceCert::getDeviceId).last("LIMIT 500")));
        List<MagDeviceGroup> groups = deviceGroupMapper.selectList(new LambdaQueryWrapper<MagDeviceGroup>()
            .orderByAsc(MagDeviceGroup::getId).last("LIMIT 200"));
        deviceGroupService.fillGroupMembers(groups);
        vo.setGroups(groups);
        vo.setTransferJobs(transferJobMapper.selectList(new LambdaQueryWrapper<MagTransferJob>()
            .orderByDesc(MagTransferJob::getCreatedAt).last("LIMIT 200")));
        vo.setCalibCoeffs(calibCoeffMapper.selectList(new LambdaQueryWrapper<MagCalibCoeff>()
            .orderByDesc(MagCalibCoeff::getUpdatedAt).last("LIMIT 200")));
        Map<Long, String> tasks = new LinkedHashMap<>();
        for (Map<String, Object> row : deviceMapper.selectActiveDeviceTasks()) {
            Object did = row.get("deviceId");
            Object code = row.get("taskCode");
            if (did != null && code != null) {
                tasks.put(((Number) did).longValue(), String.valueOf(code));
            }
        }
        vo.setDeviceTasks(tasks);
        Map<Long, String> missionCodes = new LinkedHashMap<>();
        missionMapper.selectScopedList(new LambdaQueryWrapper<MagMission>()
            .select(MagMission::getId, MagMission::getCode)
            .orderByAsc(MagMission::getId)
            .last("LIMIT 500"))
            .forEach(m -> missionCodes.put(m.getId(), m.getCode()));
        vo.setMissionCodes(missionCodes);
        return vo;
    }

    public PageResult<MagDevice> list(MagDevice query, PageQuery pageQuery) {
        Page<MagDevice> page = pageQuery.build();
        deviceMapper.selectScopedPage(page, deviceCondition(query));
        return PageResult.build(page.getRecords(), page.getTotal());
    }

    public MagDevice info(Long id) {
        return deviceMapper.selectScopedById(id);
    }

    public MagDevice add(MagDevice bo) {
        if (bo.getOnlineStatus() == null) {
            bo.setOnlineStatus("REGISTERED");
        }
        if (bo.getStatus() == null) {
            bo.setStatus("active");
        }
        if (bo.getCreatedAt() == null) {
            bo.setCreatedAt(LocalDateTime.now());
        }
        bo.setUpdatedAt(LocalDateTime.now());
        MagOperatorContext.stamp(bo);
        deviceMapper.insert(bo);
        return bo;
    }

    public void edit(MagDevice bo) {
        deviceMapper.updateScopedById(bo);
    }

    public void remove(Long[] ids) {
        deviceMapper.deleteScopedByIds(Arrays.stream(ids).toList());
    }

    private LambdaQueryWrapper<MagDevice> deviceCondition(MagDevice q) {
        MagDevice probe = q != null ? q : new MagDevice();
        return new LambdaQueryWrapper<MagDevice>()
            .eq(StringUtils.isNotBlank(probe.getSn()), MagDevice::getSn, probe.getSn())
            .eq(StringUtils.isNotBlank(probe.getOnlineStatus()), MagDevice::getOnlineStatus, probe.getOnlineStatus())
            .like(StringUtils.isNotBlank(probe.getModel()), MagDevice::getModel, probe.getModel())
            .orderByDesc(MagDevice::getCreatedAt);
    }
}
