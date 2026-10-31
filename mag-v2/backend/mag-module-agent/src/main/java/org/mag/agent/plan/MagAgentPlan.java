package org.mag.agent.plan;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class MagAgentPlan {
    /** rule | llm | intent-json */
    private String planner = "rule";
    private MagAgentIntent intent = new MagAgentIntent();
    private List<Step> steps = new ArrayList<>();
    private String rationale;
    /**
     * 追问改写后的规划文本（上一轮问题 + 本轮）。
     * 与原始 question 相同时为空，避免侧栏噪声。
     */
    private String effectiveQuestion;

    @Data
    public static class Step {
        private String tool;
        private Long missionId;
        private int limit = 10;
    }
}
