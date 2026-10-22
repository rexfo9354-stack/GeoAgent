package org.mag.domain.mapper;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.mag.domain.entity.MagDevice;
import org.mag.framework.mybatis.annotation.DataColumn;
import org.mag.framework.mybatis.annotation.DataPermission;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 终端台账。带 Scoped 后缀的方法走部门数据权限；ingest / 传输进度等无登录态路径继续用 BaseMapper 原方法。
 */
@Mapper
public interface MagDeviceMapper extends BaseMapper<MagDevice> {

    @DataPermission({
        @DataColumn(key = "deptName", value = "d.dept_id")
    })
    @Select("""
        SELECT d.id AS deviceId, m.code AS taskCode
        FROM mission_device md
        JOIN device d ON md.device_id = d.id
        JOIN mission m ON md.mission_id = m.id
        WHERE md.status IN ('bound', 'executing')
        """)
    List<Map<String, Object>> selectActiveDeviceTasks();

    @DataPermission({
        @DataColumn(key = "deptName", value = "dept_id")
    })
    default Page<MagDevice> selectScopedPage(Page<MagDevice> page, Wrapper<MagDevice> queryWrapper) {
        return this.selectPage(page, queryWrapper);
    }

    @DataPermission({
        @DataColumn(key = "deptName", value = "dept_id")
    })
    default List<MagDevice> selectScopedList(Wrapper<MagDevice> queryWrapper) {
        return this.selectList(queryWrapper);
    }

    @DataPermission({
        @DataColumn(key = "deptName", value = "dept_id")
    })
    default MagDevice selectScopedById(Long id) {
        return this.selectById(id);
    }

    @DataPermission({
        @DataColumn(key = "deptName", value = "dept_id")
    })
    default MagDevice selectScopedOne(Wrapper<MagDevice> queryWrapper) {
        return this.selectOne(queryWrapper);
    }

    @DataPermission({
        @DataColumn(key = "deptName", value = "dept_id")
    })
    default int updateScopedById(MagDevice entity) {
        return this.updateById(entity);
    }

    @DataPermission({
        @DataColumn(key = "deptName", value = "dept_id")
    })
    default int deleteScopedByIds(Collection<Long> ids) {
        return this.deleteByIds(ids);
    }
}
