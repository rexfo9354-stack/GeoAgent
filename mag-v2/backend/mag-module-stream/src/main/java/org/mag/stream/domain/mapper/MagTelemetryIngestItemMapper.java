package org.mag.stream.domain.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;
import org.mag.stream.domain.entity.MagTelemetryIngestItem;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface MagTelemetryIngestItemMapper extends BaseMapper<MagTelemetryIngestItem> {

    @Insert("""
        <script>
        INSERT INTO telemetry_ingest_item
          (device_id, data_type, data_json, ts, status, next_attempt_at, retry_count, created_at, updated_at)
        VALUES
        <foreach collection='rows' item='r' separator=','>
          (#{r.deviceId}, #{r.dataType}, #{r.dataJson}, #{r.ts}, 'PENDING', #{r.nextAttemptAt}, 0, #{r.createdAt}, #{r.updatedAt})
        </foreach>
        </script>
        """)
    int insertBatchPending(@Param("rows") List<MagTelemetryIngestItem> rows);

    @Select("""
        SELECT * FROM telemetry_ingest_item
        WHERE status IN ('PENDING', 'RETRYING')
          AND next_attempt_at <= #{now}
          AND (locked_until IS NULL OR locked_until < #{now})
        ORDER BY id ASC
        LIMIT #{limit}
        """)
    List<MagTelemetryIngestItem> selectDue(@Param("now") LocalDateTime now, @Param("limit") int limit);

    @Update("""
        UPDATE telemetry_ingest_item
        SET status = 'RUNNING',
            locked_until = #{leaseUntil},
            worker_id = #{workerId},
            next_attempt_at = #{leaseUntil},
            updated_at = #{now}
        WHERE id = #{id}
          AND status = #{observedStatus}
          AND next_attempt_at = #{observedNext}
        """)
    int claim(@Param("id") Long id,
              @Param("observedStatus") String observedStatus,
              @Param("observedNext") LocalDateTime observedNext,
              @Param("leaseUntil") LocalDateTime leaseUntil,
              @Param("workerId") String workerId,
              @Param("now") LocalDateTime now);

    @Delete("""
        <script>
        DELETE FROM telemetry_ingest_item WHERE id IN
        <foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach>
        </script>
        """)
    int deleteByIds(@Param("ids") List<Long> ids);

    @Update("""
        UPDATE telemetry_ingest_item
        SET status = #{status},
            retry_count = COALESCE(#{retryCount}, retry_count),
            error_msg = #{errorMsg},
            locked_until = NULL,
            worker_id = CASE WHEN #{status} = 'FAILED' THEN NULL ELSE worker_id END,
            next_attempt_at = COALESCE(#{nextAttemptAt}, next_attempt_at),
            updated_at = #{now}
        WHERE id = #{id}
        """)
    int updateResult(@Param("id") Long id,
                     @Param("status") String status,
                     @Param("retryCount") Integer retryCount,
                     @Param("errorMsg") String errorMsg,
                     @Param("nextAttemptAt") LocalDateTime nextAttemptAt,
                     @Param("now") LocalDateTime now);
}
