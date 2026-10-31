package org.mag.mission.infra;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.mag.infra.reliability.MagReliabilityEventCounters;
import org.mag.mission.entity.MagMission;
import org.mag.mission.entity.MagMissionDispatchItem;
import org.mag.mission.mapper.MagMissionDispatchItemMapper;
import org.mag.mission.mapper.MagMissionMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 任务下发投递器（阶段1 可外置到 mag-mission-service；Outbox 表不变）。
 *
 * <p>扫描 mission_dispatch_item：
 * 1) PENDING → 调网关（事务外）→ GATEWAY_ACCEPTED；失败退避重试，超限 FAILED；
 * 2) GATEWAY_ACCEPTED 超过 expireAt 未收到回执 → TIMEOUT，任务停在原状态待重下发/人工。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "mag.mission", name = "dispatch-worker-enabled", havingValue = "true", matchIfMissing = true)
public class MagMissionDispatchWorker {

    private final MagMissionMapper missionMapper;
    private final MagMissionDispatchItemMapper dispatchItemMapper;
    private final MagGatewayMissionClient gatewayMissionClient;
    private final MagReliabilityEventCounters reliabilityCounters;

    @Value("${mag.mission.dispatch-poll-batch:20}")
    private int batchLimit;

    @Value("${mag.mission.dispatch-max-retries:5}")
    private int maxRetries;

    @Value("${mag.mission.dispatch-retry-backoff-ms:5000}")
    private long backoffMs;

    @Value("${mag.mission.dispatch-lease-ms:30000}")
    private long leaseMs;

    @Scheduled(fixedDelayString = "${mag.mission.dispatch-poll-ms:2000}")
    public void pump() {
        LocalDateTime now = LocalDateTime.now();
        List<MagMissionDispatchItem> due = dispatchItemMapper.selectDue(now, batchLimit);
        if (due.isEmpty()) {
            return;
        }
        for (MagMissionDispatchItem item : due) {
            if (!claim(item, now)) {
                continue;
            }
            try {
                handle(item, now);
            } catch (Exception e) {
                log.warn("dispatch item {} handling failed: {}", item.getId(), e.getMessage());
            }
        }
    }

    /**
     * 多副本互斥：只有 CAS 认领成功的副本才投递；租约 {@code mag.mission.dispatch-lease-ms}
     * 内未回写结果则租约到期后可被其它副本重新认领（至少一次投递，网关/设备按 commandId 去重）。
     */
    private boolean claim(MagMissionDispatchItem item, LocalDateTime now) {
        LocalDateTime lease = now.plusNanos(leaseMs * 1_000_000);
        return dispatchItemMapper.claim(item.getId(), item.getStatus(), item.getNextAttemptAt(), lease, now) == 1;
    }

    private void handle(MagMissionDispatchItem item, LocalDateTime now) {
        switch (item.getStatus()) {
            case MagMissionDispatchItem.STATUS_PENDING -> tryDeliver(item, now);
            case MagMissionDispatchItem.STATUS_GATEWAY_ACCEPTED -> maybeTimeout(item, now);
            default -> { /* ACKED/FAILED/TIMEOUT/CANCELLED 不处理 */ }
        }
    }

    private void tryDeliver(MagMissionDispatchItem item, LocalDateTime now) {
        MagMission mission = missionMapper.selectById(item.getMissionId());
        if (mission == null) {
            dispatchItemMapper.updateProgress(item.getId(), MagMissionDispatchItem.STATUS_FAILED,
                maxRetries, null, null, "mission " + item.getMissionId() + " deleted", now);
            reliabilityCounters.deadLetter("mission_dispatch", "mission_missing");
            return;
        }
        boolean ok;
        try {
            ok = gatewayMissionClient.dispatch(mission, null, item.getCommandId());
        } catch (Exception e) {
            int retry = (item.getRetryCount() == null ? 0 : item.getRetryCount()) + 1;
            String err = truncate(e.getMessage());
            log.info("dispatch item {} attempt {} failed: {}", item.getId(), retry, err);
            if (retry >= maxRetries) {
                dispatchItemMapper.updateProgress(item.getId(), MagMissionDispatchItem.STATUS_FAILED,
                    retry, null, null, err, now);
                reliabilityCounters.deadLetter("mission_dispatch", "max_retries");
            } else {
                dispatchItemMapper.updateProgress(item.getId(), MagMissionDispatchItem.STATUS_PENDING,
                    retry, now.plusNanos(backoffMs * 1_000_000), null, err, now);
            }
            return;
        }
        if (ok) {
            dispatchItemMapper.updateProgress(item.getId(), MagMissionDispatchItem.STATUS_GATEWAY_ACCEPTED,
                item.getRetryCount() == null ? 0 : item.getRetryCount(), null, now, null, now);
        }
    }

    private void maybeTimeout(MagMissionDispatchItem item, LocalDateTime now) {
        if (item.getExpireAt() != null && item.getExpireAt().isAfter(now)) {
            return;
        }
        dispatchItemMapper.updateProgress(item.getId(), MagMissionDispatchItem.STATUS_TIMEOUT,
            item.getRetryCount() == null ? 0 : item.getRetryCount(), null, null,
            "no gateway/device receipt before expireAt", now);
        reliabilityCounters.deadLetter("mission_dispatch", "timeout");
        log.warn("dispatch item {} TIMEOUT (mission {})", item.getId(), item.getMissionCode());
    }

    private static String truncate(String s) {
        if (s == null) {
            return null;
        }
        return s.length() > 250 ? s.substring(0, 250) : s;
    }
}
