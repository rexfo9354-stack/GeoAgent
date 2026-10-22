package org.mag.framework.log.event;

import org.mag.framework.log.domain.SysOperLog;
import org.springframework.context.ApplicationEvent;

/**
 * 操作日志事件（对应旧系统 org.dromara.common.log.event.OperLogEvent；
 * 由 @Log 切面发布，system 模块监听器消费落库）。
 *
 * @author mag-v2
 */
public class OperLogEvent extends ApplicationEvent {

    private final SysOperLog sysOperLog;

    public OperLogEvent(SysOperLog sysOperLog) {
        super(sysOperLog);
        this.sysOperLog = sysOperLog;
    }

    public SysOperLog getSysOperLog() {
        return sysOperLog;
    }
}