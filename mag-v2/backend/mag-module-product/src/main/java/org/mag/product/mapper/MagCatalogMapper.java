package org.mag.product.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

/** 编目只读。任务编号和设备序列号由调用方按 id 回填，本查询不碰 mission、device。 */
@Mapper
public interface MagCatalogMapper {

    @Select("""
        <script>
        SELECT dc.id, dc.data_type AS dataType, dc.mission_id AS missionId, dc.device_id AS deviceId,
               dc.file_time AS fileTime, dc.size_label AS sizeLabel, dc.hash_status AS hashStatus
        FROM data_catalog dc
        WHERE 1=1
        <if test='type != null and type != ""'> AND dc.data_type = #{type} </if>
        <if test='missionIds != null'> AND dc.mission_id IN
          <foreach collection='missionIds' item='id' open='(' separator=',' close=')'>#{id}</foreach>
        </if>
        <if test='deviceIds != null'> AND dc.device_id IN
          <foreach collection='deviceIds' item='id' open='(' separator=',' close=')'>#{id}</foreach>
        </if>
        <if test='kw != null and kw != ""'>
          AND (dc.id LIKE CONCAT('%', #{kw}, '%') OR dc.data_type LIKE CONCAT('%', #{kw}, '%')
          <if test='kwMissionIds != null'> OR dc.mission_id IN
            <foreach collection='kwMissionIds' item='id' open='(' separator=',' close=')'>#{id}</foreach>
          </if>
          <if test='kwDeviceIds != null'> OR dc.device_id IN
            <foreach collection='kwDeviceIds' item='id' open='(' separator=',' close=')'>#{id}</foreach>
          </if>
          )
        </if>
        ORDER BY dc.file_time DESC
        LIMIT #{limit} OFFSET #{offset}
        </script>
        """)
    List<Map<String, Object>> search(@Param("type") String type,
                                     @Param("missionIds") List<Long> missionIds,
                                     @Param("deviceIds") List<Long> deviceIds,
                                     @Param("kw") String kw,
                                     @Param("kwMissionIds") List<Long> kwMissionIds,
                                     @Param("kwDeviceIds") List<Long> kwDeviceIds,
                                     @Param("limit") int limit,
                                     @Param("offset") int offset);

    @Select("""
        <script>
        SELECT COUNT(*)
        FROM data_catalog dc
        WHERE 1=1
        <if test='type != null and type != ""'> AND dc.data_type = #{type} </if>
        <if test='missionIds != null'> AND dc.mission_id IN
          <foreach collection='missionIds' item='id' open='(' separator=',' close=')'>#{id}</foreach>
        </if>
        <if test='deviceIds != null'> AND dc.device_id IN
          <foreach collection='deviceIds' item='id' open='(' separator=',' close=')'>#{id}</foreach>
        </if>
        <if test='kw != null and kw != ""'>
          AND (dc.id LIKE CONCAT('%', #{kw}, '%') OR dc.data_type LIKE CONCAT('%', #{kw}, '%')
          <if test='kwMissionIds != null'> OR dc.mission_id IN
            <foreach collection='kwMissionIds' item='id' open='(' separator=',' close=')'>#{id}</foreach>
          </if>
          <if test='kwDeviceIds != null'> OR dc.device_id IN
            <foreach collection='kwDeviceIds' item='id' open='(' separator=',' close=')'>#{id}</foreach>
          </if>
          )
        </if>
        </script>
        """)
    long count(@Param("type") String type,
               @Param("missionIds") List<Long> missionIds,
               @Param("deviceIds") List<Long> deviceIds,
               @Param("kw") String kw,
               @Param("kwMissionIds") List<Long> kwMissionIds,
               @Param("kwDeviceIds") List<Long> kwDeviceIds);

    @Select("SELECT COUNT(*) FROM data_catalog")
    long countAll();
}
