package org.mag.alarm.anomaly;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.mag.domain.mapper.MagAlarmAnomalyMapper;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;

/**
 * 服务端磁异常巡检：定时从流服务拉取最近磁测窗口 → 逐设备判定 → 多传感器联合校验 → 落告警表。
 *
 * <p>为什么放在告警服务而不是 ingest 路径上：判定要跨设备、跨时间窗做佐证，且必须对
 * 「已经落库的数据」生效——不依赖 ingest 是 memory 还是 outbox 模式，重启、补数、回放都能重新判。</p>
 *
 * <p>多传感器联合校验：同一条异常若在 {@code neighborRadiusM} 内、{@code neighborTimeToleranceSec}
 * 时窗里还有别的设备同时命中，判为相互佐证（critical/warning 保留）；只有单节点命中的，
 * 按 {@code uncorroboratedLevel} 降级为 info 或丢弃。这一步是「过车/电缆干扰」与
 * 「真实区域异常」最主要的区分手段。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "mag.alarm.anomaly", name = "enabled", havingValue = "true", matchIfMissing = true)
public class MagAnomalyScanWorker {

    private final AnomalyRuleProperties cfg;
    private final MagWindowClient window;
    private final MagAnomalyDetector detector;
    private final MagAnomalyWriter writer;
    private final MagAlarmAnomalyMapper mapper;

    private final AtomicBoolean running = new AtomicBoolean(false);
    private final AtomicLong scans = new AtomicLong();
    private final AtomicLong failures = new AtomicLong();
    private final AtomicLong framesSeen = new AtomicLong();
    private final AtomicLong candidatesSeen = new AtomicLong();
    private final AtomicLong insertedTotal = new AtomicLong();
    private final AtomicLong mergedTotal = new AtomicLong();

    private volatile LocalDateTime lastScanAt;
    private volatile Map<String, Object> lastResult = Map.of();

    @Scheduled(fixedDelayString = "${mag.alarm.anomaly.scan-interval-ms:60000}",
        initialDelayString = "${mag.alarm.anomaly.initial-delay-ms:30000}")
    public void scheduledScan() {
        scan(null, null);
    }

    /**
     * 执行一次巡检。
     *
     * @param to          截止时间；null = 当前时间。传历史时间即「回放判定」，用于补数与验证
     * @param lookbackMin 回看分钟；null = 配置默认
     */
    public Map<String, Object> scan(LocalDateTime to, Integer lookbackMin) {
        if (!running.compareAndSet(false, true)) {
            return Map.of("ok", false, "message", "上一次巡检仍在执行");
        }
        long startedMs = System.currentTimeMillis();
        LocalDateTime toTs = to != null ? to : LocalDateTime.now();
        int minutes = lookbackMin == null ? cfg.getLookbackMin() : Math.max(1, Math.min(lookbackMin, 24 * 60));
        LocalDateTime fromTs = toTs.minusMinutes(minutes);
        try {
            List<MagFrame> frames = window.fetchFrames(fromTs, toTs, cfg.getMaxFramesPerScan());
            boolean truncated = frames.size() >= cfg.getMaxFramesPerScan();
            framesSeen.addAndGet(frames.size());

            Map<Long, List<MagFrame>> byDevice = frames.stream()
                .collect(Collectors.groupingBy(MagFrame::deviceId));
            List<MagFrame> busiestFirst = byDevice.entrySet().stream()
                .sorted(Comparator.comparingInt((Map.Entry<Long, List<MagFrame>> e) -> e.getValue().size()).reversed())
                .limit(Math.max(1, cfg.getMaxDevicesPerScan()))
                .flatMap(e -> e.getValue().stream())
                .toList();
            Map<Long, List<MagFrame>> limited = busiestFirst.stream()
                .collect(Collectors.groupingBy(MagFrame::deviceId));

            List<AnomalyCandidate> raw = new ArrayList<>();
            for (Map.Entry<Long, List<MagFrame>> e : limited.entrySet()) {
                try {
                    raw.addAll(detector.detect(e.getKey(), e.getValue(), cfg));
                } catch (Exception ex) {
                    log.warn("设备 {} 异常判定失败: {}", e.getKey(), ex.getMessage());
                }
            }
            candidatesSeen.addAndGet(raw.size());

            List<AnomalyCandidate> checked = corroborate(raw, window.fetchLatestPositions());
            MagAnomalyWriter.WriteResult result = writer.save(checked, cfg.getSuppressionWindowMin());
            insertedTotal.addAndGet(result.inserted());
            mergedTotal.addAndGet(result.merged());

            int resolved = 0;
            if (cfg.isAutoResolve() && to == null) {
                LocalDateTime now = LocalDateTime.now();
                resolved = mapper.resolveStale(now.minusMinutes(cfg.getResolveAfterMin()), now);
            }

            scans.incrementAndGet();
            lastScanAt = toTs;
            Map<String, Object> summary = new LinkedHashMap<>();
            summary.put("ok", true);
            summary.put("from", fromTs.toString());
            summary.put("to", toTs.toString());
            summary.put("frames", frames.size());
            summary.put("devices", limited.size());
            summary.put("truncated", truncated);
            summary.put("candidates", raw.size());
            summary.put("kept", checked.size());
            summary.put("suppressed", raw.size() - checked.size());
            summary.put("inserted", result.inserted());
            summary.put("merged", result.merged());
            summary.put("failed", result.skipped());
            summary.put("resolved", resolved);
            summary.put("ruleVersion", cfg.getRuleVersion());
            summary.put("elapsedMs", System.currentTimeMillis() - startedMs);
            lastResult = summary;
            log.info("磁异常巡检: {} 帧/{} 设备 → 候选 {}，留存 {}（新增 {}、合并 {}、失败 {}），自动恢复 {}，耗时 {}ms",
                frames.size(), limited.size(), raw.size(), checked.size(), result.inserted(),
                result.merged(), result.skipped(), resolved, summary.get("elapsedMs"));
            return summary;
        } catch (Exception e) {
            failures.incrementAndGet();
            log.warn("磁异常巡检失败（{}~{}）: {}", fromTs, toTs, e.getMessage());
            Map<String, Object> failed = new LinkedHashMap<>();
            failed.put("ok", false);
            failed.put("message", e.getMessage());
            failed.put("from", fromTs.toString());
            failed.put("to", toTs.toString());
            lastResult = failed;
            return failed;
        } finally {
            running.set(false);
        }
    }

    /**
     * 多传感器联合校验：同规则（或幅值/变化率互认）在时空窗内互相佐证时才保留原级别。
     */
    List<AnomalyCandidate> corroborate(List<AnomalyCandidate> candidates, Map<Long, double[]> positions) {
        if (candidates.isEmpty()) {
            return List.of();
        }
        List<AnomalyCandidate> located = new ArrayList<>(candidates.size());
        for (AnomalyCandidate c : candidates) {
            if (c.lat() != null && c.lon() != null) {
                located.add(c);
                continue;
            }
            double[] pos = positions == null ? null : positions.get(c.deviceId());
            located.add(pos != null ? c.withPosition(pos[1], pos[0]) : c);
        }
        List<AnomalyCandidate> out = new ArrayList<>(located.size());
        for (AnomalyCandidate c : located) {
            List<Long> neighbors = new ArrayList<>();
            if (c.lat() != null && c.lon() != null) {
                for (AnomalyCandidate other : located) {
                    if (other.deviceId() == c.deviceId() || other.lat() == null || other.lon() == null) {
                        continue;
                    }
                    if (!sameSignal(c.ruleCode(), other.ruleCode())) {
                        continue;
                    }
                    long dt = Math.abs(Duration.between(c.occurredAt(), other.occurredAt()).getSeconds());
                    if (dt > cfg.getNeighborTimeToleranceSec()) {
                        continue;
                    }
                    double d = AnomalyGeo.haversineM(c.lat(), c.lon(), other.lat(), other.lon());
                    if (d >= 0 && d <= cfg.getNeighborRadiusM() && !neighbors.contains(other.deviceId())) {
                        neighbors.add(other.deviceId());
                    }
                }
            }
            AnomalyCandidate decided = c.withCorroboration(!neighbors.isEmpty(), neighbors,
                cfg.getUncorroboratedLevel());
            if (decided != null) {
                out.add(decided);
            }
        }
        return out;
    }

    /** 幅值与变化率互为佐证（同一物理事件的不同表征）；梯度只与梯度互证。 */
    private static boolean sameSignal(String a, String b) {
        if (a == null || b == null) {
            return false;
        }
        if (a.equals(b)) {
            return true;
        }
        return !MagAnomalyDetector.RULE_GRADIENT.equals(a) && !MagAnomalyDetector.RULE_GRADIENT.equals(b);
    }

    public Map<String, Object> stats() {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("enabled", cfg.isEnabled());
        out.put("ruleVersion", cfg.getRuleVersion());
        out.put("scans", scans.get());
        out.put("failures", failures.get());
        out.put("framesSeen", framesSeen.get());
        out.put("candidatesSeen", candidatesSeen.get());
        out.put("inserted", insertedTotal.get());
        out.put("merged", mergedTotal.get());
        out.put("lastScanAt", lastScanAt == null ? null : lastScanAt.toString());
        out.put("lastResult", lastResult);
        return out;
    }
}
