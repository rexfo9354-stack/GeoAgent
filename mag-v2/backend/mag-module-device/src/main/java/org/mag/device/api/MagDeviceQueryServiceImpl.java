package org.mag.device.api;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.mag.device.entity.MagDevice;
import org.mag.device.entity.MagDeviceCert;
import org.mag.device.entity.MagDeviceGroup;
import org.mag.device.entity.MagGwConnection;
import org.mag.device.mapper.MagDeviceCertMapper;
import org.mag.device.mapper.MagDeviceGroupMapper;
import org.mag.device.mapper.MagDeviceMapper;
import org.mag.device.mapper.MagGwConnectionMapper;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * 设备域查询门面实现（设备表事实的权威读取方）。
 */
@Service
@RequiredArgsConstructor
public class MagDeviceQueryServiceImpl implements MagDeviceQueryService {

    private final MagDeviceMapper deviceMapper;
    private final MagGwConnectionMapper deviceConnMapper;
    private final MagDeviceCertMapper deviceCertMapper;
    private final MagDeviceGroupMapper deviceGroupMapper;

    @Override
    public Optional<DeviceRef> findBySn(String sn) {
        if (sn == null || sn.isBlank()) {
            return Optional.empty();
        }
        MagDevice d = deviceMapper.selectOne(new LambdaQueryWrapper<MagDevice>()
            .eq(MagDevice::getSn, sn)
            .last("LIMIT 1"));
        return d == null ? Optional.empty() : Optional.of(ref(d));
    }

    @Override
    public Optional<DeviceRef> findById(Long id) {
        if (id == null) {
            return Optional.empty();
        }
        MagDevice d = deviceMapper.selectById(id);
        return d == null ? Optional.empty() : Optional.of(ref(d));
    }

    @Override
    public List<DeviceRef> findBySns(List<String> sns) {
        if (sns == null || sns.isEmpty()) {
            return List.of();
        }
        return deviceMapper.selectList(new LambdaQueryWrapper<MagDevice>()
                .in(MagDevice::getSn, sns.stream().filter(s -> s != null && !s.isBlank()).distinct().toList())
                .last("LIMIT 500")).stream()
            .map(MagDeviceQueryServiceImpl::ref)
            .toList();
    }

    @Override
    public List<MagDevice> listScopedRecent(Long tenantId, int limit) {
        LambdaQueryWrapper<MagDevice> q = new LambdaQueryWrapper<MagDevice>()
            .orderByDesc(MagDevice::getId)
            .last("LIMIT " + clamp(limit, 1, 2000));
        if (tenantId != null) {
            q.eq(MagDevice::getTenantId, tenantId);
        }
        return deviceMapper.selectScopedList(q);
    }

    @Override
    public List<MagDevice> listActiveScoped(int limit) {
        return deviceMapper.selectScopedList(new LambdaQueryWrapper<MagDevice>()
            .ne(MagDevice::getStatus, "deleted")
            .orderByAsc(MagDevice::getSn)
            .last("LIMIT " + clamp(limit, 1, 2000)));
    }

    @Override
    public List<MagDevice> listScopedByOnlineStatus(Collection<String> onlineStatuses, int limit) {
        if (onlineStatuses == null || onlineStatuses.isEmpty()) {
            return List.of();
        }
        return deviceMapper.selectScopedList(new LambdaQueryWrapper<MagDevice>()
            .in(MagDevice::getOnlineStatus, onlineStatuses)
            .last("LIMIT " + clamp(limit, 1, 2000)));
    }

    @Override
    public Optional<MagDevice> findScopedBySn(String sn) {
        if (sn == null || sn.isBlank()) {
            return Optional.empty();
        }
        MagDevice d = deviceMapper.selectScopedOne(new LambdaQueryWrapper<MagDevice>()
            .eq(MagDevice::getSn, sn).last("LIMIT 1"));
        return Optional.ofNullable(d);
    }

    @Override
    public Optional<MagDevice> findScopedById(Long id) {
        if (id == null) {
            return Optional.empty();
        }
        MagDevice d = deviceMapper.selectScopedOne(new LambdaQueryWrapper<MagDevice>()
            .eq(MagDevice::getId, id).last("LIMIT 1"));
        return Optional.ofNullable(d);
    }

    @Override
    public List<MagGwConnection> listRecentConnections(int limit) {
        return deviceConnMapper.selectList(new LambdaQueryWrapper<MagGwConnection>()
            .orderByDesc(MagGwConnection::getConnectedAt)
            .last("LIMIT " + clamp(limit, 1, 1000)));
    }

    @Override
    public List<MagGwConnection> listConnectionsByHeartbeat(int limit) {
        return deviceConnMapper.selectList(new LambdaQueryWrapper<MagGwConnection>()
            .orderByDesc(MagGwConnection::getLastHeartbeat)
            .last("LIMIT " + clamp(limit, 1, 1000)));
    }

    @Override
    public List<MagDeviceCert> listCerts(int limit) {
        return deviceCertMapper.selectList(new LambdaQueryWrapper<MagDeviceCert>()
            .orderByAsc(MagDeviceCert::getDeviceId)
            .last("LIMIT " + clamp(limit, 1, 2000)));
    }

    @Override
    public List<MagDeviceGroup> listGroupsWithMembers(int limit) {
        List<MagDeviceGroup> groups = deviceGroupMapper.selectList(new LambdaQueryWrapper<MagDeviceGroup>()
            .orderByAsc(MagDeviceGroup::getId)
            .last("LIMIT " + clamp(limit, 1, 500)));
        for (MagDeviceGroup g : groups) {
            g.setMembers(deviceGroupMapper.selectMemberSns(g.getId()));
        }
        return groups;
    }

    @Override
    public int countOnlineScoped(Long tenantId, Set<String> onlineStatuses) {
        if (onlineStatuses == null || onlineStatuses.isEmpty()) {
            return 0;
        }
        return (int) listScopedRecent(tenantId, 10_000).stream()
            .filter(d -> d.getOnlineStatus() != null && onlineStatuses.contains(d.getOnlineStatus()))
            .count();
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(v, max));
    }

    private static DeviceRef ref(MagDevice d) {
        return new DeviceRef(d.getId(), d.getSn(), d.getModel(), d.getTenantId(), d.getDeptId(), d.getStatus());
    }
}
