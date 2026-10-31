package org.mag.spatial.controller;

import lombok.RequiredArgsConstructor;
import org.mag.spatial.service.MagGisTypeCatalogService;
import org.mag.spatial.service.MagGisTreeService;
import org.mag.spatial.service.MagSpatialService;
import org.mag.common.core.R;
import org.mag.spatial.vo.MagGisBootstrapVo;
import org.mag.spatial.vo.MagGisTypeCatalogVo;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * GIS 域（移植 ruoyi-mag MagGisController / MagGisTypeController / MagController gis 段，
 * 契约不变：/mag/gis/{tree,types,bootstrap}。
 * /mag/gis/types/sync-dict 在身份模块，留在 mag-server。
 *
 * <p>旧 /mag/gis/types/sync-dict 带 @SaCheckPermission("system:dict:edit")；
 * v2 尚无权限点模型（仅全局登录态校验），权限收敛列入后续 auth 增量，
 * 对外响应形态不变。</p>
 *
 * @author mag-v2
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/mag/gis")
@ConditionalOnProperty(prefix = "mag.spatial", name = "api-enabled", havingValue = "true", matchIfMissing = true)
public class MagGisController {

    private final MagGisTreeService gisTreeService;
    private final MagGisTypeCatalogService gisTypeCatalogService;
    private final MagSpatialService spatialService;

    @GetMapping("/tree")
    public R<List<Map<String, Object>>> tree() {
        return R.ok(gisTreeService.buildHierarchy());
    }

    /**
     * 类型目录树（含实例统计）
     *
     * @param projectId 可选，按项目统计 spatial_object 实例数
     */
    @GetMapping("/types")
    public R<MagGisTypeCatalogVo> types(@RequestParam(required = false) Long projectId) {
        return R.ok(gisTypeCatalogService.loadCatalog(projectId));
    }

    /**
     * GIS 页 bootstrap：空间对象列表 + 行政区划树
     */
    @GetMapping("/bootstrap")
    public R<MagGisBootstrapVo> gisBootstrap() {
        return R.ok(spatialService.gisBootstrap());
    }
}
