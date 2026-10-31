package org.mag.device.api;

import org.mag.device.entity.MagDevice;
import org.mag.device.entity.MagDeviceCert;
import org.mag.device.entity.MagDeviceGroup;
import org.mag.device.entity.MagGwConnection;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * 设备域对外唯一查询门面。
 *
 * <p>其他模块不得 import 设备 Mapper；聚合面（bootstrap/dashboard/series）一律走本接口。</p>
 */
public interface MagDeviceQueryService extends DeviceLookup {

    /** 控制台 scoped 列表（部门数据权限）；tenantId 非空时额外按租户过滤。 */
    List<MagDevice> listScopedRecent(Long tenantId, int limit);

    /** 非 deleted 台账，按 SN 升序（设备 bootstrap）。 */
    List<MagDevice> listActiveScoped(int limit);

    /** 在线态集合内的 scoped 设备（dashboard 地图叠加）。 */
    List<MagDevice> listScopedByOnlineStatus(Collection<String> onlineStatuses, int limit);

    /** 按 SN scoped 精确匹配（曲线解析 deviceId）。 */
    Optional<MagDevice> findScopedBySn(String sn);

    /** 按主键 scoped 精确匹配（Agent 研判 inspect）。 */
    Optional<MagDevice> findScopedById(Long id);

    List<MagGwConnection> listRecentConnections(int limit);

    /** 按最近心跳排序（监控页 bootstrap）。 */
    List<MagGwConnection> listConnectionsByHeartbeat(int limit);

    List<MagDeviceCert> listCerts(int limit);

    /** 分组列表并填充成员（与 /mag/group 同语义）。 */
    List<MagDeviceGroup> listGroupsWithMembers(int limit);

    /** KPI：在线设备数（onlineStatuses 命中）。 */
    int countOnlineScoped(Long tenantId, Set<String> onlineStatuses);
}
