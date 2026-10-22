package org.mag.biz.controller;

import lombok.RequiredArgsConstructor;
import org.mag.biz.infra.MagGeoServerReloadService;
import org.mag.biz.infra.MagInfraProbeService;
import org.mag.biz.infra.MagPostgisSyncService;
import org.mag.common.core.R;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 基础设施域（移植 ruoyi-mag MagInfraController，契约不变）。
 *
 * <p>PostGIS 已接入（旁路副本）：mag.stream.postgis-enabled=true 时 /geoserver/sync
 * 执行 MySQL → PostGIS 三表单向同步 + GeoServer reload，响应形态与旧系统
 * 启用态一致（counts: spatial/coverage/track + geoserverReload）；
 * 关闭态失败文案与旧系统逐字一致（黄金 diff 校验）。</p>
 *
 * @author mag-v2
 */
@RestController
@RequestMapping("/mag/infra")
@RequiredArgsConstructor
public class MagInfraController {

    private final MagInfraProbeService probeService;
    private final org.springframework.beans.factory.ObjectProvider<MagPostgisSyncService> postgisSyncService;
    private final MagGeoServerReloadService geoServerReloadService;

    @GetMapping("/status")
    public R<Map<String, Object>> status() {
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("datasources", probeService.datasourceCards());
        return R.ok(vo);
    }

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
     * PostGIS 断点续跑（R2b'）：从上个失败单元继续，不重复已成功单元。
     * 与 /geoserver/sync 不同，本接口不抛异常，返回带 status/failedUnit 的状态供运维判断。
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