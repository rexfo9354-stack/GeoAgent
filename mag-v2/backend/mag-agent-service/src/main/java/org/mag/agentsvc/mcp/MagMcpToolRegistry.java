package org.mag.agentsvc.mcp;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.mcp.McpToolProvider;
import dev.langchain4j.mcp.client.DefaultMcpClient;
import dev.langchain4j.mcp.client.McpClient;
import dev.langchain4j.mcp.client.transport.McpTransport;
import dev.langchain4j.mcp.client.transport.http.StreamableHttpMcpTransport;
import dev.langchain4j.service.tool.ToolExecutionResult;
import dev.langchain4j.service.tool.ToolProvider;
import dev.langchain4j.model.chat.request.json.JsonArraySchema;
import dev.langchain4j.model.chat.request.json.JsonBooleanSchema;
import dev.langchain4j.model.chat.request.json.JsonIntegerSchema;
import dev.langchain4j.model.chat.request.json.JsonNumberSchema;
import dev.langchain4j.model.chat.request.json.JsonObjectSchema;
import dev.langchain4j.model.chat.request.json.JsonSchemaElement;
import dev.langchain4j.model.chat.request.json.JsonStringSchema;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.mag.agentsvc.security.MagPromptGuard;
import org.mag.agentsvc.security.MagUntrustedToolProvider;
import org.mag.common.core.exception.ServiceException;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * MCP Client 注册表：启动时为每个 enabled 的 server 建 Streamable HTTP 连接，
 * 把外部 MCP 工具以 ToolProvider 形式暴露给 AiServices。
 *
 * <p>配置来源两条：静态 YAML（{@code mag.agent.mcp.servers[]}，作为兜底默认）与
 * 运行时登记（mag-server 的 mag_mcp_server 表经 /agent/v1/mcp/servers 下发）。
 * 同名时运行时配置覆盖静态配置。</p>
 *
 * 失败策略：单台连不上只 warn（并记到诊断状态），绝不阻断 Agent 启动——
 * 老部署没有 MCP 容器时仍要能跑内置工具。
 */
@Slf4j
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "mag.agent.mcp", name = "enabled", havingValue = "true")
public class MagMcpToolRegistry {

    private final MagMcpProps props;
    private final ObjectMapper objectMapper;
    /** 工具描述洗白用（tool poisoning）；不可用时退化为仅加边界标记 */
    private final ObjectProvider<MagPromptGuard> promptGuard;
    /** 包装计数（Prometheus：确认隔离层真的在跑）；不可用时仅少一个指标 */
    private final ObjectProvider<MeterRegistry> meterRegistry;
    /** 环内 MCP 工具调用预算 */
    private final ObjectProvider<org.mag.agentsvc.service.MagAgentBudgetService> budgetProvider;

    /** server 名 → 生效配置（静态 + 运行时） */
    private final Map<String, ServerSpec> specs = new ConcurrentHashMap<>();
    /** server 名 → 连接状态（保持登记顺序，便于诊断页展示） */
    private final Map<String, ServerState> states = Collections.synchronizedMap(new LinkedHashMap<>());
    /** 运行时（DB）登记的 server 名：sync 时据此清理已删除条目 */
    private final Set<String> dynamicNames = ConcurrentHashMap.newKeySet();
    /** server 名 → 该 server 的工具白名单（空集 = 不限） */
    private final Map<String, Set<String>> serverToolWhitelist = new HashMap<>();
    /** 白名单内容 → provider，避免每次装配重复构建 */
    private final Map<List<String>, ToolProvider> providers = new ConcurrentHashMap<>();

    @PostConstruct
    void init() {
        for (MagMcpProps.Server cfg : props.getServers()) {
            String name = trim(cfg.getName());
            if (name.isEmpty()) {
                log.warn("mcp server ignored: name 为空");
                continue;
            }
            upsert(spec(name, cfg.getUrl(), cfg.isEnabled(), "none", null, null, cfg.getToolNames()), false);
        }
        log.info("mcp registry ready: servers={} clients={} tools={}", stateCount(), clientCount(), toolCount());
    }

    // ---------- 运行时登记 ----------

    /** 登记 / 覆盖一台 server（mag-server 持久化配置下发） */
    public Map<String, Object> register(String name, String url, boolean enabled,
                                        String authType, String headerName, String secret,
                                        List<String> toolNames) {
        String n = requireName(name);
        ServerSpec s = spec(n, url, enabled, authType, headerName, secret, toolNames);
        if (s.url().isEmpty() && s.enabled()) {
            throw new ServiceException("MCP server url 不能为空: " + n);
        }
        if (s.enabled() && !s.url().isEmpty()) {
            assertUrlAllowed(s.url());
        }
        upsert(s, true);
        providers.clear();
        return statusOf(n);
    }

    /** 删除一台运行时登记的 server（静态 YAML 条目也可被删除，重启后会回来） */
    public synchronized void unregister(String name) {
        String n = requireName(name);
        dynamicNames.remove(n);
        removeState(n);
        specs.remove(n);
        serverToolWhitelist.remove(n);
        providers.clear();
    }

    /**
     * 全量同步运行时登记列表：先 upsert 传入项，再删除已不在列表中的动态条目。
     * mag-server 启动时与手工「同步」按钮均走这里。
     */
    public synchronized List<Map<String, Object>> syncDynamic(List<ServerSpec> incoming) {
        Set<String> keep = new HashSet<>();
        for (ServerSpec s : incoming) {
            if (s == null || s.name().isEmpty()) {
                continue;
            }
            if (s.enabled() && s.url() != null && !s.url().isBlank()) {
                assertUrlAllowed(s.url());
            }
            keep.add(s.name());
            upsert(s, true);
        }
        for (String name : new ArrayList<>(dynamicNames)) {
            if (!keep.contains(name)) {
                dynamicNames.remove(name);
                removeState(name);
                specs.remove(name);
                serverToolWhitelist.remove(name);
                // 若 YAML 仍声明同名 server，恢复静态兜底（避免 DB 删除后 YAML 条目永久消失）
                for (MagMcpProps.Server cfg : props.getServers()) {
                    if (name.equals(trim(cfg.getName()))) {
                        upsert(spec(name, cfg.getUrl(), cfg.isEnabled(), "none", null, null, cfg.getToolNames()), false);
                        break;
                    }
                }
            }
        }
        providers.clear();
        return describeServers();
    }

    /** 强制重连一台 server，返回最新状态（管理页「刷新」） */
    public Map<String, Object> refresh(String name) {
        String n = requireName(name);
        ServerSpec s = specs.get(n);
        if (s == null) {
            throw new ServiceException("未知的 MCP server: " + n);
        }
        synchronized (this) {
            removeState(n);
            if (!s.enabled()) {
                states.put(n, new ServerState(n, s.url(), false, null, List.of(), null));
            } else if (s.url().isEmpty()) {
                states.put(n, new ServerState(n, s.url(), true, null, List.of(), "url 未配置"));
            } else {
                connect(s);
            }
        }
        providers.clear();
        return statusOf(n);
    }

    /** 由 agent 侧 body 构造（controller 复用） */
    public ServerSpec spec(String name, String url, boolean enabled, String authType,
                           String headerName, String secret, List<String> toolNames) {
        String n = trim(name);
        String u = trim(url);
        String type = trim(authType).toLowerCase();
        if (type.isEmpty() || "none".equals(type)) {
            type = "none";
        }
        if (!"none".equals(type) && !"bearer".equals(type) && !"header".equals(type)) {
            throw new ServiceException("不支持的 authType: " + authType + "（可选 none/bearer/header）");
        }
        String h = trim(headerName);
        String sec = trim(secret);
        if ("bearer".equals(type) && h.isEmpty()) {
            h = "Authorization";
        }
        if ("header".equals(type) && h.isEmpty()) {
            throw new ServiceException("authType=header 时 headerName 不能为空");
        }
        List<String> tools = normalize(toolNames);
        return new ServerSpec(n, u, enabled, type, "none".equals(type) ? null : h,
            "none".equals(type) ? null : sec, tools);
    }

    /** 单台 server 状态视图（管理页 / 诊断接口） */
    public Map<String, Object> statusOf(String name) {
        ServerState state = states.get(name);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", name);
        if (state == null) {
            m.put("ok", false);
            m.put("toolCount", 0);
            m.put("error", "未登记");
            return m;
        }
        m.put("url", state.url());
        m.put("enabled", state.enabled());
        m.put("source", dynamicNames.contains(name) ? "db" : "yaml");
        if (!state.enabled()) {
            m.put("ok", false);
            m.put("toolCount", 0);
            m.put("error", "未启用");
            return m;
        }
        if (state.client() == null) {
            m.put("ok", false);
            m.put("toolCount", 0);
            m.put("error", state.error());
            return m;
        }
        try {
            int count = state.client().listTools().size();
            m.put("ok", true);
            m.put("toolCount", count);
            m.put("error", null);
        } catch (Exception e) {
            m.put("ok", false);
            m.put("toolCount", state.tools().size());
            m.put("error", error(e));
        }
        return m;
    }

    // ---------- 连接管理 ----------

    private synchronized void upsert(ServerSpec spec, boolean dynamic) {
        String name = spec.name();
        ServerSpec old = specs.put(name, spec);
        serverToolWhitelist.put(name, whitelistOf(spec));
        if (dynamic) {
            dynamicNames.add(name);
        }
        ServerState existing = states.get(name);
        if (old != null && existing != null && old.signature().equals(spec.signature())) {
            // 连接参数没变：保留现有连接（失败态由 refresh 显式重连，避免同步时反复握手）
            return;
        }
        removeState(name);
        if (!spec.enabled()) {
            states.put(name, new ServerState(name, spec.url(), false, null, List.of(), null));
            return;
        }
        if (spec.url().isEmpty()) {
            log.warn("mcp server {} 未配置 url，跳过", name);
            states.put(name, new ServerState(name, spec.url(), true, null, List.of(), "url 未配置"));
            return;
        }
        connect(spec);
    }

    private void connect(ServerSpec spec) {
        McpTransport transport = null;
        McpClient client = null;
        String name = spec.name();
        try {
            assertUrlAllowed(spec.url());
            StreamableHttpMcpTransport.Builder builder = StreamableHttpMcpTransport.builder()
                .url(spec.url())
                .timeout(Duration.ofMillis(props.getReadTimeoutMs()))
                .logRequests(false)
                .logResponses(false);
            Map<String, String> headers = spec.headers();
            if (!headers.isEmpty()) {
                builder.customHeaders(headers);
            }
            transport = builder.build();
            client = DefaultMcpClient.builder()
                .transport(transport)
                .key(name)
                .clientName("mag-agent-service")
                .initializationTimeout(Duration.ofMillis(props.getConnectTimeoutMs()))
                .toolExecutionTimeout(Duration.ofMillis(props.getReadTimeoutMs()))
                .build();
            List<ToolSpecification> tools = client.listTools();
            states.put(name, new ServerState(name, spec.url(), true, client, List.copyOf(tools), null));
            log.info("mcp server connected: name={} url={} tools={}", name, spec.url(), tools.size());
        } catch (Exception e) {
            String err = error(e);
            log.warn("mcp server connect fail, agent 继续启动但不挂该 server: name={} url={} err={}",
                name, spec.url(), err);
            if (client != null) {
                closeQuietly(client);
            } else if (transport != null) {
                closeQuietly(transport);
            }
            states.put(name, new ServerState(name, spec.url(), true, null, List.of(), err));
        }
    }

    private synchronized void removeState(String name) {
        ServerState old = states.remove(name);
        if (old != null && old.client() != null) {
            closeQuietly(old.client());
        }
    }

    // ---------- 查询 ----------

    public List<McpClient> clients() {
        List<McpClient> out = new ArrayList<>();
        for (ServerState state : snapshot()) {
            if (state.client() != null) {
                out.add(state.client());
            }
        }
        return out;
    }

    /** 全量外部工具清单（server/name/description/inputSchema/ok）；单台列举失败只标 ok=false */
    public List<Map<String, Object>> describeTools() {
        List<Map<String, Object>> out = new ArrayList<>();
        for (ServerState state : snapshot()) {
            if (!state.enabled()) {
                continue;
            }
            if (state.client() == null) {
                out.add(toolEntry(state.name(), null, null, null, false, state.error()));
                continue;
            }
            try {
                for (ToolSpecification spec : state.client().listTools()) {
                    out.add(toolEntry(state.name(), spec.name(), spec.description(),
                        inputSchema(spec), true, null));
                }
            } catch (Exception e) {
                out.add(toolEntry(state.name(), null, null, null, false, error(e)));
            }
        }
        return out;
    }

    /** 取工具 inputSchema（JSON Schema 对象），供前端按参数生成表单 */
    private JsonNode inputSchema(ToolSpecification spec) {
        try {
            return objectMapper.readTree(spec.toJson()).path("parameters");
        } catch (Exception e) {
            log.debug("mcp tool inputSchema parse fail: {} {}", spec.name(), e.getMessage());
            return null;
        }
    }

    /** 各 server 连接状态（含未被启用的配置项），供诊断接口展示 */
    public List<Map<String, Object>> describeServers() {
        List<Map<String, Object>> out = new ArrayList<>();
        for (ServerState state : snapshot()) {
            out.add(statusOf(state.name()));
        }
        return out;
    }

    /**
     * 按 server 名直接调用一次外部 MCP 工具（工作流 tool 节点 / 平台调试口用）。
     * 复用已建立的连接与 server 侧工具白名单；调用失败抛 {@link ServiceException}。
     *
     * <p>注意：本方法返回的是<b>原始文本</b>，不加 &lt;untrusted_data&gt; 边界——
     * 调试口要给人看、工作流下游多为结构化解析，加标记会破坏消费方。
     * 若该结果要作为模型输入（例如拼进工作流 LLM 节点提示），调用方必须自行用
     * {@code MagUntrusted.wrap(...)} 包裹，否则等同绕过间接注入防护。
     * Agent 对话链路走 {@code providerFor(...)}，已自动包装。</p>
     */
    public ExecutionResult execute(String serverName, String toolName, Map<String, Object> arguments) {
        String server = trim(serverName);
        String tool = trim(toolName);
        if (server.isEmpty() || tool.isEmpty()) {
            throw new ServiceException("MCP 调用缺少 server 或 tool");
        }
        ServerState state = states.get(server);
        if (state == null) {
            throw new ServiceException("未知的 MCP server: " + server);
        }
        if (!state.enabled()) {
            throw new ServiceException("MCP server 未启用: " + server);
        }
        if (state.client() == null) {
            throw new ServiceException("MCP server 未连接: " + server
                + (state.error() == null ? "" : "（" + state.error() + "）"));
        }
        if (!allowsOnServer(server, tool)) {
            throw new ServiceException("工具不在该 server 白名单: " + server + "/" + tool);
        }
        String jsonArgs;
        try {
            Map<String, Object> args = coerce(state.tools(), tool, arguments);
            jsonArgs = args.isEmpty() ? "{}" : objectMapper.writeValueAsString(args);
        } catch (Exception e) {
            throw new ServiceException("MCP 调用参数序列化失败: " + error(e));
        }
        long start = System.currentTimeMillis();
        try {
            ToolExecutionResult r = state.client().executeTool(
                ToolExecutionRequest.builder().name(tool).arguments(jsonArgs).build());
            long ms = System.currentTimeMillis() - start;
            MagMcpCallAudit.record(server, tool, !r.isError(), ms, r.isError() ? "mcp-isError" : null);
            return new ExecutionResult(server, tool, r.resultText(), r.result(), r.isError(), ms);
        } catch (Exception e) {
            long ms = System.currentTimeMillis() - start;
            MagMcpCallAudit.record(server, tool, false, ms, error(e));
            throw new ServiceException("MCP 工具调用失败: " + server + "/" + tool + " " + error(e));
        }
    }

    /**
     * MCP URL SSRF 门禁：仅允许 http/https，禁止 userInfo，主机必须命中 allowed-hosts。
     * 白名单为空 = fail-closed（与工作流 HTTP 节点一致）。
     */
    void assertUrlAllowed(String url) {
        List<String> allow = allowList();
        if (allow.isEmpty()) {
            throw new ServiceException("MCP URL 被拒绝：mag.agent.mcp.allowed-hosts 未配置（fail-closed）");
        }
        final URI uri;
        try {
            uri = URI.create(url);
        } catch (Exception e) {
            throw new ServiceException("MCP URL 非法: " + url);
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!"http".equals(scheme) && !"https".equals(scheme)) {
            throw new ServiceException("MCP URL 仅允许 http/https: " + url);
        }
        if (uri.getUserInfo() != null) {
            throw new ServiceException("MCP URL 不允许携带用户信息");
        }
        if (uri.getHost() == null || uri.getHost().isBlank()) {
            throw new ServiceException("MCP URL 缺少主机: " + url);
        }
        String host = uri.getHost().toLowerCase(Locale.ROOT);
        boolean matched = allow.stream().anyMatch(a -> host.equals(a) || host.endsWith("." + a));
        if (!matched) {
            throw new ServiceException("MCP 目标主机不在白名单: " + host
                + "（允许: " + String.join(",", allow) + "）");
        }
    }

    private List<String> allowList() {
        String raw = props.getAllowedHosts();
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        return Arrays.stream(raw.split("[,\\s]+"))
            .map(s -> s.trim().toLowerCase(Locale.ROOT))
            .filter(s -> !s.isEmpty())
            .toList();
    }

    /** 单次工具调用结果：text=文本回显，raw=结构化结果（可能为 null），error=MCP 侧 isError */
    public record ExecutionResult(String server, String tool, String text, Object raw,
                                  boolean error, long elapsedMs) {
    }

    /**
     * 按工具 inputSchema 归一参数类型：工作流里变量渲染出来都是字符串，
     * 而 MCP 侧常声明 integer / number / boolean / object / array，直接传字符串会被拒。
     */
    private Map<String, Object> coerce(List<ToolSpecification> tools, String toolName,
                                       Map<String, Object> arguments) {
        if (arguments == null || arguments.isEmpty()) {
            return Map.of();
        }
        JsonObjectSchema schema = null;
        for (ToolSpecification spec : tools) {
            if (spec.name().equals(toolName)) {
                schema = spec.parameters();
                break;
            }
        }
        Map<String, Object> out = new LinkedHashMap<>(arguments);
        if (schema == null || schema.properties() == null) {
            return out;
        }
        for (Map.Entry<String, JsonSchemaElement> e : schema.properties().entrySet()) {
            Object value = out.get(e.getKey());
            if (value != null) {
                out.put(e.getKey(), coerceValue(e.getValue(), value));
            }
        }
        return out;
    }

    private Object coerceValue(JsonSchemaElement element, Object value) {
        if (!(value instanceof String s)) {
            return element instanceof JsonStringSchema ? String.valueOf(value) : value;
        }
        String text = s.trim();
        if (text.isEmpty()) {
            return s;
        }
        try {
            if (element instanceof JsonIntegerSchema) {
                return Long.parseLong(text);
            }
            if (element instanceof JsonNumberSchema) {
                return Double.parseDouble(text);
            }
            if (element instanceof JsonBooleanSchema) {
                return Boolean.parseBoolean(text);
            }
            if (element instanceof JsonObjectSchema || element instanceof JsonArraySchema) {
                return objectMapper.readValue(text, Object.class);
            }
        } catch (Exception e) {
            log.debug("mcp arg coerce skip: value={} err={}", text, e.getMessage());
        }
        return s;
    }

    /** 白名单为空 = 挂全部外部工具；结果按白名单内容缓存复用 */
    public ToolProvider providerFor(List<String> toolWhiteList) {
        List<String> names = normalize(toolWhiteList);
        return providers.computeIfAbsent(names, this::buildProvider);
    }

    private ToolProvider buildProvider(List<String> names) {
        var builder = McpToolProvider.builder()
            .mcpClients(clients())
            .failIfOneServerFails(props.isFailIfOneServerFails())
            // 单台 server 自带白名单仍生效，避免「挂全部」时越过 server 侧限制
            .filter((client, spec) -> allowsOnServer(client.key(), spec.name()));
        if (!names.isEmpty()) {
            builder.filterToolNames(names);
        }
        ToolProvider provider = builder.build();
        if (!props.isUntrustedWrap()) {
            log.warn("mcp 工具返回值未做不可信数据包装（mag.agent.mcp.untrusted-wrap=false），存在间接注入风险");
            return provider;
        }
        // 外部返回值包 <untrusted_data>：MCP 结果会原样进模型上下文，这是间接注入最直接的通道
        log.info("mcp tool provider wrapped as untrusted: servers={} tools={}", stateCount(), toolCount());
        return new MagUntrustedToolProvider(provider, promptGuard.getIfAvailable(),
            meterRegistry.getIfAvailable(), budgetProvider.getIfAvailable());
    }

    public boolean hasTools() {
        return toolCount() > 0;
    }

    public int toolCount() {
        int n = 0;
        for (ServerState state : snapshot()) {
            n += state.tools().size();
        }
        return n;
    }

    public int stateCount() {
        return states.size();
    }

    private int clientCount() {
        return clients().size();
    }

    private List<ServerState> snapshot() {
        synchronized (states) {
            return new ArrayList<>(states.values());
        }
    }

    @PreDestroy
    void shutdown() {
        for (ServerState state : snapshot()) {
            if (state.client() != null) {
                closeQuietly(state.client());
            }
        }
        states.clear();
        specs.clear();
        providers.clear();
    }

    private boolean allowsOnServer(String serverName, String toolName) {
        Set<String> allowed = serverToolWhitelist.get(serverName);
        return allowed == null || allowed.isEmpty() || allowed.contains(toolName);
    }

    private static Set<String> whitelistOf(ServerSpec spec) {
        List<String> names = spec.toolNames();
        return names == null || names.isEmpty() ? Set.of() : Set.copyOf(names);
    }

    private static String requireName(String name) {
        String n = trim(name);
        if (n.isEmpty()) {
            throw new ServiceException("MCP server name 不能为空");
        }
        return n;
    }

    private static List<String> normalize(List<String> toolWhiteList) {
        if (toolWhiteList == null || toolWhiteList.isEmpty()) {
            return List.of();
        }
        LinkedHashSet<String> set = new LinkedHashSet<>();
        for (String t : toolWhiteList) {
            if (t != null && !t.isBlank()) {
                set.add(t.trim());
            }
        }
        return List.copyOf(set);
    }

    private static String trim(String s) {
        return s == null ? "" : s.trim();
    }

    private static Map<String, Object> toolEntry(String server, String name, String description,
                                                 JsonNode inputSchema, boolean ok, String error) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("server", server);
        m.put("name", name);
        m.put("description", description);
        m.put("inputSchema", inputSchema);
        m.put("ok", ok);
        if (error != null) {
            m.put("error", error);
        }
        return m;
    }

    private static String error(Exception e) {
        String msg = e.getMessage();
        return msg == null || msg.isBlank() ? e.getClass().getSimpleName() : msg;
    }

    private static void closeQuietly(McpClient client) {
        try {
            client.close();
        } catch (Exception e) {
            log.debug("mcp client close fail: {}", e.getMessage());
        }
    }

    private static void closeQuietly(McpTransport transport) {
        try {
            transport.close();
        } catch (Exception e) {
            log.debug("mcp transport close fail: {}", e.getMessage());
        }
    }

    private record ServerState(String name, String url, boolean enabled,
                               McpClient client, List<ToolSpecification> tools, String error) {
    }

    /** 单台 server 生效配置；signature 用于判断连接参数是否变化 */
    public record ServerSpec(String name, String url, boolean enabled, String authType,
                             String headerName, String secret, List<String> toolNames) {

        Map<String, String> headers() {
            Map<String, String> h = new LinkedHashMap<>();
            if (authType == null || "none".equals(authType) || secret == null || secret.isEmpty()) {
                return h;
            }
            if ("bearer".equals(authType)) {
                if ("authorization".equalsIgnoreCase(headerName)) {
                    h.put("Authorization", "Bearer " + secret);
                } else {
                    h.put(headerName, "Bearer " + secret);
                }
                return h;
            }
            h.put(headerName, secret);
            return h;
        }

        String signature() {
            return url + "|" + enabled + "|" + authType + "|" + headerName + "|" + secret
                + "|" + String.join(",", toolNames);
        }
    }
}
