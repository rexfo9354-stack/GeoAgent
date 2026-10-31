package org.mag.spatial.infra;

import java.util.List;
import java.util.Map;

/** 航迹点来源。空间进程不读 imu_gnss，由遥测进程提供。 */
public interface PostgisTrackSource {

    List<Map<String, Object>> loadTrackPoints();
}
