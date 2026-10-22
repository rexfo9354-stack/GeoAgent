package org.mag.domain.mapper;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.annotations.Mapper;
import org.mag.domain.entity.MagMission;
import org.mag.framework.mybatis.annotation.DataColumn;
import org.mag.framework.mybatis.annotation.DataPermission;

import java.util.Collection;
import java.util.List;

/**
 * 飞行任务。带 Scoped 后缀的方法走部门数据权限；网关回传等无登录态路径继续用 BaseMapper 原方法。
 */
@Mapper
public interface MagMissionMapper extends BaseMapper<MagMission> {

    @DataPermission({
        @DataColumn(key = "deptName", value = "dept_id")
    })
    default Page<MagMission> selectScopedPage(Page<MagMission> page, Wrapper<MagMission> queryWrapper) {
        return this.selectPage(page, queryWrapper);
    }

    @DataPermission({
        @DataColumn(key = "deptName", value = "dept_id")
    })
    default List<MagMission> selectScopedList(Wrapper<MagMission> queryWrapper) {
        return this.selectList(queryWrapper);
    }

    @DataPermission({
        @DataColumn(key = "deptName", value = "dept_id")
    })
    default MagMission selectScopedById(Long id) {
        return this.selectById(id);
    }

    @DataPermission({
        @DataColumn(key = "deptName", value = "dept_id")
    })
    default MagMission selectScopedOne(Wrapper<MagMission> queryWrapper) {
        return this.selectOne(queryWrapper);
    }

    @DataPermission({
        @DataColumn(key = "deptName", value = "dept_id")
    })
    default int updateScopedById(MagMission entity) {
        return this.updateById(entity);
    }

    @DataPermission({
        @DataColumn(key = "deptName", value = "dept_id")
    })
    default int deleteScopedByIds(Collection<Long> ids) {
        return this.deleteByIds(ids);
    }
}
