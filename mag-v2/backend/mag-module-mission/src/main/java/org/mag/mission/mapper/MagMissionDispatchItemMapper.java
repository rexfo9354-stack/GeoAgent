package org.mag.mission.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;
import org.mag.mission.entity.MagMissionDispatchItem;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 任务下发投递记录 Mapper（唯一写入方：任务模块）。
 */
@Mapper
public interface MagMissionDispatchItemMapper extends BaseMapper<MagMissionDispatchItem> {

    @Select("""
        SELECT * FROM mission_dispatch_item
        WHERE status IN ('PENDING', 'GATEWAY_ACCEPTED')
          AND next_attempt_at <= #{now} AND expire_at > #{now}
        ORDER BY id
        LIMIT #{limit}
        """)
    List<MagMissionDispatchItem> selectDue(@Param("now") LocalDateTime now, @Param("limit") int limit);

    /**
     * 认领一条待处理投递（行级 CAS 租约）：仅当记录仍处于读取时的状态与调度时间才更新，
     * 返回 1 的副本获得本轮投递权，其它副本返回 0 直接跳过。租约到期未回写结果则可被重新认领。
     */
    @Update("""
        UPDATE mission_dispatch_item
        SET next_attempt_at = #{leaseUntil}, updated_at = #{now}
        WHERE id = #{id} AND status = #{status} AND next_attempt_at = #{observedNext}
        """)
    int claim(@Param("id") Long id, @Param("status") String status,
              @Param("observedNext") LocalDateTime observedNext,
              @Param("leaseUntil") LocalDateTime leaseUntil, @Param("now") LocalDateTime now);

    /**
     * 推进投递状态。next_attempt_at / dispatched_at / last_error 传 null 表示“保持原值”
     * （成功与终态不改调度时间；next_attempt_at 列 NOT NULL，直接写 null 会抛约束异常并
     * 导致 worker 无限重投同一条）。
     */
    @Update("""
        UPDATE mission_dispatch_item
        SET status = #{status}, retry_count = #{retryCount},
            next_attempt_at = COALESCE(#{nextAttemptAt}, next_attempt_at),
            dispatched_at = COALESCE(#{dispatchedAt}, dispatched_at),
            last_error = COALESCE(#{lastError}, last_error), updated_at = #{now}
        WHERE id = #{id} AND status <> 'ACKED'
        """)
    int updateProgress(@Param("id") Long id, @Param("status") String status,
                       @Param("retryCount") Integer retryCount, @Param("nextAttemptAt") LocalDateTime nextAttemptAt,
                       @Param("dispatchedAt") LocalDateTime dispatchedAt, @Param("lastError") String lastError,
                       @Param("now") LocalDateTime now);
}
