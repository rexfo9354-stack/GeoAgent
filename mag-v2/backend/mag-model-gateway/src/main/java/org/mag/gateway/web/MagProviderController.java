package org.mag.gateway.web;

import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.mag.common.core.R;
import org.mag.common.core.exception.ServiceException;
import org.mag.gateway.entity.ModelProvider;
import org.mag.gateway.mapper.ModelProviderMapper;
import org.mag.gateway.service.MagModelGatewayService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 模型 Provider 管理（/model/v1/providers/**，经 MagModelKeyFilter 鉴权）。
 * apiKey 出参脱敏（仅末4位）；更新时 apiKey 留空 = 保留原值。
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/model/v1/providers")
public class MagProviderController {

    private final ModelProviderMapper mapper;
    private final MagModelGatewayService service;

    /** 列表（apiKey 脱敏） */
    @GetMapping
    public R<List<Map<String, Object>>> list() {
        return R.ok(mapper.listAll().stream().map(MagProviderController::mask).toList());
    }

    /** 新建 */
    @PostMapping
    public R<Map<String, Object>> create(@RequestBody ProviderBody body) {
        if (body.getName() == null || body.getName().isBlank()) {
            throw new ServiceException("name 不能为空");
        }
        if (body.getBaseUrl() == null || body.getBaseUrl().isBlank()) {
            throw new ServiceException("baseUrl 不能为空");
        }
        String name = body.getName().trim();
        if (mapper.findByName(name).isPresent()) {
            throw new ServiceException("Provider 已存在: " + name);
        }
        ModelProvider p = new ModelProvider();
        p.setName(name);
        p.setType(body.getType() != null ? body.getType() : "openai");
        p.setBaseUrl(body.getBaseUrl().trim());
        p.setApiKey(body.getApiKey());
        p.setDefaultModel(body.getDefaultModel());
        p.setTimeoutSeconds(body.getTimeoutSeconds());
        p.setEnabled(true);
        p.setTenantId(body.getTenantId() != null ? body.getTenantId() : 0L);
        p.setCreatedBy(body.getCreatedBy());
        mapper.insert(p);
        return R.ok(Map.of("name", name));
    }

    /** 更新（apiKey 留空 = 保留原值） */
    @PutMapping("/{name}")
    public R<Void> update(@PathVariable String name, @RequestBody ProviderBody body) {
        ModelProvider existing = mapper.findByName(name)
            .orElseThrow(() -> new ServiceException("Provider 不存在: " + name));
        if (body.getBaseUrl() != null && !body.getBaseUrl().isBlank()) {
            existing.setBaseUrl(body.getBaseUrl().trim());
        }
        if (body.getType() != null) {
            existing.setType(body.getType());
        }
        if (body.getApiKey() != null && !body.getApiKey().isBlank()) {
            existing.setApiKey(body.getApiKey());
        } else {
            existing.setApiKey(null); // mapper COALESCE 保留原值
        }
        if (body.getDefaultModel() != null) {
            existing.setDefaultModel(body.getDefaultModel());
        }
        if (body.getTimeoutSeconds() != null) {
            existing.setTimeoutSeconds(body.getTimeoutSeconds());
        }
        if (body.getEnabled() != null) {
            existing.setEnabled(body.getEnabled());
        }
        mapper.update(existing);
        return R.ok();
    }

    /** 启用 / 禁用 */
    @PutMapping("/{name}/toggle")
    public R<Void> toggle(@PathVariable String name, @RequestBody ToggleBody body) {
        mapper.findByName(name)
            .orElseThrow(() -> new ServiceException("Provider 不存在: " + name));
        mapper.setEnabled(name, body.isEnabled());
        return R.ok();
    }

    /** 连通性测试：请求 {baseUrl}/models，返回 ok/latency/模型列表 */
    @PostMapping("/{name}/test")
    public R<Map<String, Object>> test(@PathVariable String name) {
        return R.ok(service.testProvider(name));
    }

    /** 拉取可用模型 ID 列表（供页面下拉选择默认模型） */
    @GetMapping("/{name}/models")
    public R<List<String>> models(@PathVariable String name) {
        return R.ok(service.listModels(name));
    }

    private static Map<String, Object> mask(ModelProvider p) {
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("id", p.getId());
        vo.put("name", p.getName());
        vo.put("type", p.getType());
        vo.put("baseUrl", p.getBaseUrl());
        String key = p.getApiKey();
        vo.put("apiKeyMasked", key == null || key.isBlank() ? ""
            : "****" + key.substring(Math.max(0, key.length() - 4)));
        vo.put("defaultModel", p.getDefaultModel());
        vo.put("timeoutSeconds", p.getTimeoutSeconds());
        vo.put("enabled", p.getEnabled());
        vo.put("tenantId", p.getTenantId());
        vo.put("createdAt", p.getCreatedAt());
        vo.put("updatedAt", p.getUpdatedAt());
        return vo;
    }

    @Data
    public static class ProviderBody {
        private String name;
        private String type;
        private String baseUrl;
        private String apiKey;
        private String defaultModel;
        private Integer timeoutSeconds;
        private Boolean enabled;
        private Long tenantId;
        private String createdBy;
    }

    @Data
    public static class ToggleBody {
        private boolean enabled;
    }
}
