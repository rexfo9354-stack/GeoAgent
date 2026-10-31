package org.mag.product.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;
import org.mag.product.entity.MagProdJob;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface MagProdJobMapper extends BaseMapper<MagProdJob> {

    @Select("SELECT status AS code, COUNT(*) AS cnt FROM prod_job GROUP BY status")
    List<java.util.Map<String, Object>> countByStatus();

    @Select("SELECT COUNT(*) FROM prod_job WHERE status = 'SUCCEEDED' AND updated_at >= #{from}")
    int countSucceededSince(@Param("from") LocalDateTime from);

    /**
     * 待执行作业：PENDING/QUEUED/SCHEDULED/RETRYING，且到点、租约空闲。
     */
    @Select("""
        SELECT * FROM prod_job
        WHERE status IN ('PENDING', 'QUEUED', 'SCHEDULED', 'RETRYING')
          AND next_attempt_at <= #{now}
          AND (locked_until IS NULL OR locked_until < #{now})
        ORDER BY priority ASC, id ASC
        LIMIT #{limit}
        """)
    List<MagProdJob> selectDue(@Param("now") LocalDateTime now, @Param("limit") int limit);

    /**
     * 行级 CAS 认领：置 RUNNING + 租约；仅当状态与调度时间仍为读取快照时成功。
     */
    @Update("""
        UPDATE prod_job
        SET status = 'RUNNING',
            progress = CASE WHEN progress IS NULL OR progress < 0 THEN 0 ELSE progress END,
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

    /**
     * 推进运行结果。{@code nextAttemptAt}/{@code lockedUntil} 传 null 表示保持原值；
     * 终态清空租约与 worker_id；SUCCEEDED 清空 error_msg。
     */
    @Update("""
        UPDATE prod_job
        SET status = #{status},
            progress = COALESCE(#{progress}, progress),
            stage = COALESCE(#{stage}, stage),
            error_msg = CASE
                WHEN #{status} = 'SUCCEEDED' THEN NULL
                WHEN #{errorMsg} IS NOT NULL THEN #{errorMsg}
                ELSE error_msg
            END,
            retry_count = COALESCE(#{retryCount}, retry_count),
            locked_until = CASE
                WHEN #{status} IN ('SUCCEEDED', 'FAILED', 'ABORTED', 'RETRYING') THEN NULL
                ELSE COALESCE(#{lockedUntil}, locked_until)
            END,
            worker_id = CASE
                WHEN #{status} IN ('SUCCEEDED', 'FAILED', 'ABORTED') THEN NULL
                ELSE worker_id
            END,
            next_attempt_at = COALESCE(#{nextAttemptAt}, next_attempt_at),
            updated_at = #{now}
        WHERE id = #{id}
        """)
    int updateRunResult(@Param("id") Long id,
                        @Param("status") String status,
                        @Param("progress") Integer progress,
                        @Param("stage") String stage,
                        @Param("errorMsg") String errorMsg,
                        @Param("retryCount") Integer retryCount,
                        @Param("nextAttemptAt") LocalDateTime nextAttemptAt,
                        @Param("lockedUntil") LocalDateTime lockedUntil,
                        @Param("now") LocalDateTime now);
}
