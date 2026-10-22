package org.mag.framework.json.utils;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import cn.hutool.core.lang.Dict;
import org.mag.common.core.StringUtils;

import java.util.List;
import java.util.Map;

/**
 * JSON 工具（对应旧系统 JsonUtils；基于 Jackson ObjectMapper）。
 *
 * @author mag-v2
 */
public final class JsonUtils {

    private static final ObjectMapper MAPPER = new ObjectMapper()
        // 与旧系统一致：忽略请求体中未声明的属性（认证策略按全量 body 解析子集字段依赖此行为）
        .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)
        .findAndRegisterModules();

    private JsonUtils() {
    }

    public static String toJsonString(Object obj) {
        if (obj == null) {
            return null;
        }
        try {
            return MAPPER.writeValueAsString(obj);
        } catch (Exception e) {
            return null;
        }
    }

    public static <T> T parseObject(String json, Class<T> clazz) {
        if (StringUtils.isBlank(json)) {
            return null;
        }
        try {
            return MAPPER.readValue(json, clazz);
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * 解析 byte[] 形式的 JSON（UTF-8，对应旧系统 JsonUtils.parseObject(byte[], Class)，
     * 用于流程定义等从数据库 BLOB 读取的内容）。
     */
    public static <T> T parseObject(byte[] json, Class<T> clazz) {
        if (json == null) {
            return null;
        }
        try {
            return MAPPER.readValue(json, clazz);
        } catch (Exception e) {
            return null;
        }
    }

    public static <T> T parseObject(String json, TypeReference<T> type) {
        if (StringUtils.isBlank(json)) {
            return null;
        }
        try {
            return MAPPER.readValue(json, type);
        } catch (Exception e) {
            return null;
        }
    }

    public static Dict parseMap(String json) {
        return parseObject(json, new TypeReference<Dict>() {
        });
    }

    public static List<Dict> parseArrayMap(String json) {
        return parseObject(json, new TypeReference<List<Dict>>() {
        });
    }

    public static <T> List<T> parseArray(String json, Class<T> clazz) {
        if (StringUtils.isBlank(json)) {
            return null;
        }
        try {
            return MAPPER.readValue(json, MAPPER.getTypeFactory().constructCollectionType(List.class, clazz));
        } catch (Exception e) {
            return null;
        }
    }

    public static boolean isJson(String str) {
        if (StringUtils.isBlank(str)) {
            return false;
        }
        try {
            MAPPER.readTree(str);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean isJsonObject(String str) {
        try {
            return MAPPER.readTree(str).isObject();
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean isJsonArray(String str) {
        try {
            return MAPPER.readTree(str).isArray();
        } catch (Exception e) {
            return false;
        }
    }
}