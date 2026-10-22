package org.mag.framework.mybatis.helper;

import cn.dev33.satoken.context.SaHolder;
import cn.dev33.satoken.context.model.SaStorage;
import cn.hutool.core.util.ObjectUtil;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.mag.framework.mybatis.annotation.DataPermission;
import org.mag.framework.mybatis.core.domain.DataPermissionAccess;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * 数据权限助手（对应旧系统 org.dromara.common.mybatis.helper.DataPermissionHelper）。
 *
 * @author Lion Li
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
@SuppressWarnings("unchecked")
public class DataPermissionHelper {

    private static final String DATA_PERMISSION_KEY = "data:permission";

    private static final String ACCESS_KEY = "data:permission:access";

    private static final ThreadLocal<DataPermission> PERMISSION_CACHE = new ThreadLocal<>();

    public static DataPermission getPermission() {
        return PERMISSION_CACHE.get();
    }

    public static void setPermission(DataPermission dataPermission) {
        PERMISSION_CACHE.set(dataPermission);
    }

    public static void removePermission() {
        PERMISSION_CACHE.remove();
    }

    public static <T> T getVariable(String key) {
        Map<String, Object> context = getContext();
        return (T) context.get(key);
    }

    public static void setVariable(String key, Object value) {
        Map<String, Object> context = getContext();
        context.put(key, value);
    }

    public static DataPermissionAccess getAccess() {
        return getVariable(ACCESS_KEY);
    }

    public static void setAccess(DataPermissionAccess access) {
        setVariable(ACCESS_KEY, access);
    }

    public static Map<String, Object> getContext() {
        SaStorage saStorage = SaHolder.getStorage();
        Object attribute = saStorage.get(DATA_PERMISSION_KEY);
        if (ObjectUtil.isNull(attribute)) {
            saStorage.set(DATA_PERMISSION_KEY, new HashMap<>());
            attribute = saStorage.get(DATA_PERMISSION_KEY);
        }
        if (attribute instanceof Map map) {
            return map;
        }
        throw new IllegalStateException("data permission context type exception");
    }

    /**
     * 在忽略数据权限中执行。
     */
    public static void ignore(Runnable handle) {
        DataPermissionIgnoreContext.enable();
        try {
            handle.run();
        } finally {
            DataPermissionIgnoreContext.disable();
        }
    }

    /**
     * 在忽略数据权限中执行并返回结果。
     */
    public static <T> T ignore(Supplier<T> handle) {
        DataPermissionIgnoreContext.enable();
        try {
            return handle.get();
        } finally {
            DataPermissionIgnoreContext.disable();
        }
    }

}
