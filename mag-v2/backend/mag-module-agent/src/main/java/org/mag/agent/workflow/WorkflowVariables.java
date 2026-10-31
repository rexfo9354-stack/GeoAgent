package org.mag.agent.workflow;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.mag.common.core.exception.ServiceException;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 工作流变量表（阶段6 生产级）：支持 Dify 风格的节点输出命名空间。
 *
 * <p>取值优先级：{@code nodeId.varName} → 该节点输出；{@code varName} → 全局别名
 * （start 输入变量 + 节点 outputVar 声明的别名）。模板两种写法均支持：
 * {@code {{#nodeId.var#}}} 与 {@code {{nodeId.var}}}；旧的 {@code {{var}}} 继续可用。</p>
 *
 * <p>变量缺失不再静默保留原样，而是抛出 {@link ServiceException} 并列出可用变量，
 * 避免生产环境出现“模板没渲染但没人发现”的问题。</p>
 */
public class WorkflowVariables {

    private static final Pattern TOKEN =
        Pattern.compile("\\{\\{\\s*#?\\s*([A-Za-z0-9_.\\-]+)\\s*#?\\s*\\}\\}");

    private final Map<String, Object> global = new ConcurrentHashMap<>();
    private final Map<String, Map<String, Object>> nodes = new ConcurrentHashMap<>();
    private final ObjectMapper objectMapper;
    /** 父级作用域（顶层为 null）：读取可穿透，写入只落本级，实现子图隔离 */
    private final WorkflowVariables parent;

    public WorkflowVariables(ObjectMapper objectMapper) {
        this(objectMapper, null);
    }

    private WorkflowVariables(ObjectMapper objectMapper, WorkflowVariables parent) {
        this.objectMapper = objectMapper;
        this.parent = parent;
    }

    /**
     * 派生一个子作用域：读取父级全局变量与节点输出，写入只落在子作用域内。
     * 容器节点（迭代/循环）每轮次派生子作用域，既能看到父流程变量，又不会污染父级。
     */
    public WorkflowVariables fork() {
        return new WorkflowVariables(objectMapper, this);
    }

    /** 写入本级局部变量（子作用域内即为该轮次私有） */
    public void putLocal(String name, Object value) {
        putAlias(name, value);
    }

    /** 本级与父级全部可见的全局别名（不含节点命名空间），校验器用它判断局部变量是否已声明 */
    public java.util.Set<String> globalKeys() {
        java.util.Set<String> keys = new java.util.LinkedHashSet<>();
        if (parent != null) {
            keys.addAll(parent.globalKeys());
        }
        keys.addAll(global.keySet());
        return keys;
    }

    /** 写入运行输入（start 节点消费） */
    public void putInputs(Map<String, Object> inputs) {
        if (inputs == null) {
            return;
        }
        inputs.forEach(this::putAlias);
    }

    /** 写入全局别名（输入变量 / 节点 outputVar） */
    public void putAlias(String name, Object value) {
        if (name == null || name.isBlank()) {
            return;
        }
        if (value == null) {
            global.remove(name);
        } else {
            global.put(name, value);
        }
    }

    /** 写入节点输出命名空间 */
    public void putNode(String nodeId, Map<String, Object> outputs) {
        if (nodeId == null || nodeId.isBlank()) {
            return;
        }
        nodes.put(nodeId, outputs == null ? Map.of() : new LinkedHashMap<>(outputs));
    }

    public Map<String, Object> nodeOutputs(String nodeId) {
        Map<String, Object> own = nodes.get(nodeId);
        if (own != null) {
            return own;
        }
        return parent == null ? Map.of() : parent.nodeOutputs(nodeId);
    }

    /** 全局别名快照（start 无 schema 时原样下发运行输入）；子作用域会叠加父级可见变量 */
    public Map<String, Object> globalSnapshot() {
        Map<String, Object> snapshot = parent == null ? new LinkedHashMap<>() : parent.globalSnapshot();
        snapshot.putAll(global);
        return snapshot;
    }

    /** 解析变量路径，找不到返回 null（用于条件判断 / 聚合） */
    public Object resolve(String path) {
        if (path == null || path.isBlank()) {
            return null;
        }
        String p = stripBraces(path.trim());
        int dot = p.indexOf('.');
        if (dot > 0) {
            String head = p.substring(0, dot);
            Map<String, Object> nodeOut = nodes.get(head);
            if (nodeOut != null) {
                return walk(nodeOut, p.substring(dot + 1));
            }
            // 本级没有该节点输出：先穿透父级（子图引用父流程节点输出）
            if (parent != null) {
                Object fromParent = parent.resolve(p);
                if (fromParent != null) {
                    return fromParent;
                }
            }
            // 首段不是节点 id：按「全局变量 + 属性路径」解析（如迭代的 item.title）
            Object base = global.get(head);
            if (base == null && parent != null) {
                base = parent.resolve(head);
            }
            return base == null ? null : walk(base, p.substring(dot + 1));
        }
        Object own = global.get(p);
        if (own != null) {
            return own;
        }
        return parent == null ? null : parent.resolve(p);
    }

    /** 按点号分段取值：任一层缺失或不是对象即返回 null */
    private static Object walk(Object base, String propertyPath) {
        Object cur = base;
        for (String seg : propertyPath.split("\\.")) {
            if (!(cur instanceof Map<?, ?> map)) {
                return null;
            }
            cur = map.get(seg);
            if (cur == null) {
                return null;
            }
        }
        return cur;
    }

    /** 解析变量路径，缺失即报错（用于渲染模板） */
    public Object require(String path) {
        Object v = resolve(path);
        if (v == null) {
            throw new ServiceException("变量未定义: " + path + "（可用变量: " + available() + "）");
        }
        return v;
    }

    /** 模板渲染：{{#nodeId.var#}} / {{nodeId.var}} / {{var}} */
    public String render(String template) {
        if (template == null || template.isEmpty() || template.indexOf("{{") < 0) {
            return template == null ? "" : template;
        }
        Matcher m = TOKEN.matcher(template);
        StringBuilder sb = new StringBuilder();
        int last = 0;
        while (m.find()) {
            String path = m.group(1);
            Object value = require(path);
            sb.append(template, last, m.start());
            sb.append(stringify(value));
            last = m.end();
        }
        sb.append(template.substring(last));
        return sb.toString();
    }

    /** 模板是否包含变量占位符 */
    public static boolean hasToken(String template) {
        return template != null && TOKEN.matcher(template).find();
    }

    /** 提取模板里的变量路径（工作流校验用） */
    public static java.util.List<String> tokens(String template) {
        if (template == null || template.isBlank()) {
            return java.util.List.of();
        }
        java.util.List<String> list = new java.util.ArrayList<>();
        Matcher m = TOKEN.matcher(template);
        while (m.find()) {
            list.add(m.group(1));
        }
        return list;
    }

    /** 当前可用变量（排序后拼接，便于报错提示） */
    public String available() {
        Map<String, String> all = new TreeMap<>();
        collectAvailable(all);
        if (all.isEmpty()) {
            return "（无）";
        }
        return String.join(", ", all.keySet());
    }

    private void collectAvailable(Map<String, String> all) {
        if (parent != null) {
            parent.collectAvailable(all);
        }
        global.forEach((k, v) -> all.put(k, "全局"));
        nodes.forEach((nodeId, outs) -> outs.keySet().forEach(k -> all.put(nodeId + "." + k, nodeId)));
    }

    public String stringify(Object value) {
        if (value == null) {
            return "";
        }
        if (value instanceof String s) {
            return s;
        }
        if (value instanceof Number || value instanceof Boolean) {
            return String.valueOf(value);
        }
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            return String.valueOf(value);
        }
    }

    private static String stripBraces(String s) {
        String r = s.trim();
        if (r.startsWith("{{") && r.endsWith("}}")) {
            r = r.substring(2, r.length() - 2).trim();
        }
        if (r.startsWith("#") && r.endsWith("#")) {
            r = r.substring(1, r.length() - 1).trim();
        }
        return r;
    }
}
