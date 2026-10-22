package org.mag.biz.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.mag.common.core.StringUtils;
import org.mag.domain.entity.MagDevice;
import org.mag.domain.entity.MagMission;
import org.mag.domain.entity.MagNavResult;
import org.mag.domain.mapper.MagDeviceMapper;
import org.mag.domain.mapper.MagMissionMapper;
import org.mag.domain.mapper.MagNavResultMapper;
import org.mag.domain.mapper.MagPageMapper;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 时序曲线 / 回放（移植旧栈 MagController 的 telemetry/series、replay/meta、replay/nav 语义）。
 *
 * @author mag-v2
 */
@Service
@RequiredArgsConstructor
public class MagSeriesService {

    private final MagPageMapper pageMapper;
    private final MagMissionMapper missionMapper;
    private final MagDeviceMapper deviceMapper;
    private final MagNavResultMapper navResultMapper;

    public Map<String, Object> curveSeries(Long missionId, Long taskId, String missionCode, Long deviceId,
                                           String deviceSn, String type, LocalDateTime from, LocalDateTime to, int downsample) {
        Long mid = resolveMissionId(taskId != null ? taskId : missionId, missionCode);
        Long did = resolveDeviceId(deviceId, deviceSn);
        int fetchLimit = Math.min(Math.max(downsample, 50), 2000) * 4;
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("missionId", mid);
        vo.put("taskId", mid);
        vo.put("deviceId", did);
        String seriesType = StringUtils.isBlank(type) ? "all" : type;
        if ("all".equals(seriesType) || "mag".equals(seriesType)) {
            List<Map<String, Object>> magRows = downsampleRows(pageMapper.selectMagSeries(mid, did, from, to, fetchLimit), downsample);
            vo.put("mag", magRows);
            Map<String, Object> telemetry = buildTelemetrySeries(magRows, "mag");
            vo.put("timestamps", telemetry.get("timestamps"));
            vo.put("series", telemetry.get("series"));
        }
        if ("all".equals(seriesType) || "imu".equals(seriesType)) {
            vo.put("imu", downsampleRows(pageMapper.selectImuSeries(mid, did, from, to, fetchLimit), downsample));
        }
        if ("all".equals(seriesType) || "gnss".equals(seriesType)) {
            vo.put("gnss", downsampleRows(pageMapper.selectGnssSeries(mid, did, from, to, fetchLimit), downsample));
        }
        return vo;
    }

    public Map<String, Object> replayMeta(Long missionId, String missionCode) {
        Long mid = resolveMissionId(missionId, missionCode);
        MagMission mission = missionMapper.selectScopedById(mid);
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("missionId", mid);
        if (mission != null) {
            vo.put("missionCode", mission.getCode());
            vo.put("missionName", mission.getName());
            vo.put("status", mission.getStatus());
        }
        vo.put("events", pageMapper.selectReplayEventsByMission(mid));
        Long navCount = navResultMapper.selectCount(new LambdaQueryWrapper<MagNavResult>().eq(MagNavResult::getTaskId, mid));
        vo.put("navPointCount", navCount);
        return vo;
    }

    public Map<String, Object> replayNav(Long missionId, String missionCode,
                                         LocalDateTime from, LocalDateTime to, int limit) {
        Long mid = resolveMissionId(missionId, missionCode);
        LambdaQueryWrapper<MagNavResult> qw = new LambdaQueryWrapper<MagNavResult>()
            .eq(MagNavResult::getTaskId, mid).orderByAsc(MagNavResult::getTs);
        if (from != null) {
            qw.ge(MagNavResult::getTs, from);
        }
        if (to != null) {
            qw.le(MagNavResult::getTs, to);
        }
        qw.last("LIMIT " + Math.min(Math.max(limit, 1), 2000));
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("missionId", mid);
        vo.put("navResults", navResultMapper.selectList(qw));
        return vo;
    }

    private Long resolveMissionId(Long missionId, String missionCode) {
        if (missionId != null) {
            return missionId;
        }
        if (StringUtils.isNotBlank(missionCode)) {
            MagMission exact = missionMapper.selectScopedOne(new LambdaQueryWrapper<MagMission>()
                .eq(MagMission::getCode, missionCode).last("LIMIT 1"));
            if (exact != null) {
                return exact.getId();
            }
            MagMission fuzzy = missionMapper.selectScopedOne(new LambdaQueryWrapper<MagMission>()
                .like(MagMission::getCode, missionCode.replace("MAP-", "MAP-2026-"))
                .last("LIMIT 1"));
            if (fuzzy != null) {
                return fuzzy.getId();
            }
        }
        return 1002L;
    }

    private Long resolveDeviceId(Long deviceId, String deviceSn) {
        if (deviceId != null) {
            return deviceId;
        }
        if (StringUtils.isNotBlank(deviceSn)) {
            MagDevice dev = deviceMapper.selectScopedOne(new LambdaQueryWrapper<MagDevice>()
                .eq(MagDevice::getSn, deviceSn).last("LIMIT 1"));
            if (dev != null) {
                return dev.getId();
            }
        }
        return null;
    }

    private List<Map<String, Object>> downsampleRows(List<Map<String, Object>> rows, int maxPoints) {
        if (rows == null || rows.isEmpty() || rows.size() <= maxPoints) {
            return rows;
        }
        int step = Math.max(1, rows.size() / maxPoints);
        List<Map<String, Object>> out = new ArrayList<>();
        for (int i = 0; i < rows.size(); i += step) {
            out.add(rows.get(i));
        }
        return out;
    }

    private Map<String, Object> buildTelemetrySeries(List<Map<String, Object>> rows, String kind) {
        Map<String, Object> series = new LinkedHashMap<>();
        List<Object> timestamps = new ArrayList<>();
        List<Object> magX = new ArrayList<>();
        List<Object> magY = new ArrayList<>();
        List<Object> magZ = new ArrayList<>();
        if (rows != null) {
            for (Map<String, Object> row : rows) {
                timestamps.add(row.get("ts") != null ? row.get("ts") : row.get("time"));
                if ("mag".equals(kind)) {
                    magX.add(row.get("mag_x") != null ? row.get("mag_x") : row.get("magX"));
                    magY.add(row.get("mag_y") != null ? row.get("mag_y") : row.get("magY"));
                    magZ.add(row.get("mag_z") != null ? row.get("mag_z") : row.get("magZ"));
                }
            }
        }
        series.put("mag_x", magX);
        series.put("mag_y", magY);
        series.put("mag_z", magZ);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("timestamps", timestamps);
        out.put("series", series);
        return out;
    }
}
