package org.mag.gateway.web;

import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.mag.common.core.R;
import org.mag.common.core.exception.ServiceException;
import org.mag.gateway.entity.AgentApp;
import org.mag.gateway.entity.PromptTemplate;
import org.mag.gateway.mapper.AgentAppMapper;
import org.mag.gateway.mapper.ModelProviderMapper;
import org.mag.gateway.mapper.PromptTemplateMapper;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 应用发布管理（/model/v1/apps/**，经 MagModelKeyFilter 鉴权）。
 * 应用 = 命名配置：绑定 Prompt 模板 + 工具集 + 知识库开关 + 独立 API Key。
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/model/v1/apps")
public class MagAgentAppController {

    private final AgentAppMapper mapper;
    private final PromptTemplateMapper promptMapper;
    private final ModelProviderMapper providerMapper;
    private final SecureRandom random = new SecureRandom();

    /** 按 appKey 取应用配置（agent-service 调用） */
    @GetMapping("/{appKey}")
    public R<AgentApp> get(@PathVariable String appKey) {
        return R.ok(mapper.findByAppKey(appKey).orElse(null));
    }

    /** 按 apiKey 取应用（外部调用鉴权） */
    @GetMapping("/by-key/{apiKey}")
    public R<AgentApp> getByApiKey(@PathVariable String apiKey) {
        return R.ok(mapper.findByApiKey(apiKey).orElse(null));
    }

    /** 租户应用列表（apiKey 脱敏，完整密钥仅 create/rotate 一次性返回） */
    @GetMapping
    public R<List<Map<String, Object>>> list(@RequestParam(defaultValue = "0") Long tenantId) {
        return R.ok(mapper.listAll(tenantId).stream().map(MagAgentAppController::maskApp).toList());
    }

    /** 创建应用（自动生成 apiKey） */
    @PostMapping
    public R<Map<String, Object>> create(@RequestBody AppBody body) {
        if (body.getAppKey() == null || body.getAppKey().isBlank()) {
            throw new ServiceException("appKey 不能为空");
        }
        if (body.getName() == null || body.getName().isBlank()) {
            throw new ServiceException("name 不能为空");
        }
        String apiKey = "app-" + generateKey(32);

        AgentApp a = new AgentApp();
        a.setAppKey(body.getAppKey().trim());
        a.setName(body.getName().trim());
        a.setDescription(body.getDescription());
        a.setPromptCode(body.getPromptCode() != null ? body.getPromptCode() : "default");
        a.setTools(body.getTools() != null ? body.getTools() : "[]");
        a.setKnowledge(body.getKnowledge() != null ? body.getKnowledge() : false);
        a.setKnowledgeCollections(body.getKnowledgeCollections() != null ? body.getKnowledgeCollections() : "[\"default\"]");
        a.setChatProvider(body.getChatProvider());
        a.setChatModel(body.getChatModel());
        a.setKnowledgeMode(body.getKnowledgeMode());
        a.setRerankMode(body.getRerankMode());
        a.setApiKey(apiKey);
        a.setStatus("ACTIVE");
        a.setTenantId(body.getTenantId() != null ? body.getTenantId() : 0L);
        a.setCreatedBy(body.getCreatedBy());
        mapper.insert(a);

        return R.ok(Map.of("appKey", a.getAppKey(), "apiKey", apiKey));
    }

    /** 更新应用配置 */
    @PutMapping("/{appKey}")
    public R<Void> update(@PathVariable String appKey, @RequestBody AppBody body) {
        AgentApp existing = mapper.findByAppKey(appKey)
            .orElseThrow(() -> new ServiceException("应用不存在: " + appKey));
        if (body.getName() != null) {
            existing.setName(body.getName());
        }
        if (body.getDescription() != null) {
            existing.setDescription(body.getDescription());
        }
        if (body.getPromptCode() != null) {
            existing.setPromptCode(body.getPromptCode());
            // 换 Prompt 时清掉旧冻结版本，需重新冻结
            if (body.getPromptVersion() == null) {
                existing.setPromptVersion(null);
            }
        }
        if (body.getPromptVersion() != null) {
            existing.setPromptVersion(body.getPromptVersion());
        }
        if (body.getTools() != null) {
            existing.setTools(body.getTools());
        }
        if (body.getKnowledge() != null) {
            existing.setKnowledge(body.getKnowledge());
        }
        if (body.getKnowledgeCollections() != null) {
            existing.setKnowledgeCollections(body.getKnowledgeCollections());
        }
        if (body.getChatProvider() != null) {
            existing.setChatProvider(body.getChatProvider().isBlank() ? null : body.getChatProvider());
        }
        if (body.getChatModel() != null) {
            existing.setChatModel(body.getChatModel().isBlank() ? null : body.getChatModel());
        }
        if (body.getKnowledgeMode() != null) {
            existing.setKnowledgeMode(body.getKnowledgeMode().isBlank() ? null : body.getKnowledgeMode());
        }
        if (body.getRerankMode() != null) {
            existing.setRerankMode(body.getRerankMode().isBlank() ? null : body.getRerankMode());
        }
        if (body.getStatus() != null) {
            existing.setStatus(body.getStatus());
        }
        if (body.getQuotaPerHour() != null) {
            existing.setQuotaPerHour(body.getQuotaPerHour());
        }
        mapper.update(existing);
        return R.ok();
    }

    /** 禁用应用 */
    @PutMapping("/{appKey}/disable")
    public R<Void> disable(@PathVariable String appKey) {
        AgentApp existing = mapper.findByAppKey(appKey)
            .orElseThrow(() -> new ServiceException("应用不存在: " + appKey));
        mapper.disable(existing.getId());
        return R.ok();
    }

    /** 重新生成 apiKey（即时生效；旧 Key 立即失效） */
    @PostMapping("/{appKey}/rotate-key")
    public R<Map<String, Object>> rotateKey(@PathVariable String appKey) {
        AgentApp existing = mapper.findByAppKey(appKey)
            .orElseThrow(() -> new ServiceException("应用不存在: " + appKey));
        String newKey = "app-" + generateKey(32);
        int n = mapper.updateApiKey(existing.getId(), newKey);
        if (n <= 0) {
            throw new ServiceException("apiKey 轮换落库失败: " + appKey);
        }
        return R.ok(Map.of("appKey", appKey, "apiKey", newKey));
    }

    /**
     * Stage B：启用/调试预检 —— Prompt 可用、工具声明可读、至少有一个启用中的 Provider。
     */
    @GetMapping("/{appKey}/precheck")
    public R<Map<String, Object>> precheck(@PathVariable String appKey) {
        AgentApp app = mapper.findByAppKey(appKey)
            .orElseThrow(() -> new ServiceException("应用不存在或已禁用: " + appKey));
        List<Map<String, Object>> checks = new ArrayList<>();
        boolean promptOk = true;
        String promptDetail = "default";
        if (app.getPromptCode() != null && !"default".equals(app.getPromptCode())) {
            var tpl = promptMapper.findByCode(app.getPromptCode());
            promptOk = tpl.isPresent() && "ACTIVE".equalsIgnoreCase(tpl.get().getStatus());
            promptDetail = promptOk
                ? "v" + tpl.get().getVersion() + (app.getPromptVersion() != null ? "（冻结 v" + app.getPromptVersion() + "）" : "")
                : "模板缺失或已禁用";
        }
        checks.add(check("prompt", "Prompt 可用", promptOk, promptDetail));

        boolean providerOk = providerMapper.listAll().stream().anyMatch(p -> Boolean.TRUE.equals(p.getEnabled()));
        checks.add(check("gateway", "模型 Provider", providerOk, providerOk ? "至少 1 个启用" : "无启用 Provider"));

        checks.add(check("status", "应用状态", !"DISABLED".equalsIgnoreCase(app.getStatus()),
            app.getStatus() == null ? "—" : app.getStatus()));

        boolean ready = checks.stream().allMatch(c -> Boolean.TRUE.equals(c.get("pass")));
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("appKey", appKey);
        vo.put("ready", ready);
        vo.put("checks", checks);
        vo.put("promptCode", app.getPromptCode());
        vo.put("promptVersion", app.getPromptVersion());
        return R.ok(vo);
    }

    /**
     * Stage C：冻结当前 Prompt 版本到应用（发布门禁）。
     * body.version 可选；缺省取模板当前版本。
     */
    @PostMapping("/{appKey}/freeze-prompt")
    public R<Map<String, Object>> freezePrompt(@PathVariable String appKey,
                                               @RequestBody(required = false) Map<String, Object> body) {
        AgentApp existing = mapper.findByAppKey(appKey)
            .orElseThrow(() -> new ServiceException("应用不存在: " + appKey));
        String code = existing.getPromptCode();
        if (code == null || code.isBlank() || "default".equals(code)) {
            existing.setPromptVersion(null);
            mapper.update(existing);
            return R.ok(Map.of("appKey", appKey, "promptCode", "default", "promptVersion", 0));
        }
        PromptTemplate tpl = promptMapper.findByCode(code)
            .orElseThrow(() -> new ServiceException("Prompt 不存在: " + code));
        final int version;
        if (body != null && body.get("version") instanceof Number n) {
            int requested = n.intValue();
            promptMapper.findVersion(code, requested)
                .orElseThrow(() -> new ServiceException("Prompt 版本不存在: " + code + " v" + requested));
            version = requested;
        } else {
            version = tpl.getVersion();
        }
        existing.setPromptVersion(version);
        mapper.update(existing);
        return R.ok(Map.of("appKey", appKey, "promptCode", code, "promptVersion", version));
    }

    private static Map<String, Object> check(String key, String label, boolean pass, String detail) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("key", key);
        m.put("label", label);
        m.put("pass", pass);
        m.put("detail", detail);
        return m;
    }

    /** 列表脱敏：不回传明文 apiKey，仅末 4 位 */
    private static Map<String, Object> maskApp(AgentApp a) {
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("id", a.getId());
        vo.put("appKey", a.getAppKey());
        vo.put("name", a.getName());
        vo.put("description", a.getDescription());
        vo.put("promptCode", a.getPromptCode());
        vo.put("promptVersion", a.getPromptVersion());
        vo.put("tools", a.getTools());
        vo.put("knowledge", a.getKnowledge());
        vo.put("knowledgeCollections", a.getKnowledgeCollections());
        vo.put("chatProvider", a.getChatProvider());
        vo.put("chatModel", a.getChatModel());
        vo.put("knowledgeMode", a.getKnowledgeMode());
        vo.put("rerankMode", a.getRerankMode());
        vo.put("quotaPerHour", a.getQuotaPerHour());
        vo.put("status", a.getStatus());
        vo.put("tenantId", a.getTenantId());
        vo.put("createdBy", a.getCreatedBy());
        vo.put("createdAt", a.getCreatedAt());
        vo.put("updatedAt", a.getUpdatedAt());
        String key = a.getApiKey();
        vo.put("apiKeyMasked", key == null || key.isBlank() ? ""
            : (key.length() <= 4 ? "****" : "****" + key.substring(key.length() - 4)));
        return vo;
    }

    private String generateKey(int len) {
        byte[] bytes = new byte[len];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
            .substring(0, len);
    }

    @Data
    public static class AppBody {
        private String appKey;
        private String name;
        private String description;
        private String promptCode;
        private Integer promptVersion;
        private String tools;
        private Boolean knowledge;
        /** JSON 数组字符串，如 ["default","ops"] */
        private String knowledgeCollections;
        private String chatProvider;
        private String chatModel;
        private String knowledgeMode;
        private String rerankMode;
        private String status;
        private Integer quotaPerHour;
        private Long tenantId;
        private String createdBy;
    }
}
