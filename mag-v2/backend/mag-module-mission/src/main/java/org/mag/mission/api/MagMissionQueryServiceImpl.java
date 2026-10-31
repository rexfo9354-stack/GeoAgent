package org.mag.mission.api;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.mag.common.core.StringUtils;
import org.mag.mission.entity.MagMission;
import org.mag.mission.entity.MagMissionPlan;
import org.mag.mission.mapper.MagMissionMapper;
import org.mag.mission.mapper.MagMissionPlanMapper;
import org.mag.remote.DomainReadClient;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class MagMissionQueryServiceImpl implements MagMissionQueryService {

    private final MagMissionMapper missionMapper;
    private final MagMissionPlanMapper missionPlanMapper;
    private final DomainReadClient reads;

    @Override
    public List<MagMission> listScopedRecent(Long projectId, int limit) {
        LambdaQueryWrapper<MagMission> q = new LambdaQueryWrapper<MagMission>()
            .orderByDesc(MagMission::getId)
            .last("LIMIT " + clamp(limit, 1, 2000));
        if (projectId != null) {
            q.eq(MagMission::getProjectId, projectId);
        }
        return missionMapper.selectScopedList(q);
    }

    @Override
    public List<MagMissionPlan> listPlansRecent(int limit) {
        return missionPlanMapper.selectList(new LambdaQueryWrapper<MagMissionPlan>()
            .orderByDesc(MagMissionPlan::getUpdatedAt)
            .last("LIMIT " + clamp(limit, 1, 500)));
    }

    @Override
    public Optional<MagMissionPlan> findPlanByMissionId(Long missionId) {
        if (missionId == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(missionPlanMapper.selectOne(new LambdaQueryWrapper<MagMissionPlan>()
            .eq(MagMissionPlan::getMissionId, missionId)
            .orderByDesc(MagMissionPlan::getUpdatedAt)
            .last("LIMIT 1")));
    }

    @Override
    public Optional<MagMission> findScopedById(Long id) {
        if (id == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(missionMapper.selectScopedById(id));
    }

    @Override
    public Optional<MagMission> resolveScopedByCode(String missionCode) {
        if (StringUtils.isBlank(missionCode)) {
            return Optional.empty();
        }
        MagMission exact = missionMapper.selectScopedOne(new LambdaQueryWrapper<MagMission>()
            .eq(MagMission::getCode, missionCode).last("LIMIT 1"));
        if (exact != null) {
            return Optional.of(exact);
        }
        MagMission fuzzy = missionMapper.selectScopedOne(new LambdaQueryWrapper<MagMission>()
            .like(MagMission::getCode, missionCode.replace("MAP-", "MAP-2026-"))
            .last("LIMIT 1"));
        return Optional.ofNullable(fuzzy);
    }

    @Override
    public List<MagMission> listScopedByStatus(Long projectId, String status, int limit) {
        LambdaQueryWrapper<MagMission> q = new LambdaQueryWrapper<MagMission>()
            .eq(MagMission::getStatus, status)
            .orderByDesc(MagMission::getUpdatedAt)
            .last("LIMIT " + clamp(limit, 1, 500));
        if (projectId != null) {
            q.eq(MagMission::getProjectId, projectId);
        }
        return missionMapper.selectScopedList(q);
    }

    @Override
    public List<MagMission> listScopedActiveRoutes(Long projectId, Collection<String> statuses, int limit) {
        LambdaQueryWrapper<MagMission> q = new LambdaQueryWrapper<MagMission>()
            .isNotNull(MagMission::getRoute)
            .in(MagMission::getStatus, statuses)
            .last("LIMIT " + clamp(limit, 1, 500));
        if (projectId != null) {
            q.eq(MagMission::getProjectId, projectId);
        }
        return missionMapper.selectScopedList(q);
    }

    @Override
    public int countScopedByStatus(Long projectId, String status) {
        return (int) listScopedRecent(projectId, 10_000).stream()
            .filter(m -> status.equals(m.getStatus()))
            .count();
    }

    @Override
    public Map<Long, String> mapActiveDeviceTaskCodes() {
        Set<Long> visible = new HashSet<>();
        for (JsonNode device : reads.list("device", "listActiveScoped", Map.of("limit", 2000))) {
            if (device != null && device.hasNonNull("id")) {
                visible.add(device.get("id").asLong());
            }
        }
        Map<Long, String> tasks = new LinkedHashMap<>();
        for (Map<String, Object> row : missionMapper.selectActiveDeviceTasks()) {
            Object did = row.get("deviceId");
            Object code = row.get("taskCode");
            if (did instanceof Number number && code != null && visible.contains(number.longValue())) {
                tasks.put(number.longValue(), String.valueOf(code));
            }
        }
        return tasks;
    }

    @Override
    public Map<Long, String> mapMissionCodes(int limit) {
        Map<Long, String> codes = new LinkedHashMap<>();
        missionMapper.selectScopedList(new LambdaQueryWrapper<MagMission>()
                .select(MagMission::getId, MagMission::getCode)
                .orderByAsc(MagMission::getId)
                .last("LIMIT " + clamp(limit, 1, 2000)))
            .forEach(m -> codes.put(m.getId(), m.getCode()));
        return codes;
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(v, max));
    }
}
