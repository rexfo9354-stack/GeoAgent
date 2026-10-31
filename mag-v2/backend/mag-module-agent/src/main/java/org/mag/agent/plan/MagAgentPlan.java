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

    @Data
    public static class Step {
        private String tool;
        private Long missionId;
        private int limit = 10;
    }
}
