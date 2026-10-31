package org.mag.mission.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.mag.framework.mybatis.helper.DataPermissionHelper;
import org.mag.mission.service.MagMissionService;
import org.mag.mission.service.MagMissionStateService;
import org.mag.mission.support.MagMissionDispatchPermit;
import org.mag.common.core.PageResult;
import org.mag.common.core.R;
import org.mag.mission.entity.MagMission;
import org.mag.mission.entity.MagMissionTransitionRequest;
import org.mag.domain.page.PageQuery;
import org.mag.mission.vo.MagMissionValidateRouteRequest;
import org.mag.mission.vo.MagPlanValidateVo;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 任务域（移植 ruoyi-mag MagMissionController；契约 /mag/mission/*）。
 */
@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/mag/mission")
@ConditionalOnProperty(prefix = "mag.mission", name = "api-enabled", havingValue = "true", matchIfMissing = true)
public class MagMissionController {

    private final MagMissionService missionService;
    private final MagMissionDispatchPermit dispatchPermit;

    @GetMapping("/list")
    public R<PageResult<MagMission>> list(MagMission query, @Validated PageQuery pageQuery) {
        return R.ok(missionService.list(query, pageQuery));
    }

    @GetMapping("/{id}")
    public R<MagMission> info(@PathVariable Long id) {
        return R.ok(missionService.info(id));
    }

    @PostMapping
    public R<Void> add(@Valid @RequestBody MagMission bo) {
        missionService.add(bo);
        return R.ok();
    }

    @PutMapping
    public R<Void> edit(@Valid @RequestBody MagMission bo) {
        missionService.edit(bo);
        return R.ok();
    }

    @DeleteMapping("/{ids}")
    public R<Void> remove(@PathVariable Long[] ids) {
        missionService.remove(ids);
        return R.ok();
    }

    @PostMapping("/{id}/approve")
    public R<MagMission> approve(@PathVariable Long id) {
        return R.ok(missionService.transition(id, MagMissionStateService.Action.APPROVE, null));
    }

    @PostMapping("/{id}/reject")
    public R<MagMission> reject(@PathVariable Long id, @RequestBody(required = false) MagMissionTransitionRequest req) {
        return R.ok(missionService.transition(id, MagMissionStateService.Action.REJECT, req));
    }

    @PostMapping("/{id}/publish")
    public R<MagMission> publish(@PathVariable Long id) {
        return R.ok(missionService.transition(id, MagMissionStateService.Action.PUBLISH, null));
    }

    @PostMapping("/{id}/dispatch")
    public R<MagMission> dispatch(@PathVariable Long id, HttpServletRequest request) {
        if (dispatchPermit.permit(request)) {
            return R.ok(DataPermissionHelper.ignore(() ->
                missionService.transition(id, MagMissionStateService.Action.DISPATCH, null)));
        }
        return R.ok(missionService.transition(id, MagMissionStateService.Action.DISPATCH, null));
    }

    @PostMapping("/{id}/ack")
    public R<MagMission> ack(@PathVariable Long id) {
        return R.ok(missionService.transition(id, MagMissionStateService.Action.ACK, null));
    }

    @PostMapping("/{id}/pause")
    public R<MagMission> pause(@PathVariable Long id) {
        return R.ok(missionService.transition(id, MagMissionStateService.Action.PAUSE, null));
    }

    @PostMapping("/{id}/resume")
    public R<MagMission> resume(@PathVariable Long id) {
        return R.ok(missionService.transition(id, MagMissionStateService.Action.RESUME, null));
    }

    @PostMapping("/{id}/cancel")
    public R<MagMission> cancel(@PathVariable Long id, @RequestBody(required = false) MagMissionTransitionRequest req) {
        return R.ok(missionService.transition(id, MagMissionStateService.Action.CANCEL, req));
    }

    @PostMapping("/validate-route")
    public R<MagPlanValidateVo> validateRoute(@RequestBody MagMissionValidateRouteRequest req) {
        return R.ok(missionService.validateRoute(req));
    }

    @PostMapping("/draft")
    public R<MagMission> saveDraft(@Valid @RequestBody MagMission bo) {
        return R.ok(missionService.saveDraft(bo));
    }
}
