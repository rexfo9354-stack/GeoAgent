package org.mag.system.service.impl;

import lombok.RequiredArgsConstructor;
import org.mag.security.datascope.LoginDeptScope;
import org.mag.system.service.ISysDataScopeService;
import org.springframework.stereotype.Service;

/**
 * 只在 mag-server 装配。登录和会话回填用它把部门 id 写入登录态。
 */
@Service
@RequiredArgsConstructor
public class LoginDeptScopeBridge implements LoginDeptScope {

    private final ISysDataScopeService scopes;

    @Override
    public String deptAndChild(Long deptId) {
        return scopes.getDeptAndChild(deptId);
    }

    @Override
    public String roleCustom(Long roleId) {
        return scopes.getRoleCustom(roleId);
    }
}
