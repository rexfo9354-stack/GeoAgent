package org.mag.mission.mapper;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.mag.mission.entity.MagMission;
import org.mag.framework.mybatis.annotation.DataColumn;
import org.mag.framework.mybatis.annotation.DataPermission;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 飞行任务。带 Scoped 后缀的方法走部门数据权限；网关回传等无登录态路径继续用 BaseMapper 原方法。
 */
@Mapper
public interface MagMissionMapper extends BaseMapper<MagMission> {

    @Select("SELECT status AS code, COUNT(*) AS cnt FROM mission GROUP BY status")
    List<Map<String, Object>> countByStatus();

    @Select("""
        SELECT md.device_id AS deviceId, m.code AS taskCode
        FROM mission_device md
        JOIN mission m ON md.mission_id = m.id
        WHERE md.status IN ('bound', 'executing')
        """)
    List<Map<String, Object>> selectActiveDeviceTasks();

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
