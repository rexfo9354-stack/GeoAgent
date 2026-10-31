package org.mag.security.datascope;

/**
 * 登录时展开部门范围。实现只在 mag-server（能读 sys_dept）注册。
 * 领域进程没有这个 bean，只消费登录态里已经写好的 id 列表。
 */
public interface LoginDeptScope {

    /** 本部门及子部门，逗号分隔；没有时返回 {@code -1}。 */
    String deptAndChild(Long deptId);

    /** 角色自定义部门，逗号分隔；没有时返回 {@code -1}。 */
    String roleCustom(Long roleId);
}
