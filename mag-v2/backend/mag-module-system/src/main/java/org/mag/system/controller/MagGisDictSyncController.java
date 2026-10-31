package org.mag.system.controller;

import lombok.RequiredArgsConstructor;
import org.mag.common.core.R;
import org.mag.system.api.GisSysDictSync;
import org.mag.system.api.GisSysDictSyncResult;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * GIS 字典刷写留在 mag-server。路径仍是 /mag/gis/types/sync-dict。
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/mag/gis/types")
public class MagGisDictSyncController {

    private final GisSysDictSync gisSysDictSync;

    @PostMapping("/sync-dict")
    public R<GisSysDictSyncResult> syncDict() {
        return R.ok(gisSysDictSync.replaceFromGisCatalog());
    }
}
