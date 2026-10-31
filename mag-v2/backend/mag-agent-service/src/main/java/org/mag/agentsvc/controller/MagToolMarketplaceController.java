package org.mag.agentsvc.controller;

import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.mag.agentsvc.marketplace.ToolMarketplaceCatalogService;
import org.mag.agentsvc.marketplace.ToolMarketplaceManifest;
import org.mag.common.core.R;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * Agent 工具市场：catalog + 一键安装（Redis 绑定）。
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/agent/v1/marketplace/tools")
public class MagToolMarketplaceController {

    private final ToolMarketplaceCatalogService catalog;

    @GetMapping
    public R<List<ToolMarketplaceManifest>> list() {
        return R.ok(catalog.listCatalog());
    }

    @GetMapping("/{id}")
    public R<ToolMarketplaceManifest> get(@PathVariable String id) {
        return R.ok(catalog.get(id));
    }

    @PostMapping("/{id}/install")
    public R<Map<String, Object>> install(@PathVariable String id, @RequestBody(required = false) InstallBody body) {
        InstallBody b = body == null ? new InstallBody() : body;
        return R.ok(catalog.install(id, b.getApiKey(), b.getEnable(), b.getCreatedBy(), b.getBaseUrl()));
    }

    @Data
    public static class InstallBody {
        /** 可选算法密钥 → X-Mag-Algo-Key；NOAA NGDC 则是 query key */
        private String apiKey;
        private Boolean enable;
        private String createdBy;
        /** MCP 插件的 HTTP 端点；空则只记绑定 */
        private String baseUrl;
    }
}
