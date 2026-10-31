package org.mag.device.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.mag.common.core.PageResult;
import org.mag.common.core.StringUtils;
import org.mag.device.entity.MagDeviceGroup;
import org.mag.device.mapper.MagDeviceGroupMapper;
import org.mag.domain.page.PageQuery;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

/**
 * 设备分组（移植旧 MagController 设备分组段 + MagDeviceGroupService，契约 /mag/group/*）。
 *
 * @author mag-v2
 */
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "mag.device", name = "api-enabled", havingValue = "true", matchIfMissing = true)
public class MagDeviceGroupService {

    private final MagDeviceGroupMapper deviceGroupMapper;

    public PageResult<MagDeviceGroup> list(MagDeviceGroup query, PageQuery pageQuery) {
        Page<MagDeviceGroup> page = pageQuery.build();
        deviceGroupMapper.selectPage(page, condition(query));
        fillGroupMembers(page.getRecords());
        return PageResult.build(page.getRecords(), page.getTotal());
    }

    public MagDeviceGroup info(Long id) {
        MagDeviceGroup group = deviceGroupMapper.selectById(id);
        if (group != null) {
            fillGroupMembers(List.of(group));
        }
        return group;
    }

    public MagDeviceGroup add(MagDeviceGroup bo) {
        if (bo.getCreatedAt() == null) {
            bo.setCreatedAt(LocalDateTime.now());
        }
        deviceGroupMapper.insert(bo);
        syncGroupMembers(bo);
        return bo;
    }

    public void edit(MagDeviceGroup bo) {
        deviceGroupMapper.updateById(bo);
        syncGroupMembers(bo);
    }

    public void remove(Long[] ids) {
        deviceGroupMapper.deleteByIds(Arrays.stream(ids).toList());
    }

    public void fillGroupMembers(List<MagDeviceGroup> groups) {
        if (groups == null) {
            return;
        }
        for (MagDeviceGroup g : groups) {
            g.setMembers(deviceGroupMapper.selectMemberSns(g.getId()));
        }
    }

    public void syncGroupMembers(MagDeviceGroup bo) {
        if (bo.getId() == null || bo.getMembers() == null || bo.getMembers().isEmpty()) {
            return;
        }
        deviceGroupMapper.deleteMembers(bo.getId());
        for (String sn : bo.getMembers()) {
            if (StringUtils.isBlank(sn)) {
                continue;
            }
            Long devId = deviceGroupMapper.selectDeviceIdBySn(sn.trim());
            if (devId != null) {
                deviceGroupMapper.insertMember(bo.getId(), devId);
            }
        }
    }

    private LambdaQueryWrapper<MagDeviceGroup> condition(MagDeviceGroup q) {
        MagDeviceGroup probe = q != null ? q : new MagDeviceGroup();
        return new LambdaQueryWrapper<MagDeviceGroup>()
            .like(StringUtils.isNotBlank(probe.getName()), MagDeviceGroup::getName, probe.getName())
            .orderByAsc(MagDeviceGroup::getId);
    }
}
