package org.mag.spatial.controller;

import lombok.RequiredArgsConstructor;
import org.mag.common.core.R;
import org.mag.spatial.entity.MagSpatialObject;
import org.mag.spatial.service.MagSpatialConflictService;
import org.mag.spatial.vo.MagSpatialConflictRequest;
import org.mag.spatial.vo.MagSpatialConflictVo;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 任务空域视图（/mag/spatial/airspace/*）。
 *
 * <p>在空间对象 7 类主表之上提供空域一等语义：高度范围聚合、3D 冲突判定
 * （plane → 空域柱体垂直相交）、任务航线批量核查。数据仍落
 * {@code spatial_object}（altitude_min / altitude_max 为高度维事实源）。</p>
 *
 * @author mag-v2
 */
@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/mag/spatial/airspace")
@ConditionalOnProperty(prefix = "mag.spatial", name = "api-enabled", havingValue = "true", matchIfMissing = true)
public class MagAirspaceController {

    private final MagSpatialConflictService conflictService;

    /** 空域列表（限制类 + 可飞类，含高度范围），供三维空域图层与面板 */
    @GetMapping("/list")
    public R<List<MagSpatialObject>> list(@RequestParam(required = false) Long projectId) {
        return R.ok(conflictService.listAirspaces(projectId));
    }

    /** 空域统计：按类型计数 + 限制类/可飞类汇总 */
    @GetMapping("/stats")
    public R<Map<String, Object>> stats(@RequestParam(required = false) Long projectId) {
        List<MagSpatialObject> zones = conflictService.listAirspaces(projectId);
        Map<String, Long> byType = new LinkedHashMap<>();
        int restrict = 0;
        int flyable = 0;
        for (MagSpatialObject zone : zones) {
            byType.merge(zone.getObjType(), 1L, Long::sum);
            if (MagSpatialConflictService.AIRSPACE_TYPES.indexOf(zone.getObjType()) < 4) {
                restrict++;
            } else {
                flyable++;
            }
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("total", zones.size());
        out.put("restrictCount", restrict);
        out.put("flyableCount", flyable);
        out.put("byType", byType);
        return R.ok(out);
    }

    /** 3D 冲突判定：geometry + altitudeMin/altitudeMax（米）。带高度时启用垂直相交过滤 */
    @PostMapping("/conflict-check")
    public R<MagSpatialConflictVo> conflictCheck(@RequestBody MagSpatialConflictRequest req) {
        return R.ok(conflictService.checkConflict(req));
    }

    /** 任务航线批量空域核查：项目下 mission_route 空间对象逐一按自身高度范围检测 */
    @GetMapping("/route-check")
    public R<List<Map<String, Object>>> routeCheck(@RequestParam(required = false) Long projectId) {
        List<MagSpatialObject> routes = conflictService.listProjectRoutes(projectId);
        List<Map<String, Object>> out = new ArrayList<>();
        for (MagSpatialObject route : routes) {
            MagSpatialConflictVo vo = conflictService.checkRoute(route, projectId);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("routeId", route.getId());
            row.put("routeName", route.getName());
            row.put("altitudeMin", route.getAltitudeMin());
            row.put("altitudeMax", route.getAltitudeMax());
            row.put("hasConflict", vo.getHasConflict());
            row.put("conflicts", vo.getConflicts());
            out.add(row);
        }
        return R.ok(out);
    }
}
