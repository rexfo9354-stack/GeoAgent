package org.mag.product.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.mag.product.dto.SurfaceGridPayload;
import org.mag.product.service.MagMapProdService;
import org.mag.product.service.MagMapProdStateService;
import org.mag.product.service.MagSurfaceGridService;
import org.mag.common.core.PageResult;
import org.mag.common.core.R;
import org.mag.product.entity.MagMapProduct;
import org.mag.domain.page.PageQuery;
import com.fasterxml.jackson.databind.JsonNode;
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

@RestController
@RequiredArgsConstructor
@RequestMapping("/mag/mapprod")
@ConditionalOnProperty(prefix = "mag.product", name = "api-enabled", havingValue = "true", matchIfMissing = true)
public class MagMapProdController {

    private final MagMapProdService mapProdService;
    private final MagMapProdStateService mapProdStateService;
    private final MagSurfaceGridService surfaceGridService;

    @GetMapping("/list")
    public R<PageResult<MagMapProduct>> list(MagMapProduct query, @Validated PageQuery pageQuery) {
        return R.ok(mapProdService.list(query, pageQuery));
    }

    @GetMapping("/{id}")
    public R<MagMapProduct> info(@PathVariable Long id) {
        return R.ok(mapProdService.info(id));
    }

    @PostMapping
    public R<Void> add(@Valid @RequestBody MagMapProduct bo) {
        mapProdService.add(bo);
        return R.ok();
    }

    @PutMapping
    public R<Void> edit(@Valid @RequestBody MagMapProduct bo) {
        mapProdService.edit(bo);
        return R.ok();
    }

    @DeleteMapping("/{ids}")
    public R<Void> remove(@PathVariable Long[] ids) {
        mapProdService.remove(ids);
        return R.ok();
    }

    @PostMapping("/{id}/publish")
    public R<MagMapProduct> publish(@PathVariable Long id) {
        return R.ok(mapProdStateService.publish(id));
    }

    @PostMapping("/{id}/gray")
    public R<MagMapProduct> gray(@PathVariable Long id) {
        return R.ok(mapProdStateService.gray(id));
    }

    @PostMapping("/{id}/deprecate")
    public R<MagMapProduct> deprecate(@PathVariable Long id) {
        return R.ok(mapProdStateService.deprecate(id));
    }

    @PostMapping("/{id}/retest")
    public R<MagMapProduct> retest(@PathVariable Long id) {
        return R.ok(mapProdStateService.retest(id));
    }

    /**
     * 写入/刷新三维起伏面网格（meta_json.surfaceGrid）。
     * 前端拿到磁异常 ΔF 测点后按产品 resolution_m 建格网，落库一次即可复用。
     */
    @PutMapping("/{id}/surface-grid")
    public R<JsonNode> saveSurfaceGrid(@PathVariable Long id, @RequestBody SurfaceGridPayload payload) {
        try {
            return R.ok(surfaceGridService.save(id, payload));
        } catch (IllegalArgumentException e) {
            return R.fail(e.getMessage());
        }
    }

    @GetMapping("/{id}/surface-grid")
    public R<JsonNode> getSurfaceGrid(@PathVariable Long id) {
        try {
            return R.ok(surfaceGridService.read(id));
        } catch (IllegalArgumentException e) {
            return R.fail(e.getMessage());
        }
    }
}
