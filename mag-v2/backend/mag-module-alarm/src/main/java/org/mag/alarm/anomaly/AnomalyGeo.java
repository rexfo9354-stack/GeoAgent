package org.mag.alarm.anomaly;

/** 球面距离工具：梯度计算与多传感器邻近校验共用。 */
public final class AnomalyGeo {

    private static final double EARTH_RADIUS_M = 6_371_008.8;

    private AnomalyGeo() {
    }

    /** 两点间大圆距离（米）；任一坐标为空返回 -1。 */
    public static double haversineM(Double lat1, Double lon1, Double lat2, Double lon2) {
        if (lat1 == null || lon1 == null || lat2 == null || lon2 == null) {
            return -1;
        }
        double p1 = Math.toRadians(lat1);
        double p2 = Math.toRadians(lat2);
        double dp = p2 - p1;
        double dl = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dp / 2) * Math.sin(dp / 2)
            + Math.cos(p1) * Math.cos(p2) * Math.sin(dl / 2) * Math.sin(dl / 2);
        return 2 * EARTH_RADIUS_M * Math.asin(Math.min(1, Math.sqrt(a)));
    }
}
