package org.mag.alarm.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.mag.security.MagOperatorContext;
import org.mag.common.core.PageResult;
import org.mag.common.core.StringUtils;
import org.mag.domain.entity.MagAlarm;
import org.mag.domain.mapper.MagAlarmMapper;
import org.mag.domain.page.PageQuery;
import org.mag.domain.vo.MagAlarmAssignRequest;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.stream.Collectors;

/**
 * 告警域（移植 ruoyi-mag MagController 告警段 + MagAlarmController ack/assign，
 * 逻辑逐行一致：CRUD 直通 mapper、ack/assign 置 acknowledged + 处理人 + 处理时间；
 * 旧 @Log(title, businessType) 操作日志经 {@link MagAuditLogService#record} 落 audit_log）。
 *
 * @author mag-v2
 */
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "mag.alarm", name = "api-enabled", havingValue = "true", matchIfMissing = true)
public class MagAlarmService {

    private final MagAlarmMapper alarmMapper;
    private final MagAuditLogService auditLogService;

    public PageResult<MagAlarm> list(MagAlarm query, PageQuery pageQuery) {
        Page<MagAlarm> page = pageQuery.build();
        alarmMapper.selectPage(page, alarmCondition(query));
        return PageResult.build(page.getRecords(), page.getTotal());
    }

    public MagAlarm info(Long id) {
        return alarmMapper.selectById(id);
    }

    public void add(MagAlarm bo) {
        alarmMapper.insert(bo);
        auditLogService.record("alarm.create", "alarm", "alarm:" + bo.getId(), "告警");
    }

    public void edit(MagAlarm bo) {
        alarmMapper.updateById(bo);
        auditLogService.record("alarm.update", "alarm",
            bo.getId() == null ? "alarm" : "alarm:" + bo.getId(), "告警");
    }

    public void remove(Long[] ids) {
        alarmMapper.deleteByIds(Arrays.stream(ids).toList());
        auditLogService.record("alarm.delete", "alarm",
            "alarm:" + Arrays.stream(ids).map(String::valueOf).collect(Collectors.joining(",")),
            "告警");
    }

    /**
     * 告警确认（旧 @Log 告警确认）。
     *
     * @return 更新后的告警；不存在返回 null（由控制器回 R.fail("告警不存在: " + id)）
     */
    public MagAlarm ack(Long id) {
        MagAlarm alarm = alarmMapper.selectById(id);
        if (alarm == null) {
            return null;
        }
        alarm.setStatus("acknowledged");
        alarm.setHandler(MagOperatorContext.current());
        alarm.setHandledAt(LocalDateTime.now());
        alarmMapper.updateById(alarm);
        auditLogService.record("alarm.update", "alarm", "alarm:" + id, "告警确认");
        return alarm;
    }

    /**
     * 告警指派（旧 @Log 告警指派）：body.handler 有值取 trim 后值，否则回退当前操作人。
     *
     * @return 更新后的告警；不存在返回 null（由控制器回 R.fail("告警不存在: " + id)）
     */
    public MagAlarm assign(Long id, MagAlarmAssignRequest req) {
        MagAlarm alarm = alarmMapper.selectById(id);
        if (alarm == null) {
            return null;
        }
        String handler = req != null && StringUtils.isNotBlank(req.getHandler())
            ? req.getHandler().trim()
            : MagOperatorContext.current();
        alarm.setStatus("acknowledged");
        alarm.setHandler(handler);
        alarm.setHandledAt(LocalDateTime.now());
        alarmMapper.updateById(alarm);
        auditLogService.record("alarm.update", "alarm", "alarm:" + id, "告警指派");
        return alarm;
    }

    private LambdaQueryWrapper<MagAlarm> alarmCondition(MagAlarm q) {
        return new LambdaQueryWrapper<MagAlarm>()
            .eq(StringUtils.isNotBlank(q.getLevel()), MagAlarm::getLevel, q.getLevel())
            .eq(StringUtils.isNotBlank(q.getStatus()), MagAlarm::getStatus, q.getStatus())
            .eq(q.getDeviceId() != null, MagAlarm::getDeviceId, q.getDeviceId())
            .eq(q.getMissionId() != null, MagAlarm::getMissionId, q.getMissionId())
            .orderByDesc(MagAlarm::getCreatedAt);
    }
}
