package org.mag.framework.mybatis.helper;

import cn.dev33.satoken.stp.StpUtil;

import java.util.function.Supplier;

/**
 * 内部查询：有登录态时沿用数据权限；服务密钥调用则跳过部门过滤，租户仍由拦截器处理。
 */
public final class InternalReads {

    private InternalReads() {
    }

    public static <T> T call(Supplier<T> action) {
        if (StpUtil.isLogin()) {
            return action.get();
        }
        return DataPermissionHelper.ignore(action);
    }
}
