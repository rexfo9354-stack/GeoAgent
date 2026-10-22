package org.mag.biz.security;

import cn.dev33.satoken.stp.StpUtil;
import org.mag.common.constant.GlobalConstants;
import org.mag.common.core.StringUtils;
import org.mag.domain.entity.MagDevice;
import org.mag.domain.entity.MagMission;
import org.mag.security.model.LoginUser;

/**
 * 当前操作人（移植旧栈 LoginHelper.getLoginUser() 取值语义：
 * 从 SaSession 登录态取用户名，取不到回退 "system"，异常不外抛）。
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

    /** 新建任务时写入部门与创建人，已有值不覆盖。 */
    public static void stamp(MagMission mission) {
        if (mission.getDeptId() == null) {
            mission.setDeptId(currentDeptId());
        }
        if (StringUtils.isBlank(mission.getCreatedBy())) {
            mission.setCreatedBy(current());
        }
    }

    /** 新建终端时写入部门与创建人，已有值不覆盖。 */
    public static void stamp(MagDevice device) {
        if (device.getDeptId() == null) {
            device.setDeptId(currentDeptId());
        }
        if (StringUtils.isBlank(device.getCreatedBy())) {
            device.setCreatedBy(current());
        }
    }
}
