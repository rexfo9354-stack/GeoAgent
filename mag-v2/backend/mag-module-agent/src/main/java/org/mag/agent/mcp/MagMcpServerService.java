package org.mag.agent.mcp;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.mag.agent.entity.MagMcpServer;
import org.mag.agent.mapper.MagMcpServerMapper;
import org.mag.common.core.exception.ServiceException;
import org.mag.security.MagOperatorContext;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * MCP Server 登记服务：mag_mcp_server 持久化 + 下发 agent-service 动态注册。
 *
 * <p>agent-service 的静态 YAML 仍作为兜底默认（source=yaml，只读）；本表登记的条目
 * source=db，可增删改，并通过 /agent/v1/mcp/servers 立即生效。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MagMcpServerService {

    private static final Pattern NAME = Pattern.compile("^[A-Za-z0-9._-]{1,64}$");

    private final MagMcpServerMapper mapper;
    private final MagMcpAgentClient agentClient;

    /** 管理页列表：DB 条目（可编辑）+ agent 侧仅有的静态 YAML 条目（只读） */
    public List<Map<String, Object>> list() {
        List<MagMcpServer> rows = mapper.selectList(
            Wrappers.<MagMcpServer>lambdaQuery().orderByAsc(MagMcpServer::getId));
        List<Map<String, Object>> registry = registryList();
        Map<String, Map<String, Object>> byName = new LinkedHashMap<>();
        for (Map<String, Object> s : registry) {
            Object name = s.get("name");
            if (name != null) {
                byName.put(String.valueOf(name), s);
            }
        }
        List<Map<String, Object>> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (MagMcpServer row : rows) {
            seen.add(row.getName());
            out.add(vo(row, byName.get(row.getName())));
        }
        for (Map<String, Object> s : registry) {
            Object name = s.get("name");
            if (name == null) {
                // MCP 未启用时的提示项
                out.add(s);
            } else if (!seen.contains(String.valueOf(name))) {
                out.add(voFromRegistry(s));
            }
        }
        return out;
    }

    public Map<String, Object> create(Map<String, Object> body) {
        String name = requireName(text(body, "name"));
        String url = requireUrl(text(body, "url"));
        if (existsByName(name, null)) {
            throw new ServiceException("已存在同名 MCP server: " + name);
        }
        MagMcpServer e = new MagMcpServer();
        e.setName(name);
        e.setUrl(url);
        e.setEnabled(bool(body, "enabled", true));
        applyAuth(e, body);
        e.setDescription(blankToNull(text(body, "description")));
        e.setStatus("UNKNOWN");
        e.setToolCount(0);
        e.setCreatedBy(MagOperatorContext.current());
        mapper.insert(e);
        return vo(e, syncOne(e));
    }

    public Map<String, Object> update(Long id, Map<String, Object> body) {
        MagMcpServer e = require(id);
        String oldName = e.getName();
        String name = body != null && body.containsKey("name") ? requireName(text(body, "name")) : oldName;
        String url = body != null && body.containsKey("url") ? requireUrl(text(body, "url")) : e.getUrl();
        if (!name.equals(oldName) && existsByName(name, id)) {
            throw new ServiceException("已存在同名 MCP server: " + name);
        }
        e.setName(name);
        e.setUrl(url);
        if (body != null && body.containsKey("enabled")) {
            e.setEnabled(bool(body, "enabled", true));
        }
        applyAuth(e, body);
        if (body != null && body.containsKey("description")) {
            e.setDescription(blankToNull(text(body, "description")));
        }
        mapper.updateById(e);
        if (!name.equals(oldName)) {
            try {
                agentClient.deleteServer(oldName);
            } catch (Exception ex) {
                log.warn("mcp server 重命名清理旧注册失败: {} {}", oldName, ex.getMessage());
            }
        }
        return vo(e, syncOne(e));
    }

    public void delete(Long id) {
        MagMcpServer e = require(id);
        mapper.deleteById(id);
        try {
            agentClient.deleteServer(e.getName());
        } catch (Exception ex) {
            log.warn("mcp server 删除后清理 agent 注册失败: {} {}", e.getName(), ex.getMessage());
        }
    }

    public Map<String, Object> setEnabled(Long id, boolean enabled) {
        MagMcpServer e = require(id);
        e.setEnabled(enabled);
        mapper.updateById(e);
        return vo(e, syncOne(e));
    }

    public Map<String, Object> refresh(Long id) {
        MagMcpServer e = require(id);
        Map<String, Object> status;
        try {
            status = agentClient.refreshServer(e.getName());
            persistStatus(e, status);
        } catch (Exception ex) {
            status = failure(ex);
            persistStatus(e, status);
        }
        return vo(e, status);
    }

    /** 全量下发当前表内配置（启动/手工同步）；顺带刷新各 server 状态 */
    public List<Map<String, Object>> syncAll() {
        List<MagMcpServer> rows = mapper.selectList(
            Wrappers.<MagMcpServer>lambdaQuery().orderByAsc(MagMcpServer::getId));
        List<Map<String, Object>> payload = new ArrayList<>();
        for (MagMcpServer e : rows) {
            payload.add(payload(e));
        }
        try {
            List<Map<String, Object>> statuses = agentClient.syncServers(payload);
            Map<String, Map<String, Object>> byName = new LinkedHashMap<>();
            for (Map<String, Object> s : statuses) {
                if (s.get("name") != null) {
                    byName.put(String.valueOf(s.get("name")), s);
                }
            }
            for (MagMcpServer e : rows) {
                persistStatus(e, byName.get(e.getName()));
            }
        } catch (Exception ex) {
            log.warn("mcp server 全量同步失败: {}", ex.getMessage());
            for (MagMcpServer e : rows) {
                persistStatus(e, failure(ex));
            }
            throw new ServiceException("MCP server 同步失败: " + ex.getMessage());
        }
        return list();
    }

    // ---------- 内部 ----------

    /** 单台下发并记录状态；agent 不可用时只落错误，不阻断保存 */
    private Map<String, Object> syncOne(MagMcpServer e) {
        Map<String, Object> status;
        try {
            status = agentClient.upsertServer(payload(e));
            persistStatus(e, status);
        } catch (Exception ex) {
            status = failure(ex);
            persistStatus(e, status);
        }
        return status;
    }

    private List<Map<String, Object>> registryList() {
        try {
            return agentClient.servers();
        } catch (Exception ex) {
            log.warn("读取 agent MCP server 状态失败: {}", ex.getMessage());
            return List.of();
        }
    }

    private void persistStatus(MagMcpServer e, Map<String, Object> status) {
        if (status == null) {
            status = failure(new IllegalStateException("agent 未返回状态"));
        }
        boolean ok = Boolean.TRUE.equals(status.get("ok"));
        e.setStatus(ok ? "UP" : "DOWN");
        Object count = status.get("toolCount");
        if (count instanceof Number n) {
            e.setToolCount(n.intValue());
        }
        Object err = status.get("error");
        e.setLastError(err == null ? null : String.valueOf(err));
        e.setLastSyncAt(LocalDateTime.now());
        mapper.updateById(e);
    }

    private Map<String, Object> vo(MagMcpServer e, Map<String, Object> status) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", e.getId());
        m.put("name", e.getName());
        m.put("url", e.getUrl());
        m.put("enabled", Boolean.TRUE.equals(e.getEnabled()));
        m.put("authType", e.getAuthType());
        m.put("headerName", e.getHeaderName());
        m.put("description", e.getDescription());
        m.put("hasSecret", e.getSecret() != null && !e.getSecret().isEmpty());
        m.put("source", "db");
        m.put("status", e.getStatus());
        m.put("lastSyncAt", e.getLastSyncAt());
        boolean ok = Boolean.TRUE.equals(status == null ? null : status.get("ok"));
        m.put("ok", ok);
        Object count = status == null ? null : status.get("toolCount");
        m.put("toolCount", count instanceof Number n ? n.intValue() : e.getToolCount());
        Object err = status == null ? null : status.get("error");
        m.put("error", err == null ? e.getLastError() : String.valueOf(err));
        return m;
    }

    private Map<String, Object> voFromRegistry(Map<String, Object> status) {
        Map<String, Object> m = new LinkedHashMap<>(status);
        m.put("source", "yaml");
        m.put("editable", false);
        return m;
    }

    private Map<String, Object> payload(MagMcpServer e) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", e.getName());
        m.put("url", e.getUrl());
        m.put("enabled", Boolean.TRUE.equals(e.getEnabled()));
        m.put("authType", e.getAuthType());
        m.put("headerName", e.getHeaderName());
        m.put("secret", e.getSecret());
        return m;
    }

    private void applyAuth(MagMcpServer e, Map<String, Object> body) {
        String type = body == null ? null : text(body, "authType");
        if (type == null) {
            if (e.getAuthType() == null) {
                e.setAuthType("none");
            }
        } else {
            String t = type.trim().toLowerCase();
            if (!"none".equals(t) && !"bearer".equals(t) && !"header".equals(t)) {
                throw new ServiceException("不支持的 authType: " + type + "（可选 none/bearer/header）");
            }
            e.setAuthType(t);
        }
        String headerName = body == null ? null : text(body, "headerName");
        if (headerName != null) {
            e.setHeaderName(blankToNull(headerName));
        }
        String secret = body == null ? null : text(body, "secret");
        if (secret != null && !secret.isBlank()) {
            e.setSecret(secret.trim());
        }
        if ("none".equals(e.getAuthType())) {
            e.setSecret(null);
            e.setHeaderName(null);
        } else if ("bearer".equals(e.getAuthType()) && (e.getHeaderName() == null || e.getHeaderName().isEmpty())) {
            e.setHeaderName("Authorization");
        } else if ("header".equals(e.getAuthType())
            && (e.getHeaderName() == null || e.getHeaderName().isEmpty())) {
            throw new ServiceException("authType=header 时 headerName 不能为空");
        }
    }

    private MagMcpServer require(Long id) {
        MagMcpServer e = id == null ? null : mapper.selectById(id);
        if (e == null) {
            throw new ServiceException("MCP server 不存在: " + id);
        }
        return e;
    }

    private boolean existsByName(String name, Long excludeId) {
        Long count = mapper.selectCount(Wrappers.<MagMcpServer>lambdaQuery()
            .eq(MagMcpServer::getName, name)
            .ne(excludeId != null, MagMcpServer::getId, excludeId));
        return count != null && count > 0;
    }

    private static String requireName(String name) {
        String n = name == null ? "" : name.trim();
        if (!NAME.matcher(n).matches()) {
            throw new ServiceException("MCP server name 只能包含字母/数字/._-，长度 1-64");
        }
        return n;
    }

    private static String requireUrl(String url) {
        String u = url == null ? "" : url.trim();
        if (!u.startsWith("http://") && !u.startsWith("https://")) {
            throw new ServiceException("MCP server url 必须是 http(s) 地址");
        }
        return u;
    }

    private static Map<String, Object> failure(Exception e) {
        String msg = e.getMessage();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("ok", false);
        m.put("toolCount", 0);
        m.put("error", msg == null || msg.isBlank() ? e.getClass().getSimpleName() : msg);
        return m;
    }

    private static String text(Map<String, Object> body, String key) {
        if (body == null) {
            return null;
        }
        Object v = body.get(key);
        return v == null ? null : String.valueOf(v);
    }

    private static boolean bool(Map<String, Object> body, String key, boolean def) {
        if (body == null || body.get(key) == null) {
            return def;
        }
        Object v = body.get(key);
        return v instanceof Boolean b ? b : Boolean.parseBoolean(String.valueOf(v));
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
