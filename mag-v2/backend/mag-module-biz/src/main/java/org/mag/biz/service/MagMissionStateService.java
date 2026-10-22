package org.mag.biz.service;

import lombok.RequiredArgsConstructor;
import org.mag.biz.infra.MagGatewayMissionClient;
import org.mag.biz.security.MagOperatorContext;
import org.mag.common.core.StringUtils;
import org.mag.common.core.exception.ServiceException;
import org.mag.domain.entity.MagMission;
import org.mag.domain.entity.MagMissionReview;
import org.mag.domain.entity.MagMissionTransitionRequest;
import org.mag.domain.mapper.MagMissionMapper;
import org.mag.domain.mapper.MagMissionReviewMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.Set;

/**
 * 飞行任务 SM-1 状态流转（移植 ruoyi-mag MagMissionStateService）。
 */
@Service
@RequiredArgsConstructor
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

    private final MagMissionMapper missionMapper;
    private final MagMissionReviewMapper missionReviewMapper;
    private final MagGatewayMissionClient gatewayMissionClient;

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
                gatewayMissionClient.dispatch(mission, null);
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
        return mission;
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
