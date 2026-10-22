package org.mag.system.api;

import org.mag.system.api.domain.UserDTO;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 通用 用户服务（契约不变）
 *
 * @author Lion Li
 */
public interface UserService {

    /**
     * 通过用户ID查询用户账户
     */
    String selectUserNameById(Long userId);

    /**
     * 通过用户ID查询用户昵称
     */
    String selectNicknameById(Long userId);

    /**
     * 通过用户ID查询用户昵称
     *
     * @param userIds 用户ID 多个用逗号隔开
     */
    String selectNicknameByIds(String userIds);

    /**
     * 通过用户ID查询用户手机号
     */
    String selectPhonenumberById(Long userId);

    /**
     * 通过用户ID查询用户邮箱
     */
    String selectEmailById(Long userId);

    /**
     * 通过用户ID查询用户
     */
    UserDTO selectById(Long userId);

    /**
     * 通过用户ID查询用户列表
     */
    List<UserDTO> selectListByIds(Collection<Long> userIds);

    /**
     * 通过角色ID查询用户ID
     */
    List<Long> selectUserIdsByRoleIds(Collection<Long> roleIds);

    /**
     * 通过角色ID查询用户
     */
    List<UserDTO> selectUsersByRoleIds(Collection<Long> roleIds);

    /**
     * 通过部门ID查询用户
     */
    List<UserDTO> selectUsersByDeptIds(Collection<Long> deptIds);

    /**
     * 通过岗位ID查询用户
     */
    List<UserDTO> selectUsersByPostIds(Collection<Long> postIds);

    /**
     * 根据用户 ID 列表查询用户昵称映射关系
     */
    Map<Long, String> selectUserNicksByIds(Collection<Long> userIds);

}
