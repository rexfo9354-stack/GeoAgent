package org.mag.agentsvc.marketplace;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.mag.common.core.exception.ServiceException;
import org.mag.agentsvc.mcp.MagMcpToolRegistry;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * 扫描 marketplace/tools 下各插件 manifest.json，安装写入 Redis（agent 无 MySQL）。
 * 对齐 model-gateway MarketplaceCatalogService 的 catalog-install 范式。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ToolMarketplaceCatalogService {

    private static final String REDIS_KEY = "mag:agent:tool-market:bindings";

    private final ObjectMapper objectMapper;
    private final StringRedisTemplate redis;
    private final ObjectProvider<MagMcpToolRegistry> mcpRegistry;

    @Value("${mag.agent.marketplace-dir:}")
    private String marketplaceDir;

    @Value("${mag.agent.geomag.base-url:}")
    private String defaultGeomagBaseUrl;

    private final RestTemplate healthRest = healthRestTemplate();

    public List<ToolMarketplaceManifest> listCatalog() {
        List<ToolMarketplaceManifest> items = loadAll();
        Map<String, Map<String, Object>> bindings = loadBindings();
        for (ToolMarketplaceManifest m : items) {
            if (isBuiltin(m)) {
                m.setInstalled(true);
                m.setEnabled(true);
                m.setHealthy(null);
                continue;
            }
            String key = m.getId() == null ? "" : m.getId().toLowerCase(Locale.ROOT);
            Map<String, Object> b = bindings.get(key);
            boolean installed = b != null;
            m.setInstalled(installed);
            boolean enabled = installed && !Boolean.FALSE.equals(b.get("enabled"));
            // compose 已配 geomag 时，视为可运行（即使尚未点安装）
            if (!installed && "ppigrf-reference".equalsIgnoreCase(m.getId())
                && defaultGeomagBaseUrl != null && !defaultGeomagBaseUrl.isBlank()) {
                m.setInstalled(true);
                enabled = true;
                m.setStatus(m.getStatus() == null ? "ready" : m.getStatus());
            }
            m.setEnabled(enabled);
            // 只探测本仓算法容器。外部 NOAA 在真正调用时再报错，避免列表被公网超时拖住
            boolean probe = installed && "algo-http".equalsIgnoreCase(m.getType());
            m.setHealthy(probe ? probeHealth(m, resolveBaseUrl(m, b)) : null);
        }
        items.sort(Comparator
            .comparing((ToolMarketplaceManifest m) -> m.getSort() == null ? 100 : m.getSort())
            .thenComparing(m -> m.getId() == null ? "" : m.getId()));
        return items;
    }

    public ToolMarketplaceManifest get(String id) {
        if (id == null || id.isBlank()) {
            throw new ServiceException("id 不能为空");
        }
        return listCatalog().stream()
            .filter(m -> id.equalsIgnoreCase(m.getId()))
            .findFirst()
            .orElseThrow(() -> new ServiceException("工具市场条目不存在: " + id));
    }

    /**
     * 安装：upsert Redis 绑定；返回 tool 白名单建议。
     * apiKey 写入绑定（可选）；enable 默认 true。
     */
    public Map<String, Object> install(String id, String apiKey, Boolean enable, String createdBy, String baseUrlOverride) {
        ToolMarketplaceManifest m = loadRaw(id)
            .orElseThrow(() -> new ServiceException("工具市场条目不存在: " + id));
        if (isBuiltin(m)) {
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("id", m.getId());
            out.put("created", false);
            out.put("installed", true);
            out.put("enabled", true);
            out.put("toolNames", toolNamesOf(m));
            out.put("message", "本仓业务 MCP 已由 compose 接入，不通过市场安装。请在应用管理的 MCP 白名单勾选");
            return out;
        }
        String type = m.getType() == null ? "algo-http" : m.getType().trim();
        boolean catalogOnly = isCatalogOnly(m);
        Map<String, Map<String, Object>> bindings = loadBindings();
        String key = m.getId().trim().toLowerCase(Locale.ROOT);
        Map<String, Object> existing = bindings.get(key);
        boolean created = existing == null;
        Map<String, Object> row = existing != null ? new LinkedHashMap<>(existing) : new LinkedHashMap<>();
        row.put("id", m.getId().trim());
        String manifestUrl = m.getBaseUrl() == null ? "" : m.getBaseUrl().trim();
        String installUrl;
        if (baseUrlOverride != null && !baseUrlOverride.isBlank()) {
            installUrl = baseUrlOverride.trim();
        } else if ("ppigrf-reference".equalsIgnoreCase(m.getId())) {
            // 安装时优先 mag.agent.geomag.base-url（host.docker.internal），避免写死 compose 服务名不可达
            installUrl = resolveBaseUrl(m, existing);
        } else {
            installUrl = manifestUrl;
        }
        if (installUrl == null) {
            installUrl = "";
        }
        if (("algo-http".equalsIgnoreCase(type) || "http-api".equalsIgnoreCase(type)) && installUrl.isBlank()) {
            throw new ServiceException("manifest 缺少 baseUrl: " + id);
        }
        row.put("baseUrl", installUrl);
        row.put("type", m.getType() == null ? "algo-http" : m.getType());
        row.put("healthPath", m.getHealthPath() == null ? "/health" : m.getHealthPath());
        row.put("timeoutSeconds", m.getTimeoutSeconds() == null ? 30 : m.getTimeoutSeconds());
        if (apiKey != null && !apiKey.isBlank()) {
            row.put("apiKey", apiKey.trim());
        } else if (!row.containsKey("apiKey")) {
            row.put("apiKey", null);
        }
        boolean turnOn = !catalogOnly && (enable == null || enable);
        row.put("enabled", turnOn);
        row.put("catalogOnly", catalogOnly);
        row.put("updatedAt", Instant.now().toString());
        if (created) {
            row.put("createdAt", Instant.now().toString());
            row.put("createdBy", createdBy);
        }
        List<String> toolNames = toolNamesOf(m);
        row.put("toolNames", toolNames);
        bindings.put(key, row);
        saveBindings(bindings);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", m.getId());
        out.put("created", created);
        out.put("installed", true);
        out.put("enabled", turnOn);
        out.put("baseUrl", row.get("baseUrl"));
        out.put("toolNames", toolNames);
        out.put("appToolsExample", "mcp".equalsIgnoreCase(type)
            ? toolNames.stream().map(n -> "mcp:" + n).toList()
            : toolNames);
        if ("algo-http".equalsIgnoreCase(type)) {
            out.put("healthy", probeHealth(m, installUrl));
        }
        if ("mcp".equalsIgnoreCase(type)) {
            registerMcp(m, installUrl, turnOn, toolNames, out);
        }
        String message = installMessage(m, type, catalogOnly, created, installUrl);
        if (out.get("mcpError") != null) {
            message = message + " " + out.get("mcpError");
        }
        out.put("message", message);
        return out;
    }

    private void registerMcp(ToolMarketplaceManifest m, String url, boolean enabled,
                             List<String> toolNames, Map<String, Object> out) {
        if (url == null || url.isBlank() || !url.startsWith("http")) {
            out.put("mcpRegistered", false);
            out.put("mcpError", "未提供 HTTP MCP 端点。官方 Almanac 是 stdio（uvx almanac-compute），当前 Agent 不会拉起进程");
            return;
        }
        MagMcpToolRegistry registry = mcpRegistry.getIfAvailable();
        if (registry == null) {
            out.put("mcpRegistered", false);
            out.put("mcpError", "MCP 未启用（mag.agent.mcp.enabled=false），绑定已写入，端点未登记");
            return;
        }
        try {
            registry.register(m.getId(), url, enabled, "none", null, null, toolNames);
            out.put("mcpRegistered", true);
        } catch (Exception e) {
            log.warn("marketplace mcp register fail {}: {}", m.getId(), e.getMessage());
            out.put("mcpRegistered", false);
            out.put("mcpError", e.getMessage());
        }
    }

    private static String installMessage(ToolMarketplaceManifest m, String type, boolean catalogOnly,
                                         boolean created, String installUrl) {
        if (catalogOnly) {
            return "已登记目录（不挂 @Tool）。" + (m.getDescription() == null ? "" : m.getName() + " 仍需自封运行时");
        }
        if ("mcp".equalsIgnoreCase(type)) {
            if (installUrl == null || installUrl.isBlank() || !installUrl.startsWith("http")) {
                return "已记录 MCP 插件。请填写 HTTP 端点并确认主机在 MAG_AGENT_MCP_ALLOWED_HOSTS 内，再在应用管理勾选 mcp:工具名";
            }
            return created ? "已安装 MCP 插件并尝试登记端点" : "已更新 MCP 插件绑定";
        }
        return created
            ? "已安装工具插件（Redis 绑定）；请在应用管理勾选工具名"
            : "已更新工具插件绑定";
    }

    private static boolean isBuiltin(ToolMarketplaceManifest m) {
        return m.getType() != null && "builtin-mcp".equalsIgnoreCase(m.getType().trim());
    }

    private static boolean isCatalogOnly(ToolMarketplaceManifest m) {
        if (m.getType() != null && "library".equalsIgnoreCase(m.getType().trim())) {
            return true;
        }
        return m.getStatus() != null && "catalog".equalsIgnoreCase(m.getStatus().trim());
    }

    private static List<String> toolNamesOf(ToolMarketplaceManifest m) {
        List<String> toolNames = new ArrayList<>();
        if (m.getTools() == null) {
            return toolNames;
        }
        for (ToolMarketplaceManifest.ToolSpec t : m.getTools()) {
            if (t.getName() != null && !t.getName().isBlank()) {
                toolNames.add(t.getName().trim());
            }
        }
        return toolNames;
    }

    /** 供 MagPpigrfClient：优先 Redis 启用中的 ppigrf-reference */
    public Optional<Map<String, Object>> findEnabledBinding(String id) {
        if (id == null || id.isBlank()) {
            return Optional.empty();
        }
        Map<String, Object> b = loadBindings().get(id.toLowerCase(Locale.ROOT));
        if (b == null || Boolean.FALSE.equals(b.get("enabled"))) {
            return Optional.empty();
        }
        return Optional.of(b);
    }

    private String resolveBaseUrl(ToolMarketplaceManifest m, Map<String, Object> b) {
        if (b != null && b.get("baseUrl") != null && !String.valueOf(b.get("baseUrl")).isBlank()) {
            return String.valueOf(b.get("baseUrl")).trim();
        }
        if ("ppigrf-reference".equalsIgnoreCase(m.getId())
            && defaultGeomagBaseUrl != null && !defaultGeomagBaseUrl.isBlank()) {
            return defaultGeomagBaseUrl.trim();
        }
        return m.getBaseUrl();
    }

    private Boolean probeHealth(ToolMarketplaceManifest m, String baseUrl) {
        if (baseUrl == null || baseUrl.isBlank()) {
            return null;
        }
        String path = m.getHealthPath() == null || m.getHealthPath().isBlank() ? "/health" : m.getHealthPath().trim();
        if (!path.startsWith("/")) {
            path = "/" + path;
        }
        String url = trimSlash(baseUrl) + path;
        try {
            ResponseEntity<String> resp = healthRest.getForEntity(url, String.class);
            return resp.getStatusCode().is2xxSuccessful();
        } catch (Exception e) {
            log.debug("tool health fail {}: {}", url, e.getMessage());
            return false;
        }
    }

    private Optional<ToolMarketplaceManifest> loadRaw(String id) {
        return loadAll().stream().filter(m -> id.equalsIgnoreCase(m.getId())).findFirst();
    }

    private List<ToolMarketplaceManifest> loadAll() {
        List<ToolMarketplaceManifest> fromFs = loadFromFilesystem();
        if (!fromFs.isEmpty()) {
            return fromFs;
        }
        return loadFromClasspath();
    }

    private List<ToolMarketplaceManifest> loadFromFilesystem() {
        List<ToolMarketplaceManifest> out = new ArrayList<>();
        if (marketplaceDir == null || marketplaceDir.isBlank()) {
            return out;
        }
        Path root = Path.of(marketplaceDir.trim()).resolve("tools");
        if (!Files.isDirectory(root)) {
            log.debug("tool marketplace dir missing: {}", root);
            return out;
        }
        try (DirectoryStream<Path> dirs = Files.newDirectoryStream(root, Files::isDirectory)) {
            for (Path dir : dirs) {
                Path manifest = dir.resolve("manifest.json");
                if (!Files.isRegularFile(manifest)) continue;
                try (InputStream in = Files.newInputStream(manifest)) {
                    ToolMarketplaceManifest m = objectMapper.readValue(in, ToolMarketplaceManifest.class);
                    if (m.getId() == null || m.getId().isBlank()) {
                        m.setId(dir.getFileName().toString());
                    }
                    out.add(m);
                } catch (Exception e) {
                    log.warn("skip tool marketplace {}: {}", manifest, e.getMessage());
                }
            }
        } catch (IOException e) {
            log.warn("scan tool marketplace fail: {}", e.getMessage());
        }
        return out;
    }

    private List<ToolMarketplaceManifest> loadFromClasspath() {
        List<ToolMarketplaceManifest> out = new ArrayList<>();
        try {
            PathMatchingResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();
            Resource[] resources = resolver.getResources("classpath*:marketplace/tools/*/manifest.json");
            for (Resource r : resources) {
                try (InputStream in = r.getInputStream()) {
                    ToolMarketplaceManifest m = objectMapper.readValue(in, ToolMarketplaceManifest.class);
                    if (m.getId() == null || m.getId().isBlank()) {
                        String url = r.getURL().toString().replace('\\', '/');
                        int i = url.lastIndexOf("/tools/");
                        if (i >= 0) {
                            String rest = url.substring(i + "/tools/".length());
                            int slash = rest.indexOf('/');
                            if (slash > 0) m.setId(rest.substring(0, slash));
                        }
                    }
                    out.add(m);
                } catch (Exception e) {
                    log.warn("skip classpath tool marketplace {}: {}", r, e.getMessage());
                }
            }
        } catch (IOException e) {
            log.warn("classpath tool marketplace scan fail: {}", e.getMessage());
        }
        return out;
    }

    private Map<String, Map<String, Object>> loadBindings() {
        try {
            String raw = redis.opsForValue().get(REDIS_KEY);
            if (raw == null || raw.isBlank()) {
                return new LinkedHashMap<>();
            }
            return objectMapper.readValue(raw, new TypeReference<>() {});
        } catch (Exception e) {
            log.warn("load tool bindings fail: {}", e.getMessage());
            return new LinkedHashMap<>();
        }
    }

    private void saveBindings(Map<String, Map<String, Object>> bindings) {
        try {
            redis.opsForValue().set(REDIS_KEY, objectMapper.writeValueAsString(bindings));
        } catch (Exception e) {
            throw new ServiceException("写入工具绑定失败: " + e.getMessage());
        }
    }

    private static String trimSlash(String u) {
        return u.endsWith("/") ? u.substring(0, u.length() - 1) : u;
    }

    private static RestTemplate healthRestTemplate() {
        SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
        f.setConnectTimeout(1500);
        f.setReadTimeout(2000);
        return new RestTemplate(f);
    }
}
