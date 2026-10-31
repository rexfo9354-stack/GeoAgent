package org.mag.spatial.controller;

import lombok.RequiredArgsConstructor;
import org.mag.common.core.R;
import org.mag.spatial.infra.MagGeoServerReloadService;
import org.mag.spatial.infra.MagPostgisSyncService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * MySQL → PostGIS 全量同步与 GeoServer reload。
 * 单 jar 时随空间 API 留在 mag-server；写面外置后只在 mag-spatial-service 注册。
 * /mag/infra/status 仍在 biz。
 */
@RestController
@RequestMapping("/mag/infra")
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "mag.spatial", name = "api-enabled", havingValue = "true", matchIfMissing = true)
public class MagInfraSyncController {

    private final ObjectProvider<MagPostgisSyncService> postgisSyncService;
    private final MagGeoServerReloadService geoServerReloadService;

    @GetMapping("/postgis/sync-status")
    public R<Map<String, Object>> postgisSyncStatus() {
        MagPostgisSyncService sync = postgisSyncService.getIfAvailable();
        if (sync == null) {
            return R.ok(Map.of("status", "disabled", "message", "PostGIS 未启用"));
        }
        return R.ok(sync.getLastSyncStatus());
    }

    @PostMapping("/geoserver/sync")
    public R<Map<String, Object>> geoserverSync() {
        MagPostgisSyncService sync = postgisSyncService.getIfAvailable();
        if (sync == null) {
            return R.fail("PostGIS 未启用，请设置 mag.stream.postgis-enabled=true");
        }
        Map<String, Object> counts = sync.syncAll();
        geoServerReloadService.reload();
        counts.put("geoserverReload", true);
        return R.ok(counts);
    }

    /**
     * 断点续跑：从上个失败单元继续。不抛异常，返回 status/failedUnit 供运维判断。
     */
    @PostMapping("/postgis/sync-resume")
    public R<Map<String, Object>> postgisSyncResume() {
        MagPostgisSyncService sync = postgisSyncService.getIfAvailable();
        if (sync == null) {
            return R.fail("PostGIS 未启用，请设置 mag.stream.postgis-enabled=true");
        }
        Map<String, Object> counts = sync.resume();
        geoServerReloadService.reload();
        Map<String, Object> vo = new LinkedHashMap<>(sync.getLastSyncStatus());
        vo.put("counts", counts);
        vo.put("geoserverReload", true);
        return R.ok(vo);
    }
}
