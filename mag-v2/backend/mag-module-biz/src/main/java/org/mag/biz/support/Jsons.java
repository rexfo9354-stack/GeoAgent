package org.mag.biz.support;

import com.fasterxml.jackson.databind.JsonNode;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.Map;

/** 领域服务 JSON 上的字段读取。缺字段返回 null。 */
public final class Jsons {

    private Jsons() {
    }

    public static Map<String, Object> args(Object... kv) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) {
            out.put(String.valueOf(kv[i]), kv[i + 1]);
        }
        return out;
    }

    public static String text(JsonNode node, String field) {
        JsonNode value = node == null ? null : node.get(field);
        return value == null || value.isNull() ? null : value.asText();
    }

    public static Long lng(JsonNode node, String field) {
        JsonNode value = node == null ? null : node.get(field);
        return value != null && value.isNumber() ? value.asLong() : null;
    }

    public static Integer integer(JsonNode node, String field) {
        JsonNode value = node == null ? null : node.get(field);
        return value != null && value.isNumber() ? value.asInt() : null;
    }

    public static Double dbl(JsonNode node, String field) {
        JsonNode value = node == null ? null : node.get(field);
        return value != null && value.isNumber() ? value.asDouble() : null;
    }

    public static LocalDateTime time(JsonNode node, String field) {
        return time(text(node, field));
    }

    public static LocalDateTime time(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        return time(node.isTextual() ? node.asText() : null);
    }

    /**
     * 领域服务的时间字段。
     *
     * <p>mag-infra 的 Jackson 契约把 LocalDateTime 序列化成 {@code yyyy-MM-dd HH:mm:ss}（不是 ISO），
     * 只按 {@code LocalDateTime.parse} 解析会全部落到 null —— 首页「数据时效」因此永远显示无数据。
     * 这里按「本系统响应格式优先、ISO 兜底」依次尝试。</p>
     */
    private static final DateTimeFormatter[] TIME_PATTERNS = {
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"),
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS"),
        DateTimeFormatter.ISO_LOCAL_DATE_TIME,
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
    };

    private static LocalDateTime time(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        String value = text.trim();
        for (DateTimeFormatter pattern : TIME_PATTERNS) {
            try {
                return LocalDateTime.parse(value, pattern);
            } catch (DateTimeParseException ignored) {
                // 尝试下一格式
            }
        }
        return null;
    }
}
