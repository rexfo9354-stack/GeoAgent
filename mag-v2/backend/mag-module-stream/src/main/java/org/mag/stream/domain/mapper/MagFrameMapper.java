package org.mag.stream.domain.mapper;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;
import org.mag.stream.domain.entity.ImuGnssRow;
import org.mag.stream.domain.entity.MagRawRow;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 磁测结构化读写：{@code mag_raw}（磁场）与 {@code imu_gnss}（GNSS/IMU）。
 *
 * <p>同一帧的各测点可能落在不同批次，因此采用“按 (设备, 时间) 查找 → 有则 COALESCE 更新非空列，无则插入”的合并方式。</p>
 */
@Mapper
public interface MagFrameMapper {

    @Select("SELECT DATE_FORMAT(ts, '%Y-%m-%d') AS `day`, COUNT(*) AS frames FROM mag_raw WHERE ts >= #{from} GROUP BY DATE_FORMAT(ts, '%Y-%m-%d') ORDER BY `day`")
    List<java.util.Map<String, Object>> countFramesByDay(@Param("from") LocalDateTime from);

    @Select("SELECT COUNT(*) FROM mag_raw WHERE ts >= #{from}")
    int countFramesSince(@Param("from") LocalDateTime from);

    @Select("SELECT COUNT(DISTINCT device_id, COALESCE(task_id, 0)) FROM mag_raw WHERE ts >= #{from}")
    int countSortiesSince(@Param("from") LocalDateTime from);

    @Select("SELECT MAX(ts) FROM mag_raw")
    LocalDateTime findLastFrameAt();


    @Select("""
        SELECT id FROM mag_raw
        WHERE device_id = #{deviceId} AND ts = #{ts}
        ORDER BY id LIMIT 1
        """)
    Long findMagRawId(@Param("deviceId") Long deviceId, @Param("ts") LocalDateTime ts);

    @Insert("""
        INSERT INTO mag_raw (tenant_id, device_id, task_id, ts, mag_x, mag_y, mag_z, quality)
        VALUES (#{tenantId}, #{deviceId}, #{taskId}, #{ts}, #{x}, #{y}, #{z}, #{quality})
        """)
    int insertMagRaw(@Param("tenantId") Long tenantId, @Param("deviceId") Long deviceId,
                     @Param("taskId") Long taskId, @Param("ts") LocalDateTime ts,
                     @Param("x") Double x, @Param("y") Double y, @Param("z") Double z,
                     @Param("quality") Integer quality);

    @Update("""
        UPDATE mag_raw
        SET mag_x = COALESCE(#{x}, mag_x),
            mag_y = COALESCE(#{y}, mag_y),
            mag_z = COALESCE(#{z}, mag_z),
            quality = GREATEST(COALESCE(quality, 0), COALESCE(#{quality}, 0)),
            task_id = COALESCE(#{taskId}, task_id)
        WHERE id = #{id}
        """)
    int updateMagRaw(@Param("id") Long id, @Param("taskId") Long taskId,
                     @Param("x") Double x, @Param("y") Double y, @Param("z") Double z,
                     @Param("quality") Integer quality);

    @Select("""
        SELECT id FROM imu_gnss
        WHERE device_id = #{deviceId} AND ts = #{ts}
        ORDER BY id LIMIT 1
        """)
    Long findImuGnssId(@Param("deviceId") Long deviceId, @Param("ts") LocalDateTime ts);

    @Insert("""
        INSERT INTO imu_gnss (tenant_id, device_id, task_id, ts, gnss_lat, gnss_lon, gnss_alt, gnss_fix, heading)
        VALUES (#{tenantId}, #{deviceId}, #{taskId}, #{ts}, #{lat}, #{lon}, #{alt}, #{fix}, #{heading})
        """)
    int insertImuGnss(@Param("tenantId") Long tenantId, @Param("deviceId") Long deviceId,
                      @Param("taskId") Long taskId, @Param("ts") LocalDateTime ts,
                      @Param("lat") Double lat, @Param("lon") Double lon, @Param("alt") Double alt,
                      @Param("fix") Integer fix, @Param("heading") Double heading);

    @Update("""
        UPDATE imu_gnss
        SET gnss_lat = COALESCE(#{lat}, gnss_lat),
            gnss_lon = COALESCE(#{lon}, gnss_lon),
            gnss_alt = COALESCE(#{alt}, gnss_alt),
            gnss_fix = COALESCE(#{fix}, gnss_fix),
            heading = COALESCE(#{heading}, heading),
            task_id = COALESCE(#{taskId}, task_id)
        WHERE id = #{id}
        """)
    int updateImuGnss(@Param("id") Long id, @Param("taskId") Long taskId,
                      @Param("lat") Double lat, @Param("lon") Double lon, @Param("alt") Double alt,
                      @Param("fix") Integer fix, @Param("heading") Double heading);

    @Select("""
        SELECT device_id AS deviceId, gnss_lat AS lat, gnss_lon AS lon, gnss_alt AS alt,
               gnss_fix AS gnssFix, heading AS heading, ts AS ts
        FROM (
            SELECT device_id, gnss_lat, gnss_lon, gnss_alt, gnss_fix, heading, ts,
                   ROW_NUMBER() OVER (PARTITION BY device_id ORDER BY ts DESC) AS rn
            FROM imu_gnss
            WHERE gnss_lat IS NOT NULL AND gnss_lon IS NOT NULL
        ) g
        WHERE rn = 1
        """)
    List<java.util.Map<String, Object>> selectLatestGnssPositions();

    @Select("""
        SELECT device_id AS deviceId, mag_x AS magX, mag_y AS magY, mag_z AS magZ, ts AS magTs
        FROM (
            SELECT device_id, mag_x, mag_y, mag_z, ts,
                   ROW_NUMBER() OVER (PARTITION BY device_id ORDER BY ts DESC) AS rn
            FROM mag_raw
            WHERE mag_x IS NOT NULL AND mag_y IS NOT NULL AND mag_z IS NOT NULL
        ) m
        WHERE rn = 1
        """)
    List<java.util.Map<String, Object>> selectLatestMagVectors();

    @Select("""
        SELECT CONCAT('POINT(', gnss_lon, ' ', gnss_lat, ')') AS wkt,
               device_id AS device_id, UNIX_TIMESTAMP(ts) * 1000 AS ts, IFNULL(heading, 0) AS heading
        FROM imu_gnss
        WHERE gnss_lat IS NOT NULL AND gnss_lon IS NOT NULL
        ORDER BY id
        LIMIT 50000
        """)
    List<java.util.Map<String, Object>> selectTrackPointsForPostgis();

    @Select("""
        SELECT device_id AS deviceId, ts, mag_x AS x, mag_y AS y, mag_z AS z, quality,
               lat, lon, task_id AS taskId
        FROM mag_raw
        WHERE ts >= #{from} AND ts <= #{to}
          AND (mag_x IS NOT NULL OR mag_y IS NOT NULL OR mag_z IS NOT NULL)
        ORDER BY device_id, ts
        LIMIT #{limit}
        """)
    List<java.util.Map<String, Object>> selectMagWindow(@Param("from") LocalDateTime from,
                                                        @Param("to") LocalDateTime to,
                                                        @Param("limit") int limit);

    @Select("SELECT * FROM quality_report WHERE algo_task_id = #{taskId} ORDER BY id DESC LIMIT 1")
    java.util.Map<String, Object> selectQualityReportByAlgoTask(@Param("taskId") Long taskId);

    @Select("""
        SELECT id, device_id AS deviceId, task_id AS taskId, ts,
               mag_x AS magX, mag_y AS magY, mag_z AS magZ, quality
        FROM mag_raw
        WHERE device_id = #{deviceId} AND ts >= #{from} AND ts < #{to}
        ORDER BY ts, id
        LIMIT #{limit}
        """)
    List<MagRawRow> selectMagRaw(@Param("deviceId") Long deviceId, @Param("from") LocalDateTime from,
                                 @Param("to") LocalDateTime to, @Param("limit") int limit);

    @Select("""
        SELECT ts, gnss_lat AS lat, gnss_lon AS lon, gnss_alt AS alt, gnss_fix AS fix
        FROM imu_gnss
        WHERE device_id = #{deviceId} AND ts >= #{from} AND ts <= #{to}
        ORDER BY ts, id
        """)
    List<ImuGnssRow> selectImuGnssWindow(@Param("deviceId") Long deviceId, @Param("from") LocalDateTime from,
                                         @Param("to") LocalDateTime to);
}
