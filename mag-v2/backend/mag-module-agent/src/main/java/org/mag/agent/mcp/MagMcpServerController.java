package org.mag.agent.mcp;

import lombok.RequiredArgsConstructor;
import org.mag.common.core.R;
import org.springframework.web.bind.annotation.DeleteMapping;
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
 * MCP Server 登记管理（平台侧持久化，下发给 mag-agent-service 动态注册）。
 * 列表同时包含 DB 条目（可编辑）与 agent-service 静态 YAML 条目（只读）。
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/mag/mcp")
public class MagMcpServerController {

    private final MagMcpServerService service;

    @GetMapping("/servers")
    public R<List<Map<String, Object>>> list() {
        return R.ok(service.list());
    }

    @PostMapping("/servers")
    public R<Map<String, Object>> create(@RequestBody(required = false) Map<String, Object> body) {
        return R.ok(service.create(body == null ? Map.of() : body));
    }

    @PutMapping("/servers/{id}")
    public R<Map<String, Object>> update(@PathVariable Long id,
                                         @RequestBody(required = false) Map<String, Object> body) {
        return R.ok(service.update(id, body == null ? Map.of() : body));
    }

    @DeleteMapping("/servers/{id}")
    public R<Map<String, Object>> delete(@PathVariable Long id) {
        service.delete(id);
        return R.ok(Map.of("id", id, "deleted", true));
    }

    @PutMapping("/servers/{id}/enabled")
    public R<Map<String, Object>> setEnabled(@PathVariable Long id, @RequestParam boolean enabled) {
        return R.ok(service.setEnabled(id, enabled));
    }

    /** 强制重连并刷新状态/工具数 */
    @PostMapping("/servers/{id}/refresh")
    public R<Map<String, Object>> refresh(@PathVariable Long id) {
        return R.ok(service.refresh(id));
    }

    /** 全量下发当前登记表到 agent-service（启动后手工兜底） */
    @PostMapping("/sync")
    public R<List<Map<String, Object>>> sync() {
        return R.ok(service.syncAll());
    }
}
