package org.mag.alarm.controller;

import lombok.RequiredArgsConstructor;
import org.mag.alarm.service.MagAlarmService;
import org.mag.common.core.PageResult;
import org.mag.common.core.R;
import org.mag.domain.entity.MagAlarm;
import org.mag.domain.page.PageQuery;
import org.mag.domain.vo.MagAlarmAssignRequest;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 告警域（移植 ruoyi-mag MagController 告警段 + MagAlarmController，
 * 契约不变：/mag/alarm/{list,{id},POST,PUT,DELETE/{ids},{id}/ack,{id}/assign}；
 * 旧 @Log 操作日志经 MagAuditLogService 落 audit_log，不写框架 sys_oper_log）。
 *
 * @author mag-v2
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/mag/alarm")
@ConditionalOnProperty(prefix = "mag.alarm", name = "api-enabled", havingValue = "true", matchIfMissing = true)
public class MagAlarmController {

    private final MagAlarmService alarmService;

    @GetMapping("/list")
    public R<PageResult<MagAlarm>> list(MagAlarm query, PageQuery pageQuery) {
        return R.ok(alarmService.list(query, pageQuery));
    }

    @GetMapping("/{id}")
    public R<MagAlarm> info(@PathVariable Long id) {
        return R.ok(alarmService.info(id));
    }

    @PostMapping
    public R<Void> add(@RequestBody MagAlarm bo) {
        alarmService.add(bo);
        return R.ok();
    }

    @PutMapping
    public R<Void> edit(@RequestBody MagAlarm bo) {
        alarmService.edit(bo);
        return R.ok();
    }

    @DeleteMapping("/{ids}")
    public R<Void> remove(@PathVariable Long[] ids) {
        alarmService.remove(ids);
        return R.ok();
    }

    @PostMapping("/{id}/ack")
    public R<MagAlarm> ack(@PathVariable Long id) {
        MagAlarm alarm = alarmService.ack(id);
        if (alarm == null) {
            return R.fail("告警不存在: " + id);
        }
        return R.ok(alarm);
    }

    @PostMapping("/{id}/assign")
    public R<MagAlarm> assign(@PathVariable Long id,
                              @RequestBody(required = false) MagAlarmAssignRequest req) {
        MagAlarm alarm = alarmService.assign(id, req);
        if (alarm == null) {
            return R.fail("告警不存在: " + id);
        }
        return R.ok(alarm);
    }
}
