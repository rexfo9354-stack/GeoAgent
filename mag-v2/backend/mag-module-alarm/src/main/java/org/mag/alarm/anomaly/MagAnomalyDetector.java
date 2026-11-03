package org.mag.alarm.anomaly;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 磁异常检测核心（纯计算，不依赖 Spring / DB）。
 *
 * <p>解决的问题：此前 ΔT 只在浏览器里算，异常判定靠人眼看色面，干扰（过车、电缆、钢结构）
 * 与真实目标无法区分，也无从回溯。这里把判定下沉到服务端，用三条互补规则 + 稳健统计：</p>
 *
 * <ol>
 *   <li>{@link #RULE_AMPLITUDE} 幅值偏离：相对该设备<b>自身历史中位数基线</b>的偏离，
 *       用 1.4826×MAD 作稳健 σ 归一化（σ 有下限），要求连续多帧成立——单帧毛刺不报。
 *       动态基线的好处是随日变/温漂缓慢移动，不会像固定阈值那样整体漂移后失效。</li>
 *   <li>{@link #RULE_RATE} 变化率：|dF/dt| 超限，抓过车、开关柜这类瞬态干扰。与幅值簇重叠时
 *       只保留幅值告警，避免同一次事件刷两条。</li>
 *   <li>{@link #RULE_GRADIENT} 水平梯度：帧带经纬度时算 |dF|/距离，梯度极值对应磁性体边界。
 *       没有坐标就跳过（不臆造）。</li>
 * </ol>
 *
 * <p>多传感器联合校验不在这里做——它需要跨设备信息，由 {@link MagAnomalyScanWorker} 统一施加。</p>
 */
@Slf4j
@Component
public class MagAnomalyDetector {

    public static final String RULE_AMPLITUDE = "MAG_AMP";
    public static final String RULE_RATE = "MAG_RATE";
    public static final String RULE_GRADIENT = "MAG_GRADIENT";

    /** 逐设备检测；frames 未排序也可以（内部会排）。 */
    public List<AnomalyCandidate> detect(long deviceId, List<MagFrame> frames, AnomalyRuleProperties cfg) {
        if (frames == null || frames.isEmpty() || cfg == null) {
            return List.of();
        }
        List<Pt> pts = new ArrayList<>(frames.size());
        boolean partialField = false;
        for (MagFrame f : frames) {
            if (f == null || f.ts() == null || f.bad()) {
                continue;
            }
            Double v = f.field();
            if (v == null || !Double.isFinite(v)) {
                continue;
            }
            partialField |= f.partial();
            pts.add(new Pt(v, f.ts(), f.ts().toEpochSecond(ZoneOffset.UTC),
                f.lat(), f.lon(), f.missionId()));
        }
        pts.sort((a, b) -> Long.compare(a.sec, b.sec));
        if (pts.size() < Math.max(3, cfg.getMinBaselineSamples() / 2)) {
            return List.of();
        }

        List<AnomalyCandidate> out = new ArrayList<>();
        int n = pts.size();

        // 采样节奏自适应：1 Hz 无人机与 1 帧/分钟的地面站不能共用同一套窗口/聚类间隔，
        // 否则低采样率设备会永远凑不满「连续 3 帧」而完全静默。
        int sampleIntervalSec = medianIntervalSec(pts);
        int windowSec = Math.max(cfg.getBaselineWindowSec(), (cfg.getMinBaselineSamples() + 5) * sampleIntervalSec);
        int guardSec = Math.max(cfg.getBaselineGuardSec(), sampleIntervalSec);
        int gapSec = Math.max(cfg.getClusterGapSec(), (int) Math.ceil(sampleIntervalSec * 2.5));

        double[] baseline = new double[n];
        double[] sigma = new double[n];
        double[] mad = new double[n];
        boolean[] baselineOk = new boolean[n];
        computeBaselines(pts, cfg, windowSec, guardSec, baseline, sigma, mad, baselineOk);

        double[] dev = new double[n];
        double[] score = new double[n];
        boolean[] ampHit = new boolean[n];
        for (int i = 0; i < n; i++) {
            if (!baselineOk[i]) {
                continue;
            }
            dev[i] = pts.get(i).f - baseline[i];
            score[i] = Math.abs(dev[i]) / Math.max(sigma[i], cfg.getSigmaFloorNt());
            ampHit[i] = score[i] >= cfg.getSigmaK() && Math.abs(dev[i]) >= cfg.getMinAmplitudeNt();
        }

        double[] absDev = new double[n];
        for (int i = 0; i < n; i++) {
            absDev[i] = Math.abs(dev[i]);
        }
        List<Cluster> ampClusters = clusters(ampHit, absDev, pts, gapSec,
            cfg.getMinConsecutive(), cfg.getMinDurationSec());
        for (Cluster c : ampClusters) {
            int peak = c.peakIndex;
            String level = (score[peak] >= cfg.getCriticalSigmaK()
                || Math.abs(dev[peak]) >= cfg.getCriticalAmplitudeNt()) ? "critical" : "warning";
            Map<String, Object> ev = baseEvidence(cfg, RULE_AMPLITUDE, pts, c, partialField, sampleIntervalSec);
            ev.put("baselineNt", round(baseline[peak]));
            ev.put("sigmaNt", round(sigma[peak]));
            ev.put("madNt", round(mad[peak]));
            ev.put("deviationNt", round(dev[peak]));
            ev.put("direction", dev[peak] >= 0 ? "up" : "down");
            ev.put("score", round(score[peak]));
            ev.put("thresholds", Map.of(
                "sigmaK", cfg.getSigmaK(),
                "minAmplitudeNt", cfg.getMinAmplitudeNt(),
                "criticalSigmaK", cfg.getCriticalSigmaK(),
                "criticalAmplitudeNt", cfg.getCriticalAmplitudeNt(),
                "baselineWindowSec", windowSec,
                "effectiveClusterGapSec", gapSec));
            out.add(new AnomalyCandidate(deviceId, pts.get(peak).missionId, RULE_AMPLITUDE,
                cfg.getRuleVersion(), level, Math.abs(dev[peak]), "nT",
                pts.get(c.start).ts, pts.get(c.end).ts, c.end - c.start + 1,
                c.avgLon(), c.avgLat(), score[peak], false, List.of(), ev));
        }

        // 变化率：要求「同向且连续」的高变化率——单帧毛刺是「猛升+猛降」，方向相反不计入，
        // 这样既能抓住过车/电缆引起的持续爬升或持续跌落，又不会被孤立跳变骗到。
        double[] rate = new double[n];
        boolean[] rateHit = new boolean[n];
        for (int i = 1; i < n; i++) {
            long dt = pts.get(i).sec - pts.get(i - 1).sec;
            if (dt <= 0 || dt > cfg.getRateMaxGapSec()) {
                continue;
            }
            rate[i] = (pts.get(i).f - pts.get(i - 1).f) / dt;
            boolean strong = Math.abs(rate[i]) >= cfg.getRateThresholdNtPerSec();
            boolean sameDirection = i >= 2
                && Math.abs(rate[i - 1]) >= cfg.getRateThresholdNtPerSec()
                && Math.signum(rate[i]) == Math.signum(rate[i - 1]);
            rateHit[i] = strong && sameDirection;
        }
        double[] absRate = new double[n];
        for (int i = 0; i < n; i++) {
            absRate[i] = Math.abs(rate[i]);
        }
        List<Cluster> rateClusters = clusters(rateHit, absRate, pts, gapSec,
            cfg.getRateMinConsecutive(), 0);
        for (Cluster c : rateClusters) {
            if (overlaps(c, ampClusters)) {
                continue;
            }
            int peak = c.peakIndex;
            double peakRate = Math.abs(rate[peak]);
            String level = peakRate >= cfg.getRateThresholdNtPerSec() * 2 ? "critical" : "warning";
            Map<String, Object> ev = baseEvidence(cfg, RULE_RATE, pts, c, partialField, sampleIntervalSec);
            ev.put("rateNtPerSec", round(rate[peak]));
            ev.put("peakAbsRateNtPerSec", round(peakRate));
            ev.put("thresholds", Map.of(
                "rateThresholdNtPerSec", cfg.getRateThresholdNtPerSec(),
                "rateMinConsecutive", cfg.getRateMinConsecutive()));
            out.add(new AnomalyCandidate(deviceId, pts.get(peak).missionId, RULE_RATE,
                cfg.getRuleVersion(), level, peakRate, "nT/s",
                pts.get(max(0, c.start - 1)).ts, pts.get(c.end).ts, c.end - c.start + 1,
                c.avgLon(), c.avgLat(), peakRate, false, List.of(), ev));
        }

        // 水平梯度：只在有坐标时算
        double[] grad = new double[n];
        boolean[] gradHit = new boolean[n];
        boolean anyGradient = false;
        for (int i = 1; i < n; i++) {
            Pt a = pts.get(i - 1);
            Pt b = pts.get(i);
            double d = AnomalyGeo.haversineM(a.lat, a.lon, b.lat, b.lon);
            if (d < cfg.getGradientMinDistanceM() || d > cfg.getGradientMaxDistanceM()) {
                continue;
            }
            grad[i] = Math.abs(b.f - a.f) / d;
            gradHit[i] = grad[i] >= cfg.getGradientThresholdNtPerM();
            anyGradient |= gradHit[i];
        }
        if (anyGradient) {
            List<Cluster> gradClusters = clusters(gradHit, grad, pts, gapSec,
                cfg.getRateMinConsecutive(), 0);
            for (Cluster c : gradClusters) {
                int peak = c.peakIndex;
                String level = grad[peak] >= cfg.getGradientThresholdNtPerM() * 2 ? "critical" : "warning";
                Map<String, Object> ev = baseEvidence(cfg, RULE_GRADIENT, pts, c, partialField, sampleIntervalSec);
                ev.put("gradientNtPerM", round(grad[peak]));
                ev.put("thresholds", Map.of(
                    "gradientThresholdNtPerM", cfg.getGradientThresholdNtPerM(),
                    "gradientMinDistanceM", cfg.getGradientMinDistanceM()));
                out.add(new AnomalyCandidate(deviceId, pts.get(peak).missionId, RULE_GRADIENT,
                    cfg.getRuleVersion(), level, grad[peak], "nT/m",
                    pts.get(max(0, c.start - 1)).ts, pts.get(c.end).ts, c.end - c.start + 1,
                    c.avgLon(), c.avgLat(), grad[peak], false, List.of(), ev));
            }
        }
        return out;
    }

    /**
     * 动态基线：以滑块窗口内的中位数/中位绝对偏差为基线，按 {@code baselineRefreshSec} 粒度重算。
     * 保护间隔把当前时刻前 guardSec 的样本排除，避免异常本身抬高基线。
     */
    private void computeBaselines(List<Pt> pts, AnomalyRuleProperties cfg, int windowSec, int guardSec,
                                  double[] baseline, double[] sigma, double[] mad, boolean[] ok) {
        int n = pts.size();
        int w = Math.max(60, windowSec);
        int g = Math.max(0, guardSec);
        int refreshSec = Math.max(5, cfg.getBaselineRefreshSec());
        long bucket = Long.MIN_VALUE;
        double curBase = 0;
        double curSigma = 0;
        double curMad = 0;
        boolean curOk = false;
        for (int i = 0; i < n; i++) {
            long t = pts.get(i).sec;
            long b = t / refreshSec;
            if (b != bucket) {
                bucket = b;
                long from = t - w;
                long to = t - g;
                List<Double> vals = new ArrayList<>();
                for (int j = i; j >= 0; j--) {
                    long tj = pts.get(j).sec;
                    if (tj < from) {
                        break;
                    }
                    if (tj <= to) {
                        vals.add(pts.get(j).f);
                    }
                }
                if (vals.size() >= cfg.getMinBaselineSamples()) {
                    double[] arr = new double[vals.size()];
                    for (int k = 0; k < arr.length; k++) {
                        arr[k] = vals.get(k);
                    }
                    Arrays.sort(arr);
                    curBase = median(arr);
                    double[] abs = new double[arr.length];
                    for (int k = 0; k < arr.length; k++) {
                        abs[k] = Math.abs(arr[k] - curBase);
                    }
                    Arrays.sort(abs);
                    curMad = median(abs);
                    curSigma = Math.max(1.4826 * curMad, cfg.getSigmaFloorNt());
                    curOk = true;
                } else {
                    curOk = false;
                }
            }
            baseline[i] = curBase;
            sigma[i] = curSigma;
            mad[i] = curMad;
            ok[i] = curOk;
        }
    }

    private static Map<String, Object> baseEvidence(AnomalyRuleProperties cfg, String rule,
                                                    List<Pt> pts, Cluster c, boolean partialField,
                                                    int sampleIntervalSec) {
        Map<String, Object> ev = new LinkedHashMap<>();
        ev.put("rule", rule);
        ev.put("ruleVersion", cfg.getRuleVersion());
        ev.put("samples", c.end - c.start + 1);
        ev.put("startAt", pts.get(c.start).ts.toString());
        ev.put("endAt", pts.get(c.end).ts.toString());
        ev.put("durationSec", pts.get(c.end).sec - pts.get(c.start).sec);
        ev.put("sampleIntervalSec", sampleIntervalSec);
        ev.put("partialField", partialField);
        return ev;
    }

    /** 相邻帧间隔的中位数（秒），用于让窗口/聚类间隔随采样率自适应。 */
    private static int medianIntervalSec(List<Pt> pts) {
        if (pts.size() < 2) {
            return 1;
        }
        long[] dts = new long[pts.size() - 1];
        int k = 0;
        for (int i = 1; i < pts.size(); i++) {
            long dt = pts.get(i).sec - pts.get(i - 1).sec;
            if (dt > 0) {
                dts[k++] = dt;
            }
        }
        if (k == 0) {
            return 1;
        }
        long[] valid = Arrays.copyOf(dts, k);
        Arrays.sort(valid);
        return (int) Math.max(1, valid[valid.length / 2]);
    }

    /** 连续命中聚成事件；允许 {@code gapSec} 内的抖动。峰值按 {@code magnitude} 取。 */
    private static List<Cluster> clusters(boolean[] hit, double[] magnitude, List<Pt> pts, int gapSec,
                                          int minCount, int minSpanSec) {
        List<Cluster> out = new ArrayList<>();
        int i = 0;
        int n = hit.length;
        while (i < n) {
            if (!hit[i]) {
                i++;
                continue;
            }
            int start = i;
            int end = i;
            while (end + 1 < n) {
                int next = end + 1;
                while (next < n && !hit[next]) {
                    next++;
                }
                if (next >= n || pts.get(next).sec - pts.get(end).sec > gapSec) {
                    break;
                }
                end = next;
            }
            int peak = start;
            double peakAbs = -Double.MAX_VALUE;
            int count = 0;
            double latSum = 0;
            double lonSum = 0;
            int posCount = 0;
            for (int k = start; k <= end; k++) {
                if (!hit[k]) {
                    continue;
                }
                count++;
                double abs = Math.abs(magnitude[k]);
                if (abs > peakAbs) {
                    peakAbs = abs;
                    peak = k;
                }
                if (pts.get(k).lat != null && pts.get(k).lon != null) {
                    latSum += pts.get(k).lat;
                    lonSum += pts.get(k).lon;
                    posCount++;
                }
            }
            int span = (int) (pts.get(end).sec - pts.get(start).sec);
            if (count >= minCount || (minSpanSec > 0 && span >= minSpanSec)) {
                out.add(new Cluster(start, end, peak,
                    posCount > 0 ? latSum / posCount : null,
                    posCount > 0 ? lonSum / posCount : null));
            }
            i = end + 1;
        }
        return out;
    }

    private static boolean overlaps(Cluster a, List<Cluster> others) {
        for (Cluster b : others) {
            if (a.start <= b.end && b.start <= a.end) {
                return true;
            }
        }
        return false;
    }

    private static int max(int a, int b) {
        return Math.max(a, b);
    }

    static double median(double[] sorted) {
        int n = sorted.length;
        if (n == 0) {
            return 0;
        }
        if ((n & 1) == 1) {
            return sorted[n / 2];
        }
        return (sorted[n / 2 - 1] + sorted[n / 2]) / 2.0;
    }

    private static double round(double v) {
        return Math.round(v * 1000.0) / 1000.0;
    }

    private static final class Pt {
        final double f;
        final LocalDateTime ts;
        final long sec;
        final Double lat;
        final Double lon;
        final Long missionId;

        Pt(double f, LocalDateTime ts, long sec, Double lat, Double lon, Long missionId) {
            this.f = f;
            this.ts = ts;
            this.sec = sec;
            this.lat = lat;
            this.lon = lon;
            this.missionId = missionId;
        }
    }

    private static final class Cluster {
        final int start;
        final int end;
        final int peakIndex;
        final Double avgLat;
        final Double avgLon;

        Cluster(int start, int end, int peakIndex, Double avgLat, Double avgLon) {
            this.start = start;
            this.end = end;
            this.peakIndex = peakIndex;
            this.avgLat = avgLat;
            this.avgLon = avgLon;
        }

        Double avgLat() {
            return avgLat;
        }

        Double avgLon() {
            return avgLon;
        }
    }
}
