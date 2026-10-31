package org.mag.security;

import cn.dev33.satoken.stp.StpUtil;
import org.mag.common.constant.GlobalConstants;
import org.mag.common.core.StringUtils;
import org.mag.security.model.LoginUser;

/**
 * 当前操作人（移植旧栈 LoginHelper.getLoginUser() 取值语义：
 * 从 SaSession 登录态取用户名，取不到回退 "system"，异常不外抛）。
 *
 * <p>阶段0 从 {@code org.mag.biz.security} 迁入 mag-security：只承载"当前用户"读取，
 * 不再携带任何领域实体的 stamp 方法——stamp(MagMission)/stamp(MagDevice)
 * 由各领域模块自行实现（org.mag.mission.MagMissionStamper / 领域内私有方法），
 * 保证身份模块不反向依赖业务实体。</p>
 *
 * @author mag-v2
 */
public final class MagOperatorContext {

    private MagOperatorContext() {
    }

    /**
     * @return 当前登录用户名；未登录/会话缺失时返回 "system"
     */
    public static String current() {
        try {
            Object user = StpUtil.getSession().get(GlobalConstants.USER_KEY);
            if (user instanceof LoginUser lu && StringUtils.isNotBlank(lu.getUsername())) {
                return lu.getUsername();
            }
        } catch (Exception ignored) {
            /* noop */
        }
        return "system";
    }

    /**
     * 当前登录用户部门。未登录时返回 null，插入行只对超级管理员可见，直到补上部门。
     */
    public static Long currentDeptId() {
        try {
            Object user = StpUtil.getSession().get(GlobalConstants.USER_KEY);
            if (user instanceof LoginUser lu) {
                return lu.getDeptId();
            }
        } catch (Exception ignored) {
            /* noop */
        }
        return null;
    }
}
