package org.mag.system.service.impl;

import lombok.RequiredArgsConstructor;
import org.mag.common.core.exception.ServiceException;
import org.mag.framework.core.utils.MapstructUtils;
import org.mag.system.domain.SysSocial;
import org.mag.system.domain.bo.SysSocialBo;
import org.mag.system.domain.vo.SysSocialVo;
import org.mag.system.mapper.SysSocialMapper;
import org.mag.system.service.ISysSocialService;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 社会化关系Service业务层处理
 *
 * @author thiszhc
 * @date 2023-06-12
 */
@RequiredArgsConstructor
@Service
public class SysSocialServiceImpl implements ISysSocialService {

    private final SysSocialMapper socialMapper;


    /**
     * 查询社会化关系
     *
     * @param id 主键
     * @return 社会化绑定详情
     */
    @Override
    public SysSocialVo queryById(String id) {
        return socialMapper.selectVoById(id);
    }

    /**
     * 授权列表
     *
     * @param bo 查询条件
     * @return 社会化授权关系列表
     */
    @Override
    public List<SysSocialVo> queryList(SysSocialBo bo) {
        return socialMapper.lambda()
            .eqIfPresent(SysSocial::getUserId, bo.getUserId())
            .eqIfText(SysSocial::getAuthId, bo.getAuthId())
            .eqIfText(SysSocial::getSource, bo.getSource())
            .voList();
    }

    /**
     * 按用户主键查询其绑定的社会化授权列表。
     *
     * @param userId 用户主键
     * @return 用户已绑定的社会化授权列表
     */
    @Override
    public List<SysSocialVo> queryListByUserId(Long userId) {
        return socialMapper.lambda().eq(SysSocial::getUserId, userId).voList();
    }


    /**
     * 新增社会化关系
     *
     * @param bo 业务对象
     * @return 新增成功返回 {@code true}
     */
    @Override
    public Boolean insertByBo(SysSocialBo bo) {
        SysSocial add = MapstructUtils.convert(bo, SysSocial.class);
        validEntityBeforeSave(add);
        boolean flag = socialMapper.insert(add) > 0;
        if (flag) {
            if (add != null) {
                bo.setId(add.getId());
            } else {
                return false;
            }
        }
        return flag;
    }

    /**
     * 更新社会化关系
     *
     * @param bo 业务对象
     * @return 更新成功返回 {@code true}
     */
    @Override
    public Boolean updateByBo(SysSocialBo bo) {
        SysSocial update = MapstructUtils.convert(bo, SysSocial.class);
        validEntityBeforeSave(update);
        return socialMapper.updateById(update) > 0;
    }

    /**
     * 保存前的数据校验
     *
     * @param entity 待保存的社会化关系实体
     */
    private void validEntityBeforeSave(SysSocial entity) {
        // 数据校验：同一来源（source）下 authId 唯一，禁止重复绑定同一次第三方授权
        if (entity.getAuthId() != null && entity.getSource() != null) {
            boolean exists = socialMapper.lambda()
                .eq(SysSocial::getSource, entity.getSource())
                .eq(SysSocial::getAuthId, entity.getAuthId())
                .neIfPresent(SysSocial::getId, entity.getId())
                .exists();
            if (exists) {
                throw new ServiceException("同一来源下已存在相同的第三方授权记录（authId 重复）");
            }
        }
    }


    /**
     * 删除社会化关系
     *
     * @param id 主键
     * @return 删除成功返回 {@code true}
     */
    @Override
    public Boolean deleteWithValidById(Long id) {
        return socialMapper.deleteById(id) > 0;
    }


    /**
     * 根据 authId 查询用户信息
     *
     * @param authId 认证id
     * @return 授权信息
     */
    @Override
    public List<SysSocialVo> selectByAuthId(String authId) {
        return socialMapper.lambda().eq(SysSocial::getAuthId, authId).voList();
    }

}