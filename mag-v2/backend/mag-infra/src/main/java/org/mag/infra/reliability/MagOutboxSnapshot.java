package org.mag.infra.reliability;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Outbox 可靠事件快照（积压 / 死信 / commandId 对账）。
 */
public record MagOutboxSnapshot(
    long missionPending,
    long missionGatewayAccepted,
    long missionFailed,
    long missionTimeout,
    long missionStaleAccepted,
    long missionDuplicateCommandIds,
    Long missionOldestPendingAgeSec,
    long telemetryPending,
    long telemetryRunning,
    long telemetryFailed,
    Long telemetryOldestPendingAgeSec,
    long prodPending,
    long prodRunning,
    long prodFailed,
    Long prodOldestPendingAgeSec,
    long sampledAtEpochMs
) {
    public Map<String, Object> toMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        Map<String, Object> mission = new LinkedHashMap<>();
        mission.put("pending", missionPending);
        mission.put("gatewayAccepted", missionGatewayAccepted);
        mission.put("failed", missionFailed);
        mission.put("timeout", missionTimeout);
        mission.put("staleAccepted", missionStaleAccepted);
        mission.put("duplicateCommandIds", missionDuplicateCommandIds);
        mission.put("oldestPendingAgeSec", missionOldestPendingAgeSec);
        mission.put("backlog", missionPending + missionGatewayAccepted);
        mission.put("deadLetter", missionFailed + missionTimeout);
        m.put("missionDispatch", mission);

        Map<String, Object> tele = new LinkedHashMap<>();
        tele.put("pending", telemetryPending);
        tele.put("running", telemetryRunning);
        tele.put("failed", telemetryFailed);
        tele.put("oldestPendingAgeSec", telemetryOldestPendingAgeSec);
        tele.put("backlog", telemetryPending + telemetryRunning);
        tele.put("deadLetter", telemetryFailed);
        m.put("telemetryIngest", tele);

        Map<String, Object> prod = new LinkedHashMap<>();
        prod.put("pending", prodPending);
        prod.put("running", prodRunning);
        prod.put("failed", prodFailed);
        prod.put("oldestPendingAgeSec", prodOldestPendingAgeSec);
        prod.put("backlog", prodPending + prodRunning);
        prod.put("deadLetter", prodFailed);
        m.put("prodJob", prod);

        m.put("sampledAtEpochMs", sampledAtEpochMs);
        return m;
    }
}
