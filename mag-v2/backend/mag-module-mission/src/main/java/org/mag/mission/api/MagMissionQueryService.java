package org.mag.mission.api;

import org.mag.mission.entity.MagMission;
import org.mag.mission.entity.MagMissionPlan;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 任务域对外查询门面。聚合面与其他域不得 import mission Mapper。
 */
public interface MagMissionQueryService {

    List<MagMission> listScopedRecent(Long projectId, int limit);

    List<MagMissionPlan> listPlansRecent(int limit);

    /** 任务对应的最新航线规划（分析页航迹偏差的规划折线来源）。 */
    Optional<MagMissionPlan> findPlanByMissionId(Long missionId);

    Optional<MagMission> findScopedById(Long id);

    /** 精确 code，再模糊 MAP- → MAP-2026-（曲线/回放解析，语义与旧 MagSeriesService 一致）。 */
    Optional<MagMission> resolveScopedByCode(String missionCode);

    List<MagMission> listScopedByStatus(Long projectId, String status, int limit);

    List<MagMission> listScopedActiveRoutes(Long projectId, Collection<String> statuses, int limit);

    int countScopedByStatus(Long projectId, String status);

    /** deviceId → 当前绑定/执行中的任务 code（原 MagDeviceMapper.selectActiveDeviceTasks）。 */
    Map<Long, String> mapActiveDeviceTaskCodes();

    /** id → code 字典（设备 bootstrap）。 */
    Map<Long, String> mapMissionCodes(int limit);
}
