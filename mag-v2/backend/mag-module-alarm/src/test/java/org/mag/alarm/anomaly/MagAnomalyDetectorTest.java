package org.mag.alarm.anomaly;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 异常判定核心规则回归：持续性、动态基线、变化率去重、多传感器佐证。
 */
class MagAnomalyDetectorTest {

    private static final LocalDateTime T0 = LocalDateTime.of(2026, 11, 3, 10, 0, 0);
    private static final double NORMAL = 48_000.0;

    private final MagAnomalyDetector detector = new MagAnomalyDetector();

    private static AnomalyRuleProperties config() {
        AnomalyRuleProperties cfg = new AnomalyRuleProperties();
        cfg.setMinBaselineSamples(20);
        cfg.setBaselineWindowSec(600);
        cfg.setBaselineGuardSec(30);
        cfg.setBaselineRefreshSec(10);
        cfg.setSigmaFloorNt(1.5);
        cfg.setMinAmplitudeNt(15);
        cfg.setSigmaK(4);
        cfg.setMinConsecutive(3);
        cfg.setMinDurationSec(0);
        cfg.setRateThresholdNtPerSec(20);
        cfg.setRateMinConsecutive(2);
        return cfg;
    }

    private static List<AnomalyCandidate> amp(List<AnomalyCandidate> all) {
        return all.stream().filter(c -> MagAnomalyDetector.RULE_AMPLITUDE.equals(c.ruleCode())).toList();
    }

    @Test
    @DisplayName("持续 5 秒的 60 nT 偏离 → 一条幅值告警，带基线与 σ 证据")
    void detectsSustainedAmplitudeAnomaly() {
        List<MagFrame> frames = new ArrayList<>();
        for (int i = 0; i < 120; i++) {
            double delta = (i >= 90 && i < 95) ? 60.0 : 0.0;
            double v = NORMAL + ((i % 2 == 0) ? 0.5 : -0.5) + delta;
            frames.add(new MagFrame(11L, T0.plusSeconds(i), v, 0.0, 0.0, 0, 30.0, 120.0, 7L));
        }
        List<AnomalyCandidate> out = detector.detect(11L, frames, config());
        List<AnomalyCandidate> amps = amp(out);
        assertEquals(1, amps.size(), "应只产生一条幅值事件，实际: " + out);
        assertEquals(1, out.size(), "同一次事件不应再刷一条变化率告警: " + out);
        AnomalyCandidate c = amps.get(0);
        assertEquals(5, c.samples());
        assertEquals(T0.plusSeconds(90), c.occurredAt());
        assertEquals("critical", c.level(), "60 nT / σ1.5 = 40σ，应直接 critical");
        assertTrue(c.metricValue() >= 59 && c.metricValue() <= 61);
        assertNotNull(c.evidence().get("baselineNt"));
        assertNotNull(c.evidence().get("sigmaNt"));
        assertEquals(11L, c.deviceId());
        assertEquals(30.0, c.lat().doubleValue(), 1e-9);
    }

    @Test
    @DisplayName("1 帧/分钟的低采样率设备，3 帧异常仍能告警（窗口/聚类随采样率自适应）")
    void supportsLowSampleRateDevices() {
        List<MagFrame> frames = new ArrayList<>();
        for (int i = 0; i < 120; i++) {
            double delta = (i >= 90 && i < 93) ? 120.0 : 0.0;
            double v = 54_970 + ((i % 2 == 0) ? 0.6 : -0.6) + delta;
            frames.add(new MagFrame(17L, T0.plusSeconds(i * 60L), v, 0.0, 0.0, 0, null, null, null));
        }
        List<AnomalyCandidate> amps = amp(detector.detect(17L, frames, config()));
        assertEquals(1, amps.size(), "低采样率下 3 帧持续偏离应告警: " + amps);
        assertEquals(3, amps.get(0).samples());
        assertEquals(60, amps.get(0).evidence().get("sampleIntervalSec"));
    }

    @Test
    @DisplayName("单帧毛刺不告警（持续性过滤），也不产生变化率事件")
    void ignoresSingleFrameSpike() {
        List<MagFrame> frames = new ArrayList<>();
        for (int i = 0; i < 120; i++) {
            double delta = (i == 90) ? 200.0 : 0.0;
            frames.add(new MagFrame(12L, T0.plusSeconds(i), NORMAL + delta, 0.0, 0.0, 0, null, null, null));
        }
        assertTrue(detector.detect(12L, frames, config()).isEmpty());
    }

    @Test
    @DisplayName("BAD 质量帧不参与判定")
    void skipsBadQualityFrames() {
        List<MagFrame> frames = new ArrayList<>();
        for (int i = 0; i < 120; i++) {
            double delta = (i >= 90 && i < 95) ? 300.0 : 0.0;
            int quality = (i >= 90 && i < 95) ? 2 : 0;
            frames.add(new MagFrame(13L, T0.plusSeconds(i), NORMAL + delta, 0.0, 0.0, quality, null, null, null));
        }
        assertTrue(detector.detect(13L, frames, config()).isEmpty());
    }

    @Test
    @DisplayName("基线不足（样本太少）时不臆造幅值告警")
    void needsEnoughBaselineSamples() {
        List<MagFrame> frames = new ArrayList<>();
        for (int i = 0; i < 25; i++) {
            double delta = (i >= 20) ? 80.0 : 0.0;
            frames.add(new MagFrame(14L, T0.plusSeconds(i), NORMAL + delta, 0.0, 0.0, 0, null, null, null));
        }
        assertTrue(amp(detector.detect(14L, frames, config())).isEmpty());
    }

    @Test
    @DisplayName("同向持续高变化率 → 一条变化率告警")
    void detectsSustainedRateAnomaly() {
        AnomalyRuleProperties cfg = config();
        cfg.setMinAmplitudeNt(1_000); // 关掉幅值规则，只看变化率
        cfg.setRateThresholdNtPerSec(10);
        List<MagFrame> frames = new ArrayList<>();
        for (int i = 0; i < 120; i++) {
            double delta = (i >= 90) ? Math.min(100, (i - 89) * 20.0) : 0.0;
            frames.add(new MagFrame(15L, T0.plusSeconds(i), NORMAL + delta, 0.0, 0.0, 0, null, null, null));
        }
        List<AnomalyCandidate> out = detector.detect(15L, frames, cfg);
        assertTrue(amp(out).isEmpty());
        assertEquals(1, out.stream().filter(c -> MagAnomalyDetector.RULE_RATE.equals(c.ruleCode())).count(),
            "应只有一条变化率事件: " + out);
    }

    @Test
    @DisplayName("有经纬度时才计算水平梯度")
    void gradientNeedsPosition() {
        AnomalyRuleProperties cfg = config();
        cfg.setGradientThresholdNtPerM(2.0);
        List<MagFrame> frames = new ArrayList<>();
        for (int i = 0; i < 120; i++) {
            double delta = (i >= 90 && i < 95) ? (i - 89) * 8.0 : 0.0;
            // 每秒沿纬度方向移动约 2.8m
            double lat = (i >= 90 && i < 95) ? 30.0 + i * 0.000025 : 30.0 + i * 0.000025;
            frames.add(new MagFrame(16L, T0.plusSeconds(i), NORMAL + delta, 0.0, 0.0, 0, lat, 120.0, null));
        }
        List<AnomalyCandidate> out = detector.detect(16L, frames, cfg);
        assertTrue(out.stream().anyMatch(c -> MagAnomalyDetector.RULE_GRADIENT.equals(c.ruleCode())),
            "带坐标且梯度超限时应产生梯度事件: " + out);
    }

    @Test
    @DisplayName("邻近设备同时命中 → 相互佐证，保留原级别")
    void corroborationKeepsLevel() {
        MagAnomalyScanWorker worker = worker(config());
        AnomalyCandidate a = candidate(21L, 30.0, 120.0, T0, "warning");
        AnomalyCandidate b = candidate(22L, 30.0009, 120.0, T0.plusSeconds(20), "warning"); // ~100m 外
        List<AnomalyCandidate> out = worker.corroborate(List.of(a, b), Map.of());
        assertEquals(2, out.size());
        assertTrue(out.stream().allMatch(AnomalyCandidate::corroborated));
        assertTrue(out.get(0).neighbors().contains(22L));
        assertEquals("warning", out.get(0).level());
    }

    @Test
    @DisplayName("无邻近佐证 → 降级 info；配置 off 则丢弃")
    void uncorroboratedDowngradedOrDropped() {
        MagAnomalyScanWorker worker = worker(config());
        AnomalyCandidate lonely = candidate(23L, 30.0, 120.0, T0, "critical");
        List<AnomalyCandidate> kept = worker.corroborate(List.of(lonely), Map.of());
        assertEquals(1, kept.size());
        assertEquals("info", kept.get(0).level());
        assertFalse(kept.get(0).corroborated());

        AnomalyRuleProperties strict = config();
        strict.setUncorroboratedLevel("off");
        assertTrue(worker(strict).corroborate(List.of(lonely), Map.of()).isEmpty());
    }

    @Test
    @DisplayName("时间窗超出容差的邻近设备不算佐证")
    void distantInTimeDoesNotCorroborate() {
        MagAnomalyScanWorker worker = worker(config());
        AnomalyCandidate a = candidate(24L, 30.0, 120.0, T0, "warning");
        AnomalyCandidate b = candidate(25L, 30.0009, 120.0, T0.plusSeconds(120 + 60), "warning");
        List<AnomalyCandidate> out = worker.corroborate(List.of(a, b), Map.of());
        assertTrue(out.stream().noneMatch(AnomalyCandidate::corroborated));
    }

    @Test
    @DisplayName("抑制窗口键按 15 分钟分桶")
    void dedupeKeyBuckets() {
        AnomalyCandidate c = candidate(26L, 30.0, 120.0, LocalDateTime.of(2026, 11, 3, 10, 7, 30), "warning");
        assertEquals("MAG_AMP|dev26|2026-11-03T10:00", c.dedupeKey(15));
        AnomalyCandidate late = candidate(26L, 30.0, 120.0, LocalDateTime.of(2026, 11, 3, 10, 20, 1), "warning");
        assertEquals("MAG_AMP|dev26|2026-11-03T10:15", late.dedupeKey(15));
    }

    @Test
    @DisplayName("时间字段兼容 ISO/带偏移/空格分隔三种序列化")
    void parsesTimeFormats() {
        assertEquals(LocalDateTime.of(2026, 10, 28, 5, 0),
            MagWindowClient.parseText("2026-10-28T05:00:00"));
        assertEquals(LocalDateTime.of(2026, 10, 28, 5, 0),
            MagWindowClient.parseText("2026-10-28T05:00:00.000+08:00"));
        assertEquals(LocalDateTime.of(2026, 10, 28, 5, 0),
            MagWindowClient.parseText("2026-10-28 05:00:00.0"));
    }

    private static MagAnomalyScanWorker worker(AnomalyRuleProperties cfg) {
        return new MagAnomalyScanWorker(cfg, null, null, null, null);
    }

    private static AnomalyCandidate candidate(long deviceId, Double lat, Double lon,
                                              LocalDateTime at, String level) {
        return new AnomalyCandidate(deviceId, null, MagAnomalyDetector.RULE_AMPLITUDE, "1.0.0",
            level, 40, "nT", at, at.plusSeconds(5), 5, lon, lat, 12, false, List.of(), Map.of());
    }
}
