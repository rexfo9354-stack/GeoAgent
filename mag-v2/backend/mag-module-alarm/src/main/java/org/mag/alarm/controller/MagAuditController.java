package org.mag.alarm.controller;

import lombok.RequiredArgsConstructor;
import org.mag.alarm.service.MagAuditLogService;
import org.mag.common.core.PageResult;
import org.mag.common.core.R;
import org.mag.domain.entity.MagAuditLog;
import org.mag.domain.page.PageQuery;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 操作审计（哈希链，只允许查询与追加；移植 ruoyi-mag MagController auditList/auditAdd，
 * 契约不变：/mag/audit/{list,POST}）。
 *
 * @author mag-v2
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/mag/audit")
@ConditionalOnProperty(prefix = "mag.alarm", name = "api-enabled", havingValue = "true", matchIfMissing = true)
public class MagAuditController {

    private final MagAuditLogService auditLogService;

    @GetMapping("/list")
    public R<PageResult<MagAuditLog>> list(MagAuditLog query, PageQuery pageQuery) {
        return R.ok(auditLogService.list(query, pageQuery));
    }

    @PostMapping
    public R<MagAuditLog> add(@RequestBody MagAuditLog bo) {
        return R.ok(auditLogService.append(bo));
    }
}
