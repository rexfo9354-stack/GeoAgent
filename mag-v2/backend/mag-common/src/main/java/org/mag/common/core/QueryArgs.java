package org.mag.common.core;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 内部查询请求体里的字段读取。缺字段返回 null / 空列表，不抛转换异常。
 */
public final class QueryArgs {

    private QueryArgs() {
    }

    public static int limit(Map<String, Object> body, int fallback) {
        Long n = lng(body, "limit");
        if (n == null) {
            return fallback;
        }
        return n.intValue();
    }

    public static Long lng(Map<String, Object> body, String key) {
        Object v = body == null ? null : body.get(key);
        if (v instanceof Number number) {
            return number.longValue();
        }
        if (v instanceof String text && !text.isBlank()) {
            try {
                return Long.parseLong(text.trim());
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    public static String str(Map<String, Object> body, String key) {
        Object v = body == null ? null : body.get(key);
        return v == null ? null : String.valueOf(v);
    }

    public static LocalDateTime time(Map<String, Object> body, String key) {
        String text = str(body, key);
        if (text == null || text.isBlank() || "null".equals(text)) {
            return null;
        }
        return LocalDateTime.parse(text);
    }

    public static List<String> strings(Map<String, Object> body, String key) {
        Object v = body == null ? null : body.get(key);
        if (!(v instanceof Collection<?> raw)) {
            return List.of();
        }
        List<String> out = new ArrayList<>();
        for (Object item : raw) {
            if (item != null) {
                out.add(String.valueOf(item));
            }
        }
        return out;
    }

    public static List<Long> longs(Map<String, Object> body, String key) {
        Object v = body == null ? null : body.get(key);
        if (!(v instanceof Collection<?> raw)) {
            return List.of();
        }
        List<Long> out = new ArrayList<>();
        for (Object item : raw) {
            if (item instanceof Number number) {
                out.add(number.longValue());
            }
        }
        return out;
    }
}
