package org.mag.gateway.web;

import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.mag.common.core.R;
import org.mag.gateway.marketplace.MarketplaceCatalogService;
import org.mag.gateway.marketplace.MarketplaceManifest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 本地模型供应商市场：目录 catalog + 一键安装到 model_provider。
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/model/v1/marketplace")
public class MagMarketplaceController {

    private final MarketplaceCatalogService catalog;

    @GetMapping
    public R<List<MarketplaceManifest>> list() {
        return R.ok(catalog.listCatalog());
    }

    @GetMapping("/{id}")
    public R<MarketplaceManifest> get(@PathVariable String id) {
        return R.ok(catalog.get(id));
    }

    @PostMapping("/{id}/install")
    public R<Map<String, Object>> install(@PathVariable String id, @RequestBody(required = false) InstallBody body) {
        InstallBody b = body == null ? new InstallBody() : body;
        return R.ok(catalog.install(id, b.getApiKey(), b.getEnable(), b.getTenantId(), b.getCreatedBy()));
    }

    @Data
    public static class InstallBody {
        /** 可选；留空则新建无 Key / 更新时保留原 Key */
        private String apiKey;
        /** 默认 true */
        private Boolean enable;
        private Long tenantId;
        private String createdBy;
    }
}
