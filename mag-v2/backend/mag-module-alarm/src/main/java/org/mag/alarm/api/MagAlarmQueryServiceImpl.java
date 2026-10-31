package org.mag.alarm.api;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.mag.domain.entity.MagAlarm;
import org.mag.domain.entity.MagAuditLog;
import org.mag.domain.mapper.MagAlarmMapper;
import org.mag.domain.mapper.MagAuditLogMapper;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class MagAlarmQueryServiceImpl implements MagAlarmQueryService {

    private final MagAlarmMapper alarmMapper;
    private final MagAuditLogMapper auditLogMapper;

    @Override
    public List<MagAlarm> listRecent(int limit) {
        return alarmMapper.selectList(new LambdaQueryWrapper<MagAlarm>()
            .orderByDesc(MagAlarm::getId)
            .last("LIMIT " + clamp(limit)));
    }

    @Override
    public int countOpen() {
        return Math.toIntExact(alarmMapper.selectCount(
            new LambdaQueryWrapper<MagAlarm>().eq(MagAlarm::getStatus, "open")));
    }

    @Override
    public List<MagAlarm> listOpenRecent(int limit) {
        return alarmMapper.selectList(new LambdaQueryWrapper<MagAlarm>()
            .eq(MagAlarm::getStatus, "open")
            .orderByDesc(MagAlarm::getCreatedAt)
            .last("LIMIT " + clamp(limit)));
    }

    @Override
    public List<MagAlarm> listOpenByDevice(Long deviceId, int limit) {
        return alarmMapper.selectList(new LambdaQueryWrapper<MagAlarm>()
            .eq(MagAlarm::getStatus, "open")
            .eq(MagAlarm::getDeviceId, deviceId)
            .orderByDesc(MagAlarm::getCreatedAt)
            .last("LIMIT " + clamp(limit)));
    }

    @Override
    public List<MagAuditLog> listRecentAudit(int limit) {
        return auditLogMapper.selectList(new LambdaQueryWrapper<MagAuditLog>()
            .orderByDesc(MagAuditLog::getTs)
            .last("LIMIT " + clamp(limit)));
    }

    private static int clamp(int limit) {
        if (limit <= 0) {
            return 20;
        }
        return Math.min(limit, 5000);
    }
}
