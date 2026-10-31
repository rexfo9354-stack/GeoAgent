package org.mag.stream.domain.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.mag.stream.domain.entity.SysDeviceTelemetry;

import java.util.List;

/**
 * sys_device_telemetry 访问（实时遥测落库）。
 *
 * @author mag-v2
 */
@Mapper
public interface SysDeviceTelemetryMapper extends BaseMapper<SysDeviceTelemetry> {

    /**
     * 最近遥测（新→旧）——替代旧栈 MagTelemetryRecentBuffer 的最新优先扫描，
     * 上限即旧缓冲容量 MAX=800。
     */
    @Select("SELECT id, device_id, data_type, data_json, ts "
        + "FROM sys_device_telemetry ORDER BY id DESC LIMIT #{limit}")
    List<SysDeviceTelemetry> selectRecentDesc(@Param("limit") int limit);

    /**
     * 批量落库（单条多值 INSERT，一次往返；R3 ingest 背压管线使用）。
     *
     * <p>调用方保证 rows 非空且不超过单条 SQL 上限（由 batchSize 控制）。
     * 任一行非法会导致整条语句失败，调用方需按行回退（见 MagIngestWriter.persist）。</p>
     *
     * @param rows 待插入行（device_id / data_type / data_json / ts）
     * @return 影响行数（正常等于 rows.size()）
     */
    @Insert("<script>"
        + "INSERT INTO sys_device_telemetry (device_id, data_type, data_json, ts) VALUES "
        + "<foreach collection='rows' item='r' separator=','>"
        + "(#{r.deviceId}, #{r.dataType}, #{r.dataJson}, #{r.ts})"
        + "</foreach>"
        + "</script>")
    int insertBatch(@Param("rows") List<SysDeviceTelemetry> rows);
}
