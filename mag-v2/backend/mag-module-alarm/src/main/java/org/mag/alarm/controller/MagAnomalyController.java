package org.mag.alarm.controller;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.mag.alarm.anomaly.AnomalyRuleProperties;
import org.mag.alarm.anomaly.MagAnomalyScanWorker;
import org.mag.common.core.R;
import org.mag.domain.entity.MagAlarm;
import org.mag.domain.mapper.MagAlarmAnomalyMapper;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 服务端磁异常判定：规则说明、手动巡检、异常点查询、命中统计。
 *
 * <p>异常本身仍落在 {@code alarm} 表，读取走既有的 {@code /mag/alarm/list}（支持 rule_code 过滤）；
 * 这里额外提供地图与运维视角的轻量端点。</p>
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/mag/alarm/anomaly")
@ConditionalOnProperty(prefix = "mag.alarm", name = "api-enabled", havingValue = "true", matchIfMissing = true)
public class MagAnomalyController {

    private final AnomalyRuleProperties properties;
    private final MagAnomalyScanWorker worker;
    private final MagAlarmAnomalyMapper mapper;

    /** 当前生效的规则与阈值（前端/运维可据此解释告警口径）。 */
    @GetMapping("/rules")
    public R<Map<String, Object>> rules() {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("enabled", properties.isEnabled());
        out.put("ruleVersion", properties.getRuleVersion());
        out.put("scanIntervalMs", properties.getScanIntervalMs());
        out.put("lookbackMin", properties.getLookbackMin());
        out.put("rules", List.of(
            rule("MAG_AMP", "幅值偏离动态基线",
                "|F-baseline| ≥ " + properties.getMinAmplitudeNt() + " nT 且 ≥ "
                    + properties.getSigmaK() + "σ（基线=滑动中位数，σ=1.4826×MAD，下限 "
                    + properties.getSigmaFloorNt() + " nT），连续 " + properties.getMinConsecutive() + " 帧"),
            rule("MAG_RATE", "磁场变化率超限",
                "|dF/dt| ≥ " + properties.getRateThresholdNtPerSec() + " nT/s，连续 "
                    + properties.getRateMinConsecutive() + " 帧；与幅值事件重叠时不重复报"),
            rule("MAG_GRADIENT", "水平梯度超限",
                "|dF|/距离 ≥ " + properties.getGradientThresholdNtPerM() + " nT/m（仅帧带经纬度时生效）")));
        out.put("corroboration", Map.of(
            "radiusM", properties.getNeighborRadiusM(),
            "timeToleranceSec", properties.getNeighborTimeToleranceSec(),
            "uncorroboratedLevel", properties.getUncorroboratedLevel()));
        out.put("suppressionWindowMin", properties.getSuppressionWindowMin());
        out.put("autoResolveAfterMin", properties.isAutoResolve() ? properties.getResolveAfterMin() : null);
        out.put("stats", worker.stats());
        return R.ok(out);
    }

    /**
     * 手动触发一次巡检。body 可空；{@code {"to":"2026-10-28T15:20:00","lookbackMin":60}}
     * 即对历史窗口回放判定（补数/验证用，不触发自动恢复）。
     */
    @PostMapping("/scan")
    public R<Map<String, Object>> scan(@RequestBody(required = false) Map<String, Object> body) {
        LocalDateTime to = parseTime(body == null ? null : body.get("to"));
        Integer lookback = parseInt(body == null ? null : body.get("lookbackMin"));
        Map<String, Object> result = worker.scan(to, lookback);
        return Boolean.TRUE.equals(result.get("ok")) ? R.ok(result) : R.fail(String.valueOf(result.get("message")));
    }

    /** 异常点（地图/时间轴用）。默认最近 24 小时。 */
    @GetMapping("/points")
    public R<List<MagAlarm>> points(@RequestParam(required = false) String from,
                                    @RequestParam(required = false) String to,
                                    @RequestParam(required = false, defaultValue = "500") int limit) {
        LocalDateTime toTs = from == null && to == null ? LocalDateTime.now() : parseTime(to);
        if (toTs == null) {
            toTs = LocalDateTime.now();
        }
        LocalDateTime fromTs = parseTime(from);
        if (fromTs == null) {
            fromTs = toTs.minusHours(24);
        }
        return R.ok(mapper.selectAnomalies(fromTs, toTs, Math.max(1, Math.min(limit, 5000))));
    }

    /** 规则命中分布（默认最近 24 小时）。 */
    @GetMapping("/stats")
    public R<List<Map<String, Object>>> stats(@RequestParam(required = false, defaultValue = "24") int hours) {
        int h = Math.max(1, Math.min(hours, 24 * 30));
        return R.ok(mapper.countByRule(LocalDateTime.now().minusHours(h)));
    }

    private static Map<String, Object> rule(String code, String name, String expression) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("code", code);
        m.put("name", name);
        m.put("expression", expression);
        return m;
    }

    private static LocalDateTime parseTime(Object v) {
        if (v == null) {
            return null;
        }
        String text = String.valueOf(v).trim();
        if (text.isEmpty() || "null".equals(text)) {
            return null;
        }
        try {
            return LocalDateTime.parse(text);
        } catch (Exception e) {
            return null;
        }
    }

    private static Integer parseInt(Object v) {
        if (v == null) {
            return null;
        }
        if (v instanceof Number n) {
            return n.intValue();
        }
        try {
            return Integer.parseInt(String.valueOf(v).trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
