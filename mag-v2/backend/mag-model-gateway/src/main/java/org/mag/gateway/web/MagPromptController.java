package org.mag.gateway.web;

import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.mag.common.core.R;
import org.mag.common.core.exception.ServiceException;
import org.mag.gateway.entity.PromptTemplate;
import org.mag.gateway.mapper.PromptTemplateMapper;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * Prompt 模板管理（/model/v1/prompts/**，经 MagModelKeyFilter 鉴权）。
 * 支持版本控制：更新内容自动升版本，旧版本保留。
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/model/v1/prompts")
public class MagPromptController {

    private final PromptTemplateMapper mapper;

    /** 按 code 取当前生效模板（agent-service 启动时拉取） */
    @GetMapping("/{code}")
    public R<PromptTemplate> get(@PathVariable String code) {
        return R.ok(mapper.findByCode(code).orElse(null));
    }

    /** 租户可见模板列表（含公共模板 tenant=0） */
    @GetMapping
    public R<List<PromptTemplate>> list(@RequestParam(defaultValue = "0") Long tenantId) {
        return R.ok(mapper.listAll(tenantId));
    }

    /** 新建模板 */
    @PostMapping
    public R<Map<String, Object>> create(@RequestBody PromptBody body) {
        if (body.getCode() == null || body.getCode().isBlank()) {
            throw new ServiceException("code 不能为空");
        }
        if (body.getContent() == null || body.getContent().isBlank()) {
            throw new ServiceException("content 不能为空");
        }
        PromptTemplate t = new PromptTemplate();
        t.setCode(body.getCode().trim());
        t.setName(body.getName() != null ? body.getName() : body.getCode());
        t.setContent(body.getContent());
        t.setVersion(1);
        t.setStatus("ACTIVE");
        t.setTenantId(body.getTenantId() != null ? body.getTenantId() : 0L);
        t.setCreatedBy(body.getCreatedBy());
        mapper.insert(t);
        mapper.insertVersion(t.getCode(), t.getName(), 1, t.getContent(),
            body.getNote() != null ? body.getNote() : "初始版本", t.getCreatedBy());
        return R.ok(Map.of("code", t.getCode(), "version", 1));
    }

    /** 更新内容（自动升版本，旧版本留档到 prompt_template_version） */
    @PutMapping("/{code}")
    public R<Map<String, Object>> update(@PathVariable String code, @RequestBody PromptBody body) {
        PromptTemplate existing = mapper.findByCode(code)
            .orElseThrow(() -> new ServiceException("模板不存在: " + code));
        if (body.getContent() == null || body.getContent().isBlank()) {
            throw new ServiceException("content 不能为空");
        }
        int newVersion = existing.getVersion() + 1;
        mapper.updateContent(existing.getId(), body.getContent(), newVersion);
        mapper.insertVersion(code, existing.getName(), newVersion, body.getContent(),
            body.getNote() != null ? body.getNote() : null, body.getCreatedBy());
        return R.ok(Map.of("code", code, "version", newVersion));
    }

    /** 版本历史列表 */
    @GetMapping("/{code}/versions")
    public R<List<Map<String, Object>>> versions(@PathVariable String code) {
        return R.ok(mapper.listVersions(code));
    }

    /** 取指定版本正文 */
    @GetMapping("/{code}/versions/{version}")
    public R<Map<String, Object>> version(@PathVariable String code, @PathVariable int version) {
        return R.ok(mapper.findVersion(code, version)
            .orElseThrow(() -> new ServiceException("版本不存在: " + code + " v" + version)));
    }

    /** 回滚到指定历史版本（当前版本号继续前进，历史不丢） */
    @PostMapping("/{code}/versions/{version}/restore")
    public R<Map<String, Object>> restore(@PathVariable String code, @PathVariable int version,
                                          @RequestBody(required = false) PromptBody body) {
        PromptTemplate existing = mapper.findByCode(code)
            .orElseThrow(() -> new ServiceException("模板不存在: " + code));
        Map<String, Object> target = mapper.findVersion(code, version)
            .orElseThrow(() -> new ServiceException("版本不存在: " + code + " v" + version));
        int newVersion = existing.getVersion() + 1;
        String content = String.valueOf(target.get("content"));
        mapper.restoreContent(existing.getId(), content, newVersion);
        mapper.insertVersion(code, existing.getName(), newVersion, content,
            "回滚自 v" + version, body != null ? body.getCreatedBy() : null);
        return R.ok(Map.of("code", code, "version", newVersion));
    }

    /** 禁用模板 */
    @PutMapping("/{code}/disable")
    public R<Void> disable(@PathVariable String code) {
        PromptTemplate existing = mapper.findByCode(code)
            .orElseThrow(() -> new ServiceException("模板不存在: " + code));
        mapper.disable(existing.getId());
        return R.ok();
    }

    @Data
    public static class PromptBody {
        private String code;
        private String name;
        private String content;
        /** 版本备注（保存/回滚留档用） */
        private String note;
        private Long tenantId;
        private String createdBy;
    }
}
