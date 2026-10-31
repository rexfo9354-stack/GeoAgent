package org.mag.device.mapper;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.annotations.Mapper;
import org.mag.device.entity.MagDevice;
import org.mag.framework.mybatis.annotation.DataColumn;
import org.mag.framework.mybatis.annotation.DataPermission;

import org.apache.ibatis.annotations.Select;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 终端台账。带 Scoped 后缀的方法走部门数据权限；ingest / 传输进度等无登录态路径继续用 BaseMapper 原方法。
 * 任务-设备绑定查询已迁至 {@code MagMissionMapper#selectActiveDeviceTasks}。
 */
@Mapper
public interface MagDeviceMapper extends BaseMapper<MagDevice> {

    @Select("SELECT online_status AS code, COUNT(*) AS cnt FROM device GROUP BY online_status")
    List<Map<String, Object>> countByOnlineStatus();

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
