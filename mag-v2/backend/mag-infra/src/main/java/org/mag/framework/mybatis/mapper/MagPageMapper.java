package org.mag.framework.mybatis.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;
import java.util.Map;

/** 各业务页只读查询（免 XML） */
@Mapper
public interface MagPageMapper {

    @Select("""
        SELECT dc.id, dc.data_type AS dataType, m.code AS missionCode, d.sn AS deviceSn,
               dc.file_time AS fileTime, dc.size_label AS sizeLabel, dc.hash_status AS hashStatus
        FROM data_catalog dc
        LEFT JOIN mission m ON dc.mission_id = m.id
        LEFT JOIN device d ON dc.device_id = d.id
        ORDER BY dc.file_time DESC LIMIT 500
        """)
    List<Map<String, Object>> selectDataCatalog();

    @Select("""
        <script>
        SELECT dc.id, dc.data_type AS dataType, m.code AS missionCode, d.sn AS deviceSn,
               dc.file_time AS fileTime, dc.size_label AS sizeLabel, dc.hash_status AS hashStatus
        FROM data_catalog dc
        LEFT JOIN mission m ON dc.mission_id = m.id
        LEFT JOIN device d ON dc.device_id = d.id
        WHERE 1=1
        <if test='task != null and task != ""'> AND m.code LIKE CONCAT('%', #{task}, '%') </if>
        <if test='dev != null and dev != ""'> AND d.sn LIKE CONCAT('%', #{dev}, '%') </if>
        <if test='type != null and type != ""'> AND dc.data_type = #{type} </if>
        <if test='kw != null and kw != ""'>
          AND (dc.id LIKE CONCAT('%', #{kw}, '%') OR m.code LIKE CONCAT('%', #{kw}, '%')
               OR d.sn LIKE CONCAT('%', #{kw}, '%') OR dc.data_type LIKE CONCAT('%', #{kw}, '%'))
        </if>
        ORDER BY dc.file_time DESC
        LIMIT #{limit} OFFSET #{offset}
        </script>
        """)
    List<Map<String, Object>> selectDataCatalogFiltered(@Param("task") String task, @Param("dev") String dev,
        @Param("type") String type, @Param("kw") String kw, @Param("limit") int limit, @Param("offset") int offset);

    @Select("""
        <script>
        SELECT COUNT(*)
        FROM data_catalog dc
        LEFT JOIN mission m ON dc.mission_id = m.id
        LEFT JOIN device d ON dc.device_id = d.id
        WHERE 1=1
        <if test='task != null and task != ""'> AND m.code LIKE CONCAT('%', #{task}, '%') </if>
        <if test='dev != null and dev != ""'> AND d.sn LIKE CONCAT('%', #{dev}, '%') </if>
        <if test='type != null and type != ""'> AND dc.data_type = #{type} </if>
        <if test='kw != null and kw != ""'>
          AND (dc.id LIKE CONCAT('%', #{kw}, '%') OR m.code LIKE CONCAT('%', #{kw}, '%')
               OR d.sn LIKE CONCAT('%', #{kw}, '%') OR dc.data_type LIKE CONCAT('%', #{kw}, '%'))
        </if>
        </script>
        """)
    long countDataCatalogFiltered(@Param("task") String task, @Param("dev") String dev,
        @Param("type") String type, @Param("kw") String kw);

    @Select("""
        SELECT mag_x AS magX, mag_y AS magY, mag_z AS magZ
        FROM mag_raw WHERE task_id = #{missionId} ORDER BY ts LIMIT 150
        """)
    List<Map<String, Object>> selectMagCurve(@Param("missionId") Long missionId);

    @Select("""
        <script>
        SELECT mag_x AS magX, mag_y AS magY, mag_z AS magZ, ts
        FROM mag_raw WHERE task_id = #{missionId}
        <if test='deviceId != null'> AND device_id = #{deviceId} </if>
        <if test='from != null'> AND ts &gt;= #{from} </if>
        <if test='to != null'> AND ts &lt;= #{to} </if>
        ORDER BY ts LIMIT #{limit}
        </script>
        """)
    List<Map<String, Object>> selectMagSeries(@Param("missionId") Long missionId, @Param("deviceId") Long deviceId,
        @Param("from") java.time.LocalDateTime from, @Param("to") java.time.LocalDateTime to, @Param("limit") int limit);

    @Select("""
        SELECT accel_x AS accelX, accel_y AS accelY, gyro_x AS gyroX
        FROM imu_gnss WHERE task_id = #{missionId} ORDER BY ts LIMIT 150
        """)
    List<Map<String, Object>> selectImuCurve(@Param("missionId") Long missionId);

    @Select("""
        <script>
        SELECT accel_x AS accelX, accel_y AS accelY, gyro_x AS gyroX, ts
        FROM imu_gnss WHERE task_id = #{missionId}
        <if test='deviceId != null'> AND device_id = #{deviceId} </if>
        <if test='from != null'> AND ts &gt;= #{from} </if>
        <if test='to != null'> AND ts &lt;= #{to} </if>
        ORDER BY ts LIMIT #{limit}
        </script>
        """)
    List<Map<String, Object>> selectImuSeries(@Param("missionId") Long missionId, @Param("deviceId") Long deviceId,
        @Param("from") java.time.LocalDateTime from, @Param("to") java.time.LocalDateTime to, @Param("limit") int limit);

    @Select("""
        SELECT gnss_lat AS gnssLat, gnss_lon AS gnssLon, gnss_fix AS gnssFix
        FROM imu_gnss WHERE task_id = #{missionId} ORDER BY ts LIMIT 150
        """)
    List<Map<String, Object>> selectGnssCurve(@Param("missionId") Long missionId);

    @Select("""
        <script>
        SELECT gnss_lat AS gnssLat, gnss_lon AS gnssLon, gnss_fix AS gnssFix, ts
        FROM imu_gnss WHERE task_id = #{missionId}
        <if test='deviceId != null'> AND device_id = #{deviceId} </if>
        <if test='from != null'> AND ts &gt;= #{from} </if>
        <if test='to != null'> AND ts &lt;= #{to} </if>
        ORDER BY ts LIMIT #{limit}
        </script>
        """)
    List<Map<String, Object>> selectGnssSeries(@Param("missionId") Long missionId, @Param("deviceId") Long deviceId,
        @Param("from") java.time.LocalDateTime from, @Param("to") java.time.LocalDateTime to, @Param("limit") int limit);

    @Select("""
        SELECT h.version, h.change_note AS changeNote, h.status, h.source_task AS sourceTask,
               DATE_FORMAT(h.publish_date,'%Y-%m-%d') AS publishDate
        FROM mag_map_history h ORDER BY h.id DESC LIMIT 50
        """)
    List<Map<String, Object>> selectMagMapHistory();

    @Select("SELECT * FROM replay_event ORDER BY id LIMIT 100")
    List<Map<String, Object>> selectReplayEvents();

    @Select("SELECT * FROM replay_event WHERE mission_id = #{missionId} ORDER BY pos")
    List<Map<String, Object>> selectReplayEventsByMission(@Param("missionId") Long missionId);

    @Select("SELECT * FROM algo_library ORDER BY id LIMIT 100")
    List<Map<String, Object>> selectAlgoLibrary();

    @Select("SELECT * FROM fp_library ORDER BY id LIMIT 100")
    List<Map<String, Object>> selectFpLibrary();

    @Select("SELECT * FROM algo_fusion_config WHERE status = 'ACTIVE' ORDER BY id LIMIT 1")
    Map<String, Object> selectAlgoFusionConfig();

    @Select("SELECT * FROM algo_scenario ORDER BY id LIMIT 50")
    List<Map<String, Object>> selectAlgoScenarios();

    @Select("SELECT * FROM algo_deploy_target ORDER BY id LIMIT 50")
    List<Map<String, Object>> selectAlgoDeployTargets();

    @Select("SELECT * FROM algo_sim_env ORDER BY id LIMIT 50")
    List<Map<String, Object>> selectAlgoSimEnvs();

    @Select("SELECT * FROM algo_field_test ORDER BY id LIMIT 50")
    List<Map<String, Object>> selectAlgoFieldTests();

    @Select("SELECT * FROM algo_task ORDER BY id DESC LIMIT 100")
    List<Map<String, Object>> selectAlgoTasks();

    @Select("SELECT * FROM algo_task_shard WHERE task_id = #{taskId} ORDER BY id")
    List<Map<String, Object>> selectAlgoTaskShards(@Param("taskId") Long taskId);

    @Select("SELECT * FROM quality_report ORDER BY id DESC LIMIT 50")
    List<Map<String, Object>> selectQualityReports();

    @Select("SELECT * FROM quality_report WHERE algo_task_id = #{taskId} ORDER BY id DESC LIMIT 1")
    Map<String, Object> selectQualityReportByTaskId(@Param("taskId") Long taskId);

    @Select("SELECT * FROM py_worker ORDER BY id LIMIT 50")
    List<Map<String, Object>> selectPyWorkers();

    @Select("SELECT * FROM py_instance ORDER BY id LIMIT 50")
    List<Map<String, Object>> selectPyInstances();

    @Select("SELECT * FROM infra_connection ORDER BY id LIMIT 100")
    List<Map<String, Object>> selectInfraConnections();

    @Select("SELECT * FROM api_endpoint ORDER BY ep_type, id LIMIT 200")
    List<Map<String, Object>> selectApiEndpoints();

    @Select("SELECT * FROM ops_service ORDER BY id LIMIT 50")
    List<Map<String, Object>> selectOpsServices();

    @Select("SELECT * FROM ops_metric ORDER BY ts DESC LIMIT 20")
    List<Map<String, Object>> selectOpsMetrics();

    @Select("SELECT * FROM security_baseline ORDER BY id LIMIT 50")
    List<Map<String, Object>> selectSecurityBaseline();

    @Select("SELECT * FROM gap_checklist ORDER BY sort_no, id LIMIT 200")
    List<Map<String, Object>> selectGapChecklist();

    /** 写入方是 biz 引导接口；库账号为 mag_identity_w，不是 mag_spatial_w。 */
    @Update("UPDATE gap_checklist SET status = #{status} WHERE id = #{id}")
    int updateGapChecklistStatus(@Param("id") String id, @Param("status") String status);

    @Select("SELECT * FROM rf_route_index ORDER BY sort_no, id LIMIT 100")
    List<Map<String, Object>> selectRfRoutes();

    @Select("SELECT * FROM proto_sys_user ORDER BY id LIMIT 100")
    List<Map<String, Object>> selectProtoSysUsers();

    @Select("""
        SELECT d.id AS deviceId, d.sn AS deviceSn, d.model AS model, d.battery, d.signal_quality AS signalQuality,
               d.online_status AS onlineStatus,
               g.gnss_lat AS lat, g.gnss_lon AS lon, g.gnss_alt AS alt, g.gnss_fix AS gnssFix,
               g.heading AS heading, g.ts AS ts
        FROM device d
        LEFT JOIN (
            SELECT device_id, gnss_lat, gnss_lon, gnss_alt, gnss_fix, heading, ts,
                   ROW_NUMBER() OVER (PARTITION BY device_id ORDER BY ts DESC) AS rn
            FROM imu_gnss
            WHERE gnss_lat IS NOT NULL AND gnss_lon IS NOT NULL
        ) g ON g.device_id = d.id AND g.rn = 1
        ORDER BY d.id
        LIMIT 200
        """)
    List<Map<String, Object>> selectDeviceLatestPositions();

    @Select("""
        SELECT CONCAT('POLYGON((', lon_min, ' ', lat_min, ', ', lon_max, ' ', lat_min, ', ',
               lon_max, ' ', lat_max, ', ', lon_min, ' ', lat_max, ', ', lon_min, ' ', lat_min, '))') AS wkt,
               cell_x AS cell_x, cell_y AS cell_y, covered AS covered, sigma_nT AS sigma_nT, mag_map_id AS mag_map_id
        FROM mag_coverage_cell
        """)
    List<Map<String, Object>> selectCoverageCellsForPostgis();

    @Select("""
        SELECT CONCAT('POINT(', gnss_lon, ' ', gnss_lat, ')') AS wkt,
               device_id AS device_id, UNIX_TIMESTAMP(ts) * 1000 AS ts, IFNULL(heading, 0) AS heading
        FROM imu_gnss
        WHERE gnss_lat IS NOT NULL AND gnss_lon IS NOT NULL
        ORDER BY id
        LIMIT 50000
        """)
    List<Map<String, Object>> selectTrackPointsForPostgis();
}
