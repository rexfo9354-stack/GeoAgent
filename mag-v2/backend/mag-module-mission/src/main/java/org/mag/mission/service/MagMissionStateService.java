package org.mag.mission.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.mag.common.core.StringUtils;
import org.mag.common.core.exception.ServiceException;
import org.mag.infra.reliability.MagReliabilityEventCounters;
import org.mag.mission.entity.MagMission;
import org.mag.mission.entity.MagMissionDispatchItem;
import org.mag.mission.entity.MagMissionReview;
import org.mag.mission.entity.MagMissionTransitionRequest;
import org.mag.mission.mapper.MagMissionDispatchItemMapper;
import org.mag.mission.mapper.MagMissionMapper;
import org.mag.mission.mapper.MagMissionReviewMapper;
import org.mag.security.MagOperatorContext;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 飞行任务 SM-1 状态流转（移植 ruoyi-mag MagMissionStateService + 阶段0 Outbox 五步）。
 *
 * <p>阶段0 改造（§6 可靠状态机）：DISPATCH 不再在事务内调用网关 HTTP。
 * 同一事务只做：状态写 DISPATCHING + 落 mission_dispatch_item 待投递记录；提交后
 * 由 {@link org.mag.mission.infra.MagMissionDispatchWorker} 在事务外投递。
 * 事务提交失败时设备不会已收到指令，消除半提交。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "mag.mission", name = "api-enabled", havingValue = "true", matchIfMissing = true)
public class MagMissionStateService {

    public enum Action {
        APPROVE, REJECT, PUBLISH, DISPATCH, ACK, PAUSE, RESUME, CANCEL
    }

    private static final Map<Action, Map<String, String>> TRANSITIONS = Map.of(
        Action.APPROVE, Map.of("PENDING_REVIEW", "APPROVED"),
        Action.REJECT, Map.of("PENDING_REVIEW", "REJECTED"),
        Action.PUBLISH, Map.of("APPROVED", "PUBLISHED"),
        Action.DISPATCH, Map.of("PUBLISHED", "DISPATCHING"),
        Action.ACK, Map.of("DISPATCHING", "EXECUTING"),
        Action.PAUSE, Map.of("EXECUTING", "PAUSED"),
        Action.RESUME, Map.of("PAUSED", "EXECUTING"),
        Action.CANCEL, Map.of(
            "PUBLISHED", "CANCELLED",
            "DISPATCHING", "CANCELLED",
            "EXECUTING", "CANCELLED",
            "PAUSED", "CANCELLED"
        )
    );

    private static final Map<Action, String> REVIEW_ACTION = Map.ofEntries(
        Map.entry(Action.APPROVE, "approve"),
        Map.entry(Action.REJECT, "reject"),
        Map.entry(Action.PUBLISH, "publish"),
        Map.entry(Action.DISPATCH, "dispatch"),
        Map.entry(Action.ACK, "ack"),
        Map.entry(Action.PAUSE, "pause"),
        Map.entry(Action.RESUME, "resume"),
        Map.entry(Action.CANCEL, "cancel")
    );

    /** DISPATCH 待投递记录的过期窗口（秒）：超期未收到回执 → TIMEOUT（可重试） */
    private static final long DISPATCH_EXPIRE_SECONDS = 600;

    private final MagMissionMapper missionMapper;
    private final MagMissionReviewMapper missionReviewMapper;
    private final MagMissionDispatchItemMapper dispatchItemMapper;
    private final MagReliabilityEventCounters reliabilityCounters;

    @Transactional(rollbackFor = Exception.class)
    public MagMission transition(Long missionId, Action action, MagMissionTransitionRequest req) {
        MagMission mission = missionMapper.selectScopedById(missionId);
        if (mission == null) {
            throw new ServiceException("任务不存在: " + missionId);
        }
        String from = mission.getStatus();
        String to = resolveTarget(action, from);
        if (to == null) {
            throw new ServiceException("任务 " + mission.getCode() + " 当前状态「" + from + "」不允许执行「"
                + action.name().toLowerCase() + "」");
        }
        if (action == Action.REJECT && (req == null || StringUtils.isBlank(req.getComment()))) {
            throw new ServiceException("驳回必须填写原因");
        }

        LocalDateTime now = LocalDateTime.now();
        String operator = MagOperatorContext.current();

        mission.setStatus(to);
        mission.setUpdatedAt(now);
        switch (action) {
            case APPROVE -> {
                mission.setReviewer(operator);
                mission.setReviewTime(now);
                mission.setReviewerComment(null);
            }
            case REJECT -> {
                mission.setReviewer(operator);
                mission.setReviewTime(now);
                mission.setReviewerComment(req.getComment().trim());
            }
            case PUBLISH -> mission.setPublishTime(now);
            case DISPATCH -> {
                if (mission.getProgress() == null || mission.getProgress() == 0) {
                    mission.setProgress(1);
                }
                // Outbox 五步第 2 步：同事务落待投递记录；HTTP 调用移交投递器（事务外）
                insertDispatchItem(mission, now);
            }
            case ACK -> {
                if (mission.getProgress() == null || mission.getProgress() < 5) {
                    mission.setProgress(5);
                }
            }
            case CANCEL -> mission.setProgress(0);
            default -> { /* pause/resume */ }
        }

        missionMapper.updateScopedById(mission);
        recordReview(mission.getId(), action, operator, req != null ? req.getComment() : null, now);
        if (action == Action.CANCEL) {
            cancelPendingDispatch(mission, now);
        }
        return mission;
    }

    /**
     * 网关/设备回执 → ACK（幂等）。
     * 回执按 commandId 或任务 code 定位；已 EXECUTING 的任务重复回执直接忽略。
     *
     * @return 本次是否执行了流转
     */
    public boolean receiptAck(String missionCode, String commandId) {
        MagMission mission = missionMapper.selectOne(
            new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<MagMission>()
                .eq(MagMission::getCode, missionCode)
                .last("LIMIT 1"));
        if (mission == null) {
            throw new ServiceException("任务不存在: " + missionCode);
        }
        if (!"DISPATCHING".equals(mission.getStatus())) {
            log.info("mission {} receipt ignored, status={}", missionCode, mission.getStatus());
            return false;
        }
        transition(mission.getId(), Action.ACK, null);
        ackDispatchItem(mission.getId(), commandId);
        reliabilityCounters.acked("mission_dispatch");
        return true;
    }

    /** 命令 id 幂等对账：回执到达时把对应投递记录置为 ACKED。 */
    private void ackDispatchItem(Long missionId, String commandId) {
        com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<MagMissionDispatchItem> uw =
            new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<MagMissionDispatchItem>()
                .eq(MagMissionDispatchItem::getMissionId, missionId)
                .eq(commandId != null, MagMissionDispatchItem::getCommandId, commandId)
                .in(MagMissionDispatchItem::getStatus,
                    MagMissionDispatchItem.STATUS_PENDING, MagMissionDispatchItem.STATUS_GATEWAY_ACCEPTED)
                .set(MagMissionDispatchItem::getStatus, MagMissionDispatchItem.STATUS_ACKED)
                .set(MagMissionDispatchItem::getUpdatedAt, LocalDateTime.now());
        dispatchItemMapper.update(null, uw);
    }

    private void insertDispatchItem(MagMission mission, LocalDateTime now) {
        // SN 在投递期由投递器解析（演示设备保持旧行为 fallback demo-dev）。
        // 阶段1 引入「任务-设备绑定」后，此处写入绑定 SN，解析走设备查询接口。
        MagMissionDispatchItem item = new MagMissionDispatchItem();
        item.setCommandId("cmd-" + UUID.randomUUID());
        item.setMissionId(mission.getId());
        item.setMissionCode(mission.getCode());
        item.setDeviceSn(null);
        item.setExpireAt(now.plusSeconds(DISPATCH_EXPIRE_SECONDS));
        item.setStatus(MagMissionDispatchItem.STATUS_PENDING);
        item.setRetryCount(0);
        item.setNextAttemptAt(now);
        item.setCreatedAt(now);
        item.setUpdatedAt(now);
        dispatchItemMapper.insert(item);
    }

    private void cancelPendingDispatch(MagMission mission, LocalDateTime now) {
        dispatchItemMapper.update(null,
            new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<MagMissionDispatchItem>()
                .eq(MagMissionDispatchItem::getMissionId, mission.getId())
                .in(MagMissionDispatchItem::getStatus,
                    MagMissionDispatchItem.STATUS_PENDING, MagMissionDispatchItem.STATUS_GATEWAY_ACCEPTED)
                .set(MagMissionDispatchItem::getStatus, MagMissionDispatchItem.STATUS_CANCELLED)
                .set(MagMissionDispatchItem::getUpdatedAt, now));
    }

    private String resolveTarget(Action action, String fromStatus) {
        Map<String, String> map = TRANSITIONS.get(action);
        if (map == null) {
            return null;
        }
        return map.get(fromStatus);
    }

    private void recordReview(Long missionId, Action action, String operator, String comment, LocalDateTime at) {
        MagMissionReview review = new MagMissionReview();
        review.setMissionId(missionId);
        review.setAction(REVIEW_ACTION.get(action));
        review.setOperator(operator);
        review.setComment(comment);
        review.setCreatedAt(at);
        missionReviewMapper.insert(review);
    }

    public Set<String> allowedFrom(Action action) {
        return TRANSITIONS.getOrDefault(action, Map.of()).keySet();
    }
}
