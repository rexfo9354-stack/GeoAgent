package org.mag.gateway.entity;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class ModelProvider {

    private Long id;
    private String name;
    private String type;
    private String baseUrl;
    private String apiKey;
    private String defaultModel;
    private Integer timeoutSeconds;
    private Boolean enabled;
    private Long tenantId;
    private String createdBy;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
