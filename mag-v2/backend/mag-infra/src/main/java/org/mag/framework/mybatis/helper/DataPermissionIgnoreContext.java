package org.mag.framework.mybatis.helper;

import com.baomidou.mybatisplus.core.plugins.IgnoreStrategy;
import com.baomidou.mybatisplus.core.plugins.InterceptorIgnoreHelper;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * 数据权限忽略状态适配器（简化实现：基于 MyBatis-Plus 忽略策略）。
 *
 * @author mag-v2
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class DataPermissionIgnoreContext {

    private static final ThreadLocal<Deque<Integer>> DATA_PERMISSION_STACK = ThreadLocal.withInitial(ArrayDeque::new);

    /**
     * 开启忽略数据权限。
     */
    static void enable() {
        DATA_PERMISSION_STACK.get().push(1);
        InterceptorIgnoreHelper.handle(IgnoreStrategy.builder().dataPermission(true).build());
    }

    /**
     * 关闭忽略数据权限，栈空时清理忽略策略。
     */
    static void disable() {
        Deque<Integer> stack = DATA_PERMISSION_STACK.get();
        if (!stack.isEmpty()) {
            stack.pop();
        }
        if (stack.isEmpty()) {
            InterceptorIgnoreHelper.clearIgnoreStrategy();
            DATA_PERMISSION_STACK.remove();
        }
    }

}
