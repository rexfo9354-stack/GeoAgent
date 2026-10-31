package org.mag.agent.plan;

import lombok.Data;

/**
 * 结构化意图（开放提问的规划中间态）。
 * intent 枚举与工具目录对齐，禁止自由 SQL。
 */
@Data
public class MagAgentIntent {
    /** device.list | mission.list | mission.get | knowledge | dispatch | clarify | overview | unsupported */
    private String intent = "unsupported";
    private Long missionId;
    private String deviceSn;
    private String timeRange;
    private boolean needClarify;
    private String clarifyQuestion;
    /** 0~1，规则引擎可给粗值 */
    private double confidence = 0.5;
    private String rationale;
}
