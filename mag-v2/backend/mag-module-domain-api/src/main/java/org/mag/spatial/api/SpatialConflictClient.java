package org.mag.spatial.api;

import java.util.List;

/**
 * 禁飞区检查。空间进程内算，任务进程改为调 mag-spatial-service。
 */
public interface SpatialConflictClient {

    boolean routeHasNfzConflict(Long projectId, List<double[]> route);
}
