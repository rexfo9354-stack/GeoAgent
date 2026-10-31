package org.mag.spatial.api;

import org.mag.spatial.entity.MagCoverageCell;
import org.mag.spatial.entity.MagNavResult;
import org.mag.spatial.entity.MagSpatialObject;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 空间域对外查询门面。
 */
public interface MagSpatialQueryService {

    List<MagSpatialObject> listRecent(int limit);

    List<MagSpatialObject> listActiveByProject(Long projectId, int limit);

    List<MagCoverageCell> listCoverageCells(int limit);

    /** 指定磁图产品的全部覆盖格点（分析页按项目聚合覆盖率的真实数据源）。 */
    List<MagCoverageCell> listCoverageCellsByMapIds(Collection<Long> magMapIds);

    long countNavByTaskId(Long taskId);

    List<MagNavResult> listNavByTask(Long taskId, LocalDateTime from, LocalDateTime to, int limit);

    /** 各任务航迹点统计（taskId/pointCount/minTs/maxTs）。 */
    List<Map<String, Object>> listNavTaskStats();
}
