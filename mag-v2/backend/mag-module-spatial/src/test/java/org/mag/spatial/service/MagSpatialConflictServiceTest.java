package org.mag.spatial.service;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 任务空域 3D 冲突判定核心规则单测（不依赖 Spring 上下文）。
 */
class MagSpatialConflictServiceTest {

    private static BigDecimal bd(double v) {
        return BigDecimal.valueOf(v);
    }

    @Test
    void probeInsideZoneVerticalRange() {
        // 航线 80~120m，空域 0~200m → 重叠
        assertTrue(MagSpatialConflictService.verticalOverlap(80.0, 120.0, bd(0), bd(200)));
    }

    @Test
    void probeAboveZoneCeiling() {
        // 航线 300m 以上，空域限高 200m → 不冲突（2D 旧逻辑会误报）
        assertFalse(MagSpatialConflictService.verticalOverlap(300.0, 400.0, bd(0), bd(200)));
    }

    @Test
    void probeBelowZoneFloor() {
        // 航线 0~50m，空域 100m 起步 → 不冲突
        assertFalse(MagSpatialConflictService.verticalOverlap(0.0, 50.0, bd(100), null));
    }

    @Test
    void touchingBoundariesDoNotOverlap() {
        // 航线顶到空域下沿（120 == 120）→ 边界相切不算冲突
        assertFalse(MagSpatialConflictService.verticalOverlap(80.0, 120.0, bd(120), bd(300)));
    }

    @Test
    void unboundedZoneCatchesAllAbove() {
        // 空域只给下限 100m（无限高），航线 300~400m → 冲突
        assertTrue(MagSpatialConflictService.verticalOverlap(300.0, 400.0, bd(100), null));
    }

    @Test
    void probeCeilingOnly() {
        // 请求只给上限 90m（无人机限高），空域 0~200m → 冲突
        assertTrue(MagSpatialConflictService.verticalOverlap(null, 90.0, bd(0), bd(200)));
        // 空域从 100m 起步 → 不冲突
        assertFalse(MagSpatialConflictService.verticalOverlap(null, 90.0, bd(100), null));
    }

    @Test
    void nullProbeBoundsFallbackTo2D() {
        // 双方都无高度信息 → 恒视为重叠（兼容旧 2D 语义）
        assertTrue(MagSpatialConflictService.verticalOverlap(null, null, null, null));
    }

    @Test
    void pointInPolygonBasic() {
        List<double[]> square = List.of(
            new double[] { 116.0, 39.0 },
            new double[] { 117.0, 39.0 },
            new double[] { 117.0, 40.0 },
            new double[] { 116.0, 40.0 });
        assertTrue(MagSpatialConflictService.pointInPolygon(116.5, 39.5, square));
        assertFalse(MagSpatialConflictService.pointInPolygon(118.0, 39.5, square));
        assertFalse(MagSpatialConflictService.pointInPolygon(116.5, 41.0, square));
    }
}
