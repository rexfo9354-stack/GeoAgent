package org.mag.domain.vo;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 工作台「作业态势」聚合视图。
 *
 * <p>一次请求返回首页所需的全部统计面：今日态势、KPI、任务/设备/生产状态分布、
 * 近 7 日采集趋势、最近出图产品、失败作业与待办。</p>
 *
 * <p>设计约束：所有计数均在库内聚合完成，前端不做二次统计，也不做多接口扇出。</p>
 */
@Data
public class MagDashboardSituationVo {

    private Long projectId;

    /** 服务端生成时刻，前端据此展示「数据截止」 */
    private LocalDateTime generatedAt;

    private Today today = new Today();
    private Kpi kpi = new Kpi();

    /** 任务状态分布 */
    private List<CodeCount> missionStatus = new ArrayList<>();
    /** 设备状态分布 */
    private List<CodeCount> deviceStatus = new ArrayList<>();
    /** 生产作业状态分布 */
    private List<CodeCount> prodJobStatus = new ArrayList<>();

    /** 近 7 日采集趋势（含无数据日，前端按日补齐） */
    private List<DayPoint> trend = new ArrayList<>();

    /** 最近出图产品 */
    private List<ProductBrief> recentProducts = new ArrayList<>();
    /** 失败/中止的生产作业 */
    private List<JobBrief> failedJobs = new ArrayList<>();
    /** 待办 */
    private List<MagDashboardTodoVo> todos = new ArrayList<>();

    /** 今日作业态势 */
    @Data
    public static class Today {
        /** 今日架次：当日有磁测帧落库的 (设备, 任务) 组合数 */
        private int sorties;
        /** 今日磁测帧数 */
        private int frames;
        /** 今日生产作业完成数 */
        private int jobsDone;
        /** 最近一次遥测上行时刻 */
        private LocalDateTime lastTelemetryAt;
        /** 距最近一次上行的分钟数；-1 = 从未有数据 */
        private long minutesSinceTelemetry = -1;
    }

    /** 平台当前态 KPI */
    @Data
    public static class Kpi {
        private int deviceTotal;
        /** 在线可用（ONLINE + BUSY + UPDATING）；FAULT 单列，避免「故障也算在线」 */
        private int deviceOnline;
        private int deviceBusy;
        private int deviceFault;
        private int missionTotal;
        private int missionExecuting;
        private int missionPendingReview;
        private int jobFailed;
        private int jobRunning;
        private int openAlarms;
        private int mapProductTotal;
        private int mapProductCurrent;
    }

    @Data
    public static class CodeCount {
        private String code;
        private Integer cnt;
    }

    @Data
    public static class DayPoint {
        /** yyyy-MM-dd */
        private String day;
        private Integer frames;
    }

    @Data
    public static class ProductBrief {
        private Long id;
        private String mapCode;
        private String name;
        private String version;
        private String status;
        private Double coverageRatio;
        private Double resolutionM;
        private LocalDateTime publishedAt;
        private LocalDateTime createdAt;
    }

    @Data
    public static class JobBrief {
        private Long id;
        private String sourceBatch;
        private String stage;
        private String status;
        private Integer progress;
        private Integer retryCount;
        private String errorMsg;
        private LocalDateTime updatedAt;
    }
}
