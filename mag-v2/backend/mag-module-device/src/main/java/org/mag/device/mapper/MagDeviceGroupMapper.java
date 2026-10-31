package org.mag.device.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.mag.device.entity.MagDeviceGroup;

import java.util.List;

@Mapper
public interface MagDeviceGroupMapper extends BaseMapper<MagDeviceGroup> {

    @Select("SELECT d.sn FROM device_group_member m JOIN device d ON d.id = m.device_id WHERE m.group_id = #{groupId} ORDER BY d.sn")
    List<String> selectMemberSns(@Param("groupId") Long groupId);

    @Select("SELECT id FROM device WHERE sn = #{sn}")
    Long selectDeviceIdBySn(@Param("sn") String sn);

    @Delete("DELETE FROM device_group_member WHERE group_id = #{groupId}")
    void deleteMembers(@Param("groupId") Long groupId);

    @Insert("INSERT INTO device_group_member (group_id, device_id) VALUES (#{groupId}, #{deviceId})")
    void insertMember(@Param("groupId") Long groupId, @Param("deviceId") Long deviceId);
}