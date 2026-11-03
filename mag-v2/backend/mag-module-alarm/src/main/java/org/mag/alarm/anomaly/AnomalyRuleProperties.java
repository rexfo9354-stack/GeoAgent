package org.mag.alarm.anomaly;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 磁异常服务端判定参数。
 *
 * <p>全部阈值都在这里显式声明，判定时把「当时用的阈值」连同结果一起写进 {@code alarm.evidence}，
 * 配合 {@code rule_version} 可回溯某条告警是按哪套参数判出来的。</p>
 *
 * <p>参数含义：</p>
 * <ul>
 *   <li>{@code baselineWindowSec}/{@code baselineGuardSec}：动态基线窗口与保护间隔。基线取该设备
 *       历史窗口内总场的中位数（抗尖峰），保护间隔避免当前异常污染基线。</li>
 *   <li>{@code sigmaK}：偏离多少个稳健标准差（1.4826×MAD）才判为候选；{@code sigmaFloorNt}
 *       防止静默段 σ 趋零导致虚假高分。</li>
 *   <li>{@code minAmplitudeNt}：绝对幅值下限，杜绝「σ 很小但只看噪声」的误报。</li>
 *   <li>{@code minConsecutive}/{@code minDurationSec}：持续性要求，单帧毛刺不告警。</li>
 *   <li>{@code rateThresholdNtPerSec}：变化率阈值，抓车辆/电缆等瞬态干扰。</li>
 *   <li>{@code gradientThresholdNtPerM}：水平梯度阈值，仅在帧带经纬度时生效。</li>
 *   <li>{@code neighborRadiusM}/{@code neighborTimeToleranceSec}：多传感器联合校验的空间/时间窗。</li>
 * </ul>
 */
@Data
@Component
@ConfigurationProperties(prefix = "mag.alarm.anomaly")
public class AnomalyRuleProperties {

    /** 是否启用服务端异常判定 */
    private boolean enabled = true;
    /** 规则版本，写进每条告警 */
    private String ruleVersion = "1.0.0";
    /** 定时扫描间隔（毫秒） */
    private long scanIntervalMs = 60_000L;
    /** 启动后首次扫描延迟（毫秒） */
    private long initialDelayMs = 30_000L;
    /** 默认回看时长（分钟）；需大于基线窗口，否则首轮基线样本不足 */
    private int lookbackMin = 20;
    /** 单次扫描最多拉取帧数 */
    private int maxFramesPerScan = 20_000;
    /** 单次扫描最多处理设备数（按帧数从多到少截断，防止异常设备挤占） */
    private int maxDevicesPerScan = 200;

    /** 基线窗口（秒） */
    private int baselineWindowSec = 600;
    /** 基线保护间隔（秒）：当前时刻前这么久的样本不参与基线 */
    private int baselineGuardSec = 30;
    /** 基线重算粒度（秒） */
    private int baselineRefreshSec = 30;
    /** 基线最少样本数 */
    private int minBaselineSamples = 20;

    /** 幅值判定：偏离 σ 倍数阈值 */
    private double sigmaK = 4.0;
    /** 幅值判定：直接判 critical 的 σ 倍数 */
    private double criticalSigmaK = 8.0;
    /** σ 下限（nT） */
    private double sigmaFloorNt = 1.5;
    /** 幅值判定：绝对偏离下限（nT） */
    private double minAmplitudeNt = 15.0;
    /** 幅值判定：直接判 critical 的绝对偏离（nT） */
    private double criticalAmplitudeNt = 80.0;

    /** 连续命中帧数下限 */
    private int minConsecutive = 3;
    /** 连续命中时长下限（秒），低采样率设备用 */
    private int minDurationSec = 3;
    /** 聚类允许的帧间隔（秒） */
    private int clusterGapSec = 5;

    /** 变化率阈值（nT/s） */
    private double rateThresholdNtPerSec = 20.0;
    /** 变化率判定所需连续帧数 */
    private int rateMinConsecutive = 2;
    /** 变化率计算的最大帧间隔（秒），超过视为断流 */
    private int rateMaxGapSec = 2;

    /** 水平梯度阈值（nT/m），需要帧带经纬度 */
    private double gradientThresholdNtPerM = 5.0;
    /** 梯度计算的最短距离（米），过近会放大噪声 */
    private double gradientMinDistanceM = 1.0;
    /** 梯度计算的最长距离（米），超过视为定位跳变 */
    private double gradientMaxDistanceM = 200.0;

    /** 多传感器联合校验：空间半径（米） */
    private double neighborRadiusM = 300.0;
    /** 多传感器联合校验：时间容差（秒） */
    private int neighborTimeToleranceSec = 120;
    /** 无邻近佐证时的告警级别：info / off（off=直接丢弃） */
    private String uncorroboratedLevel = "info";

    /** 抑制窗口（分钟）：同一规则同一设备在此窗口内只保留一条告警 */
    private int suppressionWindowMin = 15;
    /** 自动恢复：超过这么久没有再命中就置 resolved */
    private int resolveAfterMin = 15;
    /** 是否开启自动恢复 */
    private boolean autoResolve = true;
}
