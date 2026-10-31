package org.mag.gateway.entity;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class AgentApp {

    private Long id;
    private String appKey;
    private String name;
    private String description;
    private String promptCode;
    /** 冻结的 Prompt 版本；null=跟随最新 */
    private Integer promptVersion;
    private String tools;
    private Boolean knowledge;
    /** JSON 数组字符串，如 ["default","ops"] */
    private String knowledgeCollections;
    private String chatProvider;
    private String chatModel;
    private String knowledgeMode;
    private String rerankMode;
    private String apiKey;
    /** 每小时调用上限；null/0 = 不限制 */
    private Integer quotaPerHour;
    private String status;
    private Long tenantId;
    private String createdBy;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
