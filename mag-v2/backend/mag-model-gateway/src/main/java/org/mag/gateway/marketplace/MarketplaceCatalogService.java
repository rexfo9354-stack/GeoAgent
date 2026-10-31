package org.mag.gateway.marketplace;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.mag.common.core.exception.ServiceException;
import org.mag.gateway.config.MagModelProps;
import org.mag.gateway.entity.ModelProvider;
import org.mag.gateway.mapper.ModelProviderMapper;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * 扫描本地 marketplace 目录（或 classpath 副本），支持一键安装到 model_provider。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MarketplaceCatalogService {

    private final ObjectMapper objectMapper;
    private final ModelProviderMapper providerMapper;
    private final MagModelProps props;

    public List<MarketplaceManifest> listCatalog() {
        List<MarketplaceManifest> items = loadAll();
        Map<String, ModelProvider> installed = new LinkedHashMap<>();
        for (ModelProvider p : providerMapper.listAll()) {
            if (p.getName() != null) {
                installed.put(p.getName().toLowerCase(Locale.ROOT), p);
            }
        }
        for (MarketplaceManifest m : items) {
            String key = m.getId() == null ? "" : m.getId().toLowerCase(Locale.ROOT);
            ModelProvider p = installed.get(key);
            m.setInstalled(p != null);
            m.setEnabled(p != null && Boolean.TRUE.equals(p.getEnabled()));
        }
        items.sort(Comparator
            .comparing((MarketplaceManifest m) -> m.getSort() == null ? 100 : m.getSort())
            .thenComparing(m -> m.getId() == null ? "" : m.getId()));
        return items;
    }

    public MarketplaceManifest get(String id) {
        if (id == null || id.isBlank()) {
            throw new ServiceException("id 不能为空");
        }
        return listCatalog().stream()
            .filter(m -> id.equalsIgnoreCase(m.getId()))
            .findFirst()
            .orElseThrow(() -> new ServiceException("市场条目不存在: " + id));
    }

    /**
     * 安装：按 id 取 manifest，upsert model_provider。
     * 已存在则更新元数据；apiKey 留空保留原密钥。
     */
    public Map<String, Object> install(String id, String apiKey, Boolean enable, Long tenantId, String createdBy) {
        MarketplaceManifest m = loadRaw(id)
            .orElseThrow(() -> new ServiceException("市场条目不存在: " + id));
        if (m.getBaseUrl() == null || m.getBaseUrl().isBlank()) {
            throw new ServiceException("manifest 缺少 baseUrl: " + id);
        }
        String name = m.getId().trim();
        String type = normalizeType(m.getType());
        Optional<ModelProvider> existing = providerMapper.findByName(name);
        boolean created;
        if (existing.isEmpty()) {
            ModelProvider p = new ModelProvider();
            p.setName(name);
            p.setType(type);
            p.setBaseUrl(m.getBaseUrl().trim());
            p.setApiKey(blankToNull(apiKey));
            p.setDefaultModel(m.getDefaultModel());
            p.setTimeoutSeconds(m.getTimeoutSeconds() != null ? m.getTimeoutSeconds() : 60);
            p.setEnabled(enable == null || enable);
            p.setTenantId(tenantId != null ? tenantId : 0L);
            p.setCreatedBy(createdBy);
            providerMapper.insert(p);
            created = true;
        } else {
            ModelProvider p = existing.get();
            p.setType(type);
            p.setBaseUrl(m.getBaseUrl().trim());
            p.setApiKey(blankToNull(apiKey)); // null → COALESCE 保留
            if (m.getDefaultModel() != null && !m.getDefaultModel().isBlank()) {
                p.setDefaultModel(m.getDefaultModel());
            }
            if (m.getTimeoutSeconds() != null) {
                p.setTimeoutSeconds(m.getTimeoutSeconds());
            }
            if (enable != null) {
                p.setEnabled(enable);
            }
            providerMapper.update(p);
            created = false;
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("name", name);
        out.put("created", created);
        out.put("installed", true);
        out.put("enabled", enable == null || enable);
        out.put("message", created ? "已安装并写入 Provider" : "已更新已安装 Provider");
        return out;
    }

    private Optional<MarketplaceManifest> loadRaw(String id) {
        return loadAll().stream().filter(m -> id.equalsIgnoreCase(m.getId())).findFirst();
    }

    private List<MarketplaceManifest> loadAll() {
        List<MarketplaceManifest> fromFs = loadFromFilesystem();
        if (!fromFs.isEmpty()) {
            return fromFs;
        }
        return loadFromClasspath();
    }

    private List<MarketplaceManifest> loadFromFilesystem() {
        List<MarketplaceManifest> out = new ArrayList<>();
        String marketplaceDir = props.getMarketplaceDir();
        if (marketplaceDir == null || marketplaceDir.isBlank()) {
            return out;
        }
        Path root = Path.of(marketplaceDir.trim()).resolve("providers");
        if (!Files.isDirectory(root)) {
            log.debug("marketplace dir missing: {}", root);
            return out;
        }
        try (DirectoryStream<Path> dirs = Files.newDirectoryStream(root, Files::isDirectory)) {
            for (Path dir : dirs) {
                Path manifest = dir.resolve("manifest.json");
                if (!Files.isRegularFile(manifest)) continue;
                try (InputStream in = Files.newInputStream(manifest)) {
                    MarketplaceManifest m = objectMapper.readValue(in, MarketplaceManifest.class);
                    if (m.getId() == null || m.getId().isBlank()) {
                        m.setId(dir.getFileName().toString());
                    }
                    out.add(m);
                } catch (Exception e) {
                    log.warn("skip marketplace {}: {}", manifest, e.getMessage());
                }
            }
        } catch (IOException e) {
            log.warn("scan marketplace fail: {}", e.getMessage());
        }
        return out;
    }

    private List<MarketplaceManifest> loadFromClasspath() {
        List<MarketplaceManifest> out = new ArrayList<>();
        try {
            PathMatchingResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();
            Resource[] resources = resolver.getResources("classpath*:marketplace/providers/*/manifest.json");
            for (Resource r : resources) {
                try (InputStream in = r.getInputStream()) {
                    MarketplaceManifest m = objectMapper.readValue(in, MarketplaceManifest.class);
                    if (m.getId() == null || m.getId().isBlank()) {
                        // .../providers/deepseek/manifest.json
                        String url = r.getURL().toString().replace('\\', '/');
                        int i = url.lastIndexOf("/providers/");
                        if (i >= 0) {
                            String rest = url.substring(i + "/providers/".length());
                            int slash = rest.indexOf('/');
                            if (slash > 0) m.setId(rest.substring(0, slash));
                        }
                    }
                    out.add(m);
                } catch (Exception e) {
                    log.warn("skip classpath marketplace {}: {}", r, e.getMessage());
                }
            }
        } catch (IOException e) {
            log.warn("classpath marketplace scan fail: {}", e.getMessage());
        }
        return out;
    }

    private static String normalizeType(String type) {
        if (type == null || type.isBlank()) return "openai";
        String t = type.trim().toLowerCase(Locale.ROOT);
        if (t.contains("openai") || "compat".equals(t)) return "openai";
        return t;
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s;
    }
}
