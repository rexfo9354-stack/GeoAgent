package org.mag.device.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.mag.common.core.PageResult;
import org.mag.common.core.StringUtils;
import org.mag.device.entity.MagDeviceGroup;
import org.mag.device.entity.MagDevice;
import org.mag.device.entity.MagDeviceCert;
import org.mag.device.mapper.MagDeviceCertMapper;
import org.mag.device.mapper.MagDeviceGroupMapper;
import org.mag.device.mapper.MagDeviceMapper;
import org.mag.domain.page.PageQuery;
import org.mag.security.MagOperatorContext;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

/**
 * 设备域：终台台账 CRUD（/bootstrap 聚合视图已移至 biz 聚合面，见阶段0说明）。
 */
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "mag.device", name = "api-enabled", havingValue = "true", matchIfMissing = true)
public class MagDeviceService {

    private final MagDeviceMapper deviceMapper;
    private final MagDeviceCertMapper deviceCertMapper;
    private final MagDeviceGroupMapper deviceGroupMapper;
    private final MagDeviceGroupService deviceGroupService;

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
        stampNew(bo);
        deviceMapper.insert(bo);
        return bo;
    }

    public void edit(MagDevice bo) {
        deviceMapper.updateScopedById(bo);
    }

    public void remove(Long[] ids) {
        deviceMapper.deleteScopedByIds(Arrays.stream(ids).toList());
    }

    public List<MagDeviceCert> certListOf(Long deviceId) {
        return deviceCertMapper.selectList(new LambdaQueryWrapper<MagDeviceCert>()
            .eq(MagDeviceCert::getDeviceId, deviceId));
    }

    /** 设备台账创建人落位（设备域本地实现；身份读取经 mag-security.MagOperatorContext）。 */
    private void stampNew(MagDevice device) {
        if (device.getDeptId() == null) {
            device.setDeptId(MagOperatorContext.currentDeptId());
        }
        if (StringUtils.isBlank(device.getCreatedBy())) {
            device.setCreatedBy(MagOperatorContext.current());
        }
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
