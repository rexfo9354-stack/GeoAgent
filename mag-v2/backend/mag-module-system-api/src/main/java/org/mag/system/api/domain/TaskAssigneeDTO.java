package org.mag.system.api.domain;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.mag.framework.core.utils.StreamUtils;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.function.Function;

/**
 * 任务受让人
 *
 * @author AprilWind
 */
@Data
@NoArgsConstructor
public class TaskAssigneeDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * 总大小
     */
    private Long total = 0L;

    /**
     * 受让人列表。
     */
    private List<TaskHandler> list;

    /**
     * 创建任务受让人分页结果。
     */
    public TaskAssigneeDTO(Long total, List<TaskHandler> list) {
        this.total = total;
        this.list = list;
    }

    /**
     * 将源列表转换为 TaskHandler 列表
     */
    public static <T> List<TaskHandler> convertToHandlerList(
        Collection<T> sourceCollection,
        Function<T, String> storageId,
        Function<T, String> handlerCode,
        Function<T, String> handlerName,
        Function<T, String> groupName,
        Function<T, LocalDateTime> createTimeMapper) {
        return StreamUtils.toList(sourceCollection, item ->
            new TaskHandler(
                storageId.apply(item),
                handlerCode.apply(item),
                handlerName.apply(item),
                groupName.apply(item),
                createTimeMapper.apply(item)
            )
        );
    }

    /**
     * 任务受让人明细对象。
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TaskHandler {

        /**
         * 主键
         */
        private String storageId;

        /**
         * 权限编码
         */
        private String handlerCode;

        /**
         * 权限名称
         */
        private String handlerName;

        /**
         * 权限分组
         */
        private String groupName;

        /**
         * 创建时间
         */
        private LocalDateTime createTime;
    }

}
