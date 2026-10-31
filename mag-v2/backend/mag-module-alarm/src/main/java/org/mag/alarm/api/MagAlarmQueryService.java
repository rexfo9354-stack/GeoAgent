package org.mag.alarm.api;

import org.mag.domain.entity.MagAlarm;
import org.mag.domain.entity.MagAuditLog;

import java.util.List;

/**
 * 告警与审计的只读门面。写面在 /mag/alarm 与 /mag/audit。
 */
public interface MagAlarmQueryService {

    List<MagAlarm> listRecent(int limit);

    int countOpen();

    List<MagAlarm> listOpenRecent(int limit);

    List<MagAlarm> listOpenByDevice(Long deviceId, int limit);

    List<MagAuditLog> listRecentAudit(int limit);
}
