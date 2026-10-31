package org.mag.gateway.entity;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class PromptTemplate {

    private Long id;
    private String code;
    private String name;
    private String content;
    private Integer version;
    private String status;
    private Long tenantId;
    private String createdBy;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
