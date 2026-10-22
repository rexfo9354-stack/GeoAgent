package org.mag.biz.controller;

import lombok.RequiredArgsConstructor;
import org.mag.biz.service.MagGisTypeCatalogService;
import org.mag.biz.service.MagGisTypeDictSyncService;
import org.mag.biz.service.MagGisTreeService;
import org.mag.biz.service.MagSpatialService;
import org.mag.common.core.R;
import org.mag.domain.vo.MagGisBootstrapVo;
import org.mag.domain.vo.MagGisTypeCatalogVo;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * GIS 域（移植 ruoyi-mag MagGisController / MagGisTypeController / MagController gis 段，
 * 契约不变：/mag/gis/{tree,types,types/sync-dict,bootstrap}）。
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
public class MagGisController {

    private final MagGisTreeService gisTreeService;
    private final MagGisTypeCatalogService gisTypeCatalogService;
    private final MagGisTypeDictSyncService gisTypeDictSyncService;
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
     * 将 gis_type_dict 同步到 sys_dict（供 /system/dict 展示与管理）
     */
    @PostMapping("/types/sync-dict")
    public R<MagGisTypeDictSyncService.SyncResult> syncDict() {
        return R.ok(gisTypeDictSyncService.syncToSysDict());
    }

    /**
     * GIS 页 bootstrap：空间对象列表 + 行政区划树
     */
    @GetMapping("/bootstrap")
    public R<MagGisBootstrapVo> gisBootstrap() {
        return R.ok(spatialService.gisBootstrap());
    }
}
