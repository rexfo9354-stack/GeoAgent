package org.mag.spatial.controller;

import lombok.RequiredArgsConstructor;
import org.mag.spatial.service.MagSpatialConflictService;
import org.mag.spatial.service.MagSpatialService;
import org.mag.common.core.PageResult;
import org.mag.common.core.R;
import org.mag.spatial.entity.MagSpatialObject;
import org.mag.spatial.entity.MagSpatialObjectAudit;
import org.mag.domain.page.PageQuery;
import org.mag.spatial.vo.MagSpatialConflictRequest;
import org.mag.spatial.vo.MagSpatialConflictVo;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 空间对象域（移植 ruoyi-mag MagController 空间段 + MagSpatialController，
 * 契约不变：/mag/spatial/{list,{id},{id}/audits,POST,PUT,DELETE/{ids},{id}/hide,
 * conflict-check,import,export}）。
 *
 * @author mag-v2
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/mag/spatial")
@ConditionalOnProperty(prefix = "mag.spatial", name = "api-enabled", havingValue = "true", matchIfMissing = true)
public class MagSpatialController {

    private final MagSpatialService spatialService;
    private final MagSpatialConflictService conflictService;

    @GetMapping("/list")
    public R<PageResult<MagSpatialObject>> list(MagSpatialObject query, PageQuery pageQuery) {
        return R.ok(spatialService.list(query, pageQuery));
    }

    @GetMapping("/{id}")
    public R<MagSpatialObject> info(@PathVariable Long id) {
        return R.ok(spatialService.info(id));
    }

    @GetMapping("/{id}/audits")
    public R<List<MagSpatialObjectAudit>> audits(@PathVariable Long id) {
        return R.ok(spatialService.audits(id));
    }

    @PostMapping
    public R<MagSpatialObject> add(@RequestBody MagSpatialObject bo) {
        return R.ok(spatialService.add(bo));
    }

    @PutMapping
    public R<MagSpatialObject> edit(@RequestBody MagSpatialObject bo) {
        MagSpatialObject updated = spatialService.edit(bo);
        if (updated == null) {
            return R.fail("空间对象不存在");
        }
        return R.ok(updated);
    }

    @DeleteMapping("/{ids}")
    public R<Void> remove(@PathVariable Long[] ids) {
        spatialService.remove(ids);
        return R.ok();
    }

    /** 隐藏图层（软删除，保留审计） */
    @PostMapping("/{id}/hide")
    public R<Void> hide(@PathVariable Long id) {
        if (!spatialService.hide(id)) {
            return R.fail("空间对象不存在");
        }
        return R.ok();
    }

    @PostMapping("/conflict-check")
    public R<MagSpatialConflictVo> conflictCheck(@RequestBody MagSpatialConflictRequest req) {
        return R.ok(conflictService.checkConflict(req));
    }

    @PostMapping("/import")
    public R<Map<String, Object>> spatialImport(@RequestBody Map<String, Object> body) {
        return R.ok(spatialService.importFeatures(body));
    }

    @GetMapping("/export")
    public R<Map<String, Object>> spatialExport(@RequestParam(required = false) Long projectId,
                                                @RequestParam(required = false) String objType) {
        return R.ok(spatialService.export(projectId, objType));
    }
}
